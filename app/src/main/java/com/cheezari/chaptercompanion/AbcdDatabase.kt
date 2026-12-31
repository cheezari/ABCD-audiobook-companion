package com.cheezari.chaptercompanion

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToLong

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val sourceFileName: String,
    val sourceExtension: String,
    val coverFilePath: String,
    val audioState: String = AUDIO_STATE_SUMMARY_ONLY,
    val lastListenedChapter: Int,
    val highestUnlockedChapter: Int,
    val currentPositionMs: Long,
    val syncSummariesWithPlayback: Boolean,
    val savedSummaryText: String,
    val totalDurationSeconds: Double?,
    val listeningSpeedOverride: Float?,
    val isRead: Boolean,
    val updatedAtMillis: Long,
    val customAccentColor: Int? = null,
    val summaryChapterOffset: Int = 0,
    val accentIntensity: Float = DEFAULT_ACCENT_INTENSITY
)

@Entity(
    tableName = "book_files",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class BookFileEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val uri: String,
    val orderIndex: Int,
    val durationMs: Long
)

@Entity(
    tableName = "book_chapters",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class BookChapterEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val orderIndex: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long?
)

@Entity(
    tableName = "listening_events",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class ListeningEventEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val eventType: String,
    val fromPositionMs: Long,
    val toPositionMs: Long,
    val timestampMs: Long,
    val triggerSource: String
)

