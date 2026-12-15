export const CHESS_TURN_TIMEOUT_MS = 25_000;
export const START_CHESS_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

const FILES = "abcdefgh";
const PROMOTIONS = ["q", "r", "b", "n"];
const KNIGHT_STEPS = [-33, -31, -18, -14, 14, 18, 31, 33];
const BISHOP_STEPS = [-17, -15, 15, 17];
const ROOK_STEPS = [-16, -1, 1, 16];
const KING_STEPS = [...BISHOP_STEPS, ...ROOK_STEPS];
const PIECE_VALUES = { p: 100, n: 320, b: 330, r: 500, q: 900, k: 20_000 };
const onBoard = (square) => square >= 0 && square < 128 && (square & 0x88) === 0;
const pieceSide = (piece) => {
  if (!piece || piece === ".") return 0;
  return piece === piece.toUpperCase() ? 1 : -1;
};
const squareName = (square) => FILES[square & 7] + (8 - (square >> 4));
const squareIndex = (name) => {
  if (typeof name !== "string" || !/^[a-h][1-8]$/.test(name)) return -1;
  return ((8 - Number(name[1])) << 4) + FILES.indexOf(name[0]);
};

export function parseChessFen(fen = START_CHESS_FEN) {
  if (typeof fen !== "string" || fen.length > 120) throw new Error("invalid-chess-position");
  const fields = fen.trim().split(/\s+/);
  if (fields.length !== 6) throw new Error("invalid-chess-position");
  const ranks = fields[0].split("/");
  if (ranks.length !== 8 || !/^[wb]$/.test(fields[1])) throw new Error("invalid-chess-position");
  if (fields[2] !== "-" && (!/^[KQkq]+$/.test(fields[2]) || new Set(fields[2]).size !== fields[2].length)) {
    throw new Error("invalid-chess-position");
  }
  if (fields[3] !== "-" && !/^[a-h][36]$/.test(fields[3])) throw new Error("invalid-chess-position");
  const halfmove = Number(fields[4]);
  const fullmove = Number(fields[5]);
  if (!Number.isSafeInteger(halfmove) || halfmove < 0 || !Number.isSafeInteger(fullmove) || fullmove < 1) {
    throw new Error("invalid-chess-position");
  }

  const board = Array(128).fill(".");
  ranks.forEach((rank, row) => {
    let file = 0;
    for (const token of rank) {
      if (/^[1-8]$/.test(token)) {
        file += Number(token);
      } else {
        if (!/^[prnbqkPRNBQK]$/.test(token) || file >= 8) throw new Error("invalid-chess-position");
        board[(row << 4) + file] = token;
        file += 1;
      }
    }
    if (file !== 8) throw new Error("invalid-chess-position");
  });
  const playable = [];
  for (let square = 0; square < 128; square += 1) if (onBoard(square)) playable.push(board[square]);
  if (playable.filter((piece) => piece === "K").length !== 1 ||
      playable.filter((piece) => piece === "k").length !== 1) {
    throw new Error("invalid-chess-position");
  }
  return {
    board,
    turn: fields[1] === "w" ? 1 : -1,
    castling: fields[2] === "-" ? "" : fields[2],
    enPassant: fields[3] === "-" ? -1 : squareIndex(fields[3]),
    halfmove,
    fullmove,
  };
}

export function chessFen(state) {
  const ranks = [];
  for (let row = 0; row < 8; row += 1) {
    let rank = "";
    let empty = 0;
    for (let file = 0; file < 8; file += 1) {
      const piece = state.board[(row << 4) + file];
      if (piece === ".") {
        empty += 1;
      } else {
        if (empty) rank += String(empty);
        empty = 0;
        rank += piece;
      }
    }
    if (empty) rank += String(empty);
    ranks.push(rank);
  }
  return [
    ranks.join("/"),
    state.turn === 1 ? "w" : "b",
    state.castling || "-",
    state.enPassant >= 0 ? squareName(state.enPassant) : "-",
    String(state.halfmove),
    String(state.fullmove),
  ].join(" ");
}

export function chessBoardArray(stateOrFen) {
  const state = typeof stateOrFen === "string" ? parseChessFen(stateOrFen) : stateOrFen;
  const board = [];
  for (let row = 0; row < 8; row += 1) {
    for (let file = 0; file < 8; file += 1) board.push(state.board[(row << 4) + file]);
  }
  return board;
}

