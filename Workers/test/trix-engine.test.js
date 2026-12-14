import test from "node:test";
import assert from "node:assert/strict";
import {
  createTrixDeck, createTrixGame, selectTrixContract, legalTrickCards, legalTrixCards,
  playTrixCard, passTrixTurn, doubleTrixCard, resolveTrixDoubleChoice, expireTrixDoubling,
  TRIX_TURN_TIMEOUT_MS, TRIX_TURN_DIRECTION, applyTrixTimeout,
} from "../src/trix-engine.js";

const users = ["A", "B", "C", "D"].map((username, index) => ({ id: String(index), username }));
function fixedGame(contract, resolveDoubles = true) {
  const state = createTrixGame(users, () => 0.1, 1_000);
  state.players.forEach((player) => { player.hand = []; });
  state.players[0].hand = [
    { suit: "hearts", rank: 13 }, { suit: "spades", rank: 8 },
    { suit: "diamonds", rank: 12 }, { suit: "clubs", rank: 11 },
  ];
  state.players[1].hand = [
    { suit: "hearts", rank: 2 }, { suit: "spades", rank: 2 },
    { suit: "diamonds", rank: 2 }, { suit: "clubs", rank: 10 }, { suit: "clubs", rank: 12 },
  ];
  state.players[2].hand = [
    { suit: "hearts", rank: 3 }, { suit: "spades", rank: 3 },
    { suit: "diamonds", rank: 3 }, { suit: "clubs", rank: 3 },
  ];
  state.players[3].hand = [
    { suit: "hearts", rank: 4 }, { suit: "spades", rank: 4 },
    { suit: "diamonds", rank: 4 }, { suit: "clubs", rank: 4 },
  ];
  state.kingIndex = 0;
  state.currentTurn = 0;
  state.status = "selecting";
  selectTrixContract(state, 0, contract, 1_000);
  if (resolveDoubles && state.status === "doubling") {
    for (const seat of [...state.doublePending]) resolveTrixDoubleChoice(state, seat, [], 1_000);
  }
  return state;
}

test("creates a standard 52-card deck and deals 13 cards to each player", () => {
  const deck = createTrixDeck();
  assert.equal(deck.length, 52);
  assert.equal(new Set(deck.map((card) => `${card.suit}:${card.rank}`)).size, 52);
  const state = createTrixGame(users, () => 0.42, 1_000);
  assert.deepEqual(state.players.map((player) => player.hand.length), [13, 13, 13, 13]);
  assert.ok(state.players[state.kingIndex].hand.some((card) => card.suit === "hearts" && card.rank === 7));
  assert.equal(state.deadlineAt - 1_000, TRIX_TURN_TIMEOUT_MS);
});

test("players must follow the leading suit when they hold it", () => {
  const state = fixedGame("queens");
  playTrixCard(state, 0, { suit: "spades", rank: 8 }, 2_000);
  assert.equal(state.currentTurn, 3, "turn order advances clockwise from bottom to left");
  assert.deepEqual(legalTrickCards(state, 3), [{ suit: "spades", rank: 4 }]);
  assert.throws(() => playTrixCard(state, 3, { suit: "diamonds", rank: 4 }, 3_000), /illegal-trix-card/);
});

test("doubled queen is penalized twice and doubler gets original points", () => {
  const state = fixedGame("queens", false);
  resolveTrixDoubleChoice(state, 0, [{ suit: "diamonds", rank: 12 }], 1_500);
  resolveTrixDoubleChoice(state, 1, [], 1_500);
  playTrixCard(state, 0, { suit: "diamonds", rank: 12 }, 2_000);
  playTrixCard(state, 3, { suit: "diamonds", rank: 4 }, 3_000);
  playTrixCard(state, 2, { suit: "diamonds", rank: 3 }, 4_000);
  playTrixCard(state, 1, { suit: "diamonds", rank: 2 }, 5_000);
  assert.equal(state.players[0].score, -25, "the queen's taker is the highest card holder; doubler receives +25");
  assert.equal(state.players[1].score, 0);
  assert.equal(state.trickHistory[0].winnerIndex, 0);
});

test("doubled king of hearts has a -150 penalty and +75 for the doubler", () => {
  const state = fixedGame("king_hearts", false);
  resolveTrixDoubleChoice(state, 0, [{ suit: "hearts", rank: 13 }], 1_500);
  playTrixCard(state, 0, { suit: "hearts", rank: 13 }, 2_000);
  playTrixCard(state, 3, { suit: "hearts", rank: 4 }, 3_000);
  playTrixCard(state, 2, { suit: "hearts", rank: 3 }, 4_000);
  playTrixCard(state, 1, { suit: "hearts", rank: 2 }, 5_000);
  assert.equal(state.players[0].score, -75, "the King holder takes -150 and receives +75 for doubling");
  assert.equal(state.players[1].score, 0);
  assert.equal(state.status, "selecting", "King of Hearts ends the contract as soon as its trick is collected");
  assert.equal(state.completedContract, "king_hearts");
});

