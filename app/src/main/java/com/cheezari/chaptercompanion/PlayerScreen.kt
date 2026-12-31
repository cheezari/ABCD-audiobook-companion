package com.cheezari.chaptercompanion

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun resolvePlayerChapterLabel(
    chapters: List<FinalChapter>,
    chapterNumber: Int,
    highestUnlockedChapter: Int
): String {
    val safeChapter = chapterNumber.coerceAtLeast(1)
    val safeHighest = highestUnlockedChapter.coerceAtLeast(0)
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
    verticalFocusFraction: Float,
    intensity: Float,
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
    val clampedIntensity = clampAccentIntensity(intensity)
    val clampedFocus = verticalFocusFraction.coerceIn(0.08f, 0.36f)
    val intensityFactor = 0.75f + 0.25f * (clampedFocus / 0.24f).coerceIn(0f, 1f)
    val topAlpha = ((if (isDark) 0.24f else 0.22f) * intensityFactor * clampedIntensity).coerceIn(0f, 0.55f)
    val midAlpha = ((if (isDark) 0.12f else 0.10f) * intensityFactor * clampedIntensity).coerceIn(0f, 0.30f)

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = colors.background)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    ambientColor.copy(alpha = topAlpha),
                    ambientColor.copy(alpha = midAlpha),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, size.height * clampedFocus),
                radius = size.maxDimension * 0.78f
            )
        )
    }
}

