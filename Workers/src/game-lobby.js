import { DurableObject } from "cloudflare:workers";
import { BOARD_SIZE, hasFive, isBoardFull } from "./game-rules.js";

const TURN_MS = 15_000;
const MAX_MESSAGE_LENGTH = 2_048;

export class GameLobby extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.ctx = ctx;
    this.env = env;
    this.waiting = [];
    this.connections = new Map();
    this.rooms = new Map();
  }

  async fetch(request) {
    if (request.method !== "GET" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("WebSocket upgrade required", { status: 426 });
    }
    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];
    server.accept();
    const connection = { socket: server, user: null, roomId: null, mark: null, authenticated: false };
    this.connections.set(server, connection);
    server.addEventListener("message", (event) => {
      this.onMessage(server, event.data).catch(() => this.close(server, 1011, "server-error"));
    });
    server.addEventListener("close", () => this.onClose(server));
    server.addEventListener("error", () => this.onClose(server));
    return new Response(null, { status: 101, webSocket: client });
  }

  send(socket, payload) {
    if (!socket || socket.readyState !== 1) return false;
    try { socket.send(JSON.stringify(payload)); return true; } catch { return false; }
  }

  close(socket, code = 1008, reason = "policy") {
    try { socket.close(code, reason); } catch { /* already closed */ }
    this.connections.delete(socket);
  }

  async onMessage(socket, raw) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    if (typeof raw !== "string" || raw.length > MAX_MESSAGE_LENGTH) return this.close(socket, 1009, "message-too-large");
    let message;
    try { message = JSON.parse(raw); } catch { this.send(socket, { type: "error", code: "invalid-message" }); return; }

    if (!connection.authenticated) {
      if (message.type !== "auth" || typeof message.token !== "string" || message.token.length < 32 || message.token.length > 256) {
        return this.close(socket, 1008, "authentication-required");
      }
      const accountId = this.env.ACCOUNTS.idFromName("sham-play-account-store-v1");
      const accountStore = this.env.ACCOUNTS.get(accountId);
      let user;
      try { user = await accountStore.me(message.token); }
      catch { this.send(socket, { type: "error", code: "unauthorized" }); return this.close(socket, 1008, "unauthorized"); }
      connection.user = { id: user.id, username: user.username };
      connection.authenticated = true;
      this.send(socket, { type: "authenticated", username: user.username });
      return;
    }

    if (message.type === "find_match") return this.findMatch(connection);
    if (message.type === "move") return this.makeMove(connection, message.index);
    if (message.type === "leave") return this.leave(connection, "conceded");
    this.send(socket, { type: "error", code: "unknown-action" });
  }

  findMatch(connection) {
    if (!connection.authenticated) return;
    if (connection.roomId) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    this.waiting = this.waiting.filter((item) => item.socket.readyState === 1 && item.user?.id !== connection.user.id);
    if (this.waiting.some((item) => item.socket === connection.socket)) {
      return this.send(connection.socket, { type: "queue", status: "waiting" });
    }
    const opponentIndex = this.waiting.findIndex((item) => item.socket.readyState === 1 && item.user?.id !== connection.user.id);
    if (opponentIndex < 0) {
      this.waiting.push(connection);
      this.send(connection.socket, { type: "queue", status: "waiting" });
      return;
    }
    const opponent = this.waiting.splice(opponentIndex, 1)[0];
    const id = crypto.randomUUID();
    const room = {
      id,
      board: Array(BOARD_SIZE * BOARD_SIZE).fill(""),
      currentMark: "X",
      status: "active",
      deadlineAt: Date.now() + TURN_MS,
      players: {
        X: { connection: opponent, user: opponent.user },
        O: { connection, user: connection.user },
      },
      timer: null,
    };
    opponent.roomId = id; opponent.mark = "X";
    connection.roomId = id; connection.mark = "O";
    this.rooms.set(id, room);
    this.send(opponent.socket, { type: "match_found", roomId: id, mark: "X", opponent: connection.user.username });
    this.send(connection.socket, { type: "match_found", roomId: id, mark: "O", opponent: opponent.user.username });
    this.scheduleTurn(room);
    this.broadcastState(room);
  }

  scheduleTurn(room) {
    if (room.timer) clearTimeout(room.timer);
    room.deadlineAt = Date.now() + TURN_MS;
    room.timer = setTimeout(() => {
      if (room.status !== "active") return;
      const loser = room.currentMark;
      const winner = loser === "X" ? "O" : "X";
      this.finish(room, winner, "timeout");
    }, TURN_MS + 50);
  }

  statePayload(room) {
    return {
      type: "state",
      roomId: room.id,
      board: room.board,
      currentMark: room.currentMark,
      deadlineAt: room.deadlineAt,
      players: { X: room.players.X.user.username, O: room.players.O.user.username },
    };
  }

  broadcastState(room) {
    const payload = this.statePayload(room);
    this.send(room.players.X.connection?.socket, payload);
    this.send(room.players.O.connection?.socket, payload);
  }

  makeMove(connection, index) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active") return this.send(connection.socket, { type: "error", code: "no-active-match" });
    if (!Number.isInteger(index) || index < 0 || index >= room.board.length) return this.send(connection.socket, { type: "error", code: "invalid-cell" });
    if (Date.now() > room.deadlineAt) {
      const winner = room.currentMark === "X" ? "O" : "X";
      this.finish(room, winner, "timeout");
      return;
    }
    if (connection.mark !== room.currentMark) return this.send(connection.socket, { type: "error", code: "not-your-turn" });
    if (room.board[index]) return this.send(connection.socket, { type: "error", code: "cell-occupied" });
    room.board[index] = connection.mark;
    if (hasFive(room.board, index, connection.mark)) return this.finish(room, connection.mark, "five-in-a-row");
    if (isBoardFull(room.board)) return this.finish(room, null, "draw");
    room.currentMark = room.currentMark === "X" ? "O" : "X";
    this.scheduleTurn(room);
    this.broadcastState(room);
  }

  finish(room, winnerMark, reason) {
    if (room.status !== "active") return;
    room.status = "finished";
    if (room.timer) clearTimeout(room.timer);
    const payload = { type: "game_over", winnerMark, reason, board: room.board };
    this.send(room.players.X.connection?.socket, payload);
    this.send(room.players.O.connection?.socket, payload);
    for (const mark of ["X", "O"]) {
      const connection = room.players[mark].connection;
      if (connection) { connection.roomId = null; connection.mark = null; }
    }
    setTimeout(() => this.rooms.delete(room.id), 60_000);
  }

  leave(connection, reason) {
    this.waiting = this.waiting.filter((item) => item.socket !== connection.socket);
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active") {
      const winner = connection.mark === "X" ? "O" : "X";
      this.finish(room, winner, reason);
    }
    connection.roomId = null;
    connection.mark = null;
    this.send(connection.socket, { type: "left" });
  }

  onClose(socket) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    this.connections.delete(socket);
    this.waiting = this.waiting.filter((item) => item.socket !== socket);
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active") {
      const winner = connection.mark === "X" ? "O" : "X";
      this.finish(room, winner, "disconnected");
    }
  }
}
