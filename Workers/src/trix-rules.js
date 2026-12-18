export const TRIX_SUITS = Object.freeze(["HEARTS", "DIAMONDS", "CLUBS", "SPADES"]);
export const TRIX_CONTRACTS = Object.freeze([
  "king_hearts", "queens", "diamonds", "tricks", "trix",
]);
export const TRIX_TURN_MS = 15_000;
export const TRIX_REVEAL_MS = 1_800;
const DECK_SUITS = ["SPADES", "HEARTS", "DIAMONDS", "CLUBS"];
const HAND_SUITS = ["HEARTS", "SPADES", "DIAMONDS", "CLUBS"];
const FINISH_POINTS = [200, 150, 100, 50];

function randomIndex(max) {
  const bytes = new Uint32Array(1);
  crypto.getRandomValues(bytes);
  return bytes[0] % max;
}

function shuffledDeck() {
  const deck = DECK_SUITS.flatMap((suit) =>
    Array.from({ length: 13 }, (_, index) => ({ suit, rank: index + 2 })),
  );
  for (let index = deck.length - 1; index > 0; index -= 1) {
    const other = randomIndex(index + 1);
    [deck[index], deck[other]] = [deck[other], deck[index]];
  }
  return deck;
}

export function cardKey(card) {
  return `${card.suit}:${card.rank}`;
}

export function isValidTrixCard(value) {
  return !!value && TRIX_SUITS.includes(value.suit) &&
    Number.isInteger(value.rank) && value.rank >= 2 && value.rank <= 14;
}

function sortedHand(cards) {
  return [...cards].sort((a, b) =>
    HAND_SUITS.indexOf(a.suit) - HAND_SUITS.indexOf(b.suit) || b.rank - a.rank,
  );
}

function dealHands() {
  const deck = shuffledDeck();
  return Array.from({ length: 4 }, (_, seat) =>
    sortedHand(deck.filter((_card, index) => index % 4 === seat)),
  );
}

function emptyTable() {
  return Object.fromEntries(TRIX_SUITS.map((suit) => [suit, []]));
}

function nextSeat(seat) {
  return (seat + 1) % 4;
}

function nextActivePlayer(players, from) {
  for (let offset = 1; offset <= 4; offset += 1) {
    const seat = (from + offset) % 4;
    if (players[seat].hand.length > 0) return seat;
  }
  return -1;
}

export function createTrixGame(users, now = Date.now()) {
  if (!Array.isArray(users) || users.length !== 4 || new Set(users.map((u) => u.id)).size !== 4) {
    throw new Error("trix-requires-four-players");
  }
  const hands = dealHands();
  const firstKingIndex = hands.findIndex((hand) =>
    hand.some((card) => card.suit === "HEARTS" && card.rank === 7),
  );
  return {
    players: users.map((user, index) => ({
      user: { id: user.id, username: user.username },
      hand: hands[index],
      score: 0,
      tricksWon: 0,
      finishPlace: null,
      botControlled: false,
    })),
    kingdom: 0,
    firstKingIndex,
    kingIndex: firstKingIndex,
    currentTurn: firstKingIndex,
    contract: null,
    usedContracts: [],
    status: "selecting",
    deadlineAt: now + TRIX_TURN_MS,
    trickPlays: [],
    trickHistory: [],
    trixTable: emptyTable(),
    placements: [],
    doubledCards: {},
    completedContract: null,
    lastPlay: null,
    winnerIndex: null,
    doublePending: [],
    passes: [0, 0, 0, 0],
    lastPassSeat: null,
  };
}

export function legalTrixCards(state, playerIndex = state.currentTurn) {
  const player = state.players[playerIndex];
  if (!player || !state.contract || state.status !== "playing") return [];
  if (state.contract === "trix") {
    return player.hand.filter((card) => {
      const lane = state.trixTable[card.suit] || [];
      if (lane.length === 0) return card.rank === 11;
      const minimum = Math.min(...lane);
      const maximum = Math.max(...lane);
      return card.rank === minimum - 1 || card.rank === maximum + 1;
    });
  }
  const leadSuit = state.trickPlays[0]?.card?.suit;
  if (!leadSuit) return player.hand;
  const matching = player.hand.filter((card) => card.suit === leadSuit);
  return matching.length ? matching : player.hand;
}

