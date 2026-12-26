package com.cheezari.chaptercompanion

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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookScreen(
    book: SavedBookRecord,
    defaultListeningSpeed: Float,
    matchCoverAccent: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onGenerateSummary: (bookId: String) -> Unit,
    onSummaryChanged: (bookId: String, summary: String) -> Unit,
    onBookmarkChanged: (bookId: String, chapter: Int) -> Unit,
    onSpeedChanged: (bookId: String, newSpeed: Float) -> Unit,
    onUpdateMetadata: (bookId: String, title: String, author: String) -> Unit,
    onRescanAudioMetadata: (bookId: String) -> Unit,
    onOpenChapterInjector: (bookId: String) -> Unit,
    onToggleBookRead: (bookId: String, isRead: Boolean) -> Unit,
    onDeleteBook: (bookId: String) -> Unit,
    snackbarHost: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverSeed = remember(book.coverFilePath, matchCoverAccent) {
        if (matchCoverAccent && book.coverFilePath.isNotBlank() && File(book.coverFilePath).exists()) {
            runCatching { extractSeedColorFromCoverBytes(File(book.coverFilePath).readBytes()) }.getOrNull()
        } else {
            null
        }
    }

    val effectiveSpeed = resolveEffectiveSpeed(book.listeningSpeedOverride, defaultListeningSpeed)
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showActionsSheet by remember { mutableStateOf(false) }
    var showEditDetailsSheet by remember { mutableStateOf(false) }
    var showConfirmDelete by remember { mutableStateOf(false) }
    var editingSummary by remember(book.id) { mutableStateOf(false) }
    var draftTitle by remember(book.id, book.title) { mutableStateOf(book.title) }
    var draftAuthor by remember(book.id, book.author) { mutableStateOf(book.author) }

    CoverTheme(
        coverAccentColor = coverSeed,
        enabled = matchCoverAccent
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            AuroraBackground()

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                snackbarHost = snackbarHost,
                topBar = {
                    TopAppBar(
                        title = {},
                        navigationIcon = {
                            IconButton(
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
                            IconButton(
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
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 32.dp)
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
                        Surface(
                            onClick = {
                                if (book.chapters.isEmpty()) {
                                    onOpenChapterInjector(book.id)
                                }
                            },
                            enabled = book.chapters.isEmpty(),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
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

                        Surface(
                            onClick = { showSpeedSheet = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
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

                    if (isBusy) {
                        ExpressiveWaveProgress(
                            progress = 0.65f,
                            statusText = "Working on '${book.title}'..."
                        )
                    }

                    if (book.savedSummaryText.isBlank() && !editingSummary) {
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
                                    onClick = { editingSummary = true },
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
                                    onClick = { onGenerateSummary(book.id) },
                                    enabled = !isBusy,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Refresh summary"
                                    )
                                }
                                IconButton(
                                    onClick = { editingSummary = !editingSummary },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EditNote,
                                        contentDescription = if (editingSummary) "Done editing" else "Edit summary"
                                    )
                                }
                            }
                        }

                        if (editingSummary) {
                            OutlinedTextField(
                                value = book.savedSummaryText,
                                onValueChange = { onSummaryChanged(book.id, it) },
                                label = { Text("Chapter Context Summary") },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 220.dp)
                            )
                            BouncyPrimaryButton(
                                text = "Done Editing",
                                onClick = { editingSummary = false },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            // product: render summaries through spoiler-safe viewer so unread chapters stay hidden
                            SpoilerSafeSummaryCard(
                                summaryText = book.savedSummaryText,
                                currentChapter = book.lastListenedChapter,
                                onCurrentChapterChange = { ch -> onBookmarkChanged(book.id, ch) },
                                audioChapters = book.chapters,
                                listeningSpeed = effectiveSpeed
                            )
                        }
                    }
                }
            }
        }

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
                    IslandRow(
                        title = "Edit Title & Author",
                        leading = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            draftTitle = book.title
                            draftAuthor = book.author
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
                            editingSummary = true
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
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showEditDetailsSheet = false },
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
                    Text("Edit Book Details", style = MaterialTheme.typography.headlineSmall)
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftAuthor,
                        onValueChange = { draftAuthor = it },
                        label = { Text("Author") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    BouncyPrimaryButton(
                        text = "Save",
                        enabled = draftTitle.isNotBlank(),
                        onClick = {
                            onUpdateMetadata(book.id, draftTitle.trim(), draftAuthor.trim())
                            showEditDetailsSheet = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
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
    }
}
