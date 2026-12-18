package com.example.xopvp.domain.games.trix

import kotlin.random.Random
import kotlin.math.pow

enum class TrixSuit(val symbol: String, val isRed: Boolean) {
    HEARTS("♥", true), DIAMONDS("♦", true), CLUBS("♣", false), SPADES("♠", false),
}

data class TrixCard(val suit: TrixSuit, val rank: Int) {
    init { require(rank in 2..14) }
    val key: String get() = "${suit.name}:$rank"
    val label: String get() = when (rank) {
        11 -> "J"
        12 -> "Q"
        13 -> "K"
        14 -> "A"
        else -> rank.toString()
    }
    val display: String get() = "$label${suit.symbol}"
}

enum class TrixContract(val id: String, val arabic: String, val english: String) {
    KING_HEARTS("king_hearts", "شيخ الكبة", "King of Hearts"),
    QUEENS("queens", "بنات", "Queens"),
    DIAMONDS("diamonds", "ديناري", "Diamonds"),
    TRICKS("tricks", "لطوش", "Tricks"),
    TRIX("trix", "تركس", "Trix"),
}

enum class TrixStatus { SELECTING, DOUBLING, PLAYING, TRICK_REVEAL, GAME_OVER }

data class TrixPlayer(
    val name: String,
    val hand: List<TrixCard>,
    val score: Int = 0,
    val tricksWon: Int = 0,
    val finishPlace: Int? = null,
    val cardsRemaining: Int? = null,
    val botControlled: Boolean = false,
)

data class TrixPlay(val playerIndex: Int, val card: TrixCard)

data class TrixTrick(
    val number: Int,
    val leadSuit: TrixSuit,
    val plays: List<TrixPlay>,
    val winnerIndex: Int,
    val scoreDelta: Int,
    val bonusScores: Map<Int, Int> = emptyMap(),
)

data class TrixState(
    val players: List<TrixPlayer>,
    val kingdom: Int,
    val firstKingIndex: Int,
    val kingIndex: Int,
    val currentTurn: Int,
    val contract: TrixContract?,
    val usedContracts: Set<TrixContract>,
    val status: TrixStatus,
    val deadlineAt: Long,
    val trickPlays: List<TrixPlay>,
    val trickHistory: List<TrixTrick>,
    val trixBoard: Map<TrixSuit, Set<Int>>,
    val placements: List<Int>,
    val doubledCards: Map<String, Int>,
    val completedContract: TrixContract? = null,
    val lastPlay: TrixPlay? = null,
    val winnerIndex: Int? = null,
    val doublePending: Set<Int> = emptySet(),
    val passes: List<Int> = List(4) { 0 },
    val lastPassSeat: Int? = null,
)

object TrixEngine {
    const val TURN_TIMEOUT_MS = 15_000L
    const val TRICK_REVEAL_MS = 1_800L
    // Turns advance in physical order: right (+1), top (+2), then left (+3).
    const val TURN_DIRECTION = "right"
    val contracts = TrixContract.entries

    /**
     * One net counter for the active kingdom: penalties on tricks won by this seat,
     * plus compensation earned when another player takes a card this seat doubled.
     * Null means the seat has not had a scored event in the active negative kingdom.
     */
    fun contractNetScore(state: TrixState, playerIndex: Int): Int? {
        if (playerIndex !in state.players.indices) return null
        if (state.contract == null || state.contract == TrixContract.TRIX) return null

        val hasScoredEvent = state.trickHistory.any { trick ->
            (trick.winnerIndex == playerIndex && trick.scoreDelta != 0) ||
                (trick.bonusScores[playerIndex] ?: 0) != 0
        }
        if (!hasScoredEvent) return null

        return state.trickHistory.sumOf { trick ->
            (if (trick.winnerIndex == playerIndex) trick.scoreDelta else 0) +
                (trick.bonusScores[playerIndex] ?: 0)
        }
    }

    private val suits = listOf(TrixSuit.SPADES, TrixSuit.HEARTS, TrixSuit.DIAMONDS, TrixSuit.CLUBS)
    private val handSuitOrder = listOf(TrixSuit.HEARTS, TrixSuit.SPADES, TrixSuit.DIAMONDS, TrixSuit.CLUBS)
    private val finishPoints = listOf(200, 150, 100, 50)

