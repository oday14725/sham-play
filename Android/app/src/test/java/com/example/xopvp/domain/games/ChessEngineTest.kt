package com.example.xopvp.domain.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ChessEngineTest {
    private fun perft(position: ChessPosition, depth: Int): Long {
        if (depth == 0) return 1L
        return ChessEngine.legalMoves(position).sumOf { move ->
            perft(ChessEngine.apply(position, move), depth - 1)
        }
    }

    @Test
    fun initialPositionMatchesCanonicalPerftCounts() {
        val start = ChessEngine.initialPosition()
        assertEquals(20, ChessEngine.legalMoves(start).size)
        assertEquals(20L, perft(start, 1))
        assertEquals(400L, perft(start, 2))
        assertEquals(8_902L, perft(start, 3))
        assertEquals(ChessEngine.START_FEN, ChessEngine.toFen(start))
    }

    @Test
    fun kiwipeteMatchesCanonicalPerftCounts() {
        val position = ChessEngine.fromFen(
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        )
        assertEquals(48L, perft(position, 1))
        assertEquals(2_039L, perft(position, 2))
        assertEquals(97_862L, perft(position, 3))
    }

    @Test
    fun allSixPieceKindsMoveAndSlidingPiecesTraverseOpenLines() {
        val position = ChessEngine.fromFen("4k3/8/8/8/3Q4/8/8/RN2KB2 w - - 0 1")
        val knight = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("b1"))
        val bishop = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("f1"))
        val queen = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("d4"))
        val rook = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("a1"))
        val king = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("e1"))

        assertTrue(knight.any { it.to == ChessEngine.parseSquare("c3") })
        assertTrue(bishop.any { it.to == ChessEngine.parseSquare("e2") })
        assertTrue(queen.any { it.to == ChessEngine.parseSquare("d5") })
        assertTrue(rook.any { it.to == ChessEngine.parseSquare("a2") })
        assertTrue(king.any { it.to == ChessEngine.parseSquare("d1") })
    }

    @Test
    fun eachPieceKindCanCaptureAnOpposingPiece() {
        fun assertCapture(fen: String, uci: String, movingPiece: Char) {
            val position = ChessEngine.fromFen(fen)
            val from = ChessEngine.parseSquare(uci.substring(0, 2))
            val to = ChessEngine.parseSquare(uci.substring(2, 4))
            assertTrue("Missing legal capture " + uci,
                ChessEngine.legalMovesFrom(position, from).any { it.to == to })
            val after = ChessEngine.applyUci(position, uci)
            assertEquals(movingPiece, after.board[to])
            assertEquals('.', after.board[from])
        }

        assertCapture("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5", 'P')
        assertCapture("4k3/8/3p4/8/2N5/8/8/4K3 w - - 0 1", "c4d6", 'N')
        assertCapture("4k3/8/5p2/8/3B4/8/8/4K3 w - - 0 1", "d4f6", 'B')
        assertCapture("4k3/8/4p3/8/4R3/8/8/4K3 w - - 0 1", "e4e6", 'R')
        assertCapture("4k3/8/8/4p3/3Q4/8/8/4K3 w - - 0 1", "d4e5", 'Q')
        assertCapture("8/8/8/8/4Kp2/8/8/4k3 w - - 0 1", "e4f4", 'K')
    }

    @Test
    fun aPieceCannotMoveIfItWouldExposeItsOwnKing() {
        val position = ChessEngine.fromFen("k3r3/8/8/8/8/8/4R3/4K3 w - - 0 1")
        val rookMoves = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("e2"))
        assertFalse(rookMoves.any { it.to % 8 != ChessEngine.parseSquare("e2") % 8 })
    }

    @Test
    fun kingCannotMoveIntoAnAttackedSquare() {
        val position = ChessEngine.fromFen("4k3/8/8/8/8/5r2/8/4K3 w - - 0 1")
        val kingMoves = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("e1"))
        assertFalse(kingMoves.any { it.to == ChessEngine.parseSquare("f1") })
    }

    @Test
    fun castlingMovesBothPiecesAndUpdatesRights() {
        val position = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val afterKingSide = ChessEngine.applyUci(position, "e1g1")
        assertEquals('K', afterKingSide.board[ChessEngine.parseSquare("g1")])
        assertEquals('R', afterKingSide.board[ChessEngine.parseSquare("f1")])
        assertFalse(afterKingSide.castlingRights.contains('K'))
        assertFalse(afterKingSide.castlingRights.contains('Q'))
        assertTrue(afterKingSide.castlingRights.contains('k'))
        assertTrue(afterKingSide.castlingRights.contains('q'))

        val afterQueenSide = ChessEngine.applyUci(position, "e1c1")
        assertEquals('K', afterQueenSide.board[ChessEngine.parseSquare("c1")])
        assertEquals('R', afterQueenSide.board[ChessEngine.parseSquare("d1")])
    }

    @Test
    fun castlingIsForbiddenThroughCheckAndWithoutTheOriginalRook() {
        val attackedTransit = ChessEngine.fromFen("4k3/8/8/8/8/5r2/8/R3K2R w KQ - 0 1")
        assertFalse(ChessEngine.legalMovesFrom(attackedTransit, ChessEngine.parseSquare("e1"))
            .any { it.to == ChessEngine.parseSquare("g1") })

        val missingRook = ChessEngine.fromFen("4k3/8/8/8/8/8/8/4K3 w KQ - 0 1")
        assertTrue(ChessEngine.legalMovesFrom(missingRook, ChessEngine.parseSquare("e1"))
            .none { kotlin.math.abs(it.to % 8 - it.from % 8) == 2 })
    }

    @Test
    fun rookMovingOrBeingCapturedRemovesTheMatchingCastlingRight() {
        val position = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val moved = ChessEngine.applyUci(position, "h1h2")
        assertFalse(moved.castlingRights.contains('K'))
        assertTrue(moved.castlingRights.contains('Q'))

        val capture = ChessEngine.fromFen("r3k2r/8/8/8/8/8/7Q/R3K2R w KQkq - 0 1")
        val captured = ChessEngine.applyUci(capture, "h2h8")
        assertFalse(captured.castlingRights.contains('k'))
    }

    @Test
    fun enPassantWorksAndRemovesThePassedPawn() {
        var position = ChessEngine.initialPosition()
        listOf("e2e4", "a7a6", "e4e5", "d7d5").forEach {
            position = ChessEngine.applyUci(position, it)
        }
        assertTrue(ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("e5"))
            .any { it.to == ChessEngine.parseSquare("d6") })
        position = ChessEngine.applyUci(position, "e5d6")
        assertEquals('P', position.board[ChessEngine.parseSquare("d6")])
        assertEquals('.', position.board[ChessEngine.parseSquare("d5")])
    }

    @Test
    fun enPassantIsRejectedWhenItWouldExposeTheKing() {
        val position = ChessEngine.fromFen("k3r3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
        assertFalse(ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("e5"))
            .any { it.to == ChessEngine.parseSquare("d6") })
    }

    @Test
    fun promotionOffersAllFourPiecesForQuietMovesAndCaptures() {
        val position = ChessEngine.fromFen("1r2k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val promotions = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("a7"))
        assertEquals(setOf('q', 'r', 'b', 'n'), promotions
            .filter { it.to == ChessEngine.parseSquare("a8") }.mapNotNull { it.promotion }.toSet())
        assertEquals(setOf('q', 'r', 'b', 'n'), promotions
            .filter { it.to == ChessEngine.parseSquare("b8") }.mapNotNull { it.promotion }.toSet())
        val after = ChessEngine.applyUci(position, "a7a8q")
        assertEquals('Q', after.board[ChessEngine.parseSquare("a8")])
    }

    @Test
    fun checkmateAndStalemateAreDifferentTerminalStates() {
        var mate = ChessEngine.initialPosition()
        listOf("f2f3", "e7e5", "g2g4", "d8h4").forEach {
            mate = ChessEngine.applyUci(mate, it)
        }
        val mateStatus = ChessEngine.status(mate)
        assertTrue(mateStatus.finished)
        assertEquals(false, mateStatus.winnerIsWhite)
        assertEquals(ChessEndReason.CHECKMATE, mateStatus.reason)

        val stalemate = ChessEngine.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        val staleStatus = ChessEngine.status(stalemate)
        assertTrue(staleStatus.finished)
        assertNull(staleStatus.winnerIsWhite)
        assertEquals(ChessEndReason.STALEMATE, staleStatus.reason)
    }

    @Test
    fun halfmoveAndRepetitionDrawRulesAreTracked() {
        val claimable = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 100 51")
        assertEquals(ChessEndReason.FIFTY_MOVE_RULE, ChessEngine.status(claimable).claimableDrawReason)
        val automatic = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 150 76")
        assertEquals(ChessEndReason.SEVENTY_FIVE_MOVE_RULE, ChessEngine.status(automatic).reason)

        var repeated = ChessEngine.initialPosition()
        repeat(2) {
            listOf("g1f3", "g8f6", "f3g1", "f6g8").forEach {
                repeated = ChessEngine.applyUci(repeated, it)
            }
        }
        assertEquals(ChessEndReason.THREEFOLD_REPETITION, ChessEngine.status(repeated).claimableDrawReason)
        repeat(2) {
            listOf("g1f3", "g8f6", "f3g1", "f6g8").forEach {
                repeated = ChessEngine.applyUci(repeated, it)
            }
        }
        assertEquals(ChessEndReason.FIVEFOLD_REPETITION, ChessEngine.status(repeated).reason)
    }

    @Test
    fun fenAndMoveCountersRoundTripAfterMoves() {
        var position = ChessEngine.initialPosition()
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5").forEach {
            position = ChessEngine.applyUci(position, it)
        }
        val fen = ChessEngine.toFen(position)
        assertEquals(fen, ChessEngine.toFen(ChessEngine.fromFen(fen)))
        assertEquals("b", fen.split(" ")[1])
        assertEquals("3", fen.split(" ")[5])
    }

    @Test
    fun tapResolverDoesNotConfuseCapturesWithReselection() {
        val position = ChessEngine.fromFen("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1")
        val from = ChessEngine.parseSquare("e4")
        val to = ChessEngine.parseSquare("d5")
        assertEquals(ChessTapResult.Select(from), ChessEngine.resolveSquareTap(position, null, from))
        assertEquals(ChessTapResult.PlayMove(ChessMove(from, to)),
            ChessEngine.resolveSquareTap(position, from, to))
    }

    @Test
    fun promotionTapReturnsFourChoices() {
        val position = ChessEngine.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val from = ChessEngine.parseSquare("a7")
        val to = ChessEngine.parseSquare("a8")
        val selected = ChessEngine.resolveSquareTap(position, from, to)
        assertTrue(selected is ChessTapResult.Promote)
        assertEquals(4, (selected as ChessTapResult.Promote).moves.size)
    }

    @Test
    fun completeRandomGameUsesOnlyLegalMovesAndReachesRulesBasedEnd() {
        val random = Random(20261212)
        var position = ChessEngine.initialPosition()
        var plies = 0
        var captures = 0
        while (!ChessEngine.status(position).finished && plies < 400) {
            val moves = ChessEngine.legalMoves(position)
            assertTrue(moves.isNotEmpty())
            val move = moves[random.nextInt(moves.size)]
            if (position.board[move.to] != '.' ||
                (position.board[move.from].lowercaseChar() == 'p' && position.enPassantSquare == move.to)
            ) captures++
            position = ChessEngine.apply(position, move)
            assertEquals(1, position.board.count { it == 'K' })
            assertEquals(1, position.board.count { it == 'k' })
            plies++
        }
        assertTrue(plies > 40)
        assertTrue(captures > 0)
        assertTrue(ChessEngine.status(position).finished)
    }

    @Test
    fun computerNeverReturnsAnIllegalMove() {
        var position = ChessEngine.initialPosition()
        repeat(40) {
            val move = ChessEngine.chooseComputerMove(position) ?: return
            assertTrue(ChessEngine.legalMoves(position).contains(move))
            position = ChessEngine.apply(position, move)
        }
    }

    @Test
    fun squareIndexesStayConsistentWithTheBoardUi() {
        assertEquals(0, ChessEngine.parseSquare("a8"))
        assertEquals(7, ChessEngine.parseSquare("h8"))
        assertEquals(56, ChessEngine.parseSquare("a1"))
        assertEquals(63, ChessEngine.parseSquare("h1"))
        for (i in 0 until 64) {
            assertEquals(i, ChessEngine.parseSquare(ChessEngine.squareName(i)))
        }
    }
}
