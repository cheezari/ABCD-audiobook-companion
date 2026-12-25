package com.cheezari.chaptercompanion

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private enum class ChapterizerStage {
    SOURCE_PICKER,
    BOOK_HUB,
    TIMESTAMPS,
    SUMMARY
}

@Composable
fun ChapterizerTab(
    apiKey: String,
    useFreeApisOnly: Boolean,
    defaultNoiseDb: Int,
    defaultSilenceSec: Int,
    maxRetries: Int = 3,
    timeoutSeconds: Int = 30,
    cachedInputFile: File?,
    fileName: String,
    sourceExtension: String,
    bookTitle: String,
    bookAuthor: String,
    coverPath: String,
    pauses: List<SilencePause>,
    lockedChapters: List<FinalChapter>,
    summaryText: String,
    currentChapterBookmark: Int,
    hasSelectedSource: Boolean,
    onPickAudiobookFile: () -> Unit,
    onBookMetadataChanged: (title: String, author: String) -> Unit,
    onPausesChanged: (List<SilencePause>) -> Unit,
    onLockedChaptersChanged: (List<FinalChapter>) -> Unit,
    onSummaryChanged: (String) -> Unit,
    onCurrentChapterBookmarkChange: (Int) -> Unit,
    onFfmpegLog: (String) -> Unit,
    onError: (String) -> Unit,
    onExportRequested: (File, List<FinalChapter>, String, String, String) -> Unit,
    onBookSavedOrUpdated: (title: String, author: String, summary: String, chapters: List<FinalChapter>) -> Unit,
    onResetSource: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pauseIdGen = remember { AtomicLong(10_000L) }

    var currentStage by remember(hasSelectedSource) {
        mutableStateOf(if (hasSelectedSource) ChapterizerStage.BOOK_HUB else ChapterizerStage.SOURCE_PICKER)
    }

    var manualEntryOpen by remember { mutableStateOf(false) }
    var draftTitle by remember(bookTitle) { mutableStateOf(bookTitle) }
    var draftAuthor by remember(bookAuthor) { mutableStateOf(bookAuthor) }

    var noiseDb by remember(defaultNoiseDb) { mutableIntStateOf(defaultNoiseDb) }
    var silenceSec by remember(defaultSilenceSec) { mutableIntStateOf(defaultSilenceSec) }
    var noiseDbInput by remember(defaultNoiseDb) { mutableStateOf(defaultNoiseDb.toString()) }
    var silenceSecInput by remember(defaultSilenceSec) { mutableStateOf(defaultSilenceSec.toString()) }
    val noiseDbError = validateIntRange(noiseDbInput, -80, 0, "Noise (dB)")
    val silenceSecError = validateIntRange(silenceSecInput, 1, 60, "Min Silence (s)")
    var showDetectionOptions by remember { mutableStateOf(false) }
    var showManualPauseInput by remember { mutableStateOf(false) }
    var manualPauseInput by remember { mutableStateOf("") }
    var showExportOptions by remember { mutableStateOf(false) }
    var editingSummary by remember { mutableStateOf(summaryText.isBlank()) }

    var isBusy by remember { mutableStateOf(false) }
    var progressValue by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }

    val presetOptions = remember {
        listOf(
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
    }

    fun sortPauses(list: List<SilencePause>): List<SilencePause> {
        return list.sortedBy { it.startSeconds }
    }

    fun runDetectionNow() {
        val input = cachedInputFile
        if (input == null || !input.exists()) {
            statusMessage = "Select an audiobook file first to detect silences."
            return
        }
        isBusy = true
        progressValue = 0.2f
        onError("")
        onLockedChaptersChanged(emptyList())
        statusMessage = "Scanning audio ($noiseDb dB, ${silenceSec}s minimum pause)..."
        scope.launch {
            try {
                progressValue = 0.55f
                val (foundPairs, log) = runSilenceDetection(input, noiseDb, silenceSec)
                onFfmpegLog(log)
                progressValue = 0.9f
                val manualOnes = pauses.filter { it.silenceDurationSeconds == null }
                val mapped = foundPairs.mapIndexed { idx, (ts, dur) ->
                    val defaultPreset = when {
                        idx == 0 -> "Intro"
                        idx == foundPairs.lastIndex && foundPairs.size > 1 -> "Credits"
                        else -> "[Sequential Chapter]"
                    }
                    SilencePause(
                        id = pauseIdGen.getAndIncrement(),
                        startSeconds = ts,
                        silenceDurationSeconds = dur,
                        isSelected = true,
                        presetOption = defaultPreset
                    )
                }
                onPausesChanged(sortPauses(mapped + manualOnes))
                statusMessage = "Found ${mapped.size} pauses. Adjust labels or add manual breaks."
            } catch (e: Throwable) {
                val msg = e.message ?: "Unknown error"
                onError(msg)
                statusMessage = "Detection error: $msg"
            } finally {
                progressValue = 0f
                isBusy = false
            }
        }
    }

    fun generateSummaryNow() {
        val effectiveTitle = bookTitle.trim().ifBlank {
            if (fileName != "No audiobook selected") fileName.substringBeforeLast('.') else ""
        }
        if (apiKey.isBlank() || effectiveTitle.isBlank()) {
            statusMessage = "Add an OpenRouter API key in Settings and enter a book title first."
            return
        }
        isBusy = true
        progressValue = 0.35f
        onError("")
        statusMessage = "Generating chapter context summary for '$effectiveTitle'..."
        scope.launch {
            try {
                progressValue = 0.75f
                val generated = executeWithRetry(
                    maxRetries = maxRetries,
                    onRetry = { attempt: Int, maxAttempts: Int, waitMs: Long, reason: String ->
                        statusMessage = "$reason - retrying ($attempt/$maxAttempts) in ${waitMs / 1000}s..."
                    }
                ) {
                    fetchOpenRouterChapterSummaries(
                        apiKey = apiKey.trim(),
                        useFreeApisOnly = useFreeApisOnly,
                        title = effectiveTitle,
                        author = bookAuthor.trim(),
                        timeoutSeconds = timeoutSeconds
                    )
                }
                onSummaryChanged(generated)
                editingSummary = false
                onBookSavedOrUpdated(effectiveTitle, bookAuthor.trim(), generated, lockedChapters)
                statusMessage = "Summary ready and saved to your Library."
            } catch (e: Throwable) {
                val msg = e.message ?: "Request failed"
                onError(msg)
                statusMessage = "Summary error: $msg"
            } finally {
                progressValue = 0f
                isBusy = false
            }
        }
    }

    AnimatedContent(
        targetState = currentStage,
        label = "chapterizer_stage_transition",
        modifier = modifier.fillMaxSize()
    ) { stage ->
        when (stage) {
            ChapterizerStage.SOURCE_PICKER -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Chapterizer",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Start with an audio file or enter a book manually to work on chapters or summaries.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    BouncyPrimaryButton(
                        text = "Open Audiobook File",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = {
                            manualEntryOpen = false
                            onPickAudiobookFile()
                        },
                        enabled = !isBusy,
                        height = 64.dp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    BouncyTonalButton(
                        text = "Enter Book Manually",
                        icon = Icons.Rounded.EditNote,
                        onClick = { manualEntryOpen = !manualEntryOpen },
                        enabled = !isBusy,
                        height = 60.dp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AnimatedVisibility(visible = manualEntryOpen) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Text(
                                    text = "Manual Book Details",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                OutlinedTextField(
                                    value = draftTitle,
                                    onValueChange = { draftTitle = it },
                                    label = { Text("Book Title") },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = draftAuthor,
                                    onValueChange = { draftAuthor = it },
                                    label = { Text("Author (Optional)") },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                BouncyPrimaryButton(
                                    text = "Continue to Book Hub",
                                    onClick = {
                                        val cleanTitle = draftTitle.trim()
                                        if (cleanTitle.isBlank()) {
                                            statusMessage = "Please enter a book title."
                                            return@BouncyPrimaryButton
                                        }
                                        val cleanAuthor = draftAuthor.trim()
                                        onBookMetadataChanged(cleanTitle, cleanAuthor)
                                        onBookSavedOrUpdated(cleanTitle, cleanAuthor, summaryText, lockedChapters)
                                        manualEntryOpen = false
                                        currentStage = ChapterizerStage.BOOK_HUB
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (statusMessage.isNotBlank()) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            ChapterizerStage.BOOK_HUB -> {
                val displayTitle = bookTitle.ifBlank {
                    if (fileName != "No audiobook selected") fileName.substringBeforeLast('.') else "Untitled Book"
                }
                val coverBitmap = remember(coverPath) {
                    if (coverPath.isNotBlank() && File(coverPath).exists()) {
                        BitmapFactory.decodeFile(coverPath)?.asImageBitmap()
                    } else {
                        null
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Book Hub",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        BouncyTonalButton(
                            text = "Change Book",
                            icon = Icons.Rounded.SwapHoriz,
                            onClick = {
                                onResetSource()
                                currentStage = ChapterizerStage.SOURCE_PICKER
                            },
                            height = 42.dp
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            if (coverBitmap != null) {
                                Image(
                                    bitmap = coverBitmap,
                                    contentDescription = "Book cover",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = bookAuthor.ifBlank { "Unknown Author" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cachedInputFile != null) {
                                    Text(
                                        text = fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = "Manual entry (no audio file)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    BouncyPrimaryButton(
                        text = "Chapter Timestamps & Injection",
                        icon = Icons.Rounded.GraphicEq,
                        onClick = { currentStage = ChapterizerStage.TIMESTAMPS },
                        enabled = cachedInputFile != null && !isBusy,
                        height = 64.dp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    BouncyTonalButton(
                        text = "Chapter Summary",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = { currentStage = ChapterizerStage.SUMMARY },
                        enabled = !isBusy,
                        height = 60.dp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (cachedInputFile == null) {
                        Text(
                            text = "No audio file attached—use Chapter Summary or pick an audio file for silence detection and export.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            ChapterizerStage.TIMESTAMPS -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        ModeSwitcherHeader(
                            activeStage = ChapterizerStage.TIMESTAMPS,
                            bookTitle = bookTitle.ifBlank { fileName },
                            hasAudioFile = cachedInputFile != null,
                            onSelectStage = { target -> currentStage = target }
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = bookTitle,
                            onValueChange = { onBookMetadataChanged(it, bookAuthor) },
                            label = { Text("Book Title") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = bookAuthor,
                            onValueChange = { onBookMetadataChanged(bookTitle, it) },
                            label = { Text("Author / Artist") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        SplitActionButton(
                            primaryText = if (isBusy) "Detecting..." else "Run Detection",
                            primaryIcon = Icons.Rounded.GraphicEq,
                            onPrimaryClick = { runDetectionNow() },
                            onSecondaryClick = { showDetectionOptions = !showDetectionOptions },
                            enabled = !isBusy && cachedInputFile != null
                        )

                        AnimatedVisibility(visible = showDetectionOptions) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(
                                            value = noiseDbInput,
                                            onValueChange = { raw ->
                                                noiseDbInput = raw
                                                raw.trim().toIntOrNull()?.takeIf { it in -80..0 }?.let { valid ->
                                                    noiseDb = valid
                                                }
                                            },
                                            label = { Text("Noise (dB)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                            isError = noiseDbError != null,
                                            singleLine = true,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (noiseDbError != null) {
                                            Text(
                                                text = noiseDbError,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(
                                            value = silenceSecInput,
                                            onValueChange = { raw ->
                                                silenceSecInput = raw
                                                raw.trim().toIntOrNull()?.takeIf { it in 1..60 }?.let { valid ->
                                                    silenceSec = valid
                                                }
                                            },
                                            label = { Text("Min Silence (s)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            isError = silenceSecError != null,
                                            singleLine = true,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (silenceSecError != null) {
                                            Text(
                                                text = silenceSecError,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isBusy) {
                        item {
                            ExpressiveWaveProgress(
                                progress = progressValue,
                                statusText = statusMessage.ifBlank { "Processing audio..." }
                            )
                        }
                    }

                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BouncyTonalButton(
                                text = "Add Manual Break",
                                icon = Icons.Rounded.Add,
                                onClick = { showManualPauseInput = !showManualPauseInput },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            )
                            if (pauses.isNotEmpty()) {
                                BouncyTonalButton(
                                    text = "Lock Markers",
                                    icon = Icons.Rounded.CheckCircle,
                                    onClick = {
                                        val sorted = sortPauses(pauses)
                                        onPausesChanged(sorted)
                                        val computed = computeFinalChapters(sorted)
                                        onLockedChaptersChanged(computed)
                                        onBookSavedOrUpdated(
                                            bookTitle.ifBlank { fileName.substringBeforeLast('.') },
                                            bookAuthor.trim(),
                                            summaryText,
                                            computed
                                        )
                                        statusMessage = "Locked ${computed.size} chapter markers."
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showManualPauseInput) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    OutlinedTextField(
                                        value = manualPauseInput,
                                        onValueChange = { manualPauseInput = it },
                                        label = { Text("Timestamp (hh:mm:ss or s)") },
                                        singleLine = true,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.weight(1f)
                                    )
                                    BouncyPrimaryButton(
                                        text = "Add",
                                        onClick = {
                                            val parsed = parseTimestampInput(manualPauseInput)
                                            if (parsed != null) {
                                                val updated = sortPauses(
                                                    pauses + SilencePause(
                                                        id = pauseIdGen.getAndIncrement(),
                                                        startSeconds = parsed,
                                                        silenceDurationSeconds = null,
                                                        isSelected = true,
                                                        presetOption = "[Sequential Chapter]"
                                                    )
                                                )
                                                onPausesChanged(updated)
                                                onLockedChaptersChanged(emptyList())
                                                manualPauseInput = ""
                                                showManualPauseInput = false
                                                statusMessage = "Added manual pause at ${formatHms(parsed)}."
                                            } else {
                                                statusMessage = "Enter a valid time like 01:12:30 or 4350."
                                            }
                                        },
                                        height = 48.dp
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(pauses, key = { _, item -> item.id }) { _, pause ->
                        var dropdownExpanded by remember(pause.id) { mutableStateOf(false) }
                        val durationLabel = pause.silenceDurationSeconds?.let { dur ->
                            " [${String.format(Locale.US, "%.2f", dur)}s]"
                        } ?: " [manual]"

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Checkbox(
                                            checked = pause.isSelected,
                                            onCheckedChange = { checked ->
                                                val updated = pauses.map { item ->
                                                    if (item.id == pause.id) item.copy(isSelected = checked) else item
                                                }
                                                onPausesChanged(updated)
                                                onLockedChaptersChanged(emptyList())
                                            }
                                        )
                                        Text(
                                            text = "${formatHms(pause.startSeconds)}$durationLabel",
                                            style = MaterialTheme.typography.bodyMedium.tabular(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val nudged = (pause.startSeconds - 1.0).coerceAtLeast(0.0)
                                                val updated = sortPauses(
                                                    pauses.map { item ->
                                                        if (item.id == pause.id) item.copy(startSeconds = nudged) else item
                                                    }
                                                )
                                                onPausesChanged(updated)
                                                onLockedChaptersChanged(emptyList())
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.Remove, contentDescription = "-1s", modifier = Modifier.size(16.dp))
                                            Text("1s", style = MaterialTheme.typography.bodySmall.tabular())
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                val nudged = pause.startSeconds + 1.0
                                                val updated = sortPauses(
                                                    pauses.map { item ->
                                                        if (item.id == pause.id) item.copy(startSeconds = nudged) else item
                                                    }
                                                )
                                                onPausesChanged(updated)
                                                onLockedChaptersChanged(emptyList())
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "+1s", modifier = Modifier.size(16.dp))
                                            Text("1s", style = MaterialTheme.typography.bodySmall.tabular())
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box {
                                        OutlinedButton(onClick = { dropdownExpanded = true }) {
                                            Text(
                                                text = pause.presetOption,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = dropdownExpanded,
                                            onDismissRequest = { dropdownExpanded = false }
                                        ) {
                                            presetOptions.forEach { option ->
                                                DropdownMenuItem(
                                                    text = { Text(option) },
                                                    onClick = {
                                                        val updated = pauses.map { item ->
                                                            if (item.id == pause.id) item.copy(presetOption = option) else item
                                                        }
                                                        onPausesChanged(updated)
                                                        onLockedChaptersChanged(emptyList())
                                                        dropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                if (pause.presetOption == "[Custom Freetext]") {
                                    OutlinedTextField(
                                        value = pause.customTitle,
                                        onValueChange = { text ->
                                            val updated = pauses.map { item ->
                                                if (item.id == pause.id) item.copy(customTitle = text) else item
                                            }
                                            onPausesChanged(updated)
                                            onLockedChaptersChanged(emptyList())
                                        },
                                        label = { Text("Custom Chapter Title") },
                                        singleLine = true,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    if (lockedChapters.isNotEmpty() && cachedInputFile != null) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Text(
                                        text = "Locked Chapters (${lockedChapters.size})",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    lockedChapters.forEach { ch ->
                                        Text(
                                            text = "${formatHms(ch.startSeconds)} — ${ch.title}",
                                            style = MaterialTheme.typography.bodySmall.tabular()
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            SplitActionButton(
                                primaryText = "Export Chapters (.${sourceExtension.uppercase(Locale.US)})",
                                primaryIcon = Icons.Rounded.FileUpload,
                                onPrimaryClick = {
                                    isBusy = true
                                    progressValue = 0.3f
                                    onError("")
                                    statusMessage = "Injecting chapter metadata without re-encoding..."
                                    scope.launch {
                                        try {
                                            val (built, log) = injectChaptersWithoutReencodeInCache(
                                                context = context,
                                                inputFile = cachedInputFile,
                                                extension = sourceExtension,
                                                bookTitle = bookTitle.trim(),
                                                bookAuthor = bookAuthor.trim(),
                                                chapters = lockedChapters
                                            )
                                            onFfmpegLog(log)
                                            statusMessage = "Ready to save chapterized copy."
                                            onExportRequested(
                                                built,
                                                lockedChapters,
                                                sourceExtension,
                                                bookTitle.trim(),
                                                fileName
                                            )
                                        } catch (e: Throwable) {
                                            val msg = e.message ?: "Failed"
                                            onError(msg)
                                            statusMessage = "Export error: $msg"
                                        } finally {
                                            progressValue = 0f
                                            isBusy = false
                                        }
                                    }
                                },
                                onSecondaryClick = { showExportOptions = !showExportOptions },
                                enabled = !isBusy
                            )

                            AnimatedVisibility(visible = showExportOptions) {
                                Text(
                                    text = "Lossless stream copy (-c copy) preserves original audio quality without re-encoding.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }

                    if (statusMessage.isNotBlank() && !isBusy && progressValue == 0f) {
                        item {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            ChapterizerStage.SUMMARY -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    ModeSwitcherHeader(
                        activeStage = ChapterizerStage.SUMMARY,
                        bookTitle = bookTitle.ifBlank { fileName },
                        hasAudioFile = cachedInputFile != null,
                        onSelectStage = { target -> currentStage = target }
                    )

                    OutlinedTextField(
                        value = bookTitle,
                        onValueChange = { onBookMetadataChanged(it, bookAuthor) },
                        label = { Text("Book Title") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = bookAuthor,
                        onValueChange = { onBookMetadataChanged(bookTitle, it) },
                        label = { Text("Author (Optional)") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )

                    BouncyPrimaryButton(
                        text = if (summaryText.isBlank()) "Generate Chapter Summary" else "Refresh Chapter Summary",
                        icon = if (summaryText.isBlank()) Icons.Rounded.AutoAwesome else Icons.Rounded.Refresh,
                        onClick = { generateSummaryNow() },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isBusy) {
                        ExpressiveWaveProgress(
                            progress = progressValue,
                            statusText = statusMessage.ifBlank { "Fetching chapter summaries..." }
                        )
                    }

                    if (summaryText.isNotBlank()) {
                        OutlinedButton(
                            onClick = { editingSummary = !editingSummary },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (editingSummary) "Done Editing" else "Edit / Paste Summary")
                        }
                    }

                    if (editingSummary || summaryText.isBlank()) {
                        OutlinedTextField(
                            value = summaryText,
                            onValueChange = { updatedText ->
                                onSummaryChanged(updatedText)
                            },
                            label = { Text("Chapter Context Summary") },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp)
                        )
                    } else {
                        // product: render summaries through spoiler-safe viewer so unread chapters stay hidden
                        SpoilerSafeSummaryCard(
                            summaryText = summaryText,
                            currentChapter = currentChapterBookmark,
                            onCurrentChapterChange = onCurrentChapterBookmarkChange
                        )
                    }

                    BouncyTonalButton(
                        text = "Save Summary to Library",
                        icon = Icons.Rounded.CheckCircle,
                        onClick = {
                            val effectiveTitle = bookTitle.trim().ifBlank { "Untitled Book" }
                            onBookSavedOrUpdated(effectiveTitle, bookAuthor.trim(), summaryText, lockedChapters)
                            editingSummary = false
                            statusMessage = "Saved summary for '$effectiveTitle'."
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (statusMessage.isNotBlank() && !isBusy) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSwitcherHeader(
    activeStage: ChapterizerStage,
    bookTitle: String,
    hasAudioFile: Boolean,
    onSelectStage: (ChapterizerStage) -> Unit
) {
    val timestampsInteraction = remember { MutableInteractionSource() }
    val summaryInteraction = remember { MutableInteractionSource() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = bookTitle.ifBlank { "Audiobook" },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = { onSelectStage(ChapterizerStage.BOOK_HUB) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("Book Hub", style = MaterialTheme.typography.bodySmall)
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(4.dp)
            ) {
                val timestampsSelected = activeStage == ChapterizerStage.TIMESTAMPS
                val summarySelected = activeStage == ChapterizerStage.SUMMARY

                Surface(
                    onClick = { onSelectStage(ChapterizerStage.TIMESTAMPS) },
                    enabled = hasAudioFile,
                    interactionSource = timestampsInteraction,
                    color = when {
                        timestampsSelected -> MaterialTheme.colorScheme.primary
                        !hasAudioFile -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when {
                        timestampsSelected -> MaterialTheme.colorScheme.onPrimary
                        !hasAudioFile -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .bouncyPress(interactionSource = timestampsInteraction)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    ) {
                        Text(
                            text = "Timestamps",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    onClick = { onSelectStage(ChapterizerStage.SUMMARY) },
                    interactionSource = summaryInteraction,
                    color = if (summarySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (summarySelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .bouncyPress(interactionSource = summaryInteraction)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    ) {
                        Text(
                            text = "Summary",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        HorizontalDivider()
    }
}