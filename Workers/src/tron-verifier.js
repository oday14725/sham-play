const BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";
const TRANSFER_TOPIC = "ddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
export const USDT_CONTRACT_ADDRESS = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t";
export const USDT_DECIMALS = 6;

function bytesToHex(bytes) {
  return Array.from(bytes, (value) => value.toString(16).padStart(2, "0")).join("");
}

function base58Decode(value) {
  if (typeof value !== "string" || !value.length || value.length > 64) throw new Error("invalid-tron-address");
  let number = 0n;
  for (const char of value) {
    const digit = BASE58_ALPHABET.indexOf(char);
    if (digit < 0) throw new Error("invalid-tron-address");
    number = number * 58n + BigInt(digit);
  }
  let hex = number.toString(16);
  if (hex.length % 2) hex = `0${hex}`;
  let body = hex ? new Uint8Array(hex.match(/.{2}/g).map((part) => Number.parseInt(part, 16))) : new Uint8Array();
  let leadingZeroes = 0;
  while (leadingZeroes < value.length && value[leadingZeroes] === "1") leadingZeroes += 1;
  if (leadingZeroes) {
    const output = new Uint8Array(leadingZeroes + body.length);
    output.set(body, leadingZeroes);
    body = output;
  }
  return body;
}

async function sha256(bytes) {
  return new Uint8Array(await crypto.subtle.digest("SHA-256", bytes));
}

export async function tronAddressHex(address) {
  if (typeof address !== "string") throw new Error("invalid-tron-address");
  const raw = base58Decode(address.trim());
  if (raw.length !== 25) throw new Error("invalid-tron-address");
  const payload = raw.slice(0, 21);
  const first = await sha256(payload);
  const second = await sha256(first);
  for (let i = 0; i < 4; i += 1) {
    if (raw[21 + i] !== second[i]) throw new Error("invalid-tron-address");
  }
  if (payload[0] !== 0x41) throw new Error("invalid-tron-address");
  return bytesToHex(payload);
}

function normalizeLogAddress(address) {
  if (typeof address !== "string") return "";
  const value = address.toLowerCase().replace(/^0x/, "");
  if (/^41[0-9a-f]{40}$/.test(value)) return value;
  if (/^[0-9a-f]{40}$/.test(value)) return `41${value}`;
  return "";
}

function addressTopic(addressHex) {
  return `${"0".repeat(24)}${addressHex.slice(2)}`;
}

export async function parseSolidifiedUsdtTransfer(info, expectedTxid, receiverAddress, minBlockNumber = 0) {
  const txid = String(expectedTxid || "").toLowerCase();
  if (!/^[0-9a-f]{64}$/.test(txid)) throw new Error("invalid-txid");
  if (!info || String(info.id || "").toLowerCase() !== txid) throw new Error("tx-not-confirmed");
  if (String(info.result || "").toUpperCase() === "FAILED"
    || String(info.receipt?.result || "").toUpperCase() === "FAILED") {
    throw new Error("tx-failed");
  }
  if (String(info.receipt?.result || "").toUpperCase() !== "SUCCESS") {
    throw new Error("tx-not-confirmed");
  }

  const receiverHex = await tronAddressHex(receiverAddress);
  const contractHex = await tronAddressHex(USDT_CONTRACT_ADDRESS);
  const expectedReceiverTopic = addressTopic(receiverHex);
  const logs = Array.isArray(info.log) ? info.log : [];
  let totalUnits = 0n;
  let senderTopic = "";

  for (const log of logs) {
    if (normalizeLogAddress(log.address) !== contractHex) continue;
    const topics = Array.isArray(log.topics) ? log.topics.map((topic) => String(topic).toLowerCase().replace(/^0x/, "")) : [];
    if (topics.length < 3 || topics[0] !== TRANSFER_TOPIC || topics[2] !== expectedReceiverTopic) continue;
    const sender = topics[1];
    if (!/^0{24}[0-9a-f]{40}$/.test(sender) || sender === expectedReceiverTopic || /^0{64}$/.test(sender)) continue;
    const data = String(log.data || "").toLowerCase().replace(/^0x/, "");
    if (!/^[0-9a-f]{1,64}$/.test(data)) continue;
    totalUnits += BigInt(`0x${data}`);
    senderTopic = sender;
  }

  if (totalUnits <= 0n) throw new Error("tx-not-for-wallet");
  if (totalUnits > BigInt(Number.MAX_SAFE_INTEGER)) throw new Error("deposit-amount-too-large");
  const blockNumber = Number(info.blockNumber || 0);
  if (!Number.isSafeInteger(blockNumber) || blockNumber < 0) throw new Error("tron-invalid-response");
  if (Number.isSafeInteger(minBlockNumber) && minBlockNumber > 0 && blockNumber < minBlockNumber) {
    throw new Error("tx-before-deposits-enabled");
  }
  return {
    txid,
    amountMicros: Number(totalUnits),
    sender: senderTopic ? senderTopic.slice(-40) : "",
    blockNumber,
    blockTimestamp: Number(info.blockTimeStamp || 0),
  };
}

export async function verifyUsdtDeposit(txid, env) {
  const normalizedTxid = String(txid || "").trim().toLowerCase();
  if (!/^[0-9a-f]{64}$/.test(normalizedTxid)) throw new Error("invalid-txid");
  if (env.PAYMENTS_ENABLED !== "true") throw new Error("payments-disabled");
  if (!env.TRONGRID_API_KEY) throw new Error("tron-api-not-configured");
  if (!env.TRON_RECEIVE_ADDRESS) throw new Error("wallet-not-configured");
  const minBlockNumber = Number(env.TRON_MIN_DEPOSIT_BLOCK);
  if (!Number.isSafeInteger(minBlockNumber) || minBlockNumber <= 0) {
    throw new Error("deposit-block-boundary-required");
  }

  async function tronGridPost(path) {
    let response;
    try {
      response = await fetch(`https://api.trongrid.io${path}`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "TRON-PRO-API-KEY": env.TRONGRID_API_KEY,
        },
        body: JSON.stringify({ value: normalizedTxid }),
      });
    } catch (_error) {
      throw new Error("tron-unavailable");
    }
    if (response.status === 429) throw new Error("tron-rate-limited");
    if (!response.ok) throw new Error("tron-unavailable");
    try {
      const payload = await response.json();
      if (payload && typeof payload.Error === "string" && payload.Error) {
        throw new Error("tron-unavailable");
      }
      return payload;
    } catch (error) {
      if (error instanceof Error && error.message === "tron-unavailable") throw error;
      throw new Error("tron-invalid-response");
    }
  }

  const info = await tronGridPost("/walletsolidity/gettransactioninfobyid");
  if (!info || String(info.id || "").toLowerCase() !== normalizedTxid) {
    // Solidity-node lookup can be empty both when a TXID is unknown and while
    // a known transaction is still waiting for solidification. Query the
    // regular node to distinguish these two cases for a truthful UI message.
    const transaction = await tronGridPost("/wallet/gettransactionbyid");
    const foundTxid = String(transaction?.txID || transaction?.txid || transaction?.id || "").toLowerCase();
    if (foundTxid !== normalizedTxid) throw new Error("tx-not-found");
    throw new Error("tx-not-confirmed");
  }
  return parseSolidifiedUsdtTransfer(info, normalizedTxid, env.TRON_RECEIVE_ADDRESS, minBlockNumber);
}
