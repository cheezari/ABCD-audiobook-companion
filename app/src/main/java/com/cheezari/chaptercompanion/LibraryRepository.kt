package com.cheezari.chaptercompanion

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

const val KEY_ROOM_MIGRATED_FROM_JSON = "room_migrated_from_json"
private const val SQLITE_DELETE_CHUNK_SIZE = 500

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
                exportHistory = item.exportHistory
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
                val backupCreated = backupCorruptLegacyFile(legacyFile)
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
                    prefs.edit().putBoolean(KEY_ROOM_MIGRATED_FROM_JSON, true).commit()
                    MigrationOutcome.Migrated(dedupedBooks.size)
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
            upsertBookRecords(dedupedBooks)
        }
    }

    suspend fun deleteBook(bookId: String) = withContext(Dispatchers.IO) {
        dao.deleteBookById(bookId)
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

    private fun backupCorruptLegacyFile(source: File): Boolean {
        val parent = source.parentFile ?: return false
        val timestamp = System.currentTimeMillis()
        var target = File(parent, "abcd_library_books.corrupt.$timestamp.json")
        var attempt = 1
        // guard: avoid overwriting an earlier corrupt copy created in the same millisecond
        while (target.exists()) {
            target = File(parent, "abcd_library_books.corrupt.${timestamp}_$attempt.json")
            attempt += 1
        }
        return try {
            source.copyTo(target, overwrite = false)
            true
        } catch (_: Exception) {
            false
        }
    }
}
