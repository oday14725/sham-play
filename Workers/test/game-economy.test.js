import test from "node:test";
import assert from "node:assert/strict";
import {
  COIN_USD_DISPLAY_RATE,
  MIN_TEST_WITHDRAWAL_COINS,
  MAX_TEST_WITHDRAWAL_COINS,
  getPracticeEconomyConfig,
} from "../src/game-economy.js";

test("Coin uses the requested 1:1 USD display reference", () => {
  assert.equal(COIN_USD_DISPLAY_RATE, 1);
});

test("test withdrawal limits preserve the requested minimum", () => {
  assert.equal(MIN_TEST_WITHDRAWAL_COINS, 10);
  assert.equal(MAX_TEST_WITHDRAWAL_COINS, 100000);
});

test("practice table presets match the requested test values", () => {
  const config = getPracticeEconomyConfig();
  assert.deepEqual(
    config.tables.map(({ players, entryFeeCoins, winnerPrizeCoins }) => ({ players, entryFeeCoins, winnerPrizeCoins })),
    [
      { players: 2, entryFeeCoins: 2, winnerPrizeCoins: 3 },
      { players: 2, entryFeeCoins: 3, winnerPrizeCoins: 5 },
    ],
  );
});

test("practice economy cannot represent or transfer real money", () => {
  const config = getPracticeEconomyConfig();
  assert.equal(config.mode, "test");
  assert.equal(config.testOnly, true);
  assert.equal(config.testCreditsHaveCashValue, false);
  assert.equal(config.realPaymentsEnabled, false);
  assert.equal(config.realWithdrawalsEnabled, false);
});

test("returned table config is a copy and cannot mutate server presets", () => {
  const first = getPracticeEconomyConfig();
  first.tables[0].entryFeeCoins = 999;
  const second = getPracticeEconomyConfig();
  assert.equal(second.tables[0].entryFeeCoins, 2);
});