export function eligibleTrixDoubleCards(state, playerIndex) {
  if (state.status !== "doubling" || !state.doublePending.includes(playerIndex)) return [];
  const hand = state.players[playerIndex]?.hand || [];
  return hand.filter((card) =>
    (state.contract === "king_hearts" && card.suit === "HEARTS" && card.rank === 13) ||
    (state.contract === "queens" && card.rank === 12),
  ).filter((card) => !Object.hasOwn(state.doubledCards, cardKey(card)));
}

function autoPassToNextPlayable(source, fromPlayer, now, includeFromPlayer = false) {
  let current = includeFromPlayer && source.players[fromPlayer]?.hand.length > 0
    ? fromPlayer
    : nextActivePlayer(source.players, fromPlayer);
  const passes = [...source.passes];
  let lastPassSeat = source.lastPassSeat;
  const seen = new Set();
  while (current >= 0 && current <= 3 && !seen.has(current)) {
    seen.add(current);
    const probe = { ...source, currentTurn: current, passes, lastPassSeat };
    if (legalTrixCards(probe, current).length > 0) {
      return { ...source, currentTurn: current, passes, lastPassSeat, deadlineAt: now + TRIX_TURN_MS };
    }
    passes[current] += 1;
    lastPassSeat = current;
    current = nextActivePlayer(source.players, current);
  }
  return { ...source, currentTurn: current, passes, lastPassSeat, deadlineAt: now + TRIX_TURN_MS };
}

export function selectTrixContract(state, playerIndex, contract, now = Date.now()) {
  if (state.status !== "selecting") throw new Error("trix-not-selecting");
  if (playerIndex !== state.kingIndex || playerIndex !== state.currentTurn) throw new Error("not-king-turn");
  if (!TRIX_CONTRACTS.includes(contract) || state.usedContracts.includes(contract)) {
    throw new Error("trix-contract-already-used");
  }
  const pending = state.players.map((_player, seat) => seat)
    .filter((seat) => {
      const hand = state.players[seat].hand;
      return hand.some((card) =>
        (contract === "king_hearts" && card.suit === "HEARTS" && card.rank === 13) ||
        (contract === "queens" && card.rank === 12),
      );
    });
  const selected = {
    ...state,
    contract,
    status: pending.length ? "doubling" : "playing",
    currentTurn: state.kingIndex,
    trickPlays: [],
    trickHistory: [],
    trixTable: emptyTable(),
    placements: [],
    doubledCards: {},
    doublePending: pending,
    passes: [0, 0, 0, 0],
    lastPassSeat: null,
    completedContract: null,
    deadlineAt: now + TRIX_TURN_MS,
  };
  return selected.status === "playing" && contract === "trix"
    ? autoPassToNextPlayable(selected, state.kingIndex, now, true)
    : selected;
}

export function resolveTrixDouble(state, playerIndex, selectedCards, now = Date.now()) {
  if (state.status !== "doubling") throw new Error("trix-not-doubling");
  if (!state.doublePending.includes(playerIndex)) throw new Error("double-decision-not-pending");
  if (!Array.isArray(selectedCards) || new Set(selectedCards.map(cardKey)).size !== selectedCards.length) {
    throw new Error("duplicate-double-card");
  }
  const eligible = new Set(eligibleTrixDoubleCards(state, playerIndex).map(cardKey));
  if (selectedCards.some((card) => !isValidTrixCard(card) || !eligible.has(cardKey(card)))) {
    throw new Error("card-cannot-be-doubled");
  }
  const doubledCards = { ...state.doubledCards };
  for (const card of selectedCards) doubledCards[cardKey(card)] = playerIndex;
  const doublePending = state.doublePending.filter((seat) => seat !== playerIndex);
  const resolved = {
    ...state,
    doubledCards,
    doublePending,
    status: doublePending.length ? "doubling" : "playing",
    currentTurn: state.kingIndex,
    deadlineAt: doublePending.length ? state.deadlineAt : now + TRIX_TURN_MS,
  };
  return !doublePending.length && resolved.contract === "trix"
    ? autoPassToNextPlayable(resolved, resolved.kingIndex, now, true)
    : resolved;
}

export function expireTrixDoubling(state, now = Date.now()) {
  if (state.status !== "doubling") return state;
  const resumed = {
    ...state,
    status: "playing",
    doublePending: [],
    currentTurn: state.kingIndex,
    deadlineAt: now + TRIX_TURN_MS,
  };
  return resumed.contract === "trix"
    ? autoPassToNextPlayable(resumed, resumed.kingIndex, now, true)
    : resumed;
}

