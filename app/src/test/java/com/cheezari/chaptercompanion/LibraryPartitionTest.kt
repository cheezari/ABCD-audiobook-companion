package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryPartitionTest {

    private val playableA = SavedBookRecord(
        id = "a",
        title = "Dune",
        author = "Frank Herbert",
        isRead = false,
        audioState = AUDIO_STATE_PLAYABLE,
        updatedAtMillis = 300L,
        totalDurationSeconds = 100.0,
        currentPositionMs = 25_000L
    )
    private val playableB = SavedBookRecord(
        id = "b",
        title = "Foundation",
        author = "Isaac Asimov",
        isRead = false,
        audioState = AUDIO_STATE_PLAYABLE,
        updatedAtMillis = 200L,
        totalDurationSeconds = 100.0,
        currentPositionMs = 75_000L
    )
    private val summaryOnlyC = SavedBookRecord(
        id = "c",
        title = "Ancillary Justice",
        author = "Ann Leckie",
        isRead = false,
        audioState = AUDIO_STATE_SUMMARY_ONLY,
        updatedAtMillis = 400L,
        chapters = listOf(
            FinalChapter(0.0, "Ch 1", 60.0),
            FinalChapter(60.0, "Ch 2", 60.0)
        ),
        lastListenedChapter = 1
    )
    private val readPlayableD = SavedBookRecord(
        id = "d",
        title = "Hyperion",
        author = "Dan Simmons",
        isRead = true,
        audioState = AUDIO_STATE_PLAYABLE,
        updatedAtMillis = 500L
    )
    private val readSummaryE = SavedBookRecord(
        id = "e",
        title = "Babel",
        author = "R. F. Kuang",
        isRead = true,
        audioState = AUDIO_STATE_SUMMARY_ONLY,
        updatedAtMillis = 100L
    )

    private val allBooks = listOf(playableA, playableB, summaryOnlyC, readPlayableD, readSummaryE)

    @Test
    fun partitionLibraryBooksSplitsIntoThreeGroupsAndPrefersPlayableHero() {
        val result = partitionLibraryBooks(
            books = allBooks,
            query = "",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT
        )
        assertEquals("a", result.heroBook?.id)
        assertEquals(listOf("b"), result.playableBooks.map { it.id })
        assertEquals(listOf("c"), result.savedSummaryBooks.map { it.id })
        assertEquals(listOf("d", "e"), result.readBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksFallsBackToSummaryHeroAndHidesWhenAllRead() {
        val summaryOnlyResult = partitionLibraryBooks(
            books = listOf(summaryOnlyC, readPlayableD),
            query = "",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT
        )
        assertEquals("c", summaryOnlyResult.heroBook?.id)
        assertEquals(emptyList<String>(), summaryOnlyResult.playableBooks.map { it.id })
        assertEquals(emptyList<String>(), summaryOnlyResult.savedSummaryBooks.map { it.id })
        assertEquals(listOf("d"), summaryOnlyResult.readBooks.map { it.id })

        val allReadResult = partitionLibraryBooks(
            books = listOf(readPlayableD, readSummaryE),
            query = "",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT
        )
        assertNull(allReadResult.heroBook)
        assertEquals(emptyList<String>(), allReadResult.playableBooks.map { it.id })
        assertEquals(emptyList<String>(), allReadResult.savedSummaryBooks.map { it.id })
        assertEquals(listOf("d", "e"), allReadResult.readBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksAppliesAllFilterOptions() {
        val booksFilter = partitionLibraryBooks(
            books = allBooks,
            query = "",
            filter = LibraryFilterOption.BOOKS,
            sort = LibrarySortOption.RECENT
        )
        assertNull(booksFilter.heroBook)
        assertEquals(listOf("a", "b"), booksFilter.playableBooks.map { it.id })
        assertEquals(emptyList<String>(), booksFilter.savedSummaryBooks.map { it.id })
        assertEquals(emptyList<String>(), booksFilter.readBooks.map { it.id })

        val summariesFilter = partitionLibraryBooks(
            books = allBooks,
            query = "",
            filter = LibraryFilterOption.SAVED_SUMMARIES,
            sort = LibrarySortOption.RECENT
        )
        assertNull(summariesFilter.heroBook)
        assertEquals(emptyList<String>(), summariesFilter.playableBooks.map { it.id })
        assertEquals(listOf("c"), summariesFilter.savedSummaryBooks.map { it.id })
        assertEquals(emptyList<String>(), summariesFilter.readBooks.map { it.id })

        val readFilter = partitionLibraryBooks(
            books = allBooks,
            query = "",
            filter = LibraryFilterOption.READ,
            sort = LibrarySortOption.RECENT
        )
        assertNull(readFilter.heroBook)
        assertEquals(emptyList<String>(), readFilter.playableBooks.map { it.id })
        assertEquals(emptyList<String>(), readFilter.savedSummaryBooks.map { it.id })
        assertEquals(listOf("d", "e"), readFilter.readBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksAppliesAllSortOptions() {
        val byTitle = partitionLibraryBooks(
            books = listOf(readPlayableD, readSummaryE),
            query = "",
            filter = LibraryFilterOption.READ,
            sort = LibrarySortOption.TITLE
        )
        assertEquals(listOf("e", "d"), byTitle.readBooks.map { it.id })

        val noAuthor = playableA.copy(id = "z", title = "Zero", author = "")
        val byAuthor = partitionLibraryBooks(
            books = listOf(noAuthor, playableB, playableA),
            query = "",
            filter = LibraryFilterOption.BOOKS,
            sort = LibrarySortOption.AUTHOR
        )
        assertEquals(listOf("a", "b", "z"), byAuthor.playableBooks.map { it.id })

        val byProgress = partitionLibraryBooks(
            books = listOf(playableA, playableB),
            query = "",
            filter = LibraryFilterOption.BOOKS,
            sort = LibrarySortOption.PROGRESS
        )
        assertEquals(listOf("b", "a"), byProgress.playableBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksHidesHeroAndFiltersAcrossGroupsWhenSearching() {
        val result = partitionLibraryBooks(
            books = allBooks,
            query = "her",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT
        )
        assertNull(result.heroBook)
        assertEquals(listOf("a"), result.playableBooks.map { it.id })
        assertEquals(emptyList<String>(), result.savedSummaryBooks.map { it.id })
        assertEquals(emptyList<String>(), result.readBooks.map { it.id })

        val readMatch = partitionLibraryBooks(
            books = allBooks,
            query = "babel",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT
        )
        assertNull(readMatch.heroBook)
        assertEquals(emptyList<String>(), readMatch.playableBooks.map { it.id })
        assertEquals(emptyList<String>(), readMatch.savedSummaryBooks.map { it.id })
        assertEquals(listOf("e"), readMatch.readBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksPrefersCurrentBookIdOverMoreRecentlyEditedBook() {
        val result = partitionLibraryBooks(
            books = allBooks,
            query = "",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT,
            currentBookId = "b"
        )
        assertEquals("b", result.heroBook?.id)
        assertEquals(listOf("a"), result.playableBooks.map { it.id })
        assertEquals(listOf("c"), result.savedSummaryBooks.map { it.id })
        assertEquals(listOf("d", "e"), result.readBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksFallsBackWhenCurrentBookIdIsReadOrMissing() {
        val readTarget = partitionLibraryBooks(
            books = allBooks,
            query = "",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT,
            currentBookId = "d"
        )
        assertEquals("a", readTarget.heroBook?.id)

        val missingTarget = partitionLibraryBooks(
            books = allBooks,
            query = "",
            filter = LibraryFilterOption.ALL,
            sort = LibrarySortOption.RECENT,
            currentBookId = "unknown"
        )
        assertEquals("a", missingTarget.heroBook?.id)
    }
}