    fun deck(): List<TrixCard> = suits.flatMap { suit -> (2..14).map { rank -> TrixCard(suit, rank) } }

    fun newGame(
        names: List<String> = listOf("أنت", "سامي", "ليلى", "عمر"),
        random: Random = Random.Default,
        now: Long = System.currentTimeMillis(),
    ): TrixState {
        require(names.size == 4) { "trix-requires-four-players" }
        val hands = deal(random)
        val firstKing = hands.indexOfFirst { hand ->
            hand.any { it.suit == TrixSuit.HEARTS && it.rank == 7 }
        }
        return TrixState(
            players = names.mapIndexed { index, name ->
                TrixPlayer(name = name, hand = sorted(hands[index]))
            },
            kingdom = 0,
            firstKingIndex = firstKing,
            kingIndex = firstKing,
            currentTurn = firstKing,
            contract = null,
            usedContracts = emptySet(),
            status = TrixStatus.SELECTING,
            deadlineAt = now + TURN_TIMEOUT_MS,
            trickPlays = emptyList(),
            trickHistory = emptyList(),
            trixBoard = suits.associateWith { emptySet() },
            placements = emptyList(),
            doubledCards = emptyMap(),
        )
    }

    private fun deal(random: Random): List<List<TrixCard>> {
        val shuffled = deck().shuffled(random)
        return List(4) { seat -> shuffled.filterIndexed { index, _ -> index % 4 == seat } }
    }

    private fun sorted(cards: List<TrixCard>): List<TrixCard> =
        cards.sortedWith(
            compareBy<TrixCard> { handSuitOrder.indexOf(it.suit) }
                .thenByDescending { it.rank },
        )

    fun selectContract(
        state: TrixState,
        playerIndex: Int,
        contract: TrixContract,
        now: Long = System.currentTimeMillis(),
    ): TrixState {
        require(state.status == TrixStatus.SELECTING) { "trix-not-selecting" }
        require(playerIndex == state.kingIndex && playerIndex == state.currentTurn) { "not-king-turn" }
        require(contract !in state.usedContracts) { "trix-contract-already-used" }
        val pending = state.players.indices.filter { seat ->
            eligibleDoubleCards(contract, state.players[seat].hand).isNotEmpty()
        }.toSet()
        val selected = state.copy(
            contract = contract,
            status = if (pending.isEmpty()) TrixStatus.PLAYING else TrixStatus.DOUBLING,
            currentTurn = state.kingIndex,
            trickPlays = emptyList(),
            trickHistory = emptyList(),
            trixBoard = suits.associateWith { emptySet() },
            placements = emptyList(),
            doubledCards = emptyMap(),
            doublePending = pending,
            passes = List(4) { 0 },
            lastPassSeat = null,
            completedContract = null,
            deadlineAt = now + TURN_TIMEOUT_MS,
        )
        return if (selected.status == TrixStatus.PLAYING && contract == TrixContract.TRIX) {
            autoPassToNextPlayable(selected, state.kingIndex, now, includeFromPlayer = true)
        } else selected
    }

    fun legalCards(state: TrixState, playerIndex: Int = state.currentTurn): List<TrixCard> {
        val player = state.players.getOrNull(playerIndex) ?: return emptyList()
        val contract = state.contract ?: return emptyList()
        if (state.status != TrixStatus.PLAYING) return emptyList()
        if (contract == TrixContract.TRIX) {
            return player.hand.filter { card ->
                val lane = state.trixBoard[card.suit].orEmpty()
                if (lane.isEmpty()) {
                    // A suit is opened only by its Jack.
                    card.rank == 11
                } else {
                    // Once opened, only the immediate card at either end of
                    // the continuous sequence may be placed.
                    card.rank == (lane.minOrNull() ?: return@filter false) - 1 ||
                        card.rank == (lane.maxOrNull() ?: return@filter false) + 1
                }
            }
        }
        val leadSuit = state.trickPlays.firstOrNull()?.card?.suit ?: return player.hand
        val matching = player.hand.filter { it.suit == leadSuit }
        return matching.ifEmpty { player.hand }
    }

