package com.cheezari.chaptercompanion

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

sealed interface AppScreen {
    data object Library : AppScreen
    data class Book(val bookId: String) : AppScreen
    data class Player(val bookId: String) : AppScreen
    data class ChapterInjector(val targetBookId: String?) : AppScreen
    data object Settings : AppScreen
}

data class InjectorStagingState(
    val stagedInputPath: String? = null,
    val stagedOutputPath: String? = null,
    val fileName: String = "",
    val sourceExtension: String = "mp3",
    val title: String = "",
    val author: String = "",
    val totalDurationSeconds: Double? = null,
    val coverBytes: ByteArray? = null,
    val lastExportedChapters: List<FinalChapter> = emptyList(),
    val preloadedChapters: List<FinalChapter> = emptyList(),
    val isStagingFile: Boolean = false,
    val expectedChapterCount: ExpectedChapterCountResult? = null,
    val isLookingUpChapterCount: Boolean = false
) {
    val stagedInputFile: File?
        get() = stagedInputPath?.takeIf { it.isNotBlank() }?.let { File(it) }

    val stagedOutputFile: File?
        get() = stagedOutputPath?.takeIf { it.isNotBlank() }?.let { File(it) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InjectorStagingState) return false
        return stagedInputPath == other.stagedInputPath &&
            stagedOutputPath == other.stagedOutputPath &&
            fileName == other.fileName &&
            sourceExtension == other.sourceExtension &&
            title == other.title &&
            author == other.author &&
            totalDurationSeconds == other.totalDurationSeconds &&
            coverBytes.contentEquals(other.coverBytes) &&
            lastExportedChapters == other.lastExportedChapters &&
            preloadedChapters == other.preloadedChapters &&
            isStagingFile == other.isStagingFile &&
            expectedChapterCount == other.expectedChapterCount &&
            isLookingUpChapterCount == other.isLookingUpChapterCount
    }

    override fun hashCode(): Int {
        var result = stagedInputPath?.hashCode() ?: 0
        result = 31 * result + (stagedOutputPath?.hashCode() ?: 0)
        result = 31 * result + fileName.hashCode()
        result = 31 * result + sourceExtension.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + author.hashCode()
        result = 31 * result + (totalDurationSeconds?.hashCode() ?: 0)
        result = 31 * result + (coverBytes?.contentHashCode() ?: 0)
        result = 31 * result + lastExportedChapters.hashCode()
        result = 31 * result + preloadedChapters.hashCode()
        result = 31 * result + isStagingFile.hashCode()
        result = 31 * result + (expectedChapterCount?.hashCode() ?: 0)
        result = 31 * result + isLookingUpChapterCount.hashCode()
        return result
    }
}

data class SnackbarMessageEvent(
    val message: String,
    val isError: Boolean = false
)

data class PendingAttachExport(
    val bookId: String,
    val uriString: String,
    val persistableGranted: Boolean,
    val chapters: List<FinalChapter>,
    val totalDurationSeconds: Double?,
    val sourceExtension: String
)

data class OpenLibraryCoverPickerState(
    val bookId: String,
    val candidates: List<OpenLibraryCoverCandidate>
)

data class AbcdUiState(
    val currentScreen: AppScreen,
    val appSettings: AppPreferencesState,
    val savedBooks: List<SavedBookRecord> = emptyList(),
    val lastPlayedBookId: String? = null,
    val listeningHistory: List<ListeningEventEntity> = emptyList(),
    val hasLoadedBooks: Boolean = false,
    val cacheSizeLabel: String = "0.0 MB",
    val lastFfmpegLog: String = "",
    val lastErrorMessage: String = "",
    val isBusy: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Float = 0f,
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateSheet: Boolean = false,
    val injector: InjectorStagingState = InjectorStagingState(),
    val pendingAttachExport: PendingAttachExport? = null,
    val openLibraryCoverPicker: OpenLibraryCoverPickerState? = null
) {
    val hasDiagnostics: Boolean
        get() = lastErrorMessage.isNotBlank() || lastFfmpegLog.isNotBlank()
}

internal const val STATE_SCREEN_TYPE = "screen_type"
internal const val STATE_SCREEN_BOOK_ID = "screen_book_id"
internal const val STATE_PENDING_PROBE_BOOK_ID = "pending_probe_book_id"
internal const val STATE_PENDING_LINK_BOOK_ID = "pending_link_book_id"
internal const val STATE_PENDING_COVER_BOOK_ID = "pending_cover_book_id"
internal const val STATE_STAGED_INPUT_PATH = "staged_input_path"
internal const val STATE_STAGED_OUTPUT_PATH = "staged_output_path"
internal const val STATE_INJECTOR_FILE_NAME = "injector_file_name"
internal const val STATE_INJECTOR_EXTENSION = "injector_extension"
internal const val STATE_INJECTOR_TITLE = "injector_title"
internal const val STATE_INJECTOR_AUTHOR = "injector_author"
internal const val STATE_INJECTOR_TOTAL_DURATION = "injector_total_duration"

private const val SCREEN_TYPE_LIBRARY = "library"
private const val SCREEN_TYPE_BOOK = "book"
private const val SCREEN_TYPE_PLAYER = "player"
private const val SCREEN_TYPE_INJECTOR = "chapter_injector"
private const val SCREEN_TYPE_SETTINGS = "settings"

internal data class EncodedAppScreen(
    val screenType: String,
    val bookId: String?
)

internal data class InjectorTransition(
    val screen: AppScreen,
    val injector: InjectorStagingState,
    val shouldDeleteStagedCache: Boolean
)

internal fun encodeAppScreen(screen: AppScreen): EncodedAppScreen {
    return when (screen) {
        AppScreen.Library -> EncodedAppScreen(SCREEN_TYPE_LIBRARY, null)
        is AppScreen.Book -> EncodedAppScreen(SCREEN_TYPE_BOOK, screen.bookId)
        is AppScreen.Player -> EncodedAppScreen(SCREEN_TYPE_PLAYER, screen.bookId)
        is AppScreen.ChapterInjector -> EncodedAppScreen(SCREEN_TYPE_INJECTOR, screen.targetBookId)
        AppScreen.Settings -> EncodedAppScreen(SCREEN_TYPE_SETTINGS, null)
    }
}

internal fun decodeAppScreen(screenType: String?, bookId: String?): AppScreen {
    return when (screenType) {
        SCREEN_TYPE_BOOK -> if (!bookId.isNullOrBlank()) AppScreen.Book(bookId) else AppScreen.Library
        SCREEN_TYPE_PLAYER -> if (!bookId.isNullOrBlank()) AppScreen.Player(bookId) else AppScreen.Library
        SCREEN_TYPE_INJECTOR -> AppScreen.ChapterInjector(bookId?.takeIf { it.isNotBlank() })
        SCREEN_TYPE_SETTINGS -> AppScreen.Settings
        else -> AppScreen.Library
    }
}

internal fun resolveInjectorExitScreen(
    targetBookId: String?,
    savedBooks: List<SavedBookRecord>
): AppScreen {
    val book = targetBookId?.let { id -> savedBooks.firstOrNull { it.id == id } }
    return when {
        book != null && book.audioState == AUDIO_STATE_PLAYABLE -> AppScreen.Player(book.id)
        book != null -> AppScreen.Book(book.id)
        else -> AppScreen.Library
    }
}

internal fun exitInjectorTransition(returnScreen: AppScreen = AppScreen.Library): InjectorTransition {
    return InjectorTransition(
        screen = returnScreen,
        injector = InjectorStagingState(),
        shouldDeleteStagedCache = true
    )
}

internal fun shouldClearInjectorCacheOnColdStart(hasSavedInstanceState: Boolean): Boolean {
    return !hasSavedInstanceState
}

fun resolveRelinkPermissionResult(persistableGranted: Boolean): String? {
    return if (persistableGranted) {
        null
    } else {
        "Access cannot be saved. Pick a local audiobook file on your device."
    }
}

internal fun applyBookBookmarkUpdate(book: SavedBookRecord, chapter: Int): SavedBookRecord {
    val safeChapter = chapter.coerceAtLeast(0)
    return when {
        book.audioState != AUDIO_STATE_PLAYABLE -> book.copy(
            lastListenedChapter = safeChapter.coerceAtLeast(1),
            highestUnlockedChapter = safeChapter
        )
        !book.syncSummariesWithPlayback -> book.copy(
            highestUnlockedChapter = safeChapter
        )
        else -> book.copy(
            highestUnlockedChapter = maxOf(
                book.highestUnlockedChapter.coerceAtLeast(0),
                safeChapter
            )
        )
    }
}

internal fun applySyncSummariesToggle(book: SavedBookRecord, enabled: Boolean): SavedBookRecord {
    // product: never auto-advance highestUnlockedChapter when re-enabling sync
    return book.copy(syncSummariesWithPlayback = enabled)
}

internal fun applySummaryChapterOffset(book: SavedBookRecord, offset: Int): SavedBookRecord {
    return book.copy(summaryChapterOffset = clampSummaryChapterOffset(offset))
}

internal fun applyMatchSummaryToPlayback(book: SavedBookRecord): SavedBookRecord {
    val target = computeCompletedSummaryChapter(book.lastListenedChapter, book.summaryChapterOffset)
    return book.copy(
        highestUnlockedChapter = maxOf(
            book.highestUnlockedChapter.coerceAtLeast(0),
            target
        )
    )
}

