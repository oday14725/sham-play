import { DurableObject } from "cloudflare:workers";
import { BOARD_SIZE, chooseEasyMove, hasFive, isBoardFull } from "./game-rules.js";
import { getPaidTable } from "./game-tables.js";
import {
  getMatchQueueDeadline, getTurnDeadline, hasMatchQueueExpired, hasTurnExpired,
  MATCH_QUEUE_TIMEOUT_MS,
} from "./game-timing.js";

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
      created_at TEXT NOT NULL,
      player_x_id TEXT NOT NULL DEFAULT '',
      player_o_id TEXT NOT NULL DEFAULT '',
      reservation_x_id TEXT NOT NULL DEFAULT '',
      reservation_o_id TEXT NOT NULL DEFAULT ''
    )`);
    const recoveryColumns = this.rows("PRAGMA table_info(paid_room_recovery)").map((column) => column.name);
    for (const [name, definition] of [
      ["player_x_id", "TEXT NOT NULL DEFAULT ''"],
      ["player_o_id", "TEXT NOT NULL DEFAULT ''"],
      ["reservation_x_id", "TEXT NOT NULL DEFAULT ''"],
      ["reservation_o_id", "TEXT NOT NULL DEFAULT ''"],
    ]) {
      if (!recoveryColumns.includes(name)) this.ctx.storage.sql.exec(`ALTER TABLE paid_room_recovery ADD COLUMN ${name} ${definition}`);
    }
    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS game_rooms (
      room_id TEXT PRIMARY KEY,
      room_json TEXT NOT NULL,
      updated_at TEXT NOT NULL
    )`);
    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS queued_players (
      user_id TEXT PRIMARY KEY,
      username TEXT NOT NULL,
      avatar_updated_at TEXT NOT NULL DEFAULT '',
      entry_coins INTEGER NOT NULL,
      game_type TEXT NOT NULL DEFAULT 'gomoku',
      reservation_id TEXT NOT NULL DEFAULT '',
      joined_at TEXT NOT NULL
    )`);
    const queueColumns = this.rows("PRAGMA table_info(queued_players)");
    if (!queueColumns.some((column) => column.name === "reservation_id")) {
      this.ctx.storage.sql.exec("ALTER TABLE queued_players ADD COLUMN reservation_id TEXT NOT NULL DEFAULT ''");
    }
    if (!queueColumns.some((column) => column.name === "game_type")) {
      this.ctx.storage.sql.exec("ALTER TABLE queued_players ADD COLUMN game_type TEXT NOT NULL DEFAULT 'gomoku'");
    }

    this.ctx.blockConcurrencyWhile(async () => {
      await this.restoreRooms();
      await this.restoreQueue();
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
      currentMark: room.currentMark,
      status: room.status,
      deadlineAt: room.deadlineAt,
      lastMoveBy: room.lastMoveBy,
      entryCoins: room.entryCoins,
      prizeCoins: room.prizeCoins,
      feeCoins: room.feeCoins,
      players: {
        X: { user: room.players.X.user, botControlled: room.players.X.botControlled, forfeited: room.players.X.forfeited === true },
        O: { user: room.players.O.user, botControlled: room.players.O.botControlled, forfeited: room.players.O.forfeited === true },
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
        if (saved.gameType && saved.gameType !== "gomoku") {
          // Remove obsolete non-Gomoku rooms. Paid reservations are recovered and refunded below.
          this.ctx.storage.sql.exec("DELETE FROM game_rooms WHERE room_id = ?", row.room_id);
          continue;
        }
        const room = {
          ...saved,
          gameType: "gomoku",
          timer: null,
          players: {
            X: {
              user: saved.players.X.user,
              connection: null,
              botControlled: saved.players.X.forfeited === true || saved.status !== "finished",
              forfeited: saved.players.X.forfeited === true,
            },
            O: {
              user: saved.players.O.user,
              connection: null,
              botControlled: saved.players.O.forfeited === true || saved.status !== "finished",
              forfeited: saved.players.O.forfeited === true,
            },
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

  async restoreQueue() {
    for (const row of this.rows(
      "SELECT user_id, username, avatar_updated_at, entry_coins, game_type, reservation_id FROM queued_players ORDER BY joined_at ASC",
    )) {
      if (row.game_type !== "gomoku" || this.findRoomForUser(row.user_id)) {
        await this.deleteQueueEntry(row.user_id);
        continue;
      }
      if (this.waiting.some((item) => item.user?.id === row.user_id)) continue;

      const queuedConnection = {
        socket: null,
        user: { id: row.user_id, username: row.username, avatarUpdatedAt: row.avatar_updated_at || "" },
        authenticated: true,
        entryCoins: Number(row.entry_coins) || 0,
        gameType: "gomoku",
        queueReservationId: row.reservation_id || "",
        away: true,
      };
      if (queuedConnection.entryCoins > 0) {
        if (!queuedConnection.queueReservationId) queuedConnection.queueReservationId = crypto.randomUUID();
        try {
          // Persist the reservation ID before asking AccountStore to debit;
          // a restart can then safely retry the same idempotent reservation.
          await this.persistQueueEntry(queuedConnection);
          await this.accountStore().reserveMatchEntry(
            queuedConnection.queueReservationId,
            row.user_id,
            queuedConnection.entryCoins,
          );
        } catch {
          // Keep the durable queue row. The next authenticated reconnect retries
          // this same reservation ID instead of orphaning a possibly-debited entry.
        }
      }
      this.waiting.push(queuedConnection);
    }
  }

  async persistQueueEntry(connection) {
    if (!connection?.user?.id) return;
    this.ctx.storage.sql.exec(
      `INSERT INTO queued_players (user_id, username, avatar_updated_at, entry_coins, game_type, reservation_id, joined_at)
       VALUES (?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(user_id) DO UPDATE SET
         username = excluded.username,
         avatar_updated_at = excluded.avatar_updated_at,
         entry_coins = excluded.entry_coins,
         game_type = excluded.game_type,
         reservation_id = excluded.reservation_id`,
      connection.user.id,
      connection.user.username,
      connection.user.avatarUpdatedAt || "",
      Number(connection.entryCoins) || 0,
      "gomoku",
      connection.queueReservationId || "",
      new Date().toISOString(),
    );
  }
  async deleteQueueEntry(userId) {
    if (!userId) return;
    this.ctx.storage.sql.exec("DELETE FROM queued_players WHERE user_id = ?", userId);
  }

  async recoverStrandedPaidRooms() {
    const stranded = this.rows(
      "SELECT room_id, status, player_x_id, player_o_id, reservation_x_id, reservation_o_id FROM paid_room_recovery WHERE status IN ('reserving','active')",
    );
    let retryNeeded = false;

    for (const item of stranded) {
      const room = this.rooms.get(item.room_id);
      // A paid match with a durable room is live and its two stakes remain committed.
      if (item.status === "active" && room) continue;

      try {
        // If a paid_matches row exists, this refunds both committed stakes.
        // If creation had not reached AccountStore yet, the individual queue holds
        // are released below instead. Both calls are idempotent.
        const settlement = await this.accountStore().settleMatch(item.room_id, null);
        const entries = [
          [item.reservation_x_id, item.player_x_id],
          [item.reservation_o_id, item.player_o_id],
        ];
        for (const [reservationId, userId] of entries) {
          if (reservationId && userId) {
            await this.accountStore().releaseMatchEntry(reservationId, userId);
          }
          if (userId) {
            this.waiting = this.waiting.filter((queued) => queued.user?.id !== userId);
            await this.deleteQueueEntry(userId);
          }
        }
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
    let queueRefundRetry = false;

    for (const room of Array.from(this.rooms.values())) {
      if (room.status === "active" && hasTurnExpired(room.deadlineAt, now)) {
        const mark = room.currentMark;
        const player = room.players[mark];
        await this.playComputerMove(room, mark, player.botControlled ? "away" : "timeout");
      } else if (room.status === "settling" && room.settlementRetryAt <= now) {
        await this.finish(room, room.settlementWinnerMark, room.finishReason, true);
      } else if (room.status === "finished" && room.cleanupAt > 0 && room.cleanupAt <= now) {
        await this.deleteRoom(room.id);
      }
    }

    // A paid queue hold is temporary. If a match has not started within one
    // minute, return the entry to the player and stop the stale queue entry.
    const queuedPaidPlayers = this.rows(
      "SELECT user_id, reservation_id, joined_at FROM queued_players WHERE entry_coins > 0",
    );
    for (const queued of queuedPaidPlayers) {
      if (!hasMatchQueueExpired(queued.joined_at, now, MATCH_QUEUE_TIMEOUT_MS)) continue;
      try {
        if (queued.reservation_id) {
          await this.accountStore().releaseMatchEntry(queued.reservation_id, queued.user_id);
        }
        const queuedConnection = this.waiting.find((item) => item.user?.id === queued.user_id);
        this.waiting = this.waiting.filter((item) => item.user?.id !== queued.user_id);
        if (queuedConnection) queuedConnection.queueReservationId = "";
        await this.deleteQueueEntry(queued.user_id);
        this.send(queuedConnection?.socket, { type: "error", code: "match-not-found-refunded" });
      } catch {
        queueRefundRetry = true;
      }
    }

    if (queueRefundRetry) this.recoveryRetryAt = Date.now() + 30_000;
    await this.scheduleNextAlarm();
  }

  async scheduleNextAlarm() {
    const deadlines = [];
    const now = Date.now();
    for (const room of this.rooms.values()) {
      if (room.status === "active" && Number.isFinite(room.deadlineAt)) deadlines.push(room.deadlineAt);
      if (room.status === "settling" && room.settlementRetryAt > 0) deadlines.push(room.settlementRetryAt);
      if (room.status === "finished" && room.cleanupAt > 0) deadlines.push(room.cleanupAt);
    }
    const paidQueueRows = this.rows("SELECT joined_at FROM queued_players WHERE entry_coins > 0");
    for (const row of paidQueueRows) {
      const deadline = getMatchQueueDeadline(row.joined_at);
      if (deadline !== null && deadline > now) deadlines.push(deadline);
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
    if (request.method === "POST" && url.pathname === "/internal/leave") {
      const userId = request.headers.get("X-User-Id") || "";
      if (!/^[a-f0-9-]{36}$/i.test(userId)) {
        return new Response(JSON.stringify({ error: "invalid-user" }), {
          status: 400,
          headers: { "Content-Type": "application/json; charset=utf-8" },
        });
      }
      await this.leaveUser(userId, "app-closed");
      return new Response(JSON.stringify({ ok: true }), {
        headers: { "Content-Type": "application/json; charset=utf-8" },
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
      queueReservationId: "",
      away: false,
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
    const matches = Array.from(this.rooms.values()).filter((room) => {
      const mark = room.players.X.user.id === userId
        ? "X"
        : room.players.O.user.id === userId ? "O" : null;
      return Boolean(mark && room.players[mark].forfeited !== true);
    });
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
      opponentId: room.players[opponentMark].user.id,
      opponentAvatarUpdatedAt: room.players[opponentMark].user.avatarUpdatedAt || "",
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

      connection.user = {
        id: user.id,
        username: user.username,
        avatarUpdatedAt: user.avatarUpdatedAt || "",
      };
      connection.sessionToken = message.token;
      connection.authenticated = true;
      const existingRoom = this.findRoomForUser(user.id);
      const existingQueue = existingRoom
        ? null
        : this.waiting.find((item) => item.user?.id === user.id) || null;
      this.send(socket, {
        type: "authenticated",
        username: user.username,
        supportedGames: ["gomoku"],
        resumed: !!existingRoom || !!existingQueue,
      });
      if (existingRoom) {
        await this.attachToExistingMatch(connection, existingRoom);
      } else if (existingQueue) {
        const queueIndex = this.waiting.indexOf(existingQueue);
        if (existingQueue.socket && existingQueue.socket !== socket) {
          this.send(existingQueue.socket, { type: "error", code: "replaced-by-new-session" });
          this.close(existingQueue.socket, 1000, "replaced-by-resumed-queue");
        }
        connection.entryCoins = existingQueue.entryCoins;
        connection.gameType = existingQueue.gameType || "gomoku";
        connection.queueReservationId = existingQueue.queueReservationId || "";
        this.waiting[queueIndex] = connection;
        await this.persistQueueEntry(connection);
        // Re-run the matcher so two returning players can meet immediately.
        await this.findMatch(connection, connection.entryCoins, connection.gameType);
      }
      return;
    }

    if (message.type === "find_match" || message.type === "move") {
      try {
        await this.accountStore().me(connection.sessionToken);
      } catch {
        this.send(socket, { type: "error", code: "unauthorized" });
        return this.close(socket, 1008, "unauthorized");
      }
    }
    if (message.type === "find_match") {
      return this.findMatch(connection, Number(message.entryCoins || 0), message.gameType || "gomoku");
    }
    if (message.type === "move") return this.makeMove(connection, message.index);
    if (message.type === "away") return this.setAway(connection, true);
    if (message.type === "resume") return this.setAway(connection, false);
    if (message.type === "leave") return this.leave(connection, "left-match");
    if (message.type === "game_over_received") return this.acknowledgeGameOver(connection, message.roomId);
    this.send(socket, { type: "error", code: "unknown-action" });
  }

  async findMatch(connection, entryCoins = 0, gameType = "gomoku") {
    const userId = connection.user?.id;
    if (!connection.authenticated || !userId) return;
    if (this.pendingUsers.has(userId)) {
      return this.send(connection.socket, { type: "error", code: "already-in-match" });
    }
    this.pendingUsers.add(userId);
    try {
      return await this.findMatchInternal(connection, entryCoins, gameType);
    } finally {
      this.pendingUsers.delete(userId);
    }
  }

  async findMatchInternal(connection, entryCoins = 0, gameType = "gomoku") {
    if (!connection.authenticated) return;
    if (gameType !== "gomoku") {
      return this.send(connection.socket, { type: "error", code: "invalid-game-type" });
    }
    connection.gameType = gameType;
    if (connection.roomId) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    const userId = connection.user.id;
    const activeForUser = Array.from(this.rooms.values()).some((room) =>
        room.status !== "finished" && (
          (room.players.X.user.id === userId && room.players.X.forfeited !== true) ||
          (room.players.O.user.id === userId && room.players.O.forfeited !== true)
        ),
      );
    if (activeForUser) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    if (!Number.isInteger(entryCoins) || (entryCoins !== 0 && !getPaidTable(entryCoins))) {
      return this.send(connection.socket, { type: "error", code: "invalid-match-table" });
    }
    if (entryCoins > 0 && this.env.PAID_MATCHES_ENABLED !== "true") {
      return this.send(connection.socket, { type: "error", code: "paid-matches-disabled" });
    }

    // Reuse a queued reservation when reconnecting on the same table. Changing
    // tables explicitly releases the previous hold before creating a new one.
    const existingQueueIndex = this.waiting.findIndex((item) => item.user?.id === userId);
    if (existingQueueIndex >= 0) {
      const previous = this.waiting[existingQueueIndex];
      const sameQueue = previous.entryCoins === entryCoins &&
        (previous.gameType || "gomoku") === gameType;
      this.waiting.splice(existingQueueIndex, 1);
      if (sameQueue) {
        if (previous !== connection) {
          connection.queueReservationId = previous.queueReservationId || "";
          if (previous.socket && previous.socket !== connection.socket) {
            this.send(previous.socket, { type: "error", code: "replaced-by-new-session" });
            this.close(previous.socket, 1000, "replaced-by-new-session");
          }
        }
      } else {
        if (previous.queueReservationId) {
          await this.accountStore().releaseMatchEntry(previous.queueReservationId, userId);
        }
        await this.deleteQueueEntry(userId);
        connection.queueReservationId = "";
        if (previous.socket && previous.socket !== connection.socket) {
          this.send(previous.socket, { type: "error", code: "replaced-by-new-session" });
          this.close(previous.socket, 1000, "replaced-by-new-session");
        }
      }
    }

    connection.entryCoins = entryCoins;
    connection.gameType = gameType;

    // The authoritative balance check and debit happen before this user can
    // be put into the opponent search queue.
    if (entryCoins > 0) {
      if (!connection.queueReservationId) connection.queueReservationId = crypto.randomUUID();
      try {
        await this.persistQueueEntry(connection);
        await this.accountStore().reserveMatchEntry(
          connection.queueReservationId,
          userId,
          entryCoins,
        );
      } catch (error) {
        this.waiting = this.waiting.filter((item) => item.user?.id !== userId);
        await this.deleteQueueEntry(userId);
        connection.queueReservationId = "";
        const code = error instanceof Error && error.message === "insufficient-balance"
          ? "match-balance-check-failed"
          : (error instanceof Error ? error.message : "match-reservation-failed");
        this.send(connection.socket, { type: "error", code });
        return;
      }
    } else if (connection.queueReservationId) {
      await this.accountStore().releaseMatchEntry(connection.queueReservationId, userId);
      connection.queueReservationId = "";
    }

    const opponentIndex = this.waiting.findIndex((item) =>
      item.socket?.readyState === 1 && item.user?.id !== userId &&
      !this.pendingUsers.has(item.user?.id) &&
      item.entryCoins === entryCoins && (item.gameType || "gomoku") === gameType,
    );
    if (opponentIndex < 0) {
      if (!this.waiting.some((item) => item.user?.id === userId)) {
        this.waiting.push(connection);
      }
      await this.persistQueueEntry(connection);
      this.send(connection.socket, { type: "queue", status: "waiting", entryCoins, gameType });
      if (entryCoins > 0) await this.scheduleNextAlarm();
      return;
    }

    const opponent = this.waiting[opponentIndex];
    const id = crypto.randomUUID();
    const table = entryCoins > 0 ? getPaidTable(entryCoins) : null;

    if (entryCoins > 0) {
      if (!opponent.queueReservationId || !connection.queueReservationId) {
        this.pendingUsers.add(opponent.user.id);
        this.ctx.storage.sql.exec(
          "INSERT INTO paid_room_recovery (room_id, entry_coins, status, created_at, player_x_id, player_o_id, reservation_x_id, reservation_o_id) VALUES (?, ?, 'reserving', ?, ?, ?, ?, ?)",
          id, entryCoins, new Date().toISOString(), opponent.user.id, userId,
          opponent.queueReservationId || "", connection.queueReservationId || "",
        );
        let refundFailed = false;
        try {
          if (opponent.queueReservationId) {
            await this.accountStore().releaseMatchEntry(opponent.queueReservationId, opponent.user.id);
          }
          if (connection.queueReservationId) {
            await this.accountStore().releaseMatchEntry(connection.queueReservationId, userId);
          }
        } catch {
          refundFailed = true;
        }
        this.waiting = this.waiting.filter((item) => item.user?.id !== opponent.user.id && item.user?.id !== userId);
        await this.deleteQueueEntry(opponent.user.id);
        await this.deleteQueueEntry(userId);
        opponent.queueReservationId = "";
        connection.queueReservationId = "";
        if (refundFailed) {
          this.recoveryRetryAt = Date.now() + 30_000;
        } else {
          this.ctx.storage.sql.exec("DELETE FROM paid_room_recovery WHERE room_id = ?", id);
        }
        this.pendingUsers.delete(opponent.user.id);
        this.send(opponent.socket, { type: "error", code: "match-entry-unavailable" });
        this.send(connection.socket, { type: "error", code: "match-entry-unavailable" });
        await this.scheduleNextAlarm();
        return;
      }
      this.pendingUsers.add(opponent.user.id);
      this.pendingUsers.add(userId);
      try {
        // This recovery marker is written before the two queue holds are
        // converted into a match, so a DO restart can always refund them.
        this.ctx.storage.sql.exec(
          "INSERT INTO paid_room_recovery (room_id, entry_coins, status, created_at, player_x_id, player_o_id, reservation_x_id, reservation_o_id) VALUES (?, ?, 'reserving', ?, ?, ?, ?, ?)",
          id, entryCoins, new Date().toISOString(), opponent.user.id, userId,
          opponent.queueReservationId, connection.queueReservationId,
        );
        await this.accountStore().createPaidMatchFromEntries(
          id,
          opponent.user.id,
          userId,
          entryCoins,
          opponent.queueReservationId,
          connection.queueReservationId,
        );
        this.ctx.storage.sql.exec(
          "UPDATE paid_room_recovery SET status = 'active' WHERE room_id = ?",
          id,
        );
      } catch (error) {
        let recoveryFailed = false;
        try {
          await this.accountStore().settleMatch(id, null);
          await this.accountStore().releaseMatchEntry(opponent.queueReservationId, opponent.user.id);
          await this.accountStore().releaseMatchEntry(connection.queueReservationId, userId);
        } catch {
          recoveryFailed = true;
        }
        this.waiting = this.waiting.filter((item) => item.user?.id !== opponent.user.id && item.user?.id !== userId);
        await this.deleteQueueEntry(opponent.user.id);
        await this.deleteQueueEntry(userId);
        opponent.queueReservationId = "";
        connection.queueReservationId = "";
        if (recoveryFailed) {
          this.recoveryRetryAt = Date.now() + 30_000;
        } else {
          this.ctx.storage.sql.exec("DELETE FROM paid_room_recovery WHERE room_id = ?", id);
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
      }
    }

    const matchedOpponentIndex = this.waiting.findIndex((item) => item.user?.id === opponent.user.id);
    if (matchedOpponentIndex >= 0) this.waiting.splice(matchedOpponentIndex, 1);
    await this.deleteQueueEntry(opponent.user.id);
    await this.deleteQueueEntry(userId);
    opponent.queueReservationId = "";
    connection.queueReservationId = "";

    const room = {
      id,
      gameType: "gomoku",
      board: Array(BOARD_SIZE * BOARD_SIZE).fill(""),
      currentMark: "X",
      status: "active",
      deadlineAt: getTurnDeadline(),
      lastMoveBy: null,
      entryCoins,
      prizeCoins: table?.prizeCoins || 0,
      feeCoins: table?.feeCoins || 0,
      players: {
        X: { connection: opponent, user: opponent.user, botControlled: opponent.away === true, forfeited: false },
        O: { connection, user: connection.user, botControlled: connection.away === true, forfeited: false },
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
      type: "match_found",
      roomId: id,
      gameType,
      mark: "X",
      opponent: connection.user.username,
      opponentId: connection.user.id,
      opponentAvatarUpdatedAt: connection.user.avatarUpdatedAt || "",
      ...paidInfo,
    });
    this.send(connection.socket, {
      type: "match_found",
      roomId: id,
      gameType,
      mark: "O",
      opponent: opponent.user.username,
      opponentId: opponent.user.id,
      opponentAvatarUpdatedAt: opponent.user.avatarUpdatedAt || "",
      ...paidInfo,
    });
    await this.scheduleNextAlarm();
    this.broadcastState(room);
  }
  async scheduleTurn(room) {
    room.deadlineAt = getTurnDeadline();
    await this.persistRoom(room);
    await this.scheduleNextAlarm();
  }

  statePayload(room) {
    return {
      type: "state",
      roomId: room.id,
      gameType: room.gameType || "gomoku",
      board: room.board,
      currentMark: room.currentMark,
      deadlineAt: room.deadlineAt,
      players: { X: room.players.X.user.username, O: room.players.O.user.username },
      playerIds: { X: room.players.X.user.id, O: room.players.O.user.id },
      playerAvatarVersions: {
        X: room.players.X.user.avatarUpdatedAt || "",
        O: room.players.O.user.avatarUpdatedAt || "",
      },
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

  async playComputerMove(room, mark, trigger = "timeout") {
    if (!room || room.status !== "active" || room.currentMark !== mark) return;
    if (room.players[mark]?.forfeited === true) {
      const winnerMark = mark === "X" ? "O" : "X";
      return this.finish(room, winnerMark, "opponent-forfeit");
    }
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
    // Keep the current 15-second deadline; backgrounding must not grant extra time.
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

  async leave(connection, reason) {
    if (connection.user?.id) await this.leaveUser(connection.user.id, reason, connection);
    connection.roomId = null;
    connection.mark = null;
    this.send(connection.socket, { type: "left", reason });
  }

  async leaveUser(userId, reason = "left-match", sourceConnection = null) {
    if (!userId) return;

    const queuedConnection = this.waiting.find((item) => item.user?.id === userId);
    const queuedRow = this.rows(
      "SELECT reservation_id FROM queued_players WHERE user_id = ?",
      userId,
    )[0];
    const reservationId = queuedRow?.reservation_id || queuedConnection?.queueReservationId ||
      sourceConnection?.queueReservationId || "";

    // A user who cancels while waiting gets the full entry back. If a match has
    // already started this reservation is committed, so releaseMatchEntry is a no-op.
    if (reservationId) {
      await this.accountStore().releaseMatchEntry(reservationId, userId);
    }
    if (queuedConnection) queuedConnection.queueReservationId = "";
    if (sourceConnection) sourceConnection.queueReservationId = "";
    this.waiting = this.waiting.filter((item) => item.user?.id !== userId);
    await this.deleteQueueEntry(userId);
    await this.scheduleNextAlarm();

    // Also mark a player as departed while a finished/settling result is still
    // awaiting delivery, so the Leave button can never restore that same room.
    const room = this.findRoomForUser(userId);
    if (!room) return;
    const mark = room.players.X.user.id === userId ? "X" : "O";
    const player = room.players[mark];
    player.forfeited = true;
    player.botControlled = true;
    const playerConnection = player.connection;
    if (playerConnection) {
      playerConnection.roomId = null;
      playerConnection.mark = null;
      if (playerConnection !== sourceConnection) {
        this.send(playerConnection.socket, { type: "left", reason });
      }
    }
    player.connection = null;
    if (sourceConnection) {
      sourceConnection.roomId = null;
      sourceConnection.mark = null;
    }
    if (room.status === "active" &&
        room.players.X.forfeited === true && room.players.O.forfeited === true) {
      await this.finish(room, null, "double-forfeit");
      return;
    }
    await this.persistRoom(room);
    if (room.status === "active") {
      this.broadcastState(room);
      await this.scheduleNextAlarm();
    }
  }

  async onClose(socket) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    this.connections.delete(socket);
    const queueIndex = this.waiting.indexOf(connection);
    if (queueIndex >= 0) {
      // A broken socket is not an explicit cancellation; reconnect restores the queue.
      connection.socket = null;
      await this.persistQueueEntry(connection);
      return;
    }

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
  }
}
