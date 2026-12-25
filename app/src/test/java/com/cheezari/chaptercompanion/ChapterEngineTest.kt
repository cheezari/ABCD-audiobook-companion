package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterEngineTest {
    @Test
    fun formatHmsFormatsNormalAndInvalidValues() {
        assertEquals("00:00:00", formatHms(0.0))
        assertEquals("01:02:05", formatHms(3725.9))
        assertEquals("00:00:00", formatHms(-10.0))
        assertEquals("00:00:00", formatHms(Double.NaN))
        assertEquals("00:00:00", formatHms(Double.POSITIVE_INFINITY))
        assertEquals("00:00:00", formatHms(Double.NEGATIVE_INFINITY))
    }

    @Test
    fun parseTimestampInputAcceptsValidAndRejectsNonFinite() {
        assertEquals(95.5, parseTimestampInput("95.5")!!, 0.0001)
        assertEquals(95.0, parseTimestampInput("01:35")!!, 0.0001)
        assertEquals(3725.0, parseTimestampInput("01:02:05")!!, 0.0001)
        assertNull(parseTimestampInput(""))
        assertNull(parseTimestampInput("-5"))
        assertNull(parseTimestampInput("NaN"))
        assertNull(parseTimestampInput("Infinity"))
        assertNull(parseTimestampInput("01:Infinity"))
        assertNull(parseTimestampInput("1:2:3:4"))
    }

    @Test
    fun computeFinalChaptersSortsAndSkipsUnchecked() {
        val pauses = listOf(
            SilencePause(id = 1L, startSeconds = 120.0, isSelected = true),
            SilencePause(id = 2L, startSeconds = 60.0, isSelected = false),
            SilencePause(id = 3L, startSeconds = 10.0, isSelected = true, presetOption = "Intro"),
            SilencePause(id = 4L, startSeconds = 30.0, isSelected = true, presetOption = "[Custom Freetext]", customTitle = " "),
            SilencePause(id = 5L, startSeconds = 90.0, isSelected = true, presetOption = "[Custom Freetext]", customTitle = "The Map")
        )

        val result = computeFinalChapters(pauses)

        assertEquals(
            listOf(
                FinalChapter(10.0, "Intro"),
                FinalChapter(30.0, "Chapter 1"),
                FinalChapter(90.0, "The Map"),
                FinalChapter(120.0, "Chapter 2")
            ),
            result
        )
    }

    @Test
    fun escapeFfmetadataValueEscapesSpecialCharsAndNewlines() {
        val raw = "Part\\1 = Title; #2\r\nLine\nEnd"
        assertEquals("""Part\\1 \= Title\; \#2 Line End""", escapeFfmetadataValue(raw))
    }
}
