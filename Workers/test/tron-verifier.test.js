import test from "node:test";
import assert from "node:assert/strict";
import {
  tronAddressHex,
  parseSolidifiedUsdtTransfer,
  USDT_CONTRACT_ADDRESS,
  verifyUsdtDeposit,
} from "../src/tron-verifier.js";

const RECEIVER = "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb";
const TXID = "a".repeat(64);
const TRANSFER_TOPIC = "ddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";

async function fixture(overrides = {}) {
  const receiverHex = await tronAddressHex(RECEIVER);
  const contractHex = await tronAddressHex(USDT_CONTRACT_ADDRESS);
  const recipientTopic = `${"0".repeat(24)}${receiverHex.slice(2)}`;
  return {
    id: TXID,
    result: "SUCCESS",
    receipt: { result: "SUCCESS" },
    blockNumber: 100,
    blockTimeStamp: 123456789,
    log: [{
      address: contractHex,
      topics: [TRANSFER_TOPIC, `${"0".repeat(24)}${"1".repeat(40)}`, recipientTopic],
      data: "00000000000000000000000000000000000000000000000000000000000f4240",
    }],
    ...overrides,
  };
}

test("decodes the configured TRON receive address and USDT contract", async () => {
  assert.equal(await tronAddressHex(RECEIVER), "410000000000000000000000000000000000000000");
  assert.equal(await tronAddressHex(USDT_CONTRACT_ADDRESS), "41a614f803b6fd780986a42c78ec9c7f77e6ded13c");
});

test("rejects malformed TRON payout addresses, including bad Base58Check checksums", async () => {
  await assert.rejects(() => tronAddressHex("T123456789ABCDEFGHJKLMNPQRSTUVWXYZ"), /invalid-tron-address/);
  await assert.rejects(() => tronAddressHex("0x41" + "0".repeat(40)), /invalid-tron-address/);
});

test("credits the exact confirmed USDT transfer amount in micro-units", async () => {
  const result = await parseSolidifiedUsdtTransfer(await fixture(), TXID, RECEIVER);
  assert.equal(result.amountMicros, 1_000_000);
  assert.equal(result.txid, TXID);
  assert.equal(result.blockNumber, 100);
});

test("rejects receipts that are not solidified and successful", async () => {
  const info = await fixture({ receipt: { result: "FAILED" } });
  await assert.rejects(() => parseSolidifiedUsdtTransfer(info, TXID, RECEIVER), /tx-failed/);
});

test("rejects a transfer to a different recipient", async () => {
  const info = await fixture();
  info.log[0].topics[2] = `${"0".repeat(24)}${"2".repeat(40)}`;
  await assert.rejects(() => parseSolidifiedUsdtTransfer(info, TXID, RECEIVER), /tx-not-for-wallet/);
});

test("rejects a self-transfer that does not add funds to the receive wallet", async () => {
  const info = await fixture();
  info.log[0].topics[1] = info.log[0].topics[2];
  await assert.rejects(() => parseSolidifiedUsdtTransfer(info, TXID, RECEIVER), /tx-not-for-wallet/);
});

test("rejects a non-USDT contract log", async () => {
  const info = await fixture();
  info.log[0].address = "41" + "0".repeat(40);
  await assert.rejects(() => parseSolidifiedUsdtTransfer(info, TXID, RECEIVER), /tx-not-for-wallet/);
});

test("rejects solidified transfers older than the configured deposit start block", async () => {
  const info = await fixture();
  await assert.rejects(
    () => parseSolidifiedUsdtTransfer(info, TXID, RECEIVER, 101),
    /tx-before-deposits-enabled/,
  );
});

test("accepts transfers at or after the configured deposit start block", async () => {
  const info = await fixture();
  const result = await parseSolidifiedUsdtTransfer(info, TXID, RECEIVER, 100);
  assert.equal(result.blockNumber, 100);
});

test("requires an explicit positive deposit start block for live verification", async () => {
  await assert.rejects(
    () => verifyUsdtDeposit(TXID, {
      PAYMENTS_ENABLED: "true",
      TRONGRID_API_KEY: "test-key",
      TRON_RECEIVE_ADDRESS: RECEIVER,
      TRON_MIN_DEPOSIT_BLOCK: "0",
    }),
    /deposit-block-boundary-required/,
  );
});

test("rejects malformed transaction IDs", async () => {
  await assert.rejects(async () => parseSolidifiedUsdtTransfer(await fixture(), "bad-id", RECEIVER), /invalid-txid/);
});

test("distinguishes an unknown TXID from a transaction still awaiting solidification", async () => {
  const originalFetch = globalThis.fetch;
  const env = {
    PAYMENTS_ENABLED: "true",
    TRON_MIN_DEPOSIT_BLOCK: "1",
    TRONGRID_API_KEY: "test-key",
    TRON_RECEIVE_ADDRESS: RECEIVER,
  };
  try {
    globalThis.fetch = async (url) => {
      if (String(url).endsWith("/walletsolidity/gettransactioninfobyid")) {
        return new Response("{}", { status: 200 });
      }
      if (String(url).endsWith("/wallet/gettransactionbyid")) {
        return new Response("{}", { status: 200 });
      }
      throw new Error("unexpected URL");
    };
    await assert.rejects(() => verifyUsdtDeposit(TXID, env), /tx-not-found/);

    globalThis.fetch = async (url) => {
      if (String(url).endsWith("/walletsolidity/gettransactioninfobyid")) {
        return new Response("{}", { status: 200 });
      }
      if (String(url).endsWith("/wallet/gettransactionbyid")) {
        return new Response(JSON.stringify({ txID: TXID, raw_data: {} }), { status: 200 });
      }
      throw new Error("unexpected URL");
    };
    await assert.rejects(() => verifyUsdtDeposit(TXID, env), /tx-not-confirmed/);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