@Composable
private fun SegmentedChapterProgressBar(
    chapters: List<FinalChapter>,
    positionMs: Long,
    totalDurationMs: Long,
    activeChapterIndex: Int,
    isDragging: Boolean,
    enabled: Boolean,
    stateDescriptionText: String,
    onDragStart: (Long) -> Unit,
    onDragUpdate: (Long) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onTapSeek: (Long) -> Unit,
    onAccessibilitySeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val segments = remember(chapters, totalDurationMs) {
        computeChapterBarSegments(chapters, totalDurationMs)
    }
    val activeSegmentIndex = activeChapterIndex.coerceIn(0, (segments.size - 1).coerceAtLeast(0))
    val prominenceMap = remember(segments.size) {
        mutableStateMapOf<Int, Animatable<Float, AnimationVector1D>>().apply {
            if (segments.isNotEmpty()) {
                put(activeSegmentIndex, Animatable(1f))
            }
        }
    }

    LaunchedEffect(activeSegmentIndex, segments.size) {
        if (segments.isEmpty()) return@LaunchedEffect
        val activeAnim = prominenceMap.getOrPut(activeSegmentIndex) { Animatable(0f) }
        launch {
            activeAnim.animateTo(1f, animationSpec = ExpressiveMotion.SmoothSettleSpec)
        }
        val inactiveKeys = prominenceMap.keys.filter { it != activeSegmentIndex }
        inactiveKeys.forEach { key ->
            val anim = prominenceMap[key] ?: return@forEach
            launch {
                anim.animateTo(0f, animationSpec = ExpressiveMotion.SmoothSettleSpec)
                if (activeSegmentIndex != key && anim.value <= 0.001f) {
                    prominenceMap.remove(key)
                }
            }
        }
    }

    val activeBarHeight by animateDpAsState(
        targetValue = if (isDragging) 13.dp else 11.dp,
        animationSpec = if (isDragging) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "active_chapter_bar_height"
    )
    val handleHeight by animateDpAsState(
        targetValue = if (isDragging) 24.dp else 18.dp,
        animationSpec = if (isDragging) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "chapter_bar_handle_height"
    )
    val handleWidth by animateDpAsState(
        targetValue = if (isDragging) 4.5.dp else 4.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "chapter_bar_handle_width"
    )

    val preferredGapDp = when {
        segments.size <= 12 -> 4.dp
        segments.size <= 25 -> 3.dp
        segments.size <= 45 -> 2.dp
        else -> 1.5.dp
    }
    val inactiveBarHeight = 6.dp
    val minSegmentWidth = 4.dp
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sliderFraction = if (totalDurationMs > 0L) {
        (positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val colors = MaterialTheme.colorScheme
    val inactiveTrackColor = colors.onSurface.copy(alpha = 0.16f)
    val activeTrackColor = colors.primary.copy(alpha = 0.28f)
    val inactiveFillColor = colors.primary.copy(alpha = 0.52f)
    val activeFillColor = colors.primary
    val handleOutlineColor = colors.background.copy(alpha = 0.85f)

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                stateDescription = stateDescriptionText
                progressBarRangeInfo = ProgressBarRangeInfo(sliderFraction, 0f..1f)
                setProgress { target ->
                    if (!enabled || totalDurationMs <= 0L) {
                        false
                    } else {
                        onAccessibilitySeek(target.coerceIn(0f, 1f))
                        true
                    }
                }
            }
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val preferredGapPx = with(density) { preferredGapDp.toPx() }
        val minSegmentWidthPx = with(density) { minSegmentWidth.toPx() }
        val rects = remember(segments, totalWidthPx, preferredGapPx, minSegmentWidthPx) {
            layoutChapterBarRects(
                segments = segments,
                totalWidthPx = totalWidthPx,
                preferredGapPx = preferredGapPx,
                minSegmentWidthPx = minSegmentWidthPx
            )
        }

        val gestureModifier = if (enabled && totalDurationMs > 0L && rects.isNotEmpty()) {
            Modifier
                .pointerInput(rects, totalWidthPx, totalDurationMs, isRtl) {
                    detectTapGestures { offset ->
                        val targetMs = mapChapterBarXToPositionMs(
                            xPx = offset.x,
                            rects = rects,
                            totalWidthPx = totalWidthPx,
                            totalDurationMs = totalDurationMs,
                            isRtl = isRtl
                        )
                        onTapSeek(targetMs)
                    }
                }
                .pointerInput(rects, totalWidthPx, totalDurationMs, isRtl) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            val targetMs = mapChapterBarXToPositionMs(
                                xPx = startOffset.x,
                                rects = rects,
                                totalWidthPx = totalWidthPx,
                                totalDurationMs = totalDurationMs,
                                isRtl = isRtl
                            )
                            onDragStart(targetMs)
                        },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragCancel() },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val targetMs = mapChapterBarXToPositionMs(
                                xPx = change.position.x,
                                rects = rects,
                                totalWidthPx = totalWidthPx,
                                totalDurationMs = totalDurationMs,
                                isRtl = isRtl
                            )
                            onDragUpdate(targetMs)
                        }
                    )
                }
        } else {
            Modifier
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            val centerY = size.height / 2f
            val baseHeightPx = inactiveBarHeight.toPx()
            val activeHeightPx = activeBarHeight.toPx()

            if (rects.isEmpty()) {
                val radius = CornerRadius(baseHeightPx / 2f, baseHeightPx / 2f)
                drawRoundRect(
                    color = inactiveTrackColor,
                    topLeft = Offset(0f, centerY - baseHeightPx / 2f),
                    size = Size(size.width, baseHeightPx),
                    cornerRadius = radius
                )
                return@Canvas
            }

            rects.forEachIndexed { index, rect ->
                val rawProminence = prominenceMap[index]?.value ?: if (index == activeSegmentIndex) 1f else 0f
                val prominence = rawProminence.coerceIn(0f, 1f)
                val barHeight = baseHeightPx + (activeHeightPx - baseHeightPx) * prominence
                val barWidth = (rect.rightPx - rect.leftPx).coerceAtLeast(0f)
                if (barWidth <= 0f) return@forEachIndexed

                val drawLeft = if (isRtl) size.width - rect.rightPx else rect.leftPx
                val drawTop = centerY - barHeight / 2f
                val cornerPx = minOf(barHeight / 2f, barWidth / 2f)
                val trackColor = lerp(inactiveTrackColor, activeTrackColor, prominence)
                val fillColor = lerp(inactiveFillColor, activeFillColor, prominence)
                val fillFraction = when {
                    positionMs >= rect.endMs -> 1f
                    positionMs <= rect.startMs -> 0f
                    rect.endMs > rect.startMs -> {
                        ((positionMs - rect.startMs).toDouble() / (rect.endMs - rect.startMs).toDouble())
                            .toFloat()
                            .coerceIn(0f, 1f)
                    }
                    else -> 0f
                }

                val segmentPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = drawLeft,
                            top = drawTop,
                            right = drawLeft + barWidth,
                            bottom = drawTop + barHeight,
                            cornerRadius = CornerRadius(cornerPx, cornerPx)
                        )
                    )
                }

                clipPath(segmentPath) {
                    drawRect(
                        color = trackColor,
                        topLeft = Offset(drawLeft, drawTop),
                        size = Size(barWidth, barHeight)
                    )
                    if (fillFraction > 0f) {
                        val fillWidth = barWidth * fillFraction
                        val fillLeft = if (isRtl) drawLeft + (barWidth - fillWidth) else drawLeft
                        drawRect(
                            color = fillColor,
                            topLeft = Offset(fillLeft, drawTop),
                            size = Size(fillWidth, barHeight)
                        )
                    }
                }
            }

            if (enabled && totalDurationMs > 0L) {
                val playheadX = computeChapterBarPlayheadX(
                    positionMs = positionMs,
                    rects = rects,
                    totalWidthPx = size.width,
                    isRtl = isRtl
                )
                val handleWPx = handleWidth.toPx()
                val handleHPx = handleHeight.toPx()
                val outlinePad = 1.5.dp.toPx()
                val outerW = handleWPx + outlinePad * 2f
                val outerH = handleHPx + outlinePad * 2f

                drawRoundRect(
                    color = handleOutlineColor,
                    topLeft = Offset(playheadX - outerW / 2f, centerY - outerH / 2f),
                    size = Size(outerW, outerH),
                    cornerRadius = CornerRadius(outerW / 2f, outerW / 2f)
                )
                drawRoundRect(
                    color = activeFillColor,
                    topLeft = Offset(playheadX - handleWPx / 2f, centerY - handleHPx / 2f),
                    size = Size(handleWPx, handleHPx),
                    cornerRadius = CornerRadius(handleWPx / 2f, handleWPx / 2f)
                )
            }
        }
    }
}

