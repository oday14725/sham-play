export const TRIX_TURN_TIMEOUT_MS = 15_000;
export const TRIX_TURN_DIRECTION = "clockwise";
export const TRIX_CONTRACTS = Object.freeze(["king_hearts", "queens", "diamonds", "tricks", "trix"]);
export const TRIX_SUITS = Object.freeze(["hearts", "spades", "diamonds", "clubs"]);
export const TRIX_RANKS = Object.freeze([2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14]);

const CONTRACT_POINTS = Object.freeze({
  king_hearts: -75,
  queens: -25,
  diamonds: -10,
  tricks: -15,
});
const TRIX_FINISH_POINTS = Object.freeze([200, 150, 100, 50]);

export function cardKey(card) {
  return `${card.suit}:${card.rank}`;
}

export function createTrixDeck() {
  return TRIX_SUITS.flatMap((suit) => TRIX_RANKS.map((rank) => ({ suit, rank })));
}

function shuffledDeck(random = Math.random) {
  const deck = createTrixDeck();
  for (let i = deck.length - 1; i > 0; i -= 1) {
    const j = Math.floor(random() * (i + 1));
    [deck[i], deck[j]] = [deck[j], deck[i]];
  }
  return deck;
}

function dealContractHand(state, random = Math.random) {
  const deck = shuffledDeck(random);
  state.players.forEach((player) => {
    player.hand = [];
    player.tricksWon = 0;
    player.finishPlace = null;
  });
  for (let i = 0; i < deck.length; i += 1) {
    state.players[i % 4].hand.push(deck[i]);
  }
  state.players.forEach((player) => player.hand.sort((a, b) =>
    TRIX_SUITS.indexOf(a.suit) - TRIX_SUITS.indexOf(b.suit) || b.rank - a.rank,
  ));
  state.trickPlays = [];
  state.trickHistory = [];
  state.trixTable = Object.fromEntries(TRIX_SUITS.map((suit) => [suit, []]));
  state.placements = [];
  state.passCount = 0;
  state.passes = [0, 0, 0, 0];
  state.lastPassSeat = null;
  state.doublePending = [];
  state.doubledCards = {};
  state.contract = null;
  state.completedContract = null;
  state.status = "selecting";
  state.currentTurn = state.kingIndex;
  state.deadlineAt = Date.now() + TRIX_TURN_TIMEOUT_MS;
}

function dealKingdom(state, random = Math.random) {
  dealContractHand(state, random);
  state.usedContracts = [];
}

export function createTrixGame(players, random = Math.random, now = Date.now()) {
  if (!Array.isArray(players) || players.length !== 4) throw new Error("trix-requires-four-players");
  const normalized = players.map((player, index) => ({
    user: { id: String(player.id), username: String(player.username || `Player ${index + 1}`) },
    hand: [],
    score: 0,
    tricksWon: 0,
    finishPlace: null,
  }));
  const state = {
    gameType: "trix",
    status: "selecting",
    players: normalized,
    kingdom: 0,
    firstKingIndex: 0,
    kingIndex: 0,
    contract: null,
    usedContracts: [],
    currentTurn: 0,
    deadlineAt: now + TRIX_TURN_TIMEOUT_MS,
    trickPlays: [],
    trickHistory: [],
    trixTable: Object.fromEntries(TRIX_SUITS.map((suit) => [suit, []])),
    placements: [],
    passCount: 0,
    passes: [0, 0, 0, 0],
    lastPassSeat: null,
    doublePending: [],
    doubledCards: {},
    completedContract: null,
    lastPlay: null,
    winnerIndex: null,
  };
  dealKingdom(state, random);
  const sevenHeartsOwner = state.players.findIndex((player) =>
    player.hand.some((card) => card.suit === "hearts" && card.rank === 7),
  );
  state.firstKingIndex = sevenHeartsOwner;
  state.kingIndex = sevenHeartsOwner;
  state.currentTurn = sevenHeartsOwner;
  state.deadlineAt = now + TRIX_TURN_TIMEOUT_MS;
  return state;
}

export function legalTrixCards(state, playerIndex) {
  const player = state.players[playerIndex];
  if (!player || state.status !== "playing" || state.contract !== "trix") return [];
  const placed = state.trixTable;
  return player.hand.filter((card) => {
    if (card.rank === 11) return true;
    const ranks = placed[card.suit] || [];
    return ranks.includes(card.rank - 1) || ranks.includes(card.rank + 1);
  });
}

