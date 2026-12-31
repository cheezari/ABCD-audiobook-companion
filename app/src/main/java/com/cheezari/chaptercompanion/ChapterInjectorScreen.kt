package com.cheezari.chaptercompanion

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToLong

private val CHAPTER_PRESET_OPTIONS = listOf(
    "Intro",
    "Foreword",
    "Prologue",
    "[Sequential Chapter]",
    "Interlude",
    "Epilogue",
    "Afterword",
    "Conclusion",
    "Credits",
    "[Custom Freetext]"
)

private val NOISE_PRESETS = listOf(-30, -25, -20, -15)
private val SILENCE_PRESETS = listOf(1, 2, 3, 5)
private const val PREVIEW_POLL_INTERVAL_MS = 200L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterInjectorScreen(
    defaultNoiseDb: Int,
    defaultSilenceSec: Int,
    stagedFile: File?,
    fileName: String,
    sourceExtension: String,
    bookTitle: String,
    bookAuthor: String,
    totalDurationSeconds: Double?,
    initialChapters: List<FinalChapter>,
    isStagingFile: Boolean,
    lastExportedChapters: List<FinalChapter>,
    hasOpenRouterApiKey: Boolean,
    expectedChapterCount: ExpectedChapterCountResult?,
    isLookingUpChapterCount: Boolean,
    isExternalBusy: Boolean,
    pendingAttachExport: PendingAttachExport?,
    onBack: () -> Unit,
    onPickAudiobookFile: () -> Unit,
    onUpdateMetadata: (String, String) -> Unit,
    onLookupExpectedChapterCount: () -> Unit,
    onPauseLibraryPlayback: () -> Unit,
    onExportReady: (File, List<FinalChapter>, String, String, String) -> Unit,
    onSaveChaptersToLibrary: (List<FinalChapter>, Double?) -> Unit,
    onConfirmAttachExport: () -> Unit,
    onDismissAttachExport: () -> Unit,
    onShowMessage: (String) -> Unit,
    onFfmpegLog: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // guard: seed existing chapters once per stagedFile so process restore still populates while Room emissions never reset edits
    var hasSeededChapters by remember(stagedFile) { mutableStateOf(stagedFile != null && initialChapters.isNotEmpty()) }
    val initialReviewState = remember(stagedFile, hasSeededChapters) {
        if (stagedFile != null && initialChapters.isNotEmpty()) {
            fromExistingChapters(initialChapters)
        } else {
            ChapterFlagReviewState(emptyList(), 0)
        }
    }
    LaunchedEffect(stagedFile, initialChapters.isNotEmpty()) {
        if (stagedFile != null && !hasSeededChapters && initialChapters.isNotEmpty()) {
            hasSeededChapters = true
        }
    }
    ChapterInjectorScreenContent(
        defaultNoiseDb = defaultNoiseDb,
        defaultSilenceSec = defaultSilenceSec,
        stagedFile = stagedFile,
        fileName = fileName,
        sourceExtension = sourceExtension,
        bookTitle = bookTitle,
        bookAuthor = bookAuthor,
        totalDurationSeconds = totalDurationSeconds,
        initialReviewState = initialReviewState,
        isStagingFile = isStagingFile,
        lastExportedChapters = lastExportedChapters,
        hasOpenRouterApiKey = hasOpenRouterApiKey,
        expectedChapterCount = expectedChapterCount,
        isLookingUpChapterCount = isLookingUpChapterCount,
        isExternalBusy = isExternalBusy,
        pendingAttachExport = pendingAttachExport,
        onBack = onBack,
        onPickAudiobookFile = onPickAudiobookFile,
        onUpdateMetadata = onUpdateMetadata,
        onLookupExpectedChapterCount = onLookupExpectedChapterCount,
        onPauseLibraryPlayback = onPauseLibraryPlayback,
        onExportReady = onExportReady,
        onSaveChaptersToLibrary = onSaveChaptersToLibrary,
        onConfirmAttachExport = onConfirmAttachExport,
        onDismissAttachExport = onDismissAttachExport,
        onShowMessage = onShowMessage,
        onFfmpegLog = onFfmpegLog,
        onError = onError,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChapterInjectorScreenContent(
    defaultNoiseDb: Int,
    defaultSilenceSec: Int,
    stagedFile: File?,
    fileName: String,
    sourceExtension: String,
    bookTitle: String,
    bookAuthor: String,
    totalDurationSeconds: Double?,
    initialReviewState: ChapterFlagReviewState,
    isStagingFile: Boolean,
    lastExportedChapters: List<FinalChapter>,
    hasOpenRouterApiKey: Boolean,
    expectedChapterCount: ExpectedChapterCountResult?,
    isLookingUpChapterCount: Boolean,
    isExternalBusy: Boolean,
    pendingAttachExport: PendingAttachExport?,
    onBack: () -> Unit,
    onPickAudiobookFile: () -> Unit,
    onUpdateMetadata: (String, String) -> Unit,
    onLookupExpectedChapterCount: () -> Unit,
    onPauseLibraryPlayback: () -> Unit,
    onExportReady: (File, List<FinalChapter>, String, String, String) -> Unit,
    onSaveChaptersToLibrary: (List<FinalChapter>, Double?) -> Unit,
    onConfirmAttachExport: () -> Unit,
    onDismissAttachExport: () -> Unit,
    onShowMessage: (String) -> Unit,
    onFfmpegLog: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val pauseIdGen = remember(stagedFile) {
        AtomicLong(maxOf(20_000L, (initialReviewState.flags.maxOfOrNull { it.id } ?: 0L) + 1L))
    }

    var noiseDb by remember(defaultNoiseDb) { mutableIntStateOf(defaultNoiseDb) }
    var silenceSec by remember(defaultSilenceSec) { mutableIntStateOf(defaultSilenceSec) }
    var reviewState by remember(stagedFile) { mutableStateOf(initialReviewState) }
    var pauseMetaById by remember(stagedFile) {
        mutableStateOf(
            initialReviewState.flags.associate { flag ->
                flag.id to SilencePause(
                    id = flag.id,
                    startSeconds = flag.startSeconds,
                    silenceDurationSeconds = null,
                    isSelected = flag.status != FlagReviewStatus.REJECTED,
                    presetOption = "[Custom Freetext]",
                    customTitle = flag.title
                )
            }
        )
    }
    var hasAppliedInitialFlags by remember(stagedFile) { mutableStateOf(initialReviewState.flags.isNotEmpty()) }
    LaunchedEffect(stagedFile, initialReviewState) {
        if (stagedFile != null && !hasAppliedInitialFlags && initialReviewState.flags.isNotEmpty()) {
            reviewState = initialReviewState
            pauseMetaById = initialReviewState.flags.associate { flag ->
                flag.id to SilencePause(
                    id = flag.id,
                    startSeconds = flag.startSeconds,
                    silenceDurationSeconds = null,
                    isSelected = flag.status != FlagReviewStatus.REJECTED,
                    presetOption = "[Custom Freetext]",
                    customTitle = flag.title
                )
            }
            hasAppliedInitialFlags = true
        }
    }
    var showListView by remember(stagedFile) { mutableStateOf(false) }

    var showOptionsSheet by remember { mutableStateOf(false) }
    var showAddBreakSheet by remember { mutableStateOf(false) }
    var manualBreakInput by remember { mutableStateOf("") }
    var editingPause by remember { mutableStateOf<SilencePause?>(null) }

    var isWorking by remember { mutableStateOf(false) }
    var progressValue by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    val busy = isWorking || isExternalBusy

    val previewPlayer = remember(stagedFile) {
        val file = stagedFile?.takeIf { it.isFile }
        if (file == null) {
            null
        } else {
            buildPreviewPlayer(context, file)
        }
    }
    var isPreviewPlaying by remember(previewPlayer) { mutableStateOf(false) }
    var previewPositionMs by remember(previewPlayer) { mutableLongStateOf(0L) }
    var previewDurationMs by remember(previewPlayer) { mutableLongStateOf(0L) }
    var previewSpeed by remember(stagedFile) { mutableFloatStateOf(1.0f) }

    LaunchedEffect(previewPlayer, previewSpeed) {
        previewPlayer?.setPlaybackSpeed(previewSpeed)
    }

    // product: release screen-scoped preview ExoPlayer on exit or file swap so staged audio never leaks
    DisposableEffect(stagedFile, previewPlayer) {
        val player = previewPlayer
        val listener = if (player != null) {
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    isPreviewPlaying = isPlaying
                    previewPositionMs = player.currentPosition.coerceAtLeast(0L)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    val dur = player.duration
                    if (dur != C.TIME_UNSET && dur > 0L) {
                        previewDurationMs = dur
                    }
                    previewPositionMs = player.currentPosition.coerceAtLeast(0L)
                }
            }.also { player.addListener(it) }
        } else {
            null
        }
        onDispose {
            if (player != null) {
                if (listener != null) player.removeListener(listener)
                player.release()
            }
        }
    }

    DisposableEffect(lifecycleOwner, previewPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                previewPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(previewPlayer, isPreviewPlaying) {
        val player = previewPlayer ?: return@LaunchedEffect
        while (isPreviewPlaying) {
            previewPositionMs = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration
            if (dur != C.TIME_UNSET && dur > 0L) {
                previewDurationMs = dur
            }
            delay(PREVIEW_POLL_INTERVAL_MS)
        }
    }

    val pauses = remember(reviewState, pauseMetaById) {
        reviewState.flags.sortedBy { it.startSeconds }.map { flag ->
            val meta = pauseMetaById[flag.id]
            val isSelected = flag.status != FlagReviewStatus.REJECTED
            if (meta != null) {
                meta.copy(
                    startSeconds = flag.startSeconds,
                    isSelected = isSelected
                )
            } else {
                SilencePause(
                    id = flag.id,
                    startSeconds = flag.startSeconds,
                    silenceDurationSeconds = null,
                    isSelected = isSelected,
                    presetOption = "[Custom Freetext]",
                    customTitle = flag.title
                )
            }
        }
    }

    val effectiveDurationMs = previewDurationMs.takeIf { it > 0L }
        ?: totalDurationSeconds?.takeIf { it.isFinite() && it > 0.0 }?.let { (it * 1_000.0).roundToLong() }
        ?: 0L
    val effectiveDurationSeconds = effectiveDurationMs.takeIf { it > 0L }?.let { it / 1_000.0 }
        ?: totalDurationSeconds

    val previewChapters = remember(pauses, effectiveDurationSeconds) {
        computeFinalChaptersWithDurations(pauses, effectiveDurationSeconds)
    }
    val selectedPauseLabels = remember(pauses) {
        val sortedSelected = pauses.filter { it.isSelected }.sortedBy { it.startSeconds }
        val computed = computeFinalChapters(sortedSelected)
        sortedSelected.zip(computed).associate { (pause, ch) -> pause.id to ch.title }
    }

    val activeFlag = reviewState.flags.getOrNull(reviewState.activeIndex)

    fun seekPreviewToMs(positionMs: Long) {
        val clamped = if (effectiveDurationMs > 0L) {
            positionMs.coerceIn(0L, effectiveDurationMs)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        previewPositionMs = clamped
        previewPlayer?.seekTo(clamped)
    }

    fun seekToFlagPreRoll(flag: ChapterFlagItem) {
        seekPreviewToMs(computePreRollPositionMs(flag.startSeconds))
    }

    fun togglePreviewPlayPause() {
        val player = previewPlayer ?: return
        if (player.isPlaying || player.playWhenReady) {
            player.pause()
        } else {
            onPauseLibraryPlayback()
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
                previewPositionMs = 0L
            }
            player.play()
        }
    }

    fun selectFlagAt(index: Int) {
        if (index !in reviewState.flags.indices) return
        reviewState = reviewState.copy(activeIndex = index)
        seekToFlagPreRoll(reviewState.flags[index])
    }

    fun applyReviewDecision(approved: Boolean) {
        val previous = reviewState
        val next = if (approved) approveActiveFlag(previous) else rejectActiveFlag(previous)
        reviewState = next
        if (next.activeIndex != previous.activeIndex) {
            next.flags.getOrNull(next.activeIndex)?.let { seekToFlagPreRoll(it) }
        }
    }

    fun nudgeCurrentFlag(deltaSeconds: Double) {
        val next = nudgeActiveFlag(reviewState, deltaSeconds, effectiveDurationSeconds)
        reviewState = next
        next.flags.getOrNull(next.activeIndex)?.let { seekToFlagPreRoll(it) }
    }

    fun addBreakAtCurrentPosition() {
        val newId = pauseIdGen.getAndIncrement()
        val livePosMs = previewPlayer?.currentPosition?.coerceAtLeast(0L) ?: previewPositionMs.coerceAtLeast(0L)
        val seconds = livePosMs / 1_000.0
        val nextNum = reviewState.flags.count { it.status != FlagReviewStatus.REJECTED } + 1
        reviewState = addFlagAt(
            state = reviewState,
            id = newId,
            seconds = seconds,
            title = "Chapter $nextNum"
        )
        onShowMessage("Added break at ${formatHms(seconds)}.")
    }

    fun runDetection() {
        val input = stagedFile
        if (input == null || !input.exists()) {
            onShowMessage("Select an audiobook file first.")
            return
        }
        previewPlayer?.pause()
        isWorking = true
        progressValue = 0.25f
        progressLabel = "Scanning silences ($noiseDb dB, ${silenceSec}s)..."
        onError("")
        scope.launch {
            try {
                progressValue = 0.6f
                val (pairs, log) = runSilenceDetection(input, noiseDb, silenceSec)
                onFfmpegLog(log)
                val hasExistingOrManual = reviewState.flags.any { it.source != FlagSource.DETECTED }
                val detectedPauses = pairs.mapIndexed { idx, (ts, dur) ->
                    val preset = when {
                        hasExistingOrManual -> "[Sequential Chapter]"
                        idx == 0 -> "Intro"
                        idx == pairs.lastIndex && pairs.size > 1 -> "Credits"
                        else -> "[Sequential Chapter]"
                    }
                    SilencePause(
                        id = pauseIdGen.getAndIncrement(),
                        startSeconds = ts,
                        silenceDurationSeconds = dur,
                        isSelected = true,
                        presetOption = preset
                    )
                }
                val merged = mergeDetectedSilenceFlags(
                    existingState = reviewState,
                    detectedPauses = detectedPauses
                )
                val detectedById = detectedPauses.associateBy { it.id }
                val keptMeta = pauseMetaById.filterKeys { id ->
                    reviewState.flags.any { it.id == id && it.source != FlagSource.DETECTED }
                }
                val survivingDetectedMeta = merged.flags
                    .filter { it.source == FlagSource.DETECTED }
                    .mapNotNull { flag -> detectedById[flag.id]?.let { flag.id to it } }
                    .toMap()
                pauseMetaById = keptMeta + survivingDetectedMeta
                reviewState = merged
                reviewState.flags.getOrNull(reviewState.activeIndex)?.let { seekToFlagPreRoll(it) }
                val addedCount = survivingDetectedMeta.size
                val message = when {
                    hasExistingOrManual && addedCount > 0 ->
                        "Added $addedCount silence suggestions beside existing chapters."
                    hasExistingOrManual ->
                        "No new silence pauses found outside existing chapters."
                    else ->
                        "Found $addedCount pauses. Review flags below."
                }
                onShowMessage(message)
            } catch (t: Throwable) {
                val msg = t.message ?: "Detection failed"
                onError(msg)
                onShowMessage("Detection error: $msg")
            } finally {
                progressValue = 0f
                progressLabel = ""
                isWorking = false
            }
        }
    }

    fun runExport() {
        val input = stagedFile
        if (input == null || !input.exists() || previewChapters.isEmpty()) {
            onShowMessage("Select at least one chapter marker before exporting.")
            return
        }
        previewPlayer?.pause()
        isWorking = true
        progressValue = 0.35f
        progressLabel = "Injecting chapters without re-encoding..."
        onError("")
        scope.launch {
            try {
                val (built, log) = injectChaptersWithoutReencodeInCache(
                    context = context,
                    inputFile = input,
                    extension = sourceExtension,
                    bookTitle = bookTitle.trim(),
                    bookAuthor = bookAuthor.trim(),
                    chapters = previewChapters,
                    totalDurationSeconds = effectiveDurationSeconds
                )
                onFfmpegLog(log)
                onExportReady(
                    built,
                    previewChapters,
                    sourceExtension,
                    bookTitle.trim(),
                    fileName
                )
            } catch (t: Throwable) {
                val msg = t.message ?: "Export failed"
                onError(msg)
                onShowMessage("Export error: $msg")
            } finally {
                progressValue = 0f
                progressLabel = ""
                isWorking = false
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Chapter Injector",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                navigationIcon = {
                    BouncyIconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (stagedFile != null && previewChapters.isNotEmpty()) {
                Surface(
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        BouncyPrimaryButton(
                            text = "Export Chapters (.${sourceExtension.uppercase(Locale.US)})",
                            icon = Icons.Rounded.FileUpload,
                            enabled = !busy,
                            onClick = { runExport() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "file_card") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Temporary Staging",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = "Audio stays in cache only while this screen is open. It deletes on exit and app close.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        BouncyTonalButton(
                            text = if (stagedFile == null) "Select Audiobook File" else "Swap Audiobook File",
                            icon = Icons.Rounded.FolderOpen,
                            enabled = !busy,
                            onClick = onPickAudiobookFile,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (stagedFile != null) {
                            val durLabel = effectiveDurationSeconds?.takeIf { it > 0.0 }?.let {
                                " • ${formatCompactDuration(it)}"
                            }.orEmpty()
                            Text(
                                text = "$fileName$durLabel",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            OutlinedTextField(
                                value = bookTitle,
                                onValueChange = { onUpdateMetadata(it, bookAuthor) },
                                label = { Text("Book Title") },
                                singleLine = true,
                                enabled = !busy,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = bookAuthor,
                                onValueChange = { onUpdateMetadata(bookTitle, it) },
                                label = { Text("Author") },
                                singleLine = true,
                                enabled = !busy,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (hasOpenRouterApiKey) {
                                val aiEstimateInteraction = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = onLookupExpectedChapterCount,
                                    enabled = !busy && !isLookingUpChapterCount && bookTitle.isNotBlank(),
                                    interactionSource = aiEstimateInteraction,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .bouncyPress(interactionSource = aiEstimateInteraction)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = when {
                                            isLookingUpChapterCount -> "Checking chapters..."
                                            expectedChapterCount != null -> "Recheck expected chapters"
                                            else -> "Estimate chapter count (AI)"
                                        },
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }

                            if (expectedChapterCount != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        val noteSuffix = if (expectedChapterCount.note.isNotBlank()) {
                                            " • ${expectedChapterCount.note}"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "Expected: ~${expectedChapterCount.chapterCount} chapters$noteSuffix",
                                            style = MaterialTheme.typography.labelLarge.tabular()
                                        )
                                        if (reviewState.flags.isNotEmpty()) {
                                            Text(
                                                text = formatChapterCountComparison(
                                                    selectedCount = previewChapters.size,
                                                    expectedCount = expectedChapterCount.chapterCount
                                                ),
                                                style = MaterialTheme.typography.bodySmall.tabular()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (lastExportedChapters.isNotEmpty()) {
                item(key = "save_to_library") {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Export complete (${lastExportedChapters.size} chapters)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Save chapter durations to Library without audio?",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    onSaveChaptersToLibrary(lastExportedChapters, effectiveDurationSeconds)
                                }
                            ) {
                                Text("Save")
                            }
                        }
                    }
                }
            }

            if (stagedFile == null && isStagingFile) {
                item(key = "staging_progress") {
                    ExpressiveWaveProgress(
                        progress = 0.4f,
                        statusText = "Staging active audiobook..."
                    )
                }
            }

            if (stagedFile != null) {
                item(key = "detect_actions") {
                    SplitActionButton(
                        primaryText = if (isWorking) "Working..." else "Detect Chapters",
                        primaryIcon = Icons.Rounded.GraphicEq,
                        onPrimaryClick = { runDetection() },
                        onSecondaryClick = { showOptionsSheet = true },
                        enabled = !busy
                    )
                }
            }

            if (isWorking || progressLabel.isNotBlank()) {
                item(key = "progress") {
                    ExpressiveWaveProgress(
                        progress = if (progressValue > 0f) progressValue else 0.5f,
                        statusText = progressLabel.ifBlank { "Processing audio..." }
                    )
                }
            }

            if (stagedFile != null) {
                item(key = "audio_preview") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Audio Preview",
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    val totalText = effectiveDurationMs.takeIf { it > 0L }?.let {
                                        " / ${formatHms(it / 1_000.0)}"
                                    }.orEmpty()
                                    Text(
                                        text = "${formatHms(previewPositionMs / 1_000.0)}$totalText",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { previewSpeed = nextInjectorPreviewSpeed(previewSpeed) },
                                    enabled = previewPlayer != null && !busy,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .bouncyPress()
                                ) {
                                    Text(
                                        text = formatSpeedLabel(previewSpeed),
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                        maxLines = 1
                                    )
                                }
                                val previewPlayInteraction = remember { MutableInteractionSource() }
                                FilledTonalIconButton(
                                    onClick = { togglePreviewPlayPause() },
                                    enabled = previewPlayer != null && !busy,
                                    interactionSource = previewPlayInteraction,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .bouncyPress(interactionSource = previewPlayInteraction, pressedScale = 0.88f)
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPreviewPlaying) "Pause preview" else "Play preview"
                                    )
                                }
                            }

                            FlagProgressBar(
                                positionMs = previewPositionMs,
                                durationMs = effectiveDurationMs,
                                flags = reviewState.flags,
                                activeIndex = reviewState.activeIndex,
                                enabled = previewPlayer != null && !busy && effectiveDurationMs > 0L,
                                onSeekTo = { seekPreviewToMs(it) },
                                onSelectFlag = { selectFlagAt(it) }
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val addBreakInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { addBreakAtCurrentPosition() },
                                    enabled = !busy,
                                    interactionSource = addBreakInteraction,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .bouncyPress(interactionSource = addBreakInteraction)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Add break here",
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                                FilterChip(
                                    selected = showListView,
                                    onClick = { showListView = !showListView },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = { Text("List view") }
                                )
                            }
                        }
                    }
                }
            }

            if (activeFlag != null) {
                item(key = "active_flag_review") {
                    val activeLabel = selectedPauseLabels[activeFlag.id] ?: activeFlag.title
                    val (statusLabel, statusIcon, statusContainer, statusContent) = when (activeFlag.status) {
                        FlagReviewStatus.APPROVED -> Quad(
                            "Approved",
                            Icons.Rounded.CheckCircle,
                            MaterialTheme.colorScheme.tertiaryContainer,
                            MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        FlagReviewStatus.REJECTED -> Quad(
                            "Rejected",
                            Icons.Rounded.Cancel,
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlagReviewStatus.UNREVIEWED -> Quad(
                            "Unreviewed",
                            Icons.Rounded.Schedule,
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Flag ${reviewState.activeIndex + 1} of ${reviewState.flags.size}",
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    modifier = Modifier.semantics { heading() }
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val (sourceLabel, sourceIcon, sourceContainer, sourceContent) = when (activeFlag.source) {
                                        FlagSource.EXISTING -> Quad(
                                            "Existing",
                                            Icons.Rounded.Bookmark,
                                            MaterialTheme.colorScheme.tertiaryContainer,
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                        FlagSource.DETECTED -> Quad(
                                            "Suggested",
                                            Icons.Rounded.GraphicEq,
                                            MaterialTheme.colorScheme.secondaryContainer,
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        FlagSource.MANUAL -> Quad(
                                            "Manual",
                                            Icons.Rounded.BookmarkAdd,
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = sourceContainer,
                                        contentColor = sourceContent
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = sourceIcon,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = sourceLabel,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = statusContainer,
                                        contentColor = statusContent
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = statusIcon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = statusLabel,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = activeLabel,
                                    style = MaterialTheme.typography.titleLarge.bookText(),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                BouncyIconButton(
                                    onClick = {
                                        editingPause = pauses.firstOrNull { it.id == activeFlag.id }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit active flag"
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val prevFlagInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { selectFlagAt(reviewState.activeIndex - 1) },
                                    enabled = !busy && reviewState.activeIndex > 0,
                                    interactionSource = prevFlagInteraction,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .bouncyPress(interactionSource = prevFlagInteraction)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Prev Flag", modifier = Modifier.padding(start = 4.dp))
                                }
                                val nextFlagInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { selectFlagAt(reviewState.activeIndex + 1) },
                                    enabled = !busy && reviewState.activeIndex < reviewState.flags.lastIndex,
                                    interactionSource = nextFlagInteraction,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .bouncyPress(interactionSource = nextFlagInteraction)
                                ) {
                                    Text("Next Flag", modifier = Modifier.padding(end = 4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val minusInteraction = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = { nudgeCurrentFlag(-1.0) },
                                    enabled = !busy,
                                    interactionSource = minusInteraction,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .bouncyPress(interactionSource = minusInteraction)
                                ) {
                                    Text("-1s", style = MaterialTheme.typography.labelLarge.tabular())
                                }
                                Text(
                                    text = formatHms(activeFlag.startSeconds),
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                                val plusInteraction = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = { nudgeCurrentFlag(1.0) },
                                    enabled = !busy,
                                    interactionSource = plusInteraction,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .bouncyPress(interactionSource = plusInteraction)
                                ) {
                                    Text("+1s", style = MaterialTheme.typography.labelLarge.tabular())
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val rejectInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { applyReviewDecision(approved = false) },
                                    enabled = !busy,
                                    interactionSource = rejectInteraction,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .bouncyPress(interactionSource = rejectInteraction)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Reject", modifier = Modifier.padding(start = 6.dp))
                                }
                                BouncyPrimaryButton(
                                    text = "Approve",
                                    icon = Icons.Rounded.Check,
                                    enabled = !busy,
                                    onClick = { applyReviewDecision(approved = true) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (stagedFile != null && showListView) {
                item(key = "markers_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Markers (${pauses.count { it.isSelected }} active)",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            modifier = Modifier.semantics { heading() }
                        )
                        Surface(
                            onClick = { showAddBreakSheet = true },
                            enabled = !busy,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Add Break",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                if (pauses.isNotEmpty()) {
                    item(key = "marker_list") {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            pauses.forEachIndexed { index, pause ->
                                val flag = reviewState.flags.firstOrNull { it.id == pause.id }
                                val shape = segmentedShape(index = index, count = pauses.size)
                                val computedTitle = selectedPauseLabels[pause.id] ?: "Skipped"
                                val durationTag = when (flag?.source) {
                                    FlagSource.EXISTING -> "Existing"
                                    FlagSource.MANUAL -> "Manual"
                                    FlagSource.DETECTED, null -> pause.silenceDurationSeconds?.let {
                                        String.format(Locale.US, "Suggested (%.1fs)", it)
                                    } ?: "Manual"
                                }
                                val statusTag = when (flag?.status) {
                                    FlagReviewStatus.APPROVED -> "Approved"
                                    FlagReviewStatus.REJECTED -> "Rejected"
                                    else -> "Unreviewed"
                                }
                                val isActive = activeFlag?.id == pause.id

                                Surface(
                                    shape = shape,
                                    color = when {
                                        isActive -> MaterialTheme.colorScheme.secondaryContainer
                                        pause.isSelected -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .clickable(enabled = !busy) {
                                            val flagIndex = reviewState.flags.indexOfFirst { it.id == pause.id }
                                            if (flagIndex >= 0) selectFlagAt(flagIndex)
                                            editingPause = pause
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(
                                            start = 6.dp,
                                            end = 14.dp,
                                            top = 8.dp,
                                            bottom = 8.dp
                                        )
                                    ) {
                                        Checkbox(
                                            checked = pause.isSelected,
                                            enabled = !busy,
                                            onCheckedChange = { checked ->
                                                val nextStatus = if (checked) {
                                                    FlagReviewStatus.APPROVED
                                                } else {
                                                    FlagReviewStatus.REJECTED
                                                }
                                                reviewState = reviewState.copy(
                                                    flags = reviewState.flags.map { item ->
                                                        if (item.id == pause.id) item.copy(status = nextStatus) else item
                                                    }
                                                )
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = computedTitle,
                                                style = if (pause.isSelected) {
                                                    MaterialTheme.typography.titleMedium.bookText()
                                                } else {
                                                    MaterialTheme.typography.titleMedium
                                                },
                                                color = if (pause.isSelected) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${formatHms(pause.startSeconds)} • $durationTag • $statusTag",
                                                style = MaterialTheme.typography.bodySmall.tabular(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingAttachExport != null) {
        AlertDialog(
            onDismissRequest = onDismissAttachExport,
            title = { Text("Attach exported file to book?") },
            text = {
                Text(
                    "Links the new file and reloads chapters while keeping your position, summaries, unlocked chapters, listening history, and Hardcover link."
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmAttachExport) {
                    Text("Attach")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAttachExport) {
                    Text("Not now")
                }
            }
        )
    }

    if (showOptionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Detection Options", style = MaterialTheme.typography.headlineSmall)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Noise Threshold: $noiseDb dB",
                        style = MaterialTheme.typography.titleSmall.tabular()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { noiseDb = (noiseDb - 1).coerceIn(-80, 0) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Lower threshold")
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            NOISE_PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = noiseDb == preset,
                                    onClick = { noiseDb = preset },
                                    label = { Text("$preset", style = MaterialTheme.typography.labelMedium.tabular()) }
                                )
                            }
                        }
                        FilledTonalIconButton(
                            onClick = { noiseDb = (noiseDb + 1).coerceIn(-80, 0) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Raise threshold")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Minimum Silence: ${silenceSec}s",
                        style = MaterialTheme.typography.titleSmall.tabular()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { silenceSec = (silenceSec - 1).coerceIn(1, 60) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease silence")
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            SILENCE_PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = silenceSec == preset,
                                    onClick = { silenceSec = preset },
                                    label = { Text("${preset}s", style = MaterialTheme.typography.labelMedium.tabular()) }
                                )
                            }
                        }
                        FilledTonalIconButton(
                            onClick = { silenceSec = (silenceSec + 1).coerceIn(1, 60) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase silence")
                        }
                    }
                }

                BouncyPrimaryButton(
                    text = "Done",
                    onClick = { showOptionsSheet = false },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showAddBreakSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddBreakSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Add Manual Break", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = manualBreakInput,
                    onValueChange = { manualBreakInput = it },
                    label = { Text("Timestamp (hh:mm:ss, mm:ss, or seconds)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                BouncyPrimaryButton(
                    text = "Add Marker",
                    onClick = {
                        val parsed = parseTimestampInput(manualBreakInput)
                        if (parsed != null) {
                            val newId = pauseIdGen.getAndIncrement()
                            val newPause = SilencePause(
                                id = newId,
                                startSeconds = parsed,
                                silenceDurationSeconds = null,
                                isSelected = true,
                                presetOption = "[Sequential Chapter]"
                            )
                            val nextNum = reviewState.flags.count { it.status != FlagReviewStatus.REJECTED } + 1
                            pauseMetaById = pauseMetaById + (newId to newPause)
                            reviewState = addFlagAt(
                                state = reviewState,
                                id = newId,
                                seconds = parsed,
                                title = "Chapter $nextNum"
                            )
                            manualBreakInput = ""
                            showAddBreakSheet = false
                            onShowMessage("Added marker at ${formatHms(parsed)}.")
                        } else {
                            onShowMessage("Enter a valid time like 01:12:30 or 4350.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    editingPause?.let { target ->
        var current by remember(target.id) { mutableStateOf(target) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingPause = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Edit Marker", style = MaterialTheme.typography.headlineSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            current = current.copy(startSeconds = (current.startSeconds - 1.0).coerceAtLeast(0.0))
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Nudge minus 1 second")
                    }
                    Text(
                        text = formatHms(current.startSeconds),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = {
                            val maxSec = effectiveDurationSeconds?.takeIf { it.isFinite() && it > 0.0 }
                            val next = current.startSeconds + 1.0
                            current = current.copy(
                                startSeconds = if (maxSec != null) next.coerceAtMost(maxSec) else next
                            )
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nudge plus 1 second")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    CHAPTER_PRESET_OPTIONS.chunked(2).forEach { pair ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            pair.forEach { option ->
                                FilterChip(
                                    selected = current.presetOption == option,
                                    onClick = { current = current.copy(presetOption = option) },
                                    label = {
                                        Text(
                                            text = option.removePrefix("[").removeSuffix("]"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (current.presetOption == "[Custom Freetext]") {
                    OutlinedTextField(
                        value = current.customTitle,
                        onValueChange = { current = current.copy(customTitle = it) },
                        label = { Text("Custom Title") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                BouncyPrimaryButton(
                    text = "Save Marker",
                    onClick = {
                        pauseMetaById = pauseMetaById + (current.id to current)
                        val updatedFlags = reviewState.flags.map { flag ->
                            if (flag.id == current.id) {
                                val nextTitle = when (current.presetOption) {
                                    "[Custom Freetext]" -> current.customTitle.trim().ifBlank { flag.title }
                                    "[Sequential Chapter]" -> flag.title
                                    else -> current.presetOption
                                }
                                flag.copy(startSeconds = current.startSeconds, title = nextTitle)
                            } else {
                                flag
                            }
                        }.sortedBy { it.startSeconds }
                        val nextActive = updatedFlags.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
                        reviewState = ChapterFlagReviewState(flags = updatedFlags, activeIndex = nextActive)
                        updatedFlags.getOrNull(nextActive)?.let { seekToFlagPreRoll(it) }
                        editingPause = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun FlagProgressBar(
    positionMs: Long,
    durationMs: Long,
    flags: List<ChapterFlagItem>,
    activeIndex: Int,
    enabled: Boolean,
    onSeekTo: (Long) -> Unit,
    onSelectFlag: (Int) -> Unit
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableFloatStateOf(0f) }
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val displayPos = if (isScrubbing) scrubMs else positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L)).toFloat()

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val rejectedColor = MaterialTheme.colorScheme.outlineVariant
    val hasExisting = flags.any { it.source == FlagSource.EXISTING }
    val hasDetected = flags.any { it.source == FlagSource.DETECTED }
    val hasManual = flags.any { it.source == FlagSource.MANUAL }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (flags.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                if (hasExisting) {
                    FlagLegendItem(
                        label = "Existing",
                        source = FlagSource.EXISTING,
                        color = tertiaryColor
                    )
                }
                if (hasDetected) {
                    FlagLegendItem(
                        label = "Suggested",
                        source = FlagSource.DETECTED,
                        color = secondaryColor
                    )
                }
                if (hasManual) {
                    FlagLegendItem(
                        label = "Manual",
                        source = FlagSource.MANUAL,
                        color = primaryColor
                    )
                }
            }
        }
        if (flags.isNotEmpty() && durationMs > 0L) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 10.dp)
                    .pointerInput(flags, durationMs, enabled) {
                        if (!enabled) return@pointerInput
                        detectTapGestures { offset ->
                            if (size.width <= 0) return@detectTapGestures
                            val tapThresholdPx = 24.dp.toPx()
                            val hitIndex = flags.indices.minByOrNull { idx ->
                                val fraction = (flags[idx].startSeconds * 1_000.0 / durationMs).toFloat().coerceIn(0f, 1f)
                                abs(offset.x - fraction * size.width)
                            }
                            if (hitIndex != null) {
                                val fraction = (flags[hitIndex].startSeconds * 1_000.0 / durationMs).toFloat().coerceIn(0f, 1f)
                                if (abs(offset.x - fraction * size.width) <= tapThresholdPx) {
                                    onSelectFlag(hitIndex)
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baselineY = size.height
                    flags.forEachIndexed { idx, flag ->
                        val fraction = (flag.startSeconds * 1_000.0 / durationMs).toFloat().coerceIn(0f, 1f)
                        val x = fraction * size.width
                        val isActive = idx == activeIndex
                        val isRejected = flag.status == FlagReviewStatus.REJECTED
                        val markerColor = when {
                            isRejected -> rejectedColor
                            flag.source == FlagSource.EXISTING -> tertiaryColor
                            flag.source == FlagSource.MANUAL -> primaryColor
                            flag.status == FlagReviewStatus.APPROVED -> primaryColor
                            else -> secondaryColor
                        }
                        val barWidth = if (isActive) 3.dp.toPx() else 2.dp.toPx()
                        val barHeight = when {
                            isActive -> 22.dp.toPx()
                            isRejected -> 10.dp.toPx()
                            else -> 16.dp.toPx()
                        }
                        val headCenterY = baselineY - barHeight - if (isActive) 6.dp.toPx() else 4.dp.toPx()
                        val headRadius = if (isActive) 5.dp.toPx() else 3.5.dp.toPx()

                        drawRoundRect(
                            color = markerColor,
                            topLeft = Offset(x - barWidth / 2f, baselineY - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                        if (isActive) {
                            drawCircle(
                                color = primaryColor.copy(alpha = 0.28f),
                                radius = headRadius + 4.dp.toPx(),
                                center = Offset(x, headCenterY)
                            )
                            drawCircle(
                                color = primaryColor,
                                radius = headRadius + 2.dp.toPx(),
                                center = Offset(x, headCenterY),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                        if (!isRejected || isActive) {
                            when (flag.source) {
                                FlagSource.EXISTING -> {
                                    // a11y: diamond head distinguishes existing chapters from detected silences
                                    val diamond = Path().apply {
                                        moveTo(x, headCenterY - headRadius)
                                        lineTo(x + headRadius, headCenterY)
                                        lineTo(x, headCenterY + headRadius)
                                        lineTo(x - headRadius, headCenterY)
                                        close()
                                    }
                                    drawPath(path = diamond, color = markerColor)
                                }
                                FlagSource.MANUAL -> {
                                    val side = headRadius * 1.7f
                                    drawRoundRect(
                                        color = markerColor,
                                        topLeft = Offset(x - side / 2f, headCenterY - side / 2f),
                                        size = Size(side, side),
                                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                    )
                                }
                                FlagSource.DETECTED -> {
                                    if (flag.status == FlagReviewStatus.UNREVIEWED) {
                                        drawCircle(
                                            color = markerColor,
                                            radius = headRadius,
                                            center = Offset(x, headCenterY),
                                            style = Stroke(width = 2.dp.toPx())
                                        )
                                    } else {
                                        drawCircle(
                                            color = markerColor,
                                            radius = headRadius,
                                            center = Offset(x, headCenterY)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Slider(
            value = displayPos.coerceIn(0f, safeDuration),
            onValueChange = { value ->
                isScrubbing = true
                scrubMs = value
            },
            onValueChangeFinished = {
                if (!isScrubbing) return@Slider
                isScrubbing = false
                onSeekTo(scrubMs.roundToLong())
            },
            valueRange = 0f..safeDuration,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun FlagLegendItem(
    label: String,
    source: FlagSource,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Canvas(modifier = Modifier.size(10.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f - 0.5.dp.toPx()
            when (source) {
                FlagSource.EXISTING -> {
                    val diamond = Path().apply {
                        moveTo(cx, cy - r)
                        lineTo(cx + r, cy)
                        lineTo(cx, cy + r)
                        lineTo(cx - r, cy)
                        close()
                    }
                    drawPath(path = diamond, color = color)
                }
                FlagSource.MANUAL -> {
                    val side = r * 1.7f
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(cx - side / 2f, cy - side / 2f),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                }
                FlagSource.DETECTED -> {
                    drawCircle(
                        color = color,
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun buildPreviewPlayer(context: Context, file: File): ExoPlayer {
    // format: enable index seeking so jumps to silence flags on VBR MP3 files hit exact timestamps
    val extractorsFactory = DefaultExtractorsFactory()
        .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context, extractorsFactory))
        .build()
        .apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
        }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@PreviewLightDark
@Composable
private fun ChapterInjectorPreview() {
    val sampleReview = ChapterFlagReviewState(
        flags = listOf(
            ChapterFlagItem(1L, 0.0, "Opening Credits", FlagReviewStatus.APPROVED, FlagSource.EXISTING),
            ChapterFlagItem(2L, 8_200.0, "Chapter 1", FlagReviewStatus.APPROVED, FlagSource.EXISTING),
            ChapterFlagItem(3L, 19_400.0, "Chapter 2", FlagReviewStatus.UNREVIEWED, FlagSource.DETECTED),
            ChapterFlagItem(4L, 33_800.0, "Chapter 3", FlagReviewStatus.APPROVED, FlagSource.EXISTING),
            ChapterFlagItem(5L, 47_600.0, "Chapter 4", FlagReviewStatus.APPROVED, FlagSource.MANUAL)
        ),
        activeIndex = 2
    )
    AbcdTheme {
        Surface {
            ChapterInjectorScreenContent(
                defaultNoiseDb = -20,
                defaultSilenceSec = 2,
                stagedFile = File("/nonexistent/project_hail_mary.mp3"),
                fileName = "project_hail_mary.mp3",
                sourceExtension = "mp3",
                bookTitle = "Project Hail Mary",
                bookAuthor = "Andy Weir",
                totalDurationSeconds = 58_200.0,
                initialReviewState = sampleReview,
                isStagingFile = false,
                lastExportedChapters = emptyList(),
                hasOpenRouterApiKey = true,
                expectedChapterCount = ExpectedChapterCountResult(
                    chapterCount = 30,
                    note = "Prologue + 29 chapters"
                ),
                isLookingUpChapterCount = false,
                isExternalBusy = false,
                pendingAttachExport = null,
                onBack = {},
                onPickAudiobookFile = {},
                onUpdateMetadata = { _, _ -> },
                onLookupExpectedChapterCount = {},
                onPauseLibraryPlayback = {},
                onExportReady = { _, _, _, _, _ -> },
                onSaveChaptersToLibrary = { _, _ -> },
                onConfirmAttachExport = {},
                onDismissAttachExport = {},
                onShowMessage = {},
                onFfmpegLog = {},
                onError = {}
            )
        }
    }
}
