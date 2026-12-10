import test from "node:test";
import assert from "node:assert/strict";
import {
  tronAddressHex,
  parseSolidifiedUsdtTransfer,
  USDT_CONTRACT_ADDRESS,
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

test("credits the exact confirmed USDT transfer amount in micro-units", async () => {
  const result = await parseSolidifiedUsdtTransfer(await fixture(), TXID, RECEIVER);
  assert.equal(result.amountMicros, 1_000_000);
  assert.equal(result.txid, TXID);
  assert.equal(result.blockNumber, 100);
});

test("rejects receipts that are not solidified and successful", async () => {
  const info = await fixture({ receipt: { result: "FAILED" } });
  await assert.rejects(() => parseSolidifiedUsdtTransfer(info, TXID, RECEIVER), /tx-not-confirmed/);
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

test("rejects malformed transaction IDs", async () => {
  await assert.rejects(async () => parseSolidifiedUsdtTransfer(await fixture(), "bad-id", RECEIVER), /invalid-txid/);
});
