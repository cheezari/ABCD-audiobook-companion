package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBackupTest {

    @Test
    fun mergeImportedBooksIntoEmptyLibraryPreservesFields() {
        val chapters = listOf(
            FinalChapter(startSeconds = 0.0, title = "Chapter 1", durationSeconds = 600.0),
            FinalChapter(startSeconds = 600.0, title = "Chapter 2", durationSeconds = 720.0)
        )
        val importedBook = SavedBookRecord(
            id = "book-1",
            title = "Dune",
            author = "Frank Herbert",
            lastListenedChapter = 2,
            savedSummaryText = "Chapter 1: Arrakis\n• Paul leaves Caladan.",
            chapters = chapters,
            updatedAtMillis = 5000L,
            listeningSpeedOverride = 1.5f,
            isRead = true
        )

        val result = mergeImportedBooks(existing = emptyList(), imported = listOf(importedBook))
        assertEquals(1, result.addedCount)
        assertEquals(0, result.updatedCount)
        assertEquals(1, result.mergedBooks.size)

        val restored = result.mergedBooks.first()
        assertEquals("Chapter 1: Arrakis\n• Paul leaves Caladan.", restored.savedSummaryText)
        assertEquals(2, restored.lastListenedChapter)
        assertEquals(chapters, restored.chapters)
        assertEquals(1.5f, restored.listeningSpeedOverride)
        assertTrue(restored.isRead)
    }

    @Test
    fun mergeImportedBooksUpdatesMatchingIdsKeepsExistingAndSorts() {
        val existingA = SavedBookRecord(
            id = "a",
            title = "Dune",
            author = "Frank Herbert",
            coverFilePath = "/covers/a.jpg",
            updatedAtMillis = 1000L
        )
        val existingB = SavedBookRecord(
            id = "b",
            title = "Foundation",
            author = "Isaac Asimov",
            updatedAtMillis = 2000L
        )
        val importedA = SavedBookRecord(
            id = "a",
            title = "Dune (Updated)",
            author = "Frank Herbert",
            coverFilePath = "",
            savedSummaryText = "Chapter 1: Summary",
            updatedAtMillis = 3000L
        )
        val importedC = SavedBookRecord(
            id = "c",
            title = "Hyperion",
            author = "Dan Simmons",
            updatedAtMillis = 2500L
        )

        val result = mergeImportedBooks(
            existing = listOf(existingA, existingB),
            imported = listOf(importedA, importedC)
        )

        assertEquals(1, result.addedCount)
        assertEquals(1, result.updatedCount)
        assertEquals(listOf("a", "c", "b"), result.mergedBooks.map { it.id })
        assertEquals("Dune (Updated)", result.mergedBooks[0].title)
        assertEquals("/covers/a.jpg", result.mergedBooks[0].coverFilePath)
        assertEquals("Chapter 1: Summary", result.mergedBooks[0].savedSummaryText)
    }

    @Test
    fun mergeImportedBooksReplacesCoverWhenIncomingPathIsPresent() {
        val existing = SavedBookRecord(
            id = "a",
            title = "Dune",
            author = "Frank Herbert",
            coverFilePath = "/old/a.jpg",
            updatedAtMillis = 1000L
        )
        val imported = existing.copy(
            coverFilePath = "/new/a.jpg",
            updatedAtMillis = 2000L
        )

        val result = mergeImportedBooks(existing = listOf(existing), imported = listOf(imported))
        assertEquals("/new/a.jpg", result.mergedBooks.first().coverFilePath)
    }

    @Test
    fun mergeImportedBooksDeduplicatesImportedListByNewerTimestamp() {
        val older = SavedBookRecord(
            id = "dup",
            title = "Old Title",
            author = "Author",
            updatedAtMillis = 1000L
        )
        val newer = SavedBookRecord(
            id = "dup",
            title = "New Title",
            author = "Author",
            updatedAtMillis = 4000L
        )

        val result = mergeImportedBooks(existing = emptyList(), imported = listOf(newer, older))
        assertEquals(1, result.addedCount)
        assertEquals(0, result.updatedCount)
        assertEquals("New Title", result.mergedBooks.first().title)
    }

    @Test
    fun defaultLibraryBackupFileNameMatchesExpectedDateFormat() {
        val name = defaultLibraryBackupFileName()
        assertTrue(Regex("^abcd_library_backup_\\d{4}-\\d{2}-\\d{2}\\.json$").matches(name))
    }

    @Test
    fun mergeImportedBooksReconcilesAudioStateWithLocalFiles() {
        val existingLinked = SavedBookRecord(
            id = "linked",
            title = "Dune",
            author = "Frank Herbert",
            audioState = AUDIO_STATE_PLAYABLE,
            audioFileUri = "content://local/dune.m4b",
            updatedAtMillis = 1000L
        )
        val existingUnlinked = SavedBookRecord(
            id = "unlinked",
            title = "Foundation",
            author = "Isaac Asimov",
            audioState = AUDIO_STATE_PLAYABLE,
            audioFileUri = null,
            updatedAtMillis = 1000L
        )
        val incomingOlderLinked = existingLinked.copy(
            title = "Dune (Restored)",
            audioState = AUDIO_STATE_SUMMARY_ONLY,
            audioFileUri = null,
            updatedAtMillis = 2000L
        )
        val incomingClaimingPlayable = existingUnlinked.copy(
            audioState = AUDIO_STATE_PLAYABLE,
            audioFileUri = null,
            updatedAtMillis = 2000L
        )
        val incomingNewPlayable = SavedBookRecord(
            id = "new-book",
            title = "Hyperion",
            author = "Dan Simmons",
            audioState = AUDIO_STATE_PLAYABLE,
            audioFileUri = "content://other-device/hyperion.m4b",
            updatedAtMillis = 3000L
        )

        val result = mergeImportedBooks(
            existing = listOf(existingLinked, existingUnlinked),
            imported = listOf(incomingOlderLinked, incomingClaimingPlayable, incomingNewPlayable)
        )
        val byId = result.mergedBooks.associateBy { it.id }

        assertEquals(AUDIO_STATE_PLAYABLE, byId.getValue("linked").audioState)
        assertEquals("content://local/dune.m4b", byId.getValue("linked").audioFileUri)
        assertEquals("Dune (Restored)", byId.getValue("linked").title)

        assertEquals(AUDIO_STATE_SUMMARY_ONLY, byId.getValue("unlinked").audioState)
        assertEquals(null, byId.getValue("unlinked").audioFileUri)

        assertEquals(AUDIO_STATE_SUMMARY_ONLY, byId.getValue("new-book").audioState)
        assertEquals(null, byId.getValue("new-book").audioFileUri)
    }

    @Test
    fun formatBackupSummaryMessagesCoverSingularPluralAndMixed() {
        assertEquals("Exported 1 book to backup.", formatLibraryExportSummary(1))
        assertEquals("Exported 4 books to backup.", formatLibraryExportSummary(4))

        assertEquals(
            "Imported 1 book.",
            formatLibraryImportSummary(LibraryImportMergeResult(emptyList(), addedCount = 1, updatedCount = 0))
        )
        assertEquals(
            "Imported 3 books.",
            formatLibraryImportSummary(LibraryImportMergeResult(emptyList(), addedCount = 3, updatedCount = 0))
        )
        assertEquals(
            "Updated 1 book from backup.",
            formatLibraryImportSummary(LibraryImportMergeResult(emptyList(), addedCount = 0, updatedCount = 1))
        )
        assertEquals(
            "Updated 2 books from backup.",
            formatLibraryImportSummary(LibraryImportMergeResult(emptyList(), addedCount = 0, updatedCount = 2))
        )
        assertEquals(
            "Imported 2 new and updated 1 existing.",
            formatLibraryImportSummary(LibraryImportMergeResult(emptyList(), addedCount = 2, updatedCount = 1))
        )
    }

    @Test
    fun customAccentColorRoundTripsThroughJsonAndRoomMappers() {
        val yellow = 0xFFF4C430.toInt()
        val withColor = SavedBookRecord(
            id = "accent-1",
            title = "Project Hail Mary",
            author = "Andy Weir",
            customAccentColor = yellow
        )
        val restoredFromJson = SavedBookRecord.fromJson(withColor.toJson())
        assertEquals(yellow, restoredFromJson.customAccentColor)

        val entity = withColor.toBookEntity()
        assertEquals(yellow, entity.customAccentColor)
        assertEquals(yellow, toSavedBookRecord(entity, emptyList(), emptyList(), emptyList()).customAccentColor)

        val withoutColor = withColor.copy(id = "accent-2", customAccentColor = null)
        assertEquals(null, SavedBookRecord.fromJson(withoutColor.toJson()).customAccentColor)
        assertEquals(null, withoutColor.toBookEntity().customAccentColor)
    }

    @Test
    fun mergeImportedBooksPreservesCustomAccentColor() {
        val yellow = 0xFFF4C430.toInt()
        val teal = 0xFF2E8B99.toInt()
        val existing = SavedBookRecord(
            id = "a",
            title = "Dune",
            author = "Frank Herbert",
            customAccentColor = yellow,
            updatedAtMillis = 1000L
        )
        val incomingNull = existing.copy(title = "Dune Revised", customAccentColor = null, updatedAtMillis = 2000L)
        val keepExisting = mergeImportedBooks(listOf(existing), listOf(incomingNull))
        assertEquals(yellow, keepExisting.mergedBooks.first().customAccentColor)

        val incomingTeal = existing.copy(customAccentColor = teal, updatedAtMillis = 3000L)
        val overwriteWithIncoming = mergeImportedBooks(listOf(existing), listOf(incomingTeal))
        assertEquals(teal, overwriteWithIncoming.mergedBooks.first().customAccentColor)
    }

    @Test
    fun parseOpenLibraryCoverCandidatesDeduplicatesSkipsInvalidAndCapsCount() {
        val json = """
            {
              "docs": [
                {"title": "Dune", "author_name": ["Frank Herbert"], "cover_i": 101, "first_publish_year": 1965},
                {"title": "Duplicate", "author_name": ["Frank Herbert"], "cover_i": 101, "first_publish_year": 1965},
                {"title": "No Cover", "author_name": ["Nobody"]},
                {"title": "Zero Cover", "cover_i": 0},
                {"title": "Dune Messiah", "author_name": ["Frank Herbert"], "cover_i": 202, "first_publish_year": 1969},
                {"title": "Children of Dune", "cover_i": 303}
              ]
            }
        """.trimIndent()

        val candidates = parseOpenLibraryCoverCandidates(json, maxCount = 2)
        assertEquals(2, candidates.size)
        assertEquals(101, candidates[0].coverId)
        assertEquals("Dune", candidates[0].title)
        assertEquals("Frank Herbert • 1965", candidates[0].subtitle)
        assertEquals(202, candidates[1].coverId)
        assertEquals("Dune Messiah", candidates[1].title)

        assertEquals(emptyList<OpenLibraryCoverCandidate>(), parseOpenLibraryCoverCandidates("", maxCount = 6))
        assertEquals(emptyList<OpenLibraryCoverCandidate>(), parseOpenLibraryCoverCandidates("not json", maxCount = 6))
    }
}
