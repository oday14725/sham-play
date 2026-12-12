import test from "node:test";
import assert from "node:assert/strict";
import {
  START_CHESS_FEN,
  applyLegalChessMove,
  chessFen,
  chessPositionKey,
  chessStatus,
  legalChessMoves,
  parseChessFen,
} from "../src/chess-rules.js";

function play(fen, uci) {
  return applyLegalChessMove(fen, {
    from: uci.slice(0, 2),
    to: uci.slice(2, 4),
    promotion: uci[4],
  });
}

test("starting position has the expected 20 legal moves", () => {
  const state = parseChessFen(START_CHESS_FEN);
  assert.equal(legalChessMoves(state).length, 20);
  assert.equal(chessFen(state), START_CHESS_FEN);
});

test("normal pawn moves update FEN, turn, en-passant square, and counters", () => {
  const after = play(START_CHESS_FEN, "e2e4");
  assert.equal(after.fen, "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1");
  assert.equal(after.currentMark, "O");
});

test("the server rejects illegal moves", () => {
  assert.throws(() => play(START_CHESS_FEN, "e2e5"), /illegal-chess-move/);
});

test("castling is legal only when rights and clear squares allow it", () => {
  const fen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1";
  const castles = legalChessMoves(parseChessFen(fen))
    .filter((move) => move[0] === 116 && (move[1] === 118 || move[1] === 114));
  assert.equal(castles.length, 2);
  assert.ok(play(fen, "e1g1").fen.startsWith("r3k2r/8/8/8/8/8/8/R4RK1 b kq -"));
});

test("en passant is generated only for the immediately available capture", () => {
  let fen = START_CHESS_FEN;
  for (const move of ["e2e4", "a7a6", "e4e5", "d7d5"]) fen = play(fen, move).fen;
  const enPassant = legalChessMoves(parseChessFen(fen)).some((move) => move[0] === 52 && move[1] === 35 && move[3] === "ep");
  assert.equal(enPassant, true);
  assert.ok(play(fen, "e5d6").fen.includes(" b KQkq - 0 3"));
});

test("promotion offers all four legal pieces", () => {
  const fen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1";
  const promotions = legalChessMoves(parseChessFen(fen))
    .filter((move) => move[0] === 16 && move[1] === 0)
    .map((move) => move[2])
    .sort();
  assert.deepEqual(promotions, ["b", "n", "q", "r"]);
  assert.ok(play(fen, "a7a8q").fen.startsWith("Q3k3/"));
});

test("checkmate and stalemate are distinguished", () => {
  let mate = START_CHESS_FEN;
  for (const move of ["f2f3", "e7e5", "g2g4", "d8h4"]) mate = play(mate, move).fen;
  assert.deepEqual(
    { done: chessStatus(mate).done, winnerMark: chessStatus(mate).winnerMark, reason: chessStatus(mate).reason },
    { done: true, winnerMark: "O", reason: "checkmate" },
  );

  const stale = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1";
  assert.equal(chessStatus(stale).reason, "stalemate");
});

test("repetition keys remain stable when a player repeats a knight cycle", () => {
  let fen = START_CHESS_FEN;
  const history = [chessPositionKey(parseChessFen(fen))];
  for (const move of ["g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8"]) {
    fen = play(fen, move).fen;
    history.push(chessPositionKey(parseChessFen(fen)));
  }
  const status = chessStatus(fen, history);
  assert.equal(status.done, false);
  assert.equal(status.claimableDrawReason, "threefold-repetition");
});

test("50-move rule is claimable but 75-move rule is automatic", () => {
  const claimable = chessStatus("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 100 51");
  assert.equal(claimable.done, false);
  assert.equal(claimable.claimableDrawReason, "fifty-move-rule");

  const automatic = chessStatus("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 150 76");
  assert.equal(automatic.done, true);
  assert.equal(automatic.reason, "seventy-five-move-rule");
});

test("fivefold repetition is automatic", () => {
  let fen = START_CHESS_FEN;
  const history = [chessPositionKey(parseChessFen(fen))];
  for (const move of [
    "g1f3", "g8f6", "f3g1", "f6g8",
    "g1f3", "g8f6", "f3g1", "f6g8",
    "g1f3", "g8f6", "f3g1", "f6g8",
    "g1f3", "g8f6", "f3g1", "f6g8",
  ]) {
    fen = play(fen, move).fen;
    history.push(chessPositionKey(parseChessFen(fen)));
  }
  assert.equal(chessStatus(fen, history).reason, "fivefold-repetition");
});

function uciSquare(square) {
  return "abcdefgh"[square & 7] + String(8 - (square >> 4));
}

