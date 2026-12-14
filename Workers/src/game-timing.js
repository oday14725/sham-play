export const TURN_TIMEOUT_MS = 25_000;
export const CHESS_TURN_TIMEOUT_MS = 25_000;
export const MATCHMAKING_TIMEOUT_MS = 3 * 60_000;

/**
 * Every player turn has a full 25-second deadline, whether connected,
 * backgrounded, disconnected, or bot-controlled. Connection changes never
 * mutate the current deadline.
 */
export function getTurnDeadline(startedAt = Date.now(), durationMs = TURN_TIMEOUT_MS) {
  return startedAt + durationMs;
}

export function hasTurnExpired(deadlineAt, now = Date.now()) {
  return Number.isFinite(deadlineAt) && now >= deadlineAt;
}