function isAttacked(state, target, by) {
  const board = state.board;
  for (let from = 0; from < 128; from += 1) {
    if (!onBoard(from) || pieceSide(board[from]) !== by) continue;
    const piece = board[from].toLowerCase();
    if (piece === "p") {
      const forward = -16 * by;
      if (target === from + forward - 1 || target === from + forward + 1) return true;
      continue;
    }
    const directions = piece === "n" ? KNIGHT_STEPS :
      piece === "b" ? BISHOP_STEPS :
        piece === "r" ? ROOK_STEPS : piece === "q" ? KING_STEPS : KING_STEPS;
    for (const step of directions) {
      for (let to = from + step; onBoard(to); to += step) {
        if (to === target) return true;
        if (board[to] !== "." || piece === "n" || piece === "k") break;
      }
    }
  }
  return false;
}

function kingInCheck(state, color = state.turn) {
  const king = state.board.indexOf(color === 1 ? "K" : "k");
  return king < 0 || isAttacked(state, king, -color);
}

function applyUnchecked(state, move) {
  const board = state.board.slice();
  const [from, to, promotion = "", flag = ""] = move;
  const piece = board[from];
  const captured = board[to];
  let castling = state.castling;
  board[from] = ".";
  if (flag === "ep") board[to + 16 * state.turn] = ".";
  if (flag === "castle") {
    const rookFrom = to > from ? from + 3 : from - 4;
    const rookTo = to > from ? from + 1 : from - 1;
    board[rookTo] = board[rookFrom];
    board[rookFrom] = ".";
  }
  board[to] = promotion ? (state.turn === 1 ? promotion.toUpperCase() : promotion) : piece;

  if (piece === "K") castling = castling.replace(/[KQ]/g, "");
  if (piece === "k") castling = castling.replace(/[kq]/g, "");
  const rookRights = { 119: "K", 112: "Q", 7: "k", 0: "q" };
  if (piece.toLowerCase() === "r" && rookRights[from]) castling = castling.replace(rookRights[from], "");
  if (captured.toLowerCase() === "r" && rookRights[to]) castling = castling.replace(rookRights[to], "");
  const enPassant = piece.toLowerCase() === "p" && Math.abs(to - from) === 32
    ? (to + from) / 2 : -1;
  const halfmove = piece.toLowerCase() === "p" || captured !== "." || flag === "ep"
    ? 0 : state.halfmove + 1;
  return {
    board,
    turn: -state.turn,
    castling,
    enPassant,
    halfmove,
    fullmove: state.fullmove + (state.turn === -1 ? 1 : 0),
  };
}

function pseudoLegalMoves(state) {
  const board = state.board;
  const out = [];
  const add = (from, to, flag = "") => {
    if (!onBoard(to) || pieceSide(board[to]) === state.turn || board[to].toLowerCase() === "k") return;
    if (board[from].toLowerCase() === "p" && (to >> 4 === 0 || to >> 4 === 7)) {
      for (const promotion of PROMOTIONS) out.push([from, to, promotion, flag]);
    } else {
      out.push([from, to, "", flag]);
    }
  };

  for (let from = 0; from < 128; from += 1) {
    if (!onBoard(from) || pieceSide(board[from]) !== state.turn) continue;
    const piece = board[from].toLowerCase();
    if (piece === "p") {
      const step = -16 * state.turn;
      const forward = from + step;
      if (onBoard(forward) && board[forward] === ".") {
        add(from, forward);
        const homeRank = state.turn === 1 ? 6 : 1;
        const twice = forward + step;
        if ((from >> 4) === homeRank && board[twice] === ".") add(from, twice);
      }
      for (const delta of [-1, 1]) {
        const to = forward + delta;
        if (!onBoard(to)) continue;
        if (pieceSide(board[to]) === -state.turn) add(from, to);
        else if (to === state.enPassant && board[to] === "." &&
          board[to + 16 * state.turn] === (state.turn === 1 ? "p" : "P")) add(from, to, "ep");
      }
      continue;
    }

    const directions = piece === "n" ? KNIGHT_STEPS :
      piece === "b" ? BISHOP_STEPS :
        piece === "r" ? ROOK_STEPS : piece === "q" ? KING_STEPS : KING_STEPS;
    for (const step of directions) {
      for (let to = from + step; onBoard(to); to += step) {
        if (pieceSide(board[to]) === state.turn) break;
        add(from, to);
        if (board[to] !== "." || piece === "n" || piece === "k") break;
      }
    }
    if (piece === "k") {
      const home = state.turn === 1 ? 116 : 4;
      if (from === home && !kingInCheck(state)) {
        const rook = state.turn === 1 ? "R" : "r";
        const bits = state.turn === 1 ? ["K", "Q"] : ["k", "q"];
        if (state.castling.includes(bits[0]) && board[from + 3] === rook &&
          board[from + 1] === "." && board[from + 2] === "." &&
          !isAttacked(state, from + 1, -state.turn) && !isAttacked(state, from + 2, -state.turn)) {
          add(from, from + 2, "castle");
        }
        if (state.castling.includes(bits[1]) && board[from - 4] === rook &&
          board[from - 1] === "." && board[from - 2] === "." && board[from - 3] === "." &&
          !isAttacked(state, from - 1, -state.turn) && !isAttacked(state, from - 2, -state.turn)) {
          add(from, from - 2, "castle");
        }
      }
    }
  }
  return out;
}

