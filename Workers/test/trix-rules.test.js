import test from "node:test";
import assert from "node:assert/strict";
import {
  createTrixGame,
  legalTrixCards,
  eligibleTrixDoubleCards,
  resolveTrixDouble,
  selectTrixContract,
  playTrixCard,
  passTrixTurn,
  applyTrixTimeout,
} from "../src/trix-rules.js";

const card = (suit, rank) => ({ suit, rank });
function fixture(hands, overrides = {}) {
  const players = hands.map((hand, index) => ({
    user: { id: `user-${index}`, username: `P${index + 1}` },
    hand: [...hand],
    score: 0,
    tricksWon: 0,
    finishPlace: null,
    botControlled: false,
  }));
  return {
    players,
    kingdom: 0,
    firstKingIndex: 0,
    kingIndex: 0,
    currentTurn: 0,
    contract: "tricks",
    usedContracts: [],
    status: "playing",
    deadlineAt: 20_000,
    trickPlays: [],
    trickHistory: [],
    trixTable: { HEARTS: [], DIAMONDS: [], CLUBS: [], SPADES: [] },
    placements: [],
    doubledCards: {},
    completedContract: null,
    lastPlay: null,
    winnerIndex: null,
    doublePending: [],
    passes: [0, 0, 0, 0],
    lastPassSeat: null,
    ...overrides,
  };
}

test("a Trix match starts with four unique 13-card hands and the seven of hearts holder as king", () => {
  const users = [0, 1, 2, 3].map((index) => ({ id: `user-${index}`, username: `P${index + 1}` }));
  const state = createTrixGame(users, 1_000);
  assert.equal(state.players.length, 4);
  assert.deepEqual(state.players.map((player) => player.hand.length), [13, 13, 13, 13]);
  const cards = state.players.flatMap((player) => player.hand);
  assert.equal(new Set(cards.map((item) => `${item.suit}:${item.rank}`)).size, 52);
  assert.ok(state.players[state.kingIndex].hand.some((item) => item.suit === "HEARTS" && item.rank === 7));
  assert.equal(state.currentTurn, state.kingIndex);
  assert.equal(state.status, "selecting");
});

test("trick turns advance from the player to the right, then top, then left", () => {
  let state = fixture([
    [card("SPADES", 13)],
    [card("SPADES", 2)],
    [card("SPADES", 3)],
    [card("SPADES", 14)],
  ]);
  state = playTrixCard(state, 0, card("SPADES", 13), 1_000);
  assert.equal(state.currentTurn, 1);
  state = playTrixCard(state, 1, card("SPADES", 2), 2_000);
  assert.equal(state.currentTurn, 2);
  state = playTrixCard(state, 2, card("SPADES", 3), 3_000);
  assert.equal(state.currentTurn, 3);
  state = playTrixCard(state, 3, card("SPADES", 14), 4_000);
  assert.equal(state.status, "trick_reveal");
  assert.equal(state.trickPlays.length, 4);
  assert.equal(state.trickHistory.length, 1);
  assert.equal(state.trickHistory[0].winnerIndex, 3);
  assert.equal(state.currentTurn, 3);
  assert.equal(state.deadlineAt, 5_800);
});

test("players must follow the lead suit when they hold it", () => {
  const state = fixture([
    [card("SPADES", 13), card("HEARTS", 2)],
    [card("SPADES", 2), card("HEARTS", 4)],
    [card("DIAMONDS", 3)],
    [card("CLUBS", 4)],
  ]);
  const lead = playTrixCard(state, 0, card("SPADES", 13), 1_000);
  assert.deepEqual(legalTrixCards(lead, 1), [card("SPADES", 2)]);
  assert.throws(() => playTrixCard(lead, 1, card("HEARTS", 4), 2_000), /illegal-trix-card/);
});

