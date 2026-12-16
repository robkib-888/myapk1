package com.memodeck.flashcards.data.repository

import android.content.Context
import android.net.Uri
import com.memodeck.flashcards.data.apkg.ApkgImporter
import com.memodeck.flashcards.data.db.AppTransactionDao
import com.memodeck.flashcards.data.db.CardDao
import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.DeckDao
import com.memodeck.flashcards.data.db.DeckEntity
import com.memodeck.flashcards.data.db.MemoDeckDatabase
import com.memodeck.flashcards.data.db.NoteDao
import com.memodeck.flashcards.data.db.NoteEntity
import com.memodeck.flashcards.data.db.ReviewLogDao
import com.memodeck.flashcards.data.db.ReviewLogEntity
import com.memodeck.flashcards.domain.SpacedRepetitionScheduler
import com.memodeck.flashcards.model.CardNoteType
import com.memodeck.flashcards.model.CardQueueState
import com.memodeck.flashcards.model.DeckUiModel
import com.memodeck.flashcards.model.FlashcardWithDeck
import com.memodeck.flashcards.model.ImportReport
import com.memodeck.flashcards.model.ReviewRating
import com.memodeck.flashcards.model.StudyMode
import com.memodeck.flashcards.model.StudyStatistics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class FlashcardRepository(
    private val context: Context,
    private val deckDao: DeckDao,
    private val noteDao: NoteDao,
    private val cardDao: CardDao,
    private val reviewLogDao: ReviewLogDao,
    private val transactionDao: AppTransactionDao
) {
    private val apkgImporter = ApkgImporter(context, deckDao, noteDao, cardDao, transactionDao)

    fun observeDeckUiModels(): Flow<List<DeckUiModel>> {
        return combine(
            deckDao.observeAllDecks(),
            cardDao.observeAllCards()
        ) { decks, cards ->
            buildDeckUiModels(decks, cards)
        }
    }

    fun observeStatistics(currentStreak: Int): Flow<StudyStatistics> {
        return combine(
            deckDao.observeAllDecks(),
            cardDao.observeAllCards(),
            reviewLogDao.observeAllReviewLogs()
        ) { decks, cards, logs ->
            val now = System.currentTimeMillis()
            val deckModels = buildDeckUiModels(decks, cards)

            val totalCards = cards.size
            val newCards = cards.count { it.queueState == CardQueueState.NEW.code }
            val learningCards = cards.count {
                it.queueState == CardQueueState.LEARNING.code || it.queueState == CardQueueState.RELEARNING.code
            }
            val reviewCards = cards.count { it.queueState == CardQueueState.REVIEW.code }
            val dueToday = cards.count {
                it.queueState == CardQueueState.NEW.code || it.dueTimestamp <= now
            }
            val masteredCards = cards.count {
                it.queueState == CardQueueState.REVIEW.code && it.intervalDays >= 21
            }

            val dayStartMs = startOfDayMillis(now)
            val studiedToday = logs.count { it.reviewedAt >= dayStartMs }

            val srLogs = logs.filter { it.mode == StudyMode.SPACED_REPETITION.name && it.rating in 1..4 }
            val passedSr = srLogs.count { it.rating >= ReviewRating.GOOD.code }
            val retention = if (srLogs.isEmpty()) 0 else ((passedSr.toFloat() / srLogs.size) * 100f).toInt()

            val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
            val last7 = (6 downTo 0).map { offset ->
                val dStart = dayStartMs - (offset * TimeUnit.DAYS.toMillis(1))
                val dEnd = dStart + TimeUnit.DAYS.toMillis(1)
                val count = logs.count { it.reviewedAt in dStart until dEnd }
                dayFmt.format(Date(dStart)) to count
            }

            StudyStatistics(
                totalDecks = decks.size,
                totalCards = totalCards,
                dueToday = dueToday,
                newCards = newCards,
                learningCards = learningCards,
                reviewCards = reviewCards,
                masteredCards = masteredCards,
                totalReviewsLogged = logs.size,
                studiedTodayCount = studiedToday,
                retentionRatePercent = retention,
                currentStreak = currentStreak,
                dailyCountsLast7Days = last7,
                deckBreakdown = deckModels
            )
        }
    }

    private fun buildDeckUiModels(decks: List<DeckEntity>, cards: List<CardEntity>): List<DeckUiModel> {
        val now = System.currentTimeMillis()
        val byId = decks.associateBy { it.id }

        fun pathFor(deck: DeckEntity): String {
            val parts = mutableListOf<String>()
            var curr: DeckEntity? = deck
            val visited = mutableSetOf<Long>()
            while (curr != null && visited.add(curr.id)) {
                parts.add(curr.name)
                curr = curr.parentId?.let { byId[it] }
            }
            return parts.reversed().joinToString(" :: ")
        }

        fun depthFor(deck: DeckEntity): Int {
            var depth = 0
            var curr = deck.parentId?.let { byId[it] }
            val visited = mutableSetOf<Long>()
            while (curr != null && visited.add(curr.id)) {
                depth++
                curr = curr.parentId?.let { byId[it] }
            }
            return depth
        }

        return decks.map { deck ->
            val deckCards = cards.filter { it.deckId == deck.id }
            val newCount = deckCards.count { it.queueState == CardQueueState.NEW.code }
            val learningCount = deckCards.count {
                it.queueState == CardQueueState.LEARNING.code || it.queueState == CardQueueState.RELEARNING.code
            }
            val reviewCount = deckCards.count { it.queueState == CardQueueState.REVIEW.code }
            val dueTodayCount = deckCards.count {
                it.queueState == CardQueueState.NEW.code || it.dueTimestamp <= now
            }
            val modeOverride = deck.studyModeOverride?.let {
                runCatching { StudyMode.valueOf(it) }.getOrNull()
            }

            DeckUiModel(
                id = deck.id,
                name = deck.name,
                parentId = deck.parentId,
                fullPath = pathFor(deck),
                depth = depthFor(deck),
                studyModeOverride = modeOverride,
                newCardLimit = deck.newCardLimit,
                reviewLimit = deck.reviewLimit,
                shuffleCards = deck.shuffleCards,
                sessionCardLimit = deck.sessionCardLimit,
                totalCards = deckCards.size,
                newCount = newCount,
                learningCount = learningCount,
                reviewCount = reviewCount,
                dueTodayCount = dueTodayCount,
                lastStudiedAt = deck.lastStudiedAt
            )
        }.sortedBy { it.fullPath.lowercase() }
    }

    suspend fun createDeck(name: String, parentId: Long? = null): Long = withContext(Dispatchers.IO) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Deck name cannot be empty." }
        deckDao.insertDeck(DeckEntity(name = clean, parentId = parentId))
    }

    suspend fun renameDeck(deckId: Long, newName: String) = withContext(Dispatchers.IO) {
        val deck = deckDao.getDeckById(deckId) ?: return@withContext
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            deckDao.updateDeck(deck.copy(name = clean))
        }
    }

    suspend fun deleteDeck(deckId: Long) = withContext(Dispatchers.IO) {
        deckDao.deleteDeckById(deckId)
    }

    suspend fun duplicateDeck(deckId: Long): Long? = withContext(Dispatchers.IO) {
        val originalDeck = deckDao.getDeckById(deckId) ?: return@withContext null
        val cards = cardDao.getCardsInDeck(deckId)
        var newDeckId = 0L

        transactionDao.runInTransaction {
            newDeckId = deckDao.insertDeck(
                originalDeck.copy(
                    id = 0L,
                    name = "${originalDeck.name} (Copy)",
                    ankiDeckId = null,
                    createdAt = System.currentTimeMillis()
                )
            )
            for (c in cards) {
                val origNote = noteDao.getNoteById(c.noteId) ?: continue
                val clonedNoteId = noteDao.insertNote(
                    origNote.copy(
                        id = 0L,
                        guid = UUID.randomUUID().toString(),
                        ankiNoteId = null,
                        createdAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                cardDao.insertCard(
                    c.copy(
                        id = 0L,
                        deckId = newDeckId,
                        noteId = clonedNoteId,
                        ankiCardId = null,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
        newDeckId
    }

    suspend fun updateDeckSettings(
        deckId: Long,
        studyModeOverride: StudyMode?,
        newCardLimit: Int,
        reviewLimit: Int,
        shuffleCards: Boolean,
        sessionCardLimit: Int
    ) = withContext(Dispatchers.IO) {
        val deck = deckDao.getDeckById(deckId) ?: return@withContext
        deckDao.updateDeck(
            deck.copy(
                studyModeOverride = studyModeOverride?.name,
                newCardLimit = newCardLimit.coerceIn(1, 999),
                reviewLimit = reviewLimit.coerceIn(1, 9999),
                shuffleCards = shuffleCards,
                sessionCardLimit = sessionCardLimit.coerceIn(0, 999)
            )
        )
    }

    suspend fun createFlashcard(
        deckId: Long,
        front: String,
        back: String,
        tags: String,
        noteType: CardNoteType,
        mediaFileName: String? = null
    ) = withContext(Dispatchers.IO) {
        val cleanFront = front.trim()
        val cleanBack = back.trim()
        require(cleanFront.isNotEmpty() || cleanBack.isNotEmpty()) { "Card content cannot be empty." }

        val mediaCsv = mediaFileName?.takeIf { it.isNotBlank() }.orEmpty()

        transactionDao.runInTransaction {
            val noteId = noteDao.insertNote(
                NoteEntity(
                    guid = UUID.randomUUID().toString(),
                    noteType = noteType.name,
                    frontHtml = cleanFront,
                    backHtml = cleanBack.ifBlank { cleanFront },
                    tags = tags.trim(),
                    mediaFiles = mediaCsv
                )
            )
            cardDao.insertCard(
                CardEntity(
                    deckId = deckId,
                    noteId = noteId,
                    ord = 0,
                    queueState = CardQueueState.NEW.code,
                    dueTimestamp = 0L
                )
            )
            if (noteType == CardNoteType.REVERSED) {
                cardDao.insertCard(
                    CardEntity(
                        deckId = deckId,
                        noteId = noteId,
                        ord = 1,
                        queueState = CardQueueState.NEW.code,
                        dueTimestamp = 0L
                    )
                )
            }
        }
    }

    suspend fun updateFlashcard(
        cardId: Long,
        front: String,
        back: String,
        tags: String
    ) = withContext(Dispatchers.IO) {
        val card = cardDao.getCardById(cardId) ?: return@withContext
        val note = noteDao.getNoteById(card.noteId) ?: return@withContext
        transactionDao.runInTransaction {
            noteDao.updateNote(
                note.copy(
                    frontHtml = front.trim(),
                    backHtml = back.trim(),
                    tags = tags.trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteFlashcard(cardId: Long) = withContext(Dispatchers.IO) {
        cardDao.deleteCardById(cardId)
    }

    suspend fun moveCardToDeck(cardId: Long, targetDeckId: Long) = withContext(Dispatchers.IO) {
        val card = cardDao.getCardById(cardId) ?: return@withContext
        cardDao.updateCard(card.copy(deckId = targetDeckId))
    }

    suspend fun getAllCardsWithDecks(query: String = ""): List<FlashcardWithDeck> = withContext(Dispatchers.IO) {
        val decks = deckDao.getAllDecksOnce().associateBy { it.id }
        val cards = cardDao.getAllCardsOnce()
        val q = query.trim().lowercase()

        cards.mapNotNull { card ->
            val note = noteDao.getNoteById(card.noteId) ?: return@mapNotNull null
            val deck = decks[card.deckId]
            val deckName = deck?.name ?: "Deck"

            val frontText = if (card.ord == 1 && note.noteType == CardNoteType.REVERSED.name) note.backHtml else note.frontHtml
            val backText = if (card.ord == 1 && note.noteType == CardNoteType.REVERSED.name) note.frontHtml else note.backHtml

            val item = FlashcardWithDeck(
                cardId = card.id,
                deckId = card.deckId,
                deckName = deckName,
                noteId = note.id,
                noteType = note.noteType,
                frontHtml = frontText,
                backHtml = backText,
                tags = note.tags,
                mediaFiles = note.mediaFiles,
                ord = card.ord,
                queueState = CardQueueState.fromCode(card.queueState),
                intervalDays = card.intervalDays,
                easeFactor = card.easeFactor,
                reps = card.reps,
                lapses = card.lapses,
                dueTimestamp = card.dueTimestamp,
                createdAt = card.createdAt
            )

            if (q.isEmpty()) item
            else {
                val matches = item.frontHtml.lowercase().contains(q) ||
                    item.backHtml.lowercase().contains(q) ||
                    item.tags.lowercase().contains(q) ||
                    item.deckName.lowercase().contains(q)
                if (matches) item else null
            }
        }.sortedByDescending { it.createdAt }
    }

    suspend fun buildStudyQueue(
        deckId: Long?,
        mode: StudyMode,
        shuffle: Boolean,
        sessionLimit: Int,
        defaultNewLimit: Int,
        defaultReviewLimit: Int
    ): List<FlashcardWithDeck> = withContext(Dispatchers.IO) {
        val allDecks = deckDao.getAllDecksOnce().associateBy { it.id }
        val rawCards = if (deckId != null) {
            cardDao.getCardsInDeck(deckId)
        } else {
            cardDao.getAllCardsOnce()
        }

        val deckObj = deckId?.let { allDecks[it] }
        val effectiveNewLimit = deckObj?.newCardLimit ?: defaultNewLimit
        val effectiveReviewLimit = deckObj?.reviewLimit ?: defaultReviewLimit
        val effectiveSessionLimit = if (sessionLimit > 0) sessionLimit else (deckObj?.sessionCardLimit ?: 0)
        val shouldShuffle = shuffle || (deckObj?.shuffleCards == true)

        val now = System.currentTimeMillis()

        val selectedCards = if (mode == StudyMode.SPACED_REPETITION) {
            val dueReviewOrLearning = rawCards
                .filter { it.queueState != CardQueueState.NEW.code && it.dueTimestamp <= now }
                .take(effectiveReviewLimit)
            val newCards = rawCards
                .filter { it.queueState == CardQueueState.NEW.code }
                .take(effectiveNewLimit)
            (dueReviewOrLearning + newCards)
        } else {
            rawCards
        }

        val mapped = selectedCards.mapNotNull { card ->
            val note = noteDao.getNoteById(card.noteId) ?: return@mapNotNull null
            val dName = allDecks[card.deckId]?.name ?: "All Decks"
            val frontText = if (card.ord == 1 && note.noteType == CardNoteType.REVERSED.name) note.backHtml else note.frontHtml
            val backText = if (card.ord == 1 && note.noteType == CardNoteType.REVERSED.name) note.frontHtml else note.backHtml

            FlashcardWithDeck(
                cardId = card.id,
                deckId = card.deckId,
                deckName = dName,
                noteId = note.id,
                noteType = note.noteType,
                frontHtml = frontText,
                backHtml = backText,
                tags = note.tags,
                mediaFiles = note.mediaFiles,
                ord = card.ord,
                queueState = CardQueueState.fromCode(card.queueState),
                intervalDays = card.intervalDays,
                easeFactor = card.easeFactor,
                reps = card.reps,
                lapses = card.lapses,
                dueTimestamp = card.dueTimestamp,
                createdAt = card.createdAt
            )
        }

        val ordered = if (shouldShuffle) mapped.shuffled() else mapped
        if (effectiveSessionLimit > 0) ordered.take(effectiveSessionLimit) else ordered
    }

    suspend fun recordSpacedRepetitionReview(
        cardId: Long,
        rating: ReviewRating
    ): FlashcardWithDeck? = withContext(Dispatchers.IO) {
        val card = cardDao.getCardById(cardId) ?: return@withContext null
        val outcome = SpacedRepetitionScheduler.schedule(card, rating)

        transactionDao.runInTransaction {
            cardDao.updateCard(outcome.updatedCard)
            deckDao.touchLastStudied(card.deckId, System.currentTimeMillis())
            reviewLogDao.insertReviewLog(
                ReviewLogEntity(
                    cardId = card.id,
                    deckId = card.deckId,
                    mode = StudyMode.SPACED_REPETITION.name,
                    rating = rating.code,
                    previousIntervalDays = outcome.previousIntervalDays,
                    newIntervalDays = outcome.newIntervalDays,
                    easeFactorAfter = outcome.easeFactorAfter
                )
            )
        }

        val note = noteDao.getNoteById(outcome.updatedCard.noteId) ?: return@withContext null
        val deckName = deckDao.getDeckById(outcome.updatedCard.deckId)?.name ?: "Deck"
        FlashcardWithDeck(
            cardId = outcome.updatedCard.id,
            deckId = outcome.updatedCard.deckId,
            deckName = deckName,
            noteId = note.id,
            noteType = note.noteType,
            frontHtml = note.frontHtml,
            backHtml = note.backHtml,
            tags = note.tags,
            mediaFiles = note.mediaFiles,
            ord = outcome.updatedCard.ord,
            queueState = CardQueueState.fromCode(outcome.updatedCard.queueState),
            intervalDays = outcome.updatedCard.intervalDays,
            easeFactor = outcome.updatedCard.easeFactor,
            reps = outcome.updatedCard.reps,
            lapses = outcome.updatedCard.lapses,
            dueTimestamp = outcome.updatedCard.dueTimestamp,
            createdAt = outcome.updatedCard.createdAt
        )
    }

    suspend fun recordNormalStudyMark(
        cardId: Long,
        known: Boolean
    ) = withContext(Dispatchers.IO) {
        val card = cardDao.getCardById(cardId) ?: return@withContext
        deckDao.touchLastStudied(card.deckId, System.currentTimeMillis())
        reviewLogDao.insertReviewLog(
            ReviewLogEntity(
                cardId = card.id,
                deckId = card.deckId,
                mode = StudyMode.NORMAL.name,
                rating = if (known) 5 else 0,
                previousIntervalDays = card.intervalDays,
                newIntervalDays = card.intervalDays,
                easeFactorAfter = card.easeFactor
            )
        )
    }

    suspend fun importApkgFromUri(
        uri: Uri,
        onProgress: (Float, String) -> Unit
    ): ImportReport {
        return apkgImporter.importApkg(uri, onProgress)
    }

    suspend fun copyMediaToAppStorage(sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val mediaDir = File(context.filesDir, "apkg_media").apply { mkdirs() }
        val fileName = "user_img_${System.currentTimeMillis()}.jpg"
        val outFile = File(mediaDir, fileName)
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output)
            }
            fileName
        }
    }

    suspend fun exportBackupJsonToUri(targetUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val decks = deckDao.getAllDecksOnce()
            val notes = decks.flatMap { d ->
                cardDao.getCardsInDeck(d.id).mapNotNull { c -> noteDao.getNoteById(c.noteId) }
            }.distinctBy { it.id }
            val cards = cardDao.getAllCardsOnce()
            val logs = reviewLogDao.getAllReviewLogsOnce()

            val root = JSONObject().apply {
                put("version", 1)
                put("exportedAt", System.currentTimeMillis())
                put("decks", JSONArray().apply {
                    decks.forEach { d ->
                        put(JSONObject().apply {
                            put("id", d.id)
                            put("name", d.name)
                            put("parentId", d.parentId ?: JSONObject.NULL)
                            put("studyModeOverride", d.studyModeOverride ?: JSONObject.NULL)
                            put("newCardLimit", d.newCardLimit)
                            put("reviewLimit", d.reviewLimit)
                            put("shuffleCards", d.shuffleCards)
                            put("sessionCardLimit", d.sessionCardLimit)
                        })
                    }
                })
                put("notes", JSONArray().apply {
                    notes.forEach { n ->
                        put(JSONObject().apply {
                            put("id", n.id)
                            put("guid", n.guid)
                            put("noteType", n.noteType)
                            put("frontHtml", n.frontHtml)
                            put("backHtml", n.backHtml)
                            put("tags", n.tags)
                            put("mediaFiles", n.mediaFiles)
                        })
                    }
                })
                put("cards", JSONArray().apply {
                    cards.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("deckId", c.deckId)
                            put("noteId", c.noteId)
                            put("ord", c.ord)
                            put("queueState", c.queueState)
                            put("intervalDays", c.intervalDays)
                            put("easeFactor", c.easeFactor.toDouble())
                            put("reps", c.reps)
                            put("lapses", c.lapses)
                            put("dueTimestamp", c.dueTimestamp)
                        })
                    }
                })
                put("reviewLogs", JSONArray().apply {
                    logs.forEach { l ->
                        put(JSONObject().apply {
                            put("cardId", l.cardId)
                            put("deckId", l.deckId)
                            put("mode", l.mode)
                            put("rating", l.rating)
                            put("previousIntervalDays", l.previousIntervalDays)
                            put("newIntervalDays", l.newIntervalDays)
                            put("easeFactorAfter", l.easeFactorAfter.toDouble())
                            put("reviewedAt", l.reviewedAt)
                        })
                    }
                })
            }

            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open destination URI for backup.")

            "Backup saved (${decks.size} decks, ${cards.size} cards)."
        }
    }

    suspend fun restoreBackupJsonFromUri(sourceUri: Uri, replaceExisting: Boolean): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(sourceUri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to read backup file.")

            val root = JSONObject(content)
            val decksArr = root.optJSONArray("decks") ?: JSONArray()
            val notesArr = root.optJSONArray("notes") ?: JSONArray()
            val cardsArr = root.optJSONArray("cards") ?: JSONArray()
            val logsArr = root.optJSONArray("reviewLogs") ?: JSONArray()

            val db = MemoDeckDatabase.getInstance(context)
            transactionDao.runInTransaction {
                if (replaceExisting) {
                    db.clearAllTables()
                }

                val oldToNewDeckId = mutableMapOf<Long, Long>()
                for (i in 0 until decksArr.length()) {
                    val obj = decksArr.getJSONObject(i)
                    val oldId = obj.optLong("id")
                    val name = obj.optString("name", "Deck")
                    val modeStr = obj.optString("studyModeOverride", "").takeIf { it.isNotBlank() && it != "null" }
                    val newId = deckDao.insertDeck(
                        DeckEntity(
                            name = name,
                            parentId = null,
                            studyModeOverride = modeStr,
                            newCardLimit = obj.optInt("newCardLimit", 20),
                            reviewLimit = obj.optInt("reviewLimit", 100),
                            shuffleCards = obj.optBoolean("shuffleCards", false),
                            sessionCardLimit = obj.optInt("sessionCardLimit", 0)
                        )
                    )
                    oldToNewDeckId[oldId] = newId
                }

                val oldToNewNoteId = mutableMapOf<Long, Long>()
                for (i in 0 until notesArr.length()) {
                    val obj = notesArr.getJSONObject(i)
                    val oldId = obj.optLong("id")
                    val newId = noteDao.insertNote(
                        NoteEntity(
                            guid = obj.optString("guid", UUID.randomUUID().toString()),
                            noteType = obj.optString("noteType", "BASIC"),
                            frontHtml = obj.optString("frontHtml", ""),
                            backHtml = obj.optString("backHtml", ""),
                            tags = obj.optString("tags", ""),
                            mediaFiles = obj.optString("mediaFiles", "")
                        )
                    )
                    oldToNewNoteId[oldId] = newId
                }

                val oldToNewCardId = mutableMapOf<Long, Long>()
                for (i in 0 until cardsArr.length()) {
                    val obj = cardsArr.getJSONObject(i)
                    val oldId = obj.optLong("id")
                    val mappedDeckId = oldToNewDeckId[obj.optLong("deckId")]
                        ?: deckDao.getAllDecksOnce().firstOrNull()?.id
                        ?: deckDao.insertDeck(DeckEntity(name = "Restored Deck"))
                    val mappedNoteId = oldToNewNoteId[obj.optLong("noteId")] ?: continue

                    val newId = cardDao.insertCard(
                        CardEntity(
                            deckId = mappedDeckId,
                            noteId = mappedNoteId,
                            ord = obj.optInt("ord", 0),
                            queueState = obj.optInt("queueState", 0),
                            intervalDays = obj.optInt("intervalDays", 0),
                            easeFactor = obj.optDouble("easeFactor", 2.5).toFloat(),
                            reps = obj.optInt("reps", 0),
                            lapses = obj.optInt("lapses", 0),
                            dueTimestamp = obj.optLong("dueTimestamp", 0L)
                        )
                    )
                    oldToNewCardId[oldId] = newId
                }

                for (i in 0 until logsArr.length()) {
                    val obj = logsArr.getJSONObject(i)
                    val cId = oldToNewCardId[obj.optLong("cardId")] ?: 0L
                    val dId = oldToNewDeckId[obj.optLong("deckId")] ?: 0L
                    reviewLogDao.insertReviewLog(
                        ReviewLogEntity(
                            cardId = cId,
                            deckId = dId,
                            mode = obj.optString("mode", StudyMode.SPACED_REPETITION.name),
                            rating = obj.optInt("rating", 3),
                            previousIntervalDays = obj.optInt("previousIntervalDays", 0),
                            newIntervalDays = obj.optInt("newIntervalDays", 1),
                            easeFactorAfter = obj.optDouble("easeFactorAfter", 2.5).toFloat(),
                            reviewedAt = obj.optLong("reviewedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            "Backup restored successfully."
        }
    }

    suspend fun clearAllUserData() = withContext(Dispatchers.IO) {
        val db = MemoDeckDatabase.getInstance(context)
        transactionDao.runInTransaction {
            db.clearAllTables()
        }
        File(context.filesDir, "apkg_media").deleteRecursively()
    }

    companion object {
        fun currentDayEpoch(nowMillis: Long = System.currentTimeMillis()): Long {
            return startOfDayMillis(nowMillis) / TimeUnit.DAYS.toMillis(1)
        }

        private fun startOfDayMillis(nowMillis: Long): Long {
            val cal = java.util.Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }
    }
}
