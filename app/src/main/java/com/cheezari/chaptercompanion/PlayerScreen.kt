package com.cheezari.chaptercompanion

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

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

internal fun resolvePlayerChapterPillLabel(
    chapterNumber: Int,
    totalChapters: Int
): String {
    val safeChapter = chapterNumber.coerceAtLeast(1)
    return if (totalChapters > 0) "Chapter $safeChapter of $totalChapters" else "Chapter $safeChapter"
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

private enum class PlayerHapticKind {
    PLAY_PAUSE,
    SEEK_STEP,
    CHAPTER_SKIP,
    CHAPTER_TICK,
    SUBTLE_TAP
}

private fun performPlayerHaptic(view: View, kind: PlayerHapticKind) {
    val constant = when (kind) {
        PlayerHapticKind.PLAY_PAUSE -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.VIRTUAL_KEY
        }
        PlayerHapticKind.SEEK_STEP -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) HapticFeedbackConstants.KEYBOARD_TAP
            else HapticFeedbackConstants.VIRTUAL_KEY
        }
        PlayerHapticKind.CHAPTER_SKIP -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.GESTURE_END
            else HapticFeedbackConstants.VIRTUAL_KEY
        }
        PlayerHapticKind.CHAPTER_TICK -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        }
        PlayerHapticKind.SUBTLE_TAP -> HapticFeedbackConstants.CLOCK_TICK
    }
    view.performHapticFeedback(constant)
}

@Composable
internal fun PlayerBackdrop(
    coverSeed: Color?,
    matchCoverAccent: Boolean,
    modifier: Modifier = Modifier
) {
    if (!matchCoverAccent || coverSeed == null) {
        AuroraBackground(modifier = modifier)
        return
    }
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val ambientColor by animateColorAsState(
        targetValue = coverSeed,
        animationSpec = tween(durationMillis = 350),
        label = "player_backdrop_color"
    )
    val topAlpha = if (isDark) 0.24f else 0.22f
    val midAlpha = if (isDark) 0.12f else 0.10f

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = colors.background)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    ambientColor.copy(alpha = topAlpha),
                    ambientColor.copy(alpha = midAlpha),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, size.height * 0.24f),
                radius = size.maxDimension * 0.78f
            )
        )
    }
}

@Composable
private fun CoverArtWithGlow(
    coverPath: String,
    coverSeed: Color?,
    matchCoverAccent: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val glowColor by animateColorAsState(
        targetValue = if (matchCoverAccent && coverSeed != null) {
            coverSeed
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(durationMillis = 350),
        label = "cover_glow_color"
    )
    val coverScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.94f,
        animationSpec = ExpressiveMotion.SmoothSettleSpec,
        label = "cover_play_scale"
    )
    val outerAlpha = if (isDark) 0.42f else 0.34f
    val midAlpha = if (isDark) 0.18f else 0.14f
    val coverShape = RoundedCornerShape(30.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = outerAlpha),
                            glowColor.copy(alpha = midAlpha),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.maxDimension * 1.15f
                    ),
                    radius = size.maxDimension * 1.15f,
                    center = center
                )
            }
            .graphicsLayer {
                scaleX = coverScale
                scaleY = coverScale
            }
    ) {
        Box(
            modifier = Modifier.shadow(
                elevation = 16.dp,
                shape = coverShape,
                ambientColor = glowColor,
                spotColor = glowColor
            )
        ) {
            BookCoverThumbnail(
                coverPath = coverPath,
                size = 224.dp
            )
        }
    }
}

