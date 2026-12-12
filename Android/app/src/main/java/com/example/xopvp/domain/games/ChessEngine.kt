package com.example.xopvp.domain.games

/**
 * Fresh 8x8 chess rules core.
 *
 * Square indexing is fixed and deliberately simple:
 * a8 = 0, h8 = 7, a1 = 56, h1 = 63.
 * Rows increase toward White; files increase from a to h.
 * White pieces are uppercase, Black pieces are lowercase.
 *
 * All movement is generated in row/file coordinates. There is no mailbox,
 * bitboard, display-coordinate, or UI-coordinate conversion in this class.
 */
data class ChessMove(val from: Int, val to: Int, val promotion: Char? = null)

sealed class ChessTapResult {
    data class Select(val square: Int) : ChessTapResult()
    object ClearSelection : ChessTapResult()
    data class PlayMove(val move: ChessMove) : ChessTapResult()
    data class Promote(val moves: List<ChessMove>) : ChessTapResult()
    object Ignore : ChessTapResult()
}

data class ChessPosition(
    val board: List<Char>,
    val whiteToMove: Boolean,
    val castlingRights: String,
    val enPassantSquare: Int?,
    val halfmoveClock: Int,
    val fullmoveNumber: Int,
    val repetitionHistory: List<String>,
)

enum class ChessEndReason {
    CHECKMATE, STALEMATE, INSUFFICIENT_MATERIAL,
    SEVENTY_FIVE_MOVE_RULE, FIVEFOLD_REPETITION,
    FIFTY_MOVE_RULE, THREEFOLD_REPETITION
}

data class ChessGameStatus(
    val finished: Boolean,
    val inCheck: Boolean,
    val winnerIsWhite: Boolean? = null,
    val reason: ChessEndReason? = null,
    val claimableDrawReason: ChessEndReason? = null,
)