export function legalTrickCards(state, playerIndex) {
  const player = state.players[playerIndex];
  if (!player || state.status !== "playing" || !state.contract || state.contract === "trix") return [];
  const leadSuit = state.trickPlays[0]?.card.suit;
  if (!leadSuit) return [...player.hand];
  const matching = player.hand.filter((card) => card.suit === leadSuit);
  return matching.length ? matching : [...player.hand];
}

export function legalTrixTurnCards(state, playerIndex) {
  return state.contract === "trix"
    ? legalTrixCards(state, playerIndex)
    : legalTrickCards(state, playerIndex);
}

export function selectTrixContract(state, playerIndex, contract, now = Date.now()) {
  if (state.status !== "selecting") throw new Error("trix-not-selecting");
  if (playerIndex !== state.kingIndex || playerIndex !== state.currentTurn) throw new Error("not-king-turn");
  if (!TRIX_CONTRACTS.includes(contract)) throw new Error("invalid-trix-contract");
  if (state.usedContracts.includes(contract)) throw new Error("trix-contract-already-used");
  state.contract = contract;
  const pending = state.players.flatMap((player, index) =>
    eligibleTrixDoubleCards(contract, player.hand).length ? [index] : [],
  );
  state.doublePending = pending;
  state.status = pending.length ? "doubling" : "playing";
  state.currentTurn = state.kingIndex;
  state.trickPlays = [];
  state.trickHistory = [];
  state.placements = [];
  state.passCount = 0;
  state.passes = [0, 0, 0, 0];
  state.lastPassSeat = null;
  state.trixTable = Object.fromEntries(TRIX_SUITS.map((suit) => [suit, []]));
  state.doubledCards = {};
  state.completedContract = null;
  state.deadlineAt = now + TRIX_TURN_TIMEOUT_MS;
  return state.status === "playing" && contract === "trix"
    ? autoPassToNextPlayable(state, playerIndex, now)
    : state;
}

function eligibleTrixDoubleCards(contract, hand) {
  return hand.filter((card) =>
    (contract === "king_hearts" && card.suit === "hearts" && card.rank === 13) ||
    (contract === "queens" && card.rank === 12),
  );
}

export function eligibleTrixDoubles(state, playerIndex) {
  if (state.status !== "doubling" || !state.doublePending.includes(playerIndex)) return [];
  return eligibleTrixDoubleCards(state.contract, state.players[playerIndex]?.hand || [])
    .filter((card) => state.doubledCards[cardKey(card)] === undefined);
}

export function resolveTrixDoubleChoice(state, playerIndex, cards = [], now = Date.now()) {
  if (state.status !== "doubling") throw new Error("trix-not-doubling");
  if (!state.doublePending.includes(playerIndex)) throw new Error("double-decision-not-pending");
  if (!Array.isArray(cards)) throw new Error("invalid-double-cards");
  const unique = new Set(cards.map(cardKey));
  if (unique.size !== cards.length) throw new Error("duplicate-double-card");
  const eligible = eligibleTrixDoubles(state, playerIndex);
  if (cards.some((card) => !eligible.some((candidate) => cardKey(candidate) === cardKey(card)))) {
    throw new Error("card-cannot-be-doubled");
  }
  for (const card of cards) state.doubledCards[cardKey(card)] = playerIndex;
  state.doublePending = state.doublePending.filter((seat) => seat !== playerIndex);
  if (!state.doublePending.length) {
    state.status = "playing";
    state.currentTurn = state.kingIndex;
    state.deadlineAt = now + TRIX_TURN_TIMEOUT_MS;
    if (state.contract === "trix") return autoPassToNextPlayable(state, state.kingIndex, now);
  }
  return state;
}

export function doubleTrixCard(state, playerIndex, card, now = Date.now()) {
  return resolveTrixDoubleChoice(state, playerIndex, [card], now);
}

export function expireTrixDoubling(state, now = Date.now()) {
  if (state.status !== "doubling") return state;
  state.status = "playing";
  state.doublePending = [];
  state.currentTurn = state.kingIndex;
  state.deadlineAt = now + TRIX_TURN_TIMEOUT_MS;
  return state.contract === "trix"
    ? autoPassToNextPlayable(state, state.kingIndex, now)
    : state;
}

function nextActivePlayer(state, fromIndex) {
  for (let offset = 1; offset <= 4; offset += 1) {
    const index = (fromIndex - offset + 4) % 4;
    if (state.players[index].hand.length > 0) return index;
  }
  return -1;
}

