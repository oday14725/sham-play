import { DurableObject } from "cloudflare:workers";
import { BOARD_SIZE, chooseEasyMove, hasFive, isBoardFull } from "./game-rules.js";
import { getPaidTable } from "./game-tables.js";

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
    this.pendingUsers = new Set();
    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS paid_room_recovery (
      room_id TEXT PRIMARY KEY,
      entry_coins INTEGER NOT NULL,
      status TEXT NOT NULL CHECK(status IN ('reserving','active','settled','refunded')),
      created_at TEXT NOT NULL
    )`);
    this.ctx.blockConcurrencyWhile(async () => {
      await this.recoverStrandedPaidRooms();
    });
  }

  async recoverStrandedPaidRooms() {
    const stranded = this.rows("SELECT room_id FROM paid_room_recovery WHERE status IN ('reserving','active')");
    if (!stranded.length) {
      try { await this.ctx.storage.deleteAlarm(); } catch { /* no alarm was scheduled */ }
      return;
    }
    let retryNeeded = false;
    const store = this.accountStore();
    for (const item of stranded) {
      try {
        // Sockets cannot survive a Durable Object restart. Refund any still-reserved match.
        const settlement = await store.settleMatch(item.room_id, null);
        this.ctx.storage.sql.exec(
          "UPDATE paid_room_recovery SET status = ? WHERE room_id = ?",
          settlement?.status === "settled" ? "settled" : "refunded",
          item.room_id,
        );
      } catch {
        retryNeeded = true;
      }
    }
    if (retryNeeded) await this.ctx.storage.setAlarm(Date.now() + 30_000);
    else {
      try { await this.ctx.storage.deleteAlarm(); } catch { /* no alarm was scheduled */ }
    }
  }

  async alarm() {
    await this.recoverStrandedPaidRooms();
  }

  rows(sql, ...params) {
    return this.ctx.storage.sql.exec(sql, ...params).toArray();
  }

  accountStore() {
    const id = this.env.ACCOUNTS.idFromName("sham-play-account-store-v1");
    return this.env.ACCOUNTS.get(id);
  }

  async fetch(request) {
    if (request.method !== "GET" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("WebSocket upgrade required", { status: 426 });
    }
    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];
    server.accept();
    const connection = { socket: server, user: null, roomId: null, mark: null, authenticated: false, entryCoins: 0, away: false };
    this.connections.set(server, connection);
    server.addEventListener("message", (event) => {
      this.onMessage(server, event.data).catch(() => this.close(server, 1011, "server-error"));
    });
    server.addEventListener("close", () => { this.onClose(server).catch(() => {}); });
    server.addEventListener("error", () => { this.onClose(server).catch(() => {}); });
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
      let user;
      try { user = await this.accountStore().me(message.token); }
      catch {
        this.send(socket, { type: "error", code: "unauthorized" });
        return this.close(socket, 1008, "unauthorized");
      }
      connection.user = { id: user.id, username: user.username };
      connection.authenticated = true;
      this.send(socket, { type: "authenticated", username: user.username });
      return;
    }

    if (message.type === "find_match") return this.findMatch(connection, Number(message.entryCoins || 0));
    if (message.type === "move") return this.makeMove(connection, message.index);
    if (message.type === "away") return this.setAway(connection, true);
    if (message.type === "resume") return this.setAway(connection, false);
    if (message.type === "leave") return this.leave(connection, "left-match");
    this.send(socket, { type: "error", code: "unknown-action" });
  }

  async findMatch(connection, entryCoins = 0) {
    if (!connection.authenticated) return;
    if (connection.roomId) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    const userId = connection.user.id;
    const activeForUser = this.pendingUsers.has(userId) || Array.from(this.rooms.values()).some((room) =>
      room.status !== "finished" && [room.players.X.user.id, room.players.O.user.id].includes(userId),
    );
    if (activeForUser) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    if (!Number.isInteger(entryCoins) || (entryCoins !== 0 && !getPaidTable(entryCoins))) {
      return this.send(connection.socket, { type: "error", code: "invalid-match-table" });
    }
    if (entryCoins > 0 && this.env.PAID_MATCHES_ENABLED !== "true") {
      return this.send(connection.socket, { type: "error", code: "paid-matches-disabled" });
    }

    const sameSocketQueueEntry = this.waiting.find((item) => item.socket === connection.socket);
    if (sameSocketQueueEntry && sameSocketQueueEntry.entryCoins === entryCoins) {
      return this.send(connection.socket, { type: "queue", status: "waiting", entryCoins });
    }

    // A user may only occupy one queue slot, including across multiple devices/sessions.
    const removed = this.waiting.filter((item) => item.user?.id === userId && item.socket !== connection.socket);
    this.waiting = this.waiting.filter((item) =>
      item.socket.readyState === 1 && item.user?.id !== userId,
    );
    for (const old of removed) this.send(old.socket, { type: "error", code: "replaced-by-new-session" });
    connection.entryCoins = entryCoins;

    const opponentIndex = this.waiting.findIndex((item) =>
      item.socket.readyState === 1 && item.user?.id !== connection.user.id && item.entryCoins === entryCoins,
    );
    if (opponentIndex < 0) {
      this.waiting.push(connection);
      this.send(connection.socket, { type: "queue", status: "waiting", entryCoins });
      return;
    }

    const opponent = this.waiting.splice(opponentIndex, 1)[0];
    const id = crypto.randomUUID();
    let table = null;
    if (entryCoins > 0) {
      table = getPaidTable(entryCoins);
      // Lock both identities in this lobby while the AccountStore atomically reserves their Coins.
      this.pendingUsers.add(opponent.user.id);
      this.pendingUsers.add(connection.user.id);
      try {
        this.ctx.storage.sql.exec(
          "INSERT INTO paid_room_recovery (room_id, entry_coins, status, created_at) VALUES (?, ?, 'reserving', ?)",
          id, entryCoins, new Date().toISOString(),
        );
        await this.accountStore().reserveMatch(id, opponent.user.id, connection.user.id, entryCoins);
        this.ctx.storage.sql.exec("UPDATE paid_room_recovery SET status = 'active' WHERE room_id = ?", id);
      } catch (error) {
        // If reservation committed but a later step failed, release both players' holds.
        try {
          const recovery = await this.accountStore().settleMatch(id, null);
          if (["not-found", "settled", "refunded"].includes(recovery?.status)) {
            this.ctx.storage.sql.exec("DELETE FROM paid_room_recovery WHERE room_id = ?", id);
          } else {
            await this.ctx.storage.setAlarm(Date.now() + 30_000);
          }
        } catch {
          // Leave the recovery row in place; the Durable Object alarm retries.
          await this.ctx.storage.setAlarm(Date.now() + 30_000);
        }
        const code = error instanceof Error && error.message === "insufficient-balance"
          ? "match-balance-check-failed"
          : (error instanceof Error ? error.message : "match-reservation-failed");
        this.send(opponent.socket, { type: "error", code });
        this.send(connection.socket, { type: "error", code });
        return;
      } finally {
        this.pendingUsers.delete(opponent.user.id);
        this.pendingUsers.delete(connection.user.id);
      }
    }

    const room = {
      id,
      board: Array(BOARD_SIZE * BOARD_SIZE).fill(""),
      currentMark: "X",
      status: "active",
      deadlineAt: Date.now() + TURN_MS,
      lastMoveBy: null,
      entryCoins,
      prizeCoins: table?.prizeCoins || 0,
      feeCoins: table?.feeCoins || 0,
      players: {
        X: { connection: opponent, user: opponent.user, botControlled: opponent.away === true },
        O: { connection, user: connection.user, botControlled: connection.away === true },
      },
      timer: null,
    };
    opponent.roomId = id; opponent.mark = "X";
    connection.roomId = id; connection.mark = "O";
    this.rooms.set(id, room);
    const paidInfo = entryCoins > 0 ? { entryCoins, prizeCoins: table.prizeCoins, feeCoins: table.feeCoins } : { entryCoins: 0 };
    this.send(opponent.socket, { type: "match_found", roomId: id, mark: "X", opponent: connection.user.username, ...paidInfo });
    this.send(connection.socket, { type: "match_found", roomId: id, mark: "O", opponent: opponent.user.username, ...paidInfo });
    this.scheduleTurn(room);
    this.broadcastState(room);
  }

  scheduleTurn(room) {
    if (room.timer) clearTimeout(room.timer);
    const mark = room.currentMark;
    const player = room.players[mark];
    const delay = player.botControlled ? 450 : TURN_MS;
    room.deadlineAt = Date.now() + delay;
    room.timer = setTimeout(() => {
      if (room.status !== "active" || room.currentMark !== mark) return;
      // A permanently-away player is controlled on every turn. A timed-out
      // connected player receives only this single automatic move.
      this.playComputerMove(room, mark, player.botControlled ? "away" : "timeout").catch(() => {});
    }, delay);
  }

  statePayload(room) {
    return {
      type: "state",
      roomId: room.id,
      board: room.board,
      currentMark: room.currentMark,
      deadlineAt: room.deadlineAt,
      players: { X: room.players.X.user.username, O: room.players.O.user.username },
      computerControlled: { X: room.players.X.botControlled, O: room.players.O.botControlled },
      lastMoveBy: room.lastMoveBy,
    };
  }

  broadcastState(room) {
    const payload = this.statePayload(room);
    this.send(room.players.X.connection?.socket, payload);
    this.send(room.players.O.connection?.socket, payload);
  }

  async makeMove(connection, index) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active") return this.send(connection.socket, { type: "error", code: "no-active-match" });
    if (!Number.isInteger(index) || index < 0 || index >= room.board.length) return this.send(connection.socket, { type: "error", code: "invalid-cell" });
    if (!connection.mark || connection.away || room.players[connection.mark]?.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    if (Date.now() > room.deadlineAt) {
      await this.playComputerMove(room, room.currentMark, "timeout");
      return this.send(connection.socket, { type: "error", code: "turn-expired-auto-moved" });
    }
    if (connection.mark !== room.currentMark) return this.send(connection.socket, { type: "error", code: "not-your-turn" });
    if (room.board[index]) return this.send(connection.socket, { type: "error", code: "cell-occupied" });
    if (room.timer) clearTimeout(room.timer);
    room.board[index] = connection.mark;
    room.lastMoveBy = { mark: connection.mark, actor: "player" };
    if (hasFive(room.board, index, connection.mark)) return this.finish(room, connection.mark, "five-in-a-row");
    if (isBoardFull(room.board)) return this.finish(room, null, "draw");
    room.currentMark = room.currentMark === "X" ? "O" : "X";
    this.scheduleTurn(room);
    this.broadcastState(room);
  }

  async playComputerMove(room, mark, trigger = "timeout") {
    if (!room || room.status !== "active" || room.currentMark !== mark) return;
    if (room.timer) clearTimeout(room.timer);
    const index = chooseEasyMove(room.board);
    if (index < 0) return this.finish(room, null, "draw");
    room.board[index] = mark;
    room.lastMoveBy = { mark, actor: "computer", trigger };
    if (hasFive(room.board, index, mark)) return this.finish(room, mark, "five-in-a-row");
    if (isBoardFull(room.board)) return this.finish(room, null, "draw");
    room.currentMark = mark === "X" ? "O" : "X";
    this.scheduleTurn(room);
    this.broadcastState(room);
  }

  async setAway(connection, away) {
    connection.away = away;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    // Remember the away state while the player is still in the matchmaking queue.
    if (!room || room.status !== "active" || !connection.mark) return;
    const player = room.players[connection.mark];
    if (!player || player.connection !== connection) return;
    player.botControlled = away;
    if (room.currentMark === connection.mark) this.scheduleTurn(room);
    this.broadcastState(room);
  }

  async finish(room, winnerMark, reason, retrySettlement = false) {
    if (!room || (room.status !== "active" && !(retrySettlement && room.status === "settling"))) return;
    room.status = "settling";
    if (room.timer) clearTimeout(room.timer);
    const winnerUserId = winnerMark ? room.players[winnerMark].user.id : null;
    let settlement = null;
    if (room.entryCoins > 0) {
      try {
        settlement = await this.accountStore().settleMatch(room.id, winnerUserId);
        if (!settlement || !["settled", "refunded"].includes(settlement.status)) {
          throw new Error("match-settlement-not-committed");
        }
      } catch (_error) {
        // Keep the room locked while retrying. Players cannot submit moves during settlement.
        room.timer = setTimeout(() => this.finish(room, winnerMark, reason, true).catch(() => {}), 1_000);
        for (const mark of ["X", "O"]) this.send(room.players[mark].connection?.socket, { type: "error", code: "settlement-pending" });
        return;
      }
      try {
        this.ctx.storage.sql.exec(
          "UPDATE paid_room_recovery SET status = ? WHERE room_id = ?",
          settlement?.status === "refunded" ? "refunded" : "settled", room.id,
        );
      } catch {
        // AccountStore is the source of truth; recovery can safely re-read its idempotent result.
      }
    }

    room.status = "finished";
    const payload = {
      type: "game_over",
      winnerMark,
      reason,
      board: room.board,
      settlement: settlement ? {
        status: settlement.status,
        prizeCoins: settlement.prizeCoins || "0",
        feeCoins: settlement.feeCoins || "0",
      } : null,
    };
    this.send(room.players.X.connection?.socket, payload);
    this.send(room.players.O.connection?.socket, payload);
    for (const mark of ["X", "O"]) {
      const playerConnection = room.players[mark].connection;
      if (playerConnection) { playerConnection.roomId = null; playerConnection.mark = null; }
    }
    setTimeout(() => {
      this.rooms.delete(room.id);
      if (room.entryCoins > 0) this.ctx.storage.sql.exec("DELETE FROM paid_room_recovery WHERE room_id = ?", room.id);
    }, 60_000);
  }

  async leave(connection, reason) {
    this.waiting = this.waiting.filter((item) => item.socket !== connection.socket);
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active" && connection.mark) {
      const player = room.players[connection.mark];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.connection = null;
        if (room.currentMark === connection.mark) this.scheduleTurn(room);
        this.broadcastState(room);
      }
    }
    connection.roomId = null;
    connection.mark = null;
    this.send(connection.socket, { type: "left", reason });
  }

  async onClose(socket) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    this.connections.delete(socket);
    this.waiting = this.waiting.filter((item) => item.socket !== socket);
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active" && connection.mark) {
      const player = room.players[connection.mark];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.connection = null;
        if (room.currentMark === connection.mark) this.scheduleTurn(room);
        this.broadcastState(room);
      }
    }
  }
}
