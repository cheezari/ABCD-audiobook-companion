package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterEngineTest {

    @Test
    fun formatHmsFormatsHoursMinutesSecondsAndGuardsInvalidValues() {
        assertEquals("00:00:00", formatHms(-5.0))
        assertEquals("00:00:00", formatHms(Double.NaN))
        assertEquals("00:01:35", formatHms(95.9))
        assertEquals("01:02:03", formatHms(3723.0))
    }

    @Test
    fun parseTimestampInputSupportsSecondsMmSsAndHhMmSs() {
        assertEquals(95.5, parseTimestampInput("95.5")!!, 0.001)
        assertEquals(95.0, parseTimestampInput("01:35")!!, 0.001)
        assertEquals(3723.0, parseTimestampInput("01:02:03")!!, 0.001)
        assertNull(parseTimestampInput(""))
        assertNull(parseTimestampInput("-10"))
        assertNull(parseTimestampInput("1:2:3:4"))
        assertNull(parseTimestampInput("abc"))
    }

    @Test
    fun computeFinalChaptersSortsChronologicallyAndSkipsUncheckedPauses() {
        val pauses = listOf(
            SilencePause(id = 1, startSeconds = 120.0, isSelected = true, presetOption = "[Sequential Chapter]"),
            SilencePause(id = 2, startSeconds = 0.0, isSelected = true, presetOption = "Intro"),
            SilencePause(id = 3, startSeconds = 60.0, isSelected = false, presetOption = "[Sequential Chapter]"),
            SilencePause(id = 4, startSeconds = 300.0, isSelected = true, presetOption = "[Custom Freetext]", customTitle = "Turning Point"),
            SilencePause(id = 5, startSeconds = 420.0, isSelected = true, presetOption = "[Sequential Chapter]")
        )
        val result = computeFinalChapters(pauses)
        assertEquals(
            listOf(
                FinalChapter(0.0, "Intro"),
                FinalChapter(120.0, "Chapter 1"),
                FinalChapter(300.0, "Turning Point"),
                FinalChapter(420.0, "Chapter 2")
            ),
            result
        )
    }

    @Test
    fun computeFinalChaptersWithDurationsUsesNextStartAndTotalDuration() {
        val pauses = listOf(
            SilencePause(id = 1, startSeconds = 0.0, isSelected = true, presetOption = "Intro"),
            SilencePause(id = 2, startSeconds = 60.0, isSelected = true, presetOption = "[Sequential Chapter]"),
            SilencePause(id = 3, startSeconds = 360.0, isSelected = true, presetOption = "[Sequential Chapter]")
        )
        val result = computeFinalChaptersWithDurations(pauses, totalDurationSeconds = 960.0)
        assertEquals(60.0, result[0].durationSeconds!!, 0.001)
        assertEquals(300.0, result[1].durationSeconds!!, 0.001)
        assertEquals(600.0, result[2].durationSeconds!!, 0.001)
    }

    @Test
    fun parseProbedChaptersSortsAndInfersMissingEndTimes() {
        val raw = listOf(
            RawProbedChapter(startSeconds = 180.0, endSeconds = null, rawTitle = "Chapter 2"),
            RawProbedChapter(startSeconds = 0.0, endSeconds = 180.0, rawTitle = " "),
            RawProbedChapter(startSeconds = 600.0, endSeconds = null, rawTitle = "Epilogue")
        )
        val chapters = parseProbedChapters(raw, totalDurationSeconds = 900.0)
        assertEquals("Chapter 1", chapters[0].title)
        assertEquals(180.0, chapters[0].durationSeconds!!, 0.001)
        assertEquals("Chapter 2", chapters[1].title)
        assertEquals(420.0, chapters[1].durationSeconds!!, 0.001)
        assertEquals("Epilogue", chapters[2].title)
        assertEquals(300.0, chapters[2].durationSeconds!!, 0.001)
    }

    @Test
    fun listeningSpeedHelpersSnapClampAndManageOverrides() {
        assertEquals(1.0f, snapListeningSpeed(0.5f), 0.001f)
        assertEquals(2.5f, snapListeningSpeed(3.0f), 0.001f)
        assertEquals(1.25f, snapListeningSpeed(1.24f), 0.001f)
        assertEquals(1.0f, snapListeningSpeed(Float.NaN), 0.001f)

        assertEquals(1.25f, resolveEffectiveSpeed(null, 1.25f), 0.001f)
        assertEquals(1.75f, resolveEffectiveSpeed(1.75f, 1.25f), 0.001f)

        assertNull(normalizeBookSpeedOverride(1.25f, 1.25f))
        assertEquals(1.5f, normalizeBookSpeedOverride(1.5f, 1.25f)!!, 0.001f)

        assertEquals(600.0, adjustDurationForSpeed(900.0, 1.5f), 0.001)
        assertEquals("1.0×", formatSpeedLabel(1.0f))
        assertEquals("1.25×", formatSpeedLabel(1.25f))
        assertEquals("1.5×", formatSpeedLabel(1.5f))
        assertEquals("2.5×", formatSpeedLabel(2.5f))
    }

    @Test
    fun formatCompactDurationFormatsReadableLabels() {
        assertEquals("0m", formatCompactDuration(0.0))
        assertEquals("45s", formatCompactDuration(45.0))
        assertEquals("24m", formatCompactDuration(1440.0))
        assertEquals("2h", formatCompactDuration(7200.0))
        assertEquals("9h 35m", formatCompactDuration(9 * 3600.0 + 35 * 60.0))
    }

    @Test
    fun escapeFfmetadataValueEscapesSpecialCharactersAndStripsNewlines() {
        assertEquals("A\\=B\\;C\\#D\\\\E F", escapeFfmetadataValue("A=B;C#D\\E\nF"))
    }

    @Test
    fun buildChapterFfmetadataEndsLastChapterAtTotalDuration() {
        val chapters = listOf(
            FinalChapter(startSeconds = 0.0, title = "Chapter 1"),
            FinalChapter(startSeconds = 120.5, title = "Chapter 2")
        )
        val meta = buildChapterFfmetadata(chapters, totalDurationSeconds = 300.25)
        assertTrue(meta.contains("START=0\nEND=120500"))
        assertTrue(meta.contains("START=120500\nEND=300250"))
        assertTrue(!meta.contains("86400000"))

        val fallbackMeta = buildChapterFfmetadata(chapters, totalDurationSeconds = null)
        assertTrue(fallbackMeta.contains("START=120500\nEND=180500"))

        val clampedMeta = buildChapterFfmetadata(chapters, totalDurationSeconds = 100.0)
        assertTrue(clampedMeta.contains("START=120500\nEND=121500"))
    }

    @Test
    fun buildInjectChapterFfmpegArgsPreservesSourceMetadataAndChapters() {
        val args = buildInjectChapterFfmpegArgs(
            inputPath = "/tmp/in.mp3",
            metadataPath = "/tmp/meta.txt",
            outputPath = "/tmp/out.mp3",
            extension = "mp3",
            bookTitle = "Dune",
            bookAuthor = "Frank Herbert",
            stripVideo = false
        )
        val mapMetaIdx = args.indexOf("-map_metadata")
        assertEquals("0", args[mapMetaIdx + 1])
        val mapChapIdx = args.indexOf("-map_chapters")
        assertEquals("1", args[mapChapIdx + 1])
        assertTrue(args.contains("title=Dune"))
        assertTrue(args.contains("artist=Frank Herbert"))
        assertTrue(args.contains("-id3v2_version"))
        assertTrue(!args.contains("-map"))

        val m4bStripped = buildInjectChapterFfmpegArgs(
            inputPath = "/tmp/in.m4b",
            metadataPath = "/tmp/meta.txt",
            outputPath = "/tmp/out.m4b",
            extension = ".M4B",
            bookTitle = " ",
            bookAuthor = "",
            stripVideo = true
        )
        val mapIdx = m4bStripped.indexOf("-map")
        assertEquals("0:a", m4bStripped[mapIdx + 1])
        assertTrue(!m4bStripped.contains("-metadata"))
        assertTrue(!m4bStripped.contains("-id3v2_version"))
    }

    @Test
    fun buildStagedInputFileNameUsesUniqueTokenForSameDisplayName() {
        val first = buildStagedInputFileName("my book.mp3", "tok-1")
        val second = buildStagedInputFileName("my book.mp3", "tok-2")

        assertNotEquals(first, second)
        assertTrue(first.endsWith("_my_book.mp3"))
        assertTrue(second.endsWith("_my_book.mp3"))
        assertEquals("input_stage_book.m4b", buildStagedInputFileName("book.m4b", "///"))
    }
}
