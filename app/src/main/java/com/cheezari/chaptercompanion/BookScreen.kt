package com.cheezari.chaptercompanion

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookScreen(
    book: SavedBookRecord,
    defaultListeningSpeed: Float,
    matchCoverAccent: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onPlay: (bookId: String) -> Unit,
    onLinkAudioFile: (bookId: String) -> Unit,
    onSyncSummariesChanged: (bookId: String, enabled: Boolean) -> Unit,
    onMatchSummaryToPlayback: (bookId: String) -> Unit,
    onGenerateSummary: (bookId: String) -> Unit,
    onSummaryChanged: (bookId: String, summary: String) -> Unit,
    onCopySummaryPrompt: (title: String, author: String) -> Unit,
    onReadClipboard: () -> String?,
    onBookmarkChanged: (bookId: String, chapter: Int) -> Unit,
    onSpeedChanged: (bookId: String, newSpeed: Float) -> Unit,
    onUpdateMetadata: (bookId: String, title: String, author: String, customAccentColor: Int?) -> Unit,
    onPickBookCover: (bookId: String) -> Unit,
    onFetchBookCover: (bookId: String) -> Unit,
    onClearBookCover: (bookId: String) -> Unit,
    onRescanAudioMetadata: (bookId: String) -> Unit,
    onOpenChapterInjector: (bookId: String) -> Unit,
    onToggleBookRead: (bookId: String, isRead: Boolean) -> Unit,
    onDeleteBook: (bookId: String) -> Unit,
    onReturnToPlayer: (() -> Unit)?,
    showChrome: Boolean,
    bottomContentPadding: Dp,
    openActionsTrigger: Int,
    snackbarHost: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverSeed = remember(book.coverFilePath, book.customAccentColor, book.updatedAtMillis, matchCoverAccent) {
        resolveBookCoverSeedColor(book, matchCoverAccent)
    }

    val effectiveSpeed = resolveEffectiveSpeed(book.listeningSpeedOverride, defaultListeningSpeed)
    val isPlayable = book.audioState == AUDIO_STATE_PLAYABLE
    val isSyncedPlayable = isPlayable && book.syncSummariesWithPlayback
    val hasPreviousAudioFile = book.sourceFileName.isNotBlank()
    val showMatchPrompt = shouldShowMatchPlaybackPrompt(book)
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showActionsSheet by remember { mutableStateOf(false) }
    var showEditDetailsSheet by remember { mutableStateOf(false) }
    var showConfirmDelete by remember { mutableStateOf(false) }
    var showConfirmRefreshSummary by remember(book.id) { mutableStateOf(false) }
    var showEditSummaryDialog by remember(book.id) { mutableStateOf(false) }
    var draftSummary by remember(book.id) { mutableStateOf(book.savedSummaryText) }
    val openEditSummary = {
        draftSummary = book.savedSummaryText
        showEditSummaryDialog = true
    }

    LaunchedEffect(openActionsTrigger) {
        if (openActionsTrigger > 0) {
            showActionsSheet = true
        }
    }

    val bookScrollContent: @Composable (Modifier) -> Unit = { contentModifier ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = contentModifier
        ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        BookCoverThumbnail(coverPath = book.coverFilePath, size = 88.dp)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = book.author.ifBlank { "Unknown Author" },
                                style = MaterialTheme.typography.bodyLarge.bookText(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val chaptersPillInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                if (book.chapters.isEmpty()) {
                                    onOpenChapterInjector(book.id)
                                }
                            },
                            enabled = book.chapters.isEmpty(),
                            interactionSource = chaptersPillInteraction,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.bouncyPress(interactionSource = chaptersPillInteraction, pressedScale = 0.96f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (book.chapters.isNotEmpty()) {
                                        "${book.chapters.size} chapters"
                                    } else {
                                        "No chapters — Inject"
                                    },
                                    style = MaterialTheme.typography.labelLarge.tabular()
                                )
                            }
                        }

                        val speedPillInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = { showSpeedSheet = true },
                            interactionSource = speedPillInteraction,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.bouncyPress(interactionSource = speedPillInteraction, pressedScale = 0.96f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                val speedText = if (book.totalDurationSeconds != null && book.totalDurationSeconds > 0.0) {
                                    val adjusted = adjustDurationForSpeed(book.totalDurationSeconds, effectiveSpeed)
                                    "${formatSpeedLabel(effectiveSpeed)} • ${formatCompactDuration(adjusted)}"
                                } else {
                                    formatSpeedLabel(effectiveSpeed)
                                }
                                Text(
                                    text = speedText,
                                    style = MaterialTheme.typography.labelLarge.tabular()
                                )
                            }
                        }
                    }

                    if (isPlayable) {
                        BouncyPrimaryButton(
                            text = "Play",
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { onPlay(book.id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BouncyTonalButton(
                                text = if (hasPreviousAudioFile) "Relink file" else "Link file",
                                icon = Icons.Rounded.FolderOpen,
                                enabled = !isBusy,
                                onClick = { onLinkAudioFile(book.id) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (hasPreviousAudioFile) {
                                    "Audio file missing. Relink to continue listening."
                                } else {
                                    "Summary only. Link a local audio file to play."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasPreviousAudioFile) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }

                    if (isBusy) {
                        ExpressiveWaveProgress(
                            progress = 0.65f,
                            statusText = "Working on '${book.title}'..."
                        )
                    }

                    if (isPlayable) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IslandSwitchRow(
                                title = "Sync summaries with playback",
                                summary = {
                                    Text("Unlock chapters as you listen without hiding read recaps.")
                                },
                                checked = book.syncSummariesWithPlayback,
                                onCheckedChange = { enabled -> onSyncSummariesChanged(book.id, enabled) },
                                leading = {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null
                                    )
                                }
                            )
                        }

                        if (showMatchPrompt) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        text = "Playback is ahead at Chapter ${book.lastListenedChapter}.",
                                        style = MaterialTheme.typography.bodyMedium.tabular()
                                    )
                                    FilledTonalButton(
                                        onClick = { onMatchSummaryToPlayback(book.id) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Match Chapter ${book.lastListenedChapter}")
                                    }
                                }
                            }
                        }
                    }

                    if (book.savedSummaryText.isBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text(
                                    text = "Chapter Summaries",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Text(
                                    text = "Generate spoiler-safe chapter recaps or paste your own notes.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                BouncyPrimaryButton(
                                    text = "Generate Summary",
                                    icon = Icons.Rounded.AutoAwesome,
                                    enabled = !isBusy,
                                    onClick = { onGenerateSummary(book.id) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                BouncyTonalButton(
                                    text = "Paste / Edit Summary",
                                    icon = Icons.Rounded.EditNote,
                                    enabled = !isBusy,
                                    onClick = openEditSummary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Summaries",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() }
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        if (book.savedSummaryText.isNotBlank()) {
                                            showConfirmRefreshSummary = true
                                        } else {
                                            onGenerateSummary(book.id)
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Refresh summary"
                                    )
                                }
                                IconButton(
                                    onClick = openEditSummary,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EditNote,
                                        contentDescription = "Edit summary"
                                    )
                                }
                            }
                        }

                        // product: render summaries through spoiler-safe viewer so unread chapters stay hidden
                        SpoilerSafeSummaryCard(
                            summaryText = book.savedSummaryText,
                            currentChapter = if (isSyncedPlayable) {
                                book.lastListenedChapter
                            } else {
                                book.highestUnlockedChapter
                            },
                            highestUnlockedChapter = book.highestUnlockedChapter,
                            manualControlsEnabled = !isSyncedPlayable,
                            onCurrentChapterChange = { ch -> onBookmarkChanged(book.id, ch) },
                            audioChapters = book.chapters,
                            listeningSpeed = effectiveSpeed
                        )
                    }
        }
    }

    val bookSheetsAndDialogs: @Composable () -> Unit = {

        if (showSpeedSheet) {
            ListeningSpeedSheet(
                title = "Listening Speed",
                speed = effectiveSpeed,
                totalDurationSeconds = book.totalDurationSeconds,
                defaultSpeedForReset = defaultListeningSpeed,
                onSpeedChange = { newSpeed -> onSpeedChanged(book.id, newSpeed) },
                onDismiss = { showSpeedSheet = false }
            )
        }

        if (showActionsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showActionsSheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                ) {
                    if (isPlayable) {
                        IslandRow(
                            title = "Play",
                            leading = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                            onClick = {
                                showActionsSheet = false
                                onPlay(book.id)
                            }
                        )
                    } else {
                        IslandRow(
                            title = if (hasPreviousAudioFile) "Relink file" else "Link file",
                            leading = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            onClick = {
                                showActionsSheet = false
                                onLinkAudioFile(book.id)
                            }
                        )
                    }
                    IslandRow(
                        title = "Edit Book Details",
                        leading = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            showActionsSheet = false
                            showEditDetailsSheet = true
                        }
                    )
                    IslandRow(
                        title = "Scan Audio Metadata",
                        summary = { Text("Pull length and chapters without caching audio") },
                        leading = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                        onClick = {
                            showActionsSheet = false
                            onRescanAudioMetadata(book.id)
                        }
                    )
                    IslandRow(
                        title = "Paste / Edit Summary",
                        leading = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
                        onClick = {
                            showActionsSheet = false
                            openEditSummary()
                        }
                    )
                    IslandRow(
                        title = "Open in Chapter Injector",
                        summary = { Text("Detect and export missing chapters") },
                        leading = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                        onClick = {
                            showActionsSheet = false
                            onOpenChapterInjector(book.id)
                        }
                    )
                    IslandRow(
                        title = if (book.isRead) "Mark as Unread" else "Mark as Read",
                        leading = {
                            Icon(
                                imageVector = if (book.isRead) {
                                    Icons.AutoMirrored.Rounded.Undo
                                } else {
                                    Icons.Rounded.DoneAll
                                },
                                contentDescription = null
                            )
                        },
                        onClick = {
                            showActionsSheet = false
                            onToggleBookRead(book.id, !book.isRead)
                        }
                    )
                    IslandRow(
                        title = "Remove Book",
                        leading = {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            showActionsSheet = false
                            showConfirmDelete = true
                        }
                    )
                }
            }
        }

        if (showEditDetailsSheet) {
            EditBookDetailsSheet(
                book = book,
                isBusy = isBusy,
                onPickCover = { onPickBookCover(book.id) },
                onFetchCover = { onFetchBookCover(book.id) },
                onClearCover = { onClearBookCover(book.id) },
                onSave = { title, author, customAccentColor ->
                    onUpdateMetadata(book.id, title, author, customAccentColor)
                    showEditDetailsSheet = false
                },
                onDismiss = { showEditDetailsSheet = false }
            )
        }

        if (showEditSummaryDialog) {
            Dialog(
                onDismissRequest = { showEditSummaryDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                val dialogSnackbarHostState = remember { SnackbarHostState() }
                val dialogScope = rememberCoroutineScope()
                val hasChanges = draftSummary != book.savedSummaryText
                val detectedSections = remember(draftSummary) { parseChapterSummarySections(draftSummary) }
                val chapterCountLabel = when {
                    draftSummary.isBlank() -> "Paste a summary or copy the AI prompt"
                    detectedSections.size == 1 && detectedSections[0].heading == "Summary" ->
                        "1 block • no chapter headings found"
                    else -> "${detectedSections.size} ${if (detectedSections.size == 1) "chapter" else "chapters"} detected"
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Scaffold(
                        snackbarHost = { SnackbarHost(hostState = dialogSnackbarHostState) },
                        topBar = {
                            TopAppBar(
                                title = {
                                    Column {
                                        Text(
                                            text = "Edit Summary",
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        Text(
                                            text = chapterCountLabel,
                                            style = MaterialTheme.typography.bodySmall.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                navigationIcon = {
                                    IconButton(
                                        onClick = { showEditSummaryDialog = false },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Cancel editing"
                                        )
                                    }
                                },
                                actions = {
                                    Button(
                                        enabled = hasChanges,
                                        onClick = {
                                            onSummaryChanged(book.id, draftSummary)
                                            showEditSummaryDialog = false
                                        },
                                        modifier = Modifier.padding(end = 8.dp)
                                    ) {
                                        Text("Save")
                                    }
                                }
                            )
                        }
                    ) { innerPadding ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .imePadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        onCopySummaryPrompt(book.title, book.author)
                                        dialogScope.launch {
                                            dialogSnackbarHostState.showSnackbar(
                                                "Prompt copied. Paste into any AI chat."
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Copy Prompt")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val pasted = onReadClipboard()
                                        if (pasted == null) {
                                            dialogScope.launch {
                                                dialogSnackbarHostState.showSnackbar("Clipboard is empty.")
                                            }
                                        } else {
                                            val previous = draftSummary
                                            draftSummary = pasted
                                            dialogScope.launch {
                                                val result = dialogSnackbarHostState.showSnackbar(
                                                    message = "Pasted from clipboard.",
                                                    actionLabel = if (previous.isNotBlank()) "Undo" else null,
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    draftSummary = previous
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Paste")
                                }
                                TextButton(
                                    enabled = draftSummary.isNotBlank(),
                                    onClick = {
                                        val previous = draftSummary
                                        draftSummary = ""
                                        dialogScope.launch {
                                            val result = dialogSnackbarHostState.showSnackbar(
                                                message = "Summary cleared.",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                draftSummary = previous
                                            }
                                        }
                                    }
                                ) {
                                    Text("Clear")
                                }
                            }
                            OutlinedTextField(
                                value = draftSummary,
                                onValueChange = { draftSummary = it },
                                label = { Text("Chapter Context Summary") },
                                placeholder = { Text("Paste summary from Gemini or write your own notes...") },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (showConfirmDelete) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showConfirmDelete = false },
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
                    Text(
                        text = "Remove Book?",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Removes saved summaries, cover thumbnail, and bookmark progress from ABCD. Your audio file is untouched.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { showConfirmDelete = false },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                showConfirmDelete = false
                                onDeleteBook(book.id)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }
        }

        if (showConfirmRefreshSummary) {
            // guard: confirm before overwriting an existing saved summary
            AlertDialog(
                onDismissRequest = { showConfirmRefreshSummary = false },
                title = { Text("Replace existing summary?") },
                text = { Text("Refreshing will replace the saved summary for this book.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showConfirmRefreshSummary = false
                            onGenerateSummary(book.id)
                        }
                    ) {
                        Text("Replace")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmRefreshSummary = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }

    if (showChrome) {
        CoverTheme(
            coverAccentColor = coverSeed,
            enabled = matchCoverAccent
        ) {
            Box(modifier = modifier.fillMaxSize()) {
                PlayerBackdrop(
                    coverSeed = coverSeed,
                    matchCoverAccent = matchCoverAccent,
                    verticalFocusFraction = 0.24f
                )

                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    snackbarHost = snackbarHost,
                    topBar = {
                        TopAppBar(
                            title = {
                                if (onReturnToPlayer != null) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val playerPillInteraction = remember { MutableInteractionSource() }
                                        Surface(
                                            onClick = onReturnToPlayer,
                                            interactionSource = playerPillInteraction,
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .bouncyPress(interactionSource = playerPillInteraction, pressedScale = 0.96f)
                                                .semantics {
                                                    stateDescription = "Swipe down or tap to return to player"
                                                }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "Player",
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            navigationIcon = {
                                BouncyIconButton(
                                    onClick = onBack,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back to Library"
                                    )
                                }
                            },
                            actions = {
                                BouncyIconButton(
                                    onClick = { showActionsSheet = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Book actions"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent
                            )
                        )
                    }
                ) { innerPadding ->
                    bookScrollContent(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(innerPadding)
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 32.dp)
                    )
                }
            }
            bookSheetsAndDialogs()
        }
    } else {
        bookScrollContent(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomContentPadding + 32.dp)
        )
        bookSheetsAndDialogs()
    }
}
