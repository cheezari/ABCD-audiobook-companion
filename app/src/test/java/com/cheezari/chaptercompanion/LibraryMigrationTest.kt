package com.cheezari.chaptercompanion

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LibraryMigrationTest {

    @Test
    fun parseLegacyLibraryJsonParsesValidArray() {
        val raw = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", "book-old")
                    put("title", "Foundation")
                    put("author", "Isaac Asimov")
                    put("lastListenedChapter", 2)
                    put("updatedAtMillis", 1000L)
                }
            )
            put(
                JSONObject().apply {
                    put("id", "book-new")
                    put("title", "Dune")
                    put("author", "Frank Herbert")
                    put("lastListenedChapter", 4)
                    put("savedSummaryText", "Chapter 1: Arrakis\n• Paul leaves Caladan.")
                    put("updatedAtMillis", 5000L)
                    put("chapters", JSONArray().apply {
                        put(JSONObject().apply {
                            put("startSeconds", 0.0)
                            put("title", "Chapter 1")
                            put("durationSeconds", 600.0)
                        })
                    })
                    put("exportHistory", JSONArray().apply {
                        put(JSONObject().apply {
                            put("id", "exp-1")
                            put("exportedAtMillis", 4500L)
                            put("fileLabel", "dune.m4b")
                            put("chapterCount", 1)
                        })
                    })
                }
            )
        }.toString()

        val result = parseLegacyLibraryJson(raw)
        assertTrue(result is LegacyLibraryParseResult.Success)
        val books = (result as LegacyLibraryParseResult.Success).books
        assertEquals(listOf("book-new", "book-old"), books.map { it.id })
        assertEquals("Chapter 1: Arrakis\n• Paul leaves Caladan.", books[0].savedSummaryText)
        assertEquals(4, books[0].lastListenedChapter)
        assertEquals(4, books[0].highestUnlockedChapter)
        assertEquals(0, books[0].summaryChapterOffset)
        assertEquals("SUMMARY_ONLY", books[0].audioState)
        assertEquals(0L, books[0].currentPositionMs)
        assertTrue(books[0].syncSummariesWithPlayback)
        assertEquals(1, books[0].chapters.size)
        assertEquals(1, books[0].exportHistory.size)
    }

    @Test
    fun parseLegacyLibraryJsonReturnsSuccessEmptyForBlankText() {
        val emptyResult = parseLegacyLibraryJson("")
        val whitespaceResult = parseLegacyLibraryJson("   \n\t  ")

        assertEquals(LegacyLibraryParseResult.Success(emptyList()), emptyResult)
        assertEquals(LegacyLibraryParseResult.Success(emptyList()), whitespaceResult)
    }

    @Test
    fun parseLegacyLibraryJsonReturnsCorruptForInvalidJson() {
        val secretTitle = "SecretBookTitleForPrivacyCheck"
        val invalidSyntax = parseLegacyLibraryJson("{ \"$secretTitle\": broken")
        assertTrue(invalidSyntax is LegacyLibraryParseResult.Corrupt)
        assertFalse((invalidSyntax as LegacyLibraryParseResult.Corrupt).reason.contains(secretTitle))

        val objectRoot = parseLegacyLibraryJson("""{"title":"$secretTitle"}""")
        assertTrue(objectRoot is LegacyLibraryParseResult.Corrupt)

        val badEntry = parseLegacyLibraryJson("""["$secretTitle"]""")
        assertTrue(badEntry is LegacyLibraryParseResult.Corrupt)
    }

    @Test
    fun bookRecordRoundTripsThroughRoomEntitiesKeepingSavedSummaryText() {
        val record = SavedBookRecord(
            id = "book-1",
            title = "Hyperion",
            author = "Dan Simmons",
            sourceFileName = "hyperion.m4b",
            sourceExtension = "m4b",
            coverFilePath = "/covers/book-1.jpg",
            lastListenedChapter = 3,
            savedSummaryText = "Chapter 1: Prologue\n• Pilgrims gather.",
            chapters = listOf(
                FinalChapter(startSeconds = 0.0, title = "Prologue", durationSeconds = 300.5),
                FinalChapter(startSeconds = 300.5, title = "Chapter 1", durationSeconds = null)
            ),
            exportHistory = listOf(
                ExportRecord(
                    id = "exp-older",
                    exportedAtMillis = 1000L,
                    fileLabel = "first.m4b",
                    chapterCount = 2
                ),
                ExportRecord(
                    id = "exp-newer",
                    exportedAtMillis = 2000L,
                    fileLabel = "second.m4b",
                    chapterCount = 2
                )
            ),
            updatedAtMillis = 9000L,
            totalDurationSeconds = 7200.25,
            listeningSpeedOverride = 1.35f,
            isRead = false,
            audioState = "PLAYABLE",
            currentPositionMs = 456789L,
            highestUnlockedChapter = 0,
            syncSummariesWithPlayback = false,
            summaryChapterOffset = -2,
            accentIntensity = 1.45f
        )

        val bookEntity = record.toBookEntity()
        val chapterEntities = record.toChapterEntities()
        val exportEntities = record.toExportRecordEntities()

        assertEquals("Chapter 1: Prologue\n• Pilgrims gather.", bookEntity.savedSummaryText)
        assertEquals("PLAYABLE", bookEntity.audioState)
        assertEquals(456789L, bookEntity.currentPositionMs)
        assertEquals(0, bookEntity.highestUnlockedChapter)
        assertFalse(bookEntity.syncSummariesWithPlayback)
        assertEquals(-2, bookEntity.summaryChapterOffset)
        assertEquals(1.45f, bookEntity.accentIntensity, 0.001f)
        assertEquals(2, chapterEntities.size)
        assertEquals(300500L, chapterEntities[0].endMs)
        assertNull(chapterEntities[1].endMs)

        val restored = toSavedBookRecord(
            book = bookEntity,
            chapters = chapterEntities.reversed(),
            exportHistory = exportEntities,
            files = emptyList()
        )
        assertEquals(record.id, restored.id)
        assertEquals(record.title, restored.title)
        assertEquals(record.author, restored.author)
        assertEquals(record.sourceFileName, restored.sourceFileName)
        assertEquals(record.sourceExtension, restored.sourceExtension)
        assertEquals(record.coverFilePath, restored.coverFilePath)
        assertEquals(record.lastListenedChapter, restored.lastListenedChapter)
        assertEquals(record.savedSummaryText, restored.savedSummaryText)
        assertEquals(record.chapters, restored.chapters)
        assertEquals(listOf("exp-newer", "exp-older"), restored.exportHistory.map { it.id })
        assertEquals(record.updatedAtMillis, restored.updatedAtMillis)
        assertEquals(record.totalDurationSeconds, restored.totalDurationSeconds)
        assertEquals(record.listeningSpeedOverride, restored.listeningSpeedOverride)
        assertEquals(record.isRead, restored.isRead)
        assertEquals(record.audioState, restored.audioState)
        assertEquals(record.currentPositionMs, restored.currentPositionMs)
        assertEquals(record.highestUnlockedChapter, restored.highestUnlockedChapter)
        assertEquals(record.syncSummariesWithPlayback, restored.syncSummariesWithPlayback)
        assertEquals(record.summaryChapterOffset, restored.summaryChapterOffset)
        assertEquals(record.accentIntensity, restored.accentIntensity, 0.001f)
    }

    @Test
    fun savedBookRecordJsonRoundTripsNewPortableFieldsAndAcceptsLegacyV1() {
        val portable = SavedBookRecord(
            id = "book-portable",
            title = "Project Hail Mary",
            author = "Andy Weir",
            lastListenedChapter = 3,
            savedSummaryText = "Chapter 1: Awakening\n• Ryland wakes up.",
            updatedAtMillis = 7777L,
            audioState = "PLAYABLE",
            currentPositionMs = 123456L,
            highestUnlockedChapter = 0,
            syncSummariesWithPlayback = false,
            summaryChapterOffset = -3,
            accentIntensity = 0.65f
        )

        val json = portable.toJson()
        assertEquals("PLAYABLE", json.getString("audioState"))
        assertEquals(123456L, json.getLong("currentPositionMs"))
        assertEquals(0, json.getInt("highestUnlockedChapter"))
        assertFalse(json.getBoolean("syncSummariesWithPlayback"))
        assertEquals(-3, json.getInt("summaryChapterOffset"))
        assertEquals(0.65, json.getDouble("accentIntensity"), 0.001)
        assertFalse(json.has("bookFiles"))
        assertFalse(json.has("openRouterApiKey"))
        assertFalse(json.has("hardcoverToken"))

        val roundTripped = SavedBookRecord.fromJson(json)
        assertEquals("PLAYABLE", roundTripped.audioState)
        assertEquals(123456L, roundTripped.currentPositionMs)
        assertEquals(0, roundTripped.highestUnlockedChapter)
        assertFalse(roundTripped.syncSummariesWithPlayback)
        assertEquals(-3, roundTripped.summaryChapterOffset)
        assertEquals(0.65f, roundTripped.accentIntensity, 0.001f)

        val legacyV1 = JSONObject().apply {
            put("id", "v1-id")
            put("title", "Legacy Book")
            put("author", "Old Author")
            put("lastListenedChapter", 4)
            put("updatedAtMillis", 1234L)
        }
        val fromV1 = SavedBookRecord.fromJson(legacyV1)
        assertEquals("SUMMARY_ONLY", fromV1.audioState)
        assertEquals(0L, fromV1.currentPositionMs)
        assertEquals(4, fromV1.highestUnlockedChapter)
        assertTrue(fromV1.syncSummariesWithPlayback)

        val badState = JSONObject(legacyV1.toString()).apply {
            put("audioState", "UNKNOWN_VALUE")
            put("currentPositionMs", -50L)
        }
        val normalized = SavedBookRecord.fromJson(badState)
        assertEquals("SUMMARY_ONLY", normalized.audioState)
        assertEquals(0L, normalized.currentPositionMs)
    }

    @Test
    fun backupCorruptLegacyFileDeduplicatesIdenticalBytesAndKeepsDifferentContent() {
        val tempDir = Files.createTempDirectory("abcd-corrupt-backup-test").toFile()
        try {
            val source = File(tempDir, LEGACY_LIBRARY_FILE_NAME)
            source.writeText("{bad1")

            assertFalse(hasMatchingCorruptBackup(source, tempDir))
            assertTrue(backupCorruptLegacyFile(source, nowMillis = 1000L))
            assertTrue(hasMatchingCorruptBackup(source, tempDir))

            assertTrue(backupCorruptLegacyFile(source, nowMillis = 2000L))
            val afterRepeat = tempDir.listFiles { f -> f.name.startsWith("abcd_library_books.corrupt.") }
                ?.map { it.name }
                .orEmpty()
            assertEquals(listOf("abcd_library_books.corrupt.1000.json"), afterRepeat)

            source.writeText("{bad2")
            assertFalse(hasMatchingCorruptBackup(source, tempDir))
            assertTrue(backupCorruptLegacyFile(source, nowMillis = 3000L))
            val afterChange = tempDir.listFiles { f -> f.name.startsWith("abcd_library_books.corrupt.") }
                ?.map { it.name }
                ?.sorted()
                .orEmpty()
            assertEquals(
                listOf(
                    "abcd_library_books.corrupt.1000.json",
                    "abcd_library_books.corrupt.3000.json"
                ),
                afterChange
            )
            assertEquals("{bad2", source.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun toJsonExcludesDeviceSpecificAudioFileUri() {
        val record = SavedBookRecord(
            id = "book-1",
            title = "Dune",
            author = "Frank Herbert",
            audioState = AUDIO_STATE_PLAYABLE,
            audioFileUri = "content://com.android.externalstorage.documents/document/primary%3AAudiobooks%2Fdune.m4b"
        )
        val json = record.toJson()
        assertFalse(json.has("audioFileUri"))
        assertEquals(AUDIO_STATE_PLAYABLE, json.getString("audioState"))
    }

    @Test
    fun toSavedBookRecordMapsFirstBookFileUriAndPreservesStateWhenMissing() {
        val book = SavedBookRecord(
            id = "book-2",
            title = "Foundation",
            author = "Isaac Asimov",
            audioState = AUDIO_STATE_PLAYABLE,
            savedSummaryText = "Chapter 1: The Psychohistorians",
            highestUnlockedChapter = 3
        ).toBookEntity()
        val file = BookFileEntity("book-2_file_0", "book-2", "content://uri/f.mp3", 0, 60_000L)
        val linked = toSavedBookRecord(book, emptyList(), emptyList(), listOf(file))
        assertEquals("content://uri/f.mp3", linked.audioFileUri)
        val missing = toSavedBookRecord(book.copy(audioState = AUDIO_STATE_SUMMARY_ONLY), emptyList(), emptyList(), emptyList())
        assertNull(missing.audioFileUri)
        assertEquals("Chapter 1: The Psychohistorians", missing.savedSummaryText)
        assertEquals(3, missing.highestUnlockedChapter)
    }
}
