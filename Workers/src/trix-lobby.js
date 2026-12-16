import { DurableObject } from "cloudflare:workers";
import { getPaidTable } from "./game-tables.js";
import { getTurnDeadline, hasTurnExpired, TRIX_MATCHMAKING_TIMEOUT_MS, TRIX_BOT_TURN_DELAY_MS, nextMissedTurnCount, shouldTakeOverWithBot } from "./game-timing.js";
import {
  applyTrixTimeout, createTrixGame, eligibleTrixDoubleCards, legalTrixCards,
  passTrixTurn, playTrixCard, resolveTrixDouble, selectTrixContract, serializeTrixTable, TRIX_TURN_MS,
} from "./trix-rules.js";

const ROOM_HISTORY_MS = 7 * 24 * 60 * 60 * 1_000;
const MAX_MESSAGE_LENGTH = 2_048;
const PLAYER_COUNT = 4;
const LOBBY_ID = "sham-play-trix-lobby-v1";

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
      room_id TEXT PRIMARY KEY,
      room_json TEXT NOT NULL,
      updated_at TEXT NOT NULL
    )`);
    this.ctx.storage.sql.exec(`CREATE TABLE IF NOT EXISTS paid_trix_recovery (
      room_id TEXT PRIMARY KEY,
      players_json TEXT NOT NULL,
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

  gameLobby() {
    const id = this.env.GAME_LOBBY.idFromName("sham-play-public-lobby-v1");
    return this.env.GAME_LOBBY.get(id);
  }

  roomSnapshot(room) {
    return {
      id: room.id,
      status: room.status,
      state: room.state,
      entryCoins: room.entryCoins,
      prizeCoins: room.prizeCoins,
      feeCoins: room.feeCoins,
      players: room.players.map((player) => ({
        user: player.user,
        botControlled: player.botControlled,
        missedTurns: player.missedTurns || 0,
      })),
      settlementWinnerIndex: room.settlementWinnerIndex,
      finishReason: room.finishReason,
      settlementRetryAt: room.settlementRetryAt || 0,
      gameOverPayload: room.gameOverPayload || null,
      gameOverDelivered: room.gameOverDelivered || [false, false, false, false],
      cleanupAt: room.cleanupAt || 0,
    };
  }

  async persistRoom(room) {
    this.ctx.storage.sql.exec(
      `INSERT INTO trix_rooms (room_id, room_json, updated_at)
       VALUES (?, ?, ?)
       ON CONFLICT(room_id) DO UPDATE SET room_json = excluded.room_json, updated_at = excluded.updated_at`,
      room.id,
      JSON.stringify(this.roomSnapshot(room)),
      new Date().toISOString(),
    );
  }

  async deleteRoom(roomId) {
    this.rooms.delete(roomId);
    this.ctx.storage.sql.exec("DELETE FROM trix_rooms WHERE room_id = ?", roomId);
    this.ctx.storage.sql.exec(
      "DELETE FROM paid_trix_recovery WHERE room_id = ? AND status IN ('settled','refunded')",
      roomId,
    );
  }

  async restoreRooms() {
    for (const row of this.rows("SELECT room_id, room_json FROM trix_rooms")) {
      try {
        const saved = JSON.parse(row.room_json);
        const room = {
          ...saved,
          state: saved.state,
          players: saved.players.map((player) => ({
            user: player.user,
            connection: null,
            botControlled: player.botControlled === true,
            missedTurns: player.missedTurns || 0,
          })),
          gameOverDelivered: saved.gameOverDelivered || [false, false, false, false],
          settlementRetryAt: saved.settlementRetryAt || 0,
          cleanupAt: saved.cleanupAt || 0,
        };
        this.rooms.set(row.room_id, room);
        if (room.status === "active") await this.persistRoom(room);
      } catch {
        this.ctx.storage.sql.exec("DELETE FROM trix_rooms WHERE room_id = ?", row.room_id);
      }
    }
  }

  async recoverStrandedPaidRooms() {
    const stranded = this.rows(
      "SELECT room_id, status FROM paid_trix_recovery WHERE status IN ('reserving','active')",
    );
    let retryNeeded = false;
    for (const item of stranded) {
      // A room snapshot is the durable proof that the four paid seats started.
      if (item.status === "active" && this.rooms.has(item.room_id)) continue;
      try {
        const settlement = await this.accountStore().settleTrixMatch(item.room_id, null);
        const status = settlement?.status === "settled" ? "settled" : "refunded";
        this.ctx.storage.sql.exec(
          "UPDATE paid_trix_recovery SET status = ? WHERE room_id = ?",
          status, item.room_id,
        );
      } catch {
        retryNeeded = true;
      }
    }
    this.recoveryRetryAt = retryNeeded ? Date.now() + 30_000 : 0;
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
    for (const room of this.rooms.values()) {
      const seat = room.players.findIndex((player) => player.user.id === userId);
      if (seat < 0) continue;
      if (room.status === "active" || room.status === "settling") return { room, seat };
      if (room.status === "finished" && room.gameOverDelivered?.[seat] !== true) return { room, seat };
    }
    return null;
  }

  queueForEntry(entryCoins) {
    return this.waiting.filter((item) =>
      item.socket.readyState === 1 && item.entryCoins === entryCoins,
    );
  }

  queueSeats(items) {
    return Array.from({ length: PLAYER_COUNT }, (_, index) =>
      items[index]?.user?.username || null,
    );
  }

  broadcastQueue(entryCoins) {
    const items = this.queueForEntry(entryCoins);
    const payload = {
      type: "queue",
      status: "waiting",
      gameType: "trix",
      entryCoins,
      waitingCount: items.length,
      queueSeats: this.queueSeats(items),
      deadlineAt: Math.min(...items.map((item) => item.queueDeadlineAt).filter((value) => value > 0), Date.now() + MATCHMAKING_TIMEOUT_MS),
    };
    for (const item of items) this.send(item.socket, payload);
  }

  async fetch(request) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/internal/active-match") {
      const userId = url.searchParams.get("userId");
      if (!userId || userId.length > 128) return Response.json({ error: "invalid-user" }, { status: 400 });
      const roomMatch = this.findRoomForUser(userId);
      const queued = this.pendingUsers.has(userId) || this.waiting.some((item) => item.user?.id === userId);
      return Response.json({
        active: !!roomMatch || queued,
        gameType: roomMatch ? "trix" : queued ? "queue" : null,
      });
    }
    if (request.method === "POST" && url.pathname === "/internal/leave") {
      const userId = request.headers.get("X-User-Id") || "";
      if (!userId || userId.length > 128) return Response.json({ error: "invalid-user" }, { status: 400 });
      await this.leaveUser(userId);
      return Response.json({ ok: true });
    }
    if (request.method !== "GET" || url.pathname !== "/api/trix/ws" ||
        request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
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
      seat: null,
      authenticated: false,
      entryCoins: 0,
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

  async attachToExistingMatch(connection, room, seat) {
    const player = room.players[seat];
    const oldConnection = player.connection;
    player.connection = connection;
    player.botControlled = false;
    player.missedTurns = 0;
    room.state.players[seat].botControlled = false;
    connection.roomId = room.id;
    connection.seat = seat;
    connection.entryCoins = room.entryCoins;
    connection.away = false;

    if (oldConnection && oldConnection !== connection) {
      oldConnection.roomId = null;
      oldConnection.seat = null;
      this.send(oldConnection.socket, { type: "error", code: "replaced-by-new-session" });
      this.close(oldConnection.socket, 1000, "replaced-by-resumed-session");
    }

    this.send(connection.socket, {
      type: "match_found",
      roomId: room.id,
      gameType: "trix",
      seat,
      players: room.players.map((item) => item.user.username),
      entryCoins: room.entryCoins,
      prizeCoins: room.prizeCoins,
      feeCoins: room.feeCoins,
      resumed: true,
    });

    if (room.status === "finished") {
      this.send(connection.socket, room.gameOverPayload || {
        type: "game_over",
        roomId: room.id,
        winnerIndex: room.state.winnerIndex,
        scores: room.state.players.map((item) => ({ username: item.user.username, score: item.score })),
      });
      connection.roomId = null;
      connection.seat = null;
      player.connection = null;
      await this.persistRoom(room);
      return;
    }
    await this.persistRoom(room);
    this.sendStateTo(room, seat);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  statePayload(room, seat) {
    const state = room.state;
    return {
      type: "state",
      roomId: room.id,
      gameType: "trix",
      players: state.players.map((player, index) => ({
        user: { username: room.players[index].user.username },
        hand: index === seat ? player.hand : [],
        cardsCount: player.hand.length,
        score: player.score,
        tricksWon: player.tricksWon,
        finishPlace: player.finishPlace,
        botControlled: room.players[index].botControlled === true,
      })),
      kingdom: state.kingdom,
      firstKingIndex: state.firstKingIndex,
      kingIndex: state.kingIndex,
      currentTurn: state.currentTurn,
      contract: state.contract,
      usedContracts: state.usedContracts,
      status: state.status,
      deadlineAt: state.deadlineAt,
      trickPlays: state.trickPlays,
      trickHistory: state.trickHistory,
      trixTable: serializeTrixTable(state.trixTable),
      placements: state.placements,
      doubledCards: state.doubledCards,
      completedContract: state.completedContract,
      lastPlay: state.lastPlay,
      winnerIndex: state.winnerIndex,
      doublePending: state.doublePending,
      passes: state.passes,
      lastPassSeat: state.lastPassSeat,
    };
  }

  sendStateTo(room, seat) {
    this.send(room.players[seat]?.connection?.socket, this.statePayload(room, seat));
  }

  broadcastState(room) {
    for (let seat = 0; seat < PLAYER_COUNT; seat += 1) this.sendStateTo(room, seat);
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
      connection.user = { id: user.id, username: user.username };
      connection.authenticated = true;

      let gameActive = false;
      try {
        const response = await this.gameLobby().fetch(new Request(
          `https://game-lobby.internal/internal/active-match?userId=${encodeURIComponent(user.id)}`,
        ));
        if (!response.ok) throw new Error("match-service-unavailable");
        const active = await response.json();
        gameActive = active.active === true;
      } catch {
        this.send(socket, { type: "error", code: "match-service-unavailable" });
        return this.close(socket, 1011, "match-service-unavailable");
      }
      if (gameActive) {
        this.send(socket, { type: "error", code: "already-in-match" });
        return this.close(socket, 1008, "already-in-match");
      }

      const existing = this.findRoomForUser(user.id);
      const existingMatch = existing?.room || null;
      this.send(socket, {
        type: "authenticated",
        username: user.username,
        supportedGames: ["trix"],
        resumed: !!existingMatch,
        activeGameType: existingMatch ? "trix" : null,
      });
      if (existingMatch) await this.attachToExistingMatch(connection, existingMatch, existing.seat);
      return;
    }

    if (message.type === "find_match") {
      return this.findMatch(connection, Number(message.entryCoins || 0));
    }
    if (message.type === "move") return this.makeMove(connection, message.card);
    if (message.type === "double") return this.makeDoubleDecision(connection, message.cards);
    if (message.type === "select_contract") return this.makeContractSelection(connection, message.contract);
    if (message.type === "pass") return this.makePass(connection);
    if (message.type === "away") return this.setAway(connection, true);
    if (message.type === "resume") return this.setAway(connection, false);
    if (message.type === "leave") return this.leave(connection, "left-match");
    if (message.type === "game_over_received") return this.acknowledgeGameOver(connection, message.roomId);
    this.send(socket, { type: "error", code: "unknown-action" });
  }

  async findMatch(connection, entryCoins = 0) {
    if (!connection.authenticated) return;
    if (!Number.isInteger(entryCoins) || (entryCoins !== 0 && !getPaidTable(entryCoins))) {
      return this.send(connection.socket, { type: "error", code: "invalid-match-table" });
    }
    if (entryCoins > 0 && this.env.PAID_MATCHES_ENABLED !== "true") {
      return this.send(connection.socket, { type: "error", code: "paid-matches-disabled" });
    }
    if (connection.roomId) return this.send(connection.socket, { type: "error", code: "already-in-match" });
    const userId = connection.user.id;
    const existing = this.findRoomForUser(userId);
    if (existing || this.pendingUsers.has(userId)) {
      return this.send(connection.socket, { type: "error", code: "already-in-match" });
    }
    try {
      const response = await this.gameLobby().fetch(new Request(
        `https://game-lobby.internal/internal/active-match?userId=${encodeURIComponent(userId)}`,
      ));
      if (!response.ok) throw new Error("match-service-unavailable");
      const active = await response.json();
      if (active.active === true) {
        return this.send(connection.socket, { type: "error", code: "already-in-match", activeGameType: active.gameType });
      }
    } catch {
      return this.send(connection.socket, { type: "error", code: "match-service-unavailable" });
    }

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
      this.send(item.socket, { type: "queue_timeout", gameType: "trix", entryCoins: item.entryCoins });
      this.broadcastQueue(item.entryCoins);
    }

    const same = this.waiting.find((item) => item.socket === connection.socket);
    if (same && same.entryCoins === entryCoins) {
      this.broadcastQueue(entryCoins);
      return;
    }
    const replaced = this.waiting.filter((item) => item.user?.id === userId && item.socket !== connection.socket);
    this.waiting = this.waiting.filter((item) =>
      item.socket.readyState === 1 && item.user?.id !== userId,
    );
    for (const old of replaced) this.send(old.socket, { type: "error", code: "replaced-by-new-session" });

    connection.entryCoins = entryCoins;
    connection.queueDeadlineAt = Date.now() + MATCHMAKING_TIMEOUT_MS;
    this.waiting.push(connection);
    this.broadcastQueue(entryCoins);
    await this.scheduleNextAlarm();

    const available = this.queueForEntry(entryCoins);
    if (available.length < PLAYER_COUNT) return;
    const group = available.slice(0, PLAYER_COUNT);
    this.waiting = this.waiting.filter((item) => !group.includes(item));
    for (const item of group) {
      item.queueDeadlineAt = 0;
      this.pendingUsers.add(item.user.id);
    }
    this.broadcastQueue(entryCoins);
    const roomId = crypto.randomUUID();
    let paidInfo = { entryCoins: 0, prizeCoins: 0, feeCoins: 0 };
    if (entryCoins > 0) {
      this.ctx.storage.sql.exec(
        "INSERT INTO paid_trix_recovery (room_id, players_json, status, created_at) VALUES (?, ?, 'reserving', ?)",
        roomId,
        JSON.stringify(group.map((item) => item.user.id)),
        new Date().toISOString(),
      );
      try {
        paidInfo = await this.accountStore().reserveTrixMatch(
          roomId, group.map((item) => item.user.id), entryCoins,
        );
        this.ctx.storage.sql.exec(
          "UPDATE paid_trix_recovery SET status = 'active' WHERE room_id = ?",
          roomId,
        );
      } catch (error) {
        const code = error instanceof Error ? error.message : "match-reservation-failed";
        try {
          const recovery = await this.accountStore().settleTrixMatch(roomId, null);
          if (["not-found", "settled", "refunded"].includes(recovery?.status)) {
            this.ctx.storage.sql.exec("DELETE FROM paid_trix_recovery WHERE room_id = ?", roomId);
          } else {
            this.recoveryRetryAt = Date.now() + 30_000;
          }
        } catch {
          this.recoveryRetryAt = Date.now() + 30_000;
        }
        for (const item of group) this.pendingUsers.delete(item.user.id);
        for (const item of group) this.send(item.socket, { type: "error", code });
        await this.scheduleNextAlarm();
        return;
      } finally {
        for (const item of group) this.pendingUsers.delete(item.user.id);
      }
    } else {
      paidInfo = { entryCoins: 0, prizeCoins: 0, feeCoins: 0 };
    }
    for (const item of group) this.pendingUsers.delete(item.user.id);

    const users = group.map((item) => item.user);
    const state = createTrixGame(users);
    const room = {
      id: roomId,
      status: "active",
      state,
      entryCoins: paidInfo.entryCoins || 0,
      prizeCoins: paidInfo.prizeCoins || 0,
      feeCoins: paidInfo.feeCoins || 0,
      players: group.map((item) => ({
        user: item.user,
        connection: item,
        botControlled: false,
        missedTurns: 0,
      })),
      settlementWinnerIndex: null,
      finishReason: null,
      settlementRetryAt: 0,
      gameOverPayload: null,
      gameOverDelivered: [false, false, false, false],
      cleanupAt: 0,
    };
    this.rooms.set(roomId, room);
    group.forEach((item, seat) => {
      item.roomId = roomId;
      item.seat = seat;
    });
    await this.persistRoom(room);
    const names = users.map((item) => item.username);
    group.forEach((item, seat) => {
      this.send(item.socket, {
        type: "match_found",
        roomId,
        gameType: "trix",
        seat,
        players: names,
        ...paidInfo,
      });
    });
    await this.scheduleNextAlarm();
    this.broadcastState(room);
  }

  async makeMove(connection, cardInput) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    if (!room || room.status !== "active" || !Number.isInteger(connection.seat)) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const seat = connection.seat;
    const player = room.players[seat];
    if (!player || player.connection !== connection || connection.away || player.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    if (hasTurnExpired(room.state.deadlineAt, Date.now())) {
      await this.applyRoomTimeout(room);
      return this.send(connection.socket, { type: "error", code: "turn-expired-auto-moved" });
    }
    try {
      room.players[seat].missedTurns = 0;
      room.state = playTrixCard(room.state, seat, normalizeCard(cardInput));
      await this.afterStateChange(room);
    } catch (error) {
      this.send(connection.socket, { type: "error", code: error instanceof Error ? error.message : "invalid-move" });
    }
  }

  async makeDoubleDecision(connection, cardInputs) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const seat = connection.seat;
    if (!room || room.status !== "active" || !Number.isInteger(seat)) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const player = room.players[seat];
    if (!player || player.connection !== connection || connection.away || player.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    if (!Array.isArray(cardInputs) || cardInputs.length > 4) {
      return this.send(connection.socket, { type: "error", code: "invalid-double-cards" });
    }
    try {
      room.players[seat].missedTurns = 0;
      room.state = resolveTrixDouble(room.state, seat, cardInputs.map(normalizeCard));
      await this.afterStateChange(room);
    } catch (error) {
      this.send(connection.socket, { type: "error", code: error instanceof Error ? error.message : "invalid-double" });
    }
  }

  async makeContractSelection(connection, contract) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const seat = connection.seat;
    if (!room || room.status !== "active" || !Number.isInteger(seat)) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const player = room.players[seat];
    if (!player || player.connection !== connection || connection.away || player.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    try {
      room.players[seat].missedTurns = 0;
      room.state = selectTrixContract(room.state, seat, String(contract || ""));
      await this.afterStateChange(room);
    } catch (error) {
      this.send(connection.socket, { type: "error", code: error instanceof Error ? error.message : "invalid-contract" });
    }
  }

  async makePass(connection) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const seat = connection.seat;
    if (!room || room.status !== "active" || !Number.isInteger(seat)) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    const player = room.players[seat];
    if (!player || player.connection !== connection || connection.away || player.botControlled) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    try {
      room.players[seat].missedTurns = 0;
      room.state = passTrixTurn(room.state, seat);
      await this.afterStateChange(room);
    } catch (error) {
      this.send(connection.socket, { type: "error", code: error instanceof Error ? error.message : "invalid-pass" });
    }
  }

  async afterStateChange(room) {
    await this.persistRoom(room);
    if (room.state.status === "game_over") return this.finish(room, room.state.winnerIndex, "completed");
    this.prepareAutomatedTurn(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  prepareAutomatedTurn(room, now = Date.now()) {
    if (!room || room.status !== "active") return;
    const state = room.state;
    const activeSeat = state.status === "selecting" ? state.kingIndex :
      state.status === "playing" ? state.currentTurn : -1;
    const allDoubleDecisionsAutomated = state.status === "doubling" &&
      state.doublePending.length > 0 &&
      state.doublePending.every((index) => room.players[index]?.botControlled);
    if ((activeSeat >= 0 && room.players[activeSeat]?.botControlled) || allDoubleDecisionsAutomated) {
      room.state = { ...state, deadlineAt: Math.min(state.deadlineAt, now + TRIX_BOT_TURN_DELAY_MS) };
    }
  }

  async applyRoomTimeout(room) {
    if (!room || room.status !== "active") return;
    const before = room.state;
    const missedSeats = before.status === "selecting" ? [before.kingIndex] :
      before.status === "playing" ? [before.currentTurn] :
      before.status === "doubling" ? [...before.doublePending] : [];
    for (const seat of missedSeats) {
      const player = room.players[seat];
      if (!player) continue;
      player.missedTurns = nextMissedTurnCount(player.missedTurns);
      if (shouldTakeOverWithBot(player.missedTurns)) player.botControlled = true;
    }
    room.state = applyTrixTimeout(room.state);
    await this.persistRoom(room);
    if (room.state.status === "game_over") {
      await this.finish(room, room.state.winnerIndex, "completed");
      return;
    }
    this.prepareAutomatedTurn(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async setAway(connection, away) {
    connection.away = away;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const seat = connection.seat;
    if (!room || room.status !== "active" || !Number.isInteger(seat)) return;
    const player = room.players[seat];
    if (!player || player.connection !== connection) return;
    if (!away) {
      player.botControlled = false;
      player.missedTurns = 0;
      room.state.players[seat].botControlled = false;
      const activeSeat = room.state.status === "selecting" ? room.state.kingIndex :
        room.state.status === "playing" ? room.state.currentTurn : -1;
      if (activeSeat === seat) room.state.deadlineAt = Date.now() + TRIX_TURN_MS;
    }
    await this.persistRoom(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async acknowledgeGameOver(connection, roomId) {
    if (typeof roomId !== "string" || roomId.length > 80) return;
    const room = this.rooms.get(roomId);
    if (!room || room.status !== "finished") return;
    const seat = room.players.findIndex((player) => player.user.id === connection.user?.id);
    if (seat < 0) return;
    room.gameOverDelivered ||= [false, false, false, false];
    room.gameOverDelivered[seat] = true;
    await this.persistRoom(room);
  }

  async finish(room, winnerIndex, reason, retrySettlement = false) {
    if (!room || (room.status !== "active" && !(retrySettlement && room.status === "settling"))) return;
    if (room.status === "active") {
      room.status = "settling";
      room.settlementWinnerIndex = Number.isInteger(winnerIndex) ? winnerIndex : null;
      room.finishReason = reason;
    }
    room.settlementRetryAt = Date.now() + 1_000;
    await this.persistRoom(room);
    let settlement = null;
    if (room.entryCoins > 0) {
      const winnerUserId = room.settlementWinnerIndex == null
        ? null
        : room.players[room.settlementWinnerIndex]?.user.id || null;
      try {
        settlement = await this.accountStore().settleTrixMatch(room.id, winnerUserId);
        if (!settlement || !["settled", "refunded"].includes(settlement.status)) {
          throw new Error("trix-settlement-not-committed");
        }
      } catch {
        room.settlementRetryAt = Date.now() + 1_000;
        await this.persistRoom(room);
        for (const player of room.players) {
          this.send(player.connection?.socket, { type: "error", code: "settlement-pending" });
        }
        await this.scheduleNextAlarm();
        return;
      }
      this.ctx.storage.sql.exec(
        "UPDATE paid_trix_recovery SET status = ? WHERE room_id = ?",
        settlement.status === "refunded" ? "refunded" : "settled",
        room.id,
      );
    }
    room.status = "finished";
    room.settlementRetryAt = 0;
    room.cleanupAt = Date.now() + ROOM_HISTORY_MS;
    const winner = room.settlementWinnerIndex == null ? null : room.state.players[room.settlementWinnerIndex];
    room.gameOverPayload = {
      type: "game_over",
      roomId: room.id,
      winnerIndex: room.settlementWinnerIndex,
      winner: winner?.user.username || "",
      reason: room.finishReason,
      scores: room.state.players.map((player) => ({
        username: player.user.username,
        score: player.score,
      })),
      settlement: settlement ? {
        status: settlement.status,
        prizeCoins: settlement.prizeCoins || "0",
        feeCoins: settlement.feeCoins || "0",
      } : null,
    };
    room.gameOverDelivered = [false, false, false, false];
    for (const player of room.players) {
      const connection = player.connection;
      this.send(connection?.socket, room.gameOverPayload);
      if (connection) {
        connection.roomId = null;
        connection.seat = null;
      }
      player.connection = null;
      player.botControlled = false;
    }
    await this.persistRoom(room);
    await this.scheduleNextAlarm();
  }

  async resign(connection) {
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const seat = connection.seat;
    if (!room || room.status !== "active" || !Number.isInteger(seat)) {
      return this.send(connection.socket, { type: "error", code: "no-active-match" });
    }
    if (room.players[seat]?.connection !== connection || connection.away) {
      return this.send(connection.socket, { type: "error", code: "computer-playing" });
    }
    // A disconnected or explicitly surrendered seat stays in the match and is played automatically.
    room.players[seat].botControlled = true;
    room.players[seat].missedTurns = TRIX_MISSED_TURNS_BEFORE_BOT;
    room.state.players[seat].botControlled = true;
    this.prepareAutomatedTurn(room);
    await this.persistRoom(room);
    this.broadcastState(room);
    await this.scheduleNextAlarm();
  }

  async leaveUser(userId) {
    const waiting = this.waiting.filter((item) => item.user?.id === userId);
    this.waiting = this.waiting.filter((item) => item.user?.id !== userId);
    for (const item of waiting) {
      item.queueDeadlineAt = 0;
      item.roomId = null;
      item.seat = null;
      this.send(item.socket, { type: "left", reason: "left-queue" });
    }
    for (const entryCoins of new Set(waiting.map((item) => item.entryCoins))) this.broadcastQueue(entryCoins);
    const match = this.findRoomForUser(userId);
    if (match?.room?.status === "active") {
      const player = match.room.players[match.seat];
      if (player.connection) {
        player.botControlled = true;
        player.missedTurns = TRIX_MISSED_TURNS_BEFORE_BOT;
        match.room.state.players[match.seat].botControlled = true;
        player.connection.roomId = null;
        player.connection.seat = null;
        player.connection = null;
      }
      this.prepareAutomatedTurn(match.room);
      await this.persistRoom(match.room);
      this.broadcastState(match.room);
    }
    await this.scheduleNextAlarm();
  }

  async leave(connection, reason) {
    this.waiting = this.waiting.filter((item) => item.socket !== connection.socket);
    const entryCoins = connection.entryCoins || 0;
    connection.queueDeadlineAt = 0;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const seat = connection.seat;
    if (room && room.status === "active" && Number.isInteger(seat)) {
      const player = room.players[seat];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.missedTurns = TRIX_MISSED_TURNS_BEFORE_BOT;
        room.state.players[seat].botControlled = true;
        player.connection = null;
        this.prepareAutomatedTurn(room);
        await this.persistRoom(room);
        this.broadcastState(room);
      }
    }
    connection.roomId = null;
    connection.seat = null;
    this.send(connection.socket, { type: "left", reason });
    this.broadcastQueue(entryCoins);
    await this.scheduleNextAlarm();
  }

  async onClose(socket) {
    const connection = this.connections.get(socket);
    if (!connection) return;
    this.connections.delete(socket);
    const entryCoins = connection.entryCoins || 0;
    this.waiting = this.waiting.filter((item) => item.socket !== socket);
    connection.queueDeadlineAt = 0;
    const room = connection.roomId ? this.rooms.get(connection.roomId) : null;
    const seat = connection.seat;
    if (room && room.status === "active" && Number.isInteger(seat)) {
      const player = room.players[seat];
      if (player?.connection === connection) {
        player.botControlled = true;
        player.missedTurns = TRIX_MISSED_TURNS_BEFORE_BOT;
        room.state.players[seat].botControlled = true;
        player.connection = null;
        connection.roomId = null;
        connection.seat = null;
        this.prepareAutomatedTurn(room);
        await this.persistRoom(room);
        this.broadcastState(room);
      }
    }
    this.broadcastQueue(entryCoins);
    await this.scheduleNextAlarm();
  }

  async alarm() {
    const now = Date.now();
    await this.recoverStrandedPaidRooms();
    const expired = [];
    this.waiting = this.waiting.filter((item) => {
      if (item.queueDeadlineAt > 0 && item.queueDeadlineAt <= now) {
        expired.push(item);
        return false;
      }
      return item.socket.readyState === 1;
    });
    for (const item of expired) {
      this.send(item.socket, { type: "queue_timeout", gameType: "trix", entryCoins: item.entryCoins });
      item.queueDeadlineAt = 0;
    }
    for (const entryCoins of new Set(expired.map((item) => item.entryCoins))) this.broadcastQueue(entryCoins);

    for (const room of Array.from(this.rooms.values())) {
      if (room.status === "active" && hasTurnExpired(room.state.deadlineAt, now)) {
        await this.applyRoomTimeout(room);
      } else if (room.status === "settling" && room.settlementRetryAt <= now) {
        await this.finish(room, room.settlementWinnerIndex, room.finishReason, true);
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
      if (room.status === "active" && Number.isFinite(room.state.deadlineAt)) deadlines.push(room.state.deadlineAt);
      if (room.status === "settling" && room.settlementRetryAt > 0) deadlines.push(room.settlementRetryAt);
      if (room.status === "finished" && room.cleanupAt > 0) deadlines.push(room.cleanupAt);
    }
    if (this.recoveryRetryAt > 0) deadlines.push(this.recoveryRetryAt);
    if (!deadlines.length) {
      try { await this.ctx.storage.deleteAlarm(); } catch { /* none */ }
      return;
    }
    await this.ctx.storage.setAlarm(Math.max(Date.now() + 50, Math.min(...deadlines)));
  }
}

function normalizeCard(value) {
  if (!value || typeof value !== "object") throw new Error("invalid-card");
  const suit = String(value.suit || "").toUpperCase();
  const rank = Number(value.rank);
  if (!["HEARTS", "DIAMONDS", "CLUBS", "SPADES"].includes(suit) ||
      !Number.isInteger(rank) || rank < 2 || rank > 14) {
    throw new Error("invalid-card");
  }
  return { suit, rank };
}
