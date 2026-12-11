export const TURN_TIMEOUT_MS = 15_000;

/**
 * Every player turn has a full 15-second deadline, whether connected,
 * backgrounded, disconnected, or bot-controlled. Connection changes never
 * mutate the current deadline.
 */
export function getTurnDeadline(startedAt = Date.now()) {
  return startedAt + TURN_TIMEOUT_MS;
}

export function hasTurnExpired(deadlineAt, now = Date.now()) {
  return Number.isFinite(deadlineAt) && now >= deadlineAt;
}
