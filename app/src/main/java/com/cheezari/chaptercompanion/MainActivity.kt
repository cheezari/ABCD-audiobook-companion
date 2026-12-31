package com.cheezari.chaptercompanion

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

internal enum class ScreenTransitionKind {
    PLAYER_OPEN,
    PLAYER_CLOSE,
    FORWARD_HORIZONTAL,
    BACKWARD_HORIZONTAL,
    CROSSFADE
}

private fun appScreenDepth(screen: AppScreen): Int = when (screen) {
    AppScreen.Library -> 0
    is AppScreen.Book, is AppScreen.Player, AppScreen.Settings -> 1
    is AppScreen.ChapterInjector -> 2
}

internal fun resolveScreenTransition(from: AppScreen, to: AppScreen): ScreenTransitionKind {
    if (from == AppScreen.Library && to is AppScreen.Player) return ScreenTransitionKind.PLAYER_OPEN
    if (from is AppScreen.Player && to == AppScreen.Library) return ScreenTransitionKind.PLAYER_CLOSE
    val fromDepth = appScreenDepth(from)
    val toDepth = appScreenDepth(to)
    return when {
        toDepth > fromDepth -> ScreenTransitionKind.FORWARD_HORIZONTAL
        toDepth < fromDepth -> ScreenTransitionKind.BACKWARD_HORIZONTAL
        else -> ScreenTransitionKind.CROSSFADE
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (shouldClearInjectorCacheOnColdStart(hasSavedInstanceState = savedInstanceState != null)) {
            // product: clear leftover injector audio only on cold start so picker kills keep staged files
            Thread { clearEphemeralInjectorCache(applicationContext) }.start()
        }
        setContent {
            ChapterDecoderRoot()
        }
    }
}

@Composable
fun ChapterDecoderRoot(
    viewModel: AbcdAppViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val currentBook = remember(playbackState.activeBookId, uiState.lastPlayedBookId, uiState.savedBooks) {
        val currentBookId = resolveCurrentBookId(
            activePlaybackBookId = playbackState.activeBookId,
            lastPlayedBookId = uiState.lastPlayedBookId,
            books = uiState.savedBooks
        )
        currentBookId?.let { id -> uiState.savedBooks.firstOrNull { it.id == id } }
    }
    val currentBookSeed = remember(
        currentBook?.id,
        currentBook?.coverFilePath,
        currentBook?.customAccentColor,
        currentBook?.updatedAtMillis
    ) {
        currentBook?.let { resolveBookCoverSeedColor(it, matchCoverAccent = true) }
    }
    val currentBookIntensity = currentBook?.accentIntensity ?: DEFAULT_ACCENT_INTENSITY

    AbcdTheme(
        themeMode = uiState.appSettings.themeMode,
        coverAccentColor = currentBookSeed,
        coverAccentIntensity = currentBookIntensity
    ) {
        ChapterDecoderApp(
            uiState = uiState,
            viewModel = viewModel
        )
    }
}