object ChessEngine {
    const val TURN_SECONDS = 25
    const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    private val promotionPieces = listOf('q', 'r', 'b', 'n')
    private val knightSteps = listOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )
    private val kingSteps = listOf(
        -1 to -1, -1 to 0, -1 to 1, 0 to -1,
        0 to 1, 1 to -1, 1 to 0, 1 to 1
    )
    private val rookRays = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val bishopRays = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val pieceValues = mapOf('p' to 100, 'n' to 320, 'b' to 330, 'r' to 500, 'q' to 900, 'k' to 20_000)

    fun initialPosition(): ChessPosition = fromFen(START_FEN)

    fun fromFen(fen: String): ChessPosition {
        val fields = fen.trim().split(Regex("\\s+"))
        require(fields.size in 4..6) { "Invalid FEN field count." }
        val ranks = fields[0].split("/")
        require(ranks.size == 8) { "A FEN position must contain eight ranks." }

        val board = MutableList(64) { '.' }
        ranks.forEachIndexed { row, encoded ->
            var file = 0
            encoded.forEach { token ->
                if (token in '1'..'8') {
                    file += token - '0'
                } else {
                    require(token in "pnbrqkPNBRQK" && file < 8) { "Invalid FEN piece." }
                    board[row * 8 + file] = token
                    file++
                }
                require(file <= 8) { "FEN rank is wider than eight squares." }
            }
            require(file == 8) { "Every FEN rank must contain eight squares." }
        }

        require(board.count { it == 'K' } == 1 && board.count { it == 'k' } == 1) {
            "A position must contain exactly one king of each color."
        }

        val whiteToMove = when (fields[1]) {
            "w" -> true
            "b" -> false
            else -> throw IllegalArgumentException("Invalid FEN active color.")
        }
        val rightsField = fields[2]
        require(rightsField == "-" ||
            (rightsField.all { it in "KQkq" } && rightsField.toSet().size == rightsField.length)
        ) { "Invalid FEN castling rights." }
        val rights = if (rightsField == "-") "" else "KQkq".filter { it in rightsField }

        val ep = if (fields[3] == "-") null else parseSquare(fields[3]).also { square ->
            val requiredRank = if (whiteToMove) '6' else '3'
            require(fields[3][1] == requiredRank) { "Invalid FEN en-passant rank." }
            val capturedPawnSquare = square + if (whiteToMove) 8 else -8
            val expectedPawn = if (whiteToMove) 'p' else 'P'
            require(capturedPawnSquare in 0..63 && board[capturedPawnSquare] == expectedPawn) {
                "FEN en-passant square has no pawn to capture."
            }
        }

        val halfmove = fields.getOrNull(4)?.toIntOrNull() ?: if (fields.size >= 5) {
            throw IllegalArgumentException("Invalid FEN halfmove clock.")
        } else 0
        val fullmove = fields.getOrNull(5)?.toIntOrNull() ?: if (fields.size >= 6) {
            throw IllegalArgumentException("Invalid FEN fullmove number.")
        } else 1
        require(halfmove >= 0 && fullmove >= 1) { "Invalid FEN move counters." }

        val position = ChessPosition(
            board = board.toList(),
            whiteToMove = whiteToMove,
            castlingRights = rights,
            enPassantSquare = ep,
            halfmoveClock = halfmove,
            fullmoveNumber = fullmove,
            repetitionHistory = emptyList(),
        )
        return position.copy(repetitionHistory = listOf(positionKey(position)))
    }

    fun toFen(position: ChessPosition): String {
        require(position.board.size == 64)
        val placement = (0 until 8).joinToString("/") { row ->
            val out = StringBuilder()
            var empty = 0
            for (file in 0 until 8) {
                val piece = position.board[row * 8 + file]
                if (piece == '.') {
                    empty++
                } else {
                    if (empty > 0) out.append(empty)
                    empty = 0
                    out.append(piece)
                }
            }
            if (empty > 0) out.append(empty)
            out.toString()
        }
        return listOf(
            placement,
            if (position.whiteToMove) "w" else "b",
            position.castlingRights.ifEmpty { "-" },
            position.enPassantSquare?.let(::squareName) ?: "-",
            position.halfmoveClock.toString(),
            position.fullmoveNumber.toString(),
        ).joinToString(" ")
    }

    /** Generates every move that leaves the moving side's king safe. */
    fun legalMoves(position: ChessPosition): List<ChessMove> {
        require(position.board.size == 64)
        return pseudoLegalMoves(position).filter { move ->
            val after = applyUnchecked(position, move)
            val king = kingSquare(after.board, position.whiteToMove)
            !isSquareAttacked(after.board, king, !position.whiteToMove)
        }
    }

    fun legalMovesFrom(position: ChessPosition, square: Int): List<ChessMove> {
        require(square in 0..63)
        return legalMoves(position).filter { it.from == square }
    }

    fun resolveSquareTap(
        position: ChessPosition,
        selectedSquare: Int?,
        tappedSquare: Int,
        availableMoves: List<ChessMove> = legalMoves(position),
    ): ChessTapResult {
        require(tappedSquare in 0..63)
        require(selectedSquare == null || selectedSquare in 0..63)

        if (selectedSquare == tappedSquare) return ChessTapResult.ClearSelection

        val destinationMoves = selectedSquare?.let { from ->
            availableMoves.filter { it.from == from && it.to == tappedSquare }
        }.orEmpty()
        if (destinationMoves.size > 1) return ChessTapResult.Promote(destinationMoves)
        if (destinationMoves.size == 1) return ChessTapResult.PlayMove(destinationMoves.first())

        val piece = position.board[tappedSquare]
        if (piece != '.' && piece.isUpperCase() == position.whiteToMove) {
            return ChessTapResult.Select(tappedSquare)
        }
        return ChessTapResult.Ignore
    }

    /** Rejects any move not present in the freshly generated legal move list. */
    fun apply(position: ChessPosition, move: ChessMove): ChessPosition {
        require(move.from in 0..63 && move.to in 0..63) { "Invalid chess square." }
        val requestedPromotion = move.promotion?.lowercaseChar()
        require(requestedPromotion == null || requestedPromotion in promotionPieces) {
            "Invalid promotion piece."
        }
        val accepted = legalMoves(position).firstOrNull {
            it.from == move.from && it.to == move.to && it.promotion == requestedPromotion
        } ?: throw IllegalArgumentException("Illegal chess move.")
        val next = applyUnchecked(position, accepted)
        return next.copy(repetitionHistory = position.repetitionHistory + positionKey(next))
    }

    fun applyUci(position: ChessPosition, uci: String): ChessPosition {
        require(uci.length == 4 || uci.length == 5) { "Invalid UCI move." }
        val from = parseSquare(uci.substring(0, 2))
        val to = parseSquare(uci.substring(2, 4))
        val promotion = uci.getOrNull(4)?.lowercaseChar()
        return apply(position, ChessMove(from, to, promotion))
    }

    fun toUci(move: ChessMove): String =
        squareName(move.from) + squareName(move.to) + (move.promotion?.toString() ?: "")

    fun parseSquare(square: String): Int {
        require(square.length == 2 && square[0] in 'a'..'h' && square[1] in '1'..'8') {
            "Invalid chess square."
        }
        return (8 - (square[1] - '0')) * 8 + (square[0] - 'a')
    }

    fun squareName(index: Int): String {
        require(index in 0..63)
        return ('a' + index % 8).toString() + (8 - index / 8).toString()
    }

    fun isInCheck(position: ChessPosition): Boolean {
        val king = kingSquare(position.board, position.whiteToMove)
        return isSquareAttacked(position.board, king, !position.whiteToMove)
    }

    fun status(position: ChessPosition): ChessGameStatus {
        val check = isInCheck(position)
        val moves = legalMoves(position)
        if (moves.isEmpty()) {
            return if (check) {
                ChessGameStatus(
                    finished = true,
                    inCheck = true,
                    winnerIsWhite = !position.whiteToMove,
                    reason = ChessEndReason.CHECKMATE,
                )
            } else {
                ChessGameStatus(true, false, reason = ChessEndReason.STALEMATE)
            }
        }
        if (isInsufficientMaterial(position.board)) {
            return ChessGameStatus(true, check, reason = ChessEndReason.INSUFFICIENT_MATERIAL)
        }
        val repetitions = position.repetitionHistory.count { it == positionKey(position) }
        if (position.halfmoveClock >= 150) {
            return ChessGameStatus(true, check, reason = ChessEndReason.SEVENTY_FIVE_MOVE_RULE)
        }
        if (repetitions >= 5) {
            return ChessGameStatus(true, check, reason = ChessEndReason.FIVEFOLD_REPETITION)
        }
        val claimable = when {
            position.halfmoveClock >= 100 -> ChessEndReason.FIFTY_MOVE_RULE
            repetitions >= 3 -> ChessEndReason.THREEFOLD_REPETITION
            else -> null
        }
        return ChessGameStatus(false, check, claimableDrawReason = claimable)
    }

    /** Simple practice opponent. Every candidate is a legal move from this core. */
    fun chooseComputerMove(position: ChessPosition): ChessMove? {
        val moves = legalMoves(position)
        if (moves.isEmpty()) return null
        val movingWhite = position.whiteToMove

        fun score(move: ChessMove): Int {
            val movingPiece = position.board[move.from]
            val targetPiece = position.board[move.to]
            val enPassantCapture = movingPiece.lowercaseChar() == 'p' &&
                position.enPassantSquare == move.to && targetPiece == '.'
            val capturedPiece = if (enPassantCapture) 'p' else targetPiece
            val next = applyUnchecked(position, move)
            var result = pieceValues[capturedPiece.lowercaseChar()] ?: 0
            if (move.promotion != null) result += (pieceValues[move.promotion] ?: 0) + 700
            if (isInCheck(next)) result += 45
            if (legalMoves(next).isEmpty() && isInCheck(next)) result += 100_000

            val row = move.to / 8
            val file = move.to % 8
            val centerDistance = kotlin.math.abs(row * 2 - 7) + kotlin.math.abs(file * 2 - 7)
            result += (14 - centerDistance) * 2
            if (movingPiece.lowercaseChar() == 'p') {
                result += if (movingWhite) (move.from / 8 - row) * 5 else (row - move.from / 8) * 5
            }
            if (movingPiece.lowercaseChar() in listOf('n', 'b') &&
                (if (movingWhite) move.from / 8 == 7 else move.from / 8 == 0) &&
                (if (movingWhite) row != 7 else row != 0)
            ) result += 14

            val attacked = isSquareAttacked(next.board, move.to, !movingWhite)
            if (attacked && movingPiece.lowercaseChar() != 'k' && capturedPiece == '.') {
                result -= (pieceValues[movingPiece.lowercaseChar()] ?: 0) / 3
            }
            return result
        }

        val best = moves.maxOf(::score)
        return moves.filter { score(it) == best }.random()
    }

    private fun pseudoLegalMoves(position: ChessPosition): List<ChessMove> {
        val board = position.board
        val white = position.whiteToMove
        val moves = ArrayList<ChessMove>(64)

        fun add(from: Int, to: Int) {
            if (to !in 0..63) return
            val piece = board[from]
            val target = board[to]
            if (target != '.' && target.isUpperCase() == white) return
            if (target.lowercaseChar() == 'k') return
            if (piece.lowercaseChar() == 'p' && (to / 8 == 0 || to / 8 == 7)) {
                promotionPieces.forEach { moves += ChessMove(from, to, it) }
            } else {
                moves += ChessMove(from, to)
            }
        }

        for (from in 0 until 64) {
            val piece = board[from]
            if (piece == '.' || piece.isUpperCase() != white) continue
            val row = from / 8
            val file = from % 8
            when (piece.lowercaseChar()) {
                'p' -> {
                    val step = if (white) -1 else 1
                    val oneRow = row + step
                    if (inside(oneRow, file)) {
                        val one = square(oneRow, file)
                        if (board[one] == '.') {
                            add(from, one)
                            val startRow = if (white) 6 else 1
                            val twoRow = row + step * 2
                            if (row == startRow && board[square(twoRow, file)] == '.') {
                                add(from, square(twoRow, file))
                            }
                        }
                        for (df in listOf(-1, 1)) {
                            val targetFile = file + df
                            if (!inside(oneRow, targetFile)) continue
                            val to = square(oneRow, targetFile)
                            val occupant = board[to]
                            if (occupant != '.' && occupant.isUpperCase() != white &&
                                occupant.lowercaseChar() != 'k'
                            ) {
                                add(from, to)
                            } else if (position.enPassantSquare == to) {
                                val capturedSquare = to + if (white) 8 else -8
                                val expectedPawn = if (white) 'p' else 'P'
                                if (capturedSquare in 0..63 && board[capturedSquare] == expectedPawn) {
                                    add(from, to)
                                }
                            }
                        }
                    }
                }
                'n' -> knightSteps.forEach { (dr, df) ->
                    val r = row + dr
                    val f = file + df
                    if (inside(r, f)) add(from, square(r, f))
                }
                'b' -> addSlidingMoves(board, from, row, file, bishopRays, white, moves)
                'r' -> addSlidingMoves(board, from, row, file, rookRays, white, moves)
                'q' -> addSlidingMoves(board, from, row, file, bishopRays + rookRays, white, moves)
                'k' -> {
                    kingSteps.forEach { (dr, df) ->
                        val r = row + dr
                        val f = file + df
                        if (inside(r, f)) add(from, square(r, f))
                    }
                    addCastlingMoves(position, from, moves)
                }
            }
        }
        return moves
    }

    private fun addSlidingMoves(
        board: List<Char>,
        from: Int,
        row: Int,
        file: Int,
        directions: List<Pair<Int, Int>>,
        white: Boolean,
        moves: MutableList<ChessMove>,
    ) {
        for ((dr, df) in directions) {
            var r = row + dr
            var f = file + df
            while (inside(r, f)) {
                val to = square(r, f)
                val target = board[to]
                if (target == '.') {
                    moves += ChessMove(from, to)
                } else {
                    if (target.isUpperCase() != white && target.lowercaseChar() != 'k') {
                        moves += ChessMove(from, to)
                    }
                    break
                }
                r += dr
                f += df
            }
        }
    }

    private fun addCastlingMoves(position: ChessPosition, from: Int, moves: MutableList<ChessMove>) {
        val white = position.whiteToMove
        val homeRow = if (white) 7 else 0
        val homeKing = square(homeRow, 4)
        if (from != homeKing) return
        val board = position.board
        val enemy = !white
        if (isSquareAttacked(board, homeKing, enemy)) return

        val kingSideRight = if (white) 'K' else 'k'
        val queenSideRight = if (white) 'Q' else 'q'
        val rook = if (white) 'R' else 'r'

        if (kingSideRight in position.castlingRights &&
            board[square(homeRow, 7)] == rook &&
            board[square(homeRow, 5)] == '.' &&
            board[square(homeRow, 6)] == '.' &&
            !isSquareAttacked(board, square(homeRow, 5), enemy) &&
            !isSquareAttacked(board, square(homeRow, 6), enemy)
        ) {
            moves += ChessMove(homeKing, square(homeRow, 6))
        }

        if (queenSideRight in position.castlingRights &&
            board[square(homeRow, 0)] == rook &&
            board[square(homeRow, 1)] == '.' &&
            board[square(homeRow, 2)] == '.' &&
            board[square(homeRow, 3)] == '.' &&
            !isSquareAttacked(board, square(homeRow, 3), enemy) &&
            !isSquareAttacked(board, square(homeRow, 2), enemy)
        ) {
            moves += ChessMove(homeKing, square(homeRow, 2))
        }
    }

    private fun applyUnchecked(position: ChessPosition, move: ChessMove): ChessPosition {
        val board = position.board.toMutableList()
        val moving = board[move.from]
        val destinationPiece = board[move.to]
        val white = position.whiteToMove
        val kind = moving.lowercaseChar()
        val isEnPassant = kind == 'p' &&
            position.enPassantSquare == move.to &&
            destinationPiece == '.' &&
            move.from % 8 != move.to % 8

        board[move.from] = '.'
        if (isEnPassant) {
            board[move.to + if (white) 8 else -8] = '.'
        }

        if (kind == 'k' && kotlin.math.abs(move.to % 8 - move.from % 8) == 2) {
            val row = move.from / 8
            if (move.to % 8 == 6) {
                board[square(row, 5)] = board[square(row, 7)]
                board[square(row, 7)] = '.'
            } else {
                board[square(row, 3)] = board[square(row, 0)]
                board[square(row, 0)] = '.'
            }
        }

        board[move.to] = move.promotion?.let {
            if (white) it.uppercaseChar() else it.lowercaseChar()
        } ?: moving

        var rights = position.castlingRights
        if (moving == 'K') rights = rights.filterNot { it == 'K' || it == 'Q' }
        if (moving == 'k') rights = rights.filterNot { it == 'k' || it == 'q' }
        rights = removeRookRight(rights, move.from)
        if (destinationPiece.lowercaseChar() == 'r') rights = removeRookRight(rights, move.to)

        val ep = if (kind == 'p' && kotlin.math.abs(move.to - move.from) == 16) {
            (move.from + move.to) / 2
        } else null
        val capture = destinationPiece != '.' || isEnPassant
        val halfmove = if (kind == 'p' || capture) 0 else position.halfmoveClock + 1

        return ChessPosition(
            board = board.toList(),
            whiteToMove = !white,
            castlingRights = rights,
            enPassantSquare = ep,
            halfmoveClock = halfmove,
            fullmoveNumber = position.fullmoveNumber + if (white) 0 else 1,
            repetitionHistory = emptyList(),
        )
    }

    private fun removeRookRight(rights: String, squareIndex: Int): String = when (squareIndex) {
        63 -> rights.replace("K", "")
        56 -> rights.replace("Q", "")
        7 -> rights.replace("k", "")
        0 -> rights.replace("q", "")
        else -> rights
    }

    private fun isSquareAttacked(board: List<Char>, target: Int, byWhite: Boolean): Boolean {
        val targetRow = target / 8
        val targetFile = target % 8

        // Pawn attacks.
        val pawnSourceRow = targetRow + if (byWhite) 1 else -1
        val attackingPawn = if (byWhite) 'P' else 'p'
        for (df in listOf(-1, 1)) {
            val sourceFile = targetFile + df
            if (inside(pawnSourceRow, sourceFile) &&
                board[square(pawnSourceRow, sourceFile)] == attackingPawn
            ) return true
        }

        // Knight attacks.
        val attackingKnight = if (byWhite) 'N' else 'n'
        for ((dr, df) in knightSteps) {
            val row = targetRow + dr
            val file = targetFile + df
            if (inside(row, file) && board[square(row, file)] == attackingKnight) return true
        }

        // Adjacent enemy king.
        val attackingKing = if (byWhite) 'K' else 'k'
        for ((dr, df) in kingSteps) {
            val row = targetRow + dr
            val file = targetFile + df
            if (inside(row, file) && board[square(row, file)] == attackingKing) return true
        }

        // Sliding attacks: stop at the first occupied square on each ray.
        for ((dr, df) in bishopRays + rookRays) {
            val diagonal = dr != 0 && df != 0
            var row = targetRow + dr
            var file = targetFile + df
            var distance = 1
            while (inside(row, file)) {
                val piece = board[square(row, file)]
                if (piece != '.') {
                    if (piece.isUpperCase() == byWhite) {
                        val kind = piece.lowercaseChar()
                        if (kind == 'q' ||
                            (distance == 1 && kind == 'k') ||
                            (diagonal && kind == 'b') ||
                            (!diagonal && kind == 'r')
                        ) return true
                    }
                    break
                }
                row += dr
                file += df
                distance++
            }
        }
        return false
    }

    private fun kingSquare(board: List<Char>, white: Boolean): Int {
        val king = board.indexOf(if (white) 'K' else 'k')
        check(king >= 0) { "Position is missing a king." }
        return king
    }

    private fun isInsufficientMaterial(board: List<Char>): Boolean {
        val material = board.withIndex().filter { (_, piece) ->
            piece != '.' && piece.lowercaseChar() != 'k'
        }
        if (material.isEmpty()) return true
        if (material.size == 1 && material[0].value.lowercaseChar() in listOf('b', 'n')) return true
        if (material.all { it.value.lowercaseChar() == 'b' }) {
            val colors = material.map { (index, _) -> (index / 8 + index % 8) % 2 }.toSet()
            return colors.size == 1
        }
        return false
    }

    /**
     * The en-passant field is included in a repetition key only when a legal
     * en-passant capture exists. This matches FIDE position identity.
     */
    private fun positionKey(position: ChessPosition): String {
        val epIsRelevant = position.enPassantSquare != null &&
            pseudoLegalMoves(position).any { move ->
                move.to == position.enPassantSquare &&
                    position.board[move.from].lowercaseChar() == 'p' &&
                    isLegalEnPassant(position, move)
            }
        return buildString {
            append(position.board.joinToString(""))
            append(if (position.whiteToMove) ":w:" else ":b:")
            append(position.castlingRights)
            append(':')
            append(if (epIsRelevant) position.enPassantSquare else "-")
        }
    }

    private fun isLegalEnPassant(position: ChessPosition, move: ChessMove): Boolean {
        val after = applyUnchecked(position, move)
        return !isSquareAttacked(after.board, kingSquare(after.board, position.whiteToMove), !position.whiteToMove)
    }

    private fun inside(row: Int, file: Int): Boolean = row in 0..7 && file in 0..7
    private fun square(row: Int, file: Int): Int = row * 8 + file
}
