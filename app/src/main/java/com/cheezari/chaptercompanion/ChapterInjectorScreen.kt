package com.cheezari.chaptercompanion

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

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
    lastExportedChapters: List<FinalChapter>,
    isExternalBusy: Boolean,
    onBack: () -> Unit,
    onPickAudiobookFile: () -> Unit,
    onExportReady: (File, List<FinalChapter>, String, String, String) -> Unit,
    onSaveChaptersToLibrary: (List<FinalChapter>, Double?) -> Unit,
    onShowMessage: (String) -> Unit,
    onFfmpegLog: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pauseIdGen = remember { AtomicLong(20_000L) }

    // product: always delete staged audio when the listener leaves the injector
    DisposableEffect(Unit) {
        onDispose {
            clearEphemeralInjectorCache(context)
        }
    }

    var noiseDb by remember(defaultNoiseDb) { mutableIntStateOf(defaultNoiseDb) }
    var silenceSec by remember(defaultSilenceSec) { mutableIntStateOf(defaultSilenceSec) }
    var pauses by remember(stagedFile) { mutableStateOf<List<SilencePause>>(emptyList()) }

    var showOptionsSheet by remember { mutableStateOf(false) }
    var showAddBreakSheet by remember { mutableStateOf(false) }
    var manualBreakInput by remember { mutableStateOf("") }
    var editingPause by remember { mutableStateOf<SilencePause?>(null) }

    var isWorking by remember { mutableStateOf(false) }
    var progressValue by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    val busy = isWorking || isExternalBusy

    val previewChapters = remember(pauses, totalDurationSeconds) {
        computeFinalChaptersWithDurations(pauses, totalDurationSeconds)
    }
    val selectedPauseLabels = remember(pauses) {
        val sortedSelected = pauses.filter { it.isSelected }.sortedBy { it.startSeconds }
        val computed = computeFinalChapters(sortedSelected)
        sortedSelected.zip(computed).associate { (pause, ch) -> pause.id to ch.title }
    }

    fun sortPauses(list: List<SilencePause>) = list.sortedBy { it.startSeconds }

    fun runDetection() {
        val input = stagedFile
        if (input == null || !input.exists()) {
            onShowMessage("Select an audiobook file first.")
            return
        }
        isWorking = true
        progressValue = 0.25f
        progressLabel = "Scanning silences ($noiseDb dB, ${silenceSec}s)..."
        onError("")
        scope.launch {
            try {
                progressValue = 0.6f
                val (pairs, log) = runSilenceDetection(input, noiseDb, silenceSec)
                onFfmpegLog(log)
                val manualOnes = pauses.filter { it.silenceDurationSeconds == null }
                val mapped = pairs.mapIndexed { idx, (ts, dur) ->
                    val preset = when {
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
                pauses = sortPauses(mapped + manualOnes)
                onShowMessage("Found ${mapped.size} pauses. Tap a row to edit.")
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
                    chapters = previewChapters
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
                    IconButton(
                        onClick = {
                            scope.launch(Dispatchers.IO) { clearEphemeralInjectorCache(context) }
                            onBack()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Library"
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
                            val durLabel = totalDurationSeconds?.takeIf { it > 0.0 }?.let {
                                " • ${formatCompactDuration(it)}"
                            }.orEmpty()
                            Text(
                                text = "$fileName$durLabel",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                                    onSaveChaptersToLibrary(lastExportedChapters, totalDurationSeconds)
                                }
                            ) {
                                Text("Save")
                            }
                        }
                    }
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
            }

            if (pauses.isNotEmpty()) {
                item(key = "marker_list") {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        pauses.forEachIndexed { index, pause ->
                            val shape = segmentedShape(index = index, count = pauses.size)
                            val computedTitle = selectedPauseLabels[pause.id] ?: "Skipped"
                            val durationTag = pause.silenceDurationSeconds?.let {
                                String.format(Locale.US, "%.1fs", it)
                            } ?: "manual"

                            Surface(
                                shape = shape,
                                color = if (pause.isSelected) {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .clickable { editingPause = pause }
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
                                        onCheckedChange = { checked ->
                                            pauses = pauses.map { item ->
                                                if (item.id == pause.id) item.copy(isSelected = checked) else item
                                            }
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
                                            text = "${formatHms(pause.startSeconds)} • $durationTag",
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
                            pauses = sortPauses(
                                pauses + SilencePause(
                                    id = pauseIdGen.getAndIncrement(),
                                    startSeconds = parsed,
                                    silenceDurationSeconds = null,
                                    isSelected = true,
                                    presetOption = "[Sequential Chapter]"
                                )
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
                            current = current.copy(startSeconds = current.startSeconds + 1.0)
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
                        pauses = sortPauses(
                            pauses.map { item ->
                                if (item.id == current.id) current else item
                            }
                        )
                        editingPause = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
