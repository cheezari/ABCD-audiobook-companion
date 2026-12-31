package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbcdAppViewModelTest {

    @Test
    fun encodeAndDecodeAppScreenPreservesBookAndInjectorTargets() {
        val libraryEncoded = encodeAppScreen(AppScreen.Library)
        assertEquals(AppScreen.Library, decodeAppScreen(libraryEncoded.screenType, libraryEncoded.bookId))

        val bookEncoded = encodeAppScreen(AppScreen.Book("book-42"))
        assertEquals(AppScreen.Book("book-42"), decodeAppScreen(bookEncoded.screenType, bookEncoded.bookId))

        val targetedInjector = encodeAppScreen(AppScreen.ChapterInjector("book-99"))
        assertEquals(
            AppScreen.ChapterInjector("book-99"),
            decodeAppScreen(targetedInjector.screenType, targetedInjector.bookId)
        )

        val standaloneInjector = encodeAppScreen(AppScreen.ChapterInjector(null))
        assertEquals(
            AppScreen.ChapterInjector(null),
            decodeAppScreen(standaloneInjector.screenType, standaloneInjector.bookId)
        )

        val settingsEncoded = encodeAppScreen(AppScreen.Settings)
        assertEquals(AppScreen.Settings, decodeAppScreen(settingsEncoded.screenType, settingsEncoded.bookId))

        assertEquals(AppScreen.Library, decodeAppScreen(bookEncoded.screenType, ""))
        assertEquals(AppScreen.Library, decodeAppScreen(null, null))
        assertEquals(AppScreen.Library, decodeAppScreen("unknown", "book-1"))
    }

    @Test
    fun encodeAndDecodeAppScreenRoundTripsPlayerTarget() {
        val playerEncoded = encodeAppScreen(AppScreen.Player("b1"))
        assertEquals(
            AppScreen.Player("b1"),
            decodeAppScreen(playerEncoded.screenType, playerEncoded.bookId)
        )
        assertEquals(AppScreen.Library, decodeAppScreen(playerEncoded.screenType, ""))
    }

    @Test
    fun exitInjectorClearsStagingAndReturnsToLibrary() {
        val transition = exitInjectorTransition()

        assertEquals(AppScreen.Library, transition.screen)
        assertNull(transition.injector.stagedInputPath)
        assertNull(transition.injector.stagedOutputPath)
        assertEquals("", transition.injector.fileName)
        assertEquals("mp3", transition.injector.sourceExtension)
        assertEquals("", transition.injector.title)
        assertEquals("", transition.injector.author)
        assertNull(transition.injector.totalDurationSeconds)
        assertNull(transition.injector.coverBytes)
        assertTrue(transition.injector.lastExportedChapters.isEmpty())
        assertTrue(transition.shouldDeleteStagedCache)
    }

    @Test
    fun configurationChangeDoesNotMarkStagingForDeletion() {
        assertFalse(shouldClearInjectorCacheOnColdStart(hasSavedInstanceState = true))
        assertTrue(shouldClearInjectorCacheOnColdStart(hasSavedInstanceState = false))
    }

    @Test
    fun resolveRestoredScreenFallsBackOnlyWhenBookIsMissing() {
        val book = SavedBookRecord(id = "book-1", title = "Dune", author = "Frank Herbert")

        assertEquals(
            AppScreen.Book("book-1"),
            resolveRestoredScreen(AppScreen.Book("book-1"), listOf(book))
        )
        assertEquals(
            AppScreen.Library,
            resolveRestoredScreen(AppScreen.Book("missing"), listOf(book))
        )
        assertEquals(
            AppScreen.Player("book-1"),
            resolveRestoredScreen(AppScreen.Player("book-1"), listOf(book))
        )
        assertEquals(
            AppScreen.Library,
            resolveRestoredScreen(AppScreen.Player("missing"), listOf(book))
        )
        assertEquals(
            AppScreen.ChapterInjector("book-1"),
            resolveRestoredScreen(AppScreen.ChapterInjector("book-1"), emptyList())
        )
        assertEquals(
            AppScreen.Settings,
            resolveRestoredScreen(AppScreen.Settings, emptyList())
        )
    }

    @Test
    fun injectorStagingStateUsesContentEqualityForCoverBytes() {
        val first = InjectorStagingState(
            stagedInputPath = "/cache/ephemeral_injector/input_a.m4b",
            coverBytes = byteArrayOf(1, 2, 3)
        )
        val second = InjectorStagingState(
            stagedInputPath = "/cache/ephemeral_injector/input_a.m4b",
            coverBytes = byteArrayOf(1, 2, 3)
        )

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    @Test
    fun reconcileRestoredInjectorPathsClearsMissingAndKeepsNewPick() {
        val unchanged = InjectorStagingState(
            stagedInputPath = "/cache/old_in.m4b",
            stagedOutputPath = "/cache/old_out.m4b"
        )
        val pruned = reconcileRestoredInjectorPaths(
            current = unchanged,
            initialInputPath = "/cache/old_in.m4b",
            initialOutputPath = "/cache/old_out.m4b",
            inputExists = false,
            outputExists = true
        )
        assertNull(pruned.stagedInputPath)
        assertEquals("/cache/old_out.m4b", pruned.stagedOutputPath)

        val replaced = InjectorStagingState(
            stagedInputPath = "/cache/new_in.m4b",
            stagedOutputPath = null
        )
        val preserved = reconcileRestoredInjectorPaths(
            current = replaced,
            initialInputPath = "/cache/old_in.m4b",
            initialOutputPath = "/cache/old_out.m4b",
            inputExists = false,
            outputExists = false
        )
        assertEquals("/cache/new_in.m4b", preserved.stagedInputPath)
    }

    @Test
    fun resolvePlayerChapterLabelHidesTitlesPastHighestUnlocked() {
        val chapters = listOf(
            FinalChapter(startSeconds = 0.0, title = "The Awakening"),
            FinalChapter(startSeconds = 600.0, title = "Secret Betrayal"),
            FinalChapter(startSeconds = 1200.0, title = "   ")
        )

        assertEquals("Chapter 1", resolvePlayerChapterLabel(chapters, 1, highestUnlockedChapter = 0))
        assertEquals("The Awakening", resolvePlayerChapterLabel(chapters, 1, highestUnlockedChapter = 1))
        assertEquals("Chapter 2", resolvePlayerChapterLabel(chapters, 2, highestUnlockedChapter = 1))
        assertEquals("Secret Betrayal", resolvePlayerChapterLabel(chapters, 2, highestUnlockedChapter = 2))
        assertEquals("Chapter 3", resolvePlayerChapterLabel(chapters, 3, highestUnlockedChapter = 3))
    }

    @Test
    fun canSkipToNextChapterDisablesLastChapterWhenDurationUnknownOrAtEnd() {
        val chapters = listOf(
            FinalChapter(startSeconds = 0.0, title = "One"),
            FinalChapter(startSeconds = 600.0, title = "Two")
        )

        assertFalse(canSkipToNextChapter(emptyList(), positionMs = 0L, totalDurationMs = 1_000_000L))
        assertTrue(canSkipToNextChapter(chapters, positionMs = 100_000L, totalDurationMs = 0L))
        assertFalse(canSkipToNextChapter(chapters, positionMs = 600_000L, totalDurationMs = 0L))
        assertTrue(canSkipToNextChapter(chapters, positionMs = 700_000L, totalDurationMs = 1_200_000L))
        assertFalse(canSkipToNextChapter(chapters, positionMs = 1_200_000L, totalDurationMs = 1_200_000L))
    }

    @Test
    fun resolveRelinkPermissionResultWarnsWhenRefusedAndReturnsNullWhenGranted() {
        val warning = resolveRelinkPermissionResult(persistableGranted = false)
        assertNotNull(warning)
        assertTrue(warning!!.contains("local", ignoreCase = true))
        assertTrue(warning.contains("file", ignoreCase = true))
        assertNull(resolveRelinkPermissionResult(persistableGranted = true))
    }

    @Test
    fun syncToggleDoesNotAutoAdvanceAndMatchPromptOnlyShowsWhenPlaybackAhead() {
        val unlinked = SavedBookRecord(
            id = "b1",
            title = "Dune",
            author = "Frank Herbert",
            audioState = AUDIO_STATE_PLAYABLE,
            lastListenedChapter = 5,
            highestUnlockedChapter = 2,
            syncSummariesWithPlayback = false
        )

        val reEnabled = applySyncSummariesToggle(unlinked, enabled = true)
        assertTrue(reEnabled.syncSummariesWithPlayback)
        assertEquals(2, reEnabled.highestUnlockedChapter)
        assertFalse(shouldShowMatchPlaybackPrompt(unlinked))
        assertTrue(shouldShowMatchPlaybackPrompt(reEnabled))

        val matched = applyMatchSummaryToPlayback(reEnabled)
        assertEquals(4, matched.highestUnlockedChapter)
        assertFalse(shouldShowMatchPlaybackPrompt(matched))

        val rewound = matched.copy(lastListenedChapter = 2)
        assertEquals(4, applyMatchSummaryToPlayback(rewound).highestUnlockedChapter)
        assertFalse(shouldShowMatchPlaybackPrompt(rewound))

        val offsetBook = applySummaryChapterOffset(unlinked, offset = -2)
        assertEquals(-2, offsetBook.summaryChapterOffset)
        assertEquals(2, computeCompletedSummaryChapter(offsetBook.lastListenedChapter, offsetBook.summaryChapterOffset))

        val summaryOnly = reEnabled.copy(audioState = AUDIO_STATE_SUMMARY_ONLY)
        assertFalse(shouldShowMatchPlaybackPrompt(summaryOnly))
    }

    @Test
    fun applyBookBookmarkUpdateRespectsAudioStateAndSyncMode() {
        val summaryOnly = SavedBookRecord(
            id = "s1",
            title = "Manual",
            author = "Author",
            audioState = AUDIO_STATE_SUMMARY_ONLY,
            lastListenedChapter = 4,
            highestUnlockedChapter = 4
        )
        val updatedSummaryOnly = applyBookBookmarkUpdate(summaryOnly, chapter = 2)
        assertEquals(2, updatedSummaryOnly.lastListenedChapter)
        assertEquals(2, updatedSummaryOnly.highestUnlockedChapter)

        val unlinkedPlayable = summaryOnly.copy(
            audioState = AUDIO_STATE_PLAYABLE,
            syncSummariesWithPlayback = false,
            lastListenedChapter = 6,
            highestUnlockedChapter = 3
        )
        val updatedUnlinked = applyBookBookmarkUpdate(unlinkedPlayable, chapter = 2)
        assertEquals(6, updatedUnlinked.lastListenedChapter)
        assertEquals(2, updatedUnlinked.highestUnlockedChapter)

        val syncedPlayable = summaryOnly.copy(
            audioState = AUDIO_STATE_PLAYABLE,
            syncSummariesWithPlayback = true,
            lastListenedChapter = 3,
            highestUnlockedChapter = 5
        )
        val attemptLower = applyBookBookmarkUpdate(syncedPlayable, chapter = 2)
        assertEquals(3, attemptLower.lastListenedChapter)
        assertEquals(5, attemptLower.highestUnlockedChapter)

        val attemptHigher = applyBookBookmarkUpdate(syncedPlayable, chapter = 7)
        assertEquals(3, attemptHigher.lastListenedChapter)
        assertEquals(7, attemptHigher.highestUnlockedChapter)
    }

    @Test
    fun mergeEditOntoFreshPlaybackColumnsPreservesRoomProgress() {
        val edited = SavedBookRecord(
            id = "b1",
            title = "New Title",
            author = "New Author",
            savedSummaryText = "Updated summary",
            listeningSpeedOverride = 1.5f,
            currentPositionMs = 10_000L,
            lastListenedChapter = 1,
            highestUnlockedChapter = 1,
            syncSummariesWithPlayback = true,
            summaryChapterOffset = 0,
            audioState = AUDIO_STATE_SUMMARY_ONLY,
            audioFileUri = null
        )
        val freshFromDb = edited.copy(
            title = "Old Title",
            currentPositionMs = 95_000L,
            lastListenedChapter = 4,
            highestUnlockedChapter = 5,
            syncSummariesWithPlayback = false,
            summaryChapterOffset = -2,
            audioState = AUDIO_STATE_PLAYABLE,
            audioFileUri = "content://local/book.m4b"
        )

        val merged = mergeEditOntoFreshPlaybackColumns(edited = edited, freshFromDb = freshFromDb)

        assertEquals("New Title", merged.title)
        assertEquals("New Author", merged.author)
        assertEquals("Updated summary", merged.savedSummaryText)
        assertEquals(1.5f, merged.listeningSpeedOverride)
        assertEquals(95_000L, merged.currentPositionMs)
        assertEquals(4, merged.lastListenedChapter)
        assertEquals(5, merged.highestUnlockedChapter)
        assertFalse(merged.syncSummariesWithPlayback)
        assertEquals(-2, merged.summaryChapterOffset)
        assertEquals(AUDIO_STATE_PLAYABLE, merged.audioState)
        assertEquals("content://local/book.m4b", merged.audioFileUri)
    }

    @Test
    fun resolveLibraryAudioStatusLabelDistinguishesPlayableMissingAndSummaryOnly() {
        val playable = SavedBookRecord(
            id = "p1",
            title = "Playable",
            author = "Author",
            sourceFileName = "book.m4b",
            audioState = AUDIO_STATE_PLAYABLE
        )
        val missing = playable.copy(audioState = AUDIO_STATE_SUMMARY_ONLY)
        val summaryOnly = missing.copy(sourceFileName = "")

        assertNull(resolveLibraryAudioStatusLabel(playable))
        assertEquals("File missing", resolveLibraryAudioStatusLabel(missing))
        assertEquals("Summary only", resolveLibraryAudioStatusLabel(summaryOnly))
    }

    @Test
    fun resolveInjectorExitScreenReturnsPlayerForPlayableBookAndBookForSummaryOnly() {
        val playable = SavedBookRecord(
            id = "p1",
            title = "Playable",
            author = "Author",
            audioState = AUDIO_STATE_PLAYABLE
        )
        val summaryOnly = SavedBookRecord(
            id = "s1",
            title = "Summary Only",
            author = "Author",
            audioState = AUDIO_STATE_SUMMARY_ONLY
        )
        val books = listOf(playable, summaryOnly)

        assertEquals(AppScreen.Player("p1"), resolveInjectorExitScreen("p1", books))
        assertEquals(AppScreen.Book("s1"), resolveInjectorExitScreen("s1", books))
        assertEquals(AppScreen.Library, resolveInjectorExitScreen("missing", books))
        assertEquals(AppScreen.Library, resolveInjectorExitScreen(null, books))
    }

    @Test
    fun exitInjectorTransitionHonorsProvidedReturnScreen() {
        val transition = exitInjectorTransition(AppScreen.Player("book-42"))
        assertEquals(AppScreen.Player("book-42"), transition.screen)
        assertNull(transition.injector.stagedInputPath)
        assertTrue(transition.shouldDeleteStagedCache)
    }

    @Test
    fun resolveCurrentBookIdPrefersLivePlaybackThenLastPlayedAndSkipsReadOrSummaryOnly() {
        val playableA = SavedBookRecord(id = "a", title = "A", author = "Auth", audioState = AUDIO_STATE_PLAYABLE)
        val playableB = SavedBookRecord(id = "b", title = "B", author = "Auth", audioState = AUDIO_STATE_PLAYABLE)
        val readC = SavedBookRecord(id = "c", title = "C", author = "Auth", audioState = AUDIO_STATE_PLAYABLE, isRead = true)
        val summaryD = SavedBookRecord(id = "d", title = "D", author = "Auth", audioState = AUDIO_STATE_SUMMARY_ONLY)
        val books = listOf(playableA, playableB, readC, summaryD)

        assertEquals("a", resolveCurrentBookId(activePlaybackBookId = "a", lastPlayedBookId = "b", books = books))
        assertEquals("b", resolveCurrentBookId(activePlaybackBookId = null, lastPlayedBookId = "b", books = books))
        assertEquals("b", resolveCurrentBookId(activePlaybackBookId = "c", lastPlayedBookId = "b", books = books))
        assertEquals("b", resolveCurrentBookId(activePlaybackBookId = "d", lastPlayedBookId = "b", books = books))
        assertNull(resolveCurrentBookId(activePlaybackBookId = "c", lastPlayedBookId = "d", books = books))
        assertNull(resolveCurrentBookId(activePlaybackBookId = null, lastPlayedBookId = "missing", books = books))
    }

    @Test
    fun resolveScreenTransitionCoversPlayerOpenCloseAndHorizontalDepths() {
        assertEquals(
            ScreenTransitionKind.PLAYER_OPEN,
            resolveScreenTransition(AppScreen.Library, AppScreen.Player("b1"))
        )
        assertEquals(
            ScreenTransitionKind.PLAYER_CLOSE,
            resolveScreenTransition(AppScreen.Player("b1"), AppScreen.Library)
        )
        assertEquals(
            ScreenTransitionKind.FORWARD_HORIZONTAL,
            resolveScreenTransition(AppScreen.Library, AppScreen.Book("b1"))
        )
        assertEquals(
            ScreenTransitionKind.FORWARD_HORIZONTAL,
            resolveScreenTransition(AppScreen.Player("b1"), AppScreen.ChapterInjector("b1"))
        )
        assertEquals(
            ScreenTransitionKind.BACKWARD_HORIZONTAL,
            resolveScreenTransition(AppScreen.ChapterInjector("b1"), AppScreen.Player("b1"))
        )
        assertEquals(
            ScreenTransitionKind.BACKWARD_HORIZONTAL,
            resolveScreenTransition(AppScreen.Settings, AppScreen.Library)
        )
        assertEquals(
            ScreenTransitionKind.CROSSFADE,
            resolveScreenTransition(AppScreen.Book("b1"), AppScreen.Player("b1"))
        )
    }
}