@Entity(
    tableName = "hardcover_links",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class HardcoverLinkEntity(
    @PrimaryKey val bookId: String,
    val hardcoverBookId: Long?,
    val hardcoverEditionId: Long?,
    val editionAudioSeconds: Int?,
    val editionPages: Int?,
    val hardcoverUserBookId: Long?,
    val hardcoverReadId: Long?,
    val lastSyncedFraction: Double
)

@Entity(
    tableName = "pending_syncs",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class PendingSyncEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val progressFraction: Double,
    val statusId: Int,
    val queuedAtMs: Long,
    val attemptCount: Int,
    val hasRemoteConflict: Boolean
)

@Entity(
    tableName = "export_records",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class ExportRecordEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val exportedAtMillis: Long,
    val fileLabel: String,
    val chapterCount: Int
)

data class BookWithDetails(
    @Embedded val book: BookEntity,
    @Relation(parentColumn = "id", entityColumn = "bookId")
    val chapters: List<BookChapterEntity>,
    @Relation(parentColumn = "id", entityColumn = "bookId")
    val exportHistory: List<ExportRecordEntity>,
    @Relation(parentColumn = "id", entityColumn = "bookId")
    val files: List<BookFileEntity> = emptyList()
)

fun SavedBookRecord.toBookEntity(): BookEntity {
    val safeAudioState = if (audioState == AUDIO_STATE_PLAYABLE) {
        AUDIO_STATE_PLAYABLE
    } else {
        AUDIO_STATE_SUMMARY_ONLY
    }
    return BookEntity(
        id = id,
        title = title,
        author = author,
        sourceFileName = sourceFileName,
        sourceExtension = sourceExtension,
        coverFilePath = coverFilePath,
        audioState = safeAudioState,
        lastListenedChapter = lastListenedChapter.coerceAtLeast(1),
        highestUnlockedChapter = highestUnlockedChapter.coerceAtLeast(0),
        currentPositionMs = currentPositionMs.coerceAtLeast(0L),
        syncSummariesWithPlayback = syncSummariesWithPlayback,
        savedSummaryText = savedSummaryText,
        totalDurationSeconds = totalDurationSeconds?.takeIf { it.isFinite() && it > 0.0 },
        listeningSpeedOverride = listeningSpeedOverride
            ?.takeIf { it.isFinite() }
            ?.let { snapListeningSpeed(it) },
        isRead = isRead,
        updatedAtMillis = updatedAtMillis,
        customAccentColor = customAccentColor,
        summaryChapterOffset = clampSummaryChapterOffset(summaryChapterOffset),
        accentIntensity = clampAccentIntensity(accentIntensity)
    )
}

fun SavedBookRecord.toChapterEntities(): List<BookChapterEntity> {
    return chapters.mapIndexed { index, chapter ->
        val safeStartMs = (chapter.startSeconds * 1000.0)
            .takeIf { it.isFinite() }
            ?.roundToLong()
            ?.coerceAtLeast(0L)
            ?: 0L
        val endMs = chapter.durationSeconds
            ?.takeIf { it.isFinite() && it >= 0.0 }
            ?.let { safeStartMs + (it * 1000.0).roundToLong() }
        BookChapterEntity(
            id = "${id}_ch_$index",
            bookId = id,
            orderIndex = index,
            title = chapter.title,
            startMs = safeStartMs,
            endMs = endMs
        )
    }
}

fun SavedBookRecord.toExportRecordEntities(): List<ExportRecordEntity> {
    return exportHistory.map { record ->
        ExportRecordEntity(
            id = record.id,
            bookId = id,
            exportedAtMillis = record.exportedAtMillis,
            fileLabel = record.fileLabel,
            chapterCount = record.chapterCount
        )
    }
}

fun toSavedBookRecord(
    book: BookEntity,
    chapters: List<BookChapterEntity>,
    exportHistory: List<ExportRecordEntity>,
    files: List<BookFileEntity> = emptyList()
): SavedBookRecord {
    val safeAudioState = if (book.audioState == AUDIO_STATE_PLAYABLE) {
        AUDIO_STATE_PLAYABLE
    } else {
        AUDIO_STATE_SUMMARY_ONLY
    }
    return SavedBookRecord(
        id = book.id,
        title = book.title,
        author = book.author,
        sourceFileName = book.sourceFileName,
        sourceExtension = book.sourceExtension,
        coverFilePath = book.coverFilePath,
        lastListenedChapter = book.lastListenedChapter.coerceAtLeast(1),
        savedSummaryText = book.savedSummaryText,
        chapters = chapters
            .sortedBy { it.orderIndex }
            .map { chapter ->
                FinalChapter(
                    startSeconds = chapter.startMs.coerceAtLeast(0L) / 1000.0,
                    title = chapter.title,
                    durationSeconds = chapter.endMs?.let { (it - chapter.startMs).coerceAtLeast(0L) / 1000.0 }
                )
            },
        exportHistory = exportHistory
            .sortedByDescending { it.exportedAtMillis }
            .map { record ->
                ExportRecord(
                    id = record.id,
                    exportedAtMillis = record.exportedAtMillis,
                    fileLabel = record.fileLabel,
                    chapterCount = record.chapterCount
                )
            },
        updatedAtMillis = book.updatedAtMillis,
        totalDurationSeconds = book.totalDurationSeconds?.takeIf { it.isFinite() && it > 0.0 },
        listeningSpeedOverride = book.listeningSpeedOverride
            ?.takeIf { it.isFinite() }
            ?.let { snapListeningSpeed(it) },
        isRead = book.isRead,
        audioState = safeAudioState,
        currentPositionMs = book.currentPositionMs.coerceAtLeast(0L),
        highestUnlockedChapter = book.highestUnlockedChapter.coerceAtLeast(0),
        syncSummariesWithPlayback = book.syncSummariesWithPlayback,
        audioFileUri = files.minByOrNull { it.orderIndex }?.uri,
        customAccentColor = book.customAccentColor,
        summaryChapterOffset = clampSummaryChapterOffset(book.summaryChapterOffset),
        accentIntensity = clampAccentIntensity(book.accentIntensity)
    )
}

@Dao
interface LibraryDao {
    @Transaction
    @Query("SELECT * FROM books ORDER BY updatedAtMillis DESC")
    suspend fun getAllBooksWithDetails(): List<BookWithDetails>

    @Transaction
    @Query("SELECT * FROM books ORDER BY updatedAtMillis DESC")
    fun observeAllBooksWithDetails(): Flow<List<BookWithDetails>>

    @Query("SELECT id FROM books")
    suspend fun getAllBookIds(): List<String>

    // platform: use Upsert instead of REPLACE so parent updates do not trigger ON DELETE CASCADE
    @Upsert
    suspend fun upsertBooks(books: List<BookEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapters(chapters: List<BookChapterEntity>)

    @Query("DELETE FROM book_chapters WHERE bookId = :bookId")
    suspend fun deleteChaptersForBook(bookId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExportRecords(records: List<ExportRecordEntity>)

    @Query("DELETE FROM export_records WHERE bookId = :bookId")
    suspend fun deleteExportRecordsForBook(bookId: String)

    @Query("SELECT * FROM book_files WHERE bookId = :bookId ORDER BY orderIndex ASC")
    suspend fun getFilesForBook(bookId: String): List<BookFileEntity>

    @Query("DELETE FROM book_files WHERE bookId = :bookId")
    suspend fun deleteFilesForBook(bookId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFiles(files: List<BookFileEntity>)

    // platform: replace child rows inside a transaction so parent ON DELETE CASCADE never fires
    @Transaction
    suspend fun replaceFilesForBook(bookId: String, files: List<BookFileEntity>) {
        deleteFilesForBook(bookId)
        if (files.isNotEmpty()) {
            insertFiles(files)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertListeningEvent(event: ListeningEventEntity)

    @Query("SELECT * FROM listening_events WHERE bookId = :bookId ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getListeningEventsForBook(bookId: String, limit: Int): List<ListeningEventEntity>

    @Query("SELECT bookId FROM listening_events WHERE eventType = :eventType ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getMostRecentlyPlayedBookId(eventType: String = ListeningEventType.PLAY.name): String?

    @Query("SELECT bookId FROM listening_events WHERE eventType = :eventType ORDER BY timestampMs DESC LIMIT 1")
    fun observeMostRecentlyPlayedBookId(eventType: String = ListeningEventType.PLAY.name): Flow<String?>

    @Query(
        """
        UPDATE books
        SET currentPositionMs = :currentPositionMs,
            lastListenedChapter = :lastListenedChapter,
            highestUnlockedChapter = :highestUnlockedChapter,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :bookId
        """
    )
    suspend fun updatePlaybackState(
        bookId: String,
        currentPositionMs: Long,
        lastListenedChapter: Int,
        highestUnlockedChapter: Int,
        updatedAtMillis: Long
    )

    @Query(
        """
        UPDATE books
        SET audioState = :audioState,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :bookId
        """
    )
    suspend fun updateAudioState(
        bookId: String,
        audioState: String,
        updatedAtMillis: Long
    )

    @Query(
        """
        UPDATE books
        SET syncSummariesWithPlayback = :syncSummariesWithPlayback,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :bookId
        """
    )
    suspend fun updateSummarySyncState(
        bookId: String,
        syncSummariesWithPlayback: Boolean,
        updatedAtMillis: Long
    )

    @Query(
        """
        UPDATE books
        SET highestUnlockedChapter = :highestUnlockedChapter,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :bookId
        """
    )
    suspend fun updateHighestUnlockedChapter(
        bookId: String,
        highestUnlockedChapter: Int,
        updatedAtMillis: Long
    )

    @Query(
        """
        UPDATE books
        SET lastListenedChapter = :lastListenedChapter,
            highestUnlockedChapter = :highestUnlockedChapter,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :bookId
        """
    )
    suspend fun updateSummaryBookmarkAndLastListened(
        bookId: String,
        lastListenedChapter: Int,
        highestUnlockedChapter: Int,
        updatedAtMillis: Long
    )

    @Query(
        """
        UPDATE books
        SET summaryChapterOffset = :summaryChapterOffset,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :bookId
        """
    )
    suspend fun updateSummaryChapterOffset(
        bookId: String,
        summaryChapterOffset: Int,
        updatedAtMillis: Long
    )

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: String)

    @Query("DELETE FROM books WHERE id IN (:bookIds)")
    suspend fun deleteBooksByIds(bookIds: List<String>)
}

// product: keep version 1 schema unexported until schema migrations begin
@Database(
    entities = [
        BookEntity::class,
        BookFileEntity::class,
        BookChapterEntity::class,
        ListeningEventEntity::class,
        HardcoverLinkEntity::class,
        PendingSyncEntity::class,
        ExportRecordEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AbcdDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        const val DATABASE_NAME = "abcd_library.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // compat: preserve existing v1 libraries when adding optional per-book accent override
                db.execSQL("ALTER TABLE books ADD COLUMN customAccentColor INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // compat: preserve existing v2 libraries when adding per-book summary chapter offset
                db.execSQL("ALTER TABLE books ADD COLUMN summaryChapterOffset INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // compat: preserve existing v3 libraries when adding per-book accent intensity
                db.execSQL("ALTER TABLE books ADD COLUMN accentIntensity REAL NOT NULL DEFAULT 1.0")
            }
        }

        @Volatile
        private var instance: AbcdDatabase? = null

        fun getInstance(context: Context): AbcdDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AbcdDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
