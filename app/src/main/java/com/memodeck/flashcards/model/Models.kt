package com.memodeck.flashcards.model

enum class StudyMode(val label: String) {
    SPACED_REPETITION("Spaced Repetition"),
    NORMAL("Normal Study")
}

enum class CardQueueState(val code: Int) {
    NEW(0),
    LEARNING(1),
    REVIEW(2),
    RELEARNING(3);

    companion object {
        fun fromCode(code: Int): CardQueueState = entries.find { it.code == code } ?: NEW
    }
}

enum class ReviewRating(val code: Int, val label: String) {
    AGAIN(1, "Again"),
    HARD(2, "Hard"),
    GOOD(3, "Good"),
    EASY(4, "Easy")
}

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class CardNoteType(val label: String) {
    BASIC("Basic (Front & Back)"),
    REVERSED("Basic + Reversed"),
    CLOZE("Cloze ({{c1::answer}})")
}

data class UserPreferencesState(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val spacedRepetitionEnabled: Boolean = true,
    val defaultStudyMode: StudyMode = StudyMode.SPACED_REPETITION,
    val defaultNewCardLimit: Int = 20,
    val defaultReviewLimit: Int = 100,
    val cardTextScale: Float = 1.0f,
    val animationsEnabled: Boolean = true,
    val remindersEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val currentStreak: Int = 0,
    val lastStudyDayEpoch: Long = -1L
)

data class DeckUiModel(
    val id: Long,
    val name: String,
    val parentId: Long?,
    val fullPath: String,
    val depth: Int,
    val studyModeOverride: StudyMode?,
    val newCardLimit: Int,
    val reviewLimit: Int,
    val shuffleCards: Boolean,
    val sessionCardLimit: Int,
    val totalCards: Int,
    val newCount: Int,
    val learningCount: Int,
    val reviewCount: Int,
    val dueTodayCount: Int,
    val lastStudiedAt: Long?
)

data class FlashcardWithDeck(
    val cardId: Long,
    val deckId: Long,
    val deckName: String,
    val noteId: Long,
    val noteType: String,
    val frontHtml: String,
    val backHtml: String,
    val tags: String,
    val mediaFiles: String,
    val ord: Int,
    val queueState: CardQueueState,
    val intervalDays: Int,
    val easeFactor: Float,
    val reps: Int,
    val lapses: Int,
    val dueTimestamp: Long,
    val createdAt: Long
)

data class ImportReport(
    val success: Boolean,
    val message: String,
    val decksImported: Int = 0,
    val cardsImported: Int = 0,
    val duplicatesSkipped: Int = 0,
    val mediaExtracted: Int = 0,
    val warnings: List<String> = emptyList()
)

data class StudyStatistics(
    val totalDecks: Int = 0,
    val totalCards: Int = 0,
    val dueToday: Int = 0,
    val newCards: Int = 0,
    val learningCards: Int = 0,
    val reviewCards: Int = 0,
    val masteredCards: Int = 0,
    val totalReviewsLogged: Int = 0,
    val studiedTodayCount: Int = 0,
    val retentionRatePercent: Int = 0,
    val currentStreak: Int = 0,
    val dailyCountsLast7Days: List<Pair<String, Int>> = emptyList(),
    val deckBreakdown: List<DeckUiModel> = emptyList()
)
