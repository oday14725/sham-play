import { DurableObject } from "cloudflare:workers";
import { BOARD_SIZE, chooseEasyMove, hasFive, isBoardFull } from "./game-rules.js";
import { getPaidTable } from "./game-tables.js";
import { getTurnDeadline, hasTurnExpired, MATCH_QUEUE_TIMEOUT_MS } from "./game-timing.js";
import {
  CHESS_TURN_TIMEOUT_MS, START_CHESS_FEN, applyLegalChessMove, chessBoardArray,
  chessFen, chessPositionKey, chessStatus, chooseChessComputerMove, parseChessFen,
} from "./chess-rules.js";

const ROOM_HISTORY_MS = 7 * 24 * 60 * 60 * 1_000;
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
    this.recoveryRetryAt = 0;

    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS paid_room_recovery (
      room_id TEXT PRIMARY KEY,
      entry_coins INTEGER NOT NULL,
      status TEXT NOT NULL CHECK(status IN ('reserving','active','settled','refunded')),
      created_at TEXT NOT NULL
    )`);
    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS game_rooms (
      room_id TEXT PRIMARY KEY,
      room_json TEXT NOT NULL,
      updated_at TEXT NOT NULL
    )`);

    this.ctx.blockConcurrencyWhile(async () => {
      await this.restoreRooms();
      await this.recoverStrandedPaidRooms();
      await this.scheduleNextAlarm();
    });
  }

  rows(sql, ...params) {
    return this.ctx.storage.sql.exec(sql, ...params).toArray();
  }

  accountStore() {
    const id = this.env.ACCOUNTS.idFromName("sham-play-account-store-v1");
    return this.env.ACCOUNTS.get(id);
  }

  roomSnapshot(room) {
    return {
      id: room.id,
      gameType: room.gameType || "gomoku",
      board: room.board,
      chessFen: room.chessFen || null,
      chessHistory: room.chessHistory || [],
      currentMark: room.currentMark,
      status: room.status,
      deadlineAt: room.deadlineAt,
      lastMoveBy: room.lastMoveBy,
      entryCoins: room.entryCoins,
      prizeCoins: room.prizeCoins,
      feeCoins: room.feeCoins,
      players: {
        X: { user: room.players.X.user, botControlled: room.players.X.botControlled },
        O: { user: room.players.O.user, botControlled: room.players.O.botControlled },
      },
      settlementWinnerMark: room.settlementWinnerMark || null,
      finishReason: room.finishReason || null,
      settlementRetryAt: room.settlementRetryAt || 0,
      gameOverPayload: room.gameOverPayload || null,
      cleanupAt: room.cleanupAt || 0,
      gameOverDelivered: room.gameOverDelivered || { X: false, O: false },
    };
  }

  async persistRoom(room) {
    this.ctx.storage.sql.exec(
      `INSERT INTO game_rooms (room_id, room_json, updated_at)
       VALUES (?, ?, ?)
       ON CONFLICT(room_id) DO UPDATE SET room_json = excluded.room_json, updated_at = excluded.updated_at`,
      room.id,
      JSON.stringify(this.roomSnapshot(room)),
      new Date().toISOString(),
    );
  }

  async deleteRoom(roomId) {
    this.rooms.delete(roomId);
    this.ctx.storage.sql.exec("DELETE FROM game_rooms WHERE room_id = ?", roomId);
    this.ctx.storage.sql.exec(
      "DELETE FROM paid_room_recovery WHERE room_id = ? AND status IN ('settled','refunded')",
      roomId,
    );
  }

  async restoreRooms() {
    for (const row of this.rows("SELECT room_id, room_json FROM game_rooms")) {
      try {
        const saved = JSON.parse(row.room_json);
        const room = {
          ...saved,
          gameType: saved.gameType || "gomoku",
          chessFen: saved.chessFen || null,
          chessHistory: saved.chessHistory || [],
          timer: null,
          players: {
            X: { user: saved.players.X.user, connection: null, botControlled: saved.status !== "finished" },
            O: { user: saved.players.O.user, connection: null, botControlled: saved.status !== "finished" },
          },
        };
        this.rooms.set(row.room_id, room);
        // All sockets are necessarily gone after a Durable Object restart.
        if (room.status === "active") await this.persistRoom(room);
      } catch {
        // A malformed snapshot must not prevent other rooms from being restored.
        this.ctx.storage.sql.exec("DELETE FROM game_rooms WHERE room_id = ?", row.room_id);
      }
    }
  }

  async recoverStrandedPaidRooms() {
    const stranded = this.rows(
      "SELECT room_id, status FROM paid_room_recovery WHERE status IN ('reserving','active')",
    );
    let retryNeeded = false;

    for (const item of stranded) {
      const room = this.rooms.get(item.room_id);
      // An active reservation with a persisted room is a live match, not a stranded hold.
      if (item.status === "active" && room) continue;

      try {
        // A reservation that never produced a durable match snapshot must be refunded.
        const settlement = await this.accountStore().settleMatch(item.room_id, null);
        const status = settlement?.status === "settled" ? "settled" : "refunded";
        this.ctx.storage.sql.exec(
          "UPDATE paid_room_recovery SET status = ? WHERE room_id = ?",
          status,
          item.room_id,
        );
      } catch {
        retryNeeded = true;
      }
    }

    this.recoveryRetryAt = retryNeeded ? Date.now() + 30_000 : 0;
  }

  async alarm() {
    const now = Date.now();
    await this.recoverStrandedPaidRooms();

    const stillWaiting = [];
    for (const connection of this.waiting) {
      if (connection.queueDeadlineAt > 0 && connection.queueDeadlineAt <= now) {
        this.send(connection.socket, {
          type: "queue_timeout",
          gameType: connection.gameType || "gomoku",
          entryCoins: connection.entryCoins || 0,
        });
        connection.queueDeadlineAt = 0;
      } else if (connection.socket.readyState === 1) {
        stillWaiting.push(connection);
      }
    }
    this.waiting = stillWaiting;

    for (const room of Array.from(this.rooms.values())) {
      if (room.status === "active" && hasTurnExpired(room.deadlineAt, now)) {
        const mark = room.currentMark;
        const player = room.players[mark];
        if (room.gameType === "chess") {
          // A missed chess turn is played once by the computer on that player's behalf.
          // The same player keeps their color and receives a fresh 25-second turn later.
          await this.playChessComputerMove(room, mark, player.botControlled ? "away" : "timeout");
        } else {
          await this.playComputerMove(room, mark, player.botControlled ? "away" : "timeout");
        }
      } else if (room.status === "settling" && room.settlementRetryAt <= now) {
        await this.finish(room, room.settlementWinnerMark, room.finishReason, true);
      } else if (room.status === "finished" && room.cleanupAt > 0 && room.cleanupAt <= now) {
        await this.deleteRoom(room.id);
      }
    }

    await this.scheduleNextAlarm();
  }

  async scheduleNextAlarm() {
    const deadlines = [];
    for (const connection of this.waiting) {
      if (connection.queueDeadlineAt > 0) deadlines.push(connection.queueDeadlineAt);
    }
    for (const room of this.rooms.values()) {
      if (room.status === "active" && Number.isFinite(room.deadlineAt)) deadlines.push(room.deadlineAt);
      if (room.status === "settling" && room.settlementRetryAt > 0) deadlines.push(room.settlementRetryAt);
      if (room.status === "finished" && room.cleanupAt > 0) deadlines.push(room.cleanupAt);
    }
    if (this.recoveryRetryAt > 0) deadlines.push(this.recoveryRetryAt);

    if (!deadlines.length) {
      try { await this.ctx.storage.deleteAlarm(); } catch { /* no alarm was scheduled */ }
      return;
    }
    const next = Math.min(...deadlines);
    await this.ctx.storage.setAlarm(Math.max(Date.now() + 50, next));
  }

  async fetch(request) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/internal/active-match") {
      const userId = url.searchParams.get("userId");
      if (!userId || userId.length > 128) return Response.json({ error: "invalid-user" }, { status: 400 });
      const room = this.findRoomForUser(userId);
      const queued = this.pendingUsers.has(userId) ||
        this.waiting.some((item) => item.user?.id === userId);
      return Response.json({
        active: !!room || queued,
        gameType: room?.gameType || (queued ? "queue" : null),
      });
    }
    if (request.method !== "GET" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("WebSocket upgrade required", { status: 426 });
    }
    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];
    server.accept();
    const connection = {
      socket: server,
      user: null,
      roomId: null,
      mark: null,
      authenticated: false,
      entryCoins: 0,
      gameType: "gomoku",
      away: false,
      queueDeadlineAt: 0,
    };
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

  findRoomForUser(userId) {
    const matches = Array.from(this.rooms.values()).filter((room) =>
      [room.players.X.user.id, room.players.O.user.id].includes(userId),
    );
    return matches.find((room) => room.status === "active" || room.status === "settling") ||
      matches.find((room) => {
        if (room.status !== "finished") return false;
        const mark = room.players.X.user.id === userId ? "X" : "O";
        return room.gameOverDelivered?.[mark] !== true;
      }) || null;
  }

  async attachToExistingMatch(connection, room) {
    const mark = room.players.X.user.id === connection.user.id ? "X" : "O";
    const player = room.players[mark];
    const oldConnection = player.connection;

    player.connection = connection;
    player.botControlled = false;
    connection.gameType = room.gameType || "gomoku";
    connection.roomId = room.id;
    connection.mark = mark;
    connection.away = false;

    if (oldConnection && oldConnection !== connection) {
      oldConnection.roomId = null;
      oldConnection.mark = null;
      this.send(oldConnection.socket, { type: "error", code: "replaced-by-new-session" });
      this.close(oldConnection.socket, 1000, "replaced-by-resumed-session");
    }

    const opponentMark = mark === "X" ? "O" : "X";
    this.send(connection.socket, {
      type: "match_found",
      roomId: room.id,
      gameType: room.gameType || "gomoku",
      mark,
      opponent: room.players[opponentMark].user.username,
      entryCoins: room.entryCoins,
      ...(room.entryCoins > 0 ? { prizeCoins: room.prizeCoins, feeCoins: room.feeCoins } : {}),
      resumed: true,
    });

    if (room.status === "finished") {
      this.send(connection.socket, room.gameOverPayload || {
        type: "game_over",
        winnerMark: null,
        reason: "match-finished",
        board: room.board,
        settlement: null,
      });
      connection.roomId = null;
      connection.mark = null;
      player.connection = null;
      await this.persistRoom(room);
      return;
    }

    await this.persistRoom(room);
    this.send(connection.socket, this.statePayload(room));
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async acknowledgeGameOver(connection, roomId) {
    if (typeof roomId !== "string" || roomId.length > 80) return;
    const room = this.rooms.get(roomId);
    if (!room || room.status !== "finished") return;
    const mark = room.players.X.user.id === connection.user.id
      ? "X"
      : room.players.O.user.id === connection.user.id ? "O" : null;
    if (!mark) return;
    room.gameOverDelivered ||= { X: false, O: false };
    room.gameOverDelivered[mark] = true;
    await this.persistRoom(room);
  }

  async onMessage(socket, raw) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    if (typeof raw !== "string" || raw.length > MAX_MESSAGE_LENGTH) {
      return this.close(socket, 1009, "message-too-large");
    }

    let message;
    try { message = JSON.parse(raw); }
    catch { this.send(socket, { type: "error", code: "invalid-message" }); return; }

    if (!connection.authenticated) {
      if (message.type !== "auth" || typeof message.token !== "string" ||
          message.token.length < 32 || message.token.length > 256) {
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
      const requestedGameType = message.gameType === "chess" ? "chess" : "gomoku";
      connection.gameType = requestedGameType;
      const existingRoom = this.findRoomForUser(user.id);
      if (!existingRoom && this.env.TRIX_LOBBY) {
        // Cross-game protection is best-effort: a temporary Trix lobby lookup
        // failure must not prevent a player from authenticating or matchmaking in XO.
        try {
          const trixId = this.env.TRIX_LOBBY.idFromName("sham-play-trix-lobby-v1");
          const trixLobby = this.env.TRIX_LOBBY.get(trixId);
          const activeResponse = await trixLobby.fetch(new Request(
            `https://internal/active-match?userId=${encodeURIComponent(user.id)}`,
          ));
          if (activeResponse.ok) {
            const active = await activeResponse.json();
            if (active.active === true) {
              this.send(socket, { type: "error", code: "already-in-match", activeGameType: "trix" });
              return;
            }
          }
        } catch {
          // Continue with XO matchmaking when the unrelated-game lookup is unavailable.
        }
      }
      const existingGameType = existingRoom?.gameType || "gomoku";
      const matchingRoom = existingRoom && existingGameType === requestedGameType ? existingRoom : null;
      this.send(socket, {
        type: "authenticated",
        username: user.username,
        supportedGames: ["gomoku", "chess"],
        resumed: !!matchingRoom,
        activeGameType: existingRoom ? existingGameType : null,
      });
      if (matchingRoom) {
        await this.attachToExistingMatch(connection, matchingRoom);
      } else if (existingRoom) {
        // Do not restore an unrelated game in the requested game's UI.
        this.send(socket, { type: "error", code: "already-in-match", activeGameType: existingGameType });
      }
      return;
    }

    if (message.type === "find_match") {
      return this.findMatch(connection, Number(message.entryCoins || 0), message.gameType || "gomoku");
    }
    if (message.type === "move") {
      return connection.gameType === "chess"
        ? this.makeChessMove(connection, message)
        : this.makeMove(connection, message.index);
    }
    if (message.type === "claim_draw") return this.claimChessDraw(connection);
    if (message.type === "resign") return this.resign(connection);
    if (message.type === "away") return this.setAway(connection, true);
    if (message.type === "resume") return this.setAway(connection, false);
    if (message.type === "leave") return this.leave(connection, "left-match");
    if (message.type === "game_over_received") return this.acknowledgeGameOver(connection, message.roomId);
    this.send(socket, { type: "error", code: "unknown-action" });
  }

  async findMatch(connection, entryCoins = 0, gameType = "gomoku") {
    if (!connection.authenticated) return;
    if (gameType !== "gomoku" && gameType !== "chess") {
      return this.send(connection.socket, { type: "error", code: "invalid-game-type" });
    }
    connection.gameType = gameType;
    if (connection.roomId) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    const userId = connection.user.id;
    const activeForUser = this.pendingUsers.has(userId) ||
      Array.from(this.rooms.values()).some((room) =>
        room.status !== "finished" && [room.players.X.user.id, room.players.O.user.id].includes(userId),
      );
    if (activeForUser) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    if (this.env.TRIX_LOBBY) {
      try {
        const trixId = this.env.TRIX_LOBBY.idFromName("sham-play-trix-lobby-v1");
        const trixLobby = this.env.TRIX_LOBBY.get(trixId);
        const response = await trixLobby.fetch(new Request(
          `https://trix-lobby.internal/internal/active-match?userId=${encodeURIComponent(userId)}`,
        ));
        if (!response.ok) throw new Error("match-service-unavailable");
        const active = await response.json();
        if (active.active === true) {
          return this.send(connection.socket, { type: "error", code: "already-in-match", activeGameType: "trix" });
        }
      } catch {
        return this.send(connection.socket, { type: "error", code: "match-service-unavailable" });
      }
    }
    if (!Number.isInteger(entryCoins) || (entryCoins !== 0 && !getPaidTable(entryCoins))) {
      return this.send(connection.socket, { type: "error", code: "invalid-match-table" });
    }
    if (entryCoins > 0 && this.env.PAID_MATCHES_ENABLED !== "true") {
      return this.send(connection.socket, { type: "error", code: "paid-matches-disabled" });
    }

    const now = Date.now();
    const expiredWaiting = [];
    this.waiting = this.waiting.filter((item) => {
      if (item.queueDeadlineAt > 0 && item.queueDeadlineAt <= now) {
        expiredWaiting.push(item);
        item.queueDeadlineAt = 0;
        return false;
      }
      return item.socket.readyState === 1;
    });
    for (const item of expiredWaiting) {
      this.send(item.socket, {
        type: "queue_timeout",
        gameType: item.gameType || "gomoku",
        entryCoins: item.entryCoins || 0,
      });
    }

    const sameSocketQueueEntry = this.waiting.find((item) => item.socket === connection.socket);
    if (sameSocketQueueEntry && sameSocketQueueEntry.entryCoins === entryCoins &&
        (sameSocketQueueEntry.gameType || "gomoku") === gameType) {
      return this.send(connection.socket, {
        type: "queue", status: "waiting", entryCoins, gameType,
        deadlineAt: sameSocketQueueEntry.queueDeadlineAt,
      });
    }

    const removed = this.waiting.filter((item) => item.user?.id === userId && item.socket !== connection.socket);
    this.waiting = this.waiting.filter((item) =>
      item.socket.readyState === 1 && item.user?.id !== userId,
    );
    for (const old of removed) {
      this.send(old.socket, { type: "error", code: "replaced-by-new-session" });
    }
    connection.entryCoins = entryCoins;

    const opponentIndex = this.waiting.findIndex((item) =>
      item.socket.readyState === 1 && item.user?.id !== userId && item.entryCoins === entryCoins &&
      (item.gameType || "gomoku") === gameType,
    );
    if (opponentIndex < 0) {
      connection.queueDeadlineAt = Date.now() + MATCHMAKING_TIMEOUT_MS;
      this.waiting.push(connection);
      this.send(connection.socket, {
        type: "queue", status: "waiting", entryCoins, gameType,
        deadlineAt: connection.queueDeadlineAt,
      });
      await this.scheduleNextAlarm();
      return;
    }

    const opponent = this.waiting.splice(opponentIndex, 1)[0];
    opponent.queueDeadlineAt = 0;
    connection.queueDeadlineAt = 0;
    const id = crypto.randomUUID();
    const table = entryCoins > 0 ? getPaidTable(entryCoins) : null;

    if (entryCoins > 0) {
      this.pendingUsers.add(opponent.user.id);
      this.pendingUsers.add(connection.user.id);
      try {
        this.ctx.storage.sql.exec(
          "INSERT INTO paid_room_recovery (room_id, entry_coins, status, created_at) VALUES (?, ?, 'reserving', ?)",
          id, entryCoins, new Date().toISOString(),
        );
        await this.accountStore().reserveMatch(id, opponent.user.id, connection.user.id, entryCoins);
        this.ctx.storage.sql.exec(
          "UPDATE paid_room_recovery SET status = 'active' WHERE room_id = ?",
          id,
        );
      } catch (error) {
        try {
          const recovery = await this.accountStore().settleMatch(id, null);
          if (["not-found", "settled", "refunded"].includes(recovery?.status)) {
            this.ctx.storage.sql.exec("DELETE FROM paid_room_recovery WHERE room_id = ?", id);
          } else {
            this.recoveryRetryAt = Date.now() + 30_000;
          }
        } catch {
          this.recoveryRetryAt = Date.now() + 30_000;
        }
        const code = error instanceof Error && error.message === "insufficient-balance"
          ? "match-balance-check-failed"
          : (error instanceof Error ? error.message : "match-reservation-failed");
        this.send(opponent.socket, { type: "error", code });
        this.send(connection.socket, { type: "error", code });
        await this.scheduleNextAlarm();
        return;
      } finally {
        this.pendingUsers.delete(opponent.user.id);
        this.pendingUsers.delete(connection.user.id);
      }
    }

    const initialChess = gameType === "chess" ? parseChessFen(START_CHESS_FEN) : null;
    const room = {
      id,
      gameType,
      board: initialChess ? chessBoardArray(initialChess) : Array(BOARD_SIZE * BOARD_SIZE).fill(""),
      chessFen: initialChess ? chessFen(initialChess) : null,
      chessHistory: initialChess ? [chessPositionKey(initialChess)] : [],
      currentMark: "X",
      status: "active",
      deadlineAt: gameType === "chess"
        ? getTurnDeadline(Date.now(), CHESS_TURN_TIMEOUT_MS)
        : getTurnDeadline(),
      lastMoveBy: null,
      entryCoins,
      prizeCoins: table?.prizeCoins || 0,
      feeCoins: table?.feeCoins || 0,
      players: {
        X: { connection: opponent, user: opponent.user, botControlled: opponent.away === true },
        O: { connection, user: connection.user, botControlled: connection.away === true },
      },
      settlementWinnerMark: null,
      finishReason: null,
      settlementRetryAt: 0,
      gameOverPayload: null,
      cleanupAt: 0,
      gameOverDelivered: { X: false, O: false },
    };

    opponent.roomId = id;
    opponent.mark = "X";
    connection.roomId = id;
    connection.mark = "O";
    this.rooms.set(id, room);
    await this.persistRoom(room);

    const paidInfo = entryCoins > 0
      ? { entryCoins, prizeCoins: table.prizeCoins, feeCoins: table.feeCoins }
      : { entryCoins: 0 };
    this.send(opponent.socket, {
      type: "match_found", roomId: id, gameType, mark: "X", opponent: connection.user.username, ...paidInfo,
    });
    this.send(connection.socket, {
      type: "match_found", roomId: id, gameType, mark: "O", opponent: opponent.user.username, ...paidInfo,
    });
    await this.scheduleNextAlarm();
    this.broadcastState(room);
  }

  async scheduleTurn(room) {
    const duration = room.gameType === "chess" ? CHESS_TURN_TIMEOUT_MS : undefined;
    room.deadlineAt = duration ? getTurnDeadline(Date.now(), duration) : getTurnDeadline();
    await this.persistRoom(room);
    await this.scheduleNextAlarm();
  }

  statePayload(room) {
    return {
      type: "state",
      roomId: room.id,
      gameType: room.gameType || "gomoku",
      board: room.board,
      ...(room.gameType === "chess" ? {
        fen: room.chessFen,
        claimableDrawReason: chessStatus(parseChessFen(room.chessFen), room.chessHistory || []).claimableDrawReason || null,
      } : {}),
      currentMark: room.currentMark,
      deadlineAt: room.deadlineAt,
      players: { X: room.players.X.user.username, O: room.players.O.user.username },
      computerControlled: {
        X: room.players.X.botControlled,
        O: room.players.O.botControlled,
      },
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
    if (room?.gameType === "chess") {
      return this.send(connection.socket, { type: "error", code: "wrong-game-move" });
    }
    if (!room || room.status !== "active") {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    if (!Number.isInteger(index) || index < 0 || index >= room.board.length) {
      return this.send(connection.socket, { type: "error", code: "invalid-cell" });
    }
    if (!connection.mark || connection.away || room.players[connection.mark]?.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    if (hasTurnExpired(room.deadlineAt, Date.now())) {
      await this.playComputerMove(room, room.currentMark, "timeout");
      return this.send(connection.socket, { type: "error", code: "turn-expired-auto-moved" });
    }
    if (connection.mark !== room.currentMark) {
      return this.send(connection.socket, { type: "error", code: "not-your-turn" });
    }
    if (room.board[index]) return this.send(connection.socket, { type: "error", code: "cell-occupied" });

    room.board[index] = connection.mark;
    room.lastMoveBy = { mark: connection.mark, actor: "player" };
    if (hasFive(room.board, index, connection.mark)) {
      return this.finish(room, connection.mark, "five-in-a-row");
    }
    if (isBoardFull(room.board)) return this.finish(room, null, "draw");

    room.currentMark = room.currentMark === "X" ? "O" : "X";
    await this.scheduleTurn(room);
    this.broadcastState(room);
  }

  async makeChessMove(connection, moveInput) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active" || room.gameType !== "chess") {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const mark = connection.mark;
    if (!mark || connection.away || room.players[mark]?.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    if (mark !== room.currentMark) return this.send(connection.socket, { type: "error", code: "not-your-turn" });
    if (hasTurnExpired(room.deadlineAt, Date.now())) {
      await this.playChessComputerMove(room, mark, "timeout");
      return this.send(connection.socket, { type: "error", code: "turn-expired-auto-moved" });
    }
    let result;
    try {
      result = applyLegalChessMove(room.chessFen || START_CHESS_FEN, moveInput);
    } catch (error) {
      const code = error instanceof Error && error.message === "illegal-chess-move"
        ? "illegal-chess-move" : "invalid-chess-move";
      return this.send(connection.socket, { type: "error", code });
    }
    room.chessFen = result.fen;
    room.board = result.board;
    room.chessHistory ||= [];
    const nextPosition = parseChessFen(room.chessFen);
    room.chessHistory.push(chessPositionKey(nextPosition));
    room.currentMark = result.currentMark;
    room.lastMoveBy = {
      mark, actor: "player", from: result.move.from, to: result.move.to, promotion: result.move.promotion,
    };
    const outcome = chessStatus(nextPosition, room.chessHistory);
    if (outcome.done) return this.finish(room, outcome.winnerMark, outcome.reason);
    await this.scheduleTurn(room);
    this.broadcastState(room);
  }

  async claimChessDraw(connection) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active" || room.gameType !== "chess" ||
        !connection.mark || connection.away || room.players[connection.mark]?.botControlled) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    if (connection.mark !== room.currentMark) {
      return this.send(connection.socket, { type: "error", code: "not-your-turn" });
    }
    if (hasTurnExpired(room.deadlineAt, Date.now())) {
      await this.playChessComputerMove(room, connection.mark, "timeout");
      return this.send(connection.socket, { type: "error", code: "turn-expired-auto-moved" });
    }
    const status = chessStatus(parseChessFen(room.chessFen || START_CHESS_FEN), room.chessHistory || []);
    if (!status.claimableDrawReason) {
      return this.send(connection.socket, { type: "error", code: "draw-not-claimable" });
    }
    await this.finish(room, null, status.claimableDrawReason);
  }

  async playChessComputerMove(room, mark, trigger = "away") {
    if (!room || room.status !== "active" || room.gameType !== "chess" || room.currentMark !== mark) return;
    if (room.players[mark]?.forfeited === true) {
      return this.finish(room, mark === "X" ? "O" : "X", "opponent-forfeit");
    }
    const result = chooseChessComputerMove(room.chessFen || START_CHESS_FEN, room.chessHistory || []);
    if (!result) {
      const outcome = chessStatus(room.chessFen || START_CHESS_FEN, room.chessHistory || []);
      return this.finish(room, outcome.winnerMark, outcome.reason || "stalemate");
    }
    room.chessFen = result.fen;
    room.board = result.board;
    room.chessHistory ||= [];
    const nextPosition = parseChessFen(room.chessFen);
    room.chessHistory.push(chessPositionKey(nextPosition));
    room.currentMark = result.currentMark;
    room.lastMoveBy = {
      mark, actor: "computer", trigger, from: result.move.from, to: result.move.to, promotion: result.move.promotion,
    };
    const outcome = chessStatus(nextPosition, room.chessHistory);
    if (outcome.done) return this.finish(room, outcome.winnerMark, outcome.reason);
    await this.scheduleTurn(room);
    this.broadcastState(room);
  }

  async playComputerMove(room, mark, trigger = "timeout") {
    if (!room || room.status !== "active" || room.currentMark !== mark) return;
    const index = chooseEasyMove(room.board);
    if (index < 0) return this.finish(room, null, "draw");

    room.board[index] = mark;
    room.lastMoveBy = { mark, actor: "computer", trigger };
    if (hasFive(room.board, index, mark)) return this.finish(room, mark, "five-in-a-row");
    if (isBoardFull(room.board)) return this.finish(room, null, "draw");

    room.currentMark = mark === "X" ? "O" : "X";
    await this.scheduleTurn(room);
    this.broadcastState(room);
  }

  async setAway(connection, away) {
    connection.away = away;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active" || !connection.mark) return;
    const player = room.players[connection.mark];
    if (!player || player.connection !== connection) return;

    player.botControlled = away;
    // Keep the current 25-second deadline; backgrounding must not grant extra time.
    await this.persistRoom(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async finish(room, winnerMark, reason, retrySettlement = false) {
    if (!room || (room.status !== "active" && !(retrySettlement && room.status === "settling"))) return;

    if (room.status === "active") {
      room.status = "settling";
      room.settlementWinnerMark = winnerMark;
      room.finishReason = reason;
    }
    room.settlementRetryAt = Date.now() + 1_000;
    await this.persistRoom(room);

    const winnerUserId = room.settlementWinnerMark
      ? room.players[room.settlementWinnerMark].user.id
      : null;
    let settlement = null;

    if (room.entryCoins > 0) {
      try {
        settlement = await this.accountStore().settleMatch(room.id, winnerUserId);
        if (!settlement || !["settled", "refunded"].includes(settlement.status)) {
          throw new Error("match-settlement-not-committed");
        }
      } catch {
        room.settlementRetryAt = Date.now() + 1_000;
        await this.persistRoom(room);
        for (const mark of ["X", "O"]) {
          this.send(room.players[mark].connection?.socket, { type: "error", code: "settlement-pending" });
        }
        await this.scheduleNextAlarm();
        return;
      }
      this.ctx.storage.sql.exec(
        "UPDATE paid_room_recovery SET status = ? WHERE room_id = ?",
        settlement.status === "refunded" ? "refunded" : "settled",
        room.id,
      );
    }

    room.status = "finished";
    room.settlementRetryAt = 0;
    room.cleanupAt = Date.now() + ROOM_HISTORY_MS;
    room.gameOverPayload = {
      type: "game_over",
      winnerMark: room.settlementWinnerMark,
      reason: room.finishReason,
      board: room.board,
      ...(room.gameType === "chess" ? { fen: room.chessFen } : {}),
      settlement: settlement ? {
        status: settlement.status,
        prizeCoins: settlement.prizeCoins || "0",
        feeCoins: settlement.feeCoins || "0",
      } : null,
    };
    room.gameOverDelivered = { X: false, O: false };
    for (const mark of ["X", "O"]) {
      const playerConnection = room.players[mark].connection;
      this.send(playerConnection?.socket, room.gameOverPayload);
      if (playerConnection) {
        playerConnection.roomId = null;
        playerConnection.mark = null;
      }
      room.players[mark].connection = null;
    }
    await this.persistRoom(room);
    await this.scheduleNextAlarm();
  }

  async resign(connection) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const mark = connection.mark;
    if (!room || room.status !== "active" || !mark) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const player = room.players[mark];
    if (!player || player.connection !== connection || connection.away || player.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    await this.finish(room, mark === "X" ? "O" : "X", "resignation");
  }

  async leave(connection, reason) {
    this.waiting = this.waiting.filter((item) => item.socket !== connection.socket);
    connection.queueDeadlineAt = 0;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active" && connection.mark) {
      const player = room.players[connection.mark];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.connection = null;
        await this.persistRoom(room);
        this.broadcastState(room);
        await this.scheduleNextAlarm();
      }
    }
    connection.roomId = null;
    connection.mark = null;
    this.send(connection.socket, { type: "left", reason });
    await this.scheduleNextAlarm();
  }

  async onClose(socket) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    this.connections.delete(socket);
    this.waiting = this.waiting.filter((item) => item.socket !== socket);
    connection.queueDeadlineAt = 0;

    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active" && connection.mark) {
      const player = room.players[connection.mark];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.connection = null;
        connection.roomId = null;
        connection.mark = null;
        await this.persistRoom(room);
        this.broadcastState(room);
        await this.scheduleNextAlarm();
      }
    }
    await this.scheduleNextAlarm();
  }
}
