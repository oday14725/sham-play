import test from "node:test";
import assert from "node:assert/strict";
import {
  getTurnDeadline,
  hasTurnExpired,
  TURN_TIMEOUT_MS,
  CHESS_TURN_TIMEOUT_MS,
  MATCHMAKING_TIMEOUT_MS,
} from "../src/game-timing.js";

test("XO and chess turns both have a full 25-second deadline", () => {
  const startedAt = 1_000_000;
  const deadline = getTurnDeadline(startedAt);
  assert.equal(TURN_TIMEOUT_MS, 25_000);
  assert.equal(CHESS_TURN_TIMEOUT_MS, 25_000);
  assert.equal(deadline, startedAt + 25_000);
  assert.equal(getTurnDeadline(startedAt, CHESS_TURN_TIMEOUT_MS), startedAt + 25_000);
  assert.equal(hasTurnExpired(deadline, startedAt + 24_999), false);
  assert.equal(hasTurnExpired(deadline, startedAt + 25_000), true);
});

test("matchmaking queue remains open for exactly three minutes", () => {
  const queuedAt = 2_000_000;
  assert.equal(MATCHMAKING_TIMEOUT_MS, 180_000);
  assert.equal(queuedAt + MATCHMAKING_TIMEOUT_MS, 2_180_000);
});