@Composable
fun MiniPlayerBar(
    book: SavedBookRecord,
    playback: PlaybackUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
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
    val miniBarInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .bouncyPress(interactionSource = miniBarInteraction, pressedScale = 0.98f)
            .clickable(interactionSource = miniBarInteraction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onOpenPlayer)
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
                    onClick = {
                        performPlayerHaptic(view, PlayerHapticKind.PLAY_PAUSE)
                        onTogglePlayPause()
                    },
                    interactionSource = playInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .bouncyPress(interactionSource = playInteraction, pressedScale = 0.88f)
                ) {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn()) togetherWith
                                (scaleOut() + fadeOut())
                        },
                        label = "mini_play_pause_icon"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play"
                        )
                    }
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
    onToggleShowUnadjustedTime: () -> Unit,
    onOpenSummaries: () -> Unit,
    onOpenChapterInjector: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverSeed = remember(book.coverFilePath, book.customAccentColor, book.updatedAtMillis, matchCoverAccent) {
        resolveBookCoverSeedColor(book, matchCoverAccent)
    }
    PlayerScreenContent(
        book = book,
        playback = playback,
        settings = settings,
        listeningHistory = listeningHistory,
        coverSeed = coverSeed,
        matchCoverAccent = matchCoverAccent,
        onBack = onBack,
        onTogglePlayPause = onTogglePlayPause,
        onSeekTo = onSeekTo,
        onSpeedChanged = onSpeedChanged,
        onToggleShowUnadjustedTime = onToggleShowUnadjustedTime,
        onOpenSummaries = onOpenSummaries,
        onOpenChapterInjector = onOpenChapterInjector,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PlayerScreenContent(
    book: SavedBookRecord,
    playback: PlaybackUiState,
    settings: AppPreferencesState,
    listeningHistory: List<ListeningEventEntity>,
    coverSeed: Color?,
    matchCoverAccent: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long, ListeningTriggerSource) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onToggleShowUnadjustedTime: () -> Unit,
    onOpenSummaries: () -> Unit,
    onOpenChapterInjector: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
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
    var lastDragChapter by remember(book.id) { mutableIntStateOf(-1) }
    var showSpeedSheet by remember(book.id) { mutableStateOf(false) }
    var showChaptersSheet by remember(book.id) { mutableStateOf(false) }
    var showHistorySheet by remember(book.id) { mutableStateOf(false) }
    var showChapterTime by rememberSaveable(book.id) { mutableStateOf(false) }

    val prevChapterNudge = remember { Animatable(0f) }
    val nextChapterNudge = remember { Animatable(0f) }
    val rewindSpin = remember { Animatable(0f) }
    val forwardSpin = remember { Animatable(0f) }

    val displayPositionMs = if (isDragging) {
        dragPositionMs
    } else if (totalDurationMs > 0L) {
        effectivePositionMs.coerceIn(0L, totalDurationMs)
    } else {
        effectivePositionMs
    }
    val remainingMs = (totalDurationMs - displayPositionMs).coerceAtLeast(0L)
    val currentChapter = resolveChapterIndexForPosition(book.chapters, displayPositionMs)
    val currentChapterPillLabel = resolvePlayerChapterPillLabel(
        chapterNumber = currentChapter,
        totalChapters = book.chapters.size
    )
    val isCurrentChapterLocked = currentChapter > book.highestUnlockedChapter.coerceAtLeast(1)
    val notchFractions = remember(book.chapters, totalDurationMs) {
        computeChapterNotchFractions(book.chapters, totalDurationMs)
    }
    val bookHistory = remember(listeningHistory, book.id) {
        listeningHistory.filter { it.bookId == book.id }
    }

    CoverTheme(
        coverAccentColor = coverSeed,
        enabled = matchCoverAccent
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            PlayerBackdrop(
                coverSeed = coverSeed,
                matchCoverAccent = matchCoverAccent
            )

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                topBar = {
                    TopAppBar(
                        title = {},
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
                                onClick = {
                                    performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                    onOpenChapterInjector()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = "Open Chapter Injector"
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

                    CoverArtWithGlow(
                        coverPath = book.coverFilePath,
                        coverSeed = coverSeed,
                        matchCoverAccent = matchCoverAccent,
                        isPlaying = isPlaying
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            val prevInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = {
                                    performPlayerHaptic(view, PlayerHapticKind.CHAPTER_SKIP)
                                    scope.launch {
                                        prevChapterNudge.animateTo(-6f, animationSpec = tween(durationMillis = 70))
                                        prevChapterNudge.animateTo(0f, animationSpec = ExpressiveMotion.BouncyPressSpec)
                                    }
                                    val target = computePreviousChapterTargetMs(book.chapters, effectivePositionMs)
                                    onSeekTo(target, ListeningTriggerSource.UI)
                                },
                                enabled = book.chapters.isNotEmpty(),
                                interactionSource = prevInteraction,
                                modifier = Modifier
                                    .size(48.dp)
                                    .bouncyPress(interactionSource = prevInteraction, pressedScale = 0.88f)
                                    .graphicsLayer { translationX = prevChapterNudge.value.dp.toPx() }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous chapter",
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            val chapterPillInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                    showChaptersSheet = true
                                },
                                interactionSource = chapterPillInteraction,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .heightIn(min = 48.dp)
                                    .bouncyPress(interactionSource = chapterPillInteraction, pressedScale = 0.96f)
                                    .semantics {
                                        stateDescription = "Tap to open chapters"
                                    }
                            ) {
                                AnimatedContent(
                                    targetState = currentChapterPillLabel to isCurrentChapterLocked,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(durationMillis = 180)) togetherWith
                                            fadeOut(animationSpec = tween(durationMillis = 120))
                                    },
                                    label = "chapter_label_transition"
                                ) { (label, locked) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
                                    ) {
                                        if (locked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = "Locked",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge.tabular(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            val nextInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = {
                                    performPlayerHaptic(view, PlayerHapticKind.CHAPTER_SKIP)
                                    scope.launch {
                                        nextChapterNudge.animateTo(6f, animationSpec = tween(durationMillis = 70))
                                        nextChapterNudge.animateTo(0f, animationSpec = ExpressiveMotion.BouncyPressSpec)
                                    }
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
                                interactionSource = nextInteraction,
                                modifier = Modifier
                                    .size(48.dp)
                                    .bouncyPress(interactionSource = nextInteraction, pressedScale = 0.88f)
                                    .graphicsLayer { translationX = nextChapterNudge.value.dp.toPx() }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next chapter",
                                    modifier = Modifier.size(26.dp)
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
                        val chapterTime = remember(book.chapters, displayPositionMs, totalDurationMs) {
                            computeChapterTimeProgress(book.chapters, displayPositionMs, totalDurationMs)
                        }
                        val showingChapterTime = showChapterTime && chapterTime != null
                        val shownElapsedMs = if (showingChapterTime) chapterTime!!.elapsedMs else displayPositionMs
                        val shownRemainingMs = if (showingChapterTime) chapterTime!!.remainingMs else remainingMs
                        val elapsedLabel = formatSpeedAdjustedMs(shownElapsedMs, effectiveSpeed)
                        val remainingLabel = "-${formatSpeedAdjustedMs(shownRemainingMs, effectiveSpeed)}"
                        val listenedPercent = computeListenedPercent(displayPositionMs, totalDurationMs)
                        val timeScopeLabel = if (showingChapterTime) "chapter" else "book"
                        val unadjustedSummary = remember(displayPositionMs, totalDurationMs, settings.showUnadjustedPlayerTime) {
                            if (settings.showUnadjustedPlayerTime && totalDurationMs > 0L) {
                                formatUnadjustedProgressSummary(displayPositionMs, totalDurationMs)
                            } else {
                                ""
                            }
                        }
                        val sliderStateDesc = buildString {
                            append("$elapsedLabel $timeScopeLabel elapsed, $remainingLabel remaining")
                            if (totalDurationMs > 0L) {
                                append(", $listenedPercent%")
                            }
                            if (unadjustedSummary.isNotEmpty()) {
                                append(", $unadjustedSummary")
                            }
                        }
                        val activeNotchColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                        val inactiveNotchColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)

                        Slider(
                            value = sliderFraction,
                            enabled = totalDurationMs > 0L,
                            onValueChange = { fraction ->
                                val targetMs = (fraction * totalDurationMs.toFloat())
                                    .roundToLong()
                                    .coerceIn(0L, totalDurationMs)
                                val chapterAtTarget = resolveChapterIndexForPosition(book.chapters, targetMs)
                                if (!isDragging) {
                                    isDragging = true
                                    lastDragChapter = chapterAtTarget
                                    performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                } else if (book.chapters.size > 1 && chapterAtTarget != lastDragChapter) {
                                    lastDragChapter = chapterAtTarget
                                    performPlayerHaptic(view, PlayerHapticKind.CHAPTER_TICK)
                                }
                                dragPositionMs = targetMs
                            },
                            onValueChangeFinished = {
                                if (!isDragging) return@Slider
                                val target = dragPositionMs
                                isDragging = false
                                lastDragChapter = -1
                                performPlayerHaptic(view, PlayerHapticKind.SEEK_STEP)
                                onSeekTo(target, ListeningTriggerSource.UI)
                            },
                            track = { sliderState ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    SliderDefaults.Track(
                                        sliderState = sliderState,
                                        enabled = totalDurationMs > 0L
                                    )
                                    if (notchFractions.isNotEmpty()) {
                                        val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
                                        Canvas(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(14.dp)
                                        ) {
                                            val notchWidth = if (notchFractions.size > 40) 1.5.dp.toPx() else 2.dp.toPx()
                                            val notchHeight = 10.dp.toPx()
                                            val top = (size.height - notchHeight) / 2f
                                            val radius = CornerRadius(notchWidth / 2f, notchWidth / 2f)
                                            notchFractions.forEach { fraction ->
                                                val visualFraction = if (isRtl) 1f - fraction else fraction
                                                val x = (visualFraction * size.width) - notchWidth / 2f
                                                val color = if (fraction <= sliderState.value) {
                                                    activeNotchColor
                                                } else {
                                                    inactiveNotchColor
                                                }
                                                drawRoundRect(
                                                    color = color,
                                                    topLeft = Offset(x, top),
                                                    size = Size(notchWidth, notchHeight),
                                                    cornerRadius = radius
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    stateDescription = sliderStateDesc
                                }
                        )

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(
                                            enabled = chapterTime != null,
                                            onClickLabel = if (showingChapterTime) "Switch to book time" else "Switch to chapter time"
                                        ) {
                                            performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                            showChapterTime = !showChapterTime
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    AnimatedContent(
                                        targetState = elapsedLabel,
                                        transitionSpec = {
                                            fadeIn(animationSpec = tween(durationMillis = 150)) togetherWith
                                                fadeOut(animationSpec = tween(durationMillis = 100))
                                        },
                                        label = "elapsed_time_label"
                                    ) { label ->
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                if (totalDurationMs > 0L) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(
                                                onClickLabel = if (settings.showUnadjustedPlayerTime) "Hide 1× timings" else "Show 1× timings"
                                            ) {
                                                performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                                onToggleShowUnadjustedTime()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "$listenedPercent%",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                Box(
                                    contentAlignment = Alignment.CenterEnd,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(
                                            enabled = chapterTime != null,
                                            onClickLabel = if (showingChapterTime) "Switch to book time" else "Switch to chapter time"
                                        ) {
                                            performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                            showChapterTime = !showChapterTime
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    AnimatedContent(
                                        targetState = remainingLabel,
                                        transitionSpec = {
                                            fadeIn(animationSpec = tween(durationMillis = 150)) togetherWith
                                                fadeOut(animationSpec = tween(durationMillis = 100))
                                        },
                                        label = "remaining_time_label"
                                    ) { label ->
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = settings.showUnadjustedPlayerTime && totalDurationMs > 0L,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Text(
                                    text = formatUnadjustedProgressSummary(displayPositionMs, totalDurationMs),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val rewindInteraction = remember { MutableInteractionSource() }
                            FilledTonalIconButton(
                                onClick = {
                                    performPlayerHaptic(view, PlayerHapticKind.SEEK_STEP)
                                    scope.launch {
                                        rewindSpin.animateTo(-24f, animationSpec = tween(durationMillis = 80))
                                        rewindSpin.animateTo(0f, animationSpec = ExpressiveMotion.BouncyPressSpec)
                                    }
                                    val target = computeRelativeSeekTargetMs(
                                        positionMs = effectivePositionMs,
                                        deltaMs = -jumpDeltaMs,
                                        totalDurationMs = totalDurationMs
                                    )
                                    onSeekTo(target, ListeningTriggerSource.UI)
                                },
                                interactionSource = rewindInteraction,
                                modifier = Modifier
                                    .size(56.dp)
                                    .bouncyPress(interactionSource = rewindInteraction, pressedScale = 0.90f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastRewind,
                                    contentDescription = "Rewind $jumpSeconds seconds",
                                    modifier = Modifier.graphicsLayer { rotationZ = rewindSpin.value }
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
                        val playCorner by animateDpAsState(
                            targetValue = if (isPlaying) 22.dp else 38.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "play_pause_corner"
                        )
                        FilledIconButton(
                            onClick = {
                                performPlayerHaptic(view, PlayerHapticKind.PLAY_PAUSE)
                                onTogglePlayPause()
                            },
                            interactionSource = playInteraction,
                            shape = RoundedCornerShape(playCorner),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(76.dp)
                                .bouncyPress(interactionSource = playInteraction, pressedScale = 0.92f)
                        ) {
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn()) togetherWith
                                        (scaleOut() + fadeOut())
                                },
                                label = "play_pause_icon"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val forwardInteraction = remember { MutableInteractionSource() }
                            FilledTonalIconButton(
                                onClick = {
                                    performPlayerHaptic(view, PlayerHapticKind.SEEK_STEP)
                                    scope.launch {
                                        forwardSpin.animateTo(24f, animationSpec = tween(durationMillis = 80))
                                        forwardSpin.animateTo(0f, animationSpec = ExpressiveMotion.BouncyPressSpec)
                                    }
                                    val target = computeRelativeSeekTargetMs(
                                        positionMs = effectivePositionMs,
                                        deltaMs = jumpDeltaMs,
                                        totalDurationMs = totalDurationMs
                                    )
                                    onSeekTo(target, ListeningTriggerSource.UI)
                                },
                                interactionSource = forwardInteraction,
                                modifier = Modifier
                                    .size(56.dp)
                                    .bouncyPress(interactionSource = forwardInteraction, pressedScale = 0.90f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastForward,
                                    contentDescription = "Forward $jumpSeconds seconds",
                                    modifier = Modifier.graphicsLayer { rotationZ = forwardSpin.value }
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "+${jumpSeconds}s",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val speedInteraction = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = {
                                performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                showSpeedSheet = true
                            },
                            interactionSource = speedInteraction,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .bouncyPress(interactionSource = speedInteraction)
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

                        val historyInteraction = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = {
                                performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                showHistorySheet = true
                            },
                            interactionSource = historyInteraction,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .bouncyPress(interactionSource = historyInteraction)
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

                    val summariesCueInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                            onOpenSummaries()
                        },
                        interactionSource = summariesCueInteraction,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .heightIn(min = 40.dp)
                            .bouncyPress(interactionSource = summariesCueInteraction, pressedScale = 0.96f)
                            .semantics {
                                stateDescription = "Swipe up or tap to open summaries"
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Swipe up for Summaries",
                                style = MaterialTheme.typography.labelMedium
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

@Composable
fun UnifiedPlayerSummariesScreen(
    book: SavedBookRecord,
    playback: PlaybackUiState,
    settings: AppPreferencesState,
    listeningHistory: List<ListeningEventEntity>,
    matchCoverAccent: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long, ListeningTriggerSource) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onToggleShowUnadjustedTime: () -> Unit,
    onLinkAudioFile: (bookId: String) -> Unit,
    onSyncSummariesChanged: (bookId: String, enabled: Boolean) -> Unit,
    onMatchSummaryToPlayback: (bookId: String) -> Unit,
    onGenerateSummary: (bookId: String) -> Unit,
    onSummaryChanged: (bookId: String, summary: String) -> Unit,
    onCopySummaryPrompt: (title: String, author: String) -> Unit,
    onReadClipboard: () -> String?,
    onBookmarkChanged: (bookId: String, chapter: Int) -> Unit,
    onUpdateMetadata: (bookId: String, title: String, author: String, customAccentColor: Int?) -> Unit,
    onPickBookCover: (bookId: String) -> Unit,
    onFetchBookCover: (bookId: String) -> Unit,
    onClearBookCover: (bookId: String) -> Unit,
    onRescanAudioMetadata: (bookId: String) -> Unit,
    onOpenChapterInjector: (bookId: String) -> Unit,
    onToggleBookRead: (bookId: String, isRead: Boolean) -> Unit,
    onDeleteBook: (bookId: String) -> Unit,
    snackbarHost: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(initialPage = 0) { 2 }
    val scope = rememberCoroutineScope()
    val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapPositionalThreshold = 0.25f
    )

    // ux: intercept Back on the Summaries page so listeners return to Playback before Library
    BackHandler(enabled = pagerState.currentPage == 1) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    VerticalPager(
        state = pagerState,
        flingBehavior = flingBehavior,
        beyondViewportPageCount = 1,
        modifier = modifier.fillMaxSize()
    ) { page ->
        if (page == 0) {
            PlayerScreen(
                book = book,
                playback = playback,
                settings = settings,
                listeningHistory = listeningHistory,
                matchCoverAccent = matchCoverAccent,
                onBack = onBack,
                onTogglePlayPause = onTogglePlayPause,
                onSeekTo = onSeekTo,
                onSpeedChanged = onSpeedChanged,
                onToggleShowUnadjustedTime = onToggleShowUnadjustedTime,
                onOpenSummaries = {
                    scope.launch { pagerState.animateScrollToPage(1) }
                },
                onOpenChapterInjector = { onOpenChapterInjector(book.id) }
            )
        } else {
            BookScreen(
                book = book,
                defaultListeningSpeed = settings.defaultListeningSpeed,
                matchCoverAccent = matchCoverAccent,
                isBusy = isBusy,
                onBack = onBack,
                onPlay = {
                    scope.launch { pagerState.animateScrollToPage(0) }
                },
                onLinkAudioFile = onLinkAudioFile,
                onSyncSummariesChanged = onSyncSummariesChanged,
                onMatchSummaryToPlayback = onMatchSummaryToPlayback,
                onGenerateSummary = onGenerateSummary,
                onSummaryChanged = onSummaryChanged,
                onCopySummaryPrompt = onCopySummaryPrompt,
                onReadClipboard = onReadClipboard,
                onBookmarkChanged = onBookmarkChanged,
                onSpeedChanged = { _, newSpeed -> onSpeedChanged(newSpeed) },
                onUpdateMetadata = onUpdateMetadata,
                onPickBookCover = onPickBookCover,
                onFetchBookCover = onFetchBookCover,
                onClearBookCover = onClearBookCover,
                onRescanAudioMetadata = onRescanAudioMetadata,
                onOpenChapterInjector = onOpenChapterInjector,
                onToggleBookRead = onToggleBookRead,
                onDeleteBook = onDeleteBook,
                onReturnToPlayer = {
                    scope.launch { pagerState.animateScrollToPage(0) }
                },
                snackbarHost = snackbarHost
            )
        }
    }
}

private fun previewPlayerBook(): SavedBookRecord {
    val chapters = (1..10).map { index ->
        FinalChapter(
            startSeconds = (index - 1) * 5_820.0,
            title = "Chapter $index",
            durationSeconds = 5_820.0
        )
    }
    return SavedBookRecord(
        id = "preview-book",
        title = "Project Hail Mary",
        author = "Andy Weir",
        totalDurationSeconds = 58_200.0,
        lastListenedChapter = 3,
        highestUnlockedChapter = 4,
        listeningSpeedOverride = 1.5f,
        currentPositionMs = 12_600_000L,
        audioState = AUDIO_STATE_PLAYABLE,
        chapters = chapters
    )
}

private fun previewPlaybackState(isPlaying: Boolean): PlaybackUiState {
    return PlaybackUiState(
        activeBookId = "preview-book",
        isPlaying = isPlaying,
        positionMs = 12_600_000L,
        durationMs = 58_200_000L,
        speed = 1.5f
    )
}

@PreviewLightDark
@Composable
private fun PlayerScreenYellowCoverPreview() {
    AbcdTheme {
        Surface {
            PlayerScreenContent(
                book = previewPlayerBook(),
                playback = previewPlaybackState(isPlaying = true),
                settings = AppPreferencesState(showUnadjustedPlayerTime = true),
                listeningHistory = emptyList(),
                coverSeed = Color(0xFFF4D03F),
                matchCoverAccent = true,
                onBack = {},
                onTogglePlayPause = {},
                onSeekTo = { _, _ -> },
                onSpeedChanged = {},
                onToggleShowUnadjustedTime = {},
                onOpenSummaries = {},
                onOpenChapterInjector = {}
            )
        }
    }
}
