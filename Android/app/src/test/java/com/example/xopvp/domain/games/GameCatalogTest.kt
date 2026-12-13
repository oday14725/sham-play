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
    fun chessIsRegisteredAsAnAvailableNativeGame() {
        val chess = GameCatalog.games.firstOrNull { it.id == GameCatalog.CHESS_ID }

        assertNotNull(chess)
        assertEquals(GameAvailability.AVAILABLE, chess?.availability)
        assertEquals("الشطرنج", chess?.titleArabic)
        assertEquals("Chess", chess?.titleEnglish)
        assertEquals("متاحة الآن", chess?.availabilityLabel(false))
    }
}