test("Ace is highest, followed by King, Queen, Jack and pip cards", () => {
  const state = fixedGame("tricks");
  state.players.forEach((player) => { player.hand = []; });
  state.players[0].hand = [{ suit: "clubs", rank: 13 }];
  state.players[1].hand = [{ suit: "clubs", rank: 11 }];
  state.players[2].hand = [{ suit: "clubs", rank: 12 }];
  state.players[3].hand = [{ suit: "clubs", rank: 14 }];
  state.currentTurn = 0;
  playTrixCard(state, 0, state.players[0].hand[0], 2_000);
  playTrixCard(state, 3, state.players[3].hand[0], 3_000);
  playTrixCard(state, 2, state.players[2].hand[0], 4_000);
  playTrixCard(state, 1, state.players[1].hand[0], 5_000);
  assert.equal(state.trickHistory[0].winnerIndex, 3, "Ace beats King, Queen and Jack");
  assert.equal(state.players[3].score, -15);
});

test("Trix opens at jacks and then only connects adjacent ranks", () => {
  const state = fixedGame("trix");
  assert.ok(legalTrixCards(state, 0).some((card) => card.rank === 11));
  assert.ok(legalTrixCards(state, 0).every((card) => card.rank === 11));
  playTrixCard(state, 0, { suit: "clubs", rank: 11 }, 2_000);
  assert.deepEqual(state.trixTable.clubs, [11]);
  assert.ok(legalTrixCards(state, 1).some((card) => card.suit === "clubs" && card.rank === 10));
  assert.ok(legalTrixCards(state, 1).some((card) => card.suit === "clubs" && card.rank === 12));
});

test("contract naming opens a public double-choice phase", () => {
  const state = fixedGame("queens", false);
  assert.equal(state.status, "doubling");
  assert.deepEqual(state.doublePending.sort(), [0, 1]);
  resolveTrixDoubleChoice(state, 0, [{ suit: "diamonds", rank: 12 }], 1_500);
  assert.equal(state.doubledCards["diamonds:12"], 0);
  resolveTrixDoubleChoice(state, 1, [], 1_500);
  assert.equal(state.status, "playing");
  assert.deepEqual(state.doublePending, []);
});

test("expired double decisions are declined and the contract starts", () => {
  const state = fixedGame("king_hearts", false);
  expireTrixDoubling(state, 20_000);
  assert.equal(state.status, "playing");
  assert.deepEqual(state.doublePending, []);
  assert.deepEqual(state.doubledCards, {});
});

test("Trix automatically passes players with no legal card", () => {
  const state = fixedGame("trix");
  state.players[0].hand = [{ suit: "hearts", rank: 9 }];
  state.players[1].hand = [{ suit: "clubs", rank: 10 }];
  state.players[2].hand = [{ suit: "diamonds", rank: 8 }];
  state.players[3].hand = [{ suit: "clubs", rank: 11 }];
  state.passes = [0, 0, 0, 0];
  state.passCount = 0;
  state.lastPassSeat = null;
  state.currentTurn = 3;
  playTrixCard(state, 3, { suit: "clubs", rank: 11 }, 2_000);
  assert.equal(state.currentTurn, 1);
  assert.equal(state.passes[2], 1);
  assert.equal(state.lastPassSeat, 2);
});

test("Trix pass is rejected while a legal card exists", () => {
  const state = fixedGame("trix");
  assert.throws(() => passTrixTurn(state, 0, 2_000), /playable-card-available/);
});


test("tricks contract deducts 15 points from the winner of each trick", () => {
  const state = fixedGame("tricks");
  playTrixCard(state, 0, { suit: "spades", rank: 8 }, 2_000);
  playTrixCard(state, 3, { suit: "spades", rank: 4 }, 3_000);
  playTrixCard(state, 2, { suit: "spades", rank: 3 }, 4_000);
  playTrixCard(state, 1, { suit: "spades", rank: 2 }, 5_000);
  assert.equal(state.players[0].score, -15);
  assert.equal(state.players[0].tricksWon, 1);
  assert.equal(state.trickHistory[0].winnerIndex, 0);
});

