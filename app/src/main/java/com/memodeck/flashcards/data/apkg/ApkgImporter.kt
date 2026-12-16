package com.memodeck.flashcards.data.apkg

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.memodeck.flashcards.data.db.AppTransactionDao
import com.memodeck.flashcards.data.db.CardDao
import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.DeckDao
import com.memodeck.flashcards.data.db.DeckEntity
import com.memodeck.flashcards.data.db.NoteDao
import com.memodeck.flashcards.data.db.NoteEntity
import com.memodeck.flashcards.model.ImportReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

class ApkgImporter(
    private val context: Context,
    private val deckDao: DeckDao,
    private val noteDao: NoteDao,
    private val cardDao: CardDao,
    private val transactionDao: AppTransactionDao
) {

    suspend fun importApkg(
        uri: Uri,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): ImportReport = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "apkg_import_${UUID.randomUUID()}").apply { mkdirs() }
        val mediaDestDir = File(context.filesDir, "apkg_media").apply { mkdirs() }
        val warnings = mutableListOf<String>()

        try {
            onProgress(0.10f, "Validating and reading package...")
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext ImportReport(false, "Unable to open selected .apkg file.")

            var mediaMapJson: String? = null
            var entryCount = 0

            inputStream.use { raw ->
                ZipInputStream(raw.buffered()).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        entryCount++
                        val name = entry.name
                        val targetFile = File(tempDir, name).canonicalFile
                        if (!targetFile.path.startsWith(tempDir.canonicalPath + File.separator)) {
                            return@withContext ImportReport(
                                false,
                                "Security error: unsafe archive entry detected ($name)."
                            )
                        }

                        if (entry.isDirectory) {
                            targetFile.mkdirs()
                        } else {
                            targetFile.parentFile?.mkdirs()
                            FileOutputStream(targetFile).use { out ->
                                zip.copyTo(out)
                            }
                            if (name == "media") {
                                mediaMapJson = targetFile.readText(Charsets.UTF_8)
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            if (entryCount == 0) {
                return@withContext ImportReport(false, "The selected file is empty or not a valid .apkg zip archive.")
            }

            onProgress(0.30f, "Locating Anki collection database...")
            val dbFile = File(tempDir, "collection.anki21").takeIf { it.exists() }
                ?: File(tempDir, "collection.anki2").takeIf { it.exists() }
                ?: return@withContext ImportReport(
                    false,
                    "Invalid .apkg structure: missing collection.anki2 or collection.anki21."
                )

            onProgress(0.45f, "Extracting media files...")
            var mediaExtractedCount = 0
            val mediaNameMap = mutableMapOf<String, String>()
            if (!mediaMapJson.isNullOrBlank()) {
                runCatching {
                    val jsonObj = JSONObject(mediaMapJson!!)
                    val keys = jsonObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val originalName = jsonObj.optString(key, "").trim()
                        if (originalName.isNotEmpty()) {
                            mediaNameMap[key] = originalName
                            val srcMedia = File(tempDir, key)
                            if (srcMedia.exists() && srcMedia.isFile) {
                                val safeName = File(originalName).name
                                val outMedia = File(mediaDestDir, safeName)
                                srcMedia.copyTo(outMedia, overwrite = true)
                                mediaExtractedCount++
                            }
                        }
                    }
                }.onFailure {
                    warnings.add("Could not parse media manifest cleanly; some media may be missing.")
                }
            }

            onProgress(0.60f, "Reading decks, notes, and cards...")
            val ankiDecks = mutableMapOf<Long, String>()
            val sqliteDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )

            sqliteDb.use { db ->
                db.rawQuery("SELECT decks FROM col LIMIT 1", null).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val decksJsonStr = cursor.getString(0) ?: "{}"
                        val decksJson = JSONObject(decksJsonStr)
                        val dKeys = decksJson.keys()
                        while (dKeys.hasNext()) {
                            val k = dKeys.next()
                            val dObj = decksJson.optJSONObject(k)
                            val id = dObj?.optLong("id") ?: k.toLongOrNull() ?: continue
                            val name = dObj?.optString("name")?.trim().orEmpty()
                            if (name.isNotEmpty()) {
                                ankiDecks[id] = name
                            }
                        }
                    }
                }

                data class RawAnkiNote(
                    val id: Long,
                    val guid: String,
                    val mid: Long,
                    val flds: String,
                    val tags: String
                )
                val notesById = mutableMapOf<Long, RawAnkiNote>()
                db.rawQuery("SELECT id, guid, mid, flds, tags FROM notes", null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val guid = c.getString(1) ?: UUID.randomUUID().toString()
                        val mid = c.getLong(2)
                        val flds = c.getString(3) ?: ""
                        val tags = c.getString(4)?.trim() ?: ""
                        notesById[id] = RawAnkiNote(id, guid, mid, flds, tags)
                    }
                }

                data class RawAnkiCard(
                    val id: Long,
                    val nid: Long,
                    val did: Long,
                    val ord: Int,
                    val type: Int,
                    val queue: Int,
                    val due: Long,
                    val ivl: Int,
                    val factor: Int,
                    val reps: Int,
                    val lapses: Int
                )
                val rawCards = mutableListOf<RawAnkiCard>()
                db.rawQuery(
                    "SELECT id, nid, did, ord, type, queue, due, ivl, factor, reps, lapses FROM cards",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        rawCards.add(
                            RawAnkiCard(
                                id = c.getLong(0),
                                nid = c.getLong(1),
                                did = c.getLong(2),
                                ord = c.getInt(3),
                                type = c.getInt(4),
                                queue = c.getInt(5),
                                due = c.getLong(6),
                                ivl = c.getInt(7),
                                factor = c.getInt(8),
                                reps = c.getInt(9),
                                lapses = c.getInt(10)
                            )
                        )
                    }
                }

                onProgress(0.80f, "Saving collection to local database...")
                var decksCreated = 0
                var cardsInserted = 0
                var duplicatesSkipped = 0

                transactionDao.runInTransaction {
                    val deckIdMap = mutableMapOf<Long, Long>()
                    for ((ankiDid, fullDeckName) in ankiDecks) {
                        val roomDeckId = ensureHierarchyDeck(fullDeckName, ankiDid) { created ->
                            if (created) decksCreated++
                        }
                        deckIdMap[ankiDid] = roomDeckId
                    }

                    val noteIdMap = mutableMapOf<Long, Long>()
                    for (rawCard in rawCards) {
                        val rawNote = notesById[rawCard.nid] ?: continue
                        val targetDeckId = deckIdMap[rawCard.did] ?: run {
                            val fallbackName = ankiDecks[rawCard.did] ?: "Imported Deck"
                            val id = ensureHierarchyDeck(fallbackName, rawCard.did) { created ->
                                if (created) decksCreated++
                            }
                            deckIdMap[rawCard.did] = id
                            id
                        }

                        val roomNoteId = noteIdMap.getOrPut(rawNote.id) {
                            val existingNote = noteDao.getNoteByGuid(rawNote.guid)
                            if (existingNote != null) {
                                existingNote.id
                            } else {
                                val parts = rawNote.flds.split("\u001f")
                                val front = parts.getOrNull(0).orEmpty()
                                val back = if (parts.size > 1) {
                                    parts.drop(1).joinToString("<br/>") { it.trim() }.ifBlank { front }
                                } else {
                                    front
                                }
                                val referencedMedia = mediaNameMap.values.filter { mediaFile ->
                                    rawNote.flds.contains(mediaFile)
                                }.joinToString(",")

                                val noteEntity = NoteEntity(
                                    guid = rawNote.guid,
                                    ankiNoteId = rawNote.id,
                                    noteType = if (front.contains("{{c")) "CLOZE" else "BASIC",
                                    frontHtml = front,
                                    backHtml = back,
                                    rawFieldsJson = JSONArray(parts).toString(),
                                    tags = rawNote.tags,
                                    mediaFiles = referencedMedia
                                )
                                noteDao.insertNote(noteEntity)
                            }
                        }

                        val existingCount = cardDao.countExistingCard(targetDeckId, roomNoteId, rawCard.ord)
                        if (existingCount > 0) {
                            duplicatesSkipped++
                            continue
                        }

                        val mappedQueue = mapAnkiQueueToState(rawCard.queue, rawCard.type)
                        val ease = if (rawCard.factor > 0) (rawCard.factor / 1000f).coerceIn(1.3f, 3.5f) else 2.5f
                        val intervalDays = maxOf(0, rawCard.ivl)
                        val dueMillis = mapAnkiDueToTimestamp(rawCard.due, mappedQueue, intervalDays)

                        cardDao.insertCard(
                            CardEntity(
                                deckId = targetDeckId,
                                noteId = roomNoteId,
                                ankiCardId = rawCard.id,
                                ord = rawCard.ord,
                                queueState = mappedQueue,
                                intervalDays = intervalDays,
                                easeFactor = ease,
                                reps = maxOf(0, rawCard.reps),
                                lapses = maxOf(0, rawCard.lapses),
                                dueTimestamp = dueMillis
                            )
                        )
                        cardsInserted++
                    }
                }

                onProgress(1.0f, "Import complete.")
                return@withContext ImportReport(
                    success = true,
                    message = "Successfully imported $cardsInserted cards across $decksCreated new decks.",
                    decksImported = decksCreated,
                    cardsImported = cardsInserted,
                    duplicatesSkipped = duplicatesSkipped,
                    mediaExtracted = mediaExtractedCount,
                    warnings = warnings
                )
            }
        } catch (e: Exception) {
            return@withContext ImportReport(
                success = false,
                message = "Import failed: ${e.localizedMessage ?: "Unexpected error reading .apkg"}",
                warnings = warnings
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun ensureHierarchyDeck(
        fullName: String,
        ankiDid: Long?,
        onCreated: (Boolean) -> Unit
    ): Long {
        val segments = fullName.split("::").map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) {
            val existing = deckDao.findDeckByNameAndParent("Imported Deck", null)
            if (existing != null) {
                onCreated(false)
                return existing.id
            }
            onCreated(true)
            return deckDao.insertDeck(DeckEntity(name = "Imported Deck", parentId = null, ankiDeckId = ankiDid))
        }

        var parentId: Long? = null
        var currentId = 0L
        segments.forEachIndexed { index, part ->
            val existing = deckDao.findDeckByNameAndParent(part, parentId)
            if (existing != null) {
                currentId = existing.id
                parentId = existing.id
                if (index == segments.lastIndex) onCreated(false)
            } else {
                val newId = deckDao.insertDeck(
                    DeckEntity(
                        name = part,
                        parentId = parentId,
                        ankiDeckId = if (index == segments.lastIndex) ankiDid else null
                    )
                )
                currentId = newId
                parentId = newId
                if (index == segments.lastIndex) onCreated(true)
            }
        }
        return currentId
    }

    private fun mapAnkiQueueToState(queue: Int, type: Int): Int {
        return when {
            queue < 0 -> 0
            queue == 0 && type == 0 -> 0
            queue == 1 || queue == 3 -> 1
            queue == 2 -> 2
            type == 3 -> 3
            else -> 0
        }
    }

    private fun mapAnkiDueToTimestamp(due: Long, queueState: Int, intervalDays: Int): Long {
        val now = System.currentTimeMillis()
        return when {
            queueState == 0 -> 0L
            queueState == 1 -> if (due > 1_000_000_000_000L) due else now
            queueState == 2 -> if (due > 1_000_000_000_000L) due else now - (intervalDays.coerceAtMost(1) * 1000L)
            else -> now
        }
    }
}
