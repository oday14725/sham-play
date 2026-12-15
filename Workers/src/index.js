import { AccountStore } from "./account-store.js";
import { GameLobby } from "./game-lobby.js";
import { TrixLobby } from "./trix-lobby.js";
import { ADMIN_HTML } from "./admin-page.js";
import { verifyUsdtDeposit } from "./tron-verifier.js";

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

async function bodyJson(request, maxBytes = 8192) {
  const lengthHeader = request.headers.get("Content-Length");
  const declaredLength = lengthHeader === null ? null : Number(lengthHeader);
  if (declaredLength !== null && (!Number.isSafeInteger(declaredLength) || declaredLength < 0 || declaredLength > maxBytes)) {
    throw new Error("request-too-large");
  }
  const reader = request.body?.getReader();
  if (!reader) throw new Error("invalid-json");
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel();
        throw new Error("request-too-large");
      }
      chunks.push(value);
    }
    const bytes = new Uint8Array(total);
    let offset = 0;
    for (const chunk of chunks) {
      bytes.set(chunk, offset);
      offset += chunk.byteLength;
    }
    return JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes));
  } catch (error) {
    if (error instanceof Error && error.message === "request-too-large") throw error;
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
    "invalid-avatar": [400, "invalid-avatar"],
    "avatar-not-found": [404, "avatar-not-found"],
    "invalid-report-reason": [400, "invalid-report-reason"],
    "report-target-unavailable": [404, "report-target-unavailable"],
    "cannot-report-self": [400, "cannot-report-self"],
    "report-already-submitted": [409, "report-already-submitted"],
    "report-already-reviewed": [409, "report-already-reviewed"],
    "report-limit-reached": [429, "report-limit-reached"],
    "invalid-report": [400, "invalid-report"],
    "report-not-found": [404, "report-not-found"],
    "payments-disabled": [503, "payments-disabled"],
    "withdrawals-disabled": [403, "withdrawals-disabled"],
    "invalid-withdrawal-address": [400, "invalid-withdrawal-address"],
    "invalid-withdrawal-request": [400, "invalid-withdrawal-request"],
    "invalid-payout-txid": [400, "invalid-payout-txid"],
    "withdrawal-not-found": [404, "withdrawal-not-found"],
    "withdrawal-already-reviewed": [409, "withdrawal-already-reviewed"],
    "payout-txid-used": [409, "payout-txid-used"],
    "test-mode-disabled": [503, "test-mode-disabled"],
    "test-credit-already-used": [409, "test-credit-already-used"],
    "invalid-test-credit": [400, "invalid-test-credit"],
    "test-credit-failed": [500, "test-credit-failed"],
    "withdrawal-minimum": [400, "withdrawal-minimum"],
    "invalid-test-destination": [400, "invalid-test-destination"],
    "invalid-test-withdrawal": [400, "invalid-test-withdrawal"],
    "insufficient-balance": [409, "insufficient-balance"],
    "tron-api-not-configured": [503, "tron-api-not-configured"],
    "deposit-block-boundary-required": [503, "deposit-configuration-incomplete"],
    "wallet-not-configured": [503, "wallet-not-configured"],
    "invalid-txid": [400, "invalid-txid"],
    "tx-not-found": [404, "tx-not-found"],
    "tx-not-confirmed": [409, "tx-not-confirmed"],
    "tx-before-deposits-enabled": [409, "tx-before-deposits-enabled"],
    "tx-failed": [400, "tx-failed"],
    "tx-not-for-wallet": [400, "tx-not-for-wallet"],
    "txid-used": [409, "txid-used"],
    "deposit-amount-too-large": [400, "deposit-amount-too-large"],
    "invalid-tron-address": [500, "payment-address-misconfigured"],
    "tron-unavailable": [503, "tron-unavailable"],
    "tron-rate-limited": [503, "tron-rate-limited"],
    "tron-invalid-response": [502, "tron-invalid-response"],
    "invalid-deposit-data": [400, "invalid-deposit-data"],
    "deposit-credit-failed": [500, "deposit-credit-failed"],
    "deposit-too-many-attempts": [429, "deposit-too-many-attempts"],
    "balance-overflow": [400, "balance-overflow"],
    "invalid-match": [400, "invalid-match"],
    "invalid-match-table": [400, "invalid-match-table"],
    "match-already-processed": [409, "match-already-processed"],
    "match-player-unavailable": [409, "match-player-unavailable"],
    "match-settlement-not-committed": [503, "match-settlement-not-committed"],
    "match-not-found": [404, "match-not-found"],
    "paid-matches-disabled": [503, "paid-matches-disabled"],
    "match-balance-check-failed": [409, "match-balance-check-failed"],
    "settlement-pending": [503, "settlement-pending"],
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

export { AccountStore, GameLobby };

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

    if (url.pathname === "/api/game/ws") {
      if (request.method !== "GET" || url.pathname !== "/api/game/ws" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
        return applySecurityHeaders(json({ error: "websocket-upgrade-required" }, 426));
      }
      const lobbyId = env.GAME_LOBBY.idFromName("sham-play-public-lobby-v1");
      const lobby = env.GAME_LOBBY.get(lobbyId);
      return lobby.fetch(request);
    }

    if (url.pathname === "/api/trix/ws") {
      if (request.method !== "GET" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
        return applySecurityHeaders(json({ error: "websocket-upgrade-required" }, 426));
      }
      const lobbyId = env.TRIX_LOBBY.idFromName("sham-play-trix-lobby-v1");
      const lobby = env.TRIX_LOBBY.get(lobbyId);
      return lobby.fetch(request);
    }

    const storeId = env.ACCOUNTS.idFromName("sham-play-account-store-v1");
    const store = env.ACCOUNTS.get(storeId);

    try {
      let result;
      if (request.method === "POST" && url.pathname === "/api/game/leave") {
        const user = await store.me(bearer(request));
        const lobbyId = env.GAME_LOBBY.idFromName("sham-play-public-lobby-v1");
        const lobby = env.GAME_LOBBY.get(lobbyId);
        const leaveResponse = await lobby.fetch(new Request("https://game-lobby.internal/internal/leave", {
          method: "POST",
          headers: { "X-User-Id": user.id },
        }));
        const leaveResult = await leaveResponse.json();
        return applySecurityHeaders(json(leaveResult, leaveResponse.status));
      }
      const avatarMatch = url.pathname.match(/^\/api\/users\/([a-f0-9-]{36})\/avatar$/i);
      if (request.method === "GET" && avatarMatch) {
        const avatar = await store.getAvatar(avatarMatch[1]);
        const bytes = Uint8Array.from(atob(avatar.imageBase64), (character) => character.charCodeAt(0));
        return applySecurityHeaders(new Response(bytes, {
          headers: {
            ...corsHeaders,
            "Content-Type": "image/jpeg",
            "Cache-Control": "no-store, no-cache, max-age=0, must-revalidate",
            Pragma: "no-cache",
            ETag: `"${avatar.updatedAt}"`,
          },
        }));
      }
      const playerAvatarMatch = url.pathname.match(/^\/api\/players\/([A-Za-z0-9_]{3,24})\/avatar$/);
      if (request.method === "GET" && playerAvatarMatch) {
        const avatar = await store.getAvatarByUsername(playerAvatarMatch[1]);
        const bytes = Uint8Array.from(atob(avatar.imageBase64), (character) => character.charCodeAt(0));
        return applySecurityHeaders(new Response(bytes, {
          headers: {
            ...corsHeaders,
            "Content-Type": "image/jpeg",
            "Cache-Control": "no-store, no-cache, max-age=0, must-revalidate",
            Pragma: "no-cache",
            ETag: `"${avatar.updatedAt}"`,
          },
        }));
      }
      if (request.method === "POST" && url.pathname === "/api/profile/avatar") {
        const body = await bodyJson(request, 64 * 1024);
        result = await store.updateAvatar(bearer(request), body.imageBase64, body.remove === true);
        return applySecurityHeaders(json(result));
      }
      if (request.method === "POST" && url.pathname === "/api/reports") {
        const body = await bodyJson(request);
        result = await store.createReport(bearer(request), body.targetUsername, body.reason, body.details || "");
        return applySecurityHeaders(json(result, 201));
      }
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
      if (request.method === "GET" && url.pathname === "/api/wallet") {
        const token = bearer(request);
        await store.me(token);
        let minDepositBlock = Number(env.TRON_MIN_DEPOSIT_BLOCK);
        if (env.PAYMENTS_ENABLED === "true" && env.PAYMENTS_MODE === "live"
          && env.TRON_RECEIVE_ADDRESS && env.TRONGRID_API_KEY) {
          try {
            minDepositBlock = await store.getOrInitializeTronDepositStartBlock();
          } catch {
            minDepositBlock = 0;
          }
        }
        const depositConfigReady = env.PAYMENTS_ENABLED === "true"
          && Boolean(env.TRON_RECEIVE_ADDRESS && env.TRONGRID_API_KEY)
          && Number.isSafeInteger(minDepositBlock) && minDepositBlock > 0;
        const mode = env.PAYMENTS_MODE === "live" && depositConfigReady
          ? "live"
          : (env.PAYMENTS_MODE === "test" ? "test" : "disabled");
        result = await store.walletInfo(
          token,
          env.TRON_RECEIVE_ADDRESS || "",
          depositConfigReady,
          mode,
          env.PAID_MATCHES_ENABLED === "true",
          env.WITHDRAWALS_ENABLED === "true" && env.PAYMENTS_ENABLED === "true" && env.PAYMENTS_MODE === "live",
        );
        return applySecurityHeaders(json({ wallet: result }));
      }
      if (request.method === "POST" && url.pathname === "/api/wallet/deposit") {
        if (env.PAYMENTS_ENABLED !== "true" || env.PAYMENTS_MODE !== "live") throw new Error("payments-disabled");
        const token = bearer(request);
        await store.me(token);
        const firstAcceptedBlock = await store.getOrInitializeTronDepositStartBlock();
        const body = await bodyJson(request);
        await store.consumeDepositAttempt(token);
        const verified = await verifyUsdtDeposit(body.txid, {
          ...env,
          TRON_MIN_DEPOSIT_BLOCK: String(firstAcceptedBlock),
        });
        result = await store.creditDeposit(token, verified);
        return applySecurityHeaders(json(result, 201));
      }
      if (request.method === "POST" && url.pathname === "/api/test/wallet/credit") {
        if (env.PAYMENTS_MODE !== "test") throw new Error("test-mode-disabled");
        const body = await bodyJson(request);
        result = await store.testCredit(bearer(request), Number(body.amountCoins));
        return applySecurityHeaders(json(result, 201));
      }
      if (request.method === "POST" && url.pathname === "/api/wallet/withdraw") {
        if (env.WITHDRAWALS_ENABLED !== "true" || env.PAYMENTS_ENABLED !== "true" || env.PAYMENTS_MODE !== "live") throw new Error("withdrawals-disabled");
        const token = bearer(request);
        const body = await bodyJson(request);
        result = await store.requestWithdrawal(token, Number(body.amountCoins), body.destination, body.requestKey);
        return applySecurityHeaders(json(result, 201));
      }
      if (request.method === "GET" && url.pathname === "/api/wallet/withdrawals") {
        result = await store.userWithdrawals(bearer(request));
        return applySecurityHeaders(json({ withdrawals: result }));
      }
      if (request.method === "GET" && url.pathname === "/api/admin/withdrawals") {
        result = await store.adminWithdrawals(bearer(request));
        return applySecurityHeaders(json({ withdrawals: result }));
      }
      const withdrawalAction = url.pathname.match(new RegExp("^/api/admin/withdrawals/([a-f0-9-]+)/(paid|reject)$", "i"));
      if (request.method === "POST" && withdrawalAction) {
        const body = await bodyJson(request);
        result = await store.reviewWithdrawal(bearer(request), withdrawalAction[1], withdrawalAction[2].toLowerCase(), body.txid || "");
        return applySecurityHeaders(json(result));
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
      if (request.method === "GET" && url.pathname === "/api/admin/reports") {
        result = await store.adminReports(bearer(request));
        return applySecurityHeaders(json({ reports: result }));
      }
      const reportAction = url.pathname.match(/^\/api\/admin\/reports\/([a-f0-9-]{36})\/(dismiss|ban)$/i);
      if (request.method === "POST" && reportAction) {
        result = await store.resolveReport(bearer(request), reportAction[1], reportAction[2].toLowerCase());
        return applySecurityHeaders(json(result));
      }
      if (request.method === "GET" && url.pathname === "/api/admin/deposits") {
        result = await store.adminDeposits(bearer(request));
        return applySecurityHeaders(json({ deposits: result }));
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

export { AccountStore, GameLobby, TrixLobby };