function scoreTrixTrick(state, plays) {
  const lead = plays[0].card.suit;
  const winner = plays.filter((play) => play.card.suit === lead)
    .reduce((best, play) => play.card.rank > best.card.rank ? play : best).playerIndex;
  const players = state.players.map((player) => ({ ...player }));
  players[winner].tricksWon += 1;
  let scoreDelta = 0;
  const bonusScores = {};
  if (state.contract === "tricks") {
    scoreDelta = -15;
    players[winner].score -= 15;
  } else {
    for (const played of plays) {
      const { card } = played;
      const penalty =
        state.contract === "king_hearts" && card.suit === "HEARTS" && card.rank === 13 ? -75 :
        state.contract === "queens" && card.rank === 12 ? -25 :
        state.contract === "diamonds" && card.suit === "DIAMONDS" ? -10 : 0;
      if (penalty === 0) continue;
      const doubler = state.doubledCards[cardKey(card)];
      const leadPlayer = plays[0].playerIndex;
      if (doubler !== undefined) {
        // If the doubler takes their own card after another player opens the suit,
        // that opening player gets the card's original value. Otherwise, a different
        // taker compensates the doubler as usual.
        const compensationPlayer = winner === doubler
          ? (leadPlayer === doubler ? undefined : leadPlayer)
          : doubler;
        if (compensationPlayer !== undefined) {
          const compensation = Math.abs(penalty);
          players[compensationPlayer].score += compensation;
          bonusScores[compensationPlayer] = (bonusScores[compensationPlayer] || 0) + compensation;
        }
      }
      const selfLedAndTaken = doubler !== undefined && doubler === winner && leadPlayer === doubler;
      const actualPenalty = doubler !== undefined && !selfLedAndTaken ? penalty * 2 : penalty;
      players[winner].score += actualPenalty;
      scoreDelta += actualPenalty;
    }
  }
  const trick = {
    number: state.trickHistory.length + 1,
    leadSuit: lead,
    plays,
    winnerIndex: winner,
    scoreDelta,
    bonusScores,
  };
  return { winner, state: { ...state, players, trickHistory: [...state.trickHistory, trick] } };
}

function isTrixContractComplete(state) {
  const playedCards = state.trickHistory.flatMap((trick) => trick.plays).map((play) => play.card);
  switch (state.contract) {
    case "king_hearts":
      return playedCards.some((card) => card.suit === "HEARTS" && card.rank === 13);
    case "queens":
      return playedCards.filter((card) => card.rank === 12).length >= 4;
    case "diamonds":
      return playedCards.filter((card) => card.suit === "DIAMONDS").length >= 13;
    case "tricks":
      return state.trickHistory.length >= 13;
    default:
      return false;
  }
}

export function playTrixCard(state, playerIndex, card, now = Date.now()) {
  if (state.status !== "playing") throw new Error("trix-not-playing");
  if (playerIndex !== state.currentTurn) throw new Error("not-your-turn");
  if (!isValidTrixCard(card)) throw new Error("invalid-card");
  if (!state.players[playerIndex].hand.some((item) => cardKey(item) === cardKey(card))) {
    throw new Error("card-not-in-hand");
  }
  if (!legalTrixCards(state, playerIndex).some((item) => cardKey(item) === cardKey(card))) {
    throw new Error("illegal-trix-card");
  }
  const players = state.players.map((player) => ({ ...player, hand: [...player.hand] }));
  players[playerIndex].hand = players[playerIndex].hand.filter((item) => cardKey(item) !== cardKey(card));
  const play = { playerIndex, card: { suit: card.suit, rank: card.rank } };
  const base = { ...state, players, lastPlay: play, deadlineAt: now + TRIX_TURN_MS };

  if (state.contract === "trix") {
    const trixTable = { ...state.trixTable, [card.suit]: [...(state.trixTable[card.suit] || []), card.rank] };
    let placements = [...state.placements];
    if (players[playerIndex].hand.length === 0 && !placements.includes(playerIndex)) {
      placements.push(playerIndex);
      players[playerIndex].finishPlace = placements.length;
      players[playerIndex].score += FINISH_POINTS[placements.length - 1];
    }
    const moved = {
      ...base,
      players,
      trixTable,
      placements,
      currentTurn: nextActivePlayer(players, playerIndex),
      deadlineAt: now + TRIX_TURN_MS,
    };
    if (placements.length === 4) {
      return {
        ...moved,
        status: "trick_reveal",
        currentTurn: playerIndex,
        trickPlays: [play],
        deadlineAt: now + TRIX_REVEAL_MS,
      };
    }
    return autoPassToNextPlayable(moved, playerIndex, now);
  }

  const plays = [...state.trickPlays, play];
  if (plays.length < 4) {
    return { ...base, trickPlays: plays, currentTurn: nextSeat(playerIndex), deadlineAt: now + TRIX_TURN_MS };
  }
  const scored = scoreTrixTrick(base, plays);
  return {
    ...scored.state,
    trickPlays: plays,
    currentTurn: scored.winner,
    status: "trick_reveal",
    deadlineAt: now + TRIX_REVEAL_MS,
  };
}