function autoPassToNextPlayable(state, fromIndex, now = Date.now()) {
  if (!Array.isArray(state.passes) || state.passes.length !== 4) state.passes = [0, 0, 0, 0];
  if (!Number.isFinite(state.passCount)) state.passCount = 0;
  let next = nextActivePlayer(state, fromIndex);
  const seen = new Set();
  while (next >= 0 && !seen.has(next)) {
    seen.add(next);
    if (legalTrixCards(state, next).length) break;
    state.passes[next] = (state.passes[next] || 0) + 1;
    state.passCount += 1;
    state.lastPassSeat = next;
    next = nextActivePlayer(state, next);
  }
  state.currentTurn = next;
  state.deadlineAt = now + TRIX_TURN_TIMEOUT_MS;
  return state;
}

function finishContract(state, now, random = Math.random) {
  const completedContract = state.contract;
  state.completedContract = completedContract;
  state.usedContracts.push(completedContract);
  state.contract = null;
  state.trickPlays = [];
  state.trixTable = Object.fromEntries(TRIX_SUITS.map((suit) => [suit, []]));
  state.passCount = 0;
  state.status = "selecting";

  if (state.usedContracts.length >= TRIX_CONTRACTS.length) {
    if (state.kingdom >= 3) {
      state.status = "game_over";
      const ranked = state.players
        .map((player, index) => ({ index, score: player.score }))
        .sort((a, b) => b.score - a.score);
      state.winnerIndex = ranked[0]?.index ?? null;
      state.finalRanking = ranked;
      state.deadlineAt = 0;
      return state;
    }
    state.kingdom += 1;
    state.kingIndex = (state.firstKingIndex - state.kingdom + 4) % 4;
    state.usedContracts = [];
    dealKingdom(state, random);
  } else {
    const usedContracts = [...state.usedContracts];
    dealContractHand(state, random);
    state.usedContracts = usedContracts;
    state.completedContract = completedContract;
    state.deadlineAt = now + TRIX_TURN_TIMEOUT_MS;
  }
  return state;
}

function isContractCompleteAfterTrick(state) {
  const allPlayed = state.trickHistory.flatMap((trick) => trick.plays.map((play) => play.card));
  switch (state.contract) {
    case "king_hearts":
      return allPlayed.some((card) => card.suit === "hearts" && card.rank === 13);
    case "queens":
      return allPlayed.filter((card) => card.rank === 12).length >= 4;
    case "diamonds":
      return allPlayed.filter((card) => card.suit === "diamonds").length >= 13;
    case "tricks":
      return state.trickHistory.length >= 13;
    default:
      return false;
  }
}

function scoreCompletedTrick(state, plays) {
  const leadSuit = plays[0].card.suit;
  const winner = plays
    .filter((play) => play.card.suit === leadSuit)
    .reduce((best, play) => play.card.rank > best.card.rank ? play : best);
  const winnerPlayer = state.players[winner.playerIndex];
  winnerPlayer.tricksWon += 1;

  let scoreDelta = 0;
  const scoredCards = [];
  if (state.contract === "tricks") {
    scoreDelta = CONTRACT_POINTS.tricks;
  } else {
    for (const play of plays) {
      let penalty = 0;
      if (state.contract === "king_hearts" && play.card.suit === "hearts" && play.card.rank === 13) {
        penalty = CONTRACT_POINTS.king_hearts;
      } else if (state.contract === "queens" && play.card.rank === 12) {
        penalty = CONTRACT_POINTS.queens;
      } else if (state.contract === "diamonds" && play.card.suit === "diamonds") {
        penalty = CONTRACT_POINTS.diamonds;
      }
      if (penalty !== 0) {
        const key = cardKey(play.card);
        const doublerIndex = state.doubledCards[key];
        if (doublerIndex !== undefined) {
          state.players[doublerIndex].score += Math.abs(penalty);
          penalty *= 2;
        }
        winnerPlayer.score += penalty;
        scoreDelta += penalty;
        scoredCards.push({ card: play.card, penalty, doublerIndex: doublerIndex ?? null });
      }
    }
  }
  if (state.contract === "tricks") winnerPlayer.score += scoreDelta;
  state.trickHistory.push({
    number: state.trickHistory.length + 1,
    leadSuit,
    plays: plays.map((play) => ({ ...play, card: { ...play.card } })),
    winnerIndex: winner.playerIndex,
    scoreDelta,
    scoredCards,
  });
  return winner.playerIndex;
}

