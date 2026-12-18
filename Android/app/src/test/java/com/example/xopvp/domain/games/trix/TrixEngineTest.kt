package com.example.xopvp.domain.games.trix

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TrixEngineTest {
    private fun prepared(contract: TrixContract, resolveDoubles: Boolean = true): TrixState {
        val state = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(1), 1_000)
        val hands = listOf(
            listOf(TrixCard(TrixSuit.HEARTS, 13), TrixCard(TrixSuit.SPADES, 8),
                TrixCard(TrixSuit.DIAMONDS, 12), TrixCard(TrixSuit.CLUBS, 11)),
            listOf(TrixCard(TrixSuit.HEARTS, 2), TrixCard(TrixSuit.SPADES, 2),
                TrixCard(TrixSuit.DIAMONDS, 2), TrixCard(TrixSuit.CLUBS, 10), TrixCard(TrixSuit.CLUBS, 12)),
            listOf(TrixCard(TrixSuit.HEARTS, 3), TrixCard(TrixSuit.SPADES, 3),
                TrixCard(TrixSuit.DIAMONDS, 3), TrixCard(TrixSuit.CLUBS, 3)),
            listOf(TrixCard(TrixSuit.HEARTS, 4), TrixCard(TrixSuit.SPADES, 4),
                TrixCard(TrixSuit.DIAMONDS, 4), TrixCard(TrixSuit.CLUBS, 4)),
        )
        val ready = state.copy(
            players = state.players.mapIndexed { index, player -> player.copy(hand = hands[index]) },
            kingIndex = 0,
            currentTurn = 0,
            status = TrixStatus.SELECTING,
        )
        val selected = TrixEngine.selectContract(ready, 0, contract, 1_000)
        if (!resolveDoubles || selected.status != TrixStatus.DOUBLING) return selected
        return selected.doublePending.fold(selected) { current, seat ->
            TrixEngine.resolveDoubling(current, seat, emptyList(), 1_000)
        }
    }

    @Test fun handIsGroupedHeartsSpadesDiamondsClubsAndRanksDescend() {
        val state = TrixEngine.newGame(random = Random(21), now = 1_000)
        state.players.forEach { player ->
            val suits = player.hand.map { it.suit }.distinct()
            val expected = suits.sortedBy { listOf(
                TrixSuit.HEARTS, TrixSuit.SPADES, TrixSuit.DIAMONDS, TrixSuit.CLUBS,
            ).indexOf(it) }
            assertEquals(expected, suits)
            player.hand.groupBy { it.suit }.values.forEach { cards ->
                assertEquals(cards.map { it.rank }.sortedDescending(), cards.map { it.rank })
            }
        }
    }

    @Test fun standardDeckAndDealHave52UniqueCardsAnd13PerPlayer() {
        assertEquals(52, TrixEngine.deck().size)
        assertEquals(52, TrixEngine.deck().map { it.key }.toSet().size)
        val state = TrixEngine.newGame(random = Random(2), now = 1_000)
        assertEquals(listOf(13, 13, 13, 13), state.players.map { it.hand.size })
        assertTrue(state.players[state.kingIndex].hand.contains(TrixCard(TrixSuit.HEARTS, 7)))
        assertEquals(16_000L, state.deadlineAt)
    }

    @Test fun mustFollowLeadSuitWhenPossible() {
        val state = prepared(TrixContract.QUEENS)
        val afterLead = TrixEngine.playCard(state, 0, TrixCard(TrixSuit.SPADES, 8), 2_000)
        assertEquals(1, afterLead.currentTurn)
        assertEquals(listOf(TrixCard(TrixSuit.SPADES, 2)), TrixEngine.legalCards(afterLead, 1))
        assertThrows(IllegalArgumentException::class.java) {
            TrixEngine.playCard(afterLead, 1, TrixCard(TrixSuit.HEARTS, 2), 3_000)
        }
    }

    @Test fun doubledQueenCompensatesDoublerOnlyWhenAnotherPlayerTakesIt() {
        val baseState = prepared(TrixContract.QUEENS, resolveDoubles = false)
        val state = baseState.copy(
            players = baseState.players.mapIndexed { seat, player ->
                if (seat == 3) player.copy(
                    hand = player.hand - TrixCard(TrixSuit.DIAMONDS, 4) +
                        TrixCard(TrixSuit.DIAMONDS, 14),
                ) else player
            },
        )
        val queen = TrixCard(TrixSuit.DIAMONDS, 12)
        val doubled = TrixEngine.resolveDoubling(state, 0, listOf(queen), 1_500)
        val ready = TrixEngine.resolveDoubling(doubled, 1, emptyList(), 1_500)
        var current = TrixEngine.playCard(ready, 0, queen, 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.DIAMONDS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.DIAMONDS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.DIAMONDS, 14), 5_000)
        assertEquals(25, current.players[0].score)
        assertEquals(0, current.players[1].score)
        assertEquals(-50, current.players[3].score)
        assertEquals(3, current.trickHistory.single().winnerIndex)
        assertEquals(mapOf(0 to 25), current.trickHistory.single().bonusScores)
    }

    @Test fun doubledQueenTakenByItsHolderAfterAnotherPlayerOpensRewardsTheOpener() {
        val state = prepared(TrixContract.QUEENS, resolveDoubles = false).copy(
            kingIndex = 1,
            currentTurn = 1,
        )
        val queen = TrixCard(TrixSuit.DIAMONDS, 12)
        val doubled = TrixEngine.resolveDoubling(state, 0, listOf(queen), 1_500)
        val ready = TrixEngine.resolveDoubling(doubled, 1, emptyList(), 1_500)

        var current = TrixEngine.playCard(ready, 1, TrixCard(TrixSuit.DIAMONDS, 2), 2_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.DIAMONDS, 3), 3_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.DIAMONDS, 4), 4_000)
        current = TrixEngine.playCard(current, 0, queen, 5_000)

        assertEquals(-50, current.players[0].score)
        assertEquals(25, current.players[1].score)
        assertEquals(mapOf(1 to 25), current.trickHistory.single().bonusScores)
    }

    @Test fun doubledQueenLedAndTakenByItsOwnerCostsOnlyTheOriginalPenalty() {
        val state = prepared(TrixContract.QUEENS, resolveDoubles = false)
        val queen = TrixCard(TrixSuit.DIAMONDS, 12)
        val doubled = TrixEngine.resolveDoubling(state, 0, listOf(queen), 1_500)
        val ready = TrixEngine.resolveDoubling(doubled, 1, emptyList(), 1_500)

        var current = TrixEngine.playCard(ready, 0, queen, 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.DIAMONDS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.DIAMONDS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.DIAMONDS, 4), 5_000)

        assertEquals(-25, current.players[0].score)
        assertTrue(current.trickHistory.single().bonusScores.isEmpty())
    }

    @Test fun cuttingADoubledQueenRewardsItsOwnerButNotTheOpeningPlayer() {
        val base = prepared(TrixContract.QUEENS, resolveDoubles = false)
        val state = base.copy(
            players = base.players.mapIndexed { seat, player ->
                when (seat) {
                    0 -> player.copy(hand = player.hand - TrixCard(TrixSuit.CLUBS, 11))
                    3 -> player.copy(
                        hand = player.hand - TrixCard(TrixSuit.CLUBS, 4) + TrixCard(TrixSuit.CLUBS, 14),
                    )
                    else -> player
                }
            },
            kingIndex = 1,
            currentTurn = 1,
        )
        val queen = TrixCard(TrixSuit.DIAMONDS, 12)
        val doubled = TrixEngine.resolveDoubling(state, 0, listOf(queen), 1_500)
        val ready = TrixEngine.resolveDoubling(doubled, 1, emptyList(), 1_500)

        var current = TrixEngine.playCard(ready, 1, TrixCard(TrixSuit.CLUBS, 10), 2_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.CLUBS, 3), 3_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.CLUBS, 4), 4_000)
        current = TrixEngine.playCard(current, 0, queen, 5_000)

        assertEquals(25, current.players[0].score)
        assertEquals(-50, current.players[1].score)
        assertEquals(mapOf(0 to 25), current.trickHistory.single().bonusScores)
    }

    @Test fun doubledQueenCompensationOffsetsPenaltyInOneNetCounter() {
        val state = prepared(TrixContract.QUEENS).copy(
            trickHistory = listOf(
                TrixTrick(
                    number = 1,
                    leadSuit = TrixSuit.HEARTS,
                    plays = listOf(TrixPlay(0, TrixCard(TrixSuit.HEARTS, 12))),
                    winnerIndex = 0,
                    scoreDelta = -25,
                ),
                TrixTrick(
                    number = 2,
                    leadSuit = TrixSuit.DIAMONDS,
                    plays = listOf(TrixPlay(3, TrixCard(TrixSuit.DIAMONDS, 12))),
                    winnerIndex = 3,
                    scoreDelta = -50,
                    bonusScores = mapOf(0 to 25),
                ),
            ),
        )

        assertEquals(0, TrixEngine.contractNetScore(state, 0))
        assertEquals(-50, TrixEngine.contractNetScore(state, 3))
        assertEquals(null, TrixEngine.contractNetScore(state, 1))
    }

    @Test fun trixOpensAtJacksAndGrowsByAdjacentRanks() {
        val state = prepared(TrixContract.TRIX)
        assertEquals(listOf(TrixCard(TrixSuit.CLUBS, 11)), TrixEngine.legalCards(state, 0))
        val afterJack = TrixEngine.playCard(state, 0, TrixCard(TrixSuit.CLUBS, 11), 2_000)
        assertEquals("the right-hand seat gets the next turn", 1, afterJack.currentTurn)
        assertEquals(0, afterJack.passes[2])
        assertEquals(0, afterJack.passes[3])
        assertTrue(TrixEngine.legalCards(afterJack, 1).contains(TrixCard(TrixSuit.CLUBS, 10)))
        assertTrue(TrixEngine.legalCards(afterJack, 1).contains(TrixCard(TrixSuit.CLUBS, 12)))
    }


    @Test fun trixOnlyAllowsJackWhenASuitLaneIsEmpty() {
        val base = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(41), 1_000)
        val hand = listOf(
            TrixCard(TrixSuit.CLUBS, 11),
            TrixCard(TrixSuit.CLUBS, 10),
            TrixCard(TrixSuit.SPADES, 11),
            TrixCard(TrixSuit.HEARTS, 8),
        )
        val state = base.copy(
            players = base.players.mapIndexed { seat, player ->
                player.copy(hand = if (seat == 0) hand else emptyList())
            },
            currentTurn = 0,
            contract = TrixContract.TRIX,
            status = TrixStatus.PLAYING,
            trixBoard = TrixSuit.entries.associateWith { emptySet<Int>() },
        )
        assertEquals(
            listOf(TrixCard(TrixSuit.CLUBS, 11), TrixCard(TrixSuit.SPADES, 11)),
            TrixEngine.legalCards(state, 0),
        )
    }

    @Test fun trixOnlyAllowsCardsImmediatelyOutsideTheCurrentSequence() {
        val base = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(42), 1_000)
        val hand = listOf(
            TrixCard(TrixSuit.CLUBS, 9),
            TrixCard(TrixSuit.CLUBS, 13),
            TrixCard(TrixSuit.CLUBS, 8),
            TrixCard(TrixSuit.CLUBS, 14),
            TrixCard(TrixSuit.CLUBS, 11),
            TrixCard(TrixSuit.CLUBS, 10),
        )
        val state = base.copy(
            players = base.players.mapIndexed { seat, player ->
                player.copy(hand = if (seat == 0) hand else emptyList())
            },
            currentTurn = 0,
            contract = TrixContract.TRIX,
            status = TrixStatus.PLAYING,
            trixBoard = TrixSuit.entries.associateWith { suit ->
                if (suit == TrixSuit.CLUBS) setOf(10, 11, 12) else emptySet()
            },
        )
        assertEquals(
            listOf(TrixCard(TrixSuit.CLUBS, 9), TrixCard(TrixSuit.CLUBS, 13)),
            TrixEngine.legalCards(state, 0),
        )
    }

    @Test fun fourthQueenEndsTheQueensContractAfterTheReveal() {
        val state = prepared(TrixContract.QUEENS)
        val earlierQueens = listOf(
            TrixCard(TrixSuit.HEARTS, 12),
            TrixCard(TrixSuit.SPADES, 12),
            TrixCard(TrixSuit.CLUBS, 12),
        )
        val history = earlierQueens.mapIndexed { index, card ->
            TrixTrick(
                number = index + 1,
                leadSuit = card.suit,
                plays = listOf(TrixPlay(index, card)),
                winnerIndex = index,
                scoreDelta = -25,
            )
        }
        val ready = state.copy(trickHistory = history)
        var current = TrixEngine.playCard(ready, 0, TrixCard(TrixSuit.DIAMONDS, 12), 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.DIAMONDS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.DIAMONDS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.DIAMONDS, 4), 5_000)
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        assertEquals(4, current.trickPlays.size)
        current = TrixEngine.applyTimeout(current, current.deadlineAt)
        assertEquals(TrixStatus.SELECTING, current.status)
        assertEquals(TrixContract.QUEENS, current.completedContract)
        assertEquals(listOf(13, 13, 13, 13), current.players.map { it.hand.size })
    }

    @Test fun thirteenthDiamondEndsTheDiamondsContractAfterTheReveal() {
        val state = prepared(TrixContract.DIAMONDS)
        val earlierDiamonds = listOf(5, 6, 7, 8, 9, 10, 11, 13, 14).map {
            TrixCard(TrixSuit.DIAMONDS, it)
        }
        val history = earlierDiamonds.chunked(3).mapIndexed { index, chunk ->
            TrixTrick(
                number = index + 1,
                leadSuit = TrixSuit.DIAMONDS,
                plays = chunk.mapIndexed { playerIndex, card -> TrixPlay(playerIndex, card) },
                winnerIndex = index,
                scoreDelta = -30,
            )
        }
        val ready = state.copy(trickHistory = history)
        var current = TrixEngine.playCard(ready, 0, TrixCard(TrixSuit.DIAMONDS, 12), 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.DIAMONDS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.DIAMONDS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.DIAMONDS, 4), 5_000)
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        assertEquals(4, current.trickPlays.size)
        current = TrixEngine.applyTimeout(current, current.deadlineAt)
        assertEquals(TrixStatus.SELECTING, current.status)
        assertEquals(TrixContract.DIAMONDS, current.completedContract)
        assertEquals(listOf(13, 13, 13, 13), current.players.map { it.hand.size })
    }

    @Test fun turnOrderAdvancesFromBottomToRightThenTopThenLeft() {
        val state = prepared(TrixContract.TRICKS)
        val afterFirst = TrixEngine.playCard(state, 0, TrixCard(TrixSuit.SPADES, 8), 2_000)
        assertEquals(1, afterFirst.currentTurn)
        val afterSecond = TrixEngine.playCard(afterFirst, 1, TrixCard(TrixSuit.SPADES, 2), 3_000)
        assertEquals(2, afterSecond.currentTurn)
        val afterThird = TrixEngine.playCard(afterSecond, 2, TrixCard(TrixSuit.SPADES, 3), 4_000)
        assertEquals(3, afterThird.currentTurn)
        assertEquals("right", TrixEngine.TURN_DIRECTION)
    }

    @Test fun contractStartsWithPublicDoubleChoiceAndThenBeginsPlay() {
        val state = prepared(TrixContract.QUEENS, resolveDoubles = false)
        assertEquals(TrixStatus.DOUBLING, state.status)
        assertEquals(setOf(0, 1), state.doublePending)
        val firstDecision = TrixEngine.resolveDoubling(
            state, 0, listOf(TrixCard(TrixSuit.DIAMONDS, 12)), 1_200,
        )
        assertEquals(TrixStatus.DOUBLING, firstDecision.status)
        assertTrue(firstDecision.doublePending.contains(1))
        assertEquals(0, firstDecision.doubledCards["DIAMONDS:12"])
        val finalDecision = TrixEngine.resolveDoubling(firstDecision, 1, emptyList(), 1_300)
        assertEquals(TrixStatus.PLAYING, finalDecision.status)
        assertTrue(finalDecision.doublePending.isEmpty())
        assertEquals(0, finalDecision.currentTurn)
    }

    @Test fun expiredDoubleDecisionContinuesWithoutDoublingPendingCards() {
        val state = prepared(TrixContract.KING_HEARTS, resolveDoubles = false)
        val expired = TrixEngine.expireDoubling(state, 20_000)
        assertEquals(TrixStatus.PLAYING, expired.status)
        assertTrue(expired.doublePending.isEmpty())
        assertTrue(expired.doubledCards.isEmpty())
    }

    @Test fun trixAutomaticallyPassesPlayersWithNoLegalCard() {
        val state = prepared(TrixContract.TRIX).copy(
            players = prepared(TrixContract.TRIX).players.mapIndexed { seat, player ->
                player.copy(hand = when (seat) {
                    0 -> listOf(TrixCard(TrixSuit.HEARTS, 9))
                    1 -> listOf(TrixCard(TrixSuit.CLUBS, 10))
                    2 -> listOf(TrixCard(TrixSuit.DIAMONDS, 8))
                    else -> listOf(TrixCard(TrixSuit.CLUBS, 11))
                })
            },
            currentTurn = 3,
        )
        val afterJack = TrixEngine.playCard(state, 3, TrixCard(TrixSuit.CLUBS, 11), 2_000)
        assertEquals(1, afterJack.currentTurn)
        assertEquals(1, afterJack.passes[0])
        assertEquals(0, afterJack.passes[2])
        assertEquals(0, afterJack.lastPassSeat)
    }

    @Test fun completedTrickRemainsVisibleUntilOneSecondRevealExpires() {
        var current = prepared(TrixContract.TRICKS)
        current = TrixEngine.playCard(current, 0, TrixCard(TrixSuit.SPADES, 8), 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.SPADES, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.SPADES, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.SPADES, 4), 5_000)
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        assertEquals(4, current.trickPlays.size)
        assertEquals(6_800L, current.deadlineAt)
        assertEquals(current, TrixEngine.applyTimeout(current, 6_799))
        val nextTurn = TrixEngine.applyTimeout(current, 6_800)
        assertEquals(TrixStatus.PLAYING, nextTurn.status)
        assertTrue(nextTurn.trickPlays.isEmpty())
        assertEquals(0, nextTurn.currentTurn)
    }



    @Test fun botShedsPenaltyQueenWhenTheCurrentTrickWinnerCannotBeOvertaken() {
        val base = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(77), 1_000)
        val queen = TrixCard(TrixSuit.HEARTS, 12)
        val lowDiamond = TrixCard(TrixSuit.DIAMONDS, 2)
        val state = base.copy(
            players = base.players.mapIndexed { seat, player ->
                player.copy(hand = if (seat == 3) listOf(queen, lowDiamond) else emptyList())
            },
            currentTurn = 3,
            contract = TrixContract.QUEENS,
            status = TrixStatus.PLAYING,
            trickPlays = listOf(
                TrixPlay(0, TrixCard(TrixSuit.CLUBS, 14)),
                TrixPlay(1, TrixCard(TrixSuit.CLUBS, 13)),
                TrixPlay(2, TrixCard(TrixSuit.SPADES, 3)),
            ),
        )
        assertEquals(queen, TrixEngine.chooseBotCard(state, 3))
    }

    @Test fun botAvoidsTakingAnUnpenalizedTrickWithAnUnnecessaryHighCard() {
        val base = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(78), 1_000)
        val low = TrixCard(TrixSuit.SPADES, 4)
        val queen = TrixCard(TrixSuit.SPADES, 12)
        val ace = TrixCard(TrixSuit.SPADES, 14)
        val state = base.copy(
            players = base.players.mapIndexed { seat, player ->
                player.copy(hand = if (seat == 1) listOf(ace, queen, low) else emptyList())
            },
            currentTurn = 1,
            contract = TrixContract.TRICKS,
            status = TrixStatus.PLAYING,
            trickPlays = listOf(TrixPlay(0, TrixCard(TrixSuit.SPADES, 2))),
        )
        assertEquals(low, TrixEngine.chooseBotCard(state, 1))
    }

    @Test fun completedTrickRevealWaitsLongEnoughToShowLastCardBeforeCollection() {
        assertEquals(1_800L, TrixEngine.TRICK_REVEAL_MS)
        var current = prepared(TrixContract.TRICKS)
        current = TrixEngine.playCard(current, 0, TrixCard(TrixSuit.SPADES, 8), 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.SPADES, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.SPADES, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.SPADES, 4), 5_000)
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        assertEquals(6_800L, current.deadlineAt)
        assertEquals(current, TrixEngine.applyTimeout(current, 6_799))
        assertEquals(TrixStatus.PLAYING, TrixEngine.applyTimeout(current, 6_800).status)
    }

    @Test fun passIsRejectedWhenAPlayableCardExists() {
        val state = prepared(TrixContract.TRIX)
        assertThrows(IllegalArgumentException::class.java) { TrixEngine.pass(state, 0, 2_000) }
    }
    @Test fun doubledKingOfHeartsHasDoublePenaltyAndRewardsDoubler() {
        val baseState = prepared(TrixContract.KING_HEARTS, resolveDoubles = false)
        val state = baseState.copy(
            players = baseState.players.mapIndexed { seat, player ->
                if (seat == 3) player.copy(
                    hand = player.hand - TrixCard(TrixSuit.HEARTS, 4) +
                        TrixCard(TrixSuit.HEARTS, 14),
                ) else player
            },
        )
        val king = TrixCard(TrixSuit.HEARTS, 13)
        val doubled = TrixEngine.resolveDoubling(state, 0, listOf(king), 1_500)
        var current = TrixEngine.playCard(doubled, 0, king, 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.HEARTS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.HEARTS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.HEARTS, 14), 5_000)
        assertEquals(75, current.players[0].score)
        assertEquals(-150, current.players[3].score)
        assertEquals(0, current.players[1].score)
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        assertEquals(4, current.trickPlays.size)
        current = TrixEngine.applyTimeout(current, current.deadlineAt)
        assertEquals(TrixStatus.SELECTING, current.status)
        assertEquals(TrixContract.KING_HEARTS, current.completedContract)
    }

    @Test fun doubledKingTakenByItsHolderAfterAnotherPlayerOpensRewardsTheOpener() {
        val state = prepared(TrixContract.KING_HEARTS, resolveDoubles = false).copy(
            kingIndex = 1,
            currentTurn = 1,
        )
        val king = TrixCard(TrixSuit.HEARTS, 13)
        val doubled = TrixEngine.resolveDoubling(state, 0, listOf(king), 1_500)

        var current = TrixEngine.playCard(doubled, 1, TrixCard(TrixSuit.HEARTS, 2), 2_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.HEARTS, 3), 3_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.HEARTS, 4), 4_000)
        current = TrixEngine.playCard(current, 0, king, 5_000)

        assertEquals(-150, current.players[0].score)
        assertEquals(75, current.players[1].score)
        assertEquals(mapOf(1 to 75), current.trickHistory.single().bonusScores)
    }

    @Test fun doubledKingLedAndTakenByItsOwnerCostsOnlyTheOriginalPenalty() {
        val state = prepared(TrixContract.KING_HEARTS, resolveDoubles = false)
        val king = TrixCard(TrixSuit.HEARTS, 13)
        val doubled = TrixEngine.resolveDoubling(state, 0, listOf(king), 1_500)
        var current = TrixEngine.playCard(doubled, 0, king, 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.HEARTS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.HEARTS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.HEARTS, 4), 5_000)
        assertEquals(-75, current.players[0].score)
        assertTrue(current.trickHistory.single().bonusScores.isEmpty())
        assertEquals(0, current.players[3].score)
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        current = TrixEngine.applyTimeout(current, current.deadlineAt)
        assertEquals(TrixStatus.SELECTING, current.status)
    }

    @Test fun tricksContractDeducts15PointsFromEachTrickWinner() {
        val state = prepared(TrixContract.TRICKS)
        var current = TrixEngine.playCard(state, 0, TrixCard(TrixSuit.SPADES, 8), 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.SPADES, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.SPADES, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.SPADES, 4), 5_000)
        assertEquals(-15, current.players[0].score)
        assertEquals(1, current.players[0].tricksWon)
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        assertEquals(4, current.trickPlays.size)
        val nextTurn = TrixEngine.applyTimeout(current, current.deadlineAt)
        assertEquals(TrixStatus.PLAYING, nextTurn.status)
        assertTrue(nextTurn.trickPlays.isEmpty())
    }

    @Test fun trixFinishingOrderAwards200150100And50Points() {
        val state = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(3), 1_000)
        val hands = listOf(
            listOf(TrixCard(TrixSuit.CLUBS, 11)),
            listOf(TrixCard(TrixSuit.CLUBS, 13)),
            listOf(TrixCard(TrixSuit.CLUBS, 12)),
            listOf(TrixCard(TrixSuit.CLUBS, 10)),
        )
        val ready = state.copy(
            players = state.players.mapIndexed { index, player -> player.copy(hand = hands[index]) },
            kingIndex = 0,
            currentTurn = 0,
            status = TrixStatus.SELECTING,
        )
        var current = TrixEngine.selectContract(ready, 0, TrixContract.TRIX, 1_000)
        current = TrixEngine.playCard(current, 0, TrixCard(TrixSuit.CLUBS, 11), 2_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.CLUBS, 12), 3_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.CLUBS, 10), 4_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.CLUBS, 13), 5_000)
        assertEquals(listOf(200, 50, 150, 100), current.players.map { it.score })
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        current = TrixEngine.applyTimeout(current, current.deadlineAt)
        assertEquals(TrixStatus.SELECTING, current.status)
        assertEquals(listOf(13, 13, 13, 13), current.players.map { it.hand.size })
    }

    @Test fun eachContractEndsWithAFullRedealWhileKeepingKingdomScores() {
        val state = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(9), 1_000)
        val hands = listOf(
            listOf(TrixCard(TrixSuit.CLUBS, 11)),
            listOf(TrixCard(TrixSuit.CLUBS, 13)),
            listOf(TrixCard(TrixSuit.CLUBS, 12)),
            listOf(TrixCard(TrixSuit.CLUBS, 10)),
        )
        val ready = state.copy(
            players = state.players.mapIndexed { index, player -> player.copy(hand = hands[index]) },
            kingIndex = 0,
            currentTurn = 0,
            status = TrixStatus.SELECTING,
        )
        var current = TrixEngine.selectContract(ready, 0, TrixContract.TRIX, 1_000)
        listOf(0, 2, 3, 1).forEachIndexed { turn, seat ->
            current = TrixEngine.playCard(current, seat, hands[seat].single(), 2_000L + turn)
        }
        assertEquals(TrixStatus.TRICK_REVEAL, current.status)
        assertEquals(1, current.trickPlays.size)
        current = TrixEngine.applyTimeout(current, current.deadlineAt)
        assertEquals(TrixStatus.SELECTING, current.status)
        assertEquals(setOf(TrixContract.TRIX), current.usedContracts)
        assertEquals(listOf(13, 13, 13, 13), current.players.map { it.hand.size })
        assertEquals(listOf(200, 50, 150, 100), current.players.map { it.score })
        assertEquals(0, current.kingIndex)
    }


    @Test fun botEvaluatesKingdomHandAndAvoidsKingHeartsWhenHoldingItWithHighHearts() {
        val state = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(41), 1_000).copy(
            players = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(41), 1_000).players.mapIndexed { index, player ->
                if (index == 0) player.copy(
                    hand = listOf(
                        TrixCard(TrixSuit.HEARTS, 13), TrixCard(TrixSuit.HEARTS, 14), TrixCard(TrixSuit.HEARTS, 12),
                        TrixCard(TrixSuit.DIAMONDS, 2), TrixCard(TrixSuit.DIAMONDS, 4),
                        TrixCard(TrixSuit.DIAMONDS, 6), TrixCard(TrixSuit.DIAMONDS, 8),
                        TrixCard(TrixSuit.SPADES, 2), TrixCard(TrixSuit.CLUBS, 2),
                        TrixCard(TrixSuit.CLUBS, 3), TrixCard(TrixSuit.CLUBS, 4),
                        TrixCard(TrixSuit.CLUBS, 5), TrixCard(TrixSuit.CLUBS, 6),
                    ),
                ) else player
            },
            kingIndex = 0,
            currentTurn = 0,
            status = TrixStatus.SELECTING,
        )
        assertEquals(TrixContract.DIAMONDS, TrixEngine.chooseBotContract(state))
    }

    @Test fun botRecognizesFourJacksAsStrongTrixContractPotential() {
        val base = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(42), 1_000)
        val hand = listOf(
            TrixCard(TrixSuit.HEARTS, 11), TrixCard(TrixSuit.SPADES, 11),
            TrixCard(TrixSuit.DIAMONDS, 11), TrixCard(TrixSuit.CLUBS, 11),
            TrixCard(TrixSuit.HEARTS, 10), TrixCard(TrixSuit.HEARTS, 12),
            TrixCard(TrixSuit.SPADES, 10), TrixCard(TrixSuit.SPADES, 12),
            TrixCard(TrixSuit.DIAMONDS, 10), TrixCard(TrixSuit.DIAMONDS, 12),
            TrixCard(TrixSuit.CLUBS, 10), TrixCard(TrixSuit.CLUBS, 12),
            TrixCard(TrixSuit.CLUBS, 2),
        )
        val state = base.copy(
            players = base.players.mapIndexed { index, player ->
                if (index == 0) player.copy(hand = hand) else player
            },
            kingIndex = 0,
            currentTurn = 0,
            status = TrixStatus.SELECTING,
        )
        assertEquals(TrixContract.TRIX, TrixEngine.chooseBotContract(state))
    }

}
