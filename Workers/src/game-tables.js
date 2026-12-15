export const PAID_TABLES = Object.freeze({
  2: Object.freeze({ entryCoins: 2, prizeCoins: 3, feeCoins: 1 }),
  3: Object.freeze({ entryCoins: 3, prizeCoins: 5, feeCoins: 1 }),
  5: Object.freeze({ entryCoins: 5, prizeCoins: 8, feeCoins: 2 }),
});

export function getPaidTable(entryCoins) {
  const key = Number(entryCoins);
  return Number.isInteger(key) ? PAID_TABLES[key] || null : null;
}

/**
 * A four-player Trix pool is made from two existing two-player table pools.
 * This preserves each table's configured entry, winner prize and platform fee.
 */
export function getTrixPaidTable(entryCoins) {
  const table = getPaidTable(entryCoins);
  if (!table) return null;
  return {
    entryCoins: table.entryCoins,
    prizeCoins: table.prizeCoins * 2,
    feeCoins: table.feeCoins * 2,
  };
}
