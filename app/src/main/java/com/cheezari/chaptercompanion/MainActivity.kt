package com.cheezari.chaptercompanion

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

private sealed interface AppScreen {
    data object Library : AppScreen
    data class Book(val bookId: String) : AppScreen
    data class ChapterInjector(val targetBookId: String?) : AppScreen
    data object Settings : AppScreen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // product: clear any leftover injector audio from a prior crash or process kill
        Thread { clearEphemeralInjectorCache(applicationContext) }.start()
        setContent {
            ChapterDecoderRoot()
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            clearEphemeralInjectorCache(applicationContext)
        }
        super.onDestroy()
    }
}

@Composable
fun ChapterDecoderRoot() {
    val context = LocalContext.current
    var appSettings by remember { mutableStateOf(loadAppPreferences(context)) }

    AbcdTheme(
        themeMode = appSettings.themeMode,
        accentPreset = appSettings.accentPreset,
        useDynamicColor = appSettings.useDynamicColor
    ) {
        ChapterDecoderApp(
            appSettings = appSettings,
            onSettingsUpdated = { updated -> appSettings = updated }
        )
    }
}

@Composable
fun ChapterDecoderApp(
    appSettings: AppPreferencesState,
    onSettingsUpdated: (AppPreferencesState) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Library) }
    var savedBooks by remember { mutableStateOf(loadSavedBooks(context)) }
    var cacheSizeLabel by remember { mutableStateOf(formatCacheSizeLabel(context)) }

    var lastFfmpegLog by remember { mutableStateOf("") }
    var lastErrorMessage by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showUpdateSheet by remember { mutableStateOf(false) }

    var pendingProbeBookId by remember { mutableStateOf<String?>(null) }

    var stagedInputFile by remember { mutableStateOf<File?>(null) }
    var stagedOutputFile by remember { mutableStateOf<File?>(null) }
    var injectorFileName by remember { mutableStateOf("") }
    var injectorExtension by remember { mutableStateOf("mp3") }
    var injectorTitle by remember { mutableStateOf("") }
    var injectorAuthor by remember { mutableStateOf("") }
    var injectorTotalDuration by remember { mutableStateOf<Double?>(null) }
    var injectorCoverBytes by remember { mutableStateOf<ByteArray?>(null) }
    var lastExportedChapters by remember { mutableStateOf<List<FinalChapter>>(emptyList()) }

    fun refreshCacheLabel() {
        cacheSizeLabel = formatCacheSizeLabel(context)
    }

    fun showMessage(message: String, isError: Boolean = false) {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (isError && (lastErrorMessage.isNotBlank() || lastFfmpegLog.isNotBlank())) {
                    "Diagnostics"
                } else {
                    null
                },
                duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                val report = formatDiagnosticReport(
                    status = message,
                    sourceExtension = injectorExtension,
                    chapterCount = lastExportedChapters.size,
                    ffmpegLog = lastFfmpegLog,
                    lastError = lastErrorMessage
                )
                copyTextToClipboard(context, "ABCD Diagnostics", report)
                snackbarHostState.showSnackbar("Diagnostics copied to clipboard.")
            }
        }
    }

    fun persistBooks(updated: List<SavedBookRecord>) {
        val sorted = updated.sortedByDescending { it.updatedAtMillis }
        savedBooks = sorted
        saveSavedBooks(context, sorted)
    }

    fun clearInjectorState() {
        stagedInputFile = null
        stagedOutputFile = null
        injectorFileName = ""
        injectorExtension = "mp3"
        injectorTitle = ""
        injectorAuthor = ""
        injectorTotalDuration = null
        injectorCoverBytes = null
        lastExportedChapters = emptyList()
        scope.launch(Dispatchers.IO) {
            clearEphemeralInjectorCache(context)
            withContext(Dispatchers.Main) { refreshCacheLabel() }
        }
    }

    fun updateBook(
        bookId: String,
        bumpTimestamp: Boolean = true,
        transform: (SavedBookRecord) -> SavedBookRecord
    ) {
        val existing = savedBooks.firstOrNull { it.id == bookId } ?: return
        val transformed = transform(existing)
        val updatedRecord = if (bumpTimestamp) {
            transformed.copy(updatedAtMillis = System.currentTimeMillis())
        } else {
            transformed
        }
        persistBooks(listOf(updatedRecord) + savedBooks.filterNot { it.id == bookId })
    }

    val metadataPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val targetId = pendingProbeBookId
        pendingProbeBookId = null
        isBusy = true
        lastErrorMessage = ""
        scope.launch {
            try {
                val bookId = targetId ?: UUID.randomUUID().toString()
                val (meta, coverPath) = withContext(Dispatchers.IO) {
                    val probed = probeAudioBookMetadata(context, uri)
                    var cover = saveCoverBytesToDisk(context, bookId, probed.coverBytes)
                    if (cover.isBlank()) {
                        val existingCover = savedBooks.firstOrNull { it.id == targetId }?.coverFilePath.orEmpty()
                        if (existingCover.isNotBlank() && File(existingCover).exists()) {
                            cover = existingCover
                        } else {
                            val lookupTitle = probed.title.ifBlank { probed.displayName.substringBeforeLast('.') }
                            cover = fetchBookCoverFromOpenLibrary(context, bookId, lookupTitle, probed.author)
                        }
                    }
                    probed to cover
                }

                if (targetId != null) {
                    updateBook(targetId) { existing ->
                        existing.copy(
                            title = existing.title.ifBlank { meta.title.ifBlank { meta.displayName.substringBeforeLast('.') } },
                            author = existing.author.ifBlank { meta.author },
                            sourceFileName = meta.displayName,
                            sourceExtension = meta.extension,
                            coverFilePath = coverPath.ifBlank { existing.coverFilePath },
                            totalDurationSeconds = meta.totalDurationSeconds ?: existing.totalDurationSeconds,
                            chapters = if (meta.chapters.isNotEmpty()) meta.chapters else existing.chapters
                        )
                    }
                    showMessage(
                        if (meta.chapters.isNotEmpty()) "Updated metadata (${meta.chapters.size} chapters)."
                        else "Updated audio duration. No embedded chapters found."
                    )
                } else {
                    val newRecord = SavedBookRecord(
                        id = bookId,
                        title = meta.title.ifBlank { meta.displayName.substringBeforeLast('.') }.trim().ifBlank { "Untitled Book" },
                        author = meta.author.trim(),
                        sourceFileName = meta.displayName,
                        sourceExtension = meta.extension,
                        coverFilePath = coverPath,
                        totalDurationSeconds = meta.totalDurationSeconds,
                        chapters = meta.chapters,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    persistBooks(listOf(newRecord) + savedBooks)
                    currentScreen = AppScreen.Book(bookId)
                    showMessage(
                        if (meta.chapters.isNotEmpty()) "Added book with ${meta.chapters.size} chapters."
                        else "Added book. No embedded chapters found."
                    )
                }
                refreshCacheLabel()
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not read audiobook metadata."
                lastErrorMessage = msg
                showMessage("Metadata error: $msg", isError = true)
            } finally {
                isBusy = false
            }
        }
    }

    val injectorPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isBusy = true
        lastErrorMessage = ""
        lastExportedChapters = emptyList()
        scope.launch {
            try {
                val (meta, copied) = withContext(Dispatchers.IO) {
                    clearEphemeralInjectorCache(context)
                    val probed = probeAudioBookMetadata(context, uri)
                    val staged = copyUriToCache(context, uri, probed.displayName)
                    probed to staged
                }
                stagedInputFile = copied
                stagedOutputFile = null
                injectorFileName = meta.displayName
                injectorExtension = meta.extension
                injectorTitle = meta.title.ifBlank { meta.displayName.substringBeforeLast('.') }
                injectorAuthor = meta.author
                injectorTotalDuration = meta.totalDurationSeconds
                injectorCoverBytes = meta.coverBytes
                refreshCacheLabel()
                showMessage("Staged ${meta.extension.uppercase()} file for chapter detection.")
            } catch (t: Throwable) {
                val msg = t.message ?: "Staging failed."
                lastErrorMessage = msg
                showMessage("Staging error: $msg", isError = true)
            } finally {
                isBusy = false
            }
        }
    }

    val saveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri: Uri? ->
        val outFile = stagedOutputFile
        if (destUri == null || outFile == null || !outFile.exists()) return@rememberLauncherForActivityResult
        isBusy = true
        scope.launch {
            try {
                exportCacheFileToUri(context, outFile, destUri)
                withContext(Dispatchers.IO) {
                    outFile.delete()
                    clearEphemeralInjectorCache(context)
                }
                stagedInputFile = null
                stagedOutputFile = null
                refreshCacheLabel()
                showMessage("Saved chapterized copy. Ready in Voice Audiobook Player.")
            } catch (t: Throwable) {
                val msg = t.message ?: "Save failed."
                lastErrorMessage = msg
                showMessage("Save error: $msg", isError = true)
            } finally {
                isBusy = false
            }
        }
    }

    val exportLibraryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri: Uri? ->
        if (destUri == null) return@rememberLauncherForActivityResult
        isBusy = true
        lastErrorMessage = ""
        scope.launch {
            try {
                val count = exportLibraryBackupToUri(context, savedBooks, destUri)
                showMessage(formatLibraryExportSummary(count))
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not export library."
                lastErrorMessage = msg
                showMessage("Export error: $msg", isError = true)
            } finally {
                isBusy = false
            }
        }
    }

    val importLibraryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri == null) return@rememberLauncherForActivityResult
        isBusy = true
        lastErrorMessage = ""
        scope.launch {
            try {
                val imported = importLibraryBackupFromUri(context, sourceUri)
                if (imported.isEmpty()) {
                    showMessage("Backup file contains no books.")
                } else {
                    val result = mergeImportedBooks(savedBooks, imported)
                    persistBooks(result.mergedBooks)
                    showMessage(formatLibraryImportSummary(result))
                }
            } catch (t: Throwable) {
                val msg = t.message ?: "Could not import library."
                lastErrorMessage = msg
                showMessage("Import error: $msg", isError = true)
            } finally {
                isBusy = false
            }
        }
    }

    fun openChapterInjector(targetBookId: String?) {
        val targetBook = targetBookId?.let { id -> savedBooks.firstOrNull { it.id == id } }
        injectorTitle = targetBook?.title.orEmpty()
        injectorAuthor = targetBook?.author.orEmpty()
        lastExportedChapters = emptyList()
        currentScreen = AppScreen.ChapterInjector(targetBookId)
    }

    fun navigateBackToLibrary() {
        if (currentScreen is AppScreen.ChapterInjector) {
            clearInjectorState()
        }
        currentScreen = AppScreen.Library
    }

    BackHandler(enabled = currentScreen !is AppScreen.Library) {
        navigateBackToLibrary()
    }

    val snackbarHost: @Composable () -> Unit = { SnackbarHost(hostState = snackbarHostState) }

    Crossfade(
        targetState = currentScreen,
        label = "screen_transition",
        modifier = Modifier.fillMaxSize()
    ) { screen ->
        when (screen) {
            is AppScreen.Library -> {
                LibraryScreen(
                    books = savedBooks,
                    defaultListeningSpeed = appSettings.defaultListeningSpeed,
                    matchCoverAccent = appSettings.matchCoverAccent,
                    isBusy = isBusy,
                    onOpenBook = { bookId -> currentScreen = AppScreen.Book(bookId) },
                    onOpenChapterInjector = { targetId -> openChapterInjector(targetId) },
                    onOpenSettings = {
                        refreshCacheLabel()
                        currentScreen = AppScreen.Settings
                    },
                    onAddFromAudiobookFile = {
                        pendingProbeBookId = null
                        metadataPickerLauncher.launch(arrayOf("audio/*"))
                    },
                    onAddManualBook = { title, author ->
                        val newId = UUID.randomUUID().toString()
                        isBusy = true
                        scope.launch {
                            try {
                                val coverPath = withContext(Dispatchers.IO) {
                                    fetchBookCoverFromOpenLibrary(context, newId, title, author)
                                }
                                val record = SavedBookRecord(
                                    id = newId,
                                    title = title,
                                    author = author,
                                    coverFilePath = coverPath,
                                    updatedAtMillis = System.currentTimeMillis()
                                )
                                persistBooks(listOf(record) + savedBooks)
                                currentScreen = AppScreen.Book(newId)
                                showMessage("Added book to Library.")
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                    onUpdateBookMetadata = { bookId, title, author ->
                        updateBook(bookId) { it.copy(title = title, author = author) }
                        showMessage("Updated book details.")
                    },
                    onRescanBookMetadata = { bookId ->
                        pendingProbeBookId = bookId
                        metadataPickerLauncher.launch(arrayOf("audio/*"))
                    },
                    onToggleBookRead = { bookId, isRead ->
                        // ux: keep order when marking read; bump to active when moving back to unread
                        updateBook(bookId, bumpTimestamp = !isRead) { it.copy(isRead = isRead) }
                        showMessage(if (isRead) "Marked as read." else "Moved back to Library.")
                    },
                    onDeleteBook = { bookId ->
                        val target = savedBooks.firstOrNull { it.id == bookId }
                        persistBooks(savedBooks.filterNot { it.id == bookId })
                        if (target?.coverFilePath?.isNotBlank() == true) {
                            scope.launch(Dispatchers.IO) { File(target.coverFilePath).delete() }
                        }
                        showMessage("Removed book from Library.")
                    },
                    snackbarHost = snackbarHost
                )
            }

            is AppScreen.Book -> {
                val book = savedBooks.firstOrNull { it.id == screen.bookId }
                if (book == null) {
                    currentScreen = AppScreen.Library
                } else {
                    BookScreen(
                        book = book,
                        defaultListeningSpeed = appSettings.defaultListeningSpeed,
                        matchCoverAccent = appSettings.matchCoverAccent,
                        isBusy = isBusy,
                        onBack = { navigateBackToLibrary() },
                        onGenerateSummary = { bookId ->
                            val target = savedBooks.firstOrNull { it.id == bookId } ?: return@BookScreen
                            if (appSettings.openRouterApiKey.isBlank()) {
                                showMessage("Add an OpenRouter API key in Settings first.")
                                return@BookScreen
                            }
                            isBusy = true
                            lastErrorMessage = ""
                            scope.launch {
                                try {
                                    val generated = executeWithRetry(
                                        maxRetries = appSettings.maxRetries
                                    ) {
                                        fetchOpenRouterChapterSummaries(
                                            apiKey = appSettings.openRouterApiKey.trim(),
                                            useFreeApisOnly = appSettings.useFreeApisOnly,
                                            promptStyle = appSettings.summaryPromptStyle,
                                            customPrompt = appSettings.customSummaryPrompt,
                                            title = target.title,
                                            author = target.author,
                                            timeoutSeconds = appSettings.timeoutSeconds
                                        )
                                    }
                                    updateBook(bookId) { it.copy(savedSummaryText = generated) }
                                    showMessage("Summary saved to Library.")
                                } catch (t: Throwable) {
                                    val msg = t.message ?: "Request failed."
                                    lastErrorMessage = msg
                                    showMessage("Summary error: $msg", isError = true)
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        onSummaryChanged = { bookId, summary ->
                            updateBook(bookId) { it.copy(savedSummaryText = summary) }
                        },
                        onBookmarkChanged = { bookId, chapter ->
                            updateBook(bookId) { it.copy(lastListenedChapter = chapter.coerceAtLeast(1)) }
                        },
                        onSpeedChanged = { bookId, newSpeed ->
                            val override = normalizeBookSpeedOverride(newSpeed, appSettings.defaultListeningSpeed)
                            updateBook(bookId) { it.copy(listeningSpeedOverride = override) }
                        },
                        onUpdateMetadata = { bookId, title, author ->
                            updateBook(bookId) { it.copy(title = title, author = author) }
                            showMessage("Updated book details.")
                        },
                        onRescanAudioMetadata = { bookId ->
                            pendingProbeBookId = bookId
                            metadataPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        onOpenChapterInjector = { bookId -> openChapterInjector(bookId) },
                        onToggleBookRead = { bookId, isRead ->
                            updateBook(bookId, bumpTimestamp = !isRead) { it.copy(isRead = isRead) }
                            showMessage(if (isRead) "Marked as read." else "Moved back to Library.")
                        },
                        onDeleteBook = { bookId ->
                            val target = savedBooks.firstOrNull { it.id == bookId }
                            persistBooks(savedBooks.filterNot { it.id == bookId })
                            if (target?.coverFilePath?.isNotBlank() == true) {
                                scope.launch(Dispatchers.IO) { File(target.coverFilePath).delete() }
                            }
                            currentScreen = AppScreen.Library
                            showMessage("Removed book from Library.")
                        },
                        snackbarHost = snackbarHost
                    )
                }
            }

            is AppScreen.ChapterInjector -> {
                ChapterInjectorScreen(
                    defaultNoiseDb = appSettings.defaultNoiseDb,
                    defaultSilenceSec = appSettings.defaultSilenceSec,
                    stagedFile = stagedInputFile,
                    fileName = injectorFileName,
                    sourceExtension = injectorExtension,
                    bookTitle = injectorTitle,
                    bookAuthor = injectorAuthor,
                    totalDurationSeconds = injectorTotalDuration,
                    lastExportedChapters = lastExportedChapters,
                    isExternalBusy = isBusy,
                    onBack = { navigateBackToLibrary() },
                    onPickAudiobookFile = { injectorPickerLauncher.launch(arrayOf("audio/*")) },
                    onExportReady = { builtFile, chapters, ext, title, origName ->
                        stagedOutputFile = builtFile
                        lastExportedChapters = chapters
                        val baseName = title.ifBlank { origName.substringBeforeLast('.') }
                            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
                            .trim()
                            .ifBlank { "Audiobook" }
                        saveExportLauncher.launch("${baseName}_Chapterized.$ext")
                    },
                    onSaveChaptersToLibrary = { chapters, duration ->
                        val targetId = screen.targetBookId
                        val exportRec = ExportRecord(
                            id = UUID.randomUUID().toString(),
                            exportedAtMillis = System.currentTimeMillis(),
                            fileLabel = "Chapterized.$injectorExtension",
                            chapterCount = chapters.size
                        )
                        if (targetId != null && savedBooks.any { it.id == targetId }) {
                            updateBook(targetId) { existing ->
                                existing.copy(
                                    chapters = chapters,
                                    totalDurationSeconds = duration ?: existing.totalDurationSeconds,
                                    exportHistory = listOf(exportRec) + existing.exportHistory
                                )
                            }
                            showMessage("Saved ${chapters.size} chapters to Library.")
                            clearInjectorState()
                            currentScreen = AppScreen.Book(targetId)
                        } else {
                            val newId = UUID.randomUUID().toString()
                            val cleanTitle = injectorTitle.trim().ifBlank { "Untitled Book" }
                            scope.launch {
                                val coverPath = withContext(Dispatchers.IO) {
                                    saveCoverBytesToDisk(context, newId, injectorCoverBytes)
                                        .ifBlank {
                                            fetchBookCoverFromOpenLibrary(context, newId, cleanTitle, injectorAuthor)
                                        }
                                }
                                val record = SavedBookRecord(
                                    id = newId,
                                    title = cleanTitle,
                                    author = injectorAuthor.trim(),
                                    sourceFileName = injectorFileName,
                                    sourceExtension = injectorExtension,
                                    coverFilePath = coverPath,
                                    totalDurationSeconds = duration,
                                    chapters = chapters,
                                    exportHistory = listOf(exportRec),
                                    updatedAtMillis = System.currentTimeMillis()
                                )
                                persistBooks(listOf(record) + savedBooks)
                                showMessage("Saved book and ${chapters.size} chapters to Library.")
                                clearInjectorState()
                                currentScreen = AppScreen.Book(newId)
                            }
                        }
                    },
                    onShowMessage = { msg -> showMessage(msg) },
                    onFfmpegLog = { log -> lastFfmpegLog = log },
                    onError = { err -> lastErrorMessage = err }
                )
            }

            is AppScreen.Settings -> {
                SettingsScreen(
                    settings = appSettings,
                    cacheSizeLabel = cacheSizeLabel,
                    hasDiagnostics = lastErrorMessage.isNotBlank() || lastFfmpegLog.isNotBlank(),
                    savedBookCount = savedBooks.size,
                    isBusy = isBusy,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    isCheckingUpdate = isCheckingUpdate,
                    isDownloadingUpdate = isDownloadingUpdate,
                    downloadProgress = downloadProgress,
                    availableUpdate = availableUpdate,
                    showUpdateSheet = showUpdateSheet,
                    onBack = { navigateBackToLibrary() },
                    onUpdateSettings = { transform ->
                        val updated = updateAndSavePreferences(context, appSettings, transform)
                        if (updated.betaUpdatesEnabled != appSettings.betaUpdatesEnabled) {
                            availableUpdate = null
                            showUpdateSheet = false
                        }
                        onSettingsUpdated(updated)
                    },
                    onExportLibrary = {
                        exportLibraryLauncher.launch(defaultLibraryBackupFileName())
                    },
                    onImportLibrary = {
                        // compat: some SAF providers mislabel .json files as octet-stream or text
                        importLibraryLauncher.launch(arrayOf("*/*"))
                    },
                    onClearCache = {
                        scope.launch {
                            withContext(Dispatchers.IO) { clearAppCacheFiles(context) }
                            stagedInputFile = null
                            stagedOutputFile = null
                            refreshCacheLabel()
                            showMessage("Cleared cached temporary files.")
                        }
                    },
                    onCopyDiagnostics = {
                        val report = formatDiagnosticReport(
                            status = if (lastErrorMessage.isNotBlank()) "Error" else "OK",
                            sourceExtension = injectorExtension,
                            chapterCount = lastExportedChapters.size,
                            ffmpegLog = lastFfmpegLog,
                            lastError = lastErrorMessage
                        )
                        copyTextToClipboard(context, "ABCD Diagnostics", report)
                        showMessage("Diagnostics copied to clipboard.")
                    },
                    onCheckForUpdates = {
                        isCheckingUpdate = true
                        lastErrorMessage = ""
                        scope.launch {
                            try {
                                when (
                                    val result = checkForAppUpdate(
                                        currentVersionName = BuildConfig.VERSION_NAME,
                                        currentVersionCode = BuildConfig.VERSION_CODE,
                                        includeBeta = appSettings.betaUpdatesEnabled
                                    )
                                ) {
                                    is UpdateCheckResult.UpdateAvailable -> {
                                        availableUpdate = result.update
                                        showUpdateSheet = true
                                    }
                                    is UpdateCheckResult.UpToDate -> {
                                        availableUpdate = null
                                        showMessage("You're on the latest version (v${result.currentVersionName}).")
                                    }
                                }
                            } catch (t: Throwable) {
                                val msg = t.message ?: "Could not check for updates."
                                lastErrorMessage = msg
                                showMessage("Update check error: $msg", isError = true)
                            } finally {
                                isCheckingUpdate = false
                            }
                        }
                    },
                    onOpenUpdateSheet = { showUpdateSheet = true },
                    onDismissUpdateSheet = { showUpdateSheet = false },
                    onDownloadAndInstallUpdate = { update ->
                        if (!canRequestPackageInstalls(context)) {
                            openUnknownAppSourcesSettings(context)
                            showMessage("Allow installs from this source, then tap Install again.")
                        } else {
                            isDownloadingUpdate = true
                            downloadProgress = 0f
                            lastErrorMessage = ""
                            scope.launch {
                                try {
                                    val apkFile = downloadUpdateApk(context, update) { progress ->
                                        downloadProgress = progress
                                    }
                                    showUpdateSheet = false
                                    refreshCacheLabel()
                                    launchApkInstaller(context, apkFile)
                                } catch (t: Throwable) {
                                    val msg = t.message ?: "Could not download update."
                                    lastErrorMessage = msg
                                    showMessage("Update download error: $msg", isError = true)
                                } finally {
                                    isDownloadingUpdate = false
                                }
                            }
                        }
                    },
                    snackbarHost = snackbarHost
                )
            }
        }
    }
}

private val baseOpenRouterHttpClient: OkHttpClient by lazy { OkHttpClient() }

suspend fun fetchOpenRouterChapterSummaries(
    apiKey: String,
    useFreeApisOnly: Boolean,
    promptStyle: SummaryPromptStyle,
    customPrompt: String,
    title: String,
    author: String,
    timeoutSeconds: Int
): String = withContext(Dispatchers.IO) {
    val prompts = buildOpenRouterSummaryPrompts(
        style = promptStyle,
        customPrompt = customPrompt,
        title = title,
        author = author
    )

    val payload = JSONObject().apply {
        put("model", resolveOpenRouterModel(useFreeApisOnly))
        put("temperature", OPENROUTER_SUMMARY_TEMPERATURE)
        put("messages", JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", prompts.systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", prompts.userPrompt)
            })
        })
    }

    val safeTimeout = timeoutSeconds.coerceIn(10, 120).toLong()
    val client = baseOpenRouterHttpClient.newBuilder()
        .connectTimeout(safeTimeout, TimeUnit.SECONDS)
        .readTimeout(safeTimeout, TimeUnit.SECONDS)
        .writeTimeout(safeTimeout, TimeUnit.SECONDS)
        .build()

    val requestBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    // guard: pass API key in Authorization header to keep it out of URLs and logs
    val request = Request.Builder()
        .url("https://openrouter.ai/api/v1/chat/completions")
        .addHeader("Authorization", "Bearer $apiKey")
        .addHeader("X-Title", "ABCD")
        .post(requestBody)
        .build()

    client.newCall(request).execute().use { response ->
        val bodyStr = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw RuntimeException("HTTP ${response.code}: $bodyStr")
        }
        val json = JSONObject(bodyStr)
        val choices = json.optJSONArray("choices") ?: return@withContext "No summary returned."
        val firstChoice = choices.optJSONObject(0) ?: return@withContext "No summary returned."
        val message = firstChoice.optJSONObject("message") ?: return@withContext "No summary returned."
        val rawContent = message.opt("content")
        val text = when (rawContent) {
            is String -> rawContent
            is JSONArray -> buildList {
                for (i in 0 until rawContent.length()) {
                    val partText = rawContent.optJSONObject(i)?.optString("text")
                    if (!partText.isNullOrBlank()) add(partText)
                }
            }.joinToString("\n")
            else -> ""
        }
        text.trim().ifBlank { "No summary returned." }
    }
}
