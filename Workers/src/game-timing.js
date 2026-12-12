export const TURN_TIMEOUT_MS = 15_000;
export const CHESS_TURN_TIMEOUT_MS = 25_000;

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
