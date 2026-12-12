package com.example.xopvp.domain.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {
    @Test
    fun startingPositionHasTwentyLegalMoves() {
        val position = ChessEngine.initialPosition()

        assertEquals(20, ChessEngine.legalMoves(position).size)
        assertEquals(ChessEngine.START_FEN, ChessEngine.toFen(position))
    }

    @Test
    fun pawnMoveUpdatesFenAndTurn() {
        val next = ChessEngine.applyUci(ChessEngine.initialPosition(), "e2e4")

        assertEquals(
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
            ChessEngine.toFen(next),
        )
        assertFalse(next.whiteToMove)
    }

    @Test
    fun illegalMoveIsRejected() {
        val position = ChessEngine.initialPosition()

        val failure = runCatching { ChessEngine.applyUci(position, "e2e5") }.exceptionOrNull()
        assertNotNull(failure)
    }

    @Test
    fun castlingMovesKingAndRookAndRemovesWhiteRights() {
        val position = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val next = ChessEngine.applyUci(position, "e1g1")

        assertEquals('K', next.board[62])
        assertEquals('R', next.board[61])
        assertFalse(next.castlingRights.contains('K'))
        assertFalse(next.castlingRights.contains('Q'))
        assertTrue(next.castlingRights.contains('k'))
        assertTrue(next.castlingRights.contains('q'))
    }

    @Test
    fun enPassantCaptureRemovesThePassedPawn() {
        var position = ChessEngine.initialPosition()
        for (move in listOf("e2e4", "a7a6", "e4e5", "d7d5")) {
            position = ChessEngine.applyUci(position, move)
        }

        assertTrue(ChessEngine.legalMoves(position).any {
            it.from == ChessEngine.parseSquare("e5") && it.to == ChessEngine.parseSquare("d6")
        })
        position = ChessEngine.applyUci(position, "e5d6")
        assertEquals('P', position.board[ChessEngine.parseSquare("d6")])
        assertEquals('.', position.board[ChessEngine.parseSquare("d5")])
    }

    @Test
    fun promotionProvidesFourChoicesAndCanPromoteToQueen() {
        val position = ChessEngine.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val promotions = ChessEngine.legalMoves(position)
            .filter { it.from == ChessEngine.parseSquare("a7") && it.to == ChessEngine.parseSquare("a8") }
            .mapNotNull { it.promotion }
            .toSet()

        assertEquals(setOf('q', 'r', 'b', 'n'), promotions)
        val next = ChessEngine.applyUci(position, "a7a8q")
        assertEquals('Q', next.board[ChessEngine.parseSquare("a8")])
    }

    @Test
    fun checkmateAndStalemateAreDifferentTerminalStates() {
        var mate = ChessEngine.initialPosition()
        for (move in listOf("f2f3", "e7e5", "g2g4", "d8h4")) {
            mate = ChessEngine.applyUci(mate, move)
        }
        val mateStatus = ChessEngine.status(mate)
        assertTrue(mateStatus.finished)
        assertEquals(false, mateStatus.winnerIsWhite)
        assertEquals(ChessEndReason.CHECKMATE, mateStatus.reason)

        val stalemate = ChessEngine.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        val staleStatus = ChessEngine.status(stalemate)
        assertTrue(staleStatus.finished)
        assertEquals(null, staleStatus.winnerIsWhite)
        assertEquals(ChessEndReason.STALEMATE, staleStatus.reason)
    }

    @Test
    fun repeatedKnightCycleTriggersThreefoldRepetition() {
        var position = ChessEngine.initialPosition()
        for (move in listOf("g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8")) {
            position = ChessEngine.applyUci(position, move)
        }

        val status = ChessEngine.status(position)
        assertEquals(false, status.finished)
        assertEquals(ChessEndReason.THREEFOLD_REPETITION, status.claimableDrawReason)
    }

    @Test
    fun fiftyMoveRuleIsClaimableButSeventyFiveMoveRuleIsAutomatic() {
        val claimable = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 100 51")
        val claimStatus = ChessEngine.status(claimable)
        assertEquals(false, claimStatus.finished)
        assertEquals(ChessEndReason.FIFTY_MOVE_RULE, claimStatus.claimableDrawReason)

        val automatic = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 150 76")
        val automaticStatus = ChessEngine.status(automatic)
        assertTrue(automaticStatus.finished)
        assertEquals(ChessEndReason.SEVENTY_FIVE_MOVE_RULE, automaticStatus.reason)
    }

    @Test
    fun fivefoldRepetitionEndsAutomatically() {
        var position = ChessEngine.initialPosition()
        repeat(4) {
            for (move in listOf("g1f3", "g8f6", "f3g1", "f6g8")) {
                position = ChessEngine.applyUci(position, move)
            }
        }

        val status = ChessEngine.status(position)
        assertTrue(status.finished)
        assertEquals(ChessEndReason.FIVEFOLD_REPETITION, status.reason)
    }

    @Test
    fun chessClockIsTwentyFiveSecondsPerTurn() {
        assertEquals(25, ChessEngine.TURN_SECONDS)
    }

    @Test
    fun allBackRankPieceTypesMoveWhenTheirFilesAreOpen() {
        val openPosition = ChessEngine.fromFen("4k3/8/8/8/3Q4/8/8/1N2KB2 w - - 0 1")
        val knightMoves = ChessEngine.legalMovesFrom(openPosition, ChessEngine.parseSquare("b1"))
        val bishopMoves = ChessEngine.legalMovesFrom(openPosition, ChessEngine.parseSquare("f1"))
        val queenMoves = ChessEngine.legalMovesFrom(openPosition, ChessEngine.parseSquare("d4"))
        assertTrue("Knight should move from b1", knightMoves.any { it.to == ChessEngine.parseSquare("c3") })
        assertTrue("Bishop should move from f1", bishopMoves.any { it.to == ChessEngine.parseSquare("e2") })
        assertTrue("Queen should move from d4", queenMoves.any { it.to == ChessEngine.parseSquare("d5") })

        val rookAndKingPosition = ChessEngine.fromFen("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        val rookMoves = ChessEngine.legalMovesFrom(rookAndKingPosition, ChessEngine.parseSquare("a1"))
        val kingMoves = ChessEngine.legalMovesFrom(rookAndKingPosition, ChessEngine.parseSquare("e1"))
        assertTrue("Rook should move up the open file", rookMoves.any { it.to == ChessEngine.parseSquare("a2") })
        assertTrue("King should have a legal adjacent square", kingMoves.any { it.to == ChessEngine.parseSquare("d1") })
        assertTrue("King should be allowed to castle", kingMoves.any { it.to == ChessEngine.parseSquare("g1") })
    }

    @Test
    fun positionShownInPracticeScreenshotAllowsThePawnToContinue() {
        val position = ChessEngine.fromFen(
            "r1bqkbnr/pppppppp/n7/8/2PPP3/PPN2N2/5PPP/R1BQKB1R w KQkq - 0 8"
        )
        val e4Moves = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("e4"))
        assertTrue("The pawn on e4 must be able to advance to e5", e4Moves.any {
            it.to == ChessEngine.parseSquare("e5")
        })
        val c3Moves = ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("c3"))
        assertTrue("The knight on c3 must still have moves", c3Moves.isNotEmpty())
    }

    @Test
    fun localComputerDoesNotKeepReturningItsDevelopedKnightToItsHomeSquare() {
        var position = ChessEngine.applyUci(ChessEngine.initialPosition(), "e2e4")
        val firstComputerMove = ChessEngine.chooseComputerMove(position)
            ?: throw AssertionError("The computer must have a legal reply.")
        position = ChessEngine.apply(position, firstComputerMove)
        val whiteReply = ChessEngine.legalMoves(position).first {
            it.from == ChessEngine.parseSquare("e4") && it.to == ChessEngine.parseSquare("e5")
        }
        position = ChessEngine.apply(position, whiteReply)
        val secondComputerMove = ChessEngine.chooseComputerMove(position)
            ?: throw AssertionError("The computer must have a second legal reply.")
        assertFalse(
            "The computer should not simply reverse its previous development move",
            firstComputerMove.from == secondComputerMove.to &&
                firstComputerMove.to == secondComputerMove.from,
        )
    }

    @Test
    fun capturesAreGeneratedAndAppliedForEveryPieceType() {
        fun assertCapture(fen: String, uci: String, capturedSquare: String, movingPiece: Char) {
            val position = ChessEngine.fromFen(fen)
            val from = ChessEngine.parseSquare(uci.substring(0, 2))
            val to = ChessEngine.parseSquare(uci.substring(2, 4))
            assertTrue(
                "Expected capture $uci to appear in legal moves",
                ChessEngine.legalMovesFrom(position, from).any { it.to == to }
            )
            val next = ChessEngine.applyUci(position, uci)
            assertEquals(movingPiece, next.board[to])
            assertEquals('.', next.board[from])
            assertFalse("Captured piece must be removed from its square", next.board[ChessEngine.parseSquare(capturedSquare)].isLowerCase())
        }

        // Pawn captures diagonally, not straight ahead.
        assertCapture("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5", "d5", 'P')
        // Knights jump to a square occupied by an opposing piece.
        assertCapture("4k3/8/3p4/8/2N5/8/8/4K3 w - - 0 1", "c4d6", "d6", 'N')
        // Sliding pieces capture the first opposing piece on their ray.
        assertCapture("4k3/8/5p2/8/3B4/8/8/4K3 w - - 0 1", "d4f6", "f6", 'B')
        assertCapture("4k3/8/4p3/8/4R3/8/8/4K3 w - - 0 1", "e4e6", "e6", 'R')
        assertCapture("4k3/8/8/4p3/3Q4/8/8/4K3 w - - 0 1", "d4e5", "e5", 'Q')
        // A king may capture an adjacent enemy piece only if the destination is safe.
        assertCapture("8/8/8/8/4Kp2/8/8/4k3 w - - 0 1", "e4f4", "f4", 'K')
    }

    @Test
    fun pawnCanAdvanceAgainAfterTheOpponentReplies() {
        var position = ChessEngine.initialPosition()
        for (move in listOf("e2e4", "a7a6")) {
            position = ChessEngine.applyUci(position, move)
        }
        assertTrue(
            ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("e4"))
                .any { it.to == ChessEngine.parseSquare("e5") }
        )
        position = ChessEngine.applyUci(position, "e4e5")
        assertEquals('P', position.board[ChessEngine.parseSquare("e5")])
    }

    @Test
    fun knightCanMoveAgainAfterTheOpponentReplies() {
        var position = ChessEngine.initialPosition()
        for (move in listOf("g1f3", "g8f6")) {
            position = ChessEngine.applyUci(position, move)
        }
        assertTrue(
            ChessEngine.legalMovesFrom(position, ChessEngine.parseSquare("f3"))
                .any { it.to == ChessEngine.parseSquare("g5") }
        )
        position = ChessEngine.applyUci(position, "f3g5")
        assertEquals('N', position.board[ChessEngine.parseSquare("g5")])
    }

    @Test
    fun kiwipetePositionMatchesCanonicalMoveGenerationCounts() {
        fun perft(position: ChessPosition, depth: Int): Long {
            if (depth == 0) return 1L
            return ChessEngine.legalMoves(position).sumOf { move ->
                perft(ChessEngine.apply(position, move), depth - 1)
            }
        }

        // Standard tactical perft position covering pins, checks, captures and castling.
        val position = ChessEngine.fromFen(
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        )
        assertEquals(48L, perft(position, 1))
        assertEquals(2_039L, perft(position, 2))
        assertEquals(97_862L, perft(position, 3))
    }

    @Test
    fun fullRandomGameSimulationKeepsTurnsAndCapturesConsistent() {
        val random = kotlin.random.Random(20261212)
        var position = ChessEngine.initialPosition()
        var plies = 0
        var captures = 0

        while (!ChessEngine.status(position).finished && plies < 400) {
            val movingSide = position.whiteToMove
            val moves = ChessEngine.legalMoves(position)
            assertTrue("A non-terminal position must have a legal move at ply $plies", moves.isNotEmpty())

            val move = moves[random.nextInt(moves.size)]
            val target = position.board[move.to]
            val isEnPassant = position.board[move.from].lowercaseChar() == 'p' &&
                position.enPassantSquare == move.to && target == '.'
            if (target != '.' || isEnPassant) captures++

            val next = ChessEngine.apply(position, move)
            assertEquals("Turn must alternate after every move", !movingSide, next.whiteToMove)
            assertEquals("Exactly one white king must remain", 1, next.board.count { it == 'K' })
            assertEquals("Exactly one black king must remain", 1, next.board.count { it == 'k' })

            // Every move generated for the current side must survive apply and be legal
            // in the resulting state; this is the same transition used by the UI.
            position = next
            plies++
        }

        assertTrue("Simulation should run through a meaningful middle game", plies > 40)
        assertTrue("A full game must exercise captures", captures > 0)
        assertTrue("The game must reach a legal terminal position or automatic draw", ChessEngine.status(position).finished)
    }


    @Test
    fun fullComputerVsComputerMatchReachesARealTerminalPosition() {
        var position = ChessEngine.initialPosition()
        val history = mutableListOf<String>()
        var plies = 0
        var captures = 0

        while (!ChessEngine.status(position).finished && plies < 400) {
            val sideToMove = position.whiteToMove
            val move = ChessEngine.chooseComputerMove(position)
                ?: throw AssertionError("Computer had no move before terminal state at ply $plies")
            val before = position
            if (before.board[move.to] != '.' ||
                (before.board[move.from].lowercaseChar() == 'p' && before.enPassantSquare == move.to)
            ) captures++
            val uci = ChessEngine.toUci(move)
            position = ChessEngine.apply(position, move)
            assertEquals("Move $plies must alternate the side to move", !sideToMove, position.whiteToMove)
            assertEquals("Move $plies must leave one white king", 1, position.board.count { it == 'K' })
            assertEquals("Move $plies must leave one black king", 1, position.board.count { it == 'k' })
            val fen = ChessEngine.toFen(position)
            val restored = ChessEngine.fromFen(fen)
            assertEquals("Move $plies must round-trip through FEN", fen, ChessEngine.toFen(restored))
            assertEquals(
                "Move $plies must preserve the legal move set after FEN round-trip",
                ChessEngine.legalMoves(position).map { ChessEngine.toUci(it) }.toSet(),
                ChessEngine.legalMoves(restored).map { ChessEngine.toUci(it) }.toSet(),
            )
            history += before.fullmoveNumber.toString() + (if (sideToMove) "." else "...") + uci
            plies++
        }

        assertTrue("Computer-vs-computer game should pass the opening", plies > 40)
        assertTrue("Computer-vs-computer game should include captures", captures > 0)
        assertTrue("Computer-vs-computer game must end by mate or a rules-based draw, not hit the safety cap. Moves: " + history.joinToString(" "), ChessEngine.status(position).finished)
    }

    @Test
    fun tapResolverAllowsPawnToAdvanceAgainAfterOpponentReply() {
        var position = ChessEngine.initialPosition()
        val e2 = ChessEngine.parseSquare("e2")
        val e4 = ChessEngine.parseSquare("e4")
        val e5 = ChessEngine.parseSquare("e5")

        assertEquals(ChessTapResult.Select(e2), ChessEngine.resolveSquareTap(position, null, e2))
        assertEquals(
            ChessTapResult.PlayMove(ChessMove(e2, e4)),
            ChessEngine.resolveSquareTap(position, e2, e4),
        )

        position = ChessEngine.applyUci(position, "e2e4")
        position = ChessEngine.applyUci(position, "a7a6")
        assertEquals(ChessTapResult.Select(e4), ChessEngine.resolveSquareTap(position, null, e4))
        assertEquals(
            ChessTapResult.PlayMove(ChessMove(e4, e5)),
            ChessEngine.resolveSquareTap(position, e4, e5),
        )
    }

    @Test
    fun tapResolverAllowsKnightToMoveRepeatedlyAcrossTurns() {
        var position = ChessEngine.initialPosition()
        val g1 = ChessEngine.parseSquare("g1")
        val f3 = ChessEngine.parseSquare("f3")
        val g5 = ChessEngine.parseSquare("g5")
        assertEquals(ChessTapResult.Select(g1), ChessEngine.resolveSquareTap(position, null, g1))
        assertEquals(
            ChessTapResult.PlayMove(ChessMove(g1, f3)),
            ChessEngine.resolveSquareTap(position, g1, f3),
        )

        position = ChessEngine.applyUci(position, "g1f3")
        position = ChessEngine.applyUci(position, "g8f6")
        assertEquals(ChessTapResult.Select(f3), ChessEngine.resolveSquareTap(position, null, f3))
        assertEquals(
            ChessTapResult.PlayMove(ChessMove(f3, g5)),
            ChessEngine.resolveSquareTap(position, f3, g5),
        )
    }

    @Test
    fun tapResolverKeepsSelectionAfterAnInvalidDestination() {
        val position = ChessEngine.initialPosition()
        val e2 = ChessEngine.parseSquare("e2")
        val e5 = ChessEngine.parseSquare("e5")
        assertEquals(
            ChessTapResult.Ignore,
            ChessEngine.resolveSquareTap(position, e2, e5),
        )
    }


    @Test
    fun tapResolverAcceptsCaptureDestinationsForEveryPieceType() {
        val cases = listOf(
            "4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1" to "e4d5",
            "4k3/8/3p4/8/2N5/8/8/4K3 w - - 0 1" to "c4d6",
            "4k3/8/5p2/8/3B4/8/8/4K3 w - - 0 1" to "d4f6",
            "4k3/8/4p3/8/4R3/8/8/4K3 w - - 0 1" to "e4e6",
            "4k3/8/8/4p3/3Q4/8/8/4K3 w - - 0 1" to "d4e5",
            "8/8/8/8/4Kp2/8/8/4k3 w - - 0 1" to "e4f4",
        )

        for ((fen, uci) in cases) {
            val position = ChessEngine.fromFen(fen)
            val from = ChessEngine.parseSquare(uci.substring(0, 2))
            val to = ChessEngine.parseSquare(uci.substring(2, 4))
            assertEquals(
                "The attacking piece at ${uci.substring(0, 2)} must be selectable",
                ChessTapResult.Select(from),
                ChessEngine.resolveSquareTap(position, null, from),
            )
            assertEquals(
                "The occupied enemy destination ${uci.substring(2, 4)} must execute a capture",
                ChessTapResult.PlayMove(ChessMove(from, to)),
                ChessEngine.resolveSquareTap(position, from, to),
            )
        }
    }

    @Test
    fun startingPositionPerftDepthThreeMatchesKnownChessCount() {
        fun perft(position: ChessPosition, depth: Int): Long {
            if (depth == 0) return 1L
            return ChessEngine.legalMoves(position).sumOf { move ->
                perft(ChessEngine.apply(position, move), depth - 1)
            }
        }
        assertEquals(20L, perft(ChessEngine.initialPosition(), 1))
        assertEquals(400L, perft(ChessEngine.initialPosition(), 2))
        assertEquals(8_902L, perft(ChessEngine.initialPosition(), 3))
    }
}
