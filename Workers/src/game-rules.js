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

/**
 * Selects a deliberately weak, legal Gomoku move for timeout/away takeover.
 * The bot mostly plays randomly and occasionally chooses a nearby empty cell.
 */
export function chooseEasyMove(board, random = Math.random) {
  if (!Array.isArray(board) || board.length !== BOARD_SIZE * BOARD_SIZE) return -1;
  const available = [];
  const occupied = [];
  for (let i = 0; i < board.length; i += 1) {
    if (board[i]) occupied.push(i);
    else available.push(i);
  }
  if (!available.length) return -1;
  if (!occupied.length) return Math.floor(BOARD_SIZE / 2) * BOARD_SIZE + Math.floor(BOARD_SIZE / 2);

  if (random() < 0.45) {
    for (let attempt = 0; attempt < 30; attempt += 1) {
      const base = occupied[Math.floor(random() * occupied.length)];
      const row = Math.floor(base / BOARD_SIZE) + (Math.floor(random() * 5) - 2);
      const col = base % BOARD_SIZE + (Math.floor(random() * 5) - 2);
      if (row >= 0 && row < BOARD_SIZE && col >= 0 && col < BOARD_SIZE) {
        const candidate = row * BOARD_SIZE + col;
        if (!board[candidate]) return candidate;
      }
    }
  }
  return available[Math.floor(random() * available.length)];
}
