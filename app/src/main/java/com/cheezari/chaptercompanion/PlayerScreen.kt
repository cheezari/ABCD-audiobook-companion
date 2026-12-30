package com.cheezari.chaptercompanion

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

internal fun resolvePlayerChapterLabel(
    chapters: List<FinalChapter>,
    chapterNumber: Int,
    highestUnlockedChapter: Int
): String {
    val safeChapter = chapterNumber.coerceAtLeast(1)
    val safeHighest = highestUnlockedChapter.coerceAtLeast(1)
    // product: never show chapter titles past highestUnlockedChapter to prevent spoilers
    if (safeChapter > safeHighest) {
        return "Chapter $safeChapter"
    }
    val rawTitle = chapters.getOrNull(safeChapter - 1)?.title?.trim().orEmpty()
    return rawTitle.ifEmpty { "Chapter $safeChapter" }
}

internal fun canSkipToNextChapter(
    chapters: List<FinalChapter>,
    positionMs: Long,
    totalDurationMs: Long
): Boolean {
    if (chapters.isEmpty()) return false
    val currentChapter = resolveChapterIndexForPosition(chapters, positionMs)
    if (currentChapter < chapters.size) return true
    return totalDurationMs > positionMs.coerceAtLeast(0L)
}

private fun bookTotalDurationMs(book: SavedBookRecord): Long {
    val seconds = book.totalDurationSeconds?.takeIf { it.isFinite() && it > 0.0 } ?: return 0L
    return (seconds * 1_000.0).roundToLong().coerceAtLeast(0L)
}

private fun formatDurationMs(durationMs: Long): String {
    return formatHms(durationMs.coerceAtLeast(0L) / 1_000.0)
}

private fun formatSpeedAdjustedMs(durationMs: Long, speed: Float): String {
    val seconds = durationMs.coerceAtLeast(0L) / 1_000.0
    return formatHms(adjustDurationForSpeed(seconds, speed))
}

private fun computeRelativeSeekTargetMs(
    positionMs: Long,
    deltaMs: Long,
    totalDurationMs: Long
): Long {
    return if (totalDurationMs > 0L) {
        computeSeekTargetMs(positionMs, deltaMs, totalDurationMs)
    } else if (deltaMs >= 0L) {
        val safePos = positionMs.coerceAtLeast(0L)
        if (deltaMs > Long.MAX_VALUE - safePos) Long.MAX_VALUE else safePos + deltaMs
    } else if (deltaMs == Long.MIN_VALUE) {
        0L
    } else {
        (positionMs.coerceAtLeast(0L) - (-deltaMs)).coerceAtLeast(0L)
    }
}

private fun formatListeningEventLabel(eventType: String): String {
    return when (eventType) {
        ListeningEventType.PLAY.name -> "Played"
        ListeningEventType.PAUSE.name -> "Paused"
        ListeningEventType.SEEK.name -> "Seeked"
        ListeningEventType.CHAPTER_CHANGE.name -> "Chapter change"
        ListeningEventType.AUDIO_MISSING.name -> "Audio missing"
        else -> eventType
    }
}

private fun formatTriggerSourceLabel(triggerSource: String): String {
    return when (triggerSource) {
        ListeningTriggerSource.UI.name -> "Player"
        ListeningTriggerSource.NOTIFICATION.name -> "Notification"
        ListeningTriggerSource.BLUETOOTH.name -> "Bluetooth"
        ListeningTriggerSource.HEADSET_UNPLUG.name -> "Headset unplugged"
        ListeningTriggerSource.AUDIO_FOCUS.name -> "Audio focus"
        ListeningTriggerSource.AUTO_REWIND.name -> "Auto-rewind"
        ListeningTriggerSource.HISTORY_UNDO.name -> "History undo"
        else -> triggerSource
    }
}

private fun formatHistoryTimestamp(timestampMs: Long): String {
    val formatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    return formatter.format(Date(timestampMs.coerceAtLeast(0L)))
}

