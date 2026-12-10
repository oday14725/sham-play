/**
 * Prototype-only game economy settings.
 * These values are for UI and sandbox validation only. They do not enable
 * cash entry fees, cash prizes, deposits, or money transfers.
 */
export const COIN_USD_DISPLAY_RATE = 1;
export const MIN_TEST_WITHDRAWAL_COINS = 10;
export const MAX_TEST_WITHDRAWAL_COINS = 100000;

const PRACTICE_TABLES = Object.freeze([
  Object.freeze({
    id: "practice-2",
    players: 2,
    entryFeeCoins: 2,
    winnerPrizeCoins: 3,
  }),
  Object.freeze({
    id: "practice-3",
    players: 2,
    entryFeeCoins: 3,
    winnerPrizeCoins: 5,
  }),
]);

export function getPracticeEconomyConfig() {
  return {
    mode: "test",
    displayCurrency: "USD",
    coinUsdDisplayRate: COIN_USD_DISPLAY_RATE,
    minimumWithdrawalCoins: MIN_TEST_WITHDRAWAL_COINS,
    realPaymentsEnabled: false,
    realWithdrawalsEnabled: false,
    testOnly: true,
    testCreditsHaveCashValue: false,
    tables: PRACTICE_TABLES.map((table) => ({ ...table })),
  };
}
