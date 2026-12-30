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
}