    private fun eligibleDoubleCards(contract: TrixContract?, hand: List<TrixCard>): List<TrixCard> =
        hand.filter { card ->
            (contract == TrixContract.KING_HEARTS && card.suit == TrixSuit.HEARTS && card.rank == 13) ||
                (contract == TrixContract.QUEENS && card.rank == 12)
        }

    fun eligibleDoubleCards(state: TrixState, playerIndex: Int): List<TrixCard> {
        if (state.status != TrixStatus.DOUBLING || playerIndex !in state.doublePending) return emptyList()
        return eligibleDoubleCards(state.contract, state.players.getOrNull(playerIndex)?.hand.orEmpty())
            .filter { it.key !in state.doubledCards }
    }

    fun resolveDoubling(
        state: TrixState,
        playerIndex: Int,
        selectedCards: List<TrixCard>,
        now: Long = System.currentTimeMillis(),
    ): TrixState {
        require(state.status == TrixStatus.DOUBLING) { "trix-not-doubling" }
        require(playerIndex in state.doublePending) { "double-decision-not-pending" }
        require(selectedCards.distinctBy { it.key }.size == selectedCards.size) { "duplicate-double-card" }
        val eligible = eligibleDoubleCards(state, playerIndex).toSet()
        require(selectedCards.all { it in eligible }) { "card-cannot-be-doubled" }
        val revealed = selectedCards.associate { it.key to playerIndex }
        val pending = state.doublePending - playerIndex
        val resolved = state.copy(
            doubledCards = state.doubledCards + revealed,
            doublePending = pending,
            status = if (pending.isEmpty()) TrixStatus.PLAYING else TrixStatus.DOUBLING,
            currentTurn = state.kingIndex,
            deadlineAt = if (pending.isEmpty()) now + TURN_TIMEOUT_MS else state.deadlineAt,
        )
        return if (pending.isEmpty() && resolved.contract == TrixContract.TRIX) {
            autoPassToNextPlayable(resolved, resolved.kingIndex, now, includeFromPlayer = true)
        } else resolved
    }

    fun expireDoubling(state: TrixState, now: Long = System.currentTimeMillis()): TrixState {
        if (state.status != TrixStatus.DOUBLING) return state
        val resumed = state.copy(
            status = TrixStatus.PLAYING,
            doublePending = emptySet(),
            currentTurn = state.kingIndex,
            deadlineAt = now + TURN_TIMEOUT_MS,
        )
        return if (resumed.contract == TrixContract.TRIX) {
            autoPassToNextPlayable(resumed, resumed.kingIndex, now, includeFromPlayer = true)
        } else resumed
    }

    fun doubleCard(state: TrixState, playerIndex: Int, card: TrixCard): TrixState {
        require(state.status == TrixStatus.DOUBLING) { "trix-not-doubling" }
        return resolveDoubling(state, playerIndex, listOf(card))
    }