export function legalChessMoves(stateOrFen) {
  const state = typeof stateOrFen === "string" ? parseChessFen(stateOrFen) : stateOrFen;
  return pseudoLegalMoves(state).filter((move) => !kingInCheck(applyUnchecked(state, move), state.turn));
}

export function chessPositionKey(state) {
  let board = "";
  for (let row = 0; row < 8; row += 1) {
    for (let file = 0; file < 8; file += 1) board += state.board[(row << 4) + file];
  }
  const hasLegalEnPassant = legalChessMoves(state).some((move) => move[3] === "ep");
  return board + ":" + state.turn + ":" + state.castling + ":" + (hasLegalEnPassant ? state.enPassant : -1);
}

function insufficientMaterial(state) {
  const material = [];
  for (let square = 0; square < 128; square += 1) {
    if (!onBoard(square)) continue;
    const piece = state.board[square].toLowerCase();
    if (piece !== "." && piece !== "k") material.push({ piece, color: ((square >> 4) + (square & 7)) % 2 });
  }
  if (!material.length) return true;
  if (material.length === 1 && ["b", "n"].includes(material[0].piece)) return true;
  return material.every((item) => item.piece === "b") &&
    new Set(material.map((item) => item.color)).size === 1;
}

export function chessStatus(stateOrFen, history = []) {
  const state = typeof stateOrFen === "string" ? parseChessFen(stateOrFen) : stateOrFen;
  const moves = legalChessMoves(state);
  const check = kingInCheck(state);
  if (!moves.length) {
    return check
      ? { done: true, winnerMark: state.turn === 1 ? "O" : "X", reason: "checkmate", check }
      : { done: true, winnerMark: null, reason: "stalemate", check: false };
  }
  if (insufficientMaterial(state)) return { done: true, winnerMark: null, reason: "insufficient-material", check };
  const key = chessPositionKey(state);
  const repetitions = history.filter((entry) => entry === key).length;
  if (state.halfmove >= 150) return { done: true, winnerMark: null, reason: "seventy-five-move-rule", check };
  if (repetitions >= 5) return { done: true, winnerMark: null, reason: "fivefold-repetition", check };
  return {
    done: false,
    winnerMark: null,
    reason: null,
    check,
    claimableDrawReason: state.halfmove >= 100
      ? "fifty-move-rule"
      : repetitions >= 3 ? "threefold-repetition" : null,
  };
}

export function applyLegalChessMove(fen, moveInput) {
  const state = parseChessFen(fen);
  if (!moveInput || typeof moveInput.from !== "string" || typeof moveInput.to !== "string") {
    throw new Error("invalid-chess-move");
  }
  const from = squareIndex(moveInput.from);
  const to = squareIndex(moveInput.to);
  const promotion = typeof moveInput.promotion === "string" ? moveInput.promotion.toLowerCase() : "";
  if (from < 0 || to < 0 || (promotion && !PROMOTIONS.includes(promotion))) {
    throw new Error("invalid-chess-move");
  }
  const accepted = legalChessMoves(state).find((move) =>
    move[0] === from && move[1] === to && move[2] === promotion
  );
  if (!accepted) throw new Error("illegal-chess-move");
  const next = applyUnchecked(state, accepted);
  return {
    fen: chessFen(next),
    board: chessBoardArray(next),
    currentMark: next.turn === 1 ? "X" : "O",
    move: {
      from: squareName(accepted[0]),
      to: squareName(accepted[1]),
      promotion: accepted[2] || null,
    },
  };
}

