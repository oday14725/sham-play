package com.example.xopvp.domain.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameCatalogTest {
    @Test
    fun gameIdentifiersAreUniqueAndStable() {
        val ids = GameCatalog.games.map { it.id }

        assertTrue(ids.all { it.isNotBlank() })
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyGameHasArabicAndEnglishPresentationText() {
        GameCatalog.games.forEach { game ->
            assertTrue("Missing Arabic title for ${game.id}", game.titleArabic.isNotBlank())
            assertTrue("Missing English title for ${game.id}", game.titleEnglish.isNotBlank())
            assertTrue("Missing Arabic description for ${game.id}", game.descriptionArabic.isNotBlank())
            assertTrue("Missing English description for ${game.id}", game.descriptionEnglish.isNotBlank())
        }
    }

    @Test
    fun onlyImplementedGameIsAvailableAndChessRemainsAPlaceholder() {
        val gomoku = GameCatalog.games.firstOrNull { it.id == GameCatalog.FIVE_IN_A_ROW_ID }
        val chessPlaceholder = GameCatalog.games.firstOrNull { it.id == GameCatalog.CHESS_ID }

        assertNotNull(gomoku)
        assertNotNull(chessPlaceholder)
        assertEquals(GameAvailability.AVAILABLE, gomoku?.availability)
        assertEquals(GameAvailability.IN_DEVELOPMENT, chessPlaceholder?.availability)
        assertEquals("الشطرنج", chessPlaceholder?.titleArabic)
        assertEquals("قيد التطوير", chessPlaceholder?.availabilityLabel(false))
    }
}
