package com.cheezari.chaptercompanion

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

const val KEY_ROOM_MIGRATED_FROM_JSON = "room_migrated_from_json"
private const val SQLITE_DELETE_CHUNK_SIZE = 500
private const val CORRUPT_BACKUP_PREFIX = "abcd_library_books.corrupt."
private const val CORRUPT_BACKUP_SUFFIX = ".json"

sealed interface MigrationOutcome {
    data class Migrated(val bookCount: Int) : MigrationOutcome
    data object AlreadyMigrated : MigrationOutcome
    data object NoLegacyFile : MigrationOutcome
    data class Failed(val message: String) : MigrationOutcome
}

class LibraryRepository(
    private val context: Context,
    private val database: AbcdDatabase
) {
    private val dao = database.libraryDao()

    suspend fun loadAllBooks(): List<SavedBookRecord> = withContext(Dispatchers.IO) {
        dao.getAllBooksWithDetails().map { item ->
            toSavedBookRecord(
                book = item.book,
                chapters = item.chapters,
                exportHistory = item.exportHistory,
                files = item.files
            )
        }
    }

    fun observeAllBooks(): Flow<List<SavedBookRecord>> =
        dao.observeAllBooksWithDetails().map { items ->
            items.map { item ->
                toSavedBookRecord(
                    book = item.book,
                    chapters = item.chapters,
                    exportHistory = item.exportHistory,
                    files = item.files
                )
            }
        }

    suspend fun migrateLegacyJsonIfNeeded(): MigrationOutcome = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ROOM_MIGRATED_FROM_JSON, false)) {
            return@withContext MigrationOutcome.AlreadyMigrated
        }

        val legacyFile = File(context.filesDir, LEGACY_LIBRARY_FILE_NAME)
        if (!legacyFile.exists()) {
            return@withContext MigrationOutcome.NoLegacyFile
        }

        val rawText = try {
            legacyFile.readText()
        } catch (e: Exception) {
            return@withContext MigrationOutcome.Failed(
                "Could not read legacy library file (${e.javaClass.simpleName})."
            )
        }

        when (val parsed = parseLegacyLibraryJson(rawText)) {
            is LegacyLibraryParseResult.Corrupt -> {
                val backupCreated = backupCorruptLegacyFile(legacyFile, System.currentTimeMillis())
                val message = if (backupCreated) {
                    "${parsed.reason} Saved backup copy."
                } else {
                    parsed.reason
                }
                MigrationOutcome.Failed(message)
            }

            is LegacyLibraryParseResult.Success -> {
                val dedupedBooks = deduplicateByNewest(parsed.books)
                try {
                    database.withTransaction {
                        upsertBookRecords(dedupedBooks)
                    }
                    // order: persist flag only after the Room transaction commits
                    val saved = prefs.edit().putBoolean(KEY_ROOM_MIGRATED_FROM_JSON, true).commit()
                    if (!saved) {
                        MigrationOutcome.Failed("Could not save library migration status.")
                    } else {
                        MigrationOutcome.Migrated(dedupedBooks.size)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    MigrationOutcome.Failed(
                        "Could not migrate legacy library (${e.javaClass.simpleName})."
                    )
                }
            }
        }
    }

    suspend fun upsertBook(record: SavedBookRecord) = withContext(Dispatchers.IO) {
        database.withTransaction {
            upsertBookRecords(listOf(record))
        }
    }

    suspend fun replaceAllBooks(records: List<SavedBookRecord>) = withContext(Dispatchers.IO) {
        val dedupedBooks = deduplicateByNewest(records)
        val incomingIds = dedupedBooks.map { it.id }.toSet()
        database.withTransaction {
            val idsToDelete = dao.getAllBookIds().filter { it !in incomingIds }
            idsToDelete.chunked(SQLITE_DELETE_CHUNK_SIZE).forEach { chunk ->
                dao.deleteBooksByIds(chunk)
            }
            // guard: recheck book_files inside the transaction so concurrent audio-missing writes keep the invariant
            val reconciled = dedupedBooks.map { record ->
                val hasLocalFile = dao.getFilesForBook(record.id).isNotEmpty()
                record.copy(
                    audioState = if (hasLocalFile) AUDIO_STATE_PLAYABLE else AUDIO_STATE_SUMMARY_ONLY
                )
            }
            upsertBookRecords(reconciled)
        }
    }

    suspend fun deleteBook(bookId: String) = withContext(Dispatchers.IO) {
        dao.deleteBookById(bookId)
    }

    suspend fun linkBookAudioFile(
        bookId: String,
        uri: String,
        durationMs: Long,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        val file = BookFileEntity(
            id = "${bookId}_file_0",
            bookId = bookId,
            uri = uri,
            orderIndex = 0,
            durationMs = durationMs.coerceAtLeast(0L)
        )
        database.withTransaction {
            dao.replaceFilesForBook(bookId, listOf(file))
            dao.updateAudioState(
                bookId = bookId,
                audioState = AUDIO_STATE_PLAYABLE,
                updatedAtMillis = updatedAtMillis
            )
        }
    }

    suspend fun upsertBookAndLinkAudioFile(
        record: SavedBookRecord,
        uri: String,
        durationMs: Long,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        val file = BookFileEntity(
            id = "${record.id}_file_0",
            bookId = record.id,
            uri = uri,
            orderIndex = 0,
            durationMs = durationMs.coerceAtLeast(0L)
        )
        database.withTransaction {
            upsertBookRecords(listOf(record))
            dao.replaceFilesForBook(record.id, listOf(file))
            dao.updateAudioState(
                bookId = record.id,
                audioState = AUDIO_STATE_PLAYABLE,
                updatedAtMillis = updatedAtMillis
            )
        }
    }

    suspend fun markBookAudioMissing(
        bookId: String,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        database.withTransaction {
            dao.deleteFilesForBook(bookId)
            dao.updateAudioState(
                bookId = bookId,
                audioState = AUDIO_STATE_SUMMARY_ONLY,
                updatedAtMillis = updatedAtMillis
            )
        }
    }

    suspend fun recordListeningEvent(event: ListeningEventEntity) = withContext(Dispatchers.IO) {
        dao.insertListeningEvent(event)
    }

    suspend fun getListeningEventsForBook(
        bookId: String,
        limit: Int = 50
    ): List<ListeningEventEntity> = withContext(Dispatchers.IO) {
        dao.getListeningEventsForBook(bookId, limit.coerceAtLeast(0))
    }

    suspend fun getMostRecentlyPlayedBookId(): String? = withContext(Dispatchers.IO) {
        dao.getMostRecentlyPlayedBookId()
    }

    fun observeMostRecentlyPlayedBookId(): Flow<String?> = dao.observeMostRecentlyPlayedBookId()

    suspend fun updatePlaybackProgress(
        bookId: String,
        currentPositionMs: Long,
        lastListenedChapter: Int,
        highestUnlockedChapter: Int,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        dao.updatePlaybackState(
            bookId = bookId,
            currentPositionMs = currentPositionMs.coerceAtLeast(0L),
            lastListenedChapter = lastListenedChapter.coerceAtLeast(1),
            highestUnlockedChapter = highestUnlockedChapter.coerceAtLeast(0),
            updatedAtMillis = updatedAtMillis
        )
    }

    suspend fun updateSummarySyncState(
        bookId: String,
        syncSummariesWithPlayback: Boolean,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        dao.updateSummarySyncState(
            bookId = bookId,
            syncSummariesWithPlayback = syncSummariesWithPlayback,
            updatedAtMillis = updatedAtMillis
        )
    }

    suspend fun updateSummaryChapterOffset(
        bookId: String,
        summaryChapterOffset: Int,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        dao.updateSummaryChapterOffset(
            bookId = bookId,
            summaryChapterOffset = clampSummaryChapterOffset(summaryChapterOffset),
            updatedAtMillis = updatedAtMillis
        )
    }

    suspend fun updateSummaryBookmarkState(
        bookId: String,
        highestUnlockedChapter: Int,
        lastListenedChapter: Int? = null,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        val safeHighest = highestUnlockedChapter.coerceAtLeast(0)
        if (lastListenedChapter != null) {
            dao.updateSummaryBookmarkAndLastListened(
                bookId = bookId,
                lastListenedChapter = lastListenedChapter.coerceAtLeast(1),
                highestUnlockedChapter = safeHighest,
                updatedAtMillis = updatedAtMillis
            )
        } else {
            dao.updateHighestUnlockedChapter(
                bookId = bookId,
                highestUnlockedChapter = safeHighest,
                updatedAtMillis = updatedAtMillis
            )
        }
    }

    private suspend fun upsertBookRecords(records: List<SavedBookRecord>) {
        if (records.isEmpty()) return
        dao.upsertBooks(records.map { it.toBookEntity() })
        records.forEach { record ->
            dao.deleteChaptersForBook(record.id)
            val chapters = record.toChapterEntities()
            if (chapters.isNotEmpty()) {
                dao.insertChapters(chapters)
            }
            dao.deleteExportRecordsForBook(record.id)
            val exportRecords = record.toExportRecordEntities()
            if (exportRecords.isNotEmpty()) {
                dao.insertExportRecords(exportRecords)
            }
        }
    }

    private fun deduplicateByNewest(records: List<SavedBookRecord>): List<SavedBookRecord> {
        val byId = LinkedHashMap<String, SavedBookRecord>()
        records.forEach { record ->
            val current = byId[record.id]
            if (current == null || record.updatedAtMillis >= current.updatedAtMillis) {
                byId[record.id] = record
            }
        }
        return byId.values.toList()
    }
}

