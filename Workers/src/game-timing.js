export const TURN_TIMEOUT_MS = 15_000;
export const CHESS_TURN_TIMEOUT_MS = 25_000;
export const MATCH_QUEUE_TIMEOUT_MS = 60_000;
// Trix searches (free and Coins) stay open for ten minutes before expiring.
export const TRIX_MATCHMAKING_TIMEOUT_MS = 10 * 60_000;

/**
 * The default stays at 15 seconds for the existing XO game.
 * Chess passes CHESS_TURN_TIMEOUT_MS explicitly for its independent clock.
 * Connection changes never mutate an already scheduled deadline.
 */
export function getTurnDeadline(startedAt = Date.now(), durationMs = TURN_TIMEOUT_MS) {
  return startedAt + durationMs;
}

export function hasTurnExpired(deadlineAt, now = Date.now()) {
  return Number.isFinite(deadlineAt) && now >= deadlineAt;
}


/** Paid queue entries are returned automatically if no match starts in time. */
export function getMatchQueueDeadline(joinedAt, durationMs = MATCH_QUEUE_TIMEOUT_MS) {
  const startedAt = typeof joinedAt === "number" ? joinedAt : Date.parse(joinedAt);
  if (!Number.isFinite(startedAt)) return null;
  return startedAt + durationMs;
}

export function hasMatchQueueExpired(joinedAt, now = Date.now(), durationMs = MATCH_QUEUE_TIMEOUT_MS) {
  const deadline = getMatchQueueDeadline(joinedAt, durationMs);
  return deadline !== null && now >= deadline;
}
