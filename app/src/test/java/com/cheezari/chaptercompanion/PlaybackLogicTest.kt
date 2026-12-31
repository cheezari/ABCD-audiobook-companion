package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLogicTest {

    @Test
    fun rewindingPlaybackNeverDecreasesHighestUnlockedChapter() {
        assertEquals(
            5,
            computeSyncedUnlockChapter(
                currentHighestUnlocked = 5,
                playbackChapter = 2,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            5,
            computeSyncedUnlockChapter(
                currentHighestUnlocked = 5,
                playbackChapter = 6,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            6,
            computeSyncedUnlockChapter(
                currentHighestUnlocked = 5,
                playbackChapter = 7,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            5,
            computeSyncedUnlockChapter(
                currentHighestUnlocked = 5,
                playbackChapter = 8,
                syncEnabled = false,
                summaryChapterOffset = 0
            )
        )
    }

    @Test
    fun completionGatingUnlocksChapterOnlyAfterItFinishes() {
        assertEquals(0, computeCompletedSummaryChapter(playbackAudioChapter = 1, summaryChapterOffset = 0))
        assertEquals(1, computeCompletedSummaryChapter(playbackAudioChapter = 2, summaryChapterOffset = 0))
        assertEquals(11, computeCompletedSummaryChapter(playbackAudioChapter = 14, summaryChapterOffset = -2))
        assertEquals(12, computeCompletedSummaryChapter(playbackAudioChapter = 15, summaryChapterOffset = -2))
        assertEquals(0, computeCompletedSummaryChapter(playbackAudioChapter = 2, summaryChapterOffset = -5))
        assertEquals(12, mapAudioChapterToSummaryChapter(audioChapter = 14, summaryChapterOffset = -2))
        assertEquals(MIN_SUMMARY_CHAPTER_OFFSET, clampSummaryChapterOffset(-250))
        assertEquals(MAX_SUMMARY_CHAPTER_OFFSET, clampSummaryChapterOffset(250))
    }

    @Test
    fun syncedUnlockOnTransitionOnlyAdvancesWhenEnteringLaterChapter() {
        assertEquals(
            2,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 5,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            2,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 3,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            5,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 6,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            5,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 5,
                previousChapter = 2,
                playbackChapter = 3,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            2,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 6,
                syncEnabled = false,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            12,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 11,
                previousChapter = 14,
                playbackChapter = 15,
                syncEnabled = true,
                summaryChapterOffset = -2
            )
        )
    }

    @Test
    fun bookCompletionUnlocksFinalChapterUsingOffset() {
        assertEquals(
            10,
            computeSyncedUnlockOnBookCompletion(
                currentHighestUnlocked = 9,
                totalAudioChapters = 10,
                syncEnabled = true,
                summaryChapterOffset = 0
            )
        )
        assertEquals(
            10,
            computeSyncedUnlockOnBookCompletion(
                currentHighestUnlocked = 9,
                totalAudioChapters = 12,
                syncEnabled = true,
                summaryChapterOffset = -2
            )
        )
        assertEquals(
            9,
            computeSyncedUnlockOnBookCompletion(
                currentHighestUnlocked = 9,
                totalAudioChapters = 12,
                syncEnabled = false,
                summaryChapterOffset = 0
            )
        )
    }

    @Test
    fun shouldAutoUnlinkSummariesDetectsCountMismatchOnlyWhenLinkedWithZeroOffset() {
        val twoChapterSummary = """
            Chapter 1: Start
            First.

            Chapter 2: Next
            Second.
        """.trimIndent()
        assertTrue(
            shouldAutoUnlinkSummariesForCountMismatch(
                audioChapterCount = 3,
                summaryText = twoChapterSummary,
                syncSummariesWithPlayback = true,
                summaryChapterOffset = 0
            )
        )
        assertFalse(
            shouldAutoUnlinkSummariesForCountMismatch(
                audioChapterCount = 2,
                summaryText = twoChapterSummary,
                syncSummariesWithPlayback = true,
                summaryChapterOffset = 0
            )
        )
        assertFalse(
            shouldAutoUnlinkSummariesForCountMismatch(
                audioChapterCount = 3,
                summaryText = twoChapterSummary,
                syncSummariesWithPlayback = false,
                summaryChapterOffset = 0
            )
        )
        assertFalse(
            shouldAutoUnlinkSummariesForCountMismatch(
                audioChapterCount = 3,
                summaryText = twoChapterSummary,
                syncSummariesWithPlayback = true,
                summaryChapterOffset = -1
            )
        )
        assertFalse(
            shouldAutoUnlinkSummariesForCountMismatch(
                audioChapterCount = 0,
                summaryText = twoChapterSummary,
                syncSummariesWithPlayback = true,
                summaryChapterOffset = 0
            )
        )
        assertFalse(
            shouldAutoUnlinkSummariesForCountMismatch(
                audioChapterCount = 3,
                summaryText = "",
                syncSummariesWithPlayback = true,
                summaryChapterOffset = 0
            )
        )
    }

    @Test
    fun autoRewindTriggersOnlyAfterLongPauseAndClampsAtZero() {
        assertEquals(45_000L, computeAutoRewindPositionMs(45_000L, pausedDurationMs = 15_000L, autoRewindSeconds = 3))
        assertEquals(42_000L, computeAutoRewindPositionMs(45_000L, pausedDurationMs = 30_000L, autoRewindSeconds = 3))
        assertEquals(0L, computeAutoRewindPositionMs(1_500L, pausedDurationMs = 60_000L, autoRewindSeconds = 3))
        assertEquals(45_000L, computeAutoRewindPositionMs(45_000L, pausedDurationMs = 60_000L, autoRewindSeconds = 0))
    }

    @Test
    fun resolveChapterIndexAndPreviousNextTargetsHandleBoundaries() {
        val chapters = listOf(
            FinalChapter(0.0, "Prologue", 60.0),
            FinalChapter(60.0, "Chapter 1", 120.0),
            FinalChapter(180.0, "Chapter 2", 60.0)
        )
        assertEquals(1, resolveChapterIndexForPosition(chapters, 0L))
        assertEquals(2, resolveChapterIndexForPosition(chapters, 60_000L))
        assertEquals(3, resolveChapterIndexForPosition(chapters, 200_000L))
        assertEquals(60_000L, computePreviousChapterTargetMs(chapters, 70_000L))
        assertEquals(0L, computePreviousChapterTargetMs(chapters, 61_500L))
        assertEquals(180_000L, computeNextChapterTargetMs(chapters, 70_000L, 240_000L))
        assertEquals(240_000L, computeNextChapterTargetMs(chapters, 200_000L, 240_000L))
    }

    @Test
    fun emptyChaptersAndNegativePositionsReturnSafeDefaults() {
        assertEquals(1, resolveChapterIndexForPosition(emptyList(), 25_000L))
        assertEquals(1, resolveChapterIndexForPosition(emptyList(), -500L))
        assertEquals(0L, computePreviousChapterTargetMs(emptyList(), 25_000L))
        assertEquals(90_000L, computeNextChapterTargetMs(emptyList(), 25_000L, 90_000L))
        assertEquals(0L, computeNextChapterTargetMs(emptyList(), 25_000L, -10L))
    }

    @Test
    fun previousChapterAtFirstChapterStaysAtStart() {
        val chapters = listOf(
            FinalChapter(0.0, "Prologue", 60.0),
            FinalChapter(60.0, "Chapter 1", 120.0)
        )
        assertEquals(0L, computePreviousChapterTargetMs(chapters, 1_000L))
        assertEquals(0L, computePreviousChapterTargetMs(chapters, 10_000L))
        assertEquals(0L, computePreviousChapterTargetMs(chapters, 63_000L, restartThresholdMs = 3_000L))
        assertEquals(60_000L, computePreviousChapterTargetMs(chapters, 63_001L, restartThresholdMs = 3_000L))
    }

    @Test
    fun computeSeekTargetMsClampsBetweenZeroAndTotalDuration() {
        assertEquals(25_000L, computeSeekTargetMs(10_000L, 15_000L, 60_000L))
        assertEquals(60_000L, computeSeekTargetMs(55_000L, 15_000L, 60_000L))
        assertEquals(0L, computeSeekTargetMs(5_000L, -15_000L, 60_000L))
        assertEquals(0L, computeSeekTargetMs(5_000L, 15_000L, 0L))
        assertEquals(60_000L, computeSeekTargetMs(10_000L, Long.MAX_VALUE, 60_000L))
        assertEquals(0L, computeSeekTargetMs(10_000L, Long.MIN_VALUE, 60_000L))
    }

    @Test
    fun listeningEventEnumsContainExpectedEntries() {
        assertEquals(
            listOf(
                ListeningEventType.PLAY,
                ListeningEventType.PAUSE,
                ListeningEventType.SEEK,
                ListeningEventType.CHAPTER_CHANGE,
                ListeningEventType.AUDIO_MISSING
            ),
            ListeningEventType.entries
        )
        assertEquals(
            listOf(
                ListeningTriggerSource.UI,
                ListeningTriggerSource.NOTIFICATION,
                ListeningTriggerSource.BLUETOOTH,
                ListeningTriggerSource.HEADSET_UNPLUG,
                ListeningTriggerSource.AUDIO_FOCUS,
                ListeningTriggerSource.AUTO_REWIND,
                ListeningTriggerSource.HISTORY_UNDO
            ),
            ListeningTriggerSource.entries
        )
    }

    @Test
    fun computeChapterBarSegmentsHandlesEmptySingleAndMonotonicBounds() {
        assertEquals(emptyList<ChapterBarSegment>(), computeChapterBarSegments(emptyList(), totalDurationMs = 0L))

        val single = computeChapterBarSegments(emptyList(), totalDurationMs = 120_000L)
        assertEquals(1, single.size)
        assertEquals(ChapterBarSegment(1, 0L, 120_000L, 0f, 1f), single[0])

        val oneChapter = computeChapterBarSegments(listOf(FinalChapter(0.0, "Only", 60.0)), totalDurationMs = 60_000L)
        assertEquals(1, oneChapter.size)
        assertEquals(0L, oneChapter[0].startMs)
        assertEquals(60_000L, oneChapter[0].endMs)

        val chapters = listOf(
            FinalChapter(10.0, "Ch 1", 40.0),
            FinalChapter(50.0, "Ch 2", 50.0),
            FinalChapter(Double.NaN, "Bad", 10.0),
            FinalChapter(250.0, "Past end", 10.0)
        )
        val segments = computeChapterBarSegments(chapters, totalDurationMs = 200_000L)
        assertEquals(4, segments.size)
        assertEquals(0L, segments[0].startMs)
        assertEquals(50_000L, segments[0].endMs)
        assertEquals(50_000L, segments[1].startMs)
        assertEquals(50_000L, segments[1].endMs)
        assertEquals(50_000L, segments[2].startMs)
        assertEquals(200_000L, segments[2].endMs)
        assertEquals(200_000L, segments[3].startMs)
        assertEquals(200_000L, segments[3].endMs)
        assertEquals(0f, segments.first().startFraction, 0.0001f)
        assertEquals(1f, segments.last().endFraction, 0.0001f)
    }

    @Test
    fun layoutChapterBarRectsRespectsMinWidthAndNeverOverflows() {
        val single = listOf(ChapterBarSegment(1, 0L, 100_000L, 0f, 1f))
        val singleRects = layoutChapterBarRects(single, totalWidthPx = 300f, preferredGapPx = 4f, minSegmentWidthPx = 4f)
        assertEquals(1, singleRects.size)
        assertEquals(0f, singleRects[0].leftPx, 0.001f)
        assertEquals(300f, singleRects[0].rightPx, 0.001f)

        val uneven = listOf(
            ChapterBarSegment(1, 0L, 1_000L, 0f, 0.001f),
            ChapterBarSegment(2, 1_000L, 500_000L, 0.001f, 0.5f),
            ChapterBarSegment(3, 500_000L, 1_000_000L, 0.5f, 1f)
        )
        val unevenRects = layoutChapterBarRects(uneven, totalWidthPx = 300f, preferredGapPx = 4f, minSegmentWidthPx = 8f)
        assertEquals(3, unevenRects.size)
        assertTrue((unevenRects[0].rightPx - unevenRects[0].leftPx) >= 8f)
        assertEquals(300f, unevenRects.last().rightPx, 0.001f)
        for (i in 0 until unevenRects.lastIndex) {
            assertTrue(unevenRects[i].rightPx <= unevenRects[i + 1].leftPx)
        }

        val many = List(80) { i ->
            val start = i.toFloat() / 80f
            val end = (i + 1).toFloat() / 80f
            ChapterBarSegment(i + 1, i * 1_000L, (i + 1) * 1_000L, start, end)
        }
        val manyRects = layoutChapterBarRects(many, totalWidthPx = 320f, preferredGapPx = 4f, minSegmentWidthPx = 4f)
        assertEquals(80, manyRects.size)
        assertEquals(0f, manyRects.first().leftPx, 0.001f)
        assertEquals(320f, manyRects.last().rightPx, 0.001f)
        for (i in 0 until manyRects.lastIndex) {
            assertTrue(manyRects[i].rightPx <= manyRects[i + 1].leftPx + 0.001f)
        }
    }

    @Test
    fun mapChapterBarXAndPlayheadRoundTripInLtrAndRtl() {
        val segments = listOf(
            ChapterBarSegment(1, 0L, 100_000L, 0f, 0.5f),
            ChapterBarSegment(2, 100_000L, 200_000L, 0.5f, 1f)
        )
        val rects = layoutChapterBarRects(segments, totalWidthPx = 210f, preferredGapPx = 10f, minSegmentWidthPx = 4f)

        assertEquals(0L, mapChapterBarXToPositionMs(-20f, rects, 210f, 200_000L, isRtl = false))
        assertEquals(200_000L, mapChapterBarXToPositionMs(250f, rects, 210f, 200_000L, isRtl = false))
        assertEquals(100_000L, mapChapterBarXToPositionMs(105f, rects, 210f, 200_000L, isRtl = false))

        val ltrX = computeChapterBarPlayheadX(50_000L, rects, 210f, isRtl = false)
        assertEquals(50f, ltrX, 0.1f)
        assertEquals(50_000L, mapChapterBarXToPositionMs(ltrX, rects, 210f, 200_000L, isRtl = false))

        val rtlX = computeChapterBarPlayheadX(50_000L, rects, 210f, isRtl = true)
        assertEquals(160f, rtlX, 0.1f)
        assertEquals(50_000L, mapChapterBarXToPositionMs(rtlX, rects, 210f, 200_000L, isRtl = true))
    }

    @Test
    fun formatUnadjustedPlayerTimeLinesReturnsChapterAndBookLines() {
        assertNull(formatUnadjustedPlayerTimeLines(positionMs = 10_000L, totalDurationMs = 0L, chapterTime = null))

        val withChapter = formatUnadjustedPlayerTimeLines(
            positionMs = 1_800_000L,
            totalDurationMs = 7_200_000L,
            chapterTime = ChapterTimeProgress(elapsedMs = 300_000L, remainingMs = 600_000L, durationMs = 900_000L)
        )
        assertEquals(
            UnadjustedPlayerTimeLines(
                chapterLine = "Chapter 1× 00:05:00 / 00:15:00",
                bookLine = "Book 1× 00:30:00 / 02:00:00"
            ),
            withChapter
        )

        val withoutChapter = formatUnadjustedPlayerTimeLines(
            positionMs = 1_800_000L,
            totalDurationMs = 7_200_000L,
            chapterTime = null
        )
        assertEquals(
            UnadjustedPlayerTimeLines(
                chapterLine = null,
                bookLine = "Book 1× 00:30:00 / 02:00:00"
            ),
            withoutChapter
        )
    }

    @Test
    fun shouldDismissPlayerOnSwipeDownChecksDistanceAndVelocity() {
        assertFalse(shouldDismissPlayerOnSwipeDown(0f, 2000f, 120f, 900f))
        assertFalse(shouldDismissPlayerOnSwipeDown(-40f, 2000f, 120f, 900f))
        assertFalse(shouldDismissPlayerOnSwipeDown(60f, 300f, 120f, 900f))
        assertFalse(shouldDismissPlayerOnSwipeDown(15f, 1200f, 120f, 900f))
        assertTrue(shouldDismissPlayerOnSwipeDown(120f, 0f, 120f, 900f))
        assertTrue(shouldDismissPlayerOnSwipeDown(24f, 900f, 120f, 900f))
        assertTrue(shouldDismissPlayerOnSwipeDown(40f, 1200f, 120f, 900f))
    }

    @Test
    fun computeListenedPercentRoundsAndClamps() {
        assertEquals(0, computeListenedPercent(0L, 100_000L))
        assertEquals(50, computeListenedPercent(50_000L, 100_000L))
        assertEquals(100, computeListenedPercent(100_000L, 100_000L))
        assertEquals(0, computeListenedPercent(-5_000L, 100_000L))
        assertEquals(100, computeListenedPercent(150_000L, 100_000L))
        assertEquals(0, computeListenedPercent(50_000L, 0L))
    }

    @Test
    fun formatUnadjustedProgressSummaryFormatsElapsedAndTotal() {
        assertEquals(
            "1× 00:30:00 / 02:00:00",
            formatUnadjustedProgressSummary(positionMs = 1_800_000L, totalDurationMs = 7_200_000L)
        )
        assertEquals(
            "1× 00:00:00 / 00:01:00",
            formatUnadjustedProgressSummary(positionMs = -1_000L, totalDurationMs = 60_000L)
        )
        assertEquals(
            "1× 00:01:00 / 00:01:00",
            formatUnadjustedProgressSummary(positionMs = 120_000L, totalDurationMs = 60_000L)
        )
        assertEquals("", formatUnadjustedProgressSummary(positionMs = 30_000L, totalDurationMs = 0L))
    }

    @Test
    fun computeChapterTimeProgressHandlesMiddleLastAndBoundaries() {
        assertEquals(null, computeChapterTimeProgress(emptyList(), 10_000L, 60_000L))

        val chapters = listOf(
            FinalChapter(0.0, "Prologue", 60.0),
            FinalChapter(60.0, "Chapter 1", 120.0),
            FinalChapter(180.0, "Chapter 2", 90.0)
        )
        val middle = computeChapterTimeProgress(chapters, positionMs = 95_000L, totalDurationMs = 270_000L)
        assertEquals(ChapterTimeProgress(elapsedMs = 35_000L, remainingMs = 85_000L, durationMs = 120_000L), middle)

        val lastFromTotal = computeChapterTimeProgress(chapters, positionMs = 200_000L, totalDurationMs = 270_000L)
        assertEquals(ChapterTimeProgress(elapsedMs = 20_000L, remainingMs = 70_000L, durationMs = 90_000L), lastFromTotal)

        val lastFromDuration = computeChapterTimeProgress(chapters, positionMs = 210_000L, totalDurationMs = 0L)
        assertEquals(ChapterTimeProgress(elapsedMs = 30_000L, remainingMs = 60_000L, durationMs = 90_000L), lastFromDuration)

        val beforeStart = computeChapterTimeProgress(
            chapters = listOf(FinalChapter(30.0, "Chapter 1", 60.0)),
            positionMs = 5_000L,
            totalDurationMs = 90_000L
        )
        assertEquals(ChapterTimeProgress(elapsedMs = 0L, remainingMs = 60_000L, durationMs = 60_000L), beforeStart)

        val pastEnd = computeChapterTimeProgress(chapters, positionMs = 400_000L, totalDurationMs = 270_000L)
        assertEquals(ChapterTimeProgress(elapsedMs = 90_000L, remainingMs = 0L, durationMs = 90_000L), pastEnd)
    }

    @Test
    fun resolvePlayerChapterPillLabelFormatsCountAndHandlesMissingTotal() {
        assertEquals("Chapter 3 of 10", resolvePlayerChapterPillLabel(chapterNumber = 3, totalChapters = 10))
        assertEquals("Chapter 1 of 1", resolvePlayerChapterPillLabel(chapterNumber = 1, totalChapters = 1))
        assertEquals("Chapter 2", resolvePlayerChapterPillLabel(chapterNumber = 2, totalChapters = 0))
        assertEquals("Chapter 1 of 5", resolvePlayerChapterPillLabel(chapterNumber = -2, totalChapters = 5))
    }
}