const COMPUTER_MATE_SCORE = 1_000_000;

function evaluateComputerPosition(state) {
  let score = 0;
  for (let square = 0; square < 128; square += 1) {
    if (!onBoard(square)) continue;
    const piece = state.board[square];
    if (piece === ".") continue;
    const side = pieceSide(piece);
    const type = piece.toLowerCase();
    const row = square >> 4;
    const file = square & 7;
    const centerDistance = Math.abs(3.5 - row) + Math.abs(3.5 - file);
    let positional = 0;
    if (type === "n" || type === "b") positional += Math.round((7 - centerDistance) * (type === "n" ? 7 : 4));
    if (type === "p") positional += (side === 1 ? 6 - row : row - 1) * 5;
    if (type === "r" && (row === 0 || row === 7)) positional += 4;
    score += side * ((PIECE_VALUES[type] || 0) + positional);
  }
  if (kingInCheck(state)) score += state.turn === 1 ? -24 : 24;
  return score;
}

function orderComputerMoves(state, moves) {
  return moves.map((move) => {
    const captured = state.board[move[1]] !== "." ? state.board[move[1]]
      : move[3] === "ep" ? "p" : ".";
    const value = (PIECE_VALUES[captured.toLowerCase()] || 0) * 10 +
      (move[2] ? PIECE_VALUES[move[2]] : 0);
    return { move, value };
  }).sort((a, b) => b.value - a.value).map((item) => item.move);
}

function searchComputerPosition(state, depth, alpha, beta, history) {
  const key = chessPositionKey(state);
  const repetitions = history.reduce((count, item) => count + (item === key ? 1 : 0), 0);
  if (state.halfmove >= 150 || repetitions >= 5 || insufficientMaterial(state)) return 0;

  const moves = legalChessMoves(state);
  if (!moves.length) {
    if (!kingInCheck(state)) return 0;
    return state.turn === 1 ? -COMPUTER_MATE_SCORE - depth : COMPUTER_MATE_SCORE + depth;
  }
  if (depth <= 0) return evaluateComputerPosition(state);

  const ordered = orderComputerMoves(state, moves);
  if (state.turn === 1) {
    let best = -Infinity;
    for (const move of ordered) {
      const next = applyUnchecked(state, move);
      const nextHistory = history.concat(chessPositionKey(next));
      best = Math.max(best, searchComputerPosition(next, depth - 1, alpha, beta, nextHistory));
      alpha = Math.max(alpha, best);
      if (beta <= alpha) break;
    }
    return best;
  }

  let best = Infinity;
  for (const move of ordered) {
    const next = applyUnchecked(state, move);
    const nextHistory = history.concat(chessPositionKey(next));
    best = Math.min(best, searchComputerPosition(next, depth - 1, alpha, beta, nextHistory));
    beta = Math.min(beta, best);
    if (beta <= alpha) break;
  }
  return best;
}

/**
 * Medium-strength computer: a three-ply material/position search with alpha-beta
 * pruning. The same deterministic rules are used for online timeout moves.
 */
export function chooseChessComputerMove(fen, history = []) {
  const state = parseChessFen(fen);
  const moves = orderComputerMoves(state, legalChessMoves(state));
  if (!moves.length) return null;
  const lineHistory = history.length ? history : [chessPositionKey(state)];
  let bestScore = state.turn === 1 ? -Infinity : Infinity;
  let best = [];

  for (const move of moves) {
    const next = applyUnchecked(state, move);
    const score = searchComputerPosition(
      next,
      2,
      -Infinity,
      Infinity,
      lineHistory.concat(chessPositionKey(next)),
    );
    const improves = state.turn === 1 ? score > bestScore : score < bestScore;
    if (improves) {
      bestScore = score;
      best = [move];
    } else if (score === bestScore) {
      best.push(move);
    }
  }

  const move = best[Math.floor(Math.random() * best.length)];
  return applyLegalChessMove(fen, {
    from: squareName(move[0]),
    to: squareName(move[1]),
    promotion: move[2] || undefined,
  });
}
