package com.example.xopvp.ui.games.chess

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.domain.games.ChessMove

/**
 * Converts a displayed board cell to the engine's fixed a8..h1 indexing.
 * Keeping orientation conversion here prevents taps and rendered pieces from
 * using two different coordinate systems.
 */
internal fun chessBoardIndexForDisplay(row: Int, file: Int, flipBoard: Boolean = false): Int {
    require(row in 0..7 && file in 0..7)
    val displayIndex = row * 8 + file
    return if (flipBoard) 63 - displayIndex else displayIndex
}

private val LightSquare = Color(0xFFE9EDDA)
private val DarkSquare = Color(0xFF78936A)
private val WhitePiece = Color(0xFFFFFDF5)
private val BlackPiece = Color(0xFF182238)
private val PieceGlyphs = mapOf(
    'K' to "♔", 'Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘", 'P' to "♙",
    'k' to "♚", 'q' to "♛", 'r' to "♜", 'b' to "♝", 'n' to "♞", 'p' to "♟",
)

@Composable
fun ChessBoardView(
    board: List<Char>,
    selectedSquare: Int?,
    legalMoves: List<ChessMove>,
    lastMove: ChessMove?,
    enabled: Boolean,
    english: Boolean,
    flipBoard: Boolean = false,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnSquareTap = rememberUpdatedState(onSquareTap)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .border(2.dp, Color(0xFF33435E), RoundedCornerShape(12.dp))
                .background(DarkSquare)
                .padding(2.dp)
                .pointerInput(enabled, flipBoard) {
                    val boardSize = size
                    detectTapGestures { offset ->
                        if (!enabled || boardSize.width <= 0 || boardSize.height <= 0) {
                            return@detectTapGestures
                        }
                        val row = (offset.y / boardSize.height * 8f).toInt().coerceIn(0, 7)
                        val file = (offset.x / boardSize.width * 8f).toInt().coerceIn(0, 7)
                        latestOnSquareTap.value(chessBoardIndexForDisplay(row, file, flipBoard))
                    }
                },
        ) {
            for (row in 0 until 8) {
                Row(modifier = Modifier.weight(1f)) {
                    for (file in 0 until 8) {
                        val index = chessBoardIndexForDisplay(row, file, flipBoard)
                        val piece = board.getOrElse(index) { '.' }
                        val isSelected = selectedSquare == index
                        val isDestination = legalMoves.any { it.to == index }
                        val isLastMove = lastMove?.let { it.from == index || it.to == index } == true
                        val squareColor = when {
                            isSelected -> Color(0xFFE9D36A)
                            isLastMove && (row + file) % 2 == 0 -> Color(0xFFE8E3A0)
                            isLastMove -> Color(0xFF9BA66A)
                            (row + file) % 2 == 0 -> LightSquare
                            else -> DarkSquare
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(squareColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isDestination && piece == '.') {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize(0.34f)
                                        .clip(CircleShape)
                                        .background(Color(0xCC274B34))
                                        .border(1.5.dp, Color(0xDDFFFFFF), CircleShape),
                                )
                            } else if (isDestination) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize(0.88f)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0x335E1B23))
                                        .border(4.dp, Color(0xFFE04A5A), RoundedCornerShape(50)),
                                )
                            }
                            if (piece != '.') {
                                Text(
                                    text = PieceGlyphs[piece] ?: piece.toString(),
                                    color = if (piece.isUpperCase()) WhitePiece else BlackPiece,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Normal,
                                    fontFamily = FontFamily.Serif,
                                    lineHeight = 34.sp,
                                )
                            }
                            if ((!flipBoard && file == 0) || (flipBoard && file == 7)) {
                                Text(
                                    text = if (flipBoard) (row + 1).toString() else (8 - row).toString(),
                                    modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 1.dp),
                                    color = if ((row + file) % 2 == 0) DarkSquare else LightSquare,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (row == 7) {
                                Text(
                                    text = if (flipBoard) ('h' - file).toString() else ('a' + file).toString(),
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 3.dp, bottom = 1.dp),
                                    color = if ((row + file) % 2 == 0) DarkSquare else LightSquare,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
