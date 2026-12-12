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
    .filter((move) => move[0] === 16 && move[1] === 8)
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
