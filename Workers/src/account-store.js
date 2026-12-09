import { DurableObject } from "cloudflare:workers";

const encoder = new TextEncoder();
const PBKDF2_ITERATIONS = 120000;
const SESSION_DAYS = 30;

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
  if (typeof password !== "string" || password.length < 10 || password.length > 128) {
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
    return { id: user.id, username: user.username, role: user.role };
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
    return { users, banned, admins };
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
