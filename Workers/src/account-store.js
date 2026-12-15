import { DurableObject } from "cloudflare:workers";
import { isValidPasswordLength } from "./password-policy.js";
import { getPaidTable, getTrixPaidTable } from "./game-tables.js";
import { tronAddressHex } from "./tron-verifier.js";
import {
  assertMatchEntryReservation,
  calculateMatchEntryDebit,
  calculateMatchEntryRefund,
  isMatchEntryRefundable,
} from "./match-entry.js";

const encoder = new TextEncoder();
const PBKDF2_ITERATIONS = 100000;
const SESSION_DAYS = 30;

function formatCoins(micros) {
  const value = Number(micros || 0);
  const whole = Math.floor(value / 1000000);
  const fraction = String(value % 1000000).padStart(6, "0").replace(/0+$/, "");
  return fraction ? `${whole}.${fraction}` : String(whole);
}

function toHex(bytes) {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function fromHex(hex) {
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i += 1) out[i] = Number.parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  return out;
}

async function sha256Hex(value) {
  return toHex(new Uint8Array(await crypto.subtle.digest("SHA-256", encoder.encode(value))));
}

async function passwordHash(password, saltHex) {
  const key = await crypto.subtle.importKey("raw", encoder.encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt: fromHex(saltHex), iterations: PBKDF2_ITERATIONS, hash: "SHA-256" },
    key,
    256,
  );
  return toHex(new Uint8Array(bits));
}

function safeText(value, maxLength) {
  return typeof value === "string" ? value.trim().slice(0, maxLength) : "";
}

function validateCredentials(username, password) {
  const name = safeText(username, 24);
  if (!/^[A-Za-z0-9_]{3,24}$/.test(name)) throw new Error("invalid-username");
  if (!isValidPasswordLength(password)) {
    throw new Error("invalid-password");
  }
  return { username: name, normalized: name.toLowerCase(), password };
}

function randomHex(bytes = 32) {
  return toHex(crypto.getRandomValues(new Uint8Array(bytes)));
}

function constantTimeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

