package com.example.xopvp.domain.games.chess

import kotlin.math.abs

/**
 * A deliberately moderate local opponent: material-aware three-ply minimax
 * with alpha-beta pruning and simple center/pawn-advance positional bonuses.
 */
object ChessAi {
    private const val SEARCH_DEPTH = 2
    private const val MATE_SCORE = 100_000

    private val pieceValues = mapOf(
        ChessPieceType.PAWN to 100,
        ChessPieceType.KNIGHT to 320,
        ChessPieceType.BISHOP to 330,
        ChessPieceType.ROOK to 500,
        ChessPieceType.QUEEN to 900,
        ChessPieceType.KING to 0,
    )

    fun chooseMediumMove(position: ChessPosition): ChessMove? {
        val moves = orderedMoves(position, position.legalMoves())
        if (moves.isEmpty()) return null

        val maximize = position.sideToMove == ChessSide.WHITE
        var bestScore = if (maximize) Int.MIN_VALUE else Int.MAX_VALUE
        var bestMove: ChessMove? = null
        var alpha = Int.MIN_VALUE
        var beta = Int.MAX_VALUE

        for (move in moves) {
            val score = search(position.play(move), SEARCH_DEPTH, alpha, beta)
            val improves = if (maximize) score > bestScore else score < bestScore
            if (improves || bestMove == null) {
                bestScore = score
                bestMove = move
            }
            if (maximize) alpha = maxOf(alpha, bestScore) else beta = minOf(beta, bestScore)
        }
        return bestMove
    }

    private fun search(position: ChessPosition, depth: Int, alphaStart: Int, betaStart: Int): Int {
        val status = ChessEngine.status(position)
        if (status.isCheckmate) {
            return if (status.winner == ChessSide.WHITE) MATE_SCORE + depth else -MATE_SCORE - depth
        }
        if (status.isDraw) return 0
        if (depth <= 0) return evaluate(position)

        val moves = orderedMoves(position, position.legalMoves())
        if (position.sideToMove == ChessSide.WHITE) {
            var alpha = alphaStart
            var best = Int.MIN_VALUE
            for (move in moves) {
                best = maxOf(best, search(position.play(move), depth - 1, alpha, betaStart))
                alpha = maxOf(alpha, best)
                if (betaStart <= alpha) break
            }
            return best
        }

        var beta = betaStart
        var best = Int.MAX_VALUE
        for (move in moves) {
            best = minOf(best, search(position.play(move), depth - 1, alphaStart, beta))
            beta = minOf(beta, best)
            if (beta <= alphaStart) break
        }
        return best
    }

    private fun orderedMoves(position: ChessPosition, moves: List<ChessMove>): List<ChessMove> =
        moves.sortedByDescending { move ->
            val captured = position.pieceAt(move.to)
            val captureValue = captured?.let { pieceValues[it.type] ?: 0 } ?: 0
            val promotionValue = move.promotion?.let { pieceValues[it] ?: 0 } ?: 0
            captureValue * 10 + promotionValue
        }

    private fun evaluate(position: ChessPosition): Int {
        var score = 0
        position.board.forEachIndexed { square, piece ->
            if (piece == null) return@forEachIndexed
            val row = square / 8
            val file = square % 8
            val centerDistance = abs(3.5 - row) + abs(3.5 - file)
            var positional = 0

            when (piece.type) {
                ChessPieceType.KNIGHT -> positional += ((7.0 - centerDistance) * 7).toInt()
                ChessPieceType.BISHOP -> positional += ((7.0 - centerDistance) * 4).toInt()
                ChessPieceType.PAWN -> positional +=
                    (if (piece.side == ChessSide.WHITE) 6 - row else row - 1) * 5
                ChessPieceType.ROOK -> if (row == 0 || row == 7) positional += 4
                else -> Unit
            }

            val value = (pieceValues[piece.type] ?: 0) + positional
            score += if (piece.side == ChessSide.WHITE) value else -value
        }
        return score
    }
}