    fun playCard(
        state: TrixState,
        playerIndex: Int,
        card: TrixCard,
        now: Long = System.currentTimeMillis(),
        random: Random = Random.Default,
    ): TrixState {
        require(state.status == TrixStatus.PLAYING) { "trix-not-playing" }
        require(playerIndex == state.currentTurn) { "not-your-turn" }
        require(card in state.players[playerIndex].hand) { "card-not-in-hand" }
        require(card in legalCards(state, playerIndex)) { "illegal-trix-card" }

        val players = state.players.toMutableList()
        players[playerIndex] = players[playerIndex].copy(hand = players[playerIndex].hand - card)
        val play = TrixPlay(playerIndex, card)
        val base = state.copy(
            players = players,
            lastPlay = play,
            deadlineAt = now + TURN_TIMEOUT_MS,
        )

        if (state.contract == TrixContract.TRIX) {
            val board = state.trixBoard.toMutableMap()
            board[card.suit] = board[card.suit].orEmpty() + card.rank
            var placements = state.placements
            val updatedPlayers = base.players.toMutableList()
            if (updatedPlayers[playerIndex].hand.isEmpty() && playerIndex !in placements) {
                placements = placements + playerIndex
                updatedPlayers[playerIndex] = updatedPlayers[playerIndex].copy(
                    finishPlace = placements.size,
                    score = updatedPlayers[playerIndex].score + finishPoints[placements.size - 1],
                )
            }
            val moved = base.copy(
                players = updatedPlayers,
                trixBoard = board,
                placements = placements,
                currentTurn = nextActivePlayer(updatedPlayers, playerIndex),
                deadlineAt = now + TURN_TIMEOUT_MS,
            )
            return if (placements.size == 4) {
                moved.copy(
                    status = TrixStatus.TRICK_REVEAL,
                    currentTurn = playerIndex,
                    trickPlays = listOf(play),
                    deadlineAt = now + TRICK_REVEAL_MS,
                )
            } else autoPassToNextPlayable(moved, playerIndex, now)
        }

        val plays = state.trickPlays + play
        if (plays.size < 4) {
            return base.copy(
                trickPlays = plays,
                currentTurn = nextSeatToRight(playerIndex),
                deadlineAt = now + TURN_TIMEOUT_MS,
            )
        }

        val scored = scoreTrick(base.copy(trickPlays = plays), plays)
        val winner = scored.first
        // Keep all four cards on the felt for a visible reveal before clearing the trick.
        return scored.second.copy(
            trickPlays = plays,
            currentTurn = winner,
            status = TrixStatus.TRICK_REVEAL,
            deadlineAt = now + TRICK_REVEAL_MS,
        )
    }

    private fun autoPassToNextPlayable(
        source: TrixState,
        fromPlayer: Int,
        now: Long,
        includeFromPlayer: Boolean = false,
    ): TrixState {
        var current = if (
            includeFromPlayer && source.players.getOrNull(fromPlayer)?.hand?.isNotEmpty() == true
        ) fromPlayer else nextActivePlayer(source.players, fromPlayer)
        var passes = source.passes
        var lastPassSeat = source.lastPassSeat
        val seen = mutableSetOf<Int>()
        while (current in 0..3 && seen.add(current)) {
            val probe = source.copy(currentTurn = current, passes = passes, lastPassSeat = lastPassSeat)
            if (legalCards(probe, current).isNotEmpty()) {
                return source.copy(
                    currentTurn = current,
                    passes = passes,
                    lastPassSeat = lastPassSeat,
                    deadlineAt = now + TURN_TIMEOUT_MS,
                )
            }
            passes = passes.toMutableList().also { it[current] = (it[current] + 1) }
            lastPassSeat = current
            current = nextActivePlayer(source.players, current)
        }
        return source.copy(
            currentTurn = current,
            passes = passes,
            lastPassSeat = lastPassSeat,
            deadlineAt = now + TURN_TIMEOUT_MS,
        )
    }

    fun pass(
        state: TrixState,
        playerIndex: Int,
        now: Long = System.currentTimeMillis(),
    ): TrixState {
        require(state.status == TrixStatus.PLAYING && state.contract == TrixContract.TRIX) {
            "trix-pass-not-allowed"
        }
        require(playerIndex == state.currentTurn) { "not-your-turn" }
        require(legalCards(state, playerIndex).isEmpty()) { "playable-card-available" }
        val passes = state.passes.toMutableList().also { it[playerIndex] = it[playerIndex] + 1 }
        return autoPassToNextPlayable(
            state.copy(passes = passes, lastPassSeat = playerIndex),
            playerIndex,
            now,
        )
    }

    private fun nextActivePlayer(players: List<TrixPlayer>, from: Int): Int {
        for (offset in 1..4) {
            val seat = (from + offset) % 4
            if (players[seat].hand.isNotEmpty()) return seat
        }
        return -1
    }

