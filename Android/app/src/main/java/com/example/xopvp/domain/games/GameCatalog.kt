package com.example.xopvp.domain.games

/**
 * Stable, presentation-independent metadata for a game in Sham Play.
 *
 * Keep identifiers stable across app versions: they are the keys used by
 * navigation, analytics, saved preferences, and future game integrations.
 */
data class GameDefinition(
    val id: String,
    val symbol: String,
    val titleArabic: String,
    val titleEnglish: String,
    val descriptionArabic: String,
    val descriptionEnglish: String,
    val availability: GameAvailability,
    val accent: GameAccent,
) {
    fun title(english: Boolean): String =
        if (english) titleEnglish else titleArabic

    fun description(english: Boolean): String =
        if (english) descriptionEnglish else descriptionArabic

    fun availabilityLabel(english: Boolean): String =
        when (availability) {
            GameAvailability.AVAILABLE -> if (english) "Available now" else "متاحة الآن"
            GameAvailability.IN_DEVELOPMENT -> if (english) "In development" else "قيد التطوير"
        }
}

enum class GameAvailability {
    AVAILABLE,
    IN_DEVELOPMENT,
}

/** UI maps these semantic accents to the active Compose theme palette. */
enum class GameAccent {
    CYAN,
    VIOLET,
    GOLD,
}

object GameCatalog {
    const val FIVE_IN_A_ROW_ID = "five-in-a-row"
    const val CHESS_ID = "chess"
    const val TRIX_ID = "trix"

    /**
     * The catalog is the single source of truth for game-center cards.
     * Add new games here; keep navigation and availability explicit.
     */
    val games: List<GameDefinition> = listOf(
        GameDefinition(
            id = FIVE_IN_A_ROW_ID,
            symbol = "X O",
            titleArabic = "خمسة متتالية",
            titleEnglish = "Five in a Row",
            descriptionArabic = "العب محليًا، تحدَّ لاعبًا أونلاين، أو ادخل إحدى طاولات Coins.",
            descriptionEnglish = "Play locally, challenge a player online, or enter a Coins table.",
            availability = GameAvailability.AVAILABLE,
            accent = GameAccent.CYAN,
        ),
        GameDefinition(
            id = TRIX_ID,
            symbol = "♠♥",
            titleArabic = "تركس",
            titleEnglish = "Trix",
            descriptionArabic = "أربعة لاعبين، أربع ممالك، خمس طلبات، تدريب مجاني وأونلاين وطاولات Coins.",
            descriptionEnglish = "Four players, four kingdoms, five contracts, free practice, online play and Coins tables.",
            availability = GameAvailability.AVAILABLE,
            accent = GameAccent.GOLD,
        ),
        GameDefinition(
            id = CHESS_ID,
            symbol = "♞",
            titleArabic = "الشطرنج",
            titleEnglish = "Chess",
            descriptionArabic = "ضد الكمبيوتر أو لاعب أونلاين، مجاناً أو على طاولات Coins.",
            descriptionEnglish = "Play the computer or online, free or at Coins tables.",
            availability = GameAvailability.AVAILABLE,
            accent = GameAccent.VIOLET,
        ),
    )
}
