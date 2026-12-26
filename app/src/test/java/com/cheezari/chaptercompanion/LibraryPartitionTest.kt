package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryPartitionTest {

    private val bookA = SavedBookRecord(id = "a", title = "Dune", author = "Frank Herbert", isRead = false)
    private val bookB = SavedBookRecord(id = "b", title = "Foundation", author = "Isaac Asimov", isRead = false)
    private val bookC = SavedBookRecord(id = "c", title = "Hyperion", author = "Dan Simmons", isRead = true)

    @Test
    fun partitionLibraryBooksPlacesReadBooksInBottomCategory() {
        val result = partitionLibraryBooks(listOf(bookA, bookB, bookC), query = "")
        assertEquals("a", result.heroBook?.id)
        assertEquals(listOf("b"), result.savedUnreadBooks.map { it.id })
        assertEquals(listOf("c"), result.readBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksHidesHeroWhenAllBooksAreRead() {
        val allRead = listOf(bookA.copy(isRead = true), bookC)
        val result = partitionLibraryBooks(allRead, query = "")
        assertNull(result.heroBook)
        assertEquals(emptyList<String>(), result.savedUnreadBooks.map { it.id })
        assertEquals(listOf("a", "c"), result.readBooks.map { it.id })
    }

    @Test
    fun partitionLibraryBooksFiltersUnreadAndReadWhenSearching() {
        val result = partitionLibraryBooks(listOf(bookA, bookB, bookC), query = "her")
        assertNull(result.heroBook)
        assertEquals(listOf("a"), result.savedUnreadBooks.map { it.id })
        assertEquals(emptyList<String>(), result.readBooks.map { it.id })

        val readMatch = partitionLibraryBooks(listOf(bookA, bookB, bookC), query = "hyperion")
        assertNull(readMatch.heroBook)
        assertEquals(emptyList<String>(), readMatch.savedUnreadBooks.map { it.id })
        assertEquals(listOf("c"), readMatch.readBooks.map { it.id })
    }
}
