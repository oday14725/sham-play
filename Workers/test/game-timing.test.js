import test from "node:test";
import assert from "node:assert/strict";
import { getTurnDeadline, hasTurnExpired, TURN_TIMEOUT_MS, CHESS_TURN_TIMEOUT_MS } from "../src/game-timing.js";

test("every turn receives a full 15-second deadline", () => {
  const startedAt = 1_000_000;
  const deadline = getTurnDeadline(startedAt);
  assert.equal(TURN_TIMEOUT_MS, 15_000);
  assert.equal(deadline, startedAt + 15_000);
  assert.equal(hasTurnExpired(deadline, startedAt + 14_999), false);
  assert.equal(hasTurnExpired(deadline, startedAt + 15_000), true);
});

test("marking a player away does not create an early bot deadline", () => {
  const startedAt = 50_000;
  const originalDeadline = getTurnDeadline(startedAt);
  const awayAt = startedAt + 2_000;
  const resumedAt = startedAt + 4_000;
  assert.equal(hasTurnExpired(originalDeadline, awayAt), false);
  assert.equal(hasTurnExpired(originalDeadline, resumedAt), false);
  assert.equal(hasTurnExpired(originalDeadline, originalDeadline), true);
});

test("the next player turn starts a new full 15-second period", () => {
  const firstDeadline = getTurnDeadline(10_000);
  const nextDeadline = getTurnDeadline(firstDeadline);
  assert.equal(firstDeadline, 25_000);
  assert.equal(nextDeadline, 40_000);
  assert.equal(nextDeadline - firstDeadline, 15_000);
});

test("chess gets 25 seconds while existing XO turns remain 15 seconds", () => {
  const startedAt = 2_000_000;
  assert.equal(TURN_TIMEOUT_MS, 15_000);
  assert.equal(CHESS_TURN_TIMEOUT_MS, 25_000);
  assert.equal(getTurnDeadline(startedAt), startedAt + 15_000);
  assert.equal(getTurnDeadline(startedAt, CHESS_TURN_TIMEOUT_MS), startedAt + 25_000);
});
