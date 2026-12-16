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


test("paid queue reservation expires after one minute when no match starts", async () => {
  const { getMatchQueueDeadline, hasMatchQueueExpired, MATCH_QUEUE_TIMEOUT_MS } =
    await import("../src/game-timing.js");
  const joinedAt = "2026-12-12T12:00:00.000Z";
  const start = Date.parse(joinedAt);
  assert.equal(MATCH_QUEUE_TIMEOUT_MS, 60_000);
  assert.equal(getMatchQueueDeadline(joinedAt), start + 60_000);
  assert.equal(hasMatchQueueExpired(joinedAt, start + 59_999), false);
  assert.equal(hasMatchQueueExpired(joinedAt, start + 60_000), true);
  assert.equal(hasMatchQueueExpired("not-a-date", start + 90_000), false);
});


test("Trix matchmaking remains open for ten minutes for free and Coins tables", async () => {
  const { TRIX_MATCHMAKING_TIMEOUT_MS, MATCH_QUEUE_TIMEOUT_MS, getMatchQueueDeadline, hasMatchQueueExpired } = await import("../src/game-timing.js");
  const joinedAt = 1_000;
  assert.equal(TRIX_MATCHMAKING_TIMEOUT_MS, 600_000);
  const deadline = getMatchQueueDeadline(joinedAt, TRIX_MATCHMAKING_TIMEOUT_MS);
  assert.equal(deadline, 601_000);
  assert.equal(hasMatchQueueExpired(joinedAt, 600_999, TRIX_MATCHMAKING_TIMEOUT_MS), false);
  assert.equal(hasMatchQueueExpired(joinedAt, 601_000, TRIX_MATCHMAKING_TIMEOUT_MS), true);
  assert.equal(MATCH_QUEUE_TIMEOUT_MS, 60_000);
});


test("Trix missed turns hand control to the bot only after two consecutive timeouts", async () => {
  const { nextMissedTurnCount, shouldTakeOverWithBot, TRIX_MISSED_TURNS_BEFORE_BOT } =
    await import("../src/game-timing.js");
  assert.equal(TRIX_MISSED_TURNS_BEFORE_BOT, 2);
  assert.equal(nextMissedTurnCount(0), 1);
  assert.equal(shouldTakeOverWithBot(nextMissedTurnCount(0)), false);
  assert.equal(nextMissedTurnCount(1), 2);
  assert.equal(shouldTakeOverWithBot(nextMissedTurnCount(1)), true);
  assert.equal(nextMissedTurnCount(2), 2);
});
