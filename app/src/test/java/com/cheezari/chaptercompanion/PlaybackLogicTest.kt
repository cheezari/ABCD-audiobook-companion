package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackLogicTest {

    @Test
    fun rewindingPlaybackNeverDecreasesHighestUnlockedChapter() {
        assertEquals(5, computeSyncedUnlockChapter(currentHighestUnlocked = 5, playbackChapter = 2, syncEnabled = true))
        assertEquals(6, computeSyncedUnlockChapter(currentHighestUnlocked = 5, playbackChapter = 6, syncEnabled = true))
        assertEquals(5, computeSyncedUnlockChapter(currentHighestUnlocked = 5, playbackChapter = 8, syncEnabled = false))
    }

    @Test
    fun syncedUnlockOnTransitionOnlyAdvancesWhenEnteringLaterChapter() {
        assertEquals(
            2,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 5,
                syncEnabled = true
            )
        )
        assertEquals(
            2,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 3,
                syncEnabled = true
            )
        )
        assertEquals(
            6,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 6,
                syncEnabled = true
            )
        )
        assertEquals(
            5,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 5,
                previousChapter = 2,
                playbackChapter = 3,
                syncEnabled = true
            )
        )
        assertEquals(
            2,
            computeSyncedUnlockOnChapterTransition(
                currentHighestUnlocked = 2,
                previousChapter = 5,
                playbackChapter = 6,
                syncEnabled = false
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
    fun computeChapterNotchFractionsFiltersSortsAndDeduplicates() {
        val chapters = listOf(
            FinalChapter(0.0, "Prologue", 60.0),
            FinalChapter(50.0, "Chapter 1", 50.0),
            FinalChapter(50.05, "Duplicate", 50.0),
            FinalChapter(100.0, "Chapter 2", 100.0),
            FinalChapter(Double.NaN, "Bad", 10.0),
            FinalChapter(250.0, "Out of range", 10.0),
            FinalChapter(200.0, "End", 0.0)
        )
        val notches = computeChapterNotchFractions(chapters, totalDurationMs = 200_000L)
        assertEquals(2, notches.size)
        assertEquals(0.25f, notches[0], 0.0001f)
        assertEquals(0.50f, notches[1], 0.0001f)

        assertEquals(emptyList<Float>(), computeChapterNotchFractions(chapters, totalDurationMs = 0L))
        assertEquals(
            emptyList<Float>(),
            computeChapterNotchFractions(listOf(FinalChapter(0.0, "Only", 60.0)), totalDurationMs = 60_000L)
        )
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
