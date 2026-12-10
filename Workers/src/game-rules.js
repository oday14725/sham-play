export const BOARD_SIZE = 15;
export const WIN_LENGTH = 5;

export function hasFive(board, index, mark) {
  if (!Array.isArray(board) || board.length !== BOARD_SIZE * BOARD_SIZE) return false;
  if (!Number.isInteger(index) || index < 0 || index >= board.length) return false;
  if (mark !== "X" && mark !== "O") return false;
  const row = Math.floor(index / BOARD_SIZE);
  const col = index % BOARD_SIZE;
  const directions = [[0, 1], [1, 0], [1, 1], [1, -1]];
  for (const [dr, dc] of directions) {
    let count = 1;
    for (const sign of [-1, 1]) {
      let r = row + dr * sign;
      let c = col + dc * sign;
      while (r >= 0 && r < BOARD_SIZE && c >= 0 && c < BOARD_SIZE && board[r * BOARD_SIZE + c] === mark) {
        count += 1;
        r += dr * sign;
        c += dc * sign;
      }
    }
    if (count >= WIN_LENGTH) return true;
  }
  return false;
}

export function isBoardFull(board) {
  return Array.isArray(board) && board.length === BOARD_SIZE * BOARD_SIZE && board.every(Boolean);
}