test("a doubled queen is revealed, scores double penalty, and compensates its doubler only when another seat wins", () => {
  let state = fixture([
    [card("DIAMONDS", 12)],
    [card("DIAMONDS", 2)],
    [card("DIAMONDS", 3)],
    [card("DIAMONDS", 14)],
  ], {
    contract: "queens",
    status: "doubling",
    doublePending: [0, 1],
  });
  assert.deepEqual(eligibleTrixDoubleCards(state, 0), [card("DIAMONDS", 12)]);
  state = resolveTrixDouble(state, 0, [card("DIAMONDS", 12)], 1_000);
  assert.equal(state.status, "doubling");
  assert.equal(state.doubledCards["DIAMONDS:12"], 0);
  state = resolveTrixDouble(state, 1, [], 1_100);
  assert.equal(state.status, "playing");
  state = playTrixCard(state, 0, card("DIAMONDS", 12), 2_000);
  state = playTrixCard(state, 1, card("DIAMONDS", 2), 3_000);
  state = playTrixCard(state, 2, card("DIAMONDS", 3), 4_000);
  state = playTrixCard(state, 3, card("DIAMONDS", 14), 5_000);
  assert.equal(state.trickHistory[0].winnerIndex, 3);
  assert.equal(state.players[0].score, 25);
  assert.equal(state.players[3].score, -50);
  assert.deepEqual(state.trickHistory[0].bonusScores, { 0: 25 });
});

test("when a doubled queen holder is forced to win the trick, the opening player gets +25", () => {
  let state = fixture([
    [card("DIAMONDS", 12)],
    [card("DIAMONDS", 2)],
    [card("DIAMONDS", 3)],
    [card("DIAMONDS", 4)],
  ], {
    contract: "queens",
    status: "doubling",
    doublePending: [0],
    kingIndex: 1,
    currentTurn: 1,
  });
  state = resolveTrixDouble(state, 0, [card("DIAMONDS", 12)], 1_000);
  state = playTrixCard(state, 1, card("DIAMONDS", 2), 2_000);
  state = playTrixCard(state, 2, card("DIAMONDS", 3), 3_000);
  state = playTrixCard(state, 3, card("DIAMONDS", 4), 4_000);
  state = playTrixCard(state, 0, card("DIAMONDS", 12), 5_000);

  assert.equal(state.trickHistory[0].winnerIndex, 0);
  assert.equal(state.players[0].score, -50);
  assert.equal(state.players[1].score, 25);
  assert.deepEqual(state.trickHistory[0].bonusScores, { 1: 25 });
});

test("when a doubled queen owner leads and takes it, only the original penalty is charged", () => {
  let state = fixture([
    [card("DIAMONDS", 12)],
    [card("DIAMONDS", 2)],
    [card("DIAMONDS", 3)],
    [card("DIAMONDS", 4)],
  ], {
    contract: "queens",
    status: "doubling",
    doublePending: [0],
  });
  state = resolveTrixDouble(state, 0, [card("DIAMONDS", 12)], 1_000);
  state = playTrixCard(state, 0, card("DIAMONDS", 12), 2_000);
  state = playTrixCard(state, 1, card("DIAMONDS", 2), 3_000);
  state = playTrixCard(state, 2, card("DIAMONDS", 3), 4_000);
  state = playTrixCard(state, 3, card("DIAMONDS", 4), 5_000);

  assert.equal(state.players[0].score, -25);
  assert.deepEqual(state.trickHistory[0].bonusScores, {});
});

test("a doubled king taken by its owner after another player opens gives the opener +75", () => {
  let state = fixture([
    [card("HEARTS", 13)],
    [card("HEARTS", 2)],
    [card("HEARTS", 3)],
    [card("HEARTS", 4)],
  ], {
    contract: "king_hearts",
    status: "doubling",
    doublePending: [0],
    kingIndex: 1,
    currentTurn: 1,
  });
  state = resolveTrixDouble(state, 0, [card("HEARTS", 13)], 1_000);
  state = playTrixCard(state, 1, card("HEARTS", 2), 2_000);
  state = playTrixCard(state, 2, card("HEARTS", 3), 3_000);
  state = playTrixCard(state, 3, card("HEARTS", 4), 4_000);
  state = playTrixCard(state, 0, card("HEARTS", 13), 5_000);

  assert.equal(state.players[0].score, -150);
  assert.equal(state.players[1].score, 75);
  assert.deepEqual(state.trickHistory[0].bonusScores, { 1: 75 });
});

