import test from "node:test";
import assert from "node:assert/strict";
import { chooseEasyMove, hasFive, isBoardFull } from "../src/game-rules.js";

function board() { return Array(225).fill(""); }

test("detects five horizontal marks", () => {
  const b = board();
  for (let c = 4; c < 9; c += 1) b[7 * 15 + c] = "X";
  assert.equal(hasFive(b, 7 * 15 + 6, "X"), true);
});

test("detects five vertical marks", () => {
  const b = board();
  for (let r = 3; r < 8; r += 1) b[r * 15 + 10] = "O";
  assert.equal(hasFive(b, 6 * 15 + 10, "O"), true);
});

test("detects five diagonal marks", () => {
  const b = board();
  for (let i = 0; i < 5; i += 1) b[(2 + i) * 15 + 2 + i] = "X";
  assert.equal(hasFive(b, 4 * 15 + 4, "X"), true);
});

test("does not report a win for four marks", () => {
  const b = board();
  for (let c = 3; c < 7; c += 1) b[5 * 15 + c] = "X";
  assert.equal(hasFive(b, 5 * 15 + 5, "X"), false);
});

test("detects a full board", () => {
  assert.equal(isBoardFull(Array(225).fill("X")), true);
  assert.equal(isBoardFull(board()), false);
});

test("easy computer chooses the center on an empty board", () => {
  assert.equal(chooseEasyMove(board(), () => 0.99), 7 * 15 + 7);
});

test("easy computer always chooses a legal empty cell", () => {
  const b = board();
  b[112] = "X";
  b[113] = "O";
  const index = chooseEasyMove(b, () => 0.99);
  assert.ok(Number.isInteger(index));
  assert.ok(index >= 0 && index < b.length);
  assert.equal(b[index], "");
});

test("easy computer reports no move on a full board", () => {
  assert.equal(chooseEasyMove(Array(225).fill("X")), -1);
});
