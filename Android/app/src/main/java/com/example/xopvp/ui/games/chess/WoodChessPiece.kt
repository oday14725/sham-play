package com.example.xopvp.ui.games.chess

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.xopvp.domain.games.chess.ChessPiece
import com.example.xopvp.domain.games.chess.ChessPieceType
import com.example.xopvp.domain.games.chess.ChessSide

/**
 * Uses the standard Unicode chess figurines so every piece has its familiar,
 * instantly recognizable silhouette instead of a bespoke illustrated shape.
 */
@Composable
fun WoodChessPiece(piece: ChessPiece, modifier: Modifier = Modifier) {
    val glyph = when (piece.side) {
        ChessSide.WHITE -> when (piece.type) {
            ChessPieceType.KING -> "♔"
            ChessPieceType.QUEEN -> "♕"
            ChessPieceType.ROOK -> "♖"
            ChessPieceType.BISHOP -> "♗"
            ChessPieceType.KNIGHT -> "♘"
            ChessPieceType.PAWN -> "♙"
        }
        ChessSide.BLACK -> when (piece.type) {
            ChessPieceType.KING -> "♚"
            ChessPieceType.QUEEN -> "♛"
            ChessPieceType.ROOK -> "♜"
            ChessPieceType.BISHOP -> "♝"
            ChessPieceType.KNIGHT -> "♞"
            ChessPieceType.PAWN -> "♟"
        }
    }
    val white = piece.side == ChessSide.WHITE
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            color = if (white) Color(0xFFFFF8E9) else Color(0xFF17191D),
            fontSize = 40.sp,
            lineHeight = 42.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            style = TextStyle(
                shadow = Shadow(
                    color = if (white) Color(0xBB1C1711) else Color(0xC8E6D8C0),
                    offset = Offset(0f, 1.2f),
                    blurRadius = 2.4f,
                ),
            ),
        )
    }
}