test("cutting a doubled queen compensates its owner but not the player who opened", () => {
  let state = fixture([
    [card("DIAMONDS", 12)],
    [card("CLUBS", 10)],
    [card("CLUBS", 3)],
    [card("CLUBS", 14)],
  ], {
    contract: "queens",
    status: "doubling",
    doublePending: [0],
    kingIndex: 1,
    currentTurn: 1,
  });
  state = resolveTrixDouble(state, 0, [card("DIAMONDS", 12)], 1_000);
  state = playTrixCard(state, 1, card("CLUBS", 10), 2_000);
  state = playTrixCard(state, 2, card("CLUBS", 3), 3_000);
  state = playTrixCard(state, 3, card("CLUBS", 14), 4_000);
  state = playTrixCard(state, 0, card("DIAMONDS", 12), 5_000);

  assert.equal(state.trickHistory[0].winnerIndex, 3);
  assert.equal(state.players[0].score, 25);
  assert.equal(state.players[3].score, -50);
  assert.deepEqual(state.trickHistory[0].bonusScores, { 0: 25 });
});

test("Trix opens each suit at its jack and automatically passes players with no legal adjacent card", () => {
  let state = fixture([
    [card("CLUBS", 11)],
    [card("HEARTS", 9)],
    [card("CLUBS", 10)],
    [card("DIAMONDS", 8)],
  ], {
    contract: "trix",
    trixTable: { HEARTS: [], DIAMONDS: [], CLUBS: [], SPADES: [] },
  });
  assert.deepEqual(legalTrixCards(state, 0), [card("CLUBS", 11)]);
  const selected = selectTrixContract({ ...state, status: "selecting" }, 0, "trix", 1_000);
  assert.equal(selected.status, "playing");
  assert.equal(selected.currentTurn, 0);
  state = playTrixCard(selected, 0, card("CLUBS", 11), 2_000);
  assert.equal(state.currentTurn, 2);
  assert.equal(state.passes[1], 1);
  assert.equal(state.lastPassSeat, 1);
  assert.deepEqual(legalTrixCards(state, 2), [card("CLUBS", 10)]);
});

test("Trix passing is rejected while a legal card exists", () => {
  const state = fixture([
    [card("CLUBS", 11)],
    [card("CLUBS", 10)],
    [card("DIAMONDS", 8)],
    [card("HEARTS", 9)],
  ], { contract: "trix" });
  assert.throws(() => passTrixTurn(state, 0, 2_000), /playable-card-available/);
});

test("a completed trick remains visible for one second before the next turn begins", () => {
  let state = fixture([
    [card("SPADES", 13)],
    [card("SPADES", 2)],
    [card("SPADES", 3)],
    [card("SPADES", 14)],
  ]);
  state = playTrixCard(state, 0, card("SPADES", 13), 1_000);
  state = playTrixCard(state, 1, card("SPADES", 2), 2_000);
  state = playTrixCard(state, 2, card("SPADES", 3), 3_000);
  state = playTrixCard(state, 3, card("SPADES", 14), 4_000);
  assert.equal(state.status, "trick_reveal");
  assert.equal(state.trickPlays.length, 4);
  assert.equal(applyTrixTimeout(state, 4_999).status, "trick_reveal");
  const next = applyTrixTimeout(state, 5_800);
  assert.equal(next.status, "playing");
  assert.deepEqual(next.trickPlays, []);
  assert.equal(next.currentTurn, 3);
});

test("Trix table serialization matches Android lower-case suit keys", async () => {
  const { serializeTrixTable } = await import("../src/trix-rules.js");
  assert.deepEqual(
    serializeTrixTable({
      HEARTS: [7, 8],
      DIAMONDS: [11],
      CLUBS: [],
      SPADES: [2, 3, 4],
    }),
    {
      hearts: [7, 8],
      diamonds: [11],
      clubs: [],
      spades: [2, 3, 4],
    },
  );
});