function perft(fen, depth) {
  if (depth === 0) return 1;
  const state = parseChessFen(fen);
  return legalChessMoves(state).reduce((total, move) => {
    const next = applyLegalChessMove(fen, {
      from: uciSquare(move[0]),
      to: uciSquare(move[1]),
      promotion: move[2] || undefined,
    });
    return total + perft(next.fen, depth - 1);
  }, 0);
}

test("back-rank pieces have legal moves on open files", () => {
  const fen = "4k3/8/8/8/3Q4/8/8/1N2KB2 w - - 0 1";
  const moves = legalChessMoves(parseChessFen(fen));
  const hasMove = (from, to) => moves.some((move) =>
    uciSquare(move[0]) === from && uciSquare(move[1]) === to
  );
  assert.equal(hasMove("b1", "c3"), true, "knight must move");
  assert.equal(hasMove("f1", "e2"), true, "bishop must move");
  assert.equal(hasMove("d4", "d5"), true, "queen must move");

  const rookKingFen = "4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1";
  const rookKingMoves = legalChessMoves(parseChessFen(rookKingFen));
  assert.equal(rookKingMoves.some((move) => uciSquare(move[0]) === "a1" && uciSquare(move[1]) === "a2"), true);
  assert.equal(rookKingMoves.some((move) => uciSquare(move[0]) === "e1" && uciSquare(move[1]) === "d1"), true);
  assert.equal(rookKingMoves.some((move) => uciSquare(move[0]) === "e1" && uciSquare(move[1]) === "g1"), true);
});

test("starting position perft through depth three matches the canonical counts", () => {
  assert.equal(perft(START_CHESS_FEN, 1), 20);
  assert.equal(perft(START_CHESS_FEN, 2), 400);
  assert.equal(perft(START_CHESS_FEN, 3), 8902);
});


// Worker legal-move squares use 0x88 indices; API board snapshots are flat 0..63.
function boardIndex(square) {
  return ((8 - Number(square[1])) << 4) + "abcdefgh".indexOf(square[0]);
}

function boardArrayIndex(square) {
  return (8 - Number(square[1])) * 8 + "abcdefgh".indexOf(square[0]);
}

test("server generates and applies captures for every piece type", () => {
  const cases = [
    ["4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5", "P"],
    ["4k3/8/3p4/8/2N5/8/8/4K3 w - - 0 1", "c4d6", "N"],
    ["4k3/8/5p2/8/3B4/8/8/4K3 w - - 0 1", "d4f6", "B"],
    ["4k3/8/4p3/8/4R3/8/8/4K3 w - - 0 1", "e4e6", "R"],
    ["4k3/8/8/4p3/3Q4/8/8/4K3 w - - 0 1", "d4e5", "Q"],
    ["8/8/8/8/4Kp2/8/8/4k3 w - - 0 1", "e4f4", "K"],
  ];

  for (const [fen, uci, movingPiece] of cases) {
    const before = parseChessFen(fen);
    const fromSquare = uci.slice(0, 2);
    const toSquare = uci.slice(2, 4);
    const from = boardIndex(fromSquare);
    const to = boardIndex(toSquare);
    assert.ok(
      legalChessMoves(before).some((move) => move[0] === from && move[1] === to),
      `expected legal capture ${uci}`,
    );
    const after = play(fen, uci);
    assert.equal(after.board[boardArrayIndex(toSquare)], movingPiece, `moving piece must occupy ${toSquare}`);
    assert.equal(after.board[boardArrayIndex(fromSquare)], ".", `source square must be empty after ${uci}`);
  }
});

test("a pawn and a knight remain movable on later turns", () => {
  let fen = START_CHESS_FEN;
  fen = play(fen, "e2e4").fen;
  fen = play(fen, "a7a6").fen;
  assert.ok(legalChessMoves(parseChessFen(fen)).some((move) =>
    move[0] === boardIndex("e4") && move[1] === boardIndex("e5")
  ));
  fen = play(fen, "e4e5").fen;
  fen = play(fen, "g8f6").fen;
  fen = play(fen, "g1f3").fen;
  fen = play(fen, "b7b6").fen;
  assert.ok(legalChessMoves(parseChessFen(fen)).some((move) =>
    move[0] === boardIndex("f3") && move[1] === boardIndex("g5")
  ));
});

test("server matches canonical Kiwipete tactical move counts", () => {
  const fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1";
  assert.equal(perft(fen, 1), 48);
  assert.equal(perft(fen, 2), 2039);
  assert.equal(perft(fen, 3), 97862);
});
