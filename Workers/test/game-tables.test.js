import test from "node:test";
import assert from "node:assert/strict";
import { getPaidTable, PAID_TABLES } from "../src/game-tables.js";

test("paid tables preserve the configured entry, prize and platform fee", () => {
  assert.deepEqual(getPaidTable(2), { entryCoins: 2, prizeCoins: 3, feeCoins: 1 });
  assert.deepEqual(getPaidTable(3), { entryCoins: 3, prizeCoins: 5, feeCoins: 1 });
  assert.deepEqual(getPaidTable(5), { entryCoins: 5, prizeCoins: 8, feeCoins: 2 });
});

test("each table prize plus fee equals both players' entries", () => {
  for (const table of Object.values(PAID_TABLES)) {
    assert.equal(table.prizeCoins + table.feeCoins, table.entryCoins * 2);
  }
});

test("unknown or fractional entries are rejected", () => {
  assert.equal(getPaidTable(1), null);
  assert.equal(getPaidTable(4), null);
  assert.equal(getPaidTable(2.5), null);
  assert.equal(getPaidTable("5"), getPaidTable(5));
});
