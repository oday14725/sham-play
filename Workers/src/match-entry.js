/**
 * Pure rules for paid queue entry reservations. AccountStore applies these
 * checks inside a single SQLite transaction before changing wallet balances.
 */
export function calculateMatchEntryDebit(balanceMicros, entryMicros) {
  const balance = Number(balanceMicros);
  const entry = Number(entryMicros);
  if (!Number.isSafeInteger(balance) || balance < 0 ||
      !Number.isSafeInteger(entry) || entry <= 0 || balance < entry) {
    throw new Error("insufficient-balance");
  }
  return balance - entry;
}

export function calculateMatchEntryRefund(balanceMicros, entryMicros) {
  const balance = Number(balanceMicros);
  const entry = Number(entryMicros);
  const result = balance + entry;
  if (!Number.isSafeInteger(balance) || balance < 0 ||
      !Number.isSafeInteger(entry) || entry <= 0 ||
      !Number.isSafeInteger(result) || result > Number.MAX_SAFE_INTEGER) {
    throw new Error("balance-overflow");
  }
  return result;
}

export function isMatchEntryRefundable(status) {
  return status === "reserved";
}

export function assertMatchEntryReservation(reservation, expectedUserId, expectedEntryMicros) {
  if (!reservation ||
      reservation.user_id !== expectedUserId ||
      Number(reservation.entry_micros) !== expectedEntryMicros ||
      reservation.status !== "reserved") {
    throw new Error("match-entry-unavailable");
  }
  return true;
}