@Composable
private fun PlayerDragHandlePill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 72.dp, height = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "Swipe down to return to Library"
            }
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    shape = CircleShape
                )
        )
    }
}

@Composable
private fun CoverArtWithGlow(
    coverPath: String,
    refreshKey: Long,
    coverSeed: Color?,
    matchCoverAccent: Boolean,
    isPlaying: Boolean,
    intensity: Float,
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
    val clampedIntensity = clampAccentIntensity(intensity)
    val outerAlpha = ((if (isDark) 0.42f else 0.34f) * clampedIntensity).coerceIn(0f, 0.78f)
    val midAlpha = ((if (isDark) 0.18f else 0.14f) * clampedIntensity).coerceIn(0f, 0.40f)
    val shadowElevation = (16f * clampedIntensity.coerceAtMost(1.5f)).dp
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
                elevation = shadowElevation,
                shape = coverShape,
                ambientColor = glowColor,
                spotColor = glowColor
            )
        ) {
            BookCoverThumbnail(
                coverPath = coverPath,
                refreshKey = refreshKey,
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
                BookCoverThumbnail(
                    coverPath = book.coverFilePath,
                    refreshKey = book.updatedAtMillis,
                    size = 44.dp
                )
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
    showChrome: Boolean,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long, ListeningTriggerSource) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onToggleShowUnadjustedTime: () -> Unit,
    onOpenSummaries: () -> Unit,
    onOpenChapterInjector: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverSeed = rememberBookCoverSeedColor(book, matchCoverAccent)
    PlayerScreenContent(
        book = book,
        playback = playback,
        settings = settings,
        listeningHistory = listeningHistory,
        coverSeed = coverSeed,
        matchCoverAccent = matchCoverAccent,
        showChrome = showChrome,
        bottomContentPadding = bottomContentPadding,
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
    showChrome: Boolean,
    bottomContentPadding: Dp,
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
    val isCurrentChapterLocked = currentChapter > book.highestUnlockedChapter.coerceAtLeast(0)
    val bookHistory = remember(listeningHistory, book.id) {
        listeningHistory.filter { it.bookId == book.id }
    }

    val playerBody: @Composable (Modifier) -> Unit = { contentModifier ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = contentModifier
        ) {
                    Spacer(modifier = Modifier.height(4.dp))

                    CoverArtWithGlow(
                        coverPath = book.coverFilePath,
                        refreshKey = book.updatedAtMillis,
                        coverSeed = coverSeed,
                        matchCoverAccent = matchCoverAccent,
                        isPlaying = isPlaying,
                        intensity = book.accentIntensity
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
                        val chapterTime = remember(book.chapters, displayPositionMs, totalDurationMs) {
                            computeChapterTimeProgress(book.chapters, displayPositionMs, totalDurationMs)
                        }
                        val bookElapsedLabel = formatSpeedAdjustedMs(displayPositionMs, effectiveSpeed)
                        val bookRemainingLabel = "-${formatSpeedAdjustedMs(remainingMs, effectiveSpeed)}"
                        val chapterElapsedLabel = chapterTime?.let { formatSpeedAdjustedMs(it.elapsedMs, effectiveSpeed) }
                        val chapterRemainingLabel = chapterTime?.let { "-${formatSpeedAdjustedMs(it.remainingMs, effectiveSpeed)}" }
                        val listenedPercent = computeListenedPercent(displayPositionMs, totalDurationMs)
                        val unadjustedLines = remember(displayPositionMs, totalDurationMs, chapterTime, settings.showUnadjustedPlayerTime) {
                            if (settings.showUnadjustedPlayerTime) {
                                formatUnadjustedPlayerTimeLines(displayPositionMs, totalDurationMs, chapterTime)
                            } else {
                                null
                            }
                        }
                        val barStateDesc = buildString {
                            if (chapterElapsedLabel != null && chapterRemainingLabel != null) {
                                append("Chapter $chapterElapsedLabel elapsed, $chapterRemainingLabel remaining. ")
                            }
                            append("Book $bookElapsedLabel elapsed, $bookRemainingLabel remaining")
                            if (totalDurationMs > 0L) {
                                append(", $listenedPercent%")
                            }
                            if (unadjustedLines != null) {
                                if (unadjustedLines.chapterLine != null) {
                                    append(", ${unadjustedLines.chapterLine}")
                                }
                                append(", ${unadjustedLines.bookLine}")
                            }
                        }

                        if (chapterElapsedLabel != null && chapterRemainingLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp)
                            ) {
                                Text(
                                    text = chapterElapsedLabel,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.semantics {
                                        contentDescription = "Chapter elapsed $chapterElapsedLabel"
                                    }
                                )
                                Text(
                                    text = chapterRemainingLabel,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.semantics {
                                        contentDescription = "Chapter remaining $chapterRemainingLabel"
                                    }
                                )
                            }
                        }

                        SegmentedChapterProgressBar(
                            chapters = book.chapters,
                            positionMs = displayPositionMs,
                            totalDurationMs = totalDurationMs,
                            activeChapterIndex = (currentChapter - 1).coerceAtLeast(0),
                            isDragging = isDragging,
                            enabled = totalDurationMs > 0L,
                            stateDescriptionText = barStateDesc,
                            onDragStart = { targetMs ->
                                val chapterAtTarget = resolveChapterIndexForPosition(book.chapters, targetMs)
                                isDragging = true
                                lastDragChapter = chapterAtTarget
                                dragPositionMs = targetMs
                                performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                            },
                            onDragUpdate = { targetMs ->
                                val chapterAtTarget = resolveChapterIndexForPosition(book.chapters, targetMs)
                                if (book.chapters.size > 1 && chapterAtTarget != lastDragChapter) {
                                    lastDragChapter = chapterAtTarget
                                    performPlayerHaptic(view, PlayerHapticKind.CHAPTER_TICK)
                                }
                                dragPositionMs = targetMs
                            },
                            onDragEnd = {
                                if (!isDragging) return@SegmentedChapterProgressBar
                                val target = dragPositionMs
                                isDragging = false
                                lastDragChapter = -1
                                performPlayerHaptic(view, PlayerHapticKind.SEEK_STEP)
                                onSeekTo(target, ListeningTriggerSource.UI)
                            },
                            onDragCancel = {
                                isDragging = false
                                lastDragChapter = -1
                            },
                            onTapSeek = { targetMs ->
                                performPlayerHaptic(view, PlayerHapticKind.SEEK_STEP)
                                onSeekTo(targetMs, ListeningTriggerSource.UI)
                            },
                            onAccessibilitySeek = { fraction ->
                                val targetMs = (fraction * totalDurationMs.toFloat())
                                    .roundToLong()
                                    .coerceIn(0L, totalDurationMs)
                                onSeekTo(targetMs, ListeningTriggerSource.UI)
                            }
                        )

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp)
                            ) {
                                Text(
                                    text = bookElapsedLabel,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics {
                                            contentDescription = "Book elapsed $bookElapsedLabel"
                                        }
                                )

                                if (totalDurationMs > 0L) {
                                    val percentPillColor by animateColorAsState(
                                        targetValue = if (settings.showUnadjustedPlayerTime) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            Color.Transparent
                                        },
                                        animationSpec = tween(durationMillis = 180),
                                        label = "percent_pill_color"
                                    )
                                    val percentInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .bouncyPress(interactionSource = percentInteraction, pressedScale = 0.94f)
                                            .clip(CircleShape)
                                            .background(percentPillColor)
                                            .clickable(
                                                interactionSource = percentInteraction,
                                                indication = androidx.compose.foundation.LocalIndication.current,
                                                onClickLabel = if (settings.showUnadjustedPlayerTime) {
                                                    "Hide 1× timings"
                                                } else {
                                                    "Show 1× timings"
                                                }
                                            ) {
                                                performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                                onToggleShowUnadjustedTime()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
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

                                Text(
                                    text = bookRemainingLabel,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics {
                                            contentDescription = "Book remaining $bookRemainingLabel"
                                        }
                                )
                            }
                            AnimatedVisibility(
                                visible = unadjustedLines != null,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                if (unadjustedLines != null) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp)
                                    ) {
                                        Text(
                                            text = unadjustedLines.bookLine,
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                        if (unadjustedLines.chapterLine != null) {
                                            Text(
                                                text = unadjustedLines.chapterLine,
                                                style = MaterialTheme.typography.labelMedium.tabular(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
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

    val playerSheets: @Composable () -> Unit = {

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
                                val isUnlocked = chapterNumber <= book.highestUnlockedChapter.coerceAtLeast(0)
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

    if (showChrome) {
        CoverTheme(
            coverAccentColor = coverSeed,
            enabled = matchCoverAccent,
            intensity = book.accentIntensity
        ) {
            Box(modifier = modifier.fillMaxSize()) {
                PlayerBackdrop(
                    coverSeed = coverSeed,
                    matchCoverAccent = matchCoverAccent,
                    verticalFocusFraction = 0.24f,
                    intensity = book.accentIntensity
                )

                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                Box(modifier = Modifier.size(48.dp))
                            },
                            title = {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    PlayerDragHandlePill(onClick = onBack)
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
                    playerBody(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(innerPadding)
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 28.dp)
                    )
                }
            }
            playerSheets()
        }
    } else {
        playerBody(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = bottomContentPadding + 28.dp)
        )
        playerSheets()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedPlayerSummariesScreen(
    book: SavedBookRecord,
    playback: PlaybackUiState,
    settings: AppPreferencesState,
    listeningHistory: List<ListeningEventEntity>,
    matchCoverAccent: Boolean,
    isBusy: Boolean,
    openLibraryChoices: List<OpenLibraryCoverCandidate>,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long, ListeningTriggerSource) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onToggleShowUnadjustedTime: () -> Unit,
    onLinkAudioFile: (bookId: String) -> Unit,
    onSyncSummariesChanged: (bookId: String, enabled: Boolean) -> Unit,
    onSummaryOffsetChanged: (bookId: String, offset: Int) -> Unit,
    onMatchSummaryToPlayback: (bookId: String) -> Unit,
    onGenerateSummary: (bookId: String) -> Unit,
    onSummaryChanged: (bookId: String, summary: String) -> Unit,
    onCopySummaryPrompt: (title: String, author: String) -> Unit,
    onReadClipboard: () -> String?,
    onBookmarkChanged: (bookId: String, chapter: Int) -> Unit,
    onPreviewAccent: (bookId: String, customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onCommitAccent: (bookId: String, customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onUpdateMetadata: (bookId: String, title: String, author: String, customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onPickBookCover: (bookId: String) -> Unit,
    onPasteBookCover: (bookId: String) -> Unit,
    onFetchBookCover: (bookId: String, title: String, author: String) -> Unit,
    onSelectOpenLibraryCover: (bookId: String, candidate: OpenLibraryCoverCandidate) -> Unit,
    onDismissOpenLibraryChoices: () -> Unit,
    onResetBookCover: (bookId: String) -> Unit,
    onRescanAudioMetadata: (bookId: String) -> Unit,
    onOpenChapterInjector: (bookId: String) -> Unit,
    onToggleBookRead: (bookId: String, isRead: Boolean) -> Unit,
    onDeleteBook: (bookId: String) -> Unit,
    snackbarHost: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val pagerState = rememberPagerState(initialPage = 0) { 2 }
    val scope = rememberCoroutineScope()
    val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapPositionalThreshold = 0.25f
    )
    val coverSeed = rememberBookCoverSeedColor(book, matchCoverAccent)

    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var openActionsTrigger by remember(book.id) { mutableIntStateOf(0) }

    val dismissThresholdPx = with(density) { 120.dp.toPx() }
    val dismissVelocityThresholdPx = with(density) { 900.dp.toPx() }
    val maxDragPx = with(density) { 360.dp.toPx() }

    val finishDismissDrag: (Float) -> Unit = { velocityY ->
        if (!isDismissing) {
            if (
                shouldDismissPlayerOnSwipeDown(
                    dragOffsetPx = dragOffsetPx,
                    velocityYPxPerSec = velocityY,
                    distanceThresholdPx = dismissThresholdPx,
                    velocityThresholdPxPerSec = dismissVelocityThresholdPx
                )
            ) {
                isDismissing = true
                performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                // ux: keep dragOffsetPx in place so the screen exits smoothly without snapping back
                onBack()
            } else {
                val startOffset = dragOffsetPx
                settleJob?.cancel()
                settleJob = scope.launch {
                    val anim = Animatable(startOffset)
                    anim.animateTo(0f, animationSpec = ExpressiveMotion.SmoothSettleSpec) {
                        dragOffsetPx = value
                    }
                }
            }
        }
    }

    val nestedScrollConnection = remember(pagerState, maxDragPx, dismissThresholdPx, dismissVelocityThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || isDismissing) return Offset.Zero
                if (dragOffsetPx > 0f && available.y != 0f) {
                    settleJob?.cancel()
                    val next = (dragOffsetPx + available.y).coerceIn(0f, maxDragPx)
                    val consumedY = next - dragOffsetPx
                    dragOffsetPx = next
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput || isDismissing) return Offset.Zero
                // guard: require settledPage == 0 so a fast downward swipe from Summaries stops at Player
                val atPlayerTop = pagerState.settledPage == 0 &&
                    pagerState.currentPage == 0 &&
                    pagerState.currentPageOffsetFraction <= 0.001f
                if (atPlayerTop && available.y > 0f) {
                    settleJob?.cancel()
                    val next = (dragOffsetPx + available.y).coerceIn(0f, maxDragPx)
                    val consumedY = next - dragOffsetPx
                    dragOffsetPx = next
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetPx > 0f) {
                    finishDismissDrag(available.y)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetPx > 0f && !isDismissing) {
                    finishDismissDrag(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    val pagerProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
    val playerChromeAlpha = (1f - pagerProgress * 2f).coerceIn(0f, 1f)
    val summariesChromeAlpha = ((pagerProgress - 0.5f) * 2f).coerceIn(0f, 1f)
    val dismissFraction = (dragOffsetPx / maxDragPx).coerceIn(0f, 1f)

    // ux: intercept Back on the Summaries page so listeners return to Playback before Library
    BackHandler(enabled = pagerState.currentPage == 1) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    CoverTheme(
        coverAccentColor = coverSeed,
        enabled = matchCoverAccent,
        intensity = book.accentIntensity
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .graphicsLayer {
                    translationY = dragOffsetPx
                    val scale = 1f - 0.04f * dismissFraction
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - 0.25f * dismissFraction
                }
        ) {
            PlayerBackdrop(
                coverSeed = coverSeed,
                matchCoverAccent = matchCoverAccent,
                verticalFocusFraction = 0.24f - 0.10f * pagerProgress,
                intensity = book.accentIntensity
            )

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                snackbarHost = snackbarHost,
                topBar = {
                    val topBarDragModifier = Modifier.pointerInput(pagerState, maxDragPx) {
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                                settleJob?.cancel()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                val atPlayer = pagerState.settledPage == 0 && pagerState.currentPage == 0
                                if (!atPlayer || isDismissing) return@detectVerticalDragGestures
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                if (dragAmount > 0f || dragOffsetPx > 0f) {
                                    change.consume()
                                    dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxDragPx)
                                }
                            },
                            onDragEnd = {
                                if (dragOffsetPx > 0f) {
                                    finishDismissDrag(velocityTracker.calculateVelocity().y)
                                }
                            },
                            onDragCancel = {
                                if (dragOffsetPx > 0f) {
                                    finishDismissDrag(0f)
                                }
                            }
                        )
                    }

                    TopAppBar(
                        modifier = topBarDragModifier,
                        navigationIcon = {
                            Box(modifier = Modifier.size(48.dp)) {
                                if (summariesChromeAlpha > 0.01f) {
                                    BouncyIconButton(
                                        onClick = onBack,
                                        enabled = summariesChromeAlpha > 0.5f,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .graphicsLayer { alpha = summariesChromeAlpha }
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back to Library"
                                        )
                                    }
                                }
                            }
                        },
                        title = {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (playerChromeAlpha > 0.01f) {
                                    PlayerDragHandlePill(
                                        onClick = onBack,
                                        modifier = Modifier.graphicsLayer { alpha = playerChromeAlpha }
                                    )
                                }
                                if (summariesChromeAlpha > 0.01f) {
                                    val playerPillInteraction = remember { MutableInteractionSource() }
                                    Surface(
                                        onClick = {
                                            scope.launch { pagerState.animateScrollToPage(0) }
                                        },
                                        enabled = summariesChromeAlpha > 0.5f,
                                        interactionSource = playerPillInteraction,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .graphicsLayer { alpha = summariesChromeAlpha }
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
                                                text = "Swipe down for player",
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        actions = {
                            Box(modifier = Modifier.size(48.dp)) {
                                if (playerChromeAlpha > 0.01f) {
                                    BouncyIconButton(
                                        onClick = {
                                            performPlayerHaptic(view, PlayerHapticKind.SUBTLE_TAP)
                                            onOpenChapterInjector(book.id)
                                        },
                                        enabled = playerChromeAlpha > 0.5f,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .graphicsLayer { alpha = playerChromeAlpha }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = "Open Chapter Injector"
                                        )
                                    }
                                }
                                if (summariesChromeAlpha > 0.01f) {
                                    BouncyIconButton(
                                        onClick = { openActionsTrigger++ },
                                        enabled = summariesChromeAlpha > 0.5f,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .graphicsLayer { alpha = summariesChromeAlpha }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "Book actions"
                                        )
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        )
                    )
                }
            ) { innerPadding ->
                VerticalPager(
                    state = pagerState,
                    flingBehavior = flingBehavior,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) { page ->
                    if (page == 0) {
                        PlayerScreen(
                            book = book,
                            playback = playback,
                            settings = settings,
                            listeningHistory = listeningHistory,
                            matchCoverAccent = matchCoverAccent,
                            showChrome = false,
                            bottomContentPadding = innerPadding.calculateBottomPadding(),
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
                            openLibraryChoices = openLibraryChoices,
                            onBack = onBack,
                            onLinkAudioFile = onLinkAudioFile,
                            onSyncSummariesChanged = onSyncSummariesChanged,
                            onSummaryOffsetChanged = onSummaryOffsetChanged,
                            onMatchSummaryToPlayback = onMatchSummaryToPlayback,
                            onGenerateSummary = onGenerateSummary,
                            onSummaryChanged = onSummaryChanged,
                            onCopySummaryPrompt = onCopySummaryPrompt,
                            onReadClipboard = onReadClipboard,
                            onBookmarkChanged = onBookmarkChanged,
                            onSpeedChanged = { _, newSpeed -> onSpeedChanged(newSpeed) },
                            onPreviewAccent = onPreviewAccent,
                            onCommitAccent = onCommitAccent,
                            onUpdateMetadata = onUpdateMetadata,
                            onPickBookCover = onPickBookCover,
                            onPasteBookCover = onPasteBookCover,
                            onFetchBookCover = onFetchBookCover,
                            onSelectOpenLibraryCover = onSelectOpenLibraryCover,
                            onDismissOpenLibraryChoices = onDismissOpenLibraryChoices,
                            onResetBookCover = onResetBookCover,
                            onRescanAudioMetadata = onRescanAudioMetadata,
                            onOpenChapterInjector = onOpenChapterInjector,
                            onToggleBookRead = onToggleBookRead,
                            onDeleteBook = onDeleteBook,
                            onReturnToPlayer = {
                                scope.launch { pagerState.animateScrollToPage(0) }
                            },
                            showChrome = false,
                            bottomContentPadding = innerPadding.calculateBottomPadding(),
                            openActionsTrigger = openActionsTrigger,
                            snackbarHost = snackbarHost
                        )
                    }
                }
            }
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
                showChrome = true,
                bottomContentPadding = 0.dp,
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
