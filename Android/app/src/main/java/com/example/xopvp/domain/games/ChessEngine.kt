package com.example.xopvp.domain.games

/**
 * Rules-complete, UI-independent chess position and move generator.
 * Board indices are rank-major from Black's back rank: 0 = a8 and 63 = h1.
 * White pieces use uppercase characters and Black pieces lowercase ones.
 */
data class ChessMove(val from: Int, val to: Int, val promotion: Char? = null)

/** Pure result of tapping a square on a chess board. */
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
    private val knightSteps = listOf(-17, -15, -10, -6, 6, 10, 15, 17)
    private val kingSteps = listOf(-9, -8, -7, -1, 1, 7, 8, 9)
    private val rookDirections = listOf(-8, -1, 1, 8)
    private val bishopDirections = listOf(-9, -7, 7, 9)
    private val pieceValues = mapOf('p' to 100, 'n' to 320, 'b' to 330, 'r' to 500, 'q' to 900, 'k' to 20_000)

    fun initialPosition(): ChessPosition = fromFen(START_FEN)

    fun fromFen(fen: String): ChessPosition {
        val fields = fen.trim().split(Regex("\\s+"))
        require(fields.size in 4..6) { "Invalid FEN field count." }
        val ranks = fields[0].split("/")
        require(ranks.size == 8) { "A chess FEN must contain eight ranks." }

        val board = MutableList(64) { '.' }
        ranks.forEachIndexed { row, rank ->
            var file = 0
            rank.forEach { token ->
                if (token in '1'..'8') {
                    file += token.digitToInt()
                } else {
                    require(token in "prnbqkPRNBQK" && file < 8) { "Invalid FEN piece placement." }
                    board[row * 8 + file] = token
                    file++
                }
            }
            require(file == 8) { "Each FEN rank must contain eight squares." }
        }

        val turn = fields[1]
        require(turn == "w" || turn == "b") { "Invalid FEN active color." }
        val rights = fields[2]
        require(rights == "-" || (rights.all { it in "KQkq" } && rights.toSet().size == rights.length)) {
            "Invalid FEN castling rights."
        }
        val enPassant = if (fields[3] == "-") null else parseSquare(fields[3])
        val halfmove = fields.getOrNull(4)?.toIntOrNull() ?: 0
        val fullmove = fields.getOrNull(5)?.toIntOrNull() ?: 1
        require(halfmove >= 0 && fullmove >= 1) { "Invalid FEN move counters." }
        require(board.count { it == 'K' } == 1 && board.count { it == 'k' } == 1) {
            "A chess position must contain exactly one king of each color."
        }

        val provisional = ChessPosition(
            board = board,
            whiteToMove = turn == "w",
            castlingRights = if (rights == "-") "" else rights,
            enPassantSquare = enPassant,
            halfmoveClock = halfmove,
            fullmoveNumber = fullmove,
            repetitionHistory = emptyList(),
        )
        return provisional.copy(repetitionHistory = listOf(positionKey(provisional)))
    }

    fun toFen(position: ChessPosition): String {
        val placement = (0 until 8).joinToString("/") { row ->
            val rank = StringBuilder()
            var empty = 0
            for (file in 0 until 8) {
                val piece = position.board[row * 8 + file]
                if (piece == '.') {
                    empty++
                } else {
                    if (empty > 0) {
                        rank.append(empty)
                        empty = 0
                    }
                    rank.append(piece)
                }
            }
            if (empty > 0) rank.append(empty)
            rank.toString()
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

    fun legalMoves(position: ChessPosition): List<ChessMove> =
        pseudoLegalMoves(position).filter { move ->
            val next = applyUnchecked(position, move)
            !isInCheck(next.board, position.whiteToMove)
        }

    fun legalMovesFrom(position: ChessPosition, square: Int): List<ChessMove> =
        legalMoves(position).filter { it.from == square }

    /**
     * Resolves one board tap consistently for local practice and online play.
     * A valid destination is handled before piece reselection, so captures and
     * promotion squares cannot be mistaken for a new selection. Invalid taps
     * deliberately preserve the current selection.
     */
    fun resolveSquareTap(
        position: ChessPosition,
        selectedSquare: Int?,
        tappedSquare: Int,
        availableMoves: List<ChessMove> = legalMoves(position),
    ): ChessTapResult {
        require(tappedSquare in 0..63) { "Invalid tapped square." }
        require(selectedSquare == null || selectedSquare in 0..63) { "Invalid selected square." }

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

    fun apply(position: ChessPosition, move: ChessMove): ChessPosition {
        val accepted = legalMoves(position).firstOrNull {
            it.from == move.from && it.to == move.to &&
                it.promotion == move.promotion?.lowercaseChar()
        } ?: throw IllegalArgumentException("Illegal chess move.")
        val next = applyUnchecked(position, accepted)
        return next.copy(repetitionHistory = position.repetitionHistory + positionKey(next))
    }

    fun applyUci(position: ChessPosition, uci: String): ChessPosition {
        require(uci.length in 4..5) { "Invalid UCI move." }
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
        return (8 - square[1].digitToInt()) * 8 + (square[0] - 'a')
    }

    fun squareName(index: Int): String {
        require(index in 0..63)
        return "${'a' + index % 8}${8 - index / 8}"
    }

    fun isInCheck(position: ChessPosition): Boolean =
        isInCheck(position.board, position.whiteToMove)

    fun status(position: ChessPosition): ChessGameStatus {
        val inCheck = isInCheck(position)
        val moves = legalMoves(position)
        if (moves.isEmpty()) {
            return if (inCheck) {
                ChessGameStatus(true, true, winnerIsWhite = !position.whiteToMove, reason = ChessEndReason.CHECKMATE)
            } else {
                ChessGameStatus(true, false, reason = ChessEndReason.STALEMATE)
            }
        }
        if (isInsufficientMaterial(position.board)) {
            return ChessGameStatus(true, inCheck, reason = ChessEndReason.INSUFFICIENT_MATERIAL)
        }
        val repetitions = position.repetitionHistory.count { it == positionKey(position) }
        if (position.halfmoveClock >= 150) {
            return ChessGameStatus(true, inCheck, reason = ChessEndReason.SEVENTY_FIVE_MOVE_RULE)
        }
        if (repetitions >= 5) {
            return ChessGameStatus(true, inCheck, reason = ChessEndReason.FIVEFOLD_REPETITION)
        }
        val claimable = when {
            position.halfmoveClock >= 100 -> ChessEndReason.FIFTY_MOVE_RULE
            repetitions >= 3 -> ChessEndReason.THREEFOLD_REPETITION
            else -> null
        }
        return ChessGameStatus(false, inCheck, claimableDrawReason = claimable)
    }

    /**
     * A modest practice opponent. In addition to captures and checks, it values
     * development and pawn progress. Randomizing equally scored moves prevents
     * the previous maxByOrNull tie behaviour from repeatedly bouncing the same
     * knight between its two earliest generated squares.
     */
    fun chooseComputerMove(position: ChessPosition): ChessMove? {
        val moves = legalMoves(position)
        if (moves.isEmpty()) return null

        fun positionalBonus(move: ChessMove): Int {
            val piece = position.board[move.from].lowercaseChar()
            val fromRow = move.from / 8
            val toRow = move.to / 8
            val toFile = move.to % 8
            val homeRow = if (position.whiteToMove) 7 else 0
            val centerDistance = kotlin.math.abs(toRow * 2 - 7) +
                kotlin.math.abs(toFile * 2 - 7)
            val centerBonus = (14 - centerDistance) / 2

            return when (piece) {
                'p' -> {
                    val advance = if (position.whiteToMove) fromRow - toRow else toRow - fromRow
                    advance * 4 + if (toFile in 2..5) 3 else 0
                }
                'n', 'b' -> when {
                    fromRow == homeRow && toRow != homeRow -> 18 + centerBonus
                    fromRow != homeRow && toRow == homeRow -> -22 + centerBonus
                    else -> centerBonus
                }
                'q' -> if (position.fullmoveNumber < 8 && fromRow == homeRow) -8 else centerBonus
                'r' -> if (position.fullmoveNumber < 8 && fromRow == homeRow) -8 else centerBonus
                'k' -> if (kotlin.math.abs(move.to % 8 - move.from % 8) == 2) 28 else {
                    if (position.fullmoveNumber < 8) -12 else centerBonus
                }
                else -> 0
            }
        }

        fun score(move: ChessMove): Int {
            val next = applyUnchecked(position, move)
            val captured = position.board[move.to].takeIf { it != '.' }
                ?: if (position.board[move.from].lowercaseChar() == 'p' &&
                    position.enPassantSquare == move.to
                ) 'p' else '.'
            val outcome = statusWithoutHistory(next)
            return (pieceValues[captured.lowercaseChar()] ?: 0) +
                (if (move.promotion != null) (pieceValues[move.promotion] ?: 0) else 0) +
                (if (isInCheck(next.board, next.whiteToMove)) 35 else 0) +
                (if (outcome.reason == ChessEndReason.CHECKMATE) 100_000 else 0) +
                positionalBonus(move)
        }

        val bestScore = moves.maxOf(::score)
        return moves.filter { score(it) == bestScore }.random()
    }

    private fun statusWithoutHistory(position: ChessPosition): ChessGameStatus {
        val check = isInCheck(position)
        val moves = legalMoves(position)
        if (moves.isEmpty()) {
            return if (check) ChessGameStatus(true, true, !position.whiteToMove, ChessEndReason.CHECKMATE)
            else ChessGameStatus(true, false, reason = ChessEndReason.STALEMATE)
        }
        if (isInsufficientMaterial(position.board)) return ChessGameStatus(true, check, reason = ChessEndReason.INSUFFICIENT_MATERIAL)
        if (position.halfmoveClock >= 150) return ChessGameStatus(true, check, reason = ChessEndReason.SEVENTY_FIVE_MOVE_RULE)
        return ChessGameStatus(false, check)
    }

    private fun pseudoLegalMoves(position: ChessPosition): List<ChessMove> {
        val board = position.board
        val moves = ArrayList<ChessMove>(64)
        val white = position.whiteToMove

        fun addMove(from: Int, to: Int) {
            if (to !in 0..63) return
            val target = board[to]
            if (target != '.' && target.isUpperCase() == white) return
            if (target.lowercaseChar() == 'k') return
            val targetRow = to / 8
            if (board[from].lowercaseChar() == 'p' && (targetRow == 0 || targetRow == 7)) {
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
                    val direction = if (white) -1 else 1
                    val nextRow = row + direction
                    if (nextRow in 0..7) {
                        val forward = nextRow * 8 + file
                        if (board[forward] == '.') {
                            addMove(from, forward)
                            val startingRow = if (white) 6 else 1
                            val doubleRow = row + direction * 2
                            if (row == startingRow && board[doubleRow * 8 + file] == '.') {
                                addMove(from, doubleRow * 8 + file)
                            }
                        }
                        for (fileDelta in listOf(-1, 1)) {
                            val targetFile = file + fileDelta
                            if (targetFile !in 0..7) continue
                            val target = nextRow * 8 + targetFile
                            if (board[target] != '.' && board[target].isUpperCase() != white) {
                                addMove(from, target)
                            } else if (position.enPassantSquare == target) {
                                moves += ChessMove(from, target)
                            }
                        }
                    }
                }
                'n' -> {
                    for (step in knightSteps) {
                        val to = from + step
                        if (to !in 0..63) continue
                        if (kotlin.math.abs(to / 8 - row) + kotlin.math.abs(to % 8 - file) == 3 &&
                            to / 8 != row && to % 8 != file
                        ) addMove(from, to)
                    }
                }
                'b', 'r', 'q' -> {
                    val directions = when (piece.lowercaseChar()) {
                        'b' -> bishopDirections
                        'r' -> rookDirections
                        else -> bishopDirections + rookDirections
                    }
                    for (direction in directions) {
                        val (dr, df) = directionToDelta(direction)
                        var r = row + dr
                        var f = file + df
                        while (r in 0..7 && f in 0..7) {
                            val to = r * 8 + f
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
                'k' -> {
                    for (step in kingSteps) {
                        val to = from + step
                        if (to !in 0..63) continue
                        if (kotlin.math.abs(to / 8 - row) <= 1 &&
                            kotlin.math.abs(to % 8 - file) <= 1
                        ) addMove(from, to)
                    }
                    addCastlingMoves(position, from, moves)
                }
            }
        }
        return moves
    }

    private fun addCastlingMoves(position: ChessPosition, from: Int, moves: MutableList<ChessMove>) {
        val white = position.whiteToMove
        val home = if (white) 60 else 4
        if (from != home || isInCheck(position.board, white)) return
        val board = position.board
        val enemyIsWhite = !white

        if (position.castlingRights.contains(if (white) 'K' else 'k') &&
            board[home + 1] == '.' && board[home + 2] == '.' &&
            board[home + 3] == (if (white) 'R' else 'r') &&
            !isSquareAttacked(board, home + 1, enemyIsWhite) &&
            !isSquareAttacked(board, home + 2, enemyIsWhite)
        ) moves += ChessMove(home, home + 2)

        if (position.castlingRights.contains(if (white) 'Q' else 'q') &&
            board[home - 1] == '.' && board[home - 2] == '.' && board[home - 3] == '.' &&
            board[home - 4] == (if (white) 'R' else 'r') &&
            !isSquareAttacked(board, home - 1, enemyIsWhite) &&
            !isSquareAttacked(board, home - 2, enemyIsWhite)
        ) moves += ChessMove(home, home - 2)
    }

    private fun directionToDelta(direction: Int): Pair<Int, Int> = when (direction) {
        -8 -> -1 to 0
        8 -> 1 to 0
        -1 -> 0 to -1
        1 -> 0 to 1
        -9 -> -1 to -1
        -7 -> -1 to 1
        7 -> 1 to -1
        9 -> 1 to 1
        else -> error("Unsupported chess direction.")
    }

    private fun applyUnchecked(position: ChessPosition, move: ChessMove): ChessPosition {
        val board = position.board.toMutableList()
        val piece = board[move.from]
        val captured = board[move.to]
        val white = position.whiteToMove
        val pieceType = piece.lowercaseChar()
        var rights = position.castlingRights

        board[move.from] = '.'
        if (pieceType == 'p' && position.enPassantSquare == move.to &&
            captured == '.' && move.from % 8 != move.to % 8
        ) board[move.to + (if (white) 8 else -8)] = '.'

        if (pieceType == 'k' && kotlin.math.abs(move.to % 8 - move.from % 8) == 2) {
            val rowStart = (move.from / 8) * 8
            if (move.to % 8 == 6) {
                board[rowStart + 5] = board[rowStart + 7]
                board[rowStart + 7] = '.'
            } else {
                board[rowStart + 3] = board[rowStart]
                board[rowStart] = '.'
            }
        }
        board[move.to] = if (move.promotion != null) {
            if (white) move.promotion.uppercaseChar() else move.promotion.lowercaseChar()
        } else piece

        if (piece == 'K') rights = rights.filterNot { it == 'K' || it == 'Q' }
        if (piece == 'k') rights = rights.filterNot { it == 'k' || it == 'q' }
        rights = removeRookRight(rights, move.from)
        if (captured.lowercaseChar() == 'r') rights = removeRookRight(rights, move.to)

        val enPassant = if (pieceType == 'p' && kotlin.math.abs(move.to - move.from) == 16) {
            (move.from + move.to) / 2
        } else null
        val halfmove = if (pieceType == 'p' || captured != '.' ||
            (pieceType == 'p' && position.enPassantSquare == move.to)
        ) 0 else position.halfmoveClock + 1
        return ChessPosition(
            board = board,
            whiteToMove = !white,
            castlingRights = rights,
            enPassantSquare = enPassant,
            halfmoveClock = halfmove,
            fullmoveNumber = position.fullmoveNumber + (if (white) 0 else 1),
            repetitionHistory = emptyList(),
        )
    }

    private fun removeRookRight(rights: String, square: Int): String = when (square) {
        63 -> rights.replace("K", "")
        56 -> rights.replace("Q", "")
        7 -> rights.replace("k", "")
        0 -> rights.replace("q", "")
        else -> rights
    }

    private fun isInCheck(board: List<Char>, white: Boolean): Boolean {
        val king = if (white) 'K' else 'k'
        val kingSquare = board.indexOf(king)
        return kingSquare < 0 || isSquareAttacked(board, kingSquare, !white)
    }

    private fun isSquareAttacked(board: List<Char>, target: Int, byWhite: Boolean): Boolean {
        val row = target / 8
        val file = target % 8
        val pawnRow = row + if (byWhite) 1 else -1
        if (pawnRow in 0..7) {
            for (df in listOf(-1, 1)) {
                val pawnFile = file + df
                if (pawnFile in 0..7) {
                    if (board[pawnRow * 8 + pawnFile] == (if (byWhite) 'P' else 'p')) return true
                }
            }
        }

        for ((dr, df) in listOf(
            -2 to -1, -2 to 1, -1 to -2, -1 to 2,
            1 to -2, 1 to 2, 2 to -1, 2 to 1,
        )) {
            val r = row + dr
            val f = file + df
            if (r in 0..7 && f in 0..7) {
                if (board[r * 8 + f] == (if (byWhite) 'N' else 'n')) return true
            }
        }

        val rayDirections = bishopDirections.map(::directionToDelta) + rookDirections.map(::directionToDelta)
        for ((dr, df) in rayDirections) {
            var r = row + dr
            var f = file + df
            var distance = 1
            while (r in 0..7 && f in 0..7) {
                val piece = board[r * 8 + f]
                if (piece != '.') {
                    if (piece.isUpperCase() == byWhite) {
                        val kind = piece.lowercaseChar()
                        if (kind == 'q' || (distance == 1 && kind == 'k') ||
                            (if (kotlin.math.abs(dr) == kotlin.math.abs(df)) kind == 'b' else kind == 'r')
                        ) return true
                    }
                    break
                }
                r += dr
                f += df
                distance++
            }
        }
        return false
    }

    private fun isInsufficientMaterial(board: List<Char>): Boolean {
        val material = board.withIndex().filter { (_, piece) -> piece != '.' && piece.lowercaseChar() != 'k' }
        if (material.isEmpty()) return true
        if (material.size == 1 && material[0].value.lowercaseChar() in listOf('b', 'n')) return true
        if (material.all { it.value.lowercaseChar() == 'b' }) {
            val squareColors = material.map { (index, _) -> (index / 8 + index % 8) % 2 }.toSet()
            return squareColors.size == 1
        }
        return false
    }

    private fun positionKey(position: ChessPosition): String =
        position.board.joinToString("") +
            "|" + (if (position.whiteToMove) "w" else "b") +
            "|" + position.castlingRights +
            "|" + (if (position.enPassantSquare != null && legalMoves(position).any { move ->
                position.board[move.from].lowercaseChar() == 'p' &&
                    move.to == position.enPassantSquare && move.from % 8 != move.to % 8
            }) position.enPassantSquare.toString() else "-")
}
