package com.memodeck.flashcards.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "decks",
    indices = [Index("parentId"), Index("name")]
)
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val parentId: Long? = null,
    val ankiDeckId: Long? = null,
    val studyModeOverride: String? = null,
    val newCardLimit: Int = 20,
    val reviewLimit: Int = 100,
    val shuffleCards: Boolean = false,
    val sessionCardLimit: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val lastStudiedAt: Long? = null
)

@Entity(
    tableName = "notes",
    indices = [Index("guid"), Index("ankiNoteId")]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val guid: String,
    val ankiNoteId: Long? = null,
    val noteType: String = "BASIC",
    val frontHtml: String,
    val backHtml: String,
    val rawFieldsJson: String = "[]",
    val tags: String = "",
    val mediaFiles: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("deckId"), Index("noteId"), Index("queueState"), Index("dueTimestamp")]
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deckId: Long,
    val noteId: Long,
    val ankiCardId: Long? = null,
    val ord: Int = 0,
    val queueState: Int = 0,
    val intervalDays: Int = 0,
    val easeFactor: Float = 2.5f,
    val reps: Int = 0,
    val lapses: Int = 0,
    val dueTimestamp: Long = 0L,
    val lastReviewedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "review_logs",
    indices = [Index("cardId"), Index("deckId"), Index("reviewedAt")]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cardId: Long,
    val deckId: Long,
    val mode: String,
    val rating: Int,
    val previousIntervalDays: Int,
    val newIntervalDays: Int,
    val easeFactorAfter: Float,
    val reviewedAt: Long = System.currentTimeMillis()
)
