package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoilerSafeSummaryViewerTest {
    @Test
    fun parseChapterSummarySectionsStripsMultipleHashesAndBold() {
        val raw = """
            ### Chapter 1: Arrival
            The ship lands.
            **Chapter 2: Departure**
            The crew leaves.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)

        assertEquals(2, sections.size)
        assertEquals("Chapter 1: Arrival", sections[0].heading)
        assertEquals(1, sections[0].chapterNumber)
        assertEquals("Chapter 2: Departure", sections[1].heading)
        assertEquals(2, sections[1].chapterNumber)
    }

    @Test
    fun parseChapterSummarySectionsKeepsUnnumberedTrailingSectionAfterSkippedNumbers() {
        val raw = """
            Prologue
            A quiet opening.
            Chapter 5: Turning Point
            Everything shifts.
            Epilogue
            A final reflection.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)

        assertEquals(3, sections.size)
        assertEquals(1, sections[0].chapterNumber)
        assertEquals(5, sections[1].chapterNumber)
        assertEquals(6, sections[2].chapterNumber)
    }

    @Test
    fun parseChapterSummarySectionsHandlesEmptyAndPlainText() {
        assertTrue(parseChapterSummarySections("   ").isEmpty())

        val plain = parseChapterSummarySections("Just a short overview without headers.")
        assertEquals(1, plain.size)
        assertEquals(1, plain[0].chapterNumber)
        assertEquals("Just a short overview without headers.", plain[0].body)
    }
}