    private fun scoreTrick(state: TrixState, plays: List<TrixPlay>): Pair<Int, TrixState> {
        val lead = plays.first().card.suit
        val winner = plays.filter { it.card.suit == lead }.maxBy { it.card.rank }.playerIndex
        val players = state.players.toMutableList()
        players[winner] = players[winner].copy(tricksWon = players[winner].tricksWon + 1)
        var scoreDelta = 0
        val bonusScores = mutableMapOf<Int, Int>()
        if (state.contract == TrixContract.TRICKS) {
            scoreDelta = -15
            players[winner] = players[winner].copy(score = players[winner].score - 15)
        } else {
            plays.forEach { played ->
                val card = played.card
                val penalty = when {
                    state.contract == TrixContract.KING_HEARTS &&
                        card.suit == TrixSuit.HEARTS && card.rank == 13 -> -75
                    state.contract == TrixContract.QUEENS && card.rank == 12 -> -25
                    state.contract == TrixContract.DIAMONDS && card.suit == TrixSuit.DIAMONDS -> -10
                    else -> 0
                }
                if (penalty != 0) {
                    val doubler = state.doubledCards[card.key]
                    val leadPlayer = plays.first().playerIndex
                    if (doubler != null) {
                        // If the doubler takes their own card after another player opens the suit,
                        // that opening player gets the card's original value. Otherwise, a different
                        // taker compensates the doubler as usual.
                        val compensationPlayer = if (winner == doubler) {
                            leadPlayer.takeIf { it != doubler }
                        } else {
                            doubler
                        }
                        if (compensationPlayer != null) {
                            val compensation = kotlin.math.abs(penalty)
                            players[compensationPlayer] = players[compensationPlayer].copy(
                                score = players[compensationPlayer].score + compensation,
                            )
                            bonusScores[compensationPlayer] =
                                (bonusScores[compensationPlayer] ?: 0) + compensation
                        }
                    }
                    val selfLedAndTaken = doubler != null &&
                        doubler == winner && leadPlayer == doubler
                    val actualPenalty = if (doubler != null && !selfLedAndTaken) {
                        penalty * 2
                    } else {
                        penalty
                    }
                    players[winner] = players[winner].copy(score = players[winner].score + actualPenalty)
                    scoreDelta += actualPenalty
                }
            }
        }
        val trick = TrixTrick(
            number = state.trickHistory.size + 1,
            leadSuit = lead,
            plays = plays,
            winnerIndex = winner,
            scoreDelta = scoreDelta,
            bonusScores = bonusScores,
        )
        return winner to state.copy(players = players, trickHistory = state.trickHistory + trick)
    }

    private fun isContractCompleteAfterTrick(state: TrixState): Boolean {
        val playedCards = state.trickHistory.flatMap { it.plays }.map { it.card }
        return when (state.contract) {
            TrixContract.KING_HEARTS ->
                playedCards.any { it.suit == TrixSuit.HEARTS && it.rank == 13 }
            TrixContract.QUEENS -> playedCards.count { it.rank == 12 } >= 4
            TrixContract.DIAMONDS -> playedCards.count { it.suit == TrixSuit.DIAMONDS } >= 13
            TrixContract.TRICKS -> state.trickHistory.size >= 13
            TrixContract.TRIX, null -> false
        }
    }

    // The next physical seat clockwise is on the local player's right.
    private fun nextSeatToRight(seat: Int): Int = (seat + 1) % 4

    private fun finishContract(state: TrixState, now: Long, random: Random): TrixState {
        val completed = state.contract ?: return state
        val used = state.usedContracts + completed
        if (used.size < TrixContract.entries.size) {
            val hands = deal(random)
            val newPlayers = state.players.mapIndexed { index, player ->
                player.copy(hand = sorted(hands[index]), tricksWon = 0, finishPlace = null)
            }
            return state.copy(
                players = newPlayers,
                contract = null,
                status = TrixStatus.SELECTING,
                usedContracts = used,
                currentTurn = state.kingIndex,
                trickPlays = emptyList(),
                trickHistory = emptyList(),
                trixBoard = suits.associateWith { emptySet() },
                placements = emptyList(),
                doubledCards = emptyMap(),
                doublePending = emptySet(),
                passes = List(4) { 0 },
                lastPassSeat = null,
                completedContract = completed,
                deadlineAt = now + TURN_TIMEOUT_MS,
            )
        }
        if (state.kingdom >= 3) {
            val winner = state.players.indices.maxByOrNull { state.players[it].score }
            return state.copy(
                contract = null,
                status = TrixStatus.GAME_OVER,
                usedContracts = used,
                completedContract = completed,
                winnerIndex = winner,
                deadlineAt = 0L,
            )
        }

        val nextKingdom = state.kingdom + 1
        val hands = deal(random)
        val newPlayers = state.players.mapIndexed { index, player ->
            player.copy(hand = sorted(hands[index]), tricksWon = 0, finishPlace = null)
        }
        val nextKing = (state.firstKingIndex - nextKingdom + 4) % 4
        return state.copy(
            players = newPlayers,
            kingdom = nextKingdom,
            kingIndex = nextKing,
            currentTurn = nextKing,
            contract = null,
            usedContracts = emptySet(),
            status = TrixStatus.SELECTING,
            trickPlays = emptyList(),
            trickHistory = emptyList(),
            trixBoard = suits.associateWith { emptySet() },
            placements = emptyList(),
            doubledCards = emptyMap(),
            doublePending = emptySet(),
            passes = List(4) { 0 },
            lastPassSeat = null,
            completedContract = completed,
            deadlineAt = now + TURN_TIMEOUT_MS,
        )
    }