@Composable
fun MiniPlayerBar(
    book: SavedBookRecord,
    playback: PlaybackUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActiveBook = playback.activeBookId == book.id
    val positionMs = if (isActiveBook) playback.positionMs.coerceAtLeast(0L) else book.currentPositionMs.coerceAtLeast(0L)
    val durationMs = if (isActiveBook && playback.durationMs > 0L) {
        playback.durationMs
    } else {
        bookTotalDurationMs(book)
    }
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val isPlaying = isActiveBook && playback.isPlaying

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPlayer)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            ) {
                BookCoverThumbnail(coverPath = book.coverFilePath, size = 44.dp)
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleSmall.bookText(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (book.author.isNotBlank()) {
                        Text(
                            text = book.author,
                            style = MaterialTheme.typography.bodySmall.bookText(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    book: SavedBookRecord,
    playback: PlaybackUiState,
    settings: AppPreferencesState,
    listeningHistory: List<ListeningEventEntity>,
    matchCoverAccent: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long, ListeningTriggerSource) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onOpenSummaries: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverSeed = remember(book.coverFilePath, matchCoverAccent) {
        if (matchCoverAccent) loadCachedCoverSeedColor(book.coverFilePath) else null
    }
    val isActiveBook = playback.activeBookId == book.id
    val effectivePositionMs = if (isActiveBook) {
        playback.positionMs.coerceAtLeast(0L)
    } else {
        book.currentPositionMs.coerceAtLeast(0L)
    }
    val totalDurationMs = if (isActiveBook && playback.durationMs > 0L) {
        playback.durationMs
    } else {
        bookTotalDurationMs(book)
    }
    val effectiveSpeed = resolveEffectiveSpeed(book.listeningSpeedOverride, settings.defaultListeningSpeed)
    val isPlaying = isActiveBook && playback.isPlaying
    val errorMessage = playback.errorMessage?.takeIf { isActiveBook }
    val jumpSeconds = normalizeJumpSeconds(settings.jumpSeconds)
    val jumpDeltaMs = jumpSeconds.toLong() * 1_000L

    var isDragging by remember(book.id) { mutableStateOf(false) }
    var dragPositionMs by remember(book.id) { mutableLongStateOf(0L) }
    var showSpeedSheet by remember(book.id) { mutableStateOf(false) }
    var showChaptersSheet by remember(book.id) { mutableStateOf(false) }
    var showHistorySheet by remember(book.id) { mutableStateOf(false) }

    val displayPositionMs = if (isDragging) {
        dragPositionMs
    } else if (totalDurationMs > 0L) {
        effectivePositionMs.coerceIn(0L, totalDurationMs)
    } else {
        effectivePositionMs
    }
    val remainingMs = (totalDurationMs - displayPositionMs).coerceAtLeast(0L)
    val currentChapter = resolveChapterIndexForPosition(book.chapters, displayPositionMs)
    val currentChapterLabel = resolvePlayerChapterLabel(
        chapters = book.chapters,
        chapterNumber = currentChapter,
        highestUnlockedChapter = book.highestUnlockedChapter
    )
    val isCurrentChapterLocked = currentChapter > book.highestUnlockedChapter.coerceAtLeast(1)
    val bookHistory = remember(listeningHistory, book.id) {
        listeningHistory.filter { it.bookId == book.id }
    }

    CoverTheme(
        coverAccentColor = coverSeed,
        enabled = matchCoverAccent
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            AuroraBackground()

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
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
                            TextButton(
                                onClick = onOpenSummaries,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Summaries")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        )
                    )
                }
            ) { innerPadding ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(innerPadding)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 28.dp)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))

                    BookCoverThumbnail(
                        coverPath = book.coverFilePath,
                        size = 216.dp
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (book.author.isNotBlank()) {
                            Text(
                                text = book.author,
                                style = MaterialTheme.typography.bodyLarge.bookText(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                if (isCurrentChapterLocked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Locked",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = currentChapterLabel,
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        val sliderFraction = if (totalDurationMs > 0L) {
                            (displayPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val elapsedLabel = formatSpeedAdjustedMs(displayPositionMs, effectiveSpeed)
                        val remainingLabel = "-${formatSpeedAdjustedMs(remainingMs, effectiveSpeed)}"
                        Slider(
                            value = sliderFraction,
                            enabled = totalDurationMs > 0L,
                            onValueChange = { fraction ->
                                isDragging = true
                                dragPositionMs = (fraction * totalDurationMs.toFloat())
                                    .roundToLong()
                                    .coerceIn(0L, totalDurationMs)
                            },
                            onValueChangeFinished = {
                                if (!isDragging) return@Slider
                                val target = dragPositionMs
                                isDragging = false
                                onSeekTo(target, ListeningTriggerSource.UI)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    stateDescription = "$elapsedLabel elapsed, $remainingLabel remaining"
                                }
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = elapsedLabel,
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = remainingLabel,
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = {
                                val target = computePreviousChapterTargetMs(book.chapters, effectivePositionMs)
                                onSeekTo(target, ListeningTriggerSource.UI)
                            },
                            enabled = book.chapters.isNotEmpty(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous chapter",
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledTonalIconButton(
                                onClick = {
                                    val target = computeRelativeSeekTargetMs(
                                        positionMs = effectivePositionMs,
                                        deltaMs = -jumpDeltaMs,
                                        totalDurationMs = totalDurationMs
                                    )
                                    onSeekTo(target, ListeningTriggerSource.UI)
                                },
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastRewind,
                                    contentDescription = "Rewind $jumpSeconds seconds"
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "-${jumpSeconds}s",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val playInteraction = remember { MutableInteractionSource() }
                        FilledIconButton(
                            onClick = onTogglePlayPause,
                            interactionSource = playInteraction,
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(76.dp)
                                .bouncyPress(interactionSource = playInteraction)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledTonalIconButton(
                                onClick = {
                                    val target = computeRelativeSeekTargetMs(
                                        positionMs = effectivePositionMs,
                                        deltaMs = jumpDeltaMs,
                                        totalDurationMs = totalDurationMs
                                    )
                                    onSeekTo(target, ListeningTriggerSource.UI)
                                },
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastForward,
                                    contentDescription = "Forward $jumpSeconds seconds"
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "+${jumpSeconds}s",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = {
                                val target = computeNextChapterTargetMs(
                                    chapters = book.chapters,
                                    positionMs = effectivePositionMs,
                                    totalDurationMs = totalDurationMs
                                )
                                onSeekTo(target, ListeningTriggerSource.UI)
                            },
                            enabled = canSkipToNextChapter(
                                chapters = book.chapters,
                                positionMs = effectivePositionMs,
                                totalDurationMs = totalDurationMs
                            ),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next chapter",
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = { showSpeedSheet = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formatSpeedLabel(effectiveSpeed),
                                style = MaterialTheme.typography.labelLarge.tabular()
                            )
                        }

                        FilledTonalButton(
                            onClick = { showChaptersSheet = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Chapters")
                        }

                        FilledTonalButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("History")
                        }
                    }
                }
            }
        }

        if (showSpeedSheet) {
            ListeningSpeedSheet(
                title = "Listening Speed",
                speed = effectiveSpeed,
                totalDurationSeconds = totalDurationMs.takeIf { it > 0L }?.let { it / 1_000.0 },
                defaultSpeedForReset = settings.defaultListeningSpeed,
                onSpeedChange = onSpeedChanged,
                onDismiss = { showSpeedSheet = false }
            )
        }

        if (showChaptersSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showChaptersSheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                ) {
                    Text(
                        text = "Chapters",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .semantics { heading() }
                    )
                    if (book.chapters.isEmpty()) {
                        Text(
                            text = "No chapters available for this book.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                        ) {
                            itemsIndexed(
                                items = book.chapters,
                                key = { index, chapter -> "${index}_${chapter.startSeconds}" }
                            ) { index, chapter ->
                                val chapterNumber = index + 1
                                val isUnlocked = chapterNumber <= book.highestUnlockedChapter.coerceAtLeast(1)
                                val isCurrent = chapterNumber == currentChapter
                                val label = resolvePlayerChapterLabel(
                                    chapters = book.chapters,
                                    chapterNumber = chapterNumber,
                                    highestUnlockedChapter = book.highestUnlockedChapter
                                )
                                val startMs = (chapter.startSeconds * 1_000.0).roundToLong().coerceAtLeast(0L)
                                val containerColor = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                                val contentColor = if (isCurrent) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = containerColor,
                                    contentColor = contentColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            showChaptersSheet = false
                                            onSeekTo(startMs, ListeningTriggerSource.UI)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                    ) {
                                        if (!isUnlocked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = "Locked",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = "Current chapter",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = formatHms(chapter.startSeconds),
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = contentColor.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showHistorySheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showHistorySheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                ) {
                    Text(
                        text = "Listening History",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .semantics { heading() }
                    )
                    if (bookHistory.isEmpty()) {
                        Text(
                            text = "No listening events yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                        ) {
                            items(
                                items = bookHistory,
                                key = { it.id }
                            ) { event ->
                                val positionSummary = if (event.fromPositionMs != event.toPositionMs) {
                                    "${formatDurationMs(event.fromPositionMs)} → ${formatDurationMs(event.toPositionMs)}"
                                } else {
                                    formatDurationMs(event.fromPositionMs)
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = formatListeningEventLabel(event.eventType),
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = positionSummary,
                                                style = MaterialTheme.typography.labelMedium.tabular(),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "${formatTriggerSourceLabel(event.triggerSource)} • ${formatHistoryTimestamp(event.timestampMs)}",
                                                style = MaterialTheme.typography.bodySmall.tabular(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                showHistorySheet = false
                                                onSeekTo(event.fromPositionMs, ListeningTriggerSource.HISTORY_UNDO)
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Undo to here")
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
}