export function playTrixCard(state, playerIndex, card, now = Date.now()) {
  if (state.status !== "playing") throw new Error("trix-not-playing");
  if (playerIndex !== state.currentTurn) throw new Error("not-your-turn");
  const player = state.players[playerIndex];
  const handIndex = player.hand.findIndex((held) => cardKey(held) === cardKey(card));
  if (handIndex < 0) throw new Error("card-not-in-hand");
  const legal = legalTrixTurnCards(state, playerIndex);
  if (!legal.some((candidate) => cardKey(candidate) === cardKey(card))) throw new Error("illegal-trix-card");
  player.hand.splice(handIndex, 1);
  state.lastPlay = { playerIndex, card: { ...card }, at: now };
  state.passCount = 0;

  if (state.contract === "trix") {
    const ranks = state.trixTable[card.suit];
    if (!ranks.includes(card.rank)) ranks.push(card.rank);
    ranks.sort((a, b) => a - b);
    if (player.hand.length === 0 && !state.placements.includes(playerIndex)) {
      state.placements.push(playerIndex);
      player.finishPlace = state.placements.length;
      player.score += TRIX_FINISH_POINTS[player.finishPlace - 1];
    }
    if (state.placements.length === 4) {
      return finishContract(state, now);
    }
    return autoPassToNextPlayable(state, playerIndex, now);
  }

  state.trickPlays.push({ playerIndex, card: { ...card } });
  if (state.trickPlays.length === 4) {
    const winnerIndex = scoreCompletedTrick(state, state.trickPlays);
    state.trickPlays = [];
    if (isContractCompleteAfterTrick(state)) return finishContract(state, now);
    state.currentTurn = winnerIndex;
  } else {
    state.currentTurn = nextActivePlayer(state, playerIndex);
  }
  state.deadlineAt = now + TRIX_TURN_TIMEOUT_MS;
  return state;
}

export function passTrixTurn(state, playerIndex, now = Date.now()) {
  if (state.status !== "playing" || state.contract !== "trix") throw new Error("trix-pass-not-allowed");
  if (playerIndex !== state.currentTurn) throw new Error("not-your-turn");
  if (legalTrixCards(state, playerIndex).length > 0) throw new Error("playable-card-available");
  if (!Array.isArray(state.passes) || state.passes.length !== 4) state.passes = [0, 0, 0, 0];
  if (!Number.isFinite(state.passCount)) state.passCount = 0;
  state.passes[playerIndex] = (state.passes[playerIndex] || 0) + 1;
  state.passCount += 1;
  state.lastPassSeat = playerIndex;
  return autoPassToNextPlayable(state, playerIndex, now);
}

export function chooseTrixTimeoutAction(state, playerIndex) {
  if (state.status === "selecting") {
    return { type: "select_contract", contract: TRIX_CONTRACTS.find((item) => !state.usedContracts.includes(item)) };
  }
  if (state.contract === "trix") {
    const legal = legalTrixCards(state, playerIndex);
    if (!legal.length) return { type: "pass" };
    return { type: "move", card: [...legal].sort((a, b) =>
      a.rank - b.rank || TRIX_SUITS.indexOf(a.suit) - TRIX_SUITS.indexOf(b.suit),
    )[0] };
  }
  const legal = legalTrickCards(state, playerIndex);
  const penaltySuit = state.contract === "diamonds" ? "diamonds" : null;
  const ordered = [...legal].sort((a, b) => {
    const aPenalty = (state.contract === "queens" && a.rank === 12) ||
      (state.contract === "king_hearts" && a.suit === "hearts" && a.rank === 13) ||
      (penaltySuit && a.suit === penaltySuit) ? 1 : 0;
    const bPenalty = (state.contract === "queens" && b.rank === 12) ||
      (state.contract === "king_hearts" && b.suit === "hearts" && b.rank === 13) ||
      (penaltySuit && b.suit === penaltySuit) ? 1 : 0;
    return aPenalty - bPenalty || a.rank - b.rank;
  });
  return ordered.length ? { type: "move", card: ordered[0] } : null;
}

export function applyTrixTimeout(state, now = Date.now()) {
  if (state.status === "game_over" || !state.deadlineAt || now < state.deadlineAt) return state;
  if (state.status === "doubling") return expireTrixDoubling(state, now);
  const playerIndex = state.currentTurn;
  const action = chooseTrixTimeoutAction(state, playerIndex);
  if (!action) return state;
  if (action.type === "select_contract") return selectTrixContract(state, playerIndex, action.contract, now);
  if (action.type === "pass") return passTrixTurn(state, playerIndex, now);
  return playTrixCard(state, playerIndex, action.card, now);
}

export function trixStateForPlayer(state, playerIndex) {
  return {
    ...state,
    players: state.players.map((player, index) => ({
      user: player.user,
      score: player.score,
      tricksWon: player.tricksWon,
      cardsCount: player.hand.length,
      finishPlace: player.finishPlace,
      hand: index === playerIndex ? player.hand.map((card) => ({ ...card })) : undefined,
    })),
    myIndex: playerIndex,
  };
}
