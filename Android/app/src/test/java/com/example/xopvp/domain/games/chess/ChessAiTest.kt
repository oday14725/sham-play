package com.example.xopvp.domain.games.chess

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessAiTest {
    @Test
    fun mediumComputerAlwaysReturnsALegalOpeningMove() {
        val position = ChessEngine.initialPosition()
        val chosen = ChessAi.chooseMediumMove(position)
        assertNotNull(chosen)
        assertTrue(chosen in position.legalMoves())
    }

    @Test
    fun mediumComputerChoosesAValidPromotion() {
        val position = ChessEngine.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val chosen = ChessAi.chooseMediumMove(position)
        assertNotNull(chosen)
        assertTrue(chosen in position.legalMoves())
        assertTrue(chosen?.promotion in setOf(
            ChessPieceType.QUEEN,
            ChessPieceType.ROOK,
            ChessPieceType.BISHOP,
            ChessPieceType.KNIGHT,
        ))
    }
}