export class AccountStore extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.ctx = ctx;
    this.env = env;
    const sql = this.ctx.storage.sql;
    sql.exec("PRAGMA foreign_keys = ON");
    sql.exec(`CREATE TABLE IF NOT EXISTS users (
      id TEXT PRIMARY KEY,
      username TEXT NOT NULL,
      username_norm TEXT NOT NULL UNIQUE,
      password_salt TEXT NOT NULL,
      password_hash TEXT NOT NULL,
      role TEXT NOT NULL DEFAULT 'user' CHECK(role IN ('user','admin')),
      banned INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL,
      last_login_at TEXT
    )`);
    sql.exec(`CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      expires_at INTEGER NOT NULL,
      created_at TEXT NOT NULL
    )`);
    sql.exec("CREATE INDEX IF NOT EXISTS sessions_user_idx ON sessions(user_id)");
    const userColumns = this.rows("PRAGMA table_info(users)").map((column) => column.name);
    if (!userColumns.includes("balance_micros")) {
      sql.exec("ALTER TABLE users ADD COLUMN balance_micros INTEGER NOT NULL DEFAULT 0");
    }
    if (!userColumns.includes("avatar_data")) {
      sql.exec("ALTER TABLE users ADD COLUMN avatar_data TEXT");
    }
    if (!userColumns.includes("avatar_updated_at")) {
      sql.exec("ALTER TABLE users ADD COLUMN avatar_updated_at TEXT");
    }
    sql.exec(`CREATE TABLE IF NOT EXISTS moderation_reports (
      id TEXT PRIMARY KEY,
      reporter_id TEXT NOT NULL REFERENCES users(id),
      target_id TEXT NOT NULL REFERENCES users(id),
      reason TEXT NOT NULL CHECK(reason IN ('inappropriate_name','inappropriate_avatar')),
      details TEXT NOT NULL DEFAULT '',
      status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','dismissed','banned')),
      created_at TEXT NOT NULL,
      reviewed_at TEXT,
      reviewed_by TEXT REFERENCES users(id)
    )`);
    sql.exec("CREATE INDEX IF NOT EXISTS moderation_reports_status_idx ON moderation_reports(status, created_at)");
    sql.exec("CREATE INDEX IF NOT EXISTS moderation_reports_target_idx ON moderation_reports(target_id, created_at)");
    sql.exec(`CREATE TABLE IF NOT EXISTS deposits (
      txid TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id),
      sender_hex TEXT NOT NULL DEFAULT '',
      amount_micros INTEGER NOT NULL,
      block_number INTEGER NOT NULL DEFAULT 0,
      block_timestamp INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL
    )`);
    sql.exec("CREATE INDEX IF NOT EXISTS deposits_user_idx ON deposits(user_id, created_at)");
    sql.exec(`CREATE TABLE IF NOT EXISTS payment_config (
      config_key TEXT PRIMARY KEY,
      config_value TEXT NOT NULL,
      updated_at TEXT NOT NULL
    )`);
    sql.exec(`CREATE TABLE IF NOT EXISTS deposit_attempts (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id TEXT NOT NULL REFERENCES users(id),
      attempted_at INTEGER NOT NULL
    )`);
    sql.exec("CREATE INDEX IF NOT EXISTS deposit_attempts_user_idx ON deposit_attempts(user_id, attempted_at)");
    sql.exec(`CREATE TABLE IF NOT EXISTS wallet_ledger (
      id TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id),
      entry_type TEXT NOT NULL,
      amount_micros INTEGER NOT NULL,
      balance_after_micros INTEGER NOT NULL,
      reference TEXT NOT NULL UNIQUE,
      created_at TEXT NOT NULL
    )`);
    sql.exec(`CREATE TABLE IF NOT EXISTS test_credit_claims (
      user_id TEXT PRIMARY KEY REFERENCES users(id),
      created_at TEXT NOT NULL
    )`);
    sql.exec(`CREATE TABLE IF NOT EXISTS withdrawal_requests (
      id TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id),
      amount_micros INTEGER NOT NULL,
      destination TEXT NOT NULL,
      status TEXT NOT NULL,
      created_at TEXT NOT NULL,
      payout_txid TEXT,
      reviewed_at TEXT,
      review_note TEXT,
      reviewed_by TEXT,
      request_key TEXT
    )`);
    const withdrawalColumns = this.rows("PRAGMA table_info(withdrawal_requests)").map((column) => column.name);
    if (!withdrawalColumns.includes("payout_txid")) sql.exec("ALTER TABLE withdrawal_requests ADD COLUMN payout_txid TEXT");
    if (!withdrawalColumns.includes("reviewed_at")) sql.exec("ALTER TABLE withdrawal_requests ADD COLUMN reviewed_at TEXT");
    if (!withdrawalColumns.includes("review_note")) sql.exec("ALTER TABLE withdrawal_requests ADD COLUMN review_note TEXT");
    if (!withdrawalColumns.includes("reviewed_by")) sql.exec("ALTER TABLE withdrawal_requests ADD COLUMN reviewed_by TEXT");
    if (!withdrawalColumns.includes("request_key")) sql.exec("ALTER TABLE withdrawal_requests ADD COLUMN request_key TEXT");
    sql.exec("CREATE UNIQUE INDEX IF NOT EXISTS withdrawals_request_key_unique ON withdrawal_requests(request_key) WHERE request_key IS NOT NULL AND request_key <> ''");
    sql.exec("CREATE INDEX IF NOT EXISTS withdrawals_user_idx ON withdrawal_requests(user_id, created_at)");
    sql.exec("CREATE UNIQUE INDEX IF NOT EXISTS withdrawals_payout_txid_unique ON withdrawal_requests(payout_txid) WHERE payout_txid IS NOT NULL AND payout_txid <> ''");
    sql.exec(`CREATE TABLE IF NOT EXISTS paid_matches (
      id TEXT PRIMARY KEY,
      player_x_id TEXT NOT NULL REFERENCES users(id),
      player_o_id TEXT NOT NULL REFERENCES users(id),
      entry_micros INTEGER NOT NULL,
      prize_micros INTEGER NOT NULL,
      fee_micros INTEGER NOT NULL,
      status TEXT NOT NULL CHECK(status IN ('reserved','settled','refunded')),
      winner_user_id TEXT REFERENCES users(id),
      created_at TEXT NOT NULL,
      settled_at TEXT
    )`);
    sql.exec("CREATE INDEX IF NOT EXISTS paid_matches_status_idx ON paid_matches(status, created_at)");
    sql.exec(`CREATE TABLE IF NOT EXISTS paid_trix_matches (
      id TEXT PRIMARY KEY,
      player_ids_json TEXT NOT NULL,
      entry_micros INTEGER NOT NULL,
      prize_micros INTEGER NOT NULL,
      fee_micros INTEGER NOT NULL,
      status TEXT NOT NULL CHECK(status IN ('reserved','settled','refunded')),
      winner_user_id TEXT REFERENCES users(id),
      created_at TEXT NOT NULL,
      settled_at TEXT
    )`);
    sql.exec("CREATE INDEX IF NOT EXISTS paid_trix_matches_status_idx ON paid_trix_matches(status, created_at)");
    sql.exec(`CREATE TABLE IF NOT EXISTS match_entry_reservations (
      id TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id),
      entry_micros INTEGER NOT NULL,
      prize_micros INTEGER NOT NULL,
      fee_micros INTEGER NOT NULL,
      status TEXT NOT NULL CHECK(status IN ('reserved','committed','refunded')),
      created_at TEXT NOT NULL,
      settled_at TEXT
    )`);
    sql.exec("CREATE INDEX IF NOT EXISTS match_entry_reservations_user_idx ON match_entry_reservations(user_id, status)");
    sql.exec(`CREATE TABLE IF NOT EXISTS platform_wallet (
      id INTEGER PRIMARY KEY CHECK(id = 1),
      balance_micros INTEGER NOT NULL DEFAULT 0
    )`);
    sql.exec("INSERT OR IGNORE INTO platform_wallet (id, balance_micros) VALUES (1, 0)");
    sql.exec(`CREATE TABLE IF NOT EXISTS platform_ledger (
      id TEXT PRIMARY KEY,
      entry_type TEXT NOT NULL,
      amount_micros INTEGER NOT NULL,
      balance_after_micros INTEGER NOT NULL,
      reference TEXT NOT NULL UNIQUE,
      created_at TEXT NOT NULL
    )`);
    sql.exec(`CREATE TABLE IF NOT EXISTS login_attempts (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      ip_hash TEXT NOT NULL,
      username_norm TEXT NOT NULL,
      attempted_at INTEGER NOT NULL
    )`);
  }

  rows(sql, ...params) {
    return this.ctx.storage.sql.exec(sql, ...params).toArray();
  }

  async getOrInitializeTronDepositStartBlock() {
    const key = "tron_min_deposit_block";
    const savedValue = this.rows(
      "SELECT config_value FROM payment_config WHERE config_key = ?", key,
    )[0]?.config_value;
    const savedBlock = Number(savedValue);
    if (Number.isSafeInteger(savedBlock) && savedBlock > 0) return savedBlock;

    const configuredBlock = Number(this.env.TRON_MIN_DEPOSIT_BLOCK);
    if (Number.isSafeInteger(configuredBlock) && configuredBlock > 0) {
      this.ctx.storage.transactionSync(() => {
        this.ctx.storage.sql.exec(
          "INSERT OR IGNORE INTO payment_config (config_key, config_value, updated_at) VALUES (?, ?, ?)",
          key, String(configuredBlock), new Date().toISOString(),
        );
      });
      const persisted = Number(this.rows(
        "SELECT config_value FROM payment_config WHERE config_key = ?", key,
      )[0]?.config_value);
      if (Number.isSafeInteger(persisted) && persisted > 0) return persisted;
    }

    if (!this.env.TRONGRID_API_KEY) throw new Error("tron-api-not-configured");
    let response;
    try {
      response = await fetch("https://api.trongrid.io/walletsolidity/getnowblock", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "TRON-PRO-API-KEY": this.env.TRONGRID_API_KEY,
        },
        body: "{}",
      });
    } catch {
      throw new Error("tron-unavailable");
    }
    if (response.status === 429) throw new Error("tron-rate-limited");
    if (!response.ok) throw new Error("tron-unavailable");
    let payload;
    try {
      payload = await response.json();
    } catch {
      throw new Error("tron-invalid-response");
    }
    const latestSolidifiedBlock = Number(payload?.block_header?.raw_data?.number);
    if (!Number.isSafeInteger(latestSolidifiedBlock) || latestSolidifiedBlock <= 0) {
      throw new Error("tron-invalid-response");
    }
    const firstAcceptedBlock = latestSolidifiedBlock + 1;

    // Persist once only. Later deploys and retries reuse the original boundary.
    this.ctx.storage.transactionSync(() => {
      this.ctx.storage.sql.exec(
        "INSERT OR IGNORE INTO payment_config (config_key, config_value, updated_at) VALUES (?, ?, ?)",
        key, String(firstAcceptedBlock), new Date().toISOString(),
      );
    });
    const finalValue = Number(this.rows(
      "SELECT config_value FROM payment_config WHERE config_key = ?", key,
    )[0]?.config_value);
    if (!Number.isSafeInteger(finalValue) || finalValue <= 0) throw new Error("deposit-block-boundary-required");
    return finalValue;
  }

  async createSession(userId) {
    const token = randomHex(32);
    const tokenHash = await sha256Hex(token);
    const now = Date.now();
    const expiresAt = now + SESSION_DAYS * 24 * 60 * 60 * 1000;
    this.ctx.storage.sql.exec(
      "INSERT INTO sessions (token_hash, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)",
      tokenHash,
      userId,
      expiresAt,
      new Date(now).toISOString(),
    );
    const user = this.rows("SELECT id, username, role FROM users WHERE id = ?", userId)[0];
    return { token, user: { id: user.id, username: user.username, role: user.role } };
  }

  async register(username, password) {
    const input = validateCredentials(username, password);
    const existing = this.rows("SELECT id FROM users WHERE username_norm = ?", input.normalized)[0];
    if (existing) throw new Error("username-taken");
    const id = crypto.randomUUID();
    const salt = randomHex(16);
    const hash = await passwordHash(input.password, salt);
    const now = new Date().toISOString();
    try {
      this.ctx.storage.sql.exec(
        "INSERT INTO users (id, username, username_norm, password_salt, password_hash, role, banned, created_at) VALUES (?, ?, ?, ?, ?, 'user', 0, ?)",
        id, input.username, input.normalized, salt, hash, now,
      );
    } catch (_error) {
      throw new Error("username-taken");
    }
    return this.createSession(id);
  }

  async login(username, password, clientIp = "unknown") {
    const name = safeText(username, 24);
    if (!name || typeof password !== "string" || password.length > 128) throw new Error("invalid-credentials");
    const normalized = name.toLowerCase();
    const ipHash = await sha256Hex(safeText(clientIp, 80) || "unknown");
    const cutoff = Date.now() - 15 * 60 * 1000;
    this.ctx.storage.sql.exec("DELETE FROM login_attempts WHERE attempted_at < ?", cutoff);
    const attempts = this.rows(
      "SELECT COUNT(*) AS count FROM login_attempts WHERE ip_hash = ? AND username_norm = ? AND attempted_at >= ?",
      ipHash, normalized, cutoff,
    )[0]?.count || 0;
    if (attempts >= 10) throw new Error("too-many-attempts");

    const user = this.rows("SELECT * FROM users WHERE username_norm = ?", normalized)[0];
    if (!user) {
      // Do comparable work for unknown usernames to reduce account enumeration by response timing.
      await passwordHash(password, "00000000000000000000000000000000");
      this.recordFailedLogin(ipHash, normalized);
      throw new Error("invalid-credentials");
    }
    const computed = await passwordHash(password, user.password_salt);
    if (!constantTimeEqual(computed, user.password_hash) || user.banned) {
      this.recordFailedLogin(ipHash, normalized);
      throw new Error("invalid-credentials");
    }
    this.ctx.storage.sql.exec("DELETE FROM login_attempts WHERE ip_hash = ? AND username_norm = ?", ipHash, normalized);
    this.ctx.storage.sql.exec("UPDATE users SET last_login_at = ? WHERE id = ?", new Date().toISOString(), user.id);
    return this.createSession(user.id);
  }

  recordFailedLogin(ipHash, usernameNorm) {
    this.ctx.storage.sql.exec(
      "INSERT INTO login_attempts (ip_hash, username_norm, attempted_at) VALUES (?, ?, ?)",
      ipHash, usernameNorm, Date.now(),
    );
  }

  async requireUser(token) {
    if (typeof token !== "string" || token.length < 40 || token.length > 100) throw new Error("unauthorized");
    const tokenHash = await sha256Hex(token);
    const rows = this.rows(
      `SELECT users.id, users.username, users.role, users.banned
       FROM sessions JOIN users ON users.id = sessions.user_id
       WHERE sessions.token_hash = ? AND sessions.expires_at > ?`,
      tokenHash, Date.now(),
    );
    const user = rows[0];
    if (!user || user.banned) throw new Error("unauthorized");
    return user;
  }

  async me(token) {
    const user = await this.requireUser(token);
    const profile = this.rows(
      "SELECT balance_micros, avatar_updated_at FROM users WHERE id = ?",
      user.id,
    )[0] || {};
    return {
      id: user.id,
      username: user.username,
      role: user.role,
      balanceCoins: formatCoins(profile.balance_micros || 0),
      avatarUpdatedAt: profile.avatar_updated_at || "",
    };
  }

  async updateAvatar(token, imageBase64, remove = false) {
    const user = await this.requireUser(token);
    if (remove === true) {
      this.ctx.storage.sql.exec(
        "UPDATE users SET avatar_data = NULL, avatar_updated_at = NULL WHERE id = ?",
        user.id,
      );
      return { ok: true, avatarUpdatedAt: "" };
    }
    if (typeof imageBase64 !== "string" || imageBase64.length < 16 ||
        imageBase64.length > 44000 || imageBase64.length % 4 !== 0 ||
        !/^[A-Za-z0-9+/]+={0,2}$/.test(imageBase64)) {
      throw new Error("invalid-avatar");
    }
    let binary;
    try {
      binary = atob(imageBase64);
    } catch {
      throw new Error("invalid-avatar");
    }
    if (binary.length < 4 || binary.length > 32 * 1024) throw new Error("invalid-avatar");
    const isJpeg = binary.charCodeAt(0) === 0xff &&
      binary.charCodeAt(1) === 0xd8 &&
      binary.charCodeAt(2) === 0xff &&
      binary.charCodeAt(binary.length - 2) === 0xff &&
      binary.charCodeAt(binary.length - 1) === 0xd9;
    if (!isJpeg) throw new Error("invalid-avatar");
    const updatedAt = new Date().toISOString();
    this.ctx.storage.sql.exec(
      "UPDATE users SET avatar_data = ?, avatar_updated_at = ? WHERE id = ?",
      imageBase64,
      updatedAt,
      user.id,
    );
    return { ok: true, avatarUpdatedAt: updatedAt };
  }

  async getAvatar(userId) {
    if (typeof userId !== "string" || !/^[a-f0-9-]{36}$/i.test(userId)) {
      throw new Error("user-not-found");
    }
    const row = this.rows(
      "SELECT avatar_data, avatar_updated_at FROM users WHERE id = ?",
      userId,
    )[0];
    if (!row) throw new Error("user-not-found");
    if (!row.avatar_data) throw new Error("avatar-not-found");
    return { imageBase64: row.avatar_data, updatedAt: row.avatar_updated_at || "" };
  }

  async getAvatarByUsername(username) {
    const name = safeText(username, 24);
    if (!/^[A-Za-z0-9_]{3,24}$/.test(name)) throw new Error("user-not-found");
    const row = this.rows(
      "SELECT avatar_data, avatar_updated_at FROM users WHERE username_norm = ?",
      name.toLowerCase(),
    )[0];
    if (!row) throw new Error("user-not-found");
    if (!row.avatar_data) throw new Error("avatar-not-found");
    return { imageBase64: row.avatar_data, updatedAt: row.avatar_updated_at || "" };
  }

  async createReport(token, targetUsername, reason, details = "") {
    const reporter = await this.requireUser(token);
    const name = safeText(targetUsername, 24);
    const normalized = name.toLowerCase();
    if (!/^[A-Za-z0-9_]{3,24}$/.test(name)) throw new Error("report-target-unavailable");
    if (reason !== "inappropriate_name" && reason !== "inappropriate_avatar") {
      throw new Error("invalid-report-reason");
    }
    const target = this.rows(
      "SELECT id, role, banned FROM users WHERE username_norm = ?",
      normalized,
    )[0];
    if (!target || target.role !== "user" || target.banned) throw new Error("report-target-unavailable");
    if (target.id === reporter.id) throw new Error("cannot-report-self");
    const reportId = crypto.randomUUID();
    const createdAt = new Date().toISOString();
    const note = safeText(details, 300);
    this.ctx.storage.transactionSync(() => {
      const recentCount = Number(this.rows(
        "SELECT COUNT(*) AS count FROM moderation_reports WHERE reporter_id = ? AND created_at >= ?",
        reporter.id,
        new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString(),
      )[0]?.count || 0);
      if (recentCount >= 5) throw new Error("report-limit-reached");
      const duplicate = this.rows(
        "SELECT id FROM moderation_reports WHERE reporter_id = ? AND target_id = ? AND reason = ? AND status = 'pending'",
        reporter.id,
        target.id,
        reason,
      )[0];
      if (duplicate) throw new Error("report-already-submitted");
      this.ctx.storage.sql.exec(
        "INSERT INTO moderation_reports (id, reporter_id, target_id, reason, details, status, created_at) VALUES (?, ?, ?, ?, ?, 'pending', ?)",
        reportId,
        reporter.id,
        target.id,
        reason,
        note,
        createdAt,
      );
    });
    return { ok: true, reportId, status: "pending" };
  }

  async walletInfo(token, depositAddress, paymentsEnabled, paymentsMode = "disabled", paidMatchesEnabled = false, withdrawalsEnabled = false) {
    const user = await this.requireUser(token);
    const row = this.rows("SELECT balance_micros FROM users WHERE id = ?", user.id)[0];
    const balanceMicros = Number(row?.balance_micros || 0);
    const testCreditClaimed = this.rows("SELECT user_id FROM test_credit_claims WHERE user_id = ?", user.id).length > 0;
    return {
      balanceCoins: formatCoins(balanceMicros),
      balanceMicros: String(balanceMicros),
      // A deposit address is exposed only in a deliberately enabled live configuration.
      depositAddress: paymentsMode === "live" && paymentsEnabled === true ? (depositAddress || "") : "",
      paymentsMode,
      testCreditAvailable: paymentsMode === "test" && !testCreditClaimed,
      paymentsEnabled: paymentsMode === "live" && paymentsEnabled === true,
      paidMatchesEnabled: paidMatchesEnabled === true,
      depositRate: "1 USDT = 1 Coin",
      coinUse: "in-game-and-manual-usdt-withdrawals",
      withdrawalsEnabled: withdrawalsEnabled === true,
      minWithdrawalCoins: "8",
      withdrawalNetwork: "TRON TRC20",
      withdrawalRate: "1 Coin = 1 USDT",
    };
  }

  /**
   * Deducts a single player's entry fee before they enter the paid matchmaking queue.
   * The reservation ID is persisted by the lobby first, so retries are idempotent.
   */
  async reserveMatchEntry(reservationId, userId, entryCoins) {
    if (typeof reservationId !== "string" || !/^[a-f0-9-]{36}$/i.test(reservationId) ||
        typeof userId !== "string" || !/^[a-f0-9-]{36}$/i.test(userId)) {
      throw new Error("invalid-match");
    }
    const table = getPaidTable(entryCoins);
    if (!table) throw new Error("invalid-match-table");
    const entryMicros = table.entryCoins * 1_000_000;
    const prizeMicros = table.prizeCoins * 1_000_000;
    const feeMicros = table.feeCoins * 1_000_000;
    const now = new Date().toISOString();
    let balanceAfter = 0;

    this.ctx.storage.transactionSync(() => {
      const existing = this.rows(
        "SELECT id, user_id, entry_micros, status FROM match_entry_reservations WHERE id = ?",
        reservationId,
      )[0];
      if (existing) {
        if (existing.user_id !== userId || Number(existing.entry_micros) !== entryMicros) {
          throw new Error("match-entry-unavailable");
        }
        if (existing.status === "reserved") {
          balanceAfter = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", userId)[0]?.balance_micros || 0);
          return;
        }
        throw new Error("match-entry-already-processed");
      }

      const otherReservation = this.rows(
        "SELECT id FROM match_entry_reservations WHERE user_id = ? AND status = 'reserved' AND id <> ? LIMIT 1",
        userId, reservationId,
      )[0];
      if (otherReservation) throw new Error("match-entry-already-active");

      const user = this.rows(
        "SELECT id, balance_micros, banned FROM users WHERE id = ?",
        userId,
      )[0];
      if (!user || user.banned) throw new Error("match-player-unavailable");
      const balance = Number(user.balance_micros || 0);
      balanceAfter = calculateMatchEntryDebit(balance, entryMicros);

      this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", balanceAfter, userId);
      this.ctx.storage.sql.exec(
        "INSERT INTO match_entry_reservations (id, user_id, entry_micros, prize_micros, fee_micros, status, created_at) VALUES (?, ?, ?, ?, ?, 'reserved', ?)",
        reservationId, userId, entryMicros, prizeMicros, feeMicros, now,
      );
      this.ctx.storage.sql.exec(
        "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_stake', ?, ?, ?, ?)",
        crypto.randomUUID(), userId, -entryMicros, balanceAfter,
        `match-entry:${reservationId}:stake:${userId}`, now,
      );
    });

    return {
      reservationId,
      entryCoins: table.entryCoins,
      balanceCoins: formatCoins(balanceAfter),
      status: "reserved",
    };
  }

  /** Refunds an entry that is still waiting for a match to start. */
  async releaseMatchEntry(reservationId, userId) {
    if (typeof reservationId !== "string" || !/^[a-f0-9-]{36}$/i.test(reservationId) ||
        typeof userId !== "string" || !/^[a-f0-9-]{36}$/i.test(userId)) {
      throw new Error("invalid-match");
    }
    const now = new Date().toISOString();
    let result = { status: "not-found" };

    this.ctx.storage.transactionSync(() => {
      const reservation = this.rows(
        "SELECT id, user_id, entry_micros, status FROM match_entry_reservations WHERE id = ?",
        reservationId,
      )[0];
      if (!reservation) return;
      if (reservation.user_id !== userId) throw new Error("match-entry-unavailable");
      if (!isMatchEntryRefundable(reservation.status)) {
        result = { status: reservation.status };
        return;
      }

      const current = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", userId)[0]?.balance_micros || 0);
      const amount = Number(reservation.entry_micros);
      const balanceAfter = calculateMatchEntryRefund(current, amount);
      this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", balanceAfter, userId);
      this.ctx.storage.sql.exec(
        "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_refund', ?, ?, ?, ?)",
        crypto.randomUUID(), userId, amount, balanceAfter,
        `match-entry:${reservationId}:refund:${userId}`, now,
      );
      this.ctx.storage.sql.exec(
        "UPDATE match_entry_reservations SET status = 'refunded', settled_at = ? WHERE id = ? AND status = 'reserved'",
        now, reservationId,
      );
      result = { status: "refunded", balanceCoins: formatCoins(balanceAfter) };
    });

    return result;
  }

  /**
   * Converts two already-debited queue reservations into one paid match.
   * No wallet deduction happens here; the two entry reservations are committed atomically.
   */
  async createPaidMatchFromEntries(matchId, playerXId, playerOId, entryCoins, reservationXId, reservationOId) {
    for (const id of [matchId, playerXId, playerOId, reservationXId, reservationOId]) {
      if (typeof id !== "string" || !/^[a-f0-9-]{36}$/i.test(id)) throw new Error("invalid-match");
    }
    if (playerXId === playerOId || reservationXId === reservationOId) throw new Error("invalid-match");
    const table = getPaidTable(entryCoins);
    if (!table) throw new Error("invalid-match-table");
    const entryMicros = table.entryCoins * 1_000_000;
    const prizeMicros = table.prizeCoins * 1_000_000;
    const feeMicros = table.feeCoins * 1_000_000;
    const now = new Date().toISOString();

    this.ctx.storage.transactionSync(() => {
      const existingMatch = this.rows("SELECT * FROM paid_matches WHERE id = ?", matchId)[0];
      if (existingMatch) {
        if (existingMatch.status === "reserved" &&
            existingMatch.player_x_id === playerXId &&
            existingMatch.player_o_id === playerOId &&
            Number(existingMatch.entry_micros) === entryMicros) return;
        throw new Error("match-already-processed");
      }

      const reservations = this.rows(
        "SELECT * FROM match_entry_reservations WHERE id IN (?, ?)",
        reservationXId, reservationOId,
      );
      const xEntry = reservations.find((item) => item.id === reservationXId);
      const oEntry = reservations.find((item) => item.id === reservationOId);
      for (const [reservation, expectedUserId] of [[xEntry, playerXId], [oEntry, playerOId]]) {
        assertMatchEntryReservation(reservation, expectedUserId, entryMicros);
        if (Number(reservation.prize_micros) !== prizeMicros ||
            Number(reservation.fee_micros) !== feeMicros) {
          throw new Error("match-entry-unavailable");
        }
      }

      const players = this.rows(
        "SELECT id, banned FROM users WHERE id IN (?, ?)",
        playerXId, playerOId,
      );
      if (players.length !== 2 || players.some((player) => player.banned)) {
        throw new Error("match-player-unavailable");
      }

      this.ctx.storage.sql.exec(
        "INSERT INTO paid_matches (id, player_x_id, player_o_id, entry_micros, prize_micros, fee_micros, status, created_at) VALUES (?, ?, ?, ?, ?, ?, 'reserved', ?)",
        matchId, playerXId, playerOId, entryMicros, prizeMicros, feeMicros, now,
      );
      this.ctx.storage.sql.exec(
        "UPDATE match_entry_reservations SET status = 'committed' WHERE id IN (?, ?) AND status = 'reserved'",
        reservationXId, reservationOId,
      );
    });

    return { matchId, entryCoins: table.entryCoins, prizeCoins: table.prizeCoins, feeCoins: table.feeCoins };
  }

  async reserveMatch(matchId, playerXId, playerOId, entryCoins) {
    if (typeof matchId !== "string" || !/^[a-f0-9-]{36}$/i.test(matchId)) throw new Error("invalid-match");
    if (playerXId === playerOId) throw new Error("invalid-match");
    const table = getPaidTable(entryCoins);
    if (!table) throw new Error("invalid-match-table");
    const entryMicros = table.entryCoins * 1_000_000;
    const prizeMicros = table.prizeCoins * 1_000_000;
    const feeMicros = table.feeCoins * 1_000_000;
    const now = new Date().toISOString();
    this.ctx.storage.transactionSync(() => {
      const existing = this.rows("SELECT id, status FROM paid_matches WHERE id = ?", matchId)[0];
      if (existing) {
        if (existing.status === "reserved") return;
        throw new Error("match-already-processed");
      }
      const players = this.rows(
        "SELECT id, balance_micros, banned FROM users WHERE id IN (?, ?)",
        playerXId, playerOId,
      );
      if (players.length !== 2 || players.some((player) => player.banned)) throw new Error("match-player-unavailable");
      for (const player of players) {
        const balance = Number(player.balance_micros || 0);
        if (!Number.isSafeInteger(balance) || balance < entryMicros) throw new Error("insufficient-balance");
      }
      this.ctx.storage.sql.exec(
        "INSERT INTO paid_matches (id, player_x_id, player_o_id, entry_micros, prize_micros, fee_micros, status, created_at) VALUES (?, ?, ?, ?, ?, ?, 'reserved', ?)",
        matchId, playerXId, playerOId, entryMicros, prizeMicros, feeMicros, now,
      );
      for (const player of players) {
        const balanceAfter = Number(player.balance_micros) - entryMicros;
        this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", balanceAfter, player.id);
        this.ctx.storage.sql.exec(
          "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_stake', ?, ?, ?, ?)",
          crypto.randomUUID(), player.id, -entryMicros, balanceAfter, `match:${matchId}:stake:${player.id}`, now,
        );
      }
    });
    return { matchId, entryCoins: table.entryCoins, prizeCoins: table.prizeCoins, feeCoins: table.feeCoins };
  }

  async settleMatch(matchId, winnerUserId = null) {
    if (typeof matchId !== "string" || !/^[a-f0-9-]{36}$/i.test(matchId)) throw new Error("invalid-match");
    const now = new Date().toISOString();
    let result = null;
    this.ctx.storage.transactionSync(() => {
      const match = this.rows("SELECT * FROM paid_matches WHERE id = ?", matchId)[0];
      if (!match) return;
      if (match.status !== "reserved") {
        result = {
          status: match.status,
          winnerUserId: match.winner_user_id || null,
          prizeCoins: match.status === "settled" ? formatCoins(Number(match.prize_micros)) : "0",
          feeCoins: match.status === "settled" ? formatCoins(Number(match.fee_micros)) : "0",
        };
        return;
      }
      const xId = match.player_x_id;
      const oId = match.player_o_id;
      if (winnerUserId !== xId && winnerUserId !== oId) {
        for (const userId of [xId, oId]) {
          const current = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", userId)[0]?.balance_micros || 0);
          const amount = Number(match.entry_micros);
          const after = current + amount;
          if (!Number.isSafeInteger(after)) throw new Error("balance-overflow");
          this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", after, userId);
          this.ctx.storage.sql.exec(
            "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_refund', ?, ?, ?, ?)",
            crypto.randomUUID(), userId, amount, after, `match:${matchId}:refund:${userId}`, now,
          );
        }
        this.ctx.storage.sql.exec("UPDATE paid_matches SET status = 'refunded', settled_at = ? WHERE id = ?", now, matchId);
        result = { status: "refunded", winnerUserId: null, prizeCoins: "0", feeCoins: "0" };
        return;
      }
      const winnerBalance = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", winnerUserId)[0]?.balance_micros || 0);
      const prize = Number(match.prize_micros);
      const winnerAfter = winnerBalance + prize;
      if (!Number.isSafeInteger(winnerAfter)) throw new Error("balance-overflow");
      this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", winnerAfter, winnerUserId);
      this.ctx.storage.sql.exec(
        "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_prize', ?, ?, ?, ?)",
        crypto.randomUUID(), winnerUserId, prize, winnerAfter, `match:${matchId}:prize`, now,
      );
      const fee = Number(match.fee_micros);
      const platformBalance = Number(this.rows("SELECT balance_micros FROM platform_wallet WHERE id = 1")[0]?.balance_micros || 0);
      const platformAfter = platformBalance + fee;
      if (!Number.isSafeInteger(platformAfter)) throw new Error("balance-overflow");
      this.ctx.storage.sql.exec("UPDATE platform_wallet SET balance_micros = ? WHERE id = 1", platformAfter);
      this.ctx.storage.sql.exec(
        "INSERT INTO platform_ledger (id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, 'match_fee', ?, ?, ?, ?)",
        crypto.randomUUID(), fee, platformAfter, `match:${matchId}:fee`, now,
      );
      this.ctx.storage.sql.exec(
        "UPDATE paid_matches SET status = 'settled', winner_user_id = ?, settled_at = ? WHERE id = ?",
        winnerUserId, now, matchId,
      );
      result = { status: "settled", winnerUserId, prizeCoins: formatCoins(prize), feeCoins: formatCoins(fee) };
    });
    return result || { status: "not-found" };
  }

  /**
   * Atomically reserves all four Trix entries after every seat is filled.
   * The Trix pool keeps the existing 25% platform-fee ratio: 75% to the
   * match winner and 25% to the platform, across four equal player entries.
   */
  async reserveTrixMatch(matchId, playerIds, entryCoins) {
    if (typeof matchId !== "string" || !/^[a-f0-9-]{36}$/i.test(matchId) ||
        !Array.isArray(playerIds) || playerIds.length !== 4 ||
        playerIds.some((id) => typeof id !== "string" || !/^[a-f0-9-]{36}$/i.test(id)) ||
        new Set(playerIds).size !== 4) {
      throw new Error("invalid-match");
    }
    const table = getTrixPaidTable(entryCoins);
    if (!table) throw new Error("invalid-match-table");
    const entryMicros = table.entryCoins * 1_000_000;
    const prizeMicros = table.prizeCoins * 1_000_000;
    const feeMicros = table.feeCoins * 1_000_000;
    if (!Number.isSafeInteger(prizeMicros) || !Number.isSafeInteger(feeMicros) ||
        prizeMicros + feeMicros !== entryMicros * 4) {
      throw new Error("invalid-match-table");
    }
    const now = new Date().toISOString();
    this.ctx.storage.transactionSync(() => {
      const existing = this.rows("SELECT * FROM paid_trix_matches WHERE id = ?", matchId)[0];
      if (existing) {
        const savedIds = JSON.parse(existing.player_ids_json);
        if (existing.status === "reserved" &&
            JSON.stringify(savedIds) === JSON.stringify(playerIds) &&
            Number(existing.entry_micros) === entryMicros) return;
        throw new Error("match-already-processed");
      }
      const activeMatches = this.rows(
        "SELECT player_ids_json FROM paid_trix_matches WHERE status = 'reserved'",
      );
      for (const active of activeMatches) {
        const activeIds = JSON.parse(active.player_ids_json);
        if (activeIds.some((id) => playerIds.includes(id))) {
          throw new Error("match-entry-already-active");
        }
      }
      const placeholders = playerIds.map(() => "?").join(", ");
      const users = this.rows(
        "SELECT id, balance_micros, banned FROM users WHERE id IN (" + placeholders + ")",
        ...playerIds,
      );
      if (users.length !== 4 || users.some((user) => user.banned)) {
        throw new Error("match-player-unavailable");
      }
      for (const user of users) {
        const balance = Number(user.balance_micros || 0);
        if (!Number.isSafeInteger(balance) || balance < entryMicros) {
          throw new Error("insufficient-balance");
        }
      }
      this.ctx.storage.sql.exec(
        "INSERT INTO paid_trix_matches (id, player_ids_json, entry_micros, prize_micros, fee_micros, status, created_at) VALUES (?, ?, ?, ?, ?, 'reserved', ?)",
        matchId, JSON.stringify(playerIds), entryMicros, prizeMicros, feeMicros, now,
      );
      for (const user of users) {
        const balanceAfter = Number(user.balance_micros) - entryMicros;
        this.ctx.storage.sql.exec(
          "UPDATE users SET balance_micros = ? WHERE id = ?",
          balanceAfter, user.id,
        );
        this.ctx.storage.sql.exec(
          "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_stake', ?, ?, ?, ?)",
          crypto.randomUUID(), user.id, -entryMicros, balanceAfter,
          "trix-match:" + matchId + ":stake:" + user.id, now,
        );
      }
    });
    return {
      matchId,
      entryCoins: table.entryCoins,
      prizeCoins: formatCoins(prizeMicros),
      feeCoins: formatCoins(feeMicros),
      status: "reserved",
    };
  }

  /** Winner settlement or full refund for a cancelled/unfinished paid Trix table. */
  async settleTrixMatch(matchId, winnerUserId = null) {
    if (typeof matchId !== "string" || !/^[a-f0-9-]{36}$/i.test(matchId)) {
      throw new Error("invalid-match");
    }
    const now = new Date().toISOString();
    let result = null;
    this.ctx.storage.transactionSync(() => {
      const match = this.rows("SELECT * FROM paid_trix_matches WHERE id = ?", matchId)[0];
      if (!match) return;
      const playerIds = JSON.parse(match.player_ids_json);
      if (match.status !== "reserved") {
        result = {
          status: match.status,
          winnerUserId: match.winner_user_id || null,
          prizeCoins: match.status === "settled" ? formatCoins(Number(match.prize_micros)) : "0",
          feeCoins: match.status === "settled" ? formatCoins(Number(match.fee_micros)) : "0",
        };
        return;
      }
      if (!playerIds.includes(winnerUserId)) {
        for (const userId of playerIds) {
          const current = Number(this.rows(
            "SELECT balance_micros FROM users WHERE id = ?", userId,
          )[0]?.balance_micros || 0);
          const amount = Number(match.entry_micros);
          const after = current + amount;
          if (!Number.isSafeInteger(after)) throw new Error("balance-overflow");
          this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", after, userId);
          this.ctx.storage.sql.exec(
            "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_refund', ?, ?, ?, ?)",
            crypto.randomUUID(), userId, amount, after, "trix-match:" + matchId + ":refund:" + userId, now,
          );
        }
        this.ctx.storage.sql.exec(
          "UPDATE paid_trix_matches SET status = 'refunded', settled_at = ? WHERE id = ?",
          now, matchId,
        );
        result = { status: "refunded", winnerUserId: null, prizeCoins: "0", feeCoins: "0" };
        return;
      }
      const winnerBalance = Number(this.rows(
        "SELECT balance_micros FROM users WHERE id = ?", winnerUserId,
      )[0]?.balance_micros || 0);
      const prize = Number(match.prize_micros);
      const winnerAfter = winnerBalance + prize;
      if (!Number.isSafeInteger(winnerAfter)) throw new Error("balance-overflow");
      this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", winnerAfter, winnerUserId);
      this.ctx.storage.sql.exec(
        "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'match_prize', ?, ?, ?, ?)",
        crypto.randomUUID(), winnerUserId, prize, winnerAfter, "trix-match:" + matchId + ":prize", now,
      );
      const fee = Number(match.fee_micros);
      const platformBalance = Number(this.rows(
        "SELECT balance_micros FROM platform_wallet WHERE id = 1",
      )[0]?.balance_micros || 0);
      const platformAfter = platformBalance + fee;
      if (!Number.isSafeInteger(platformAfter)) throw new Error("balance-overflow");
      this.ctx.storage.sql.exec("UPDATE platform_wallet SET balance_micros = ? WHERE id = 1", platformAfter);
      this.ctx.storage.sql.exec(
        "INSERT INTO platform_ledger (id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, 'match_fee', ?, ?, ?, ?)",
        crypto.randomUUID(), fee, platformAfter, "trix-match:" + matchId + ":fee", now,
      );
      this.ctx.storage.sql.exec(
        "UPDATE paid_trix_matches SET status = 'settled', winner_user_id = ?, settled_at = ? WHERE id = ?",
        winnerUserId, now, matchId,
      );
      result = {
        status: "settled",
        winnerUserId,
        prizeCoins: formatCoins(prize),
        feeCoins: formatCoins(fee),
      };
    });
    return result || { status: "not-found" };
  }

  async testCredit(token, amountCoins = 20) {
    const user = await this.requireUser(token);
    if (!Number.isInteger(amountCoins) || amountCoins !== 20) throw new Error("invalid-test-credit");
    const amountMicros = 20_000_000;
    const now = new Date().toISOString();
    let balance = 0;
    try {
      this.ctx.storage.transactionSync(() => {
        const existing = this.rows("SELECT user_id FROM test_credit_claims WHERE user_id = ?", user.id)[0];
        if (existing) throw new Error("test-credit-already-used");
        const currentBalance = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", user.id)[0]?.balance_micros || 0);
        if (!Number.isSafeInteger(currentBalance) || currentBalance + amountMicros > Number.MAX_SAFE_INTEGER) throw new Error("balance-overflow");
        this.ctx.storage.sql.exec("INSERT INTO test_credit_claims (user_id, created_at) VALUES (?, ?)", user.id, now);
        this.ctx.storage.sql.exec("UPDATE users SET balance_micros = balance_micros + ? WHERE id = ?", amountMicros, user.id);
        balance = currentBalance + amountMicros;
        this.ctx.storage.sql.exec(
          "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'test_credit', ?, ?, ?, ?)",
          crypto.randomUUID(), user.id, amountMicros, balance, `test-credit:${user.id}`, now,
        );
      });
    } catch (error) {
      if (error instanceof Error && ["test-credit-already-used", "balance-overflow"].includes(error.message)) throw error;
      throw new Error("test-credit-failed");
    }
    return { credit: { amountCoins: "20", status: "simulated" }, wallet: { balanceCoins: formatCoins(balance) } };
  }

  async requestWithdrawal(token, amountCoins, destination, requestKey) {
    const user = await this.requireUser(token);
    if (typeof requestKey !== "string" || !/^[a-f0-9-]{36}$/i.test(requestKey)) throw new Error("invalid-withdrawal-request");
    if (!Number.isInteger(amountCoins) || amountCoins < 8 || amountCoins > 100000) throw new Error("withdrawal-minimum");
    const safeDestination = safeText(destination, 64);
    try {
      await tronAddressHex(safeDestination);
    } catch {
      throw new Error("invalid-withdrawal-address");
    }
    const amountMicros = amountCoins * 1_000_000;
    if (!Number.isSafeInteger(amountMicros)) throw new Error("invalid-withdrawal-request");
    const now = new Date().toISOString();
    const withdrawalId = crypto.randomUUID();
    let balance = 0;
    let existingRequest = null;
    this.ctx.storage.transactionSync(() => {
      existingRequest = this.rows("SELECT id, amount_micros, destination, status, created_at FROM withdrawal_requests WHERE request_key = ? AND user_id = ?", requestKey, user.id)[0] || null;
      if (existingRequest) {
        if (Number(existingRequest.amount_micros) !== amountMicros || existingRequest.destination !== safeDestination) {
          throw new Error("invalid-withdrawal-request");
        }
        balance = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", user.id)[0]?.balance_micros || 0);
        return;
      }
      const currentBalance = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", user.id)[0]?.balance_micros || 0);
      if (!Number.isSafeInteger(currentBalance) || currentBalance < amountMicros) throw new Error("insufficient-balance");
      this.ctx.storage.sql.exec("UPDATE users SET balance_micros = balance_micros - ? WHERE id = ?", amountMicros, user.id);
      balance = currentBalance - amountMicros;
      this.ctx.storage.sql.exec(
        "INSERT INTO withdrawal_requests (id, user_id, amount_micros, destination, status, created_at, request_key) VALUES (?, ?, ?, ?, 'pending', ?, ?)",
        withdrawalId, user.id, amountMicros, safeDestination, now, requestKey,
      );
      this.ctx.storage.sql.exec(
        "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'withdrawal_request', ?, ?, ?, ?)",
        crypto.randomUUID(), user.id, -amountMicros, balance, "withdrawal:" + withdrawalId + ":request", now,
      );
    });
    const withdrawal = existingRequest
      ? { id: existingRequest.id, amountCoins: formatCoins(Number(existingRequest.amount_micros)), status: existingRequest.status, createdAt: existingRequest.created_at, destination: existingRequest.destination }
      : { id: withdrawalId, amountCoins: formatCoins(amountMicros), status: "pending", createdAt: now, destination: safeDestination };
    return { withdrawal, wallet: { balanceCoins: formatCoins(balance) } };
  }

  async userWithdrawals(token) {
    const user = await this.requireUser(token);
    return this.rows(
      "SELECT id, amount_micros, status, created_at, payout_txid, reviewed_at FROM withdrawal_requests WHERE user_id = ? ORDER BY created_at DESC LIMIT 25",
      user.id,
    ).map((row) => ({
      id: row.id,
      amountCoins: formatCoins(Number(row.amount_micros)),
      status: row.status,
      createdAt: row.created_at,
      payoutTxid: row.payout_txid || "",
      reviewedAt: row.reviewed_at || "",
    }));
  }

  async adminWithdrawals(token) {
    await this.requireAdmin(token);
    return this.rows(
      `SELECT withdrawal_requests.id, users.username, withdrawal_requests.amount_micros,
              withdrawal_requests.destination, withdrawal_requests.status, withdrawal_requests.created_at,
              withdrawal_requests.payout_txid, withdrawal_requests.reviewed_at, withdrawal_requests.review_note,
              withdrawal_requests.reviewed_by
       FROM withdrawal_requests JOIN users ON users.id = withdrawal_requests.user_id
       ORDER BY withdrawal_requests.created_at DESC LIMIT 100`,
    ).map((row) => ({
      id: row.id, username: row.username, amountCoins: formatCoins(Number(row.amount_micros)),
      destination: row.destination, status: row.status, createdAt: row.created_at,
      payoutTxid: row.payout_txid || "", reviewedAt: row.reviewed_at || "", reviewNote: row.review_note || "",
      reviewedBy: row.reviewed_by || "",
    }));
  }

  async reviewWithdrawal(token, withdrawalId, action, payoutTxid = "") {
    const admin = await this.requireAdmin(token);
    if (typeof withdrawalId !== "string" || !/^[a-f0-9-]{36}$/i.test(withdrawalId)) {
      throw new Error("invalid-withdrawal-request");
    }
    if (!["paid", "reject"].includes(action)) throw new Error("invalid-withdrawal-request");
    const txid = String(payoutTxid || "").trim().toLowerCase();
    if (action === "paid" && !/^[0-9a-f]{64}$/.test(txid)) throw new Error("invalid-payout-txid");
    const now = new Date().toISOString();
    let result = null;
    this.ctx.storage.transactionSync(() => {
      const request = this.rows("SELECT id, user_id, amount_micros, status FROM withdrawal_requests WHERE id = ?", withdrawalId)[0];
      if (!request) throw new Error("withdrawal-not-found");
      if (request.status !== "pending") throw new Error("withdrawal-already-reviewed");
      if (action === "paid") {
        const used = this.rows("SELECT id FROM withdrawal_requests WHERE payout_txid = ?", txid)[0];
        if (used) throw new Error("payout-txid-used");
        this.ctx.storage.sql.exec(
          "UPDATE withdrawal_requests SET status = 'paid', payout_txid = ?, reviewed_at = ?, review_note = 'Manual USDT transfer completed', reviewed_by = ? WHERE id = ? AND status = 'pending'",
          txid, now, admin.id, withdrawalId,
        );
        result = { id: withdrawalId, status: "paid", payoutTxid: txid, reviewedAt: now };
        return;
      }
      const amount = Number(request.amount_micros);
      const currentBalance = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", request.user_id)[0]?.balance_micros || 0);
      const balanceAfter = currentBalance + amount;
      if (!Number.isSafeInteger(amount) || amount <= 0 || !Number.isSafeInteger(balanceAfter) || balanceAfter > Number.MAX_SAFE_INTEGER) {
        throw new Error("balance-overflow");
      }
      this.ctx.storage.sql.exec("UPDATE users SET balance_micros = ? WHERE id = ?", balanceAfter, request.user_id);
      this.ctx.storage.sql.exec(
        "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'withdrawal_refund', ?, ?, ?, ?)",
        crypto.randomUUID(), request.user_id, amount, balanceAfter, "withdrawal:" + withdrawalId + ":refund", now,
      );
      this.ctx.storage.sql.exec(
        "UPDATE withdrawal_requests SET status = 'rejected', reviewed_at = ?, review_note = 'Rejected by administrator; Coins refunded', reviewed_by = ? WHERE id = ? AND status = 'pending'",
        now, admin.id, withdrawalId,
      );
      result = { id: withdrawalId, status: "rejected", reviewedAt: now, wallet: { balanceCoins: formatCoins(balanceAfter) } };
    });
    return { withdrawal: result };
  }

  async consumeDepositAttempt(token) {
    const user = await this.requireUser(token);
    const now = Date.now();
    const cutoff = now - 10 * 60 * 1000;
    this.ctx.storage.sql.exec("DELETE FROM deposit_attempts WHERE attempted_at < ?", cutoff);
    const attempts = Number(this.rows(
      "SELECT COUNT(*) AS count FROM deposit_attempts WHERE user_id = ? AND attempted_at >= ?",
      user.id, cutoff,
    )[0]?.count || 0);
    if (attempts >= 10) throw new Error("deposit-too-many-attempts");
    this.ctx.storage.sql.exec(
      "INSERT INTO deposit_attempts (user_id, attempted_at) VALUES (?, ?)",
      user.id, now,
    );
    return { ok: true };
  }

  async creditDeposit(token, verified) {
    const user = await this.requireUser(token);
    const amountMicros = Number(verified?.amountMicros);
    const txid = String(verified?.txid || "").toLowerCase();
    if (!Number.isSafeInteger(amountMicros) || amountMicros <= 0 || !/^[0-9a-f]{64}$/.test(txid)) {
      throw new Error("invalid-deposit-data");
    }

    const now = new Date().toISOString();
    let balance = 0;
    try {
      this.ctx.storage.transactionSync(() => {
        const sql = this.ctx.storage.sql;
        const alreadyUsed = this.rows("SELECT txid FROM deposits WHERE txid = ?", txid)[0];
        if (alreadyUsed) throw new Error("txid-used");
        sql.exec(
          "INSERT INTO deposits (txid, user_id, sender_hex, amount_micros, block_number, block_timestamp, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
          txid, user.id, String(verified.sender || ""), amountMicros,
          Number(verified.blockNumber || 0), Number(verified.blockTimestamp || 0), now,
        );
        const currentBalance = Number(this.rows("SELECT balance_micros FROM users WHERE id = ?", user.id)[0]?.balance_micros || 0);
        if (!Number.isSafeInteger(currentBalance) || currentBalance + amountMicros > Number.MAX_SAFE_INTEGER) {
          throw new Error("balance-overflow");
        }
        sql.exec("UPDATE users SET balance_micros = balance_micros + ? WHERE id = ?", amountMicros, user.id);
        balance = currentBalance + amountMicros;
        sql.exec(
          "INSERT INTO wallet_ledger (id, user_id, entry_type, amount_micros, balance_after_micros, reference, created_at) VALUES (?, ?, 'deposit', ?, ?, ?, ?)",
          crypto.randomUUID(), user.id, amountMicros, balance, `tron:${txid}`, now,
        );
      });
      return {
        deposit: { txid, amountCoins: formatCoins(amountMicros), createdAt: now, status: "credited" },
        wallet: { balanceCoins: formatCoins(balance) },
      };
    } catch (error) {
      if (error instanceof Error && ["txid-used", "balance-overflow"].includes(error.message)) throw error;
      const duplicate = this.rows("SELECT txid FROM deposits WHERE txid = ?", txid)[0];
      if (duplicate) throw new Error("txid-used");
      throw new Error("deposit-credit-failed");
    }
  }

  async adminDeposits(token) {
    await this.requireAdmin(token);
    return this.rows(
      `SELECT deposits.txid, users.username, deposits.amount_micros, deposits.sender_hex,
              deposits.block_number, deposits.created_at
       FROM deposits JOIN users ON users.id = deposits.user_id
       ORDER BY deposits.created_at DESC LIMIT 100`,
    ).map((row) => ({
      txid: row.txid,
      username: row.username,
      amountCoins: formatCoins(Number(row.amount_micros)),
      senderHex: row.sender_hex,
      blockNumber: row.block_number,
      createdAt: row.created_at,
    }));
  }

  async logout(token) {
    if (typeof token === "string" && token.length >= 40 && token.length <= 100) {
      const tokenHash = await sha256Hex(token);
      this.ctx.storage.sql.exec("DELETE FROM sessions WHERE token_hash = ?", tokenHash);
    }
    return { ok: true };
  }

  async bootstrapAdmin(username, password, bootstrapKey) {
    const configuredKey = this.env.ADMIN_BOOTSTRAP_KEY || "";
    if (!configuredKey || !constantTimeEqual(String(bootstrapKey || ""), configuredKey)) {
      throw new Error("bootstrap-key-invalid");
    }
    const admins = this.rows("SELECT COUNT(*) AS count FROM users WHERE role = 'admin'")[0]?.count || 0;
    if (admins > 0) throw new Error("bootstrap-already-used");
    const input = validateCredentials(username, password);
    const id = crypto.randomUUID();
    const salt = randomHex(16);
    const hash = await passwordHash(input.password, salt);
    try {
      this.ctx.storage.sql.exec(
        "INSERT INTO users (id, username, username_norm, password_salt, password_hash, role, banned, created_at) VALUES (?, ?, ?, ?, ?, 'admin', 0, ?)",
        id, input.username, input.normalized, salt, hash, new Date().toISOString(),
      );
    } catch (_error) {
      throw new Error("username-taken");
    }
    return this.createSession(id);
  }

  async adminStats(token) {
    await this.requireAdmin(token);
    const users = this.rows("SELECT COUNT(*) AS count FROM users WHERE role = 'user'")[0]?.count || 0;
    const banned = this.rows("SELECT COUNT(*) AS count FROM users WHERE banned = 1")[0]?.count || 0;
    const admins = this.rows("SELECT COUNT(*) AS count FROM users WHERE role = 'admin'")[0]?.count || 0;
    const platformBalance = Number(this.rows("SELECT balance_micros FROM platform_wallet WHERE id = 1")[0]?.balance_micros || 0);
    const pendingMatches = Number(this.rows("SELECT COUNT(*) AS count FROM paid_matches WHERE status = 'reserved'")[0]?.count || 0);
    return { users, banned, admins, platformBalanceCoins: formatCoins(platformBalance), pendingMatches };
  }

  async adminReports(token) {
    await this.requireAdmin(token);
    return this.rows(
      `SELECT reports.id, reports.reason, reports.details, reports.status, reports.created_at,
              reporter.username AS reporter_username,
              target.id AS target_id, target.username AS target_username,
              target.avatar_updated_at, target.banned AS target_banned
       FROM moderation_reports AS reports
       JOIN users AS reporter ON reporter.id = reports.reporter_id
       JOIN users AS target ON target.id = reports.target_id
       WHERE reports.status = 'pending'
       ORDER BY reports.created_at ASC
       LIMIT 100`,
    );
  }

  async resolveReport(token, reportId, action) {
    const actor = await this.requireAdmin(token);
    if (typeof reportId !== "string" || !/^[a-f0-9-]{36}$/i.test(reportId) ||
        (action !== "dismiss" && action !== "ban")) {
      throw new Error("invalid-report");
    }
    const now = new Date().toISOString();
    this.ctx.storage.transactionSync(() => {
      const report = this.rows(
        "SELECT id, target_id, status FROM moderation_reports WHERE id = ?",
        reportId,
      )[0];
      if (!report) throw new Error("report-not-found");
      if (report.status !== "pending") throw new Error("report-already-reviewed");
      if (action === "ban") {
        const target = this.rows("SELECT id, role FROM users WHERE id = ?", report.target_id)[0];
        if (!target) throw new Error("user-not-found");
        if (target.role === "admin" || target.id === actor.id) throw new Error("cannot-change-admin");
        this.ctx.storage.sql.exec("UPDATE users SET banned = 1 WHERE id = ?", target.id);
        this.ctx.storage.sql.exec("DELETE FROM sessions WHERE user_id = ?", target.id);
      }
      this.ctx.storage.sql.exec(
        "UPDATE moderation_reports SET status = ?, reviewed_at = ?, reviewed_by = ? WHERE id = ?",
        action === "ban" ? "banned" : "dismissed",
        now,
        actor.id,
        reportId,
      );
    });
    return { ok: true, status: action === "ban" ? "banned" : "dismissed" };
  }

  async requireAdmin(token) {
    const user = await this.requireUser(token);
    if (user.role !== "admin") throw new Error("forbidden");
    return user;
  }

  async adminUsers(token) {
    await this.requireAdmin(token);
    return this.rows(
      "SELECT id, username, role, banned, created_at, last_login_at FROM users ORDER BY created_at DESC LIMIT 200",
    );
  }

  async setBanned(token, targetId, banned) {
    const actor = await this.requireAdmin(token);
    const target = this.rows("SELECT id, role FROM users WHERE id = ?", targetId)[0];
    if (!target) throw new Error("user-not-found");
    if (target.role === "admin" || target.id === actor.id) throw new Error("cannot-change-admin");
    this.ctx.storage.sql.exec("UPDATE users SET banned = ? WHERE id = ?", banned ? 1 : 0, targetId);
    if (banned) this.ctx.storage.sql.exec("DELETE FROM sessions WHERE user_id = ?", targetId);
    return { ok: true };
  }
}
