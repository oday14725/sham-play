package com.example.xopvp.ui.games.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessBoardCoordinatesTest {
    @Test
    fun normalViewMapsTopLeftToA8AndBottomRightToH1() {
        assertEquals(0, chessBoardIndexForDisplay(0, 0))
        assertEquals(7, chessBoardIndexForDisplay(0, 7))
        assertEquals(56, chessBoardIndexForDisplay(7, 0))
        assertEquals(63, chessBoardIndexForDisplay(7, 7))
    }

    @Test
    fun flippedViewMapsBlackHomeRankToBottom() {
        assertEquals(63, chessBoardIndexForDisplay(0, 0, flipBoard = true))
        assertEquals(56, chessBoardIndexForDisplay(0, 7, flipBoard = true))
        assertEquals(7, chessBoardIndexForDisplay(7, 0, flipBoard = true))
        assertEquals(0, chessBoardIndexForDisplay(7, 7, flipBoard = true))
    }

    @Test
    fun bothOrientationsMapAllSixtyFourSquaresExactlyOnce() {
        for (flip in listOf(false, true)) {
            val indices = (0..7).flatMap { row ->
                (0..7).map { file -> chessBoardIndexForDisplay(row, file, flip) }
            }
            assertEquals(64, indices.size)
            assertEquals(64, indices.toSet().size)
            assertTrue(indices.all { it in 0..63 })
        }
    }
}
