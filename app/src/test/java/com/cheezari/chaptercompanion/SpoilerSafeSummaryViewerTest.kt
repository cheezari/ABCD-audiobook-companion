package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoilerSafeSummaryViewerTest {

    @Test
    fun parseChapterSummarySectionsExtractsHeadingsAndNumbers() {
        val raw = """
            ## Prologue
            Before the journey begins.

            **Chapter 1: Departure**
            They leave the village.

            Chapter 2: The Crossing
            A storm hits the river.

            Epilogue
            Years later, peace returns.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(4, sections.size)
        assertEquals(1, sections[0].chapterNumber)
        assertEquals("Prologue", sections[0].heading)
        assertEquals(1, sections[1].chapterNumber)
        assertEquals("Chapter 1: Departure", sections[1].heading)
        assertEquals(2, sections[2].chapterNumber)
        assertEquals(4, sections[3].chapterNumber)
        assertEquals("Epilogue", sections[3].heading)
    }

    @Test
    fun resolveChapterDurationsSkipsIntroAndCreditsAndMatchesNumberedAndSpecialChapters() {
        val sections = listOf(
            ChapterSummarySection(1, "Prologue", "Opening."),
            ChapterSummarySection(1, "Chapter 1: Awakening", "First."),
            ChapterSummarySection(2, "Chapter 2: Journey", "Second."),
            ChapterSummarySection(4, "Epilogue", "Ending.")
        )
        val audioChapters = listOf(
            FinalChapter(0.0, "Opening Credits", 45.0),
            FinalChapter(45.0, "Intro", 30.0),
            FinalChapter(75.0, "Prologue", 300.0),
            FinalChapter(375.0, "Chapter 1", 1200.0),
            FinalChapter(1575.0, "Chapter 2", 1500.0),
            FinalChapter(3075.0, "Epilogue", 400.0),
            FinalChapter(3475.0, "Closing Credits", 90.0)
        )

        val mapped = resolveChapterDurationsForSummaries(sections, audioChapters)
        assertEquals(300.0, mapped[0]!!, 0.001)
        assertEquals(1200.0, mapped[1]!!, 0.001)
        assertEquals(1500.0, mapped[2]!!, 0.001)
        assertEquals(400.0, mapped[3]!!, 0.001)
    }

    @Test
    fun resolveChapterDurationsFallsBackToOrdinalWhenAudioTitlesAreGeneric() {
        val sections = listOf(
            ChapterSummarySection(1, "Chapter 1: Beginning", "One."),
            ChapterSummarySection(2, "Chapter 2: Middle", "Two.")
        )
        val audioChapters = listOf(
            FinalChapter(0.0, "Intro", 60.0),
            FinalChapter(60.0, "Track A", 900.0),
            FinalChapter(960.0, "Track B", 1100.0)
        )
        val mapped = resolveChapterDurationsForSummaries(sections, audioChapters)
        assertEquals(900.0, mapped[0]!!, 0.001)
        assertEquals(1100.0, mapped[1]!!, 0.001)
    }

    @Test
    fun resolveChapterDurationsReturnsEmptyWhenNoDurationsExist() {
        val sections = listOf(ChapterSummarySection(1, "Chapter 1", "Body."))
        val audioChapters = listOf(FinalChapter(0.0, "Chapter 1", durationSeconds = null))
        assertNull(resolveChapterDurationsForSummaries(sections, audioChapters)[0])
    }

    @Test
    fun findSectionIndexForChapterHandlesExactGapAndEmptyLists() {
        assertEquals(0, findSectionIndexForChapter(emptyList(), 5))
        val sections = listOf(
            ChapterSummarySection(1, "Chapter 1", "One."),
            ChapterSummarySection(3, "Chapter 3", "Three."),
            ChapterSummarySection(5, "Chapter 5", "Five.")
        )
        assertEquals(0, findSectionIndexForChapter(sections, 0))
        assertEquals(0, findSectionIndexForChapter(sections, 1))
        assertEquals(0, findSectionIndexForChapter(sections, 2))
        assertEquals(1, findSectionIndexForChapter(sections, 3))
        assertEquals(1, findSectionIndexForChapter(sections, 4))
        assertEquals(2, findSectionIndexForChapter(sections, 9))
    }

    @Test
    fun parseChapterSummarySectionsDropsIntroChatterAndStripsBoldMarkers() {
        val raw = """
            Sure! Here is a **spoiler-safe** recap for you:

            **Chapter 1: **The Beginning****
            **Alice** arrives at the harbor.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(1, sections.size)
        assertEquals(1, sections[0].chapterNumber)
        assertEquals("Chapter 1: The Beginning", sections[0].heading)
        assertEquals("Alice arrives at the harbor.", sections[0].body)
    }

    @Test
    fun parseChapterSummarySectionsPreservesUnheadedPlainNotes() {
        val raw = "Just a **quick** pasted note without headings."
        val sections = parseChapterSummarySections(raw)
        assertEquals(1, sections.size)
        assertEquals("Summary", sections[0].heading)
        assertEquals("Just a quick pasted note without headings.", sections[0].body)
    }

    @Test
    fun parseChapterSummarySectionsStripsMarkdownCodeFences() {
        val raw = """
            ```text
            Chapter 1: Departure
            Alice leaves home.

            She boards the train.
            ```
        """.trimIndent()
        val sections = parseChapterSummarySections(raw)
        assertEquals(1, sections.size)
        assertEquals("Chapter 1: Departure", sections[0].heading)
        assertEquals("Alice leaves home.\n\nShe boards the train.", sections[0].body)
    }

    @Test
    fun parseChapterSummarySectionsAssignsMonotonicPositionForRestartedParts() {
        val raw = """
            Part 1
            Chapter 1: Opening
            Start of part one.

            Chapter 2: Climax
            End of part one.

            Part 2
            Chapter 1: Reset
            Should stay locked past chapter 2.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(3, sections.size)
        assertEquals(1, sections[0].positionIndex)
        assertEquals(2, sections[1].positionIndex)
        assertEquals(3, sections[2].positionIndex)
        assertEquals(1, sections[2].chapterNumber)
    }

    @Test
    fun parseChapterSummarySectionsIgnoresBodyLinesStartingWithPart() {
        val raw = """
            Chapter 1: Harbor
            Part of the crew mutinies during the storm.
            Section leaders gather on deck.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(1, sections.size)
        assertEquals("Chapter 1: Harbor", sections[0].heading)
        assertEquals(
            "Part of the crew mutinies during the storm.\nSection leaders gather on deck.",
            sections[0].body
        )
    }

    @Test
    fun parseChapterSummarySectionsIgnoresProseStartingWithPrologueOrEpilogue() {
        val raw = """
            Chapter 1: Harbor
            Prologue events still haunt the captain.
            Epilogue details remain secret.

            **Prologue: Before the Storm**
            Years earlier, the ship launched.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(2, sections.size)
        assertEquals("Chapter 1: Harbor", sections[0].heading)
        assertEquals(
            "Prologue events still haunt the captain.\nEpilogue details remain secret.",
            sections[0].body
        )
        assertEquals("Prologue: Before the Storm", sections[1].heading)
        assertEquals(2, sections[1].positionIndex)
    }

    @Test
    fun findSectionIndexForChapterMatchesPositionIndexWhenChaptersRestart() {
        val sections = listOf(
            ChapterSummarySection(1, "Part 1 — Chapter 1: Opening", "One.", positionIndex = 1),
            ChapterSummarySection(2, "Chapter 2: Climax", "Two.", positionIndex = 2),
            ChapterSummarySection(1, "Part 2 — Chapter 1: Reset", "Three.", positionIndex = 3)
        )
        assertEquals(0, findSectionIndexForChapter(sections, 1))
        assertEquals(1, findSectionIndexForChapter(sections, 2))
        assertEquals(2, findSectionIndexForChapter(sections, 3))
        assertEquals(2, findSectionIndexForChapter(sections, 4))
    }

    @Test
    fun parseChapterSummarySectionsFoldsMarkdownPartDividers() {
        val raw = """
            # Part 1
            Chapter 1: Opening
            Start of part one.

            ## Part 2
            Chapter 1: Reset
            Start of part two.

            ## Part II: Exile
            Chapter 2: Return
            End of part two.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(3, sections.size)
        assertEquals(1, sections[0].positionIndex)
        assertEquals(1, sections[0].chapterNumber)
        assertEquals("Part 1 — Chapter 1: Opening", sections[0].heading)
        assertEquals(2, sections[1].positionIndex)
        assertEquals(1, sections[1].chapterNumber)
        assertEquals("Part 2 — Chapter 1: Reset", sections[1].heading)
        assertEquals(3, sections[2].positionIndex)
        assertEquals(2, sections[2].chapterNumber)
        assertEquals("Part II: Exile — Chapter 2: Return", sections[2].heading)
    }

    @Test
    fun parseChapterSummarySectionsIgnoresProseStartingWithLowercaseRomanLetters() {
        val raw = """
            Chapter 1: Harbor
            Part did not go smoothly.
            Section mid deck leaders met.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(1, sections.size)
        assertEquals("Chapter 1: Harbor", sections[0].heading)
        assertEquals(
            "Part did not go smoothly.\nSection mid deck leaders met.",
            sections[0].body
        )
    }

    @Test
    fun zeroHighestUnlockedLocksChapterOneAndDropdownUsesChapterPrefix() {
        assertTrue(isSummaryChapterLocked(chapterPositionIndex = 1, highestUnlockedChapter = 0))
        assertFalse(isSummaryChapterLocked(chapterPositionIndex = 1, highestUnlockedChapter = 1))
        assertTrue(isSummaryChapterLocked(chapterPositionIndex = 2, highestUnlockedChapter = 1))
        assertEquals("Chapter 1", formatSummaryChapterDropdownLabel(0))
        assertEquals("Chapter 3", formatSummaryChapterDropdownLabel(3))
    }

    @Test
    fun parseChapterSummarySectionsParsesStandaloneBoldPrologue() {
        val raw = """
            **Prologue**
            Before the journey begins.

            Chapter 1: Departure
            They leave home.
        """.trimIndent()

        val sections = parseChapterSummarySections(raw)
        assertEquals(2, sections.size)
        assertEquals("Prologue", sections[0].heading)
        assertEquals(1, sections[0].positionIndex)
        assertEquals("Before the journey begins.", sections[0].body)
        assertEquals("Chapter 1: Departure", sections[1].heading)
        assertEquals(2, sections[1].positionIndex)
    }

    @Test
    fun isSummaryChapterLockedUsesHighestUnlockedRatherThanRewoundLastListened() {
        val rewoundLastListenedChapter = 2
        val highestUnlockedChapter = 5

        assertFalse(isSummaryChapterLocked(rewoundLastListenedChapter, highestUnlockedChapter))
        assertFalse(isSummaryChapterLocked(3, highestUnlockedChapter))
        assertFalse(isSummaryChapterLocked(5, highestUnlockedChapter))
        assertTrue(isSummaryChapterLocked(6, highestUnlockedChapter))
        assertTrue(isSummaryChapterLocked(1, 0))
        assertTrue(isSummaryChapterLocked(2, 0))
    }
}