    /**
     * Evaluates the bot's own hand before naming a kingdom contract.
     * Estimates the penalty exposure for negative contracts and the likely
     * finishing reward for Trix, then chooses the best unused contract.
     */
    fun chooseBotContract(state: TrixState, playerIndex: Int = state.kingIndex): TrixContract? {
        val hand = state.players.getOrNull(playerIndex)?.hand ?: return null
        fun count(predicate: (TrixCard) -> Boolean) = hand.count(predicate)
        fun high(suit: TrixSuit? = null) = count { (suit == null || it.suit == suit) && it.rank >= 11 }
        val suitLengths = TrixSuit.entries.associateWith { suit -> count { it.suit == suit } }
        val hearts = count { it.suit == TrixSuit.HEARTS }
        val diamonds = hand.filter { it.suit == TrixSuit.DIAMONDS }
        val queens = hand.filter { it.rank == 12 }
        val hasKingOfHearts = hand.any { it.suit == TrixSuit.HEARTS && it.rank == 13 }
        val highCards = hand.sumOf { (it.rank - 10).coerceAtLeast(0) }
        val controls = TrixSuit.entries.sumOf { suit ->
            hand.filter { it.suit == suit }.count { it.rank >= 12 } * 1.7
        }
        val longSuitRisk = suitLengths.values.sumOf { (it - 3).coerceAtLeast(0) * 1.8 }
        val shortSuitRelief = suitLengths.values.sumOf { length ->
            when (length) { 0 -> 3.0; 1 -> 1.8; 2 -> 0.7; else -> 0.0 }
        }
        val queenExposure = queens.sumOf { queen ->
            val length = (suitLengths[queen.suit] ?: 0).coerceAtLeast(1)
            13.0 + (length - 2).coerceAtLeast(0) * 2.4 -
                when (length) { 1 -> 3.5; 2 -> 1.5; else -> 0.0 }
        }
        val diamondExposure = diamonds.sumOf { card ->
            2.1 + (card.rank - 7).coerceAtLeast(0) * 0.42 +
                ((suitLengths[TrixSuit.DIAMONDS] ?: 0) - 3).coerceAtLeast(0) * 0.9
        }
        val heartKingExposure = if (hasKingOfHearts) {
            48.0 + hearts * 1.4 + high(TrixSuit.HEARTS) * 4.2
        } else hearts * 0.35 + high(TrixSuit.HEARTS) * 1.2
        val jacks = count { it.rank == 11 }
        val nearJackCards = count { it.rank == 10 || it.rank == 12 }
        val adjacentPairs = hand.count { card ->
            hand.any { other -> other.suit == card.suit && kotlin.math.abs(other.rank - card.rank) == 1 }
        } / 2.0
        val trixPotential = jacks * 19.0 + nearJackCards * 3.8 + adjacentPairs * 2.8 +
            controls * 1.1 + shortSuitRelief * 0.45
        val expectedTrixReward = minOf(195.0, 55.0 + trixPotential * 1.35)
        val estimates = mapOf(
            TrixContract.KING_HEARTS to heartKingExposure,
            TrixContract.QUEENS to queenExposure + highCards * 0.35 - shortSuitRelief * 0.3,
            TrixContract.DIAMONDS to diamondExposure - shortSuitRelief * 0.18,
            TrixContract.TRICKS to highCards * 2.15 + controls * 1.8 + longSuitRisk - shortSuitRelief * 0.2,
            TrixContract.TRIX to 125.0 - expectedTrixReward,
        )
        return contracts.filterNot { it in state.usedContracts }
            .minByOrNull { estimates[it] ?: Double.MAX_VALUE }
    }