internal fun shouldShowMatchPlaybackPrompt(book: SavedBookRecord): Boolean {
    return book.audioState == AUDIO_STATE_PLAYABLE &&
        book.syncSummariesWithPlayback &&
        computeCompletedSummaryChapter(book.lastListenedChapter, book.summaryChapterOffset) >
        book.highestUnlockedChapter.coerceAtLeast(0)
}

internal sealed interface PostExportAttachDecision {
    data object OfferAttach : PostExportAttachDecision
    data object NoTarget : PostExportAttachDecision
    data class CannotAttach(val warning: String) : PostExportAttachDecision
}

internal fun resolvePostExportAttachDecision(
    targetBookId: String?,
    targetBookExists: Boolean,
    persistableGranted: Boolean
): PostExportAttachDecision {
    if (targetBookId == null || !targetBookExists) return PostExportAttachDecision.NoTarget
    val warning = resolveRelinkPermissionResult(persistableGranted)
    return if (warning != null) {
        PostExportAttachDecision.CannotAttach(warning)
    } else {
        PostExportAttachDecision.OfferAttach
    }
}

internal fun applyAttachExportedChapters(
    existing: SavedBookRecord,
    displayName: String,
    chapters: List<FinalChapter>,
    totalDurationSeconds: Double?,
    sourceExtension: String,
    exportRecord: ExportRecord,
    updatedAtMillis: Long
): SavedBookRecord {
    val nextExtension = sourceExtension.trim().lowercase(Locale.US).ifBlank { existing.sourceExtension }
    val nextDuration = totalDurationSeconds?.takeIf { it.isFinite() && it > 0.0 }
        ?: existing.totalDurationSeconds
    // product: preserve position, summaries, highestUnlockedChapter, and audioState until linkBookAudioFile commits
    return existing.copy(
        sourceFileName = displayName.ifBlank { existing.sourceFileName },
        sourceExtension = nextExtension,
        totalDurationSeconds = nextDuration,
        chapters = chapters,
        exportHistory = listOf(exportRecord) + existing.exportHistory,
        updatedAtMillis = updatedAtMillis
    )
}

internal fun mergeEditOntoFreshPlaybackColumns(
    edited: SavedBookRecord,
    freshFromDb: SavedBookRecord
): SavedBookRecord {
    // guard: keep concurrent PlaybackService columns when saving non-playback edits
    return edited.copy(
        currentPositionMs = freshFromDb.currentPositionMs,
        lastListenedChapter = freshFromDb.lastListenedChapter,
        highestUnlockedChapter = freshFromDb.highestUnlockedChapter,
        syncSummariesWithPlayback = freshFromDb.syncSummariesWithPlayback,
        summaryChapterOffset = freshFromDb.summaryChapterOffset,
        audioState = freshFromDb.audioState,
        audioFileUri = freshFromDb.audioFileUri
    )
}

internal fun resolveCurrentBookId(
    activePlaybackBookId: String?,
    lastPlayedBookId: String?,
    books: List<SavedBookRecord>
): String? {
    if (activePlaybackBookId != null &&
        books.any { it.id == activePlaybackBookId && !it.isRead && it.audioState == AUDIO_STATE_PLAYABLE }
    ) {
        return activePlaybackBookId
    }
    if (lastPlayedBookId != null &&
        books.any { it.id == lastPlayedBookId && !it.isRead && it.audioState == AUDIO_STATE_PLAYABLE }
    ) {
        return lastPlayedBookId
    }
    return null
}

internal fun resolveRestoredScreen(
    screen: AppScreen,
    loadedBooks: List<SavedBookRecord>
): AppScreen {
    val bookId = when (screen) {
        is AppScreen.Book -> screen.bookId
        is AppScreen.Player -> screen.bookId
        else -> return screen
    }
    return if (loadedBooks.none { it.id == bookId }) AppScreen.Library else screen
}

internal fun reconcileRestoredInjectorPaths(
    current: InjectorStagingState,
    initialInputPath: String?,
    initialOutputPath: String?,
    inputExists: Boolean,
    outputExists: Boolean
): InjectorStagingState {
    val nextInput = if (current.stagedInputPath == initialInputPath && !inputExists) {
        null
    } else {
        current.stagedInputPath
    }
    val nextOutput = if (current.stagedOutputPath == initialOutputPath && !outputExists) {
        null
    } else {
        current.stagedOutputPath
    }
    return if (nextInput == current.stagedInputPath && nextOutput == current.stagedOutputPath) {
        current
    } else {
        current.copy(stagedInputPath = nextInput, stagedOutputPath = nextOutput)
    }
}

class AbcdAppViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val repository = LibraryRepository(
        context = application,
        database = AbcdDatabase.getInstance(application)
    )
    private val playbackController = PlaybackController(application)
    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    private val bookMutationMutex = Mutex()
    private var injectorStageJob: Job? = null
    // order: wait for startup migration and initial load before mutations or picker callbacks read savedBooks
    private val initializationDone = CompletableDeferred<Unit>()

    private val _uiState = MutableStateFlow(
        AbcdUiState(
            currentScreen = decodeAppScreen(
                screenType = savedStateHandle[STATE_SCREEN_TYPE],
                bookId = savedStateHandle[STATE_SCREEN_BOOK_ID]
            ),
            appSettings = loadAppPreferences(application),
            injector = restoreInjectorStagingState()
        )
    )
    val uiState: StateFlow<AbcdUiState> = _uiState.asStateFlow()

    // guard: buffer events so startup migration errors emitted before collection are delivered once
    private val _snackbarEvents = Channel<SnackbarMessageEvent>(Channel.BUFFERED)
    val snackbarEvents: Flow<SnackbarMessageEvent> = _snackbarEvents.receiveAsFlow()

    // guard: emit install APK as one-shot event so downloadUpdate never retains an Activity reference across rotation
    private val _installApkEvents = Channel<File>(Channel.BUFFERED)
    val installApkEvents: Flow<File> = _installApkEvents.receiveAsFlow()

    init {
        playbackController.applySettings(_uiState.value.appSettings)
        playbackController.connect()
        viewModelScope.launch {
            try {
                val initialInjector = _uiState.value.injector
                val migrationOutcome = repository.migrateLegacyJsonIfNeeded()
                val books = repository.loadAllBooks()
                val lastPlayedId = repository.getMostRecentlyPlayedBookId()
                val (inputExists, outputExists, cacheLabel) = withContext(Dispatchers.IO) {
                    val hasInput = initialInjector.stagedInputPath?.let { File(it).isFile } == true
                    val hasOutput = initialInjector.stagedOutputPath?.let { File(it).isFile } == true
                    Triple(hasInput, hasOutput, formatCacheSizeLabel(getApplication()))
                }

                var screenToPersist: AppScreen? = null
                var injectorToPersist: InjectorStagingState? = null
                _uiState.update { state ->
                    screenToPersist = null
                    injectorToPersist = null
                    val nextScreen = resolveRestoredScreen(state.currentScreen, books)
                    if (nextScreen != state.currentScreen) {
                        screenToPersist = nextScreen
                    }
                    val reconciledInjector = reconcileRestoredInjectorPaths(
                        current = state.injector,
                        initialInputPath = initialInjector.stagedInputPath,
                        initialOutputPath = initialInjector.stagedOutputPath,
                        inputExists = inputExists,
                        outputExists = outputExists
                    )
                    val nextInjector = if (
                        nextScreen is AppScreen.ChapterInjector &&
                        nextScreen.targetBookId != null &&
                        reconciledInjector.stagedInputPath != null &&
                        reconciledInjector.preloadedChapters.isEmpty()
                    ) {
                        val targetChapters = books
                            .firstOrNull { it.id == nextScreen.targetBookId }
                            ?.chapters
                            .orEmpty()
                        if (targetChapters.isNotEmpty()) {
                            reconciledInjector.copy(preloadedChapters = targetChapters)
                        } else {
                            reconciledInjector
                        }
                    } else {
                        reconciledInjector
                    }
                    if (reconciledInjector != state.injector) {
                        injectorToPersist = reconciledInjector
                    }
                    state.copy(
                        currentScreen = nextScreen,
                        savedBooks = books,
                        lastPlayedBookId = lastPlayedId,
                        hasLoadedBooks = true,
                        cacheSizeLabel = cacheLabel,
                        injector = nextInjector
                    )
                }
                screenToPersist?.let { persistScreen(it) }
                injectorToPersist?.let { persistInjectorStaging(it) }

                if (migrationOutcome is MigrationOutcome.Failed) {
                    emitSnackbar(migrationOutcome.message, isError = true)
                }
            } finally {
                initializationDone.complete(Unit)
            }
            launch {
                repository.observeMostRecentlyPlayedBookId()
                    .distinctUntilChanged()
                    .collect { playedBookId ->
                        _uiState.update { state -> state.copy(lastPlayedBookId = playedBookId) }
                    }
            }
            // order: observe Room only after startup migration completes so legacy rows never flicker before migration
            repository.observeAllBooks()
                .distinctUntilChanged()
                .collect { books ->
                    _uiState.update { state ->
                        state.copy(savedBooks = books, hasLoadedBooks = true)
                    }
                }
        }
    }

    override fun onCleared() {
        playbackController.release()
        // product: delete staged injector audio when the Activity finishes permanently
        clearEphemeralInjectorCache(getApplication())
        super.onCleared()
    }

    fun openBook(bookId: String) {
        setScreen(AppScreen.Book(bookId))
    }

    fun openPlayer(bookId: String) {
        _uiState.update { state ->
            state.copy(listeningHistory = state.listeningHistory.filter { it.bookId == bookId })
        }
        refreshListeningHistory(bookId)
        setScreen(AppScreen.Player(bookId))
    }

    fun refreshListeningHistory(bookId: String) {
        viewModelScope.launch {
            initializationDone.await()
            val events = repository.getListeningEventsForBook(bookId)
            _uiState.update { state ->
                val activePlayerBookId = (state.currentScreen as? AppScreen.Player)?.bookId
                if (activePlayerBookId == null || activePlayerBookId == bookId) {
                    state.copy(listeningHistory = events)
                } else {
                    state
                }
            }
        }
    }

    fun togglePlayPause() {
        val currentScreen = _uiState.value.currentScreen
        val activeBookId = playbackController.state.value.activeBookId
        if (currentScreen is AppScreen.Player && activeBookId != currentScreen.bookId) {
            val book = _uiState.value.savedBooks.firstOrNull { it.id == currentScreen.bookId } ?: return
            if (book.audioState != AUDIO_STATE_PLAYABLE) return
            val effectiveSpeed = resolveEffectiveSpeed(
                book.listeningSpeedOverride,
                _uiState.value.appSettings.defaultListeningSpeed
            )
            playbackController.loadAndPlay(
                book = book,
                startPositionMs = book.currentPositionMs,
                speed = effectiveSpeed,
                autoPlay = true
            )
            scheduleHistoryRefresh(book.id)
            return
        }
        playbackController.togglePlayPause()
        val historyBookId = (currentScreen as? AppScreen.Player)?.bookId ?: activeBookId
        if (historyBookId != null) {
            scheduleHistoryRefresh(historyBookId)
        }
    }

    fun seekTo(positionMs: Long, trigger: ListeningTriggerSource) {
        val currentScreen = _uiState.value.currentScreen
        val activeBookId = playbackController.state.value.activeBookId
        if (currentScreen is AppScreen.Player && activeBookId != currentScreen.bookId) {
            val targetBookId = currentScreen.bookId
            val safePosMs = positionMs.coerceAtLeast(0L)
            var persistedBook: SavedBookRecord? = null
            _uiState.update { state ->
                val existing = state.savedBooks.firstOrNull { it.id == targetBookId } ?: return@update state
                val nextChapter = resolveChapterIndexForPosition(existing.chapters, safePosMs)
                // product: seeking a browsed book before Play preserves the previous hero book and unlock state
                val updated = existing.copy(
                    currentPositionMs = safePosMs,
                    lastListenedChapter = nextChapter
                )
                persistedBook = updated
                state.copy(
                    savedBooks = state.savedBooks.map { if (it.id == targetBookId) updated else it }
                )
            }
            val toPersist = persistedBook ?: return
            viewModelScope.launch {
                initializationDone.await()
                bookMutationMutex.withLock {
                    val freshUnlocked = repository.loadAllBooks()
                        .firstOrNull { it.id == toPersist.id }
                        ?.highestUnlockedChapter
                        ?: toPersist.highestUnlockedChapter
                    repository.updatePlaybackProgress(
                        bookId = toPersist.id,
                        currentPositionMs = toPersist.currentPositionMs,
                        lastListenedChapter = toPersist.lastListenedChapter,
                        highestUnlockedChapter = freshUnlocked,
                        updatedAtMillis = toPersist.updatedAtMillis
                    )
                }
            }
            return
        }
        playbackController.seekTo(positionMs, trigger)
        val historyBookId = (currentScreen as? AppScreen.Player)?.bookId ?: activeBookId
        if (historyBookId != null) {
            scheduleHistoryRefresh(historyBookId)
        }
    }

    fun pauseLibraryPlayback() {
        playbackController.pause()
    }

    fun openSettings() {
        refreshCacheLabel()
        setScreen(AppScreen.Settings)
    }

    fun openChapterInjector(targetBookId: String?) {
        injectorStageJob?.cancel()
        val targetBook = targetBookId?.let { id ->
            _uiState.value.savedBooks.firstOrNull { it.id == id }
        }
        val audioUriString = targetBook
            ?.audioFileUri
            ?.takeIf { it.isNotBlank() && targetBook.audioState == AUDIO_STATE_PLAYABLE }
        val nextInjector = InjectorStagingState(
            title = targetBook?.title.orEmpty(),
            author = targetBook?.author.orEmpty(),
            totalDurationSeconds = targetBook?.totalDurationSeconds,
            preloadedChapters = targetBook?.chapters.orEmpty(),
            isStagingFile = audioUriString != null
        )
        val nextScreen = AppScreen.ChapterInjector(targetBookId)
        persistScreen(nextScreen)
        persistInjectorStaging(nextInjector)
        _uiState.update { state ->
            state.copy(
                currentScreen = nextScreen,
                injector = nextInjector,
                pendingAttachExport = null,
                isBusy = audioUriString != null,
                lastErrorMessage = ""
            )
        }
        if (targetBook != null && audioUriString != null) {
            val appContext = getApplication<Application>()
            injectorStageJob = viewModelScope.launch {
                try {
                    initializationDone.await()
                    val uri = Uri.parse(audioUriString)
                    val (probed, copied) = withContext(Dispatchers.IO) {
                        clearEphemeralInjectorCache(appContext)
                        val meta = probeAudioBookMetadata(appContext, uri)
                        val staged = copyUriToCache(appContext, uri, meta.displayName)
                        meta to staged
                    }
                    // guard: drop staged file if the listener left Chapter Injector while staging
                    if (_uiState.value.currentScreen != nextScreen) {
                        withContext(Dispatchers.IO) {
                            clearEphemeralInjectorCache(appContext)
                        }
                        return@launch
                    }
                    val chapters = resolvePreloadedInjectorChapters(targetBook.chapters, probed.chapters)
                    val resolvedTitle = targetBook.title.ifBlank {
                        probed.title.ifBlank { probed.displayName.substringBeforeLast('.') }
                    }
                    val resolvedAuthor = targetBook.author.ifBlank { probed.author }
                    val stagedInjector = InjectorStagingState(
                        stagedInputPath = copied.absolutePath,
                        stagedOutputPath = null,
                        fileName = probed.displayName,
                        sourceExtension = probed.extension,
                        title = resolvedTitle,
                        author = resolvedAuthor,
                        totalDurationSeconds = probed.totalDurationSeconds ?: targetBook.totalDurationSeconds,
                        coverBytes = probed.coverBytes,
                        lastExportedChapters = emptyList(),
                        preloadedChapters = chapters,
                        isStagingFile = false,
                        expectedChapterCount = null,
                        isLookingUpChapterCount = false
                    )
                    persistInjectorStaging(stagedInjector)
                    _uiState.update { it.copy(injector = stagedInjector) }
                    refreshCacheLabelInternal()
                } catch (ce: CancellationException) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        clearEphemeralInjectorCache(appContext)
                    }
                    throw ce
                } catch (t: Throwable) {
                    // guard: omit exception text because ContentResolver errors can include SAF URIs
                    val msg = "Could not preload active audio file (${t.javaClass.simpleName})."
                    _uiState.update { state ->
                        if (state.currentScreen == nextScreen) {
                            state.copy(
                                lastErrorMessage = msg,
                                injector = state.injector.copy(isStagingFile = false)
                            )
                        } else {
                            state
                        }
                    }
                    emitSnackbar("Could not preload active audio file. Select a file manually.", isError = true)
                } finally {
                    _uiState.update { state ->
                        if (state.currentScreen == nextScreen) {
                            state.copy(
                                isBusy = false,
                                injector = state.injector.copy(isStagingFile = false)
                            )
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    fun exitChapterInjector() {
        injectorStageJob?.cancel()
        val targetBookId = (_uiState.value.currentScreen as? AppScreen.ChapterInjector)?.targetBookId
        val returnScreen = resolveInjectorExitScreen(targetBookId, _uiState.value.savedBooks)
        val transition = exitInjectorTransition(returnScreen)
        persistScreen(transition.screen)
        persistInjectorStaging(transition.injector)
        _uiState.update { state ->
            state.copy(
                currentScreen = transition.screen,
                injector = transition.injector,
                pendingAttachExport = null,
                isBusy = false
            )
        }
        if (transition.shouldDeleteStagedCache) {
            viewModelScope.launch(Dispatchers.IO) {
                clearEphemeralInjectorCache(getApplication())
                refreshCacheLabelInternal()
            }
        }
    }

    fun navigateBackToLibrary() {
        if (_uiState.value.currentScreen is AppScreen.ChapterInjector) {
            exitChapterInjector()
        } else {
            setScreen(AppScreen.Library)
        }
    }

    fun prepareMetadataProbe(targetBookId: String?) {
        savedStateHandle[STATE_PENDING_PROBE_BOOK_ID] = targetBookId
    }

    fun prepareLinkAudioFile(bookId: String) {
        savedStateHandle[STATE_PENDING_LINK_BOOK_ID] = bookId
    }

    fun consumePendingLinkBookId(): String? {
        val targetId: String? = savedStateHandle[STATE_PENDING_LINK_BOOK_ID]
        savedStateHandle[STATE_PENDING_LINK_BOOK_ID] = null
        return targetId?.takeIf { it.isNotBlank() }
    }

    fun handleLinkAudioFilePicked(bookId: String, uri: Uri, persistableGranted: Boolean) {
        val permissionWarning = resolveRelinkPermissionResult(persistableGranted)
        if (permissionWarning != null) {
            // guard: do not save a PLAYABLE URI without persistable read access
            emitSnackbar(permissionWarning, isError = true)
            return
        }
        _uiState.update { it.copy(isBusy = true, lastErrorMessage = "") }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val appContext = getApplication<Application>()
                val existingCover = _uiState.value.savedBooks
                    .firstOrNull { it.id == bookId }
                    ?.coverFilePath
                    .orEmpty()
                val (meta, coverPath) = withContext(Dispatchers.IO) {
                    val probed = probeAudioBookMetadata(appContext, uri)
                    val savedCover = if (existingCover.isNotBlank() && File(existingCover).exists()) {
                        existingCover
                    } else {
                        saveCoverBytesToDisk(appContext, bookId, probed.coverBytes)
                    }
                    probed to savedCover
                }

                val nowMs = System.currentTimeMillis()
                val uriString = uri.toString()
                var linked = false
                bookMutationMutex.withLock {
                    // order: read latest Room row so concurrent PlaybackService progress is preserved
                    val existing = repository.loadAllBooks().firstOrNull { it.id == bookId }
                        ?: return@withLock
                    val durationSeconds = meta.totalDurationSeconds ?: existing.totalDurationSeconds
                    val durationMs = durationSeconds
                        ?.takeIf { it.isFinite() && it > 0.0 }
                        ?.let { (it * 1_000.0).roundToLong() }
                        ?: 0L
                    // order: keep existing audioState during upsert so Room never emits PLAYABLE without book_files
                    val metadataUpdated = existing.copy(
                        title = existing.title.ifBlank {
                            meta.title.ifBlank { meta.displayName.substringBeforeLast('.') }
                        },
                        author = existing.author.ifBlank { meta.author },
                        sourceFileName = meta.displayName,
                        sourceExtension = meta.extension,
                        coverFilePath = coverPath.ifBlank { existing.coverFilePath },
                        totalDurationSeconds = durationSeconds,
                        chapters = if (existing.chapters.isEmpty() && meta.chapters.isNotEmpty()) {
                            meta.chapters
                        } else {
                            existing.chapters
                        },
                        updatedAtMillis = nowMs
                    )
                    repository.upsertBookAndLinkAudioFile(
                        record = metadataUpdated,
                        uri = uriString,
                        durationMs = durationMs,
                        updatedAtMillis = nowMs
                    )
                    val linkedRecord = metadataUpdated.copy(
                        audioState = AUDIO_STATE_PLAYABLE,
                        audioFileUri = uriString
                    )
                    _uiState.update { state ->
                        val sorted = (listOf(linkedRecord) + state.savedBooks.filterNot { it.id == bookId })
                            .sortedByDescending { it.updatedAtMillis }
                        state.copy(savedBooks = sorted)
                    }
                    linked = true
                }
                if (linked) {
                    val playbackSnapshot = playbackController.state.value
                    if (playbackSnapshot.activeBookId == bookId || playbackSnapshot.missingAudioBookId == bookId) {
                        // guard: clear unloaded missing-audio session state so Play reloads the newly linked URI
                        playbackController.stopAndClearIfActive(bookId)
                    }
                    emitSnackbar("Audio file linked. Ready to play.")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                // guard: omit exception text because ContentResolver errors can include SAF URIs
                val msg = "Could not link audio file (${t.javaClass.simpleName})."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar(msg, isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun handleMetadataFilePicked(uri: Uri) {
        val targetId: String? = savedStateHandle[STATE_PENDING_PROBE_BOOK_ID]
        savedStateHandle[STATE_PENDING_PROBE_BOOK_ID] = null
        _uiState.update { it.copy(isBusy = true, lastErrorMessage = "") }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val appContext = getApplication<Application>()
                val bookId = targetId ?: UUID.randomUUID().toString()
                val existingCover = _uiState.value.savedBooks
                    .firstOrNull { it.id == targetId }
                    ?.coverFilePath
                    .orEmpty()
                val (meta, coverPath) = withContext(Dispatchers.IO) {
                    val probed = probeAudioBookMetadata(appContext, uri)
                    var cover = saveCoverBytesToDisk(appContext, bookId, probed.coverBytes)
                    if (cover.isBlank()) {
                        if (existingCover.isNotBlank() && File(existingCover).exists()) {
                            cover = existingCover
                        } else {
                            val lookupTitle = probed.title.ifBlank {
                                probed.displayName.substringBeforeLast('.')
                            }
                            cover = fetchBookCoverFromOpenLibrary(
                                context = appContext,
                                bookId = bookId,
                                title = lookupTitle,
                                author = probed.author
                            )
                        }
                    }
                    probed to cover
                }

                if (targetId != null) {
                    updateBook(targetId) { existing ->
                        existing.copy(
                            title = existing.title.ifBlank {
                                meta.title.ifBlank { meta.displayName.substringBeforeLast('.') }
                            },
                            author = existing.author.ifBlank { meta.author },
                            sourceFileName = meta.displayName,
                            sourceExtension = meta.extension,
                            coverFilePath = coverPath.ifBlank { existing.coverFilePath },
                            totalDurationSeconds = meta.totalDurationSeconds ?: existing.totalDurationSeconds,
                            chapters = if (meta.chapters.isNotEmpty()) meta.chapters else existing.chapters
                        )
                    }
                    val unlinked = if (meta.chapters.isNotEmpty()) {
                        val currentBook = _uiState.value.savedBooks.firstOrNull { it.id == targetId }
                        maybeAutoUnlinkMismatchedSummaries(
                            bookId = targetId,
                            chapters = meta.chapters,
                            summaryText = currentBook?.savedSummaryText.orEmpty()
                        )
                    } else {
                        false
                    }
                    emitSnackbar(
                        when {
                            unlinked -> "Updated metadata (${meta.chapters.size} chapters). Summaries unlinked because counts differ."
                            meta.chapters.isNotEmpty() -> "Updated metadata (${meta.chapters.size} chapters)."
                            else -> "Updated audio duration. No embedded chapters found."
                        }
                    )
                } else {
                    val newRecord = SavedBookRecord(
                        id = bookId,
                        title = meta.title
                            .ifBlank { meta.displayName.substringBeforeLast('.') }
                            .trim()
                            .ifBlank { "Untitled Book" },
                        author = meta.author.trim(),
                        sourceFileName = meta.displayName,
                        sourceExtension = meta.extension,
                        coverFilePath = coverPath,
                        totalDurationSeconds = meta.totalDurationSeconds,
                        chapters = meta.chapters,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    insertBookInStateAndDb(newRecord)
                    setScreen(AppScreen.Book(bookId))
                    emitSnackbar(
                        if (meta.chapters.isNotEmpty()) {
                            "Added book with ${meta.chapters.size} chapters."
                        } else {
                            "Added book. No embedded chapters found."
                        }
                    )
                }
                refreshCacheLabelInternal()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not read audiobook metadata."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar("Metadata error: $msg", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun addManualBook(title: String, author: String) {
        val newId = UUID.randomUUID().toString()
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                val coverPath = withContext(Dispatchers.IO) {
                    fetchBookCoverFromOpenLibrary(getApplication(), newId, title, author)
                }
                val record = SavedBookRecord(
                    id = newId,
                    title = title,
                    author = author,
                    coverFilePath = coverPath,
                    updatedAtMillis = System.currentTimeMillis()
                )
                insertBookInStateAndDb(record)
                setScreen(AppScreen.Book(newId))
                emitSnackbar("Added book to Library.")
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun previewBookAccent(bookId: String, customAccentColor: Int?, accentIntensity: Float) {
        val clamped = clampAccentIntensity(accentIntensity)
        _uiState.update { state ->
            val updatedBooks = state.savedBooks.map { book ->
                if (book.id == bookId) {
                    book.copy(
                        customAccentColor = customAccentColor,
                        accentIntensity = clamped
                    )
                } else {
                    book
                }
            }
            state.copy(savedBooks = updatedBooks)
        }
    }

    fun commitBookAccent(bookId: String, customAccentColor: Int?, accentIntensity: Float) {
        val clamped = clampAccentIntensity(accentIntensity)
        updateBook(bookId, bumpTimestamp = false) {
            it.copy(
                customAccentColor = customAccentColor,
                accentIntensity = clamped
            )
        }
    }

    fun updateBookMetadata(
        bookId: String,
        title: String,
        author: String,
        customAccentColor: Int?,
        accentIntensity: Float
    ) {
        val clamped = clampAccentIntensity(accentIntensity)
        updateBook(bookId) {
            it.copy(
                title = title,
                author = author,
                customAccentColor = customAccentColor,
                accentIntensity = clamped
            )
        }
        emitSnackbar("Updated book details.")
    }

    fun preparePickBookCover(bookId: String) {
        savedStateHandle[STATE_PENDING_COVER_BOOK_ID] = bookId
    }

    fun handleBookCoverPicked(uri: Uri) {
        val bookId: String = savedStateHandle[STATE_PENDING_COVER_BOOK_ID] ?: return
        savedStateHandle[STATE_PENDING_COVER_BOOK_ID] = null
        _uiState.update { it.copy(isBusy = true, openLibraryCoverPicker = null) }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val savedPath = withContext(Dispatchers.IO) {
                    saveCoverUriToDisk(getApplication(), bookId, uri)
                }
                if (savedPath.isNotBlank()) {
                    updateBook(bookId) { it.copy(coverFilePath = savedPath) }
                    refreshCacheLabelInternal()
                    emitSnackbar("Updated book cover.")
                } else {
                    emitSnackbar("Could not read that image.", isError = true)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emitSnackbar("Could not update book cover.", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun pasteBookCoverFromClipboard(bookId: String) {
        _uiState.update { it.copy(isBusy = true, openLibraryCoverPicker = null) }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val savedPath = withContext(Dispatchers.IO) {
                    val bytes = readImageBytesFromClipboard(getApplication()) ?: return@withContext ""
                    saveCoverBytesToDisk(getApplication(), bookId, bytes)
                }
                if (savedPath.isNotBlank()) {
                    updateBook(bookId) { it.copy(coverFilePath = savedPath) }
                    refreshCacheLabelInternal()
                    emitSnackbar("Pasted cover from clipboard.")
                } else {
                    emitSnackbar("No image found on clipboard.")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emitSnackbar("Could not paste cover image.", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun fetchBookCoverOnline(bookId: String, titleOverride: String, authorOverride: String) {
        val book = _uiState.value.savedBooks.firstOrNull { it.id == bookId } ?: return
        val queryTitle = titleOverride.trim().ifBlank { book.title.trim() }
        val queryAuthor = authorOverride.trim().ifBlank { book.author.trim() }
        if (queryTitle.isBlank()) {
            emitSnackbar("Enter a book title first.", isError = true)
            return
        }
        _uiState.update { it.copy(isBusy = true, openLibraryCoverPicker = null) }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val candidates = withContext(Dispatchers.IO) {
                    searchOpenLibraryCoverCandidates(queryTitle, queryAuthor, maxCount = 6)
                }
                when {
                    candidates.isEmpty() -> {
                        emitSnackbar("No covers found on Open Library.")
                    }
                    candidates.size == 1 -> {
                        val fetchedPath = withContext(Dispatchers.IO) {
                            downloadOpenLibraryCoverToDisk(getApplication(), bookId, candidates[0])
                        }
                        if (fetchedPath.isNotBlank()) {
                            updateBook(bookId) { it.copy(coverFilePath = fetchedPath) }
                            refreshCacheLabelInternal()
                            emitSnackbar("Updated cover from Open Library.")
                        } else {
                            emitSnackbar("Could not download cover from Open Library.", isError = true)
                        }
                    }
                    else -> {
                        _uiState.update {
                            it.copy(openLibraryCoverPicker = OpenLibraryCoverPickerState(bookId, candidates))
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emitSnackbar("Could not fetch cover from Open Library.", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun selectOpenLibraryCover(bookId: String, candidate: OpenLibraryCoverCandidate) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val fetchedPath = withContext(Dispatchers.IO) {
                    downloadOpenLibraryCoverToDisk(getApplication(), bookId, candidate)
                }
                if (fetchedPath.isNotBlank()) {
                    updateBook(bookId) { it.copy(coverFilePath = fetchedPath) }
                    _uiState.update { it.copy(openLibraryCoverPicker = null) }
                    refreshCacheLabelInternal()
                    emitSnackbar("Updated cover from Open Library.")
                } else {
                    emitSnackbar("Could not download cover from Open Library.", isError = true)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emitSnackbar("Could not download cover from Open Library.", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun clearOpenLibraryCoverChoices() {
        _uiState.update { it.copy(openLibraryCoverPicker = null) }
    }

    fun resetBookCover(bookId: String) {
        val book = _uiState.value.savedBooks.firstOrNull { it.id == bookId } ?: return
        val existingPath = book.coverFilePath
        val audioUriString = book.audioFileUri
        _uiState.update { it.copy(isBusy = true, openLibraryCoverPicker = null) }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val restoredPath = if (!audioUriString.isNullOrBlank()) {
                    withContext(Dispatchers.IO) {
                        val bytes = extractEmbeddedCoverBytesFromUri(getApplication(), Uri.parse(audioUriString))
                            ?: return@withContext ""
                        saveCoverBytesToDisk(getApplication(), bookId, bytes)
                    }
                } else {
                    ""
                }
                if (restoredPath.isNotBlank()) {
                    updateBook(bookId) { it.copy(coverFilePath = restoredPath) }
                    refreshCacheLabelInternal()
                    emitSnackbar("Restored original cover from audiobook.")
                } else {
                    updateBook(bookId) { it.copy(coverFilePath = "") }
                    if (existingPath.isNotBlank()) {
                        withContext(Dispatchers.IO) {
                            File(existingPath).delete()
                        }
                    }
                    refreshCacheLabelInternal()
                    emitSnackbar(
                        if (audioUriString.isNullOrBlank()) {
                            "No linked audio file. Cleared custom cover."
                        } else {
                            "No embedded cover found. Cleared custom cover."
                        }
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emitSnackbar("Could not restore embedded cover.", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun toggleBookRead(bookId: String, isRead: Boolean) {
        // ux: keep order when marking read; bump to active when moving back to unread
        updateBook(bookId, bumpTimestamp = !isRead) { it.copy(isRead = isRead) }
        emitSnackbar(if (isRead) "Marked as read." else "Moved back to Library.")
    }

    fun deleteBook(bookId: String) {
        val target = _uiState.value.savedBooks.firstOrNull { it.id == bookId }
        val currentScreen = _uiState.value.currentScreen
        val shouldLeaveBookScreen = currentScreen == AppScreen.Book(bookId) ||
            currentScreen == AppScreen.Player(bookId)
        playbackController.stopAndClearIfActive(bookId)
        if (shouldLeaveBookScreen) {
            persistScreen(AppScreen.Library)
        }
        _uiState.update { state ->
            state.copy(
                savedBooks = state.savedBooks.filterNot { it.id == bookId },
                listeningHistory = state.listeningHistory.filterNot { it.bookId == bookId },
                currentScreen = if (shouldLeaveBookScreen) AppScreen.Library else state.currentScreen
            )
        }
        viewModelScope.launch {
            initializationDone.await()
            bookMutationMutex.withLock {
                repository.deleteBook(bookId)
            }
            if (target?.coverFilePath?.isNotBlank() == true) {
                withContext(Dispatchers.IO) { File(target.coverFilePath).delete() }
            }
        }
        emitSnackbar("Removed book from Library.")
    }

    fun generateSummary(bookId: String) {
        val target = _uiState.value.savedBooks.firstOrNull { it.id == bookId } ?: return
        val settings = _uiState.value.appSettings
        if (settings.openRouterApiKey.isBlank()) {
            emitSnackbar("Add an OpenRouter API key in Settings first.")
            return
        }
        _uiState.update { it.copy(isBusy = true, lastErrorMessage = "") }
        viewModelScope.launch {
            try {
                val generated = executeWithRetry(maxRetries = settings.maxRetries) {
                    fetchOpenRouterChapterSummaries(
                        apiKey = settings.openRouterApiKey.trim(),
                        useFreeApisOnly = settings.useFreeApisOnly,
                        promptStyle = settings.summaryPromptStyle,
                        customPrompt = settings.customSummaryPrompt,
                        title = target.title,
                        author = target.author,
                        timeoutSeconds = settings.timeoutSeconds
                    )
                }
                updateBook(bookId) { it.copy(savedSummaryText = generated) }
                val unlinked = maybeAutoUnlinkMismatchedSummaries(
                    bookId = bookId,
                    chapters = target.chapters,
                    summaryText = generated
                )
                emitSnackbar(
                    if (unlinked) {
                        "Summary saved. Unlinked because chapter counts differ."
                    } else {
                        "Summary saved to Library."
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Request failed."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar("Summary error: $msg", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun updateBookSummary(bookId: String, summary: String) {
        updateBook(bookId) { it.copy(savedSummaryText = summary) }
        val currentBook = _uiState.value.savedBooks.firstOrNull { it.id == bookId }
        if (currentBook != null && maybeAutoUnlinkMismatchedSummaries(bookId, currentBook.chapters, summary)) {
            emitSnackbar("Summaries unlinked because chapter counts differ.")
        }
    }

    fun updateBookBookmark(bookId: String, chapter: Int) {
        var updatedRecord: SavedBookRecord? = null
        var shouldUpdateLastListened = false
        _uiState.update { state ->
            updatedRecord = null
            shouldUpdateLastListened = false
            val existing = state.savedBooks.firstOrNull { it.id == bookId } ?: return@update state
            val updated = applyBookBookmarkUpdate(existing, chapter)
                .copy(updatedAtMillis = System.currentTimeMillis())
            shouldUpdateLastListened = existing.audioState != AUDIO_STATE_PLAYABLE
            updatedRecord = updated
            val sorted = (listOf(updated) + state.savedBooks.filterNot { it.id == bookId })
                .sortedByDescending { it.updatedAtMillis }
            state.copy(savedBooks = sorted)
        }
        val toPersist = updatedRecord ?: return
        if (toPersist.audioState == AUDIO_STATE_PLAYABLE) {
            playbackController.updateSummarySyncState(
                bookId = bookId,
                highestUnlockedChapter = toPersist.highestUnlockedChapter
            )
        }
        viewModelScope.launch {
            initializationDone.await()
            bookMutationMutex.withLock {
                // guard: update only bookmark columns so playback position written by PlaybackService is preserved
                repository.updateSummaryBookmarkState(
                    bookId = bookId,
                    highestUnlockedChapter = toPersist.highestUnlockedChapter,
                    lastListenedChapter = if (shouldUpdateLastListened) {
                        toPersist.lastListenedChapter
                    } else {
                        null
                    },
                    updatedAtMillis = toPersist.updatedAtMillis
                )
            }
        }
    }

    fun setSyncSummariesWithPlayback(bookId: String, enabled: Boolean) {
        var updatedRecord: SavedBookRecord? = null
        _uiState.update { state ->
            updatedRecord = null
            val existing = state.savedBooks.firstOrNull { it.id == bookId } ?: return@update state
            val updated = applySyncSummariesToggle(existing, enabled)
            updatedRecord = updated
            val sorted = (listOf(updated) + state.savedBooks.filterNot { it.id == bookId })
                .sortedByDescending { it.updatedAtMillis }
            state.copy(savedBooks = sorted)
        }
        val toPersist = updatedRecord ?: return
        if (toPersist.audioState == AUDIO_STATE_PLAYABLE) {
            playbackController.updateSummarySyncState(
                bookId = bookId,
                syncSummariesWithPlayback = enabled
            )
        }
        viewModelScope.launch {
            initializationDone.await()
            bookMutationMutex.withLock {
                // guard: update only sync column so playback position written by PlaybackService is preserved
                repository.updateSummarySyncState(
                    bookId = bookId,
                    syncSummariesWithPlayback = enabled,
                    updatedAtMillis = toPersist.updatedAtMillis
                )
            }
        }
    }

    fun setSummaryChapterOffset(bookId: String, offset: Int) {
        var updatedRecord: SavedBookRecord? = null
        val clamped = clampSummaryChapterOffset(offset)
        _uiState.update { state ->
            updatedRecord = null
            val existing = state.savedBooks.firstOrNull { it.id == bookId } ?: return@update state
            val updated = applySummaryChapterOffset(existing, clamped)
                .copy(updatedAtMillis = System.currentTimeMillis())
            updatedRecord = updated
            val sorted = (listOf(updated) + state.savedBooks.filterNot { it.id == bookId })
                .sortedByDescending { it.updatedAtMillis }
            state.copy(savedBooks = sorted)
        }
        val toPersist = updatedRecord ?: return
        if (toPersist.audioState == AUDIO_STATE_PLAYABLE) {
            playbackController.updateSummarySyncState(
                bookId = bookId,
                summaryChapterOffset = clamped
            )
        }
        viewModelScope.launch {
            initializationDone.await()
            bookMutationMutex.withLock {
                // guard: update only offset column so playback position written by PlaybackService is preserved
                repository.updateSummaryChapterOffset(
                    bookId = bookId,
                    summaryChapterOffset = clamped,
                    updatedAtMillis = toPersist.updatedAtMillis
                )
            }
        }
    }

    private fun maybeAutoUnlinkMismatchedSummaries(
        bookId: String,
        chapters: List<FinalChapter>,
        summaryText: String
    ): Boolean {
        val currentBook = _uiState.value.savedBooks.firstOrNull { it.id == bookId } ?: return false
        if (
            shouldAutoUnlinkSummariesForCountMismatch(
                audioChapterCount = chapters.size,
                summaryText = summaryText,
                syncSummariesWithPlayback = currentBook.syncSummariesWithPlayback,
                summaryChapterOffset = currentBook.summaryChapterOffset
            )
        ) {
            setSyncSummariesWithPlayback(bookId, enabled = false)
            return true
        }
        return false
    }

    fun matchSummaryBookmarkToPlayback(bookId: String) {
        var updatedRecord: SavedBookRecord? = null
        _uiState.update { state ->
            updatedRecord = null
            val existing = state.savedBooks.firstOrNull { it.id == bookId } ?: return@update state
            val updated = applyMatchSummaryToPlayback(existing)
            updatedRecord = updated
            val sorted = (listOf(updated) + state.savedBooks.filterNot { it.id == bookId })
                .sortedByDescending { it.updatedAtMillis }
            state.copy(savedBooks = sorted)
        }
        val toPersist = updatedRecord ?: return
        if (toPersist.audioState == AUDIO_STATE_PLAYABLE) {
            playbackController.updateSummarySyncState(
                bookId = bookId,
                highestUnlockedChapter = toPersist.highestUnlockedChapter
            )
        }
        viewModelScope.launch {
            initializationDone.await()
            bookMutationMutex.withLock {
                // guard: update only highestUnlockedChapter so playback position written by PlaybackService is preserved
                repository.updateSummaryBookmarkState(
                    bookId = bookId,
                    highestUnlockedChapter = toPersist.highestUnlockedChapter,
                    lastListenedChapter = null,
                    updatedAtMillis = toPersist.updatedAtMillis
                )
            }
        }
    }

    fun updateBookSpeed(bookId: String, newSpeed: Float) {
        val defaultSpeed = _uiState.value.appSettings.defaultListeningSpeed
        val override = normalizeBookSpeedOverride(newSpeed, defaultSpeed)
        updateBook(bookId) { it.copy(listeningSpeedOverride = override) }
        if (playbackController.state.value.activeBookId == bookId) {
            playbackController.setSpeed(snapListeningSpeed(newSpeed))
        }
    }

    fun updateInjectorMetadata(title: String, author: String) {
        val nextInjector = _uiState.value.injector.copy(
            title = title,
            author = author
        )
        persistInjectorStaging(nextInjector)
        _uiState.update { it.copy(injector = nextInjector) }
    }

    fun lookupInjectorExpectedChapterCount() {
        val state = _uiState.value
        val settings = state.appSettings
        val injector = state.injector
        if (injector.isLookingUpChapterCount) return
        if (settings.openRouterApiKey.isBlank()) {
            emitSnackbar("Add an OpenRouter API key in Settings first.", isError = true)
            return
        }
        val cleanTitle = injector.title.trim()
        if (cleanTitle.isEmpty()) {
            emitSnackbar("Enter a book title first.", isError = true)
            return
        }
        val cleanAuthor = injector.author.trim()
        _uiState.update { current ->
            current.copy(injector = current.injector.copy(isLookingUpChapterCount = true))
        }
        viewModelScope.launch {
            try {
                val result = executeWithRetry(settings.maxRetries) {
                    fetchOpenRouterExpectedChapterCount(
                        apiKey = settings.openRouterApiKey,
                        useFreeApisOnly = settings.useFreeApisOnly,
                        title = cleanTitle,
                        author = cleanAuthor,
                        timeoutSeconds = settings.timeoutSeconds
                    )
                }
                _uiState.update { current ->
                    current.copy(
                        injector = current.injector.copy(
                            expectedChapterCount = result,
                            isLookingUpChapterCount = false
                        )
                    )
                }
                if (result != null) {
                    emitSnackbar("Expected ~${result.chapterCount} chapters.")
                } else {
                    emitSnackbar("Could not confirm chapter count for this book.")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = redactDiagnosticText(t.message ?: "Chapter count lookup failed.")
                _uiState.update { current ->
                    current.copy(
                        lastErrorMessage = msg,
                        injector = current.injector.copy(isLookingUpChapterCount = false)
                    )
                }
                emitSnackbar("Chapter count lookup failed.", isError = true)
            }
        }
    }

    fun handleInjectorFilePicked(uri: Uri) {
        injectorStageJob?.cancel()
        val targetBookId = (_uiState.value.currentScreen as? AppScreen.ChapterInjector)?.targetBookId
        val targetBookChapters = targetBookId?.let { id ->
            _uiState.value.savedBooks.firstOrNull { it.id == id }?.chapters.orEmpty()
        }.orEmpty()
        val clearedChaptersState = _uiState.value.injector.copy(
            lastExportedChapters = emptyList(),
            isStagingFile = false
        )
        _uiState.update {
            it.copy(
                isBusy = true,
                lastErrorMessage = "",
                injector = clearedChaptersState
            )
        }
        viewModelScope.launch {
            try {
                // order: wait for startup path pruning before replacing staged files (including same filename)
                initializationDone.await()
                val appContext = getApplication<Application>()
                val (meta, copied) = withContext(Dispatchers.IO) {
                    clearEphemeralInjectorCache(appContext)
                    val probed = probeAudioBookMetadata(appContext, uri)
                    val staged = copyUriToCache(appContext, uri, probed.displayName)
                    probed to staged
                }
                val preloaded = meta.chapters.ifEmpty { targetBookChapters }
                val nextInjector = InjectorStagingState(
                    stagedInputPath = copied.absolutePath,
                    stagedOutputPath = null,
                    fileName = meta.displayName,
                    sourceExtension = meta.extension,
                    title = meta.title.ifBlank { meta.displayName.substringBeforeLast('.') },
                    author = meta.author,
                    totalDurationSeconds = meta.totalDurationSeconds,
                    coverBytes = meta.coverBytes,
                    lastExportedChapters = emptyList(),
                    preloadedChapters = preloaded,
                    isStagingFile = false,
                    expectedChapterCount = null,
                    isLookingUpChapterCount = false
                )
                persistInjectorStaging(nextInjector)
                _uiState.update { it.copy(injector = nextInjector) }
                refreshCacheLabelInternal()
                emitSnackbar("Staged ${meta.extension.uppercase()} file for chapter detection.")
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Staging failed."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar("Staging error: $msg", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun prepareExportOutput(
        builtFile: File,
        chapters: List<FinalChapter>,
        extension: String,
        title: String,
        originalName: String
    ): String {
        val nextInjector = _uiState.value.injector.copy(
            stagedOutputPath = builtFile.absolutePath,
            lastExportedChapters = chapters
        )
        persistInjectorStaging(nextInjector)
        _uiState.update { it.copy(injector = nextInjector) }
        val baseName = title.ifBlank { originalName.substringBeforeLast('.') }
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .trim()
            .ifBlank { "Audiobook" }
        return "${baseName}_Chapterized.$extension"
    }

    fun handleExportDestinationSelected(destUri: Uri, persistableGranted: Boolean) {
        val outFile = _uiState.value.injector.stagedOutputFile
        if (outFile == null || !outFile.exists()) return
        val targetBookId = (_uiState.value.currentScreen as? AppScreen.ChapterInjector)?.targetBookId
        val exportSnapshot = _uiState.value.injector
        _uiState.update { it.copy(isBusy = true, pendingAttachExport = null) }
        viewModelScope.launch {
            try {
                // order: wait for startup path pruning before deleting staged output files
                initializationDone.await()
                val appContext = getApplication<Application>()
                exportCacheFileToUri(appContext, outFile, destUri)
                withContext(Dispatchers.IO) {
                    outFile.delete()
                    clearEphemeralInjectorCache(appContext)
                }
                val nextInjector = _uiState.value.injector.copy(
                    stagedInputPath = null,
                    stagedOutputPath = null
                )
                persistInjectorStaging(nextInjector)
                val targetBookExists = targetBookId != null &&
                    _uiState.value.savedBooks.any { it.id == targetBookId }
                val attachDecision = resolvePostExportAttachDecision(
                    targetBookId = targetBookId,
                    targetBookExists = targetBookExists,
                    persistableGranted = persistableGranted
                )
                val attachRequest = if (attachDecision is PostExportAttachDecision.OfferAttach && targetBookId != null) {
                    PendingAttachExport(
                        bookId = targetBookId,
                        uriString = destUri.toString(),
                        persistableGranted = persistableGranted,
                        chapters = exportSnapshot.lastExportedChapters,
                        totalDurationSeconds = exportSnapshot.totalDurationSeconds,
                        sourceExtension = exportSnapshot.sourceExtension
                    )
                } else {
                    null
                }
                _uiState.update {
                    it.copy(
                        injector = nextInjector,
                        pendingAttachExport = attachRequest
                    )
                }
                refreshCacheLabelInternal()
                emitSnackbar("Saved chapterized copy. Ready in Voice Audiobook Player.")
                if (attachDecision is PostExportAttachDecision.CannotAttach) {
                    // guard: skip the Attach dialog when persistable read access was not granted
                    emitSnackbar(attachDecision.warning, isError = true)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                // guard: omit exception text because ContentResolver errors can include SAF URIs
                val msg = "Save failed (${t.javaClass.simpleName})."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar(msg, isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun dismissAttachExportedFile() {
        _uiState.update { it.copy(pendingAttachExport = null) }
    }

    fun confirmAttachExportedFile() {
        var pending: PendingAttachExport? = null
        _uiState.update { state ->
            pending = state.pendingAttachExport
            state.copy(pendingAttachExport = null)
        }
        val request = pending ?: return
        val permissionWarning = resolveRelinkPermissionResult(request.persistableGranted)
        if (permissionWarning != null) {
            // guard: do not save a PLAYABLE URI without persistable read access
            emitSnackbar(permissionWarning, isError = true)
            return
        }
        _uiState.update { it.copy(isBusy = true, lastErrorMessage = "") }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val appContext = getApplication<Application>()
                val destUri = Uri.parse(request.uriString)
                val wasActive = playbackController.state.value.activeBookId == request.bookId
                if (wasActive) {
                    // order: pause before reading Room so PlaybackService flushes the latest position
                    playbackController.pause()
                }
                val meta = probeAudioBookMetadata(appContext, destUri)
                if (wasActive) {
                    // order: wait briefly so PlaybackService finishes writing the pause position to Room
                    delay(250L)
                }
                val nowMs = System.currentTimeMillis()
                var attached = false
                bookMutationMutex.withLock {
                    // order: read latest Room row so PlaybackService progress is never overwritten
                    val existing = repository.loadAllBooks().firstOrNull { it.id == request.bookId }
                        ?: return@withLock
                    val reloadedChapters = meta.chapters.ifEmpty { request.chapters }
                    val nextDurationSeconds = meta.totalDurationSeconds
                        ?: request.totalDurationSeconds
                        ?: existing.totalDurationSeconds
                    val nextExtension = meta.extension
                        .ifBlank { request.sourceExtension }
                        .ifBlank { existing.sourceExtension }
                    val exportRecord = ExportRecord(
                        id = UUID.randomUUID().toString(),
                        exportedAtMillis = nowMs,
                        fileLabel = "Chapterized.$nextExtension",
                        chapterCount = reloadedChapters.size
                    )
                    val metadataUpdated = applyAttachExportedChapters(
                        existing = existing,
                        displayName = meta.displayName,
                        chapters = reloadedChapters,
                        totalDurationSeconds = nextDurationSeconds,
                        sourceExtension = nextExtension,
                        exportRecord = exportRecord,
                        updatedAtMillis = nowMs
                    )
                    val durationMs = nextDurationSeconds
                        ?.takeIf { it.isFinite() && it > 0.0 }
                        ?.let { (it * 1_000.0).roundToLong() }
                        ?: 0L
                    repository.upsertBookAndLinkAudioFile(
                        record = metadataUpdated,
                        uri = request.uriString,
                        durationMs = durationMs,
                        updatedAtMillis = nowMs
                    )
                    val linkedRecord = metadataUpdated.copy(
                        audioState = AUDIO_STATE_PLAYABLE,
                        audioFileUri = request.uriString
                    )
                    _uiState.update { state ->
                        val sorted = (listOf(linkedRecord) + state.savedBooks.filterNot { it.id == request.bookId })
                            .sortedByDescending { it.updatedAtMillis }
                        state.copy(savedBooks = sorted)
                    }
                    attached = true
                }
                if (attached) {
                    val currentBook = _uiState.value.savedBooks.firstOrNull { it.id == request.bookId }
                    if (currentBook != null) {
                        maybeAutoUnlinkMismatchedSummaries(
                            bookId = request.bookId,
                            chapters = currentBook.chapters,
                            summaryText = currentBook.savedSummaryText
                        )
                    }
                    val playbackSnapshot = playbackController.state.value
                    if (playbackSnapshot.activeBookId == request.bookId ||
                        playbackSnapshot.missingAudioBookId == request.bookId
                    ) {
                        // guard: clear active playback state so Play reloads the newly attached SAF URI
                        playbackController.stopAndClearIfActive(request.bookId)
                    }
                    emitSnackbar("Attached exported file and updated chapters.")
                    clearInjectorAndNavigate(AppScreen.Player(request.bookId))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                // guard: omit exception text because ContentResolver errors can include SAF URIs
                val msg = "Could not attach exported file (${t.javaClass.simpleName})."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar(msg, isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun saveChaptersToLibrary(
        targetBookId: String?,
        chapters: List<FinalChapter>,
        duration: Double?
    ) {
        val snapshot = _uiState.value.injector
        val exportRec = ExportRecord(
            id = UUID.randomUUID().toString(),
            exportedAtMillis = System.currentTimeMillis(),
            fileLabel = "Chapterized.${snapshot.sourceExtension}",
            chapterCount = chapters.size
        )
        viewModelScope.launch {
            initializationDone.await()
            if (targetBookId != null && _uiState.value.savedBooks.any { it.id == targetBookId }) {
                val targetSummaryText = _uiState.value.savedBooks
                    .firstOrNull { it.id == targetBookId }
                    ?.savedSummaryText
                    .orEmpty()
                updateBook(targetBookId) { existing ->
                    existing.copy(
                        chapters = chapters,
                        totalDurationSeconds = duration ?: existing.totalDurationSeconds,
                        exportHistory = listOf(exportRec) + existing.exportHistory
                    )
                }
                val unlinked = maybeAutoUnlinkMismatchedSummaries(
                    bookId = targetBookId,
                    chapters = chapters,
                    summaryText = targetSummaryText
                )
                emitSnackbar(
                    if (unlinked) {
                        "Saved ${chapters.size} chapters. Summaries unlinked because counts differ."
                    } else {
                        "Saved ${chapters.size} chapters to Library."
                    }
                )
                clearInjectorAndNavigate(resolveInjectorExitScreen(targetBookId, _uiState.value.savedBooks))
            } else {
                val newId = UUID.randomUUID().toString()
                val cleanTitle = snapshot.title.trim().ifBlank { "Untitled Book" }
                val appContext = getApplication<Application>()
                val coverPath = withContext(Dispatchers.IO) {
                    saveCoverBytesToDisk(appContext, newId, snapshot.coverBytes)
                        .ifBlank {
                            fetchBookCoverFromOpenLibrary(appContext, newId, cleanTitle, snapshot.author)
                        }
                }
                val record = SavedBookRecord(
                    id = newId,
                    title = cleanTitle,
                    author = snapshot.author.trim(),
                    sourceFileName = snapshot.fileName,
                    sourceExtension = snapshot.sourceExtension,
                    coverFilePath = coverPath,
                    totalDurationSeconds = duration,
                    chapters = chapters,
                    exportHistory = listOf(exportRec),
                    updatedAtMillis = System.currentTimeMillis()
                )
                insertBookInStateAndDb(record)
                emitSnackbar("Saved book and ${chapters.size} chapters to Library.")
                clearInjectorAndNavigate(AppScreen.Book(newId))
            }
        }
    }

    fun recordFfmpegLog(log: String) {
        _uiState.update { it.copy(lastFfmpegLog = log) }
    }

    fun recordError(message: String) {
        _uiState.update { it.copy(lastErrorMessage = message) }
    }

    fun showMessage(message: String) {
        emitSnackbar(message)
    }

    fun updateSettings(transform: (AppPreferencesState) -> AppPreferencesState) {
        val current = _uiState.value.appSettings
        val updated = updateAndSavePreferences(getApplication(), current, transform)
        playbackController.applySettings(updated)
        val channelChanged = updated.betaUpdatesEnabled != current.betaUpdatesEnabled
        _uiState.update { state ->
            state.copy(
                appSettings = updated,
                availableUpdate = if (channelChanged) null else state.availableUpdate,
                showUpdateSheet = if (channelChanged) false else state.showUpdateSheet
            )
        }
    }

    fun exportLibraryBackup(destUri: Uri) {
        _uiState.update { it.copy(isBusy = true, lastErrorMessage = "") }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val books = _uiState.value.savedBooks
                val count = exportLibraryBackupToUri(getApplication(), books, destUri)
                emitSnackbar(formatLibraryExportSummary(count))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not export library."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar("Export error: $msg", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun importLibraryBackup(sourceUri: Uri) {
        _uiState.update { it.copy(isBusy = true, lastErrorMessage = "") }
        viewModelScope.launch {
            try {
                initializationDone.await()
                val imported = importLibraryBackupFromUri(getApplication(), sourceUri)
                if (imported.isEmpty()) {
                    emitSnackbar("Backup file contains no books.")
                } else {
                    val result = bookMutationMutex.withLock {
                        // order: read latest Room rows so audioState and progress match local book_files
                        val currentBooks = repository.loadAllBooks()
                        val merged = mergeImportedBooks(currentBooks, imported)
                        repository.replaceAllBooks(merged.mergedBooks)
                        merged
                    }
                    _uiState.update { it.copy(savedBooks = result.mergedBooks) }
                    emitSnackbar(formatLibraryImportSummary(result))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not import library."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar("Import error: $msg", isError = true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { clearAppCacheFiles(getApplication()) }
            val nextInjector = _uiState.value.injector.copy(
                stagedInputPath = null,
                stagedOutputPath = null
            )
            persistInjectorStaging(nextInjector)
            _uiState.update { it.copy(injector = nextInjector) }
            refreshCacheLabelInternal()
            emitSnackbar("Cleared cached temporary files.")
        }
    }

    fun buildDiagnosticReportText(status: String): String {
        val state = _uiState.value
        return formatDiagnosticReport(
            status = status,
            sourceExtension = state.injector.sourceExtension,
            chapterCount = state.injector.lastExportedChapters.size,
            ffmpegLog = state.lastFfmpegLog,
            lastError = state.lastErrorMessage
        )
    }

    fun checkForUpdates() {
        val includeBeta = _uiState.value.appSettings.betaUpdatesEnabled
        _uiState.update { it.copy(isCheckingUpdate = true, lastErrorMessage = "") }
        viewModelScope.launch {
            try {
                when (
                    val result = checkForAppUpdate(
                        currentVersionName = BuildConfig.VERSION_NAME,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        includeBeta = includeBeta
                    )
                ) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        _uiState.update {
                            it.copy(availableUpdate = result.update, showUpdateSheet = true)
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        _uiState.update { it.copy(availableUpdate = null) }
                        emitSnackbar("You're on the latest version (v${result.currentVersionName}).")
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not check for updates."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar("Update check error: $msg", isError = true)
            } finally {
                _uiState.update { it.copy(isCheckingUpdate = false) }
            }
        }
    }

    fun setUpdateSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showUpdateSheet = visible) }
    }

    fun downloadUpdate(update: AppUpdateInfo) {
        _uiState.update {
            it.copy(isDownloadingUpdate = true, downloadProgress = 0f, lastErrorMessage = "")
        }
        viewModelScope.launch {
            try {
                val apkFile = downloadUpdateApk(getApplication(), update) { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                }
                _uiState.update { it.copy(showUpdateSheet = false) }
                refreshCacheLabelInternal()
                _installApkEvents.trySend(apkFile)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not download update."
                _uiState.update { it.copy(lastErrorMessage = msg) }
                emitSnackbar("Update download error: $msg", isError = true)
            } finally {
                _uiState.update { it.copy(isDownloadingUpdate = false) }
            }
        }
    }

    private fun restoreInjectorStagingState(): InjectorStagingState {
        return InjectorStagingState(
            stagedInputPath = savedStateHandle[STATE_STAGED_INPUT_PATH],
            stagedOutputPath = savedStateHandle[STATE_STAGED_OUTPUT_PATH],
            fileName = savedStateHandle[STATE_INJECTOR_FILE_NAME] ?: "",
            sourceExtension = savedStateHandle[STATE_INJECTOR_EXTENSION] ?: "mp3",
            title = savedStateHandle[STATE_INJECTOR_TITLE] ?: "",
            author = savedStateHandle[STATE_INJECTOR_AUTHOR] ?: "",
            totalDurationSeconds = savedStateHandle[STATE_INJECTOR_TOTAL_DURATION]
        )
    }

    private fun persistScreen(screen: AppScreen) {
        val encoded = encodeAppScreen(screen)
        savedStateHandle[STATE_SCREEN_TYPE] = encoded.screenType
        savedStateHandle[STATE_SCREEN_BOOK_ID] = encoded.bookId
    }

    private fun persistInjectorStaging(injector: InjectorStagingState) {
        savedStateHandle[STATE_STAGED_INPUT_PATH] = injector.stagedInputPath
        savedStateHandle[STATE_STAGED_OUTPUT_PATH] = injector.stagedOutputPath
        savedStateHandle[STATE_INJECTOR_FILE_NAME] = injector.fileName
        savedStateHandle[STATE_INJECTOR_EXTENSION] = injector.sourceExtension
        savedStateHandle[STATE_INJECTOR_TITLE] = injector.title
        savedStateHandle[STATE_INJECTOR_AUTHOR] = injector.author
        savedStateHandle[STATE_INJECTOR_TOTAL_DURATION] = injector.totalDurationSeconds
    }

    private fun setScreen(screen: AppScreen) {
        persistScreen(screen)
        _uiState.update { it.copy(currentScreen = screen) }
    }

    private fun clearInjectorAndNavigate(destination: AppScreen) {
        val cleared = InjectorStagingState()
        persistScreen(destination)
        persistInjectorStaging(cleared)
        _uiState.update {
            it.copy(
                currentScreen = destination,
                injector = cleared,
                pendingAttachExport = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            clearEphemeralInjectorCache(getApplication())
            refreshCacheLabelInternal()
        }
    }

    private fun updateBook(
        bookId: String,
        bumpTimestamp: Boolean = true,
        transform: (SavedBookRecord) -> SavedBookRecord
    ) {
        val editTimestamp = System.currentTimeMillis()
        var existsInState = false
        _uiState.update { state ->
            val existing = state.savedBooks.firstOrNull { it.id == bookId } ?: return@update state
            existsInState = true
            val transformed = transform(existing)
            val updated = if (bumpTimestamp) {
                transformed.copy(updatedAtMillis = editTimestamp)
            } else {
                transformed
            }
            val sorted = (listOf(updated) + state.savedBooks.filterNot { it.id == bookId })
                .sortedByDescending { it.updatedAtMillis }
            state.copy(savedBooks = sorted)
        }
        if (!existsInState) return
        viewModelScope.launch {
            initializationDone.await()
            bookMutationMutex.withLock {
                // order: read latest Room row so non-playback edits never revert concurrent progress
                val fresh = repository.loadAllBooks().firstOrNull { it.id == bookId } ?: return@withLock
                val transformed = transform(fresh)
                val edited = if (bumpTimestamp) {
                    transformed.copy(updatedAtMillis = editTimestamp)
                } else {
                    transformed
                }
                val merged = mergeEditOntoFreshPlaybackColumns(edited = edited, freshFromDb = fresh)
                repository.upsertBook(merged)
            }
        }
    }

    private suspend fun insertBookInStateAndDb(record: SavedBookRecord) {
        initializationDone.await()
        _uiState.update { state ->
            val sorted = (listOf(record) + state.savedBooks.filterNot { it.id == record.id })
                .sortedByDescending { it.updatedAtMillis }
            state.copy(savedBooks = sorted)
        }
        bookMutationMutex.withLock {
            repository.upsertBook(record)
        }
    }

    private fun scheduleHistoryRefresh(bookId: String) {
        viewModelScope.launch {
            // order: wait briefly so PlaybackService finishes writing the listening event to Room
            delay(250L)
            refreshListeningHistory(bookId)
        }
    }

    private fun refreshCacheLabel() {
        viewModelScope.launch { refreshCacheLabelInternal() }
    }

    private suspend fun refreshCacheLabelInternal() {
        val label = withContext(Dispatchers.IO) { formatCacheSizeLabel(getApplication()) }
        _uiState.update { it.copy(cacheSizeLabel = label) }
    }

    private fun emitSnackbar(message: String, isError: Boolean = false) {
        _snackbarEvents.trySend(SnackbarMessageEvent(message = message, isError = isError))
    }
}
