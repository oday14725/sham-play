package com.example.xopvp.domain.games

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaidMatchBalanceTest {
    @Test
    fun zeroBalanceCannotEnterTwoOrThreeCoinTables() {
        assertFalse(hasEnoughCoins("0", 2))
        assertFalse(hasEnoughCoins("0.000000", 3))
    }

    @Test
    fun balanceBelowEntryFeeIsRejected() {
        assertFalse(hasEnoughCoins("1.99", 2))
        assertFalse(hasEnoughCoins("2.999999", 3))
    }

    @Test
    fun exactAndHigherBalanceCanEnter() {
        assertTrue(hasEnoughCoins("2", 2))
        assertTrue(hasEnoughCoins("2.000000", 2))
        assertTrue(hasEnoughCoins("3.5", 3))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidBalanceFailsClosed() {
        hasEnoughCoins("—", 2)
    }
}