export function passTrixTurn(state, playerIndex, now = Date.now()) {
  if (state.status !== "playing" || state.contract !== "trix") throw new Error("trix-pass-not-allowed");
  if (playerIndex !== state.currentTurn) throw new Error("not-your-turn");
  if (legalTrixCards(state, playerIndex).length > 0) throw new Error("playable-card-available");
  const passes = [...state.passes];
  passes[playerIndex] += 1;
  return autoPassToNextPlayable(
    { ...state, passes, lastPassSeat: playerIndex },
    playerIndex,
    now,
  );
}

function finishTrixContract(state, now) {
  const completed = state.contract;
  if (!completed) return state;
  const usedContracts = [...new Set([...state.usedContracts, completed])];
  if (usedContracts.length < TRIX_CONTRACTS.length) {
    const hands = dealHands();
    return {
      ...state,
      players: state.players.map((player, index) => ({
        ...player, hand: hands[index], tricksWon: 0, finishPlace: null,
      })),
      contract: null,
      status: "selecting",
      usedContracts,
      currentTurn: state.kingIndex,
      trickPlays: [],
      trickHistory: [],
      trixTable: emptyTable(),
      placements: [],
      doubledCards: {},
      doublePending: [],
      passes: [0, 0, 0, 0],
      lastPassSeat: null,
      completedContract: completed,
      deadlineAt: now + TRIX_TURN_MS,
    };
  }
  if (state.kingdom >= 3) {
    const winnerIndex = state.players.reduce(
      (best, player, index, list) => player.score > list[best].score ? index : best,
      0,
    );
    return {
      ...state,
      contract: null,
      status: "game_over",
      usedContracts,
      completedContract: completed,
      winnerIndex,
      deadlineAt: 0,
    };
  }
  const kingdom = state.kingdom + 1;
  const hands = dealHands();
  const kingIndex = (state.firstKingIndex - kingdom + 4) % 4;
  return {
    ...state,
    players: state.players.map((player, index) => ({
      ...player, hand: hands[index], tricksWon: 0, finishPlace: null,
    })),
    kingdom,
    kingIndex,
    currentTurn: kingIndex,
    contract: null,
    usedContracts: [],
    status: "selecting",
    trickPlays: [],
    trickHistory: [],
    trixTable: emptyTable(),
    placements: [],
    doubledCards: {},
    doublePending: [],
    passes: [0, 0, 0, 0],
    lastPassSeat: null,
    completedContract: completed,
    deadlineAt: now + TRIX_TURN_MS,
  };
}

/**
 * Estimates the kingdom contract from the bot's own hand before it names.
 * Lower expected penalty is better. Trix is scored as an expected finish
 * reward (200/150/100/50), not as a penalty-free random default.
 */