@Composable
fun ChapterDecoderApp(
    uiState: AbcdUiState,
    viewModel: AbcdAppViewModel
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { event ->
            val currentState = viewModel.uiState.value
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (event.isError && currentState.hasDiagnostics) "Diagnostics" else null,
                duration = if (event.isError) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                val report = viewModel.buildDiagnosticReportText(event.message)
                copyTextToClipboard(context, "ABCD Diagnostics", report)
                snackbarHostState.showSnackbar("Diagnostics copied to clipboard.")
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.installApkEvents.collect { apkFile ->
            launchApkInstaller(context, apkFile)
        }
    }

    val metadataPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.handleMetadataFilePicked(uri)
        }
    }

    val linkAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetBookId = viewModel.consumePendingLinkBookId()
        if (uri != null && targetBookId != null) {
            val persistableGranted = try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                true
            } catch (_: SecurityException) {
                false
            }
            viewModel.handleLinkAudioFilePicked(targetBookId, uri, persistableGranted)
        }
    }

    val injectorPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.handleInjectorFilePicked(uri)
        }
    }

    val coverImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.handleBookCoverPicked(uri)
        }
    }

    val saveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri: Uri? ->
        if (destUri != null) {
            val hasTargetBook = (viewModel.uiState.value.currentScreen as? AppScreen.ChapterInjector)
                ?.targetBookId != null
            val persistableGranted = if (hasTargetBook) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        destUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    true
                } catch (_: SecurityException) {
                    false
                }
            } else {
                false
            }
            viewModel.handleExportDestinationSelected(destUri, persistableGranted)
        }
    }

    val exportLibraryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri: Uri? ->
        if (destUri != null) {
            viewModel.exportLibraryBackup(destUri)
        }
    }

    val importLibraryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri != null) {
            viewModel.importLibraryBackup(sourceUri)
        }
    }

    BackHandler(enabled = uiState.currentScreen !is AppScreen.Library) {
        viewModel.navigateBackToLibrary()
    }

    val snackbarHost: @Composable () -> Unit = { SnackbarHost(hostState = snackbarHostState) }
    val playbackState by viewModel.playbackState.collectAsState()
    val currentBookId = remember(playbackState.activeBookId, uiState.lastPlayedBookId, uiState.savedBooks) {
        resolveCurrentBookId(
            activePlaybackBookId = playbackState.activeBookId,
            lastPlayedBookId = uiState.lastPlayedBookId,
            books = uiState.savedBooks
        )
    }
    val activePlaybackBook = playbackState.activeBookId?.let { id ->
        uiState.savedBooks.firstOrNull { it.id == id }
    }
    var lastMiniPlayerBook by remember { mutableStateOf<SavedBookRecord?>(null) }
    if (activePlaybackBook != null) {
        lastMiniPlayerBook = activePlaybackBook
    }
    val showMiniPlayer = activePlaybackBook != null &&
        activePlaybackBook.audioState == AUDIO_STATE_PLAYABLE &&
        playbackState.missingAudioBookId != activePlaybackBook.id &&
        (uiState.currentScreen is AppScreen.Library || uiState.currentScreen is AppScreen.Book)

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(
                    if (showMiniPlayer) {
                        // ux: consume nav bar inset above MiniPlayerBar so Scaffolds do not add duplicate padding
                        Modifier.consumeWindowInsets(WindowInsets.navigationBars)
                    } else {
                        Modifier
                    }
                )
        ) {
            AnimatedContent(
                targetState = uiState.currentScreen,
                contentKey = { it },
                transitionSpec = {
                    when (resolveScreenTransition(initialState, targetState)) {
                        ScreenTransitionKind.PLAYER_OPEN -> (
                            slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 8 } +
                                fadeIn(tween(220)) +
                                scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.96f)
                            ) togetherWith (
                            fadeOut(tween(180)) +
                                scaleOut(tween(240), targetScale = 0.98f)
                            )
                        ScreenTransitionKind.PLAYER_CLOSE -> (
                            fadeIn(tween(220)) +
                                scaleIn(tween(240), initialScale = 0.98f)
                            ) togetherWith (
                            slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it / 8 } +
                                fadeOut(tween(180)) +
                                scaleOut(tween(260, easing = FastOutSlowInEasing), targetScale = 0.96f)
                            )
                        ScreenTransitionKind.FORWARD_HORIZONTAL -> (
                            slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 6 } +
                                fadeIn(tween(220)) +
                                scaleIn(tween(260), initialScale = 0.97f)
                            ) togetherWith (
                            slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 10 } +
                                fadeOut(tween(160))
                            )
                        ScreenTransitionKind.BACKWARD_HORIZONTAL -> (
                            slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 10 } +
                                fadeIn(tween(220))
                            ) togetherWith (
                            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 6 } +
                                fadeOut(tween(180)) +
                                scaleOut(tween(240), targetScale = 0.97f)
                            )
                        ScreenTransitionKind.CROSSFADE -> (
                            fadeIn(tween(220)) +
                                scaleIn(tween(220), initialScale = 0.98f)
                            ) togetherWith fadeOut(tween(160))
                    }
                },
                label = "screen_transition",
                modifier = Modifier.fillMaxSize()
            ) { screen ->
                when (screen) {
                    is AppScreen.Library -> {
                        LibraryScreen(
                            books = uiState.savedBooks,
                            currentBookId = currentBookId,
                            defaultListeningSpeed = uiState.appSettings.defaultListeningSpeed,
                            matchCoverAccent = true,
                            libraryFilter = uiState.appSettings.libraryFilter,
                            librarySort = uiState.appSettings.librarySort,
                            isBusy = uiState.isBusy,
                            openLibraryCoverPicker = uiState.openLibraryCoverPicker,
                            onFilterChanged = { filter ->
                                viewModel.updateSettings { it.copy(libraryFilter = filter) }
                            },
                            onSortChanged = { sort ->
                                viewModel.updateSettings { it.copy(librarySort = sort) }
                            },
                            onOpenBook = { bookId -> viewModel.openBook(bookId) },
                            onPlayBook = { bookId -> viewModel.openPlayer(bookId) },
                            onOpenChapterInjector = { targetId -> viewModel.openChapterInjector(targetId) },
                            onOpenSettings = { viewModel.openSettings() },
                            onAddFromAudiobookFile = {
                                viewModel.prepareMetadataProbe(null)
                                metadataPickerLauncher.launch(arrayOf("audio/*"))
                            },
                            onAddManualBook = { title, author -> viewModel.addManualBook(title, author) },
                            onPreviewBookAccent = { bookId, accent, intensity ->
                                viewModel.previewBookAccent(bookId, accent, intensity)
                            },
                            onCommitBookAccent = { bookId, accent, intensity ->
                                viewModel.commitBookAccent(bookId, accent, intensity)
                            },
                            onUpdateBookMetadata = { bookId, title, author, customAccentColor, accentIntensity ->
                                viewModel.updateBookMetadata(bookId, title, author, customAccentColor, accentIntensity)
                            },
                            onPickBookCover = { bookId ->
                                viewModel.preparePickBookCover(bookId)
                                coverImagePickerLauncher.launch(arrayOf("image/*"))
                            },
                            onPasteBookCover = { bookId -> viewModel.pasteBookCoverFromClipboard(bookId) },
                            onFetchBookCover = { bookId, title, author ->
                                viewModel.fetchBookCoverOnline(bookId, title, author)
                            },
                            onSelectOpenLibraryCover = { bookId, candidate ->
                                viewModel.selectOpenLibraryCover(bookId, candidate)
                            },
                            onDismissOpenLibraryChoices = { viewModel.clearOpenLibraryCoverChoices() },
                            onResetBookCover = { bookId -> viewModel.resetBookCover(bookId) },
                            onRescanBookMetadata = { bookId ->
                                viewModel.prepareMetadataProbe(bookId)
                                metadataPickerLauncher.launch(arrayOf("audio/*"))
                            },
                            onToggleBookRead = { bookId, isRead -> viewModel.toggleBookRead(bookId, isRead) },
                            onDeleteBook = { bookId -> viewModel.deleteBook(bookId) },
                            snackbarHost = snackbarHost
                        )
                    }

                    is AppScreen.Book -> {
                        val book = uiState.savedBooks.firstOrNull { it.id == screen.bookId }
                        if (book == null) {
                            if (uiState.hasLoadedBooks) {
                                LaunchedEffect(screen.bookId) {
                                    viewModel.navigateBackToLibrary()
                                }
                            }
                        } else {
                            BookScreen(
                                book = book,
                                defaultListeningSpeed = uiState.appSettings.defaultListeningSpeed,
                                matchCoverAccent = true,
                                isBusy = uiState.isBusy,
                                openLibraryChoices = uiState.openLibraryCoverPicker
                                    ?.takeIf { it.bookId == book.id }
                                    ?.candidates
                                    .orEmpty(),
                                onBack = { viewModel.navigateBackToLibrary() },
                                onLinkAudioFile = { bookId ->
                                    viewModel.prepareLinkAudioFile(bookId)
                                    linkAudioPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onSyncSummariesChanged = { bookId, enabled ->
                                    viewModel.setSyncSummariesWithPlayback(bookId, enabled)
                                },
                                onSummaryOffsetChanged = { bookId, offset ->
                                    viewModel.setSummaryChapterOffset(bookId, offset)
                                },
                                onMatchSummaryToPlayback = { bookId ->
                                    viewModel.matchSummaryBookmarkToPlayback(bookId)
                                },
                                onGenerateSummary = { bookId -> viewModel.generateSummary(bookId) },
                                onSummaryChanged = { bookId, summary -> viewModel.updateBookSummary(bookId, summary) },
                                onCopySummaryPrompt = { title, author ->
                                    val prompt = buildExternalAiSummaryPrompt(title = title, author = author)
                                    copyTextToClipboard(context, "ABCD Summary Prompt", prompt)
                                },
                                onReadClipboard = { readTextFromClipboard(context) },
                                onBookmarkChanged = { bookId, chapter -> viewModel.updateBookBookmark(bookId, chapter) },
                                onSpeedChanged = { bookId, newSpeed -> viewModel.updateBookSpeed(bookId, newSpeed) },
                                onPreviewAccent = { bookId, accent, intensity ->
                                    viewModel.previewBookAccent(bookId, accent, intensity)
                                },
                                onCommitAccent = { bookId, accent, intensity ->
                                    viewModel.commitBookAccent(bookId, accent, intensity)
                                },
                                onUpdateMetadata = { bookId, title, author, customAccentColor, accentIntensity ->
                                    viewModel.updateBookMetadata(bookId, title, author, customAccentColor, accentIntensity)
                                },
                                onPickBookCover = { bookId ->
                                    viewModel.preparePickBookCover(bookId)
                                    coverImagePickerLauncher.launch(arrayOf("image/*"))
                                },
                                onPasteBookCover = { bookId -> viewModel.pasteBookCoverFromClipboard(bookId) },
                                onFetchBookCover = { bookId, title, author ->
                                    viewModel.fetchBookCoverOnline(bookId, title, author)
                                },
                                onSelectOpenLibraryCover = { bookId, candidate ->
                                    viewModel.selectOpenLibraryCover(bookId, candidate)
                                },
                                onDismissOpenLibraryChoices = { viewModel.clearOpenLibraryCoverChoices() },
                                onResetBookCover = { bookId -> viewModel.resetBookCover(bookId) },
                                onRescanAudioMetadata = { bookId ->
                                    viewModel.prepareMetadataProbe(bookId)
                                    metadataPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onOpenChapterInjector = { bookId -> viewModel.openChapterInjector(bookId) },
                                onToggleBookRead = { bookId, isRead -> viewModel.toggleBookRead(bookId, isRead) },
                                onDeleteBook = { bookId -> viewModel.deleteBook(bookId) },
                                onReturnToPlayer = null,
                                showChrome = true,
                                bottomContentPadding = 0.dp,
                                openActionsTrigger = 0,
                                snackbarHost = snackbarHost
                            )
                        }
                    }

                    is AppScreen.Player -> {
                        val book = uiState.savedBooks.firstOrNull { it.id == screen.bookId }
                        if (book == null) {
                            if (uiState.hasLoadedBooks) {
                                LaunchedEffect(screen.bookId) {
                                    viewModel.navigateBackToLibrary()
                                }
                            }
                        } else {
                            LaunchedEffect(book.id) {
                                viewModel.refreshListeningHistory(book.id)
                            }
                            UnifiedPlayerSummariesScreen(
                                book = book,
                                playback = playbackState,
                                settings = uiState.appSettings,
                                listeningHistory = uiState.listeningHistory,
                                matchCoverAccent = true,
                                isBusy = uiState.isBusy,
                                openLibraryChoices = uiState.openLibraryCoverPicker
                                    ?.takeIf { it.bookId == book.id }
                                    ?.candidates
                                    .orEmpty(),
                                onBack = { viewModel.navigateBackToLibrary() },
                                onTogglePlayPause = { viewModel.togglePlayPause() },
                                onSeekTo = { positionMs, trigger -> viewModel.seekTo(positionMs, trigger) },
                                onSpeedChanged = { newSpeed -> viewModel.updateBookSpeed(book.id, newSpeed) },
                                onToggleShowUnadjustedTime = {
                                    viewModel.updateSettings {
                                        it.copy(showUnadjustedPlayerTime = !it.showUnadjustedPlayerTime)
                                    }
                                },
                                onLinkAudioFile = { bookId ->
                                    viewModel.prepareLinkAudioFile(bookId)
                                    linkAudioPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onSyncSummariesChanged = { bookId, enabled ->
                                    viewModel.setSyncSummariesWithPlayback(bookId, enabled)
                                },
                                onSummaryOffsetChanged = { bookId, offset ->
                                    viewModel.setSummaryChapterOffset(bookId, offset)
                                },
                                onMatchSummaryToPlayback = { bookId ->
                                    viewModel.matchSummaryBookmarkToPlayback(bookId)
                                },
                                onGenerateSummary = { bookId -> viewModel.generateSummary(bookId) },
                                onSummaryChanged = { bookId, summary -> viewModel.updateBookSummary(bookId, summary) },
                                onCopySummaryPrompt = { title, author ->
                                    val prompt = buildExternalAiSummaryPrompt(title = title, author = author)
                                    copyTextToClipboard(context, "ABCD Summary Prompt", prompt)
                                },
                                onReadClipboard = { readTextFromClipboard(context) },
                                onBookmarkChanged = { bookId, chapter -> viewModel.updateBookBookmark(bookId, chapter) },
                                onPreviewAccent = { bookId, accent, intensity ->
                                    viewModel.previewBookAccent(bookId, accent, intensity)
                                },
                                onCommitAccent = { bookId, accent, intensity ->
                                    viewModel.commitBookAccent(bookId, accent, intensity)
                                },
                                onUpdateMetadata = { bookId, title, author, customAccentColor, accentIntensity ->
                                    viewModel.updateBookMetadata(bookId, title, author, customAccentColor, accentIntensity)
                                },
                                onPickBookCover = { bookId ->
                                    viewModel.preparePickBookCover(bookId)
                                    coverImagePickerLauncher.launch(arrayOf("image/*"))
                                },
                                onPasteBookCover = { bookId -> viewModel.pasteBookCoverFromClipboard(bookId) },
                                onFetchBookCover = { bookId, title, author ->
                                    viewModel.fetchBookCoverOnline(bookId, title, author)
                                },
                                onSelectOpenLibraryCover = { bookId, candidate ->
                                    viewModel.selectOpenLibraryCover(bookId, candidate)
                                },
                                onDismissOpenLibraryChoices = { viewModel.clearOpenLibraryCoverChoices() },
                                onResetBookCover = { bookId -> viewModel.resetBookCover(bookId) },
                                onRescanAudioMetadata = { bookId ->
                                    viewModel.prepareMetadataProbe(bookId)
                                    metadataPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onOpenChapterInjector = { bookId -> viewModel.openChapterInjector(bookId) },
                                onToggleBookRead = { bookId, isRead -> viewModel.toggleBookRead(bookId, isRead) },
                                onDeleteBook = { bookId -> viewModel.deleteBook(bookId) },
                                snackbarHost = snackbarHost
                            )
                        }
                    }

                    is AppScreen.ChapterInjector -> {
                        val injector = uiState.injector
                        ChapterInjectorScreen(
                            defaultNoiseDb = uiState.appSettings.defaultNoiseDb,
                            defaultSilenceSec = uiState.appSettings.defaultSilenceSec,
                            stagedFile = injector.stagedInputFile,
                            fileName = injector.fileName,
                            sourceExtension = injector.sourceExtension,
                            bookTitle = injector.title,
                            bookAuthor = injector.author,
                            totalDurationSeconds = injector.totalDurationSeconds,
                            initialChapters = injector.preloadedChapters,
                            isStagingFile = injector.isStagingFile,
                            lastExportedChapters = injector.lastExportedChapters,
                            hasOpenRouterApiKey = uiState.appSettings.openRouterApiKey.isNotBlank(),
                            expectedChapterCount = injector.expectedChapterCount,
                            isLookingUpChapterCount = injector.isLookingUpChapterCount,
                            isExternalBusy = uiState.isBusy,
                            pendingAttachExport = uiState.pendingAttachExport,
                            onBack = { viewModel.exitChapterInjector() },
                            onPickAudiobookFile = { injectorPickerLauncher.launch(arrayOf("audio/*")) },
                            onUpdateMetadata = { title, author -> viewModel.updateInjectorMetadata(title, author) },
                            onLookupExpectedChapterCount = { viewModel.lookupInjectorExpectedChapterCount() },
                            onPauseLibraryPlayback = { viewModel.pauseLibraryPlayback() },
                            onExportReady = { builtFile, chapters, ext, title, origName ->
                                val suggestedName = viewModel.prepareExportOutput(
                                    builtFile = builtFile,
                                    chapters = chapters,
                                    extension = ext,
                                    title = title,
                                    originalName = origName
                                )
                                saveExportLauncher.launch(suggestedName)
                            },
                            onSaveChaptersToLibrary = { chapters, duration ->
                                viewModel.saveChaptersToLibrary(
                                    targetBookId = screen.targetBookId,
                                    chapters = chapters,
                                    duration = duration
                                )
                            },
                            onConfirmAttachExport = { viewModel.confirmAttachExportedFile() },
                            onDismissAttachExport = { viewModel.dismissAttachExportedFile() },
                            onShowMessage = { msg -> viewModel.showMessage(msg) },
                            onFfmpegLog = { log -> viewModel.recordFfmpegLog(log) },
                            onError = { err -> viewModel.recordError(err) }
                        )
                    }

                    is AppScreen.Settings -> {
                        SettingsScreen(
                            settings = uiState.appSettings,
                            cacheSizeLabel = uiState.cacheSizeLabel,
                            hasDiagnostics = uiState.hasDiagnostics,
                            savedBookCount = uiState.savedBooks.size,
                            isBusy = uiState.isBusy,
                            currentVersionName = BuildConfig.VERSION_NAME,
                            currentVersionCode = BuildConfig.VERSION_CODE,
                            isCheckingUpdate = uiState.isCheckingUpdate,
                            isDownloadingUpdate = uiState.isDownloadingUpdate,
                            downloadProgress = uiState.downloadProgress,
                            availableUpdate = uiState.availableUpdate,
                            showUpdateSheet = uiState.showUpdateSheet,
                            onBack = { viewModel.navigateBackToLibrary() },
                            onUpdateSettings = { transform -> viewModel.updateSettings(transform) },
                            onExportLibrary = {
                                exportLibraryLauncher.launch(defaultLibraryBackupFileName())
                            },
                            onImportLibrary = {
                                // compat: some SAF providers mislabel .json files as octet-stream or text
                                importLibraryLauncher.launch(arrayOf("*/*"))
                            },
                            onClearCache = { viewModel.clearCache() },
                            onCopyDiagnostics = {
                                val report = viewModel.buildDiagnosticReportText(
                                    status = if (uiState.lastErrorMessage.isNotBlank()) "Error" else "OK"
                                )
                                copyTextToClipboard(context, "ABCD Diagnostics", report)
                                viewModel.showMessage("Diagnostics copied to clipboard.")
                            },
                            onCheckForUpdates = { viewModel.checkForUpdates() },
                            onOpenUpdateSheet = { viewModel.setUpdateSheetVisible(true) },
                            onDismissUpdateSheet = { viewModel.setUpdateSheetVisible(false) },
                            onDownloadAndInstallUpdate = { update ->
                                if (!canRequestPackageInstalls(context)) {
                                    openUnknownAppSourcesSettings(context)
                                    viewModel.showMessage("Allow installs from this source, then tap Install again.")
                                } else {
                                    viewModel.downloadUpdate(update)
                                }
                            },
                            snackbarHost = snackbarHost
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showMiniPlayer,
            enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(160))
        ) {
            val miniBook = activePlaybackBook ?: lastMiniPlayerBook
            if (miniBook != null) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MiniPlayerBar(
                        book = miniBook,
                        playback = playbackState,
                        onOpenPlayer = { viewModel.openPlayer(miniBook.id) },
                        onTogglePlayPause = { viewModel.togglePlayPause() },
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
