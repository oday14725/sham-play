package com.example.xopvp.ui.games.chess

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.example.xopvp.domain.games.chess.ChessPiece
import com.example.xopvp.domain.games.chess.ChessPieceType
import com.example.xopvp.domain.games.chess.ChessSide

private data class WoodPalette(
    val dark: Color,
    val mid: Color,
    val light: Color,
    val highlight: Color,
    val grain: Color,
    val shadow: Color,
)

@Composable
fun WoodChessPiece(piece: ChessPiece, modifier: Modifier = Modifier) {
    val whiteWood = piece.side == ChessSide.WHITE
    val palette = if (whiteWood) {
        WoodPalette(
            dark = Color(0xFF744326),
            mid = Color(0xFFC38B50),
            light = Color(0xFFF2D3A0),
            highlight = Color(0xFFFFE9C0),
            grain = Color(0xFF8F5A31).copy(alpha = .46f),
            shadow = Color(0xFF4A2818).copy(alpha = .34f),
        )
    } else {
        WoodPalette(
            dark = Color(0xFF20130F),
            mid = Color(0xFF563322),
            light = Color(0xFF96613A),
            highlight = Color(0xFFC18A55),
            grain = Color(0xFF140C09).copy(alpha = .62f),
            shadow = Color.Black.copy(alpha = .55f),
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val dimension = minOf(size.width, size.height)
        val scaleFactor = dimension / 100f
        val originX = (size.width - dimension) / 2f
        val originY = (size.height - dimension) / 2f
        val woodBrush = Brush.linearGradient(
            colors = listOf(palette.highlight, palette.light, palette.mid, palette.dark, palette.mid),
            start = Offset(8f, 4f),
            end = Offset(94f, 92f),
        )
        val rimBrush = Brush.linearGradient(
            colors = listOf(palette.highlight.copy(alpha = .9f), palette.mid, palette.dark),
            start = Offset(0f, 0f),
            end = Offset(100f, 100f),
        )

        translate(originX, originY) {
            scale(scaleFactor, scaleFactor, pivot = Offset.Zero) {
                // A soft contact shadow and a lathe-turned wooden pedestal.
                drawOval(
                    color = palette.shadow,
                    topLeft = Offset(17f, 87f),
                    size = Size(67f, 9f),
                )
                drawOval(
                    brush = rimBrush,
                    topLeft = Offset(17f, 79f),
                    size = Size(66f, 14f),
                )
                drawOval(
                    brush = woodBrush,
                    topLeft = Offset(21f, 78f),
                    size = Size(58f, 10f),
                )
                drawOval(
                    brush = Brush.verticalGradient(listOf(palette.light, palette.dark)),
                    topLeft = Offset(26f, 74f),
                    size = Size(48f, 7f),
                )
                drawOval(
                    brush = woodBrush,
                    topLeft = Offset(30f, 70f),
                    size = Size(40f, 7f),
                )

                val silhouette = pieceSilhouette(piece.type)
                drawPath(
                    path = silhouette,
                    color = palette.shadow,
                    style = Stroke(width = 3.6f),
                    alpha = .5f,
                )
                drawPath(path = silhouette, brush = woodBrush)
                drawPath(
                    path = silhouette,
                    brush = rimBrush,
                    style = Stroke(width = 1.8f),
                )

                // Natural wood grain is clipped to the individual piece silhouette.
                clipPath(silhouette) {
                    listOf(35f, 47f, 60f, 72f).forEachIndexed { index, x ->
                        drawLine(
                            color = palette.grain.copy(alpha = if (index % 2 == 0) .5f else .28f),
                            start = Offset(x, 24f + index * 2f),
                            end = Offset(x + 2f, 77f),
                            strokeWidth = if (index == 1) 1.25f else .8f,
                        )
                    }
                    drawLine(
                        color = palette.highlight.copy(alpha = .48f),
                        start = Offset(28f, 42f),
                        end = Offset(32f, 70f),
                        strokeWidth = 1.4f,
                    )
                }

                // Thin turning rings give the base a polished, lathe-finished look.
                drawOval(
                    color = palette.highlight.copy(alpha = .8f),
                    topLeft = Offset(22f, 80f),
                    size = Size(56f, 3f),
                    style = Stroke(width = 1f),
                )
                drawOval(
                    color = palette.grain,
                    topLeft = Offset(27f, 73f),
                    size = Size(46f, 2.8f),
                    style = Stroke(width = .8f),
                )
                drawLine(
                    color = palette.highlight.copy(alpha = .7f),
                    start = Offset(28f, 83f),
                    end = Offset(70f, 83f),
                    strokeWidth = .9f,
                )
            }
        }
    }
}

private fun pieceSilhouette(type: ChessPieceType): Path = Path().apply {
    when (type) {
        ChessPieceType.PAWN -> {
            moveTo(29f, 73f)
            cubicTo(32f, 66f, 38f, 62f, 40f, 55f)
            cubicTo(40f, 51f, 37f, 47f, 36f, 43f)
            cubicTo(34f, 37f, 38f, 32f, 44f, 30f)
            cubicTo(39f, 22f, 43f, 13f, 51f, 12f)
            cubicTo(60f, 11f, 65f, 20f, 59f, 30f)
            cubicTo(67f, 34f, 68f, 39f, 64f, 45f)
            cubicTo(61f, 49f, 60f, 53f, 61f, 57f)
            cubicTo(63f, 64f, 69f, 67f, 72f, 73f)
            close()
            moveTo(44f, 29f)
            cubicTo(48f, 32f, 55f, 33f, 60f, 29f)
        }
        ChessPieceType.ROOK -> {
            moveTo(29f, 73f)
            lineTo(34f, 62f)
            lineTo(36f, 32f)
            lineTo(31f, 32f)
            lineTo(31f, 16f)
            lineTo(42f, 16f)
            lineTo(42f, 24f)
            lineTo(49f, 24f)
            lineTo(49f, 14f)
            lineTo(58f, 14f)
            lineTo(58f, 24f)
            lineTo(65f, 24f)
            lineTo(65f, 16f)
            lineTo(76f, 16f)
            lineTo(76f, 32f)
            lineTo(70f, 32f)
            lineTo(72f, 62f)
            lineTo(77f, 73f)
            close()
            moveTo(39f, 35f); lineTo(66f, 35f)
        }
        ChessPieceType.KNIGHT -> {
            moveTo(25f, 73f)
            cubicTo(31f, 66f, 33f, 58f, 34f, 52f)
            cubicTo(25f, 45f, 27f, 35f, 34f, 27f)
            cubicTo(40f, 19f, 52f, 13f, 65f, 15f)
            cubicTo(61f, 20f, 58f, 24f, 57f, 28f)
            cubicTo(68f, 33f, 70f, 42f, 65f, 51f)
            cubicTo(62f, 58f, 66f, 66f, 75f, 73f)
            close()
            moveTo(39f, 26f)
            cubicTo(36f, 33f, 40f, 38f, 47f, 39f)
            cubicTo(45f, 32f, 43f, 28f, 39f, 26f)
        }
        ChessPieceType.BISHOP -> {
            moveTo(29f, 73f)
            cubicTo(34f, 67f, 39f, 61f, 40f, 55f)
            cubicTo(40f, 50f, 36f, 45f, 36f, 40f)
            cubicTo(35f, 29f, 43f, 18f, 51f, 12f)
            cubicTo(60f, 20f, 67f, 30f, 66f, 40f)
            cubicTo(66f, 46f, 62f, 51f, 62f, 56f)
            cubicTo(63f, 63f, 69f, 68f, 73f, 73f)
            close()
            moveTo(47f, 22f)
            cubicTo(51f, 28f, 56f, 34f, 60f, 39f)
        }
        ChessPieceType.QUEEN -> {
            moveTo(27f, 73f)
            cubicTo(34f, 66f, 38f, 60f, 39f, 53f)
            lineTo(34f, 28f)
            lineTo(43f, 36f)
            lineTo(50f, 20f)
            lineTo(57f, 36f)
            lineTo(68f, 27f)
            lineTo(63f, 54f)
            cubicTo(64f, 62f, 69f, 68f, 75f, 73f)
            close()
            drawQueenCrownDots()
        }
        ChessPieceType.KING -> {
            moveTo(28f, 73f)
            cubicTo(34f, 67f, 39f, 61f, 40f, 54f)
            lineTo(38f, 31f)
            lineTo(46f, 31f)
            lineTo(46f, 20f)
            lineTo(40f, 20f)
            lineTo(40f, 14f)
            lineTo(47f, 14f)
            lineTo(47f, 7f)
            lineTo(54f, 7f)
            lineTo(54f, 14f)
            lineTo(61f, 14f)
            lineTo(61f, 20f)
            lineTo(55f, 20f)
            lineTo(55f, 31f)
            lineTo(63f, 31f)
            lineTo(61f, 54f)
            cubicTo(62f, 62f, 68f, 68f, 74f, 73f)
            close()
            moveTo(39f, 34f); lineTo(62f, 34f)
        }
    }
}

private fun Path.drawQueenCrownDots() {
    // The tiny circular crown details are added as cubic ornaments in the outline.
    moveTo(33f, 29f)
    cubicTo(31f, 23f, 34f, 20f, 37f, 23f)
    cubicTo(39f, 27f, 35f, 30f, 33f, 29f)
    moveTo(50f, 19f)
    cubicTo(48f, 12f, 52f, 10f, 55f, 14f)
    cubicTo(57f, 18f, 53f, 21f, 50f, 19f)
    moveTo(67f, 29f)
    cubicTo(65f, 23f, 68f, 20f, 71f, 24f)
    cubicTo(73f, 28f, 70f, 30f, 67f, 29f)
}
