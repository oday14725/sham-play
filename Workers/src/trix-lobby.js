import { DurableObject } from "cloudflare:workers";
import {
  applyTrixTimeout, createTrixGame, passTrixTurn,
  playTrixCard, resolveTrixDoubleChoice, selectTrixContract, trixStateForPlayer,
} from "./trix-engine.js";
import { hasTurnExpired, MATCHMAKING_TIMEOUT_MS } from "./game-timing.js";
import { getPaidTable } from "./game-tables.js";

const ROOM_HISTORY_MS = 7 * 24 * 60 * 60 * 1000;
const MAX_MESSAGE_LENGTH = 2048;

export class TrixLobby extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.ctx = ctx;
    this.env = env;
    this.waiting = [];
    this.connections = new Map();
    this.rooms = new Map();
    this.pendingUsers = new Set();
    this.recoveryRetryAt = 0;
    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS trix_rooms (
      room_id TEXT PRIMARY KEY, room_json TEXT NOT NULL, updated_at TEXT NOT NULL
    )`);
    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS trix_paid_room_recovery (
      room_id TEXT PRIMARY KEY,
      status TEXT NOT NULL CHECK(status IN ('reserving','active','settled','refunded')),
      created_at TEXT NOT NULL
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

  snapshot(room) {
    return {
      id: room.id, status: room.status, entryCoins: room.entryCoins,
      prizeCoins: room.prizeCoins, feeCoins: room.feeCoins, state: room.state,
      winnerIndex: room.winnerIndex ?? null, finishReason: room.finishReason ?? null,
      settlementRetryAt: room.settlementRetryAt || 0,
      gameOverPayload: room.gameOverPayload || null, cleanupAt: room.cleanupAt || 0,
      gameOverDelivered: room.gameOverDelivered || [false, false, false, false],
      players: room.players.map((player) => ({
        user: player.user, botControlled: player.botControlled, resigned: player.resigned === true,
      })),
    };
  }

  async persistRoom(room) {
    this.ctx.storage.sql.exec(
      `INSERT INTO trix_rooms (room_id, room_json, updated_at) VALUES (?, ?, ?)
       ON CONFLICT(room_id) DO UPDATE SET room_json = excluded.room_json, updated_at = excluded.updated_at`,
      room.id, JSON.stringify(this.snapshot(room)), new Date().toISOString(),
    );
  }

  async restoreRooms() {
    for (const row of this.rows("SELECT room_id, room_json FROM trix_rooms")) {
      try {
        const saved = JSON.parse(row.room_json);
        const room = {
          ...saved,
          players: saved.players.map((player) => ({
            ...player, connection: null,
            botControlled: saved.status === "active" || saved.status === "settling",
          })),
        };
        this.rooms.set(room.id, room);
        if (room.status === "active") await this.persistRoom(room);
      } catch {
        this.ctx.storage.sql.exec("DELETE FROM trix_rooms WHERE room_id = ?", row.room_id);
      }
    }
  }

  async recoverStrandedPaidRooms() {
    let retryNeeded = false;
    for (const item of this.rows(
      "SELECT room_id, status FROM trix_paid_room_recovery WHERE status IN ('reserving','active')",
    )) {
      if (item.status === "active" && this.rooms.has(item.room_id)) continue;
      try {
        const settlement = await this.accountStore().settleTrixMatch(item.room_id, null);
        const status = settlement?.status === "settled" ? "settled" : "refunded";
        this.ctx.storage.sql.exec(
          "UPDATE trix_paid_room_recovery SET status = ? WHERE room_id = ?",
          status, item.room_id,
        );
      } catch {
        retryNeeded = true;
      }
    }
    this.recoveryRetryAt = retryNeeded ? Date.now() + 30000 : 0;
  }

  async fetch(request) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/internal/active-match") {
      const userId = url.searchParams.get("userId");
      if (!userId || userId.length > 128) return Response.json({ error: "invalid-user" }, { status: 400 });
      const room = this.findRoomForUser(userId);
      const queued = this.pendingUsers.has(userId) ||
        this.waiting.some((item) => item.user?.id === userId);
      return Response.json({ active: !!room || queued, gameType: queued ? "trix" : room ? "trix" : null });
    }
    if (request.method !== "GET" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("WebSocket upgrade required", { status: 426 });
    }
    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];
    server.accept();
    const connection = {
      socket: server, user: null, authenticated: false, roomId: null,
      seat: null, entryCoins: 0, away: false, queueDeadlineAt: 0,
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
      room.players.some((player) => player.user.id === userId),
    );
    return matches.find((room) => room.status === "active" || room.status === "settling") ||
      matches.find((room) => room.status === "finished" &&
        room.gameOverDelivered[room.players.findIndex((player) => player.user.id === userId)] !== true) || null;
  }

  async onMessage(socket, raw) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    if (typeof raw !== "string" || raw.length > MAX_MESSAGE_LENGTH) {
      return this.close(socket, 1009, "message-too-large");
    }
    let message;
    try { message = JSON.parse(raw); }
    catch {
      this.send(socket, { type: "error", code: "invalid-message" });
      return;
    }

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
      const room = this.findRoomForUser(user.id);
      if (!room && this.env.GAME_LOBBY) {
        try {
          const gameId = this.env.GAME_LOBBY.idFromName("sham-play-public-lobby-v1");
          const gameLobby = this.env.GAME_LOBBY.get(gameId);
          const activeResponse = await gameLobby.fetch(new Request(
            `https://internal/active-match?userId=${encodeURIComponent(user.id)}`,
          ));
          const active = await activeResponse.json();
          if (active.active === true) {
            this.send(socket, {
              type: "error", code: "already-in-match",
              activeGameType: active.gameType || "gomoku",
            });
            return;
          }
        } catch {
          this.send(socket, { type: "error", code: "game-state-unavailable" });
          return;
        }
      }
      connection.user = { id: user.id, username: user.username };
      connection.authenticated = true;
      this.send(socket, {
        type: "authenticated", username: user.username,
        supportedGames: ["trix"], resumed: !!room, activeGameType: room ? "trix" : null,
      });
      if (room) await this.attachExisting(connection, room);
      return;
    }

    if (message.type === "find_match") return this.findMatch(connection, Number(message.entryCoins || 0));
    if (message.type === "select_contract") return this.applyTurnAction(connection, "select", message.contract);
    if (message.type === "move") return this.applyTurnAction(connection, "move", message.card);
    if (message.type === "pass") return this.applyTurnAction(connection, "pass");
    if (message.type === "double") return this.applyTurnAction(connection, "double", message.cards || []);
    if (message.type === "away") return this.setAway(connection, true);
    if (message.type === "resume") return this.setAway(connection, false);
    if (message.type === "leave") return this.leave(connection);
    if (message.type === "resign") return this.resign(connection);
    if (message.type === "game_over_received") return this.acknowledgeGameOver(connection, message.roomId);
    this.send(socket, { type: "error", code: "unknown-action" });
  }

  async findMatch(connection, entryCoins = 0) {
    if (!connection.authenticated) return;
    if (connection.roomId) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    if (!Number.isInteger(entryCoins) || (entryCoins !== 0 && !getPaidTable(entryCoins))) {
      return this.send(connection.socket, { type: "error", code: "invalid-match-table" });
    }
    if (entryCoins > 0 && this.env.PAID_MATCHES_ENABLED !== "true") {
      return this.send(connection.socket, { type: "error", code: "paid-matches-disabled" });
    }
    const userId = connection.user.id;
    const activeForUser = this.pendingUsers.has(userId) ||
      Array.from(this.rooms.values()).some((room) =>
        room.status !== "finished" && room.players.some((player) => player.user.id === userId),
      );
    if (activeForUser) return this.send(connection.socket, { type: "error", code: "already-in-match" });

    const now = Date.now();
    const expired = [];
    this.waiting = this.waiting.filter((item) => {
      if (item.queueDeadlineAt > 0 && item.queueDeadlineAt <= now) {
        expired.push(item);
        item.queueDeadlineAt = 0;
        return false;
      }
      return item.socket.readyState === 1;
    });
    for (const item of expired) {
      this.send(item.socket, { type: "queue_timeout", gameType: "trix", entryCoins: item.entryCoins || 0 });
    }

    const same = this.waiting.find((item) => item.socket === connection.socket && item.entryCoins === entryCoins);
    if (same) {
      this.send(connection.socket, {
        type: "queue", status: "waiting", gameType: "trix", entryCoins,
        deadlineAt: same.queueDeadlineAt, playersNeeded: 4,
      });
      return;
    }

    const replaced = this.waiting.filter((item) => item.user?.id === userId && item.socket !== connection.socket);
    this.waiting = this.waiting.filter((item) =>
      item.socket.readyState === 1 && item.user?.id !== userId,
    );
    for (const old of replaced) this.send(old.socket, { type: "error", code: "replaced-by-new-session" });

    const group = this.waiting.filter((item) =>
      item.socket.readyState === 1 && item.user?.id !== userId && item.entryCoins === entryCoins,
    ).slice(0, 3);

    if (group.length < 3) {
      connection.entryCoins = entryCoins;
      connection.queueDeadlineAt = Date.now() + MATCHMAKING_TIMEOUT_MS;
      this.waiting.push(connection);
      const waitingGroup = this.waiting.filter((item) =>
        item.socket.readyState === 1 && item.entryCoins === entryCoins,
      );
      const waitingCount = waitingGroup.length;
      for (const queued of waitingGroup) {
        this.send(queued.socket, {
          type: "queue", status: "waiting", gameType: "trix", entryCoins,
          deadlineAt: queued.queueDeadlineAt, playersNeeded: 4, waitingCount,
        });
      }
      await this.scheduleNextAlarm();
      return;
    }

    this.waiting = this.waiting.filter((item) => !group.includes(item));
    group.forEach((item) => { item.queueDeadlineAt = 0; });
    connection.queueDeadlineAt = 0;
    const participants = [...group, connection];
    const ids = participants.map((item) => item.user.id);
    if (new Set(ids).size !== 4) {
      participants.forEach((item) => this.send(item.socket, { type: "error", code: "duplicate-player" }));
      return;
    }

    const roomId = crypto.randomUUID();
    let paidInfo = { entryCoins: 0, prizeCoins: 0, feeCoins: 0 };
    if (entryCoins > 0) {
      ids.forEach((id) => this.pendingUsers.add(id));
      this.ctx.storage.sql.exec(
        "INSERT INTO trix_paid_room_recovery (room_id, status, created_at) VALUES (?, 'reserving', ?)",
        roomId, new Date().toISOString(),
      );
      try {
        paidInfo = await this.accountStore().reserveTrixMatch(roomId, ids, entryCoins);
        this.ctx.storage.sql.exec("UPDATE trix_paid_room_recovery SET status = 'active' WHERE room_id = ?", roomId);
      } catch (error) {
        try {
          const recovery = await this.accountStore().settleTrixMatch(roomId, null);
          if (["not-found", "settled", "refunded"].includes(recovery?.status)) {
            this.ctx.storage.sql.exec("UPDATE trix_paid_room_recovery SET status = 'refunded' WHERE room_id = ?", roomId);
          }
        } catch { this.recoveryRetryAt = Date.now() + 30000; }
        const code = error instanceof Error ? error.message : "match-reservation-failed";
        participants.forEach((item) => this.send(item.socket, { type: "error", code }));
        await this.scheduleNextAlarm();
        return;
      } finally {
        ids.forEach((id) => this.pendingUsers.delete(id));
      }
    }

    const users = participants.map((item) => item.user);
    const room = {
      id: roomId, status: "active", entryCoins,
      prizeCoins: paidInfo.prizeCoins || 0, feeCoins: paidInfo.feeCoins || 0,
      state: createTrixGame(users),
      players: participants.map((item) => ({
        user: item.user, connection: item, botControlled: item.away === true, resigned: false,
      })),
      winnerIndex: null, finishReason: null, settlementRetryAt: 0,
      gameOverPayload: null, cleanupAt: 0, gameOverDelivered: [false, false, false, false],
    };
    this.rooms.set(roomId, room);
    participants.forEach((item, seat) => {
      item.roomId = roomId;
      item.seat = seat;
      item.queueDeadlineAt = 0;
      this.send(item.socket, {
        type: "match_found", gameType: "trix", roomId, seat,
        username: item.user.username, players: users.map((player) => player.username),
        entryCoins, ...(entryCoins > 0 ? { prizeCoins: paidInfo.prizeCoins, feeCoins: paidInfo.feeCoins } : {}),
      });
    });
    await this.persistRoom(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async attachExisting(connection, room) {
    const seat = room.players.findIndex((player) => player.user.id === connection.user.id);
    if (seat < 0) return;
    const player = room.players[seat];
    const old = player.connection;
    player.connection = connection;
    player.botControlled = false;
    connection.roomId = room.id;
    connection.seat = seat;
    connection.entryCoins = room.entryCoins;
    connection.away = false;
    if (old && old !== connection) {
      old.roomId = null;
      old.seat = null;
      this.send(old.socket, { type: "error", code: "replaced-by-new-session" });
      this.close(old.socket, 1000, "replaced-by-new-session");
    }
    this.send(connection.socket, {
      type: "match_found", gameType: "trix", roomId: room.id, seat,
      username: connection.user.username, players: room.players.map((item) => item.user.username),
      entryCoins: room.entryCoins,
      ...(room.entryCoins > 0 ? { prizeCoins: room.prizeCoins, feeCoins: room.feeCoins } : {}),
      resumed: true,
    });
    if (room.status === "finished") {
      this.send(connection.socket, this.playerGameOverPayload(room, seat));
      connection.roomId = null;
      connection.seat = null;
      player.connection = null;
      room.gameOverDelivered[seat] = true;
      await this.persistRoom(room);
      return;
    }
    await this.persistRoom(room);
    this.sendStateTo(room, seat);
    await this.scheduleNextAlarm();
  }

  stateForSeat(room, seat) {
    return {
      type: "state", roomId: room.id, entryCoins: room.entryCoins,
      prizeCoins: room.prizeCoins, feeCoins: room.feeCoins,
      ...trixStateForPlayer(room.state, seat),
    };
  }

  sendStateTo(room, seat) {
    this.send(room.players[seat]?.connection?.socket, this.stateForSeat(room, seat));
  }

  broadcastState(room) {
    for (let seat = 0; seat < 4; seat += 1) this.sendStateTo(room, seat);
  }

  async applyTurnAction(connection, action, payload) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active" || !Number.isInteger(connection.seat)) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const seat = connection.seat;
    if (room.players[seat]?.connection !== connection || room.players[seat]?.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    if (hasTurnExpired(room.state.deadlineAt, Date.now())) {
      applyTrixTimeout(room.state, Date.now());
      await this.afterStateChange(room);
      return this.send(connection.socket, { type: "error", code: "turn-expired-auto-moved" });
    }
    try {
      if (action === "select") selectTrixContract(room.state, seat, payload);
      else if (action === "move") playTrixCard(room.state, seat, payload);
      else if (action === "pass") passTrixTurn(room.state, seat);
      else if (action === "double") resolveTrixDoubleChoice(room.state, seat, payload);
    } catch (error) {
      this.send(connection.socket, {
        type: "error", code: error instanceof Error ? error.message : "invalid-trix-action",
      });
      return;
    }
    await this.afterStateChange(room);
  }

  async afterStateChange(room) {
    if (room.state.status === "game_over") {
      await this.finish(room, room.state.winnerIndex, "all-contracts-complete");
    } else {
      await this.persistRoom(room);
      this.broadcastState(room);
      await this.scheduleNextAlarm();
    }
  }

  async finish(room, winnerIndex, reason, retrySettlement = false) {
    if (!room || (room.status !== "active" && !(retrySettlement && room.status === "settling"))) return;
    if (room.status === "active") {
      room.status = "settling";
      room.winnerIndex = Number.isInteger(winnerIndex) ? winnerIndex : null;
      room.finishReason = reason;
    }
    room.settlementRetryAt = Date.now() + 1000;
    await this.persistRoom(room);
    let settlement = null;
    if (room.entryCoins > 0) {
      try {
        const winnerId = room.winnerIndex === null ? null : room.players[room.winnerIndex].user.id;
        settlement = await this.accountStore().settleTrixMatch(room.id, winnerId);
        if (!settlement || !["settled", "refunded"].includes(settlement.status)) {
          throw new Error("match-settlement-not-committed");
        }
      } catch {
        room.settlementRetryAt = Date.now() + 1000;
        await this.persistRoom(room);
        for (let seat = 0; seat < 4; seat += 1) {
          this.send(room.players[seat].connection?.socket, { type: "error", code: "settlement-pending" });
        }
        await this.scheduleNextAlarm();
        return;
      }
      this.ctx.storage.sql.exec(
        "UPDATE trix_paid_room_recovery SET status = ? WHERE room_id = ?",
        settlement.status === "refunded" ? "refunded" : "settled", room.id,
      );
    }
    room.status = "finished";
    room.settlementRetryAt = 0;
    room.cleanupAt = Date.now() + ROOM_HISTORY_MS;
    room.gameOverPayload = {
      type: "game_over", gameType: "trix", roomId: room.id, winnerIndex: room.winnerIndex,
      winner: room.winnerIndex === null ? null : room.players[room.winnerIndex].user.username,
      reason: room.finishReason,
      scores: room.state.players.map((player) => ({ username: player.user.username, score: player.score })),
      ranking: room.state.finalRanking || [],
      settlement: settlement ? {
        status: settlement.status, prizeCoins: settlement.prizeCoins || "0", feeCoins: settlement.feeCoins || "0",
      } : null,
    };
    room.gameOverDelivered = [false, false, false, false];
    for (let seat = 0; seat < 4; seat += 1) {
      this.send(room.players[seat].connection?.socket, this.playerGameOverPayload(room, seat));
      const connection = room.players[seat].connection;
      if (connection) { connection.roomId = null; connection.seat = null; }
      room.players[seat].connection = null;
    }
    await this.persistRoom(room);
    await this.scheduleNextAlarm();
  }

  playerGameOverPayload(room, seat) {
    return { ...room.gameOverPayload, mySeat: seat };
  }

  async resign(connection) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active" || !Number.isInteger(connection.seat)) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const player = room.players[connection.seat];
    if (player.connection !== connection || player.botControlled) return;
    player.resigned = true;
    player.botControlled = true;
    player.connection = null;
    connection.roomId = null;
    connection.seat = null;
    this.send(connection.socket, { type: "left", reason: "resigned" });
    await this.persistRoom(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async setAway(connection, away) {
    connection.away = away;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active" || !Number.isInteger(connection.seat)) return;
    const player = room.players[connection.seat];
    if (player.connection !== connection) return;
    player.botControlled = away;
    await this.persistRoom(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async leave(connection) {
    this.waiting = this.waiting.filter((item) => item.socket !== connection.socket);
    connection.queueDeadlineAt = 0;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active" && Number.isInteger(connection.seat)) {
      const player = room.players[connection.seat];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.connection = null;
        await this.persistRoom(room);
        this.broadcastState(room);
      }
    }
    connection.roomId = null;
    connection.seat = null;
    this.send(connection.socket, { type: "left", reason: "left-match" });
    await this.scheduleNextAlarm();
  }

  async acknowledgeGameOver(connection, roomId) {
    const room = this.rooms.get(roomId);
    if (!room || room.status !== "finished") return;
    const seat = room.players.findIndex((player) => player.user.id === connection.user?.id);
    if (seat < 0) return;
    room.gameOverDelivered[seat] = true;
    await this.persistRoom(room);
  }

  async onClose(socket) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    this.connections.delete(socket);
    this.waiting = this.waiting.filter((item) => item.socket !== socket);
    connection.queueDeadlineAt = 0;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (room && room.status === "active" && Number.isInteger(connection.seat)) {
      const player = room.players[connection.seat];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.connection = null;
        connection.roomId = null;
        connection.seat = null;
        await this.persistRoom(room);
        this.broadcastState(room);
      }
    }
    await this.scheduleNextAlarm();
  }

  async alarm() {
    const now = Date.now();
    await this.recoverStrandedPaidRooms();
    const liveWaiting = [];
    for (const item of this.waiting) {
      if (item.queueDeadlineAt > 0 && item.queueDeadlineAt <= now) {
        this.send(item.socket, { type: "queue_timeout", gameType: "trix", entryCoins: item.entryCoins || 0 });
        item.queueDeadlineAt = 0;
      } else if (item.socket.readyState === 1) {
        liveWaiting.push(item);
      }
    }
    this.waiting = liveWaiting;
    for (const room of this.rooms.values()) {
      if (room.status === "active" && hasTurnExpired(room.state.deadlineAt, now)) {
        applyTrixTimeout(room.state, now);
        await this.afterStateChange(room);
      } else if (room.status === "settling" && room.settlementRetryAt <= now) {
        await this.finish(room, room.winnerIndex, room.finishReason, true);
      } else if (room.status === "finished" && room.cleanupAt > 0 && room.cleanupAt <= now) {
        this.rooms.delete(room.id);
        this.ctx.storage.sql.exec("DELETE FROM trix_rooms WHERE room_id = ?", room.id);
        this.ctx.storage.sql.exec(
          "DELETE FROM trix_paid_room_recovery WHERE room_id = ? AND status IN ('settled','refunded')",
          room.id,
        );
      }
    }
    await this.scheduleNextAlarm();
  }

  async scheduleNextAlarm() {
    const deadlines = [];
    for (const item of this.waiting) if (item.queueDeadlineAt > 0) deadlines.push(item.queueDeadlineAt);
    for (const room of this.rooms.values()) {
      if (room.status === "active" && Number.isFinite(room.state.deadlineAt)) deadlines.push(room.state.deadlineAt);
      if (room.status === "settling" && room.settlementRetryAt > 0) deadlines.push(room.settlementRetryAt);
      if (room.status === "finished" && room.cleanupAt > 0) deadlines.push(room.cleanupAt);
    }
    if (this.recoveryRetryAt > 0) deadlines.push(this.recoveryRetryAt);
    if (!deadlines.length) {
      try { await this.ctx.storage.deleteAlarm(); } catch { /* no alarm */ }
      return;
    }
    await this.ctx.storage.setAlarm(Math.max(Date.now() + 50, Math.min(...deadlines)));
  }
}