    fun applyTimeout(
        state: TrixState,
        now: Long = System.currentTimeMillis(),
        random: Random = Random.Default,
    ): TrixState {
        if (state.status == TrixStatus.GAME_OVER || state.deadlineAt == 0L || now < state.deadlineAt) return state
        if (state.status == TrixStatus.TRICK_REVEAL) {
            if (state.contract == TrixContract.TRIX && state.placements.size == 4) {
                return finishContract(state, now, random)
            }
            if (isContractCompleteAfterTrick(state)) {
                return finishContract(state, now, random)
            }
            return state.copy(
                status = TrixStatus.PLAYING,
                trickPlays = emptyList(),
                deadlineAt = now + TURN_TIMEOUT_MS,
            )
        }
        if (state.status == TrixStatus.SELECTING) {
            val contract = chooseBotContract(state, state.kingIndex) ?: return state
            return selectContract(state, state.kingIndex, contract, now)
        }
        if (state.status == TrixStatus.DOUBLING) return expireDoubling(state, now)
        val legal = legalCards(state)
        if (state.contract == TrixContract.TRIX && legal.isEmpty()) return pass(state, state.currentTurn, now)
        val chosen = chooseBotCard(state, state.currentTurn) ?: return state
        return playCard(state, state.currentTurn, chosen, now, random)
    }