private fun filesHaveIdenticalBytes(first: File, second: File): Boolean {
    if (first.length() != second.length()) return false
    return try {
        first.inputStream().buffered().use { a ->
            second.inputStream().buffered().use { b ->
                var byteA = a.read()
                var byteB = b.read()
                while (byteA != -1 && byteB != -1 && byteA == byteB) {
                    byteA = a.read()
                    byteB = b.read()
                }
                byteA == byteB
            }
        }
    } catch (_: Exception) {
        false
    }
}

internal fun hasMatchingCorruptBackup(source: File, dir: File): Boolean {
    val sourceLength = source.length()
    val candidates = dir.listFiles { file ->
        file.isFile &&
            file.name.startsWith(CORRUPT_BACKUP_PREFIX) &&
            file.name.endsWith(CORRUPT_BACKUP_SUFFIX) &&
            file.length() == sourceLength
    } ?: return false
    return candidates.any { candidate -> filesHaveIdenticalBytes(source, candidate) }
}

internal fun backupCorruptLegacyFile(source: File, nowMillis: Long): Boolean {
    val parent = source.parentFile ?: return false
    // guard: skip identical corrupt copies to prevent unbounded disk growth across launches
    if (hasMatchingCorruptBackup(source, parent)) return true
    var target = File(parent, "$CORRUPT_BACKUP_PREFIX$nowMillis$CORRUPT_BACKUP_SUFFIX")
    var attempt = 1
    // guard: avoid overwriting an earlier corrupt copy created in the same millisecond
    while (target.exists()) {
        target = File(parent, "${CORRUPT_BACKUP_PREFIX}${nowMillis}_$attempt$CORRUPT_BACKUP_SUFFIX")
        attempt += 1
    }
    return try {
        source.copyTo(target, overwrite = false)
        true
    } catch (_: FileAlreadyExistsException) {
        false
    } catch (_: Exception) {
        // guard: remove partial copy created by this failed attempt
        target.delete()
        false
    }
}
