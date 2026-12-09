import { AccountStore } from "./account-store.js";
import { ADMIN_HTML } from "./admin-page.js";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Access-Control-Max-Age": "86400",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...corsHeaders },
  });
}

function bearer(request) {
  const value = request.headers.get("Authorization") || "";
  return value.startsWith("Bearer ") ? value.slice(7) : "";
}

async function bodyJson(request) {
  const length = Number(request.headers.get("Content-Length") || 0);
  if (length > 8192) throw new Error("request-too-large");
  try {
    return await request.json();
  } catch (_error) {
    throw new Error("invalid-json");
  }
}

function errorResponse(error) {
  const code = error instanceof Error ? error.message : "server-error";
  const map = {
    "invalid-username": [400, "Username must be 3–24 characters: letters, numbers or underscore."],
    "invalid-password": [400, "Password must be 10–128 characters."],
    "username-taken": [409, "username-taken"],
    "invalid-credentials": [401, "invalid-credentials"],
    "too-many-attempts": [429, "too-many-attempts"],
    unauthorized: [401, "unauthorized"],
    forbidden: [403, "forbidden"],
    "bootstrap-key-invalid": [403, "bootstrap-key-invalid"],
    "bootstrap-already-used": [409, "bootstrap-already-used"],
    "user-not-found": [404, "user-not-found"],
    "cannot-change-admin": [400, "cannot-change-admin"],
    "request-too-large": [413, "request-too-large"],
    "invalid-json": [400, "invalid-json"],
  };
  const [status, message] = map[code] || [500, "server-error"];
  return json({ error: message }, status);
}

function applySecurityHeaders(response) {
  const headers = new Headers(response.headers);
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("Referrer-Policy", "no-referrer");
  headers.set("X-Frame-Options", "DENY");
  return new Response(response.body, { status: response.status, statusText: response.statusText, headers });
}

export { AccountStore };

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders });
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return applySecurityHeaders(json({ ok: true, app: "Sham Play API", storage: "Durable Objects SQLite" }));
    }
    if (url.pathname === "/admin" || url.pathname === "/admin/") {
      return applySecurityHeaders(new Response(ADMIN_HTML, {
        headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" },
      }));
    }

    const storeId = env.ACCOUNTS.idFromName("sham-play-account-store-v1");
    const store = env.ACCOUNTS.get(storeId);

    try {
      let result;
      if (request.method === "POST" && url.pathname === "/api/register") {
        const body = await bodyJson(request);
        result = await store.register(body.username, body.password);
        return applySecurityHeaders(json(result, 201));
      }
      if (request.method === "POST" && url.pathname === "/api/login") {
        const body = await bodyJson(request);
        result = await store.login(body.username, body.password, request.headers.get("CF-Connecting-IP") || "unknown");
        return applySecurityHeaders(json(result));
      }
      if (request.method === "POST" && url.pathname === "/api/logout") {
        result = await store.logout(bearer(request));
        return applySecurityHeaders(json(result));
      }
      if (request.method === "GET" && url.pathname === "/api/me") {
        result = await store.me(bearer(request));
        return applySecurityHeaders(json({ user: result }));
      }
      if (request.method === "POST" && url.pathname === "/api/admin/bootstrap") {
        const body = await bodyJson(request);
        result = await store.bootstrapAdmin(body.username, body.password, body.bootstrapKey);
        return applySecurityHeaders(json(result, 201));
      }
      if (request.method === "GET" && url.pathname === "/api/admin/stats") {
        result = await store.adminStats(bearer(request));
        return applySecurityHeaders(json(result));
      }
      if (request.method === "GET" && url.pathname === "/api/admin/users") {
        result = await store.adminUsers(bearer(request));
        return applySecurityHeaders(json({ users: result }));
      }
      const userAction = url.pathname.match(/^\/api\/admin\/users\/([a-f0-9-]+)\/(ban|unban)$/i);
      if (request.method === "POST" && userAction) {
        result = await store.setBanned(bearer(request), userAction[1], userAction[2].toLowerCase() === "ban");
        return applySecurityHeaders(json(result));
      }
      return applySecurityHeaders(json({ error: "not-found" }, 404));
    } catch (error) {
      return applySecurityHeaders(errorResponse(error));
    }
  },
};
