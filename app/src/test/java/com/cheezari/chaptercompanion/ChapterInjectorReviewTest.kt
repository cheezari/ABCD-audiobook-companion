package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterInjectorReviewTest {

    @Test
    fun approveAndRejectAdvanceToNextUnreviewedFlag() {
        val initial = ChapterFlagReviewState(
            flags = listOf(
                ChapterFlagItem(1L, 10.0, "Chapter 1"),
                ChapterFlagItem(2L, 30.0, "Chapter 2"),
                ChapterFlagItem(3L, 60.0, "Chapter 3")
            ),
            activeIndex = 0
        )
        val afterApprove = approveActiveFlag(initial)
        assertEquals(FlagReviewStatus.APPROVED, afterApprove.flags[0].status)
        assertEquals(1, afterApprove.activeIndex)

        val afterReject = rejectActiveFlag(afterApprove)
        assertEquals(FlagReviewStatus.REJECTED, afterReject.flags[1].status)
        assertEquals(2, afterReject.activeIndex)
    }

    @Test
    fun nudgeClampsAndPreRollClampsAtZero() {
        val initial = ChapterFlagReviewState(listOf(ChapterFlagItem(1L, 1.0, "Intro")), 0)
        assertEquals(0.0, nudgeActiveFlag(initial, -5.0, 120.0).flags[0].startSeconds, 0.001)
        assertEquals(120.0, nudgeActiveFlag(initial, 500.0, 120.0).flags[0].startSeconds, 0.001)
        assertEquals(0L, computePreRollPositionMs(1.0, preRollSeconds = 2.0))
        assertEquals(8_000L, computePreRollPositionMs(10.0, preRollSeconds = 2.0))
    }

    @Test
    fun fromSilencePausesSortsLabelsAndFocusesFirstUnreviewed() {
        val pauses = listOf(
            SilencePause(
                id = 3L,
                startSeconds = 90.0,
                silenceDurationSeconds = 2.5,
                isSelected = true,
                presetOption = "[Sequential Chapter]"
            ),
            SilencePause(
                id = 1L,
                startSeconds = 5.0,
                silenceDurationSeconds = 2.0,
                isSelected = false,
                presetOption = "Intro"
            ),
            SilencePause(
                id = 2L,
                startSeconds = 40.0,
                silenceDurationSeconds = null,
                isSelected = true,
                presetOption = "[Custom Freetext]",
                customTitle = "  Prologue  "
            )
        )

        val state = fromSilencePauses(pauses)
        assertEquals(listOf(1L, 2L, 3L), state.flags.map { it.id })
        assertEquals(FlagReviewStatus.REJECTED, state.flags[0].status)
        assertEquals("Intro", state.flags[0].title)
        assertEquals(FlagReviewStatus.UNREVIEWED, state.flags[1].status)
        assertEquals("Prologue", state.flags[1].title)
        assertEquals(FlagReviewStatus.UNREVIEWED, state.flags[2].status)
        assertEquals("Chapter 1", state.flags[2].title)
        assertEquals(1, state.activeIndex)

        val empty = fromSilencePauses(emptyList())
        assertTrue(empty.flags.isEmpty())
        assertEquals(0, empty.activeIndex)
    }

    @Test
    fun approveAndRejectWrapAroundAndHoldWhenAllReviewed() {
        val initial = ChapterFlagReviewState(
            flags = listOf(
                ChapterFlagItem(1L, 10.0, "One", FlagReviewStatus.UNREVIEWED),
                ChapterFlagItem(2L, 20.0, "Two", FlagReviewStatus.APPROVED),
                ChapterFlagItem(3L, 30.0, "Three", FlagReviewStatus.UNREVIEWED)
            ),
            activeIndex = 2
        )

        val wrapped = approveActiveFlag(initial)
        assertEquals(FlagReviewStatus.APPROVED, wrapped.flags[2].status)
        assertEquals(0, wrapped.activeIndex)

        val done = rejectActiveFlag(wrapped)
        assertEquals(FlagReviewStatus.REJECTED, done.flags[0].status)
        assertEquals(0, done.activeIndex)
    }

    @Test
    fun nudgeReSortsAndKeepsActiveFlagSelected() {
        val initial = ChapterFlagReviewState(
            flags = listOf(
                ChapterFlagItem(1L, 10.0, "First"),
                ChapterFlagItem(2L, 15.0, "Second")
            ),
            activeIndex = 0
        )

        val moved = nudgeActiveFlag(initial, deltaSeconds = 10.0, maxSeconds = null)
        assertEquals(listOf(2L, 1L), moved.flags.map { it.id })
        assertEquals(1, moved.activeIndex)
        assertEquals(20.0, moved.flags[moved.activeIndex].startSeconds, 0.001)

        val unchanged = nudgeActiveFlag(moved, deltaSeconds = Double.NaN, maxSeconds = 100.0)
        assertEquals(moved, unchanged)
    }

    @Test
    fun addFlagRenameAndExportSelectionBehaveAsExpected() {
        val initial = ChapterFlagReviewState(
            flags = listOf(
                ChapterFlagItem(1L, 10.0, "Intro", FlagReviewStatus.APPROVED),
                ChapterFlagItem(2L, 50.0, "Chapter 1", FlagReviewStatus.REJECTED),
                ChapterFlagItem(3L, 90.0, "Chapter 2", FlagReviewStatus.UNREVIEWED)
            ),
            activeIndex = 0
        )

        val added = addFlagAt(initial, id = 4L, seconds = 30.0, title = "  Act I  ")
        assertEquals(listOf(1L, 4L, 2L, 3L), added.flags.map { it.id })
        assertEquals(1, added.activeIndex)
        assertEquals(FlagReviewStatus.APPROVED, added.flags[1].status)
        assertEquals("Act I", added.flags[1].title)

        val renamed = renameActiveFlag(added, "  Opening  ")
        assertEquals("Opening", renamed.flags[1].title)
        assertEquals("Opening", renameActiveFlag(renamed, "   ").flags[1].title)

        val clampedAdd = addFlagAt(renamed, id = 5L, seconds = -3.0, title = "   ")
        assertEquals(0.0, clampedAdd.flags[0].startSeconds, 0.001)
        assertEquals("Chapter 5", clampedAdd.flags[0].title)

        val selected = toSelectedSilencePauses(renamed)
        assertEquals(listOf(1L, 4L, 3L), selected.map { it.id })
        assertEquals(listOf("Intro", "Opening", "Chapter 2"), computeFinalChapters(selected).map { it.title })
    }

    @Test
    fun computePreRollHandlesNonFiniteAndNegativePreRoll() {
        assertEquals(0L, computePreRollPositionMs(Double.NaN, preRollSeconds = 2.0))
        assertEquals(0L, computePreRollPositionMs(-5.0, preRollSeconds = 2.0))
        assertEquals(10_000L, computePreRollPositionMs(10.0, preRollSeconds = -2.0))
    }

    @Test
    fun applyAttachExportedChaptersPreservesProgressSummariesAndUnlockState() {
        val existing = SavedBookRecord(
            id = "book-1",
            title = "Dune",
            author = "Frank Herbert",
            sourceFileName = "dune.m4b",
            sourceExtension = "m4b",
            coverFilePath = "/covers/book-1.jpg",
            lastListenedChapter = 2,
            highestUnlockedChapter = 2,
            currentPositionMs = 123_456L,
            syncSummariesWithPlayback = true,
            savedSummaryText = "Ch1 summary\nCh2 summary",
            totalDurationSeconds = 600.0,
            listeningSpeedOverride = 1.25f,
            isRead = false,
            audioState = AUDIO_STATE_PLAYABLE,
            audioFileUri = "content://old/dune.m4b",
            updatedAtMillis = 1_000L
        )
        val newChapters = listOf(
            FinalChapter(startSeconds = 0.0, title = "Intro", durationSeconds = 60.0),
            FinalChapter(startSeconds = 60.0, title = "Chapter 1", durationSeconds = 60.0),
            FinalChapter(startSeconds = 120.0, title = "Chapter 2", durationSeconds = 480.0)
        )
        val exportRecord = ExportRecord(
            id = "exp-1",
            exportedAtMillis = 2_000L,
            fileLabel = "Chapterized.m4b",
            chapterCount = 3
        )

        val updated = applyAttachExportedChapters(
            existing = existing,
            displayName = "dune_Chapterized.m4b",
            chapters = newChapters,
            totalDurationSeconds = 605.0,
            sourceExtension = "m4b",
            exportRecord = exportRecord,
            updatedAtMillis = 2_000L
        )

        assertEquals(123_456L, updated.currentPositionMs)
        assertEquals("Ch1 summary\nCh2 summary", updated.savedSummaryText)
        assertEquals(2, updated.highestUnlockedChapter)
        assertEquals(2, updated.lastListenedChapter)
        assertEquals(true, updated.syncSummariesWithPlayback)
        assertEquals(1.25f, updated.listeningSpeedOverride)
        assertEquals("dune_Chapterized.m4b", updated.sourceFileName)
        assertEquals(newChapters, updated.chapters)
        assertEquals(605.0, updated.totalDurationSeconds!!, 0.001)
        assertEquals(listOf(exportRecord), updated.exportHistory)
        assertEquals(AUDIO_STATE_PLAYABLE, updated.audioState)
    }

    @Test
    fun resolvePostExportAttachDecisionSkipsDialogWhenPersistablePermissionMissing() {
        assertEquals(
            PostExportAttachDecision.NoTarget,
            resolvePostExportAttachDecision(targetBookId = null, targetBookExists = false, persistableGranted = true)
        )
        assertEquals(
            PostExportAttachDecision.NoTarget,
            resolvePostExportAttachDecision(targetBookId = "missing", targetBookExists = false, persistableGranted = false)
        )
        assertEquals(
            PostExportAttachDecision.OfferAttach,
            resolvePostExportAttachDecision(targetBookId = "b1", targetBookExists = true, persistableGranted = true)
        )
        val denied = resolvePostExportAttachDecision(
            targetBookId = "b1",
            targetBookExists = true,
            persistableGranted = false
        )
        assertTrue(denied is PostExportAttachDecision.CannotAttach)
        assertEquals(
            resolveRelinkPermissionResult(persistableGranted = false),
            (denied as PostExportAttachDecision.CannotAttach).warning
        )
    }

    @Test
    fun nextInjectorPreviewSpeedCyclesThroughAllSteps() {
        assertEquals(1.25f, nextInjectorPreviewSpeed(1.0f), 0.001f)
        assertEquals(1.5f, nextInjectorPreviewSpeed(1.25f), 0.001f)
        assertEquals(1.75f, nextInjectorPreviewSpeed(1.5f), 0.001f)
        assertEquals(2.0f, nextInjectorPreviewSpeed(1.75f), 0.001f)
        assertEquals(1.0f, nextInjectorPreviewSpeed(2.0f), 0.001f)
        assertEquals(1.0f, nextInjectorPreviewSpeed(1.37f), 0.001f)
    }

    @Test
    fun formatChapterCountComparisonReportsMatchHighAndLow() {
        assertEquals(
            "30 selected • Matches ~30 target",
            formatChapterCountComparison(selectedCount = 30, expectedCount = 30)
        )
        assertEquals(
            "42 selected • Target ~30 (try higher dB or longer silence)",
            formatChapterCountComparison(selectedCount = 42, expectedCount = 30)
        )
        assertEquals(
            "18 selected • Target ~30 (try lower dB or shorter silence)",
            formatChapterCountComparison(selectedCount = 18, expectedCount = 30)
        )
    }

    @Test
    fun fromExistingChaptersSortsMarksExistingApprovedAndSanitizes() {
        val chapters = listOf(
            FinalChapter(startSeconds = 120.0, title = "  Second  "),
            FinalChapter(startSeconds = -5.0, title = "Invalid"),
            FinalChapter(startSeconds = Double.NaN, title = "NaN"),
            FinalChapter(startSeconds = 0.0, title = "   ")
        )

        val state = fromExistingChapters(chapters, startId = 500L)
        assertEquals(2, state.flags.size)
        assertEquals(0, state.activeIndex)
        assertEquals(500L, state.flags[0].id)
        assertEquals(0.0, state.flags[0].startSeconds, 0.001)
        assertEquals("Chapter 1", state.flags[0].title)
        assertEquals(FlagReviewStatus.APPROVED, state.flags[0].status)
        assertEquals(FlagSource.EXISTING, state.flags[0].source)

        assertEquals(501L, state.flags[1].id)
        assertEquals(120.0, state.flags[1].startSeconds, 0.001)
        assertEquals("Second", state.flags[1].title)
        assertEquals(FlagReviewStatus.APPROVED, state.flags[1].status)
        assertEquals(FlagSource.EXISTING, state.flags[1].source)
    }

    @Test
    fun mergeDetectedSilenceFlagsKeepsExistingAndDeduplicatesNearbySuggestions() {
        val existing = ChapterFlagReviewState(
            flags = listOf(
                ChapterFlagItem(10L, 0.0, "Intro", FlagReviewStatus.APPROVED, FlagSource.EXISTING),
                ChapterFlagItem(11L, 60.0, "Chapter 1", FlagReviewStatus.APPROVED, FlagSource.EXISTING)
            ),
            activeIndex = 0
        )
        val detected = listOf(
            SilencePause(id = 100L, startSeconds = 1.5, silenceDurationSeconds = 2.0, isSelected = true),
            SilencePause(id = 101L, startSeconds = 58.2, silenceDurationSeconds = 2.5, isSelected = true),
            SilencePause(id = 102L, startSeconds = 120.0, silenceDurationSeconds = 3.0, isSelected = true)
        )

        val merged = mergeDetectedSilenceFlags(existing, detected, duplicateToleranceSeconds = 2.0)
        assertEquals(listOf(10L, 11L, 102L), merged.flags.map { it.id })
        assertEquals(
            listOf(FlagSource.EXISTING, FlagSource.EXISTING, FlagSource.DETECTED),
            merged.flags.map { it.source }
        )
        assertEquals(FlagReviewStatus.UNREVIEWED, merged.flags[2].status)
        assertEquals(2, merged.activeIndex)
    }

    @Test
    fun mergeDetectedSilenceFlagsAllowsSuggestionsNearRejectedExistingFlag() {
        val existing = ChapterFlagReviewState(
            flags = listOf(
                ChapterFlagItem(10L, 60.0, "Wrong marker", FlagReviewStatus.REJECTED, FlagSource.EXISTING)
            ),
            activeIndex = 0
        )
        val detected = listOf(
            SilencePause(id = 100L, startSeconds = 60.5, silenceDurationSeconds = 2.2, isSelected = true)
        )

        val merged = mergeDetectedSilenceFlags(existing, detected, duplicateToleranceSeconds = 2.0)
        assertEquals(listOf(10L, 100L), merged.flags.map { it.id })
        assertEquals(1, merged.activeIndex)
    }

    @Test
    fun mergeDetectedSilenceFlagsReplacesOldDetectedWithoutLosingExistingOrManual() {
        val prior = ChapterFlagReviewState(
            flags = listOf(
                ChapterFlagItem(10L, 0.0, "Existing Ch 1", FlagReviewStatus.APPROVED, FlagSource.EXISTING),
                ChapterFlagItem(11L, 30.0, "Old Detected", FlagReviewStatus.APPROVED, FlagSource.DETECTED),
                ChapterFlagItem(12L, 90.0, "Manual Break", FlagReviewStatus.APPROVED, FlagSource.MANUAL)
            ),
            activeIndex = 0
        )
        val freshDetected = listOf(
            SilencePause(id = 200L, startSeconds = 45.0, silenceDurationSeconds = 2.0, isSelected = true),
            SilencePause(id = 201L, startSeconds = 91.0, silenceDurationSeconds = 2.0, isSelected = true)
        )

        val merged = mergeDetectedSilenceFlags(prior, freshDetected, duplicateToleranceSeconds = 2.0)
        assertEquals(listOf(10L, 200L, 12L), merged.flags.map { it.id })
        assertEquals(
            listOf(FlagSource.EXISTING, FlagSource.DETECTED, FlagSource.MANUAL),
            merged.flags.map { it.source }
        )
        assertEquals(1, merged.activeIndex)
    }

    @Test
    fun mergeDetectedSilenceFlagsPreservesFreshDetectionWhenNoExistingFlags() {
        val detected = listOf(
            SilencePause(id = 1L, startSeconds = 0.0, silenceDurationSeconds = 2.0, isSelected = true, presetOption = "Intro"),
            SilencePause(id = 2L, startSeconds = 60.0, silenceDurationSeconds = 2.5, isSelected = true, presetOption = "[Sequential Chapter]")
        )

        val merged = mergeDetectedSilenceFlags(ChapterFlagReviewState(emptyList(), 0), detected)
        assertEquals(listOf(1L, 2L), merged.flags.map { it.id })
        assertEquals(listOf("Intro", "Chapter 1"), merged.flags.map { it.title })
        assertTrue(merged.flags.all { it.source == FlagSource.DETECTED })
        assertEquals(0, merged.activeIndex)
    }

    @Test
    fun addFlagAtMarksManualSourceAndEditsPreserveSource() {
        val initial = fromExistingChapters(listOf(FinalChapter(startSeconds = 10.0, title = "Ch 1")), startId = 1L)
        val withManual = addFlagAt(initial, id = 2L, seconds = 20.0, title = "Manual")
        assertEquals(FlagSource.MANUAL, withManual.flags[1].source)

        val renamed = renameActiveFlag(withManual, "Renamed Manual")
        assertEquals(FlagSource.MANUAL, renamed.flags[1].source)

        val nudged = nudgeActiveFlag(renamed, deltaSeconds = -15.0, maxSeconds = 100.0)
        assertEquals(FlagSource.MANUAL, nudged.flags[0].source)
        assertEquals(FlagSource.EXISTING, nudged.flags[1].source)
    }

    @Test
    fun resolvePreloadedInjectorChaptersPrefersBookChaptersAndFallsBackToProbed() {
        val bookChapters = listOf(FinalChapter(startSeconds = 0.0, title = "Saved Ch 1"))
        val probedChapters = listOf(FinalChapter(startSeconds = 0.0, title = "Embedded Ch 1"))

        assertEquals(bookChapters, resolvePreloadedInjectorChapters(bookChapters, probedChapters))
        assertEquals(probedChapters, resolvePreloadedInjectorChapters(emptyList(), probedChapters))
        assertTrue(resolvePreloadedInjectorChapters(emptyList(), emptyList()).isEmpty())
    }
}