test("Trix finish order awards 200, 150, 100 and 50 points", () => {
  const state = createTrixGame(users, () => 0.3, 1_000);
  const hands = [
    [{ suit: "clubs", rank: 11 }],
    [{ suit: "clubs", rank: 13 }],
    [{ suit: "clubs", rank: 12 }],
    [{ suit: "clubs", rank: 10 }],
  ];
  state.players.forEach((player, index) => { player.hand = hands[index]; });
  state.kingIndex = 0;
  state.currentTurn = 0;
  selectTrixContract(state, 0, "trix", 1_000);
  playTrixCard(state, 0, hands[0][0], 2_000);
  playTrixCard(state, 3, hands[3][0], 3_000);
  playTrixCard(state, 2, hands[2][0], 4_000);
  playTrixCard(state, 1, hands[1][0], 5_000);
  assert.deepEqual(state.players.map((player) => player.score), [200, 50, 100, 150]);
  assert.equal(state.completedContract, "trix");
});


test("each completed Trix contract deals 13 new cards while retaining kingdom scores", () => {
  const state = createTrixGame(users, () => 0.31, 1_000);
  const hands = [
    [{ suit: "clubs", rank: 11 }],
    [{ suit: "clubs", rank: 13 }],
    [{ suit: "clubs", rank: 12 }],
    [{ suit: "clubs", rank: 10 }],
  ];
  state.players.forEach((player, index) => { player.hand = hands[index]; });
  state.kingIndex = 0;
  state.currentTurn = 0;
  selectTrixContract(state, 0, "trix", 1_000);
  [0, 3, 2, 1].forEach((seat, turn) => playTrixCard(state, seat, hands[seat][0], 2_000 + turn));
  assert.equal(state.status, "selecting");
  assert.deepEqual(state.usedContracts, ["trix"]);
  assert.deepEqual(state.players.map((player) => player.hand.length), [13, 13, 13, 13]);
  assert.deepEqual(state.players.map((player) => player.score), [200, 50, 100, 150]);
  assert.equal(state.kingIndex, 0);
});

 
test("Queens contract ends immediately after the fourth queen is collected", () => {
  const state = fixedGame("queens");
  const priorQueens = [
    { suit: "hearts", rank: 12 },
    { suit: "spades", rank: 12 },
    { suit: "clubs", rank: 12 },
  ];
  state.trickHistory = priorQueens.map((card, index) => ({
    number: index + 1,
    leadSuit: card.suit,
    plays: [{ playerIndex: index, card }],
    winnerIndex: index,
    scoreDelta: -25,
    scoredCards: [{ card, penalty: -25, doublerIndex: null }],
  }));
  playTrixCard(state, 0, { suit: "diamonds", rank: 12 }, 2_000);
  playTrixCard(state, 3, { suit: "diamonds", rank: 4 }, 3_000);
  playTrixCard(state, 2, { suit: "diamonds", rank: 3 }, 4_000);
  playTrixCard(state, 1, { suit: "diamonds", rank: 2 }, 5_000);
  assert.equal(state.status, "selecting");
  assert.equal(state.completedContract, "queens");
  assert.deepEqual(state.players.map((player) => player.hand.length), [13, 13, 13, 13]);
});

test("Diamonds contract ends after all thirteen diamonds have been collected", () => {
  const state = fixedGame("diamonds");
  const earlierDiamonds = [5, 6, 7, 8, 9, 10, 11, 13, 14].map((rank) => ({
    suit: "diamonds", rank,
  }));
  state.trickHistory = [0, 1, 2].map((index) => ({
    number: index + 1,
    leadSuit: "diamonds",
    plays: earlierDiamonds.slice(index * 3, index * 3 + 3).map((card, playerIndex) => ({
      playerIndex, card,
    })),
    winnerIndex: index,
    scoreDelta: -30,
    scoredCards: [],
  }));
  playTrixCard(state, 0, { suit: "diamonds", rank: 12 }, 2_000);
  playTrixCard(state, 3, { suit: "diamonds", rank: 4 }, 3_000);
  playTrixCard(state, 2, { suit: "diamonds", rank: 3 }, 4_000);
  playTrixCard(state, 1, { suit: "diamonds", rank: 2 }, 5_000);
  assert.equal(state.status, "selecting");
  assert.equal(state.completedContract, "diamonds");
  assert.deepEqual(state.players.map((player) => player.hand.length), [13, 13, 13, 13]);
});

test("clockwise trick order advances from bottom to left then top", () => {
  assert.equal(TRIX_TURN_DIRECTION, "clockwise");
  const state = fixedGame("tricks");
  playTrixCard(state, 0, { suit: "spades", rank: 8 }, 2_000);
  assert.equal(state.currentTurn, 3);
  playTrixCard(state, 3, { suit: "spades", rank: 4 }, 3_000);
  assert.equal(state.currentTurn, 2);
});

test("timeout selects a valid default contract and resets a 15-second deadline", () => {
  const state = createTrixGame(users, () => 0.2, 1_000);
  applyTrixTimeout(state, state.deadlineAt);
  assert.ok(["playing", "doubling"].includes(state.status));
  assert.equal(state.contract, "king_hearts");
  assert.equal(state.deadlineAt, 31_000);
});