export function chooseTrixBotContract(state, playerIndex = state.kingIndex) {
  const player = state.players[playerIndex];
  if (!player) return null;
  const hand = player.hand || [];
  const count = (predicate) => hand.filter(predicate).length;
  const high = (suit) => count((card) =>
    (!suit || card.suit === suit) && card.rank >= 11
  );
  const suitLengths = Object.fromEntries(["HEARTS", "SPADES", "DIAMONDS", "CLUBS"]
    .map((suit) => [suit, count((card) => card.suit === suit)]));
  const hearts = count((card) => card.suit === "HEARTS");
  const diamonds = hand.filter((card) => card.suit === "DIAMONDS");
  const queens = hand.filter((card) => card.rank === 12);
  const kingOfHearts = hand.some((card) => card.suit === "HEARTS" && card.rank === 13);
  const highCards = hand.reduce((sum, card) => sum + Math.max(0, card.rank - 10), 0);
  const controls = ["HEARTS", "SPADES", "DIAMONDS", "CLUBS"].reduce((sum, suit) =>
    sum + hand.filter((card) => card.suit === suit && card.rank >= 12).length * 1.7, 0);
  const longSuitRisk = Object.values(suitLengths).reduce((sum, length) => sum + Math.max(0, length - 3) * 1.8, 0);
  const shortSuitRelief = Object.values(suitLengths).reduce((sum, length) =>
    sum + (length === 0 ? 3 : length === 1 ? 1.8 : length === 2 ? 0.7 : 0), 0);
  const queenExposure = queens.reduce((sum, queen) => {
    const length = Math.max(1, suitLengths[queen.suit] || 0);
    return sum + 13 + Math.max(0, length - 2) * 2.4 - (length === 1 ? 3.5 : length === 2 ? 1.5 : 0);
  }, 0);
  const diamondExposure = diamonds.reduce((sum, card) =>
    sum + 2.1 + Math.max(0, card.rank - 7) * 0.42 +
      Math.max(0, (suitLengths.DIAMONDS || 0) - 3) * 0.9, 0);
  const heartKingExposure = kingOfHearts
    ? 48 + hearts * 1.4 + high("HEARTS") * 4.2
    : hearts * 0.35 + high("HEARTS") * 1.2;

  const jacks = count((card) => card.rank === 11);
  const nearJackCards = count((card) => card.rank === 10 || card.rank === 12);
  const adjacentPairs = hand.reduce((sum, card) =>
    sum + (hand.some((other) => other.suit === card.suit && Math.abs(other.rank - card.rank) === 1) ? 1 : 0),
  0) / 2;
  const trixPotential = jacks * 19 + nearJackCards * 3.8 + adjacentPairs * 2.8 +
    controls * 1.1 + shortSuitRelief * 0.45;
  const expectedTrixReward = Math.min(195, 55 + trixPotential * 1.35);

  const estimates = {
    king_hearts: heartKingExposure,
    queens: queenExposure + highCards * 0.35 - shortSuitRelief * 0.3,
    diamonds: diamondExposure - shortSuitRelief * 0.18,
    tricks: highCards * 2.15 + controls * 1.8 + longSuitRisk - shortSuitRelief * 0.2,
    trix: 125 - expectedTrixReward,
  };
  const available = TRIX_CONTRACTS.filter((contract) =>
    !(state.usedContracts || []).includes(contract)
  );
  return available.sort((a, b) => estimates[a] - estimates[b] ||
    TRIX_CONTRACTS.indexOf(a) - TRIX_CONTRACTS.indexOf(b))[0] || null;
}

