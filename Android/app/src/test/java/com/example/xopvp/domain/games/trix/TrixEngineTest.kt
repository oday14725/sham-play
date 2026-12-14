package com.example.xopvp.domain.games.trix

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TrixEngineTest {
    private fun prepared(contract: TrixContract): TrixState {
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
        return TrixEngine.selectContract(ready, 0, contract, 1_000)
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
        assertEquals(listOf(TrixCard(TrixSuit.SPADES, 2)), TrixEngine.legalCards(afterLead, 1))
        assertThrows(IllegalArgumentException::class.java) {
            TrixEngine.playCard(afterLead, 1, TrixCard(TrixSuit.HEARTS, 2), 3_000)
        }
    }

    @Test fun doubledQueenHasDoublePenaltyAndRewardsDoubler() {
        val state = prepared(TrixContract.QUEENS)
        val queen = TrixCard(TrixSuit.DIAMONDS, 12)
        val doubled = TrixEngine.doubleCard(state, 0, queen)
        var current = TrixEngine.playCard(doubled, 0, queen, 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.DIAMONDS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.DIAMONDS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.DIAMONDS, 4), 5_000)
        assertEquals(-50, current.players[1].score)
        assertEquals(25, current.players[0].score)
        assertEquals(1, current.trickHistory.single().winnerIndex)
    }

    @Test fun trixOpensAtJacksAndGrowsByAdjacentRanks() {
        val state = prepared(TrixContract.TRIX)
        assertEquals(listOf(TrixCard(TrixSuit.CLUBS, 11)), TrixEngine.legalCards(state, 0))
        val afterJack = TrixEngine.playCard(state, 0, TrixCard(TrixSuit.CLUBS, 11), 2_000)
        assertTrue(TrixEngine.legalCards(afterJack, 1).contains(TrixCard(TrixSuit.CLUBS, 10)))
        assertTrue(TrixEngine.legalCards(afterJack, 1).contains(TrixCard(TrixSuit.CLUBS, 12)))
    }

    @Test fun passIsRejectedWhenAPlayableCardExists() {
        val state = prepared(TrixContract.TRIX)
        assertThrows(IllegalArgumentException::class.java) { TrixEngine.pass(state, 0, 2_000) }
    }
    @Test fun doubledKingOfHeartsHasDoublePenaltyAndRewardsDoubler() {
        val state = prepared(TrixContract.KING_HEARTS)
        val king = TrixCard(TrixSuit.HEARTS, 13)
        val doubled = TrixEngine.doubleCard(state, 0, king)
        var current = TrixEngine.playCard(doubled, 0, king, 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.HEARTS, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.HEARTS, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.HEARTS, 4), 5_000)
        assertEquals(-150, current.players[1].score)
        assertEquals(75, current.players[0].score)
    }

    @Test fun tricksContractDeducts15PointsFromEachTrickWinner() {
        val state = prepared(TrixContract.TRICKS)
        var current = TrixEngine.playCard(state, 0, TrixCard(TrixSuit.SPADES, 2), 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.SPADES, 2), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.SPADES, 3), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.SPADES, 4), 5_000)
        assertEquals(-15, current.players[1].score)
        assertEquals(1, current.players[1].tricksWon)
    }

    @Test fun trixFinishingOrderAwards200150100And50Points() {
        val state = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(3), 1_000)
        val hands = listOf(
            listOf(TrixCard(TrixSuit.CLUBS, 11)),
            listOf(TrixCard(TrixSuit.CLUBS, 10)),
            listOf(TrixCard(TrixSuit.CLUBS, 12)),
            listOf(TrixCard(TrixSuit.CLUBS, 13)),
        )
        val ready = state.copy(
            players = state.players.mapIndexed { index, player -> player.copy(hand = hands[index]) },
            kingIndex = 0,
            currentTurn = 0,
            status = TrixStatus.SELECTING,
        )
        var current = TrixEngine.selectContract(ready, 0, TrixContract.TRIX, 1_000)
        current = TrixEngine.playCard(current, 0, TrixCard(TrixSuit.CLUBS, 11), 2_000)
        current = TrixEngine.playCard(current, 1, TrixCard(TrixSuit.CLUBS, 10), 3_000)
        current = TrixEngine.playCard(current, 2, TrixCard(TrixSuit.CLUBS, 12), 4_000)
        current = TrixEngine.playCard(current, 3, TrixCard(TrixSuit.CLUBS, 13), 5_000)
        assertEquals(listOf(200, 150, 100, 50), current.players.map { it.score })
        assertEquals(TrixStatus.SELECTING, current.status)
        assertEquals(listOf(13, 13, 13, 13), current.players.map { it.hand.size })
    }

    @Test fun eachContractEndsWithAFullRedealWhileKeepingKingdomScores() {
        val state = TrixEngine.newGame(listOf("A", "B", "C", "D"), Random(9), 1_000)
        val hands = listOf(
            listOf(TrixCard(TrixSuit.CLUBS, 11)),
            listOf(TrixCard(TrixSuit.CLUBS, 10)),
            listOf(TrixCard(TrixSuit.CLUBS, 12)),
            listOf(TrixCard(TrixSuit.CLUBS, 13)),
        )
        val ready = state.copy(
            players = state.players.mapIndexed { index, player -> player.copy(hand = hands[index]) },
            kingIndex = 0,
            currentTurn = 0,
            status = TrixStatus.SELECTING,
        )
        var current = TrixEngine.selectContract(ready, 0, TrixContract.TRIX, 1_000)
        hands.forEachIndexed { index, hand ->
            current = TrixEngine.playCard(current, index, hand.single(), 2_000L + index)
        }
        assertEquals(TrixStatus.SELECTING, current.status)
        assertEquals(setOf(TrixContract.TRIX), current.usedContracts)
        assertEquals(listOf(13, 13, 13, 13), current.players.map { it.hand.size })
        assertEquals(listOf(200, 150, 100, 50), current.players.map { it.score })
        assertEquals(0, current.kingIndex)
    }

}
