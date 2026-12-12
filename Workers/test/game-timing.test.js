import test from "node:test";
import assert from "node:assert/strict";
import { getTurnDeadline, hasTurnExpired, TURN_TIMEOUT_MS, CHESS_TURN_TIMEOUT_MS } from "../src/game-timing.js";

test("every existing XO turn retains its full 15-second deadline", () => {
  const startedAt = 1_000_000;
  const deadline = getTurnDeadline(startedAt);
  assert.equal(TURN_TIMEOUT_MS, 15_000);
  assert.equal(deadline, startedAt + 15_000);
  assert.equal(hasTurnExpired(deadline, startedAt + 14_999), false);
  assert.equal(hasTurnExpired(deadline, startedAt + 15_000), true);
});

test("chess gets 25 seconds while existing XO turns remain 15 seconds", () => {
  const startedAt = 2_000_000;
  assert.equal(TURN_TIMEOUT_MS, 15_000);
  assert.equal(CHESS_TURN_TIMEOUT_MS, 25_000);
  assert.equal(getTurnDeadline(startedAt), startedAt + 15_000);
  assert.equal(getTurnDeadline(startedAt, CHESS_TURN_TIMEOUT_MS), startedAt + 25_000);
});