    /**
     * Chooses a legal move by estimating trick-winning risk and the cost of the
     * cards currently on the table. The bot prefers shedding penalty cards only
     * when another player is likely to keep the trick, and conserves high cards
     * that would unnecessarily win a costly trick.
     */
    fun chooseBotCard(state: TrixState, playerIndex: Int = state.currentTurn): TrixCard? {
        val player = state.players.getOrNull(playerIndex) ?: return null
        val legal = legalCards(state, playerIndex)
        if (legal.isEmpty()) return null
        if (state.contract == TrixContract.TRIX) {
            fun isPlayableOnBoard(card: TrixCard, board: Map<TrixSuit, Set<Int>>): Boolean {
                val lane = board[card.suit].orEmpty()
                if (lane.isEmpty()) return card.rank == 11
                val low = lane.minOrNull() ?: return false
                val high = lane.maxOrNull() ?: return false
                return card.rank == low - 1 || card.rank == high + 1
            }
            return legal.minByOrNull { candidate ->
                val remaining = player.hand - candidate
                val nextBoard = state.trixBoard +
                    (candidate.suit to (state.trixBoard[candidate.suit].orEmpty() + candidate.rank))
                val nextOptions = remaining.count { isPlayableOnBoard(it, nextBoard) }
                val sameSuitRemaining = remaining.count { it.suit == candidate.suit }
                val emptiesHand = if (remaining.isEmpty()) -10_000 else 0
                val opensLane = if (state.trixBoard[candidate.suit].orEmpty().isEmpty()) 1 else 0
                // Leave ourselves a useful adjacent continuation where possible.
                -emptiesHand - nextOptions * 35 - sameSuitRemaining * 2 - opensLane
            }
        }

        val allObservedTricks = state.trickHistory.map { it.plays } + listOf(state.trickPlays)
        val alreadyPlayed = allObservedTricks.flatten().map { it.card }.toSet()
        val knownVoids = mutableMapOf<Int, MutableSet<TrixSuit>>()
        allObservedTricks.forEach { plays ->
            val lead = plays.firstOrNull()?.card?.suit ?: return@forEach
            plays.filter { it.card.suit != lead }.forEach { offSuit ->
                knownVoids.getOrPut(offSuit.playerIndex) { mutableSetOf() }.add(lead)
            }
        }
        fun penaltyValue(card: TrixCard): Double = when (state.contract) {
            TrixContract.KING_HEARTS ->
                if (card.suit == TrixSuit.HEARTS && card.rank == 13) 75.0 *
                    if (card.key in state.doubledCards) 2.0 else 1.0 else 0.0
            TrixContract.QUEENS ->
                if (card.rank == 12) 25.0 * if (card.key in state.doubledCards) 2.0 else 1.0 else 0.0
            TrixContract.DIAMONDS ->
                if (card.suit == TrixSuit.DIAMONDS) 10.0 *
                    if (card.key in state.doubledCards) 2.0 else 1.0 else 0.0
            else -> 0.0
        }

        fun winningRisk(candidate: TrixCard): Double {
            val plays = state.trickPlays + TrixPlay(playerIndex, candidate)
            val leadSuit = plays.firstOrNull()?.card?.suit ?: candidate.suit
            val winning = plays.filter { it.card.suit == leadSuit }.maxByOrNull { it.card.rank }
                ?: return 0.0
            if (winning.playerIndex != playerIndex) return 0.0

            val known = alreadyPlayed + player.hand + candidate
            val unknownSuit = (2..14).count { rank ->
                TrixCard(leadSuit, rank) !in known
            }
            val higherUnknown = (winning.card.rank + 1..14).count { rank ->
                TrixCard(leadSuit, rank) !in known
            }
            val futureSeats = (1..(3 - state.trickPlays.size).coerceAtLeast(0))
                .map { (playerIndex + it) % 4 }
                .filter { leadSuit !in knownVoids[it].orEmpty() }
            val opponentsStillToPlay = futureSeats.size
            if (opponentsStillToPlay == 0 || higherUnknown == 0) return 1.0
            if (unknownSuit == 0) return 1.0
            // A player proven void in the lead suit cannot overtake the current winner.
            val chanceSomeoneCanBeat = (
                higherUnknown.toDouble() / unknownSuit.toDouble() * opponentsStillToPlay
            ).coerceIn(0.0, 0.92)
            return (1.0 - chanceSomeoneCanBeat).pow(opponentsStillToPlay.toDouble())
        }

        fun candidateScore(candidate: TrixCard): Double {
            val plays = state.trickPlays + TrixPlay(playerIndex, candidate)
            val risk = winningRisk(candidate)
            val capturedPenalty = when (state.contract) {
                TrixContract.TRICKS -> 15.0
                else -> plays.sumOf { penaltyValue(it.card) }
            }
            val ownPenalty = penaltyValue(candidate)
            // Negative score rewards safely getting rid of a penalty card.
            val safeDiscardReward = ownPenalty * (1.0 - risk) * 0.48
            val highCardConservation = candidate.rank * 0.22
            val leadSuitPenalty = if (state.trickPlays.isEmpty() && candidate.rank >= 12) 1.5 else 0.0
            return risk * capturedPenalty - safeDiscardReward +
                highCardConservation + leadSuitPenalty
        }
        return legal.minWithOrNull(
            compareBy<TrixCard> { candidateScore(it) }
                .thenBy { it.rank }
                .thenBy { it.suit.ordinal },
        )
    }

    private fun penaltyPriority(contract: TrixContract?, card: TrixCard): Int = when (contract) {
        TrixContract.KING_HEARTS -> if (card.suit == TrixSuit.HEARTS && card.rank == 13) 1 else 0
        TrixContract.QUEENS -> if (card.rank == 12) 1 else 0
        TrixContract.DIAMONDS -> if (card.suit == TrixSuit.DIAMONDS) 1 else 0
        else -> 0
    }

    fun canDouble(state: TrixState, playerIndex: Int, card: TrixCard): Boolean {
        val eligible = (state.contract == TrixContract.KING_HEARTS &&
            card.suit == TrixSuit.HEARTS && card.rank == 13) ||
            (state.contract == TrixContract.QUEENS && card.rank == 12)
        return state.status == TrixStatus.DOUBLING &&
            playerIndex in state.doublePending &&
            state.players.getOrNull(playerIndex)?.hand?.contains(card) == true &&
            eligible && card.key !in state.doubledCards
    }
}