test("Trix bots discard a queen when another player is guaranteed to win the trick", async () => {
  const { chooseTrixBotCard } = await import("../src/trix-rules.js");
  const queen = card("HEARTS", 12);
  const state = {
    players: [
      { hand: [] },
      { hand: [] },
      { hand: [] },
      { hand: [queen, card("DIAMONDS", 2)] },
    ],
    currentTurn: 3,
    contract: "queens",
    status: "playing",
    trickPlays: [
      { playerIndex: 0, card: card("CLUBS", 14) },
      { playerIndex: 1, card: card("CLUBS", 13) },
      { playerIndex: 2, card: card("SPADES", 3) },
    ],
    trickHistory: [],
    doubledCards: {},
  };
  assert.deepEqual(chooseTrixBotCard(state, 3), queen);
});

test("Trix bots conserve high cards instead of winning a trick unnecessarily", async () => {
  const { chooseTrixBotCard } = await import("../src/trix-rules.js");
  const low = card("SPADES", 4);
  const state = {
    players: [
      { hand: [] },
      { hand: [card("SPADES", 14), card("SPADES", 12), low] },
      { hand: [] },
      { hand: [] },
    ],
    currentTurn: 1,
    contract: "tricks",
    status: "playing",
    trickPlays: [{ playerIndex: 0, card: card("SPADES", 2) }],
    trickHistory: [],
    doubledCards: {},
  };
  assert.deepEqual(chooseTrixBotCard(state, 1), low);
});

test("Trix reveal lasts 1.8 seconds so the last card remains visible", async () => {
  const { TRIX_REVEAL_MS } = await import("../src/trix-rules.js");
  assert.equal(TRIX_REVEAL_MS, 1_800);
});


test("newly dealt Trix hands are sorted Hearts, Spades, Diamonds, Clubs", () => {
  const users = [0, 1, 2, 3].map((index) => ({ id: `user-${index}`, username: `P${index + 1}` }));
  const state = createTrixGame(users, 1_000);
  const order = ["HEARTS", "SPADES", "DIAMONDS", "CLUBS"];
  for (const player of state.players) {
    const suits = [...new Set(player.hand.map((item) => item.suit))];
    assert.deepEqual(suits, suits.slice().sort((a, b) => order.indexOf(a) - order.indexOf(b)));
  }
});


test("Trix bot evaluates its hand before choosing a kingdom contract", async () => {
  const { chooseTrixBotContract } = await import("../src/trix-rules.js");
  const state = {
    kingIndex: 0,
    usedContracts: [],
    players: [{
      hand: [
        card("HEARTS", 13), card("HEARTS", 14), card("HEARTS", 12),
        card("DIAMONDS", 2), card("DIAMONDS", 4), card("DIAMONDS", 6), card("DIAMONDS", 8),
        card("SPADES", 2), card("CLUBS", 2), card("CLUBS", 3), card("CLUBS", 4),
        card("CLUBS", 5), card("CLUBS", 6),
      ],
    }],
  };
  assert.notEqual(chooseTrixBotContract(state), "king_hearts");
  assert.equal(chooseTrixBotContract(state), "diamonds");
});

test("Trix bot recognizes a hand with four Jacks as a strong Trix kingdom", async () => {
  const { chooseTrixBotContract } = await import("../src/trix-rules.js");
  const state = {
    kingIndex: 0,
    usedContracts: [],
    players: [{
      hand: [
        card("HEARTS", 11), card("SPADES", 11), card("DIAMONDS", 11), card("CLUBS", 11),
        card("HEARTS", 10), card("HEARTS", 12), card("SPADES", 10), card("SPADES", 12),
        card("DIAMONDS", 10), card("DIAMONDS", 12), card("CLUBS", 10), card("CLUBS", 12),
        card("CLUBS", 2),
      ],
    }],
  };
  assert.equal(chooseTrixBotContract(state), "trix");
});
