import test from "node:test";
import assert from "node:assert/strict";
import {
  assertMatchEntryReservation,
  calculateMatchEntryDebit,
  calculateMatchEntryRefund,
  isMatchEntryRefundable,
} from "../src/match-entry.js";

test("zero and underfunded balances are rejected before joining a paid queue", () => {
  assert.throws(() => calculateMatchEntryDebit(0, 2_000_000), /insufficient-balance/);
  assert.throws(() => calculateMatchEntryDebit(1_999_999, 2_000_000), /insufficient-balance/);
});

test("paid queue entry is deducted exactly once in whole Coin micros", () => {
  assert.equal(calculateMatchEntryDebit(5_000_000, 2_000_000), 3_000_000);
  assert.equal(calculateMatchEntryDebit(2_000_000, 2_000_000), 0);
});

test("a queue entry can be refunded while waiting but never after commit", () => {
  assert.equal(isMatchEntryRefundable("reserved"), true);
  assert.equal(isMatchEntryRefundable("committed"), false);
  assert.equal(isMatchEntryRefundable("refunded"), false);
  assert.equal(calculateMatchEntryRefund(3_000_000, 2_000_000), 5_000_000);
});

test("only two matching reserved entries can start the paid room", () => {
  const x = { user_id: "x", entry_micros: 2_000_000, status: "reserved" };
  const o = { user_id: "o", entry_micros: 2_000_000, status: "reserved" };
  assert.equal(assertMatchEntryReservation(x, "x", 2_000_000), true);
  assert.equal(assertMatchEntryReservation(o, "o", 2_000_000), true);
  assert.throws(() => assertMatchEntryReservation({ ...o, entry_micros: 3_000_000 }, "o", 2_000_000), /match-entry-unavailable/);
  assert.throws(() => assertMatchEntryReservation({ ...o, status: "refunded" }, "o", 2_000_000), /match-entry-unavailable/);
});

test("refund calculation protects against balance overflow", () => {
  assert.throws(() => calculateMatchEntryRefund(Number.MAX_SAFE_INTEGER, 1), /balance-overflow/);
});
