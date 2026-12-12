package com.example.xopvp.domain.games

import java.math.BigDecimal

/**
 * Compares a wallet API Coin balance to a paid table entry without floating-
 * point rounding. Invalid/missing balances fail closed and must not open a match.
 */
internal fun hasEnoughCoins(balanceCoins: String, requiredCoins: Int): Boolean {
    require(requiredCoins > 0) { "A paid table must have a positive entry fee." }
    val balance = balanceCoins.trim().toBigDecimalOrNull()
        ?: throw IllegalArgumentException("Invalid wallet balance.")
    require(balance >= BigDecimal.ZERO) { "Wallet balance cannot be negative." }
    return balance >= BigDecimal.valueOf(requiredCoins.toLong())
}