export function chooseTrixBotCard(state, playerIndex = state.currentTurn) {
  const player = state.players[playerIndex];
  if (!player) return null;
  const legal = legalTrixCards(state, playerIndex);
  if (!legal.length) return null;

  if (state.contract === "trix") {
    const canPlayOnBoard = (card, board) => {
      const lane = board[card.suit] || [];
      if (lane.length === 0) return card.rank === 11;
      return card.rank === Math.min(...lane) - 1 || card.rank === Math.max(...lane) + 1;
    };
    return [...legal].sort((a, b) => {
      const score = (candidate) => {
        const nextHand = player.hand.filter((card) => cardKey(card) !== cardKey(candidate));
        const nextBoard = {
          ...state.trixTable,
          [candidate.suit]: [...(state.trixTable[candidate.suit] || []), candidate.rank],
        };
        const options = nextHand.filter((card) => canPlayOnBoard(card, nextBoard)).length;
        const sameSuit = nextHand.filter((card) => card.suit === candidate.suit).length;
        return (nextHand.length === 0 ? -10_000 : 0) - options * 35 - sameSuit * 2 -
          ((state.trixTable[candidate.suit] || []).length === 0 ? 1 : 0);
      };
      return score(a) - score(b) || a.rank - b.rank;
    })[0];
  }

  const observedTricks = [
    ...state.trickHistory.map((trick) => trick.plays),
    state.trickPlays,
  ];
  const alreadyPlayed = observedTricks.flatMap((plays) => plays.map((play) => play.card));
  const alreadyPlayedKeys = new Set(alreadyPlayed.map(cardKey));
  const heldKeys = new Set(player.hand.map(cardKey));
  const knownVoids = new Map();
  for (const plays of observedTricks) {
    const leadSuit = plays[0]?.card?.suit;
    if (!leadSuit) continue;
    for (const play of plays) {
      if (play.card.suit === leadSuit) continue;
      if (!knownVoids.has(play.playerIndex)) knownVoids.set(play.playerIndex, new Set());
      knownVoids.get(play.playerIndex).add(leadSuit);
    }
  }
  const penaltyValue = (card) => {
    const base =
      state.contract === "king_hearts" && card.suit === "HEARTS" && card.rank === 13 ? 75 :
      state.contract === "queens" && card.rank === 12 ? 25 :
      state.contract === "diamonds" && card.suit === "DIAMONDS" ? 10 : 0;
    return base * (Object.hasOwn(state.doubledCards, cardKey(card)) ? 2 : 1);
  };

  const score = (candidate) => {
    const plays = [...state.trickPlays, { playerIndex, card: candidate }];
    const leadSuit = plays[0]?.card?.suit ?? candidate.suit;
    const winner = plays.filter((play) => play.card.suit === leadSuit)
      .reduce((best, play) => play.card.rank > best.card.rank ? play : best);
    let risk = 0;
    if (winner.playerIndex === playerIndex) {
      const known = new Set([...alreadyPlayedKeys, ...heldKeys, cardKey(candidate)]);
      let unknownSuit = 0;
      let higherUnknown = 0;
      for (let rank = 2; rank <= 14; rank += 1) {
        const key = cardKey({ suit: leadSuit, rank });
        if (!known.has(key)) {
          unknownSuit += 1;
          if (rank > winner.card.rank) higherUnknown += 1;
        }
      }
      const futureSeats = Array.from(
        { length: Math.max(0, 3 - state.trickPlays.length) },
        (_value, offset) => (playerIndex + offset + 1) % 4,
      ).filter((seat) => !knownVoids.get(seat)?.has(leadSuit));
      const futurePlayers = futureSeats.length;
      if (futurePlayers === 0 || higherUnknown === 0) {
        risk = 1;
      } else if (unknownSuit > 0) {
        const chanceSomeoneBeats = Math.min(0.92, (higherUnknown / unknownSuit) * futurePlayers);
        risk = Math.pow(1 - chanceSomeoneBeats, futurePlayers);
      }
    }
    const trickPenalty = state.contract === "tricks"
      ? 15
      : plays.reduce((sum, play) => sum + penaltyValue(play.card), 0);
    const ownPenalty = penaltyValue(candidate);
    return risk * trickPenalty - ownPenalty * (1 - risk) * 0.48 + candidate.rank * 0.22 +
      (state.trickPlays.length === 0 && candidate.rank >= 12 ? 1.5 : 0);
  };
  return [...legal].sort((a, b) => score(a) - score(b) ||
    a.rank - b.rank || a.suit.localeCompare(b.suit))[0];
}

function penaltyPriority(contract, card) {
  if (contract === "king_hearts" && card.suit === "HEARTS" && card.rank === 13) return 1;
  if (contract === "queens" && card.rank === 12) return 1;
  if (contract === "diamonds" && card.suit === "DIAMONDS") return 1;
  return 0;
}

export function applyTrixTimeout(state, now = Date.now()) {
  if (state.status === "game_over" || state.deadlineAt === 0 || now < state.deadlineAt) return state;
  if (state.status === "trick_reveal") {
    if (state.contract === "trix" && state.placements.length === 4) {
      return finishTrixContract(state, now);
    }
    if (isTrixContractComplete(state)) return finishTrixContract(state, now);
    return { ...state, status: "playing", trickPlays: [], deadlineAt: now + TRIX_TURN_MS };
  }
  if (state.status === "selecting") {
    const contract = chooseTrixBotContract(state, state.kingIndex);
    return contract ? selectTrixContract(state, state.kingIndex, contract, now) : state;
  }
  if (state.status === "doubling") return expireTrixDoubling(state, now);
  const legal = legalTrixCards(state);
  if (state.contract === "trix" && legal.length === 0) return passTrixTurn(state, state.currentTurn, now);
  if (!legal.length) return state;
  const chosen = chooseTrixBotCard(state, state.currentTurn);
  return chosen ? playTrixCard(state, state.currentTurn, chosen, now) : state;
}

/** Android Compose consumes table lanes using lower-case suit names. */
export function serializeTrixTable(table) {
  return Object.fromEntries(
    Object.entries(table || {}).map(([suit, ranks]) => [suit.toLowerCase(), [...ranks]]),
  );
}
