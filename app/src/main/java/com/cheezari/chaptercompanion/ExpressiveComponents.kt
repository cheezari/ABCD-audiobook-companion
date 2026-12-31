package com.cheezari.chaptercompanion

import android.graphics.BitmapFactory
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

fun segmentedShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 20.dp
    val inner = 6.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(
            topStart = outer,
            topEnd = outer,
            bottomStart = inner,
            bottomEnd = inner
        )
        index == count - 1 -> RoundedCornerShape(
            topStart = inner,
            topEnd = inner,
            bottomStart = outer,
            bottomEnd = outer
        )
        else -> RoundedCornerShape(inner)
    }
}

@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val primaryAlpha = if (isDark) 0.24f else 0.42f
    val tertiaryAlpha = if (isDark) 0.18f else 0.30f

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = colors.background)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.primaryContainer.copy(alpha = primaryAlpha),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.18f, size.height * 0.08f),
                radius = size.maxDimension * 0.72f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.tertiaryContainer.copy(alpha = tertiaryAlpha),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.88f, size.height * 0.30f),
                radius = size.maxDimension * 0.65f
            )
        )
    }
}

@Composable
fun SettingsIsland(
    title: String,
    containerColor: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = contentColorFor(containerColor),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(modifier = Modifier.padding(vertical = 20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .semantics { heading() }
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun IslandRow(
    title: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    summary: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null
        )
    }
) {
    val alpha = if (enabled) 1f else 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .bouncyPress(interactionSource = interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .heightIn(min = 68.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides LocalContentColor.current.copy(alpha = alpha)) {
            leading()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                if (summary != null) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                        CompositionLocalProvider(
                            LocalContentColor provides LocalContentColor.current.copy(alpha = 0.8f * alpha),
                            content = summary
                        )
                    }
                }
            }
            trailing()
        }
    }
}

@Composable
fun IslandSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    summary: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .bouncyPress(interactionSource = interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(18.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onValueChange = onCheckedChange
            )
            .heightIn(min = 68.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        leading()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
            if (summary != null) {
                ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                    CompositionLocalProvider(
                        LocalContentColor provides LocalContentColor.current.copy(alpha = 0.8f),
                        content = summary
                    )
                }
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            thumbContent = {
                AnimatedVisibility(
                    visible = checked,
                    enter = scaleIn(
                        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium)
                    ) + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        )
    }
}

@Composable
fun ShapedBadge(
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    size: Dp = 40.dp,
    content: @Composable () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .background(color = containerColor, shape = shape)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

@Composable
fun BouncyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    pressedScale: Float = 0.88f,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier.bouncyPress(interactionSource = interactionSource, pressedScale = pressedScale),
        content = content
    )
}

@Composable
fun BouncyPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier
            .height(height)
            .bouncyPress(interactionSource = interactionSource)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun BouncyTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = modifier
            .height(height)
            .bouncyPress(interactionSource = interactionSource)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun SplitActionButton(
    primaryText: String,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryIcon: ImageVector? = null,
    secondaryIcon: ImageVector = Icons.Rounded.ArrowDropDown,
    enabled: Boolean = true,
    height: Dp = 56.dp
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val secondaryColor = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryColor = MaterialTheme.colorScheme.onSecondaryContainer

    val primaryInteraction = remember { MutableInteractionSource() }
    val secondaryInteraction = remember { MutableInteractionSource() }

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Surface(
            onClick = onPrimaryClick,
            enabled = enabled,
            interactionSource = primaryInteraction,
            color = if (enabled) primaryColor else primaryColor.copy(alpha = 0.4f),
            contentColor = onPrimaryColor,
            shape = RoundedCornerShape(
                topStart = 24.dp,
                bottomStart = 24.dp,
                topEnd = 8.dp,
                bottomEnd = 8.dp
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .bouncyPress(interactionSource = primaryInteraction)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 18.dp)
            ) {
                if (primaryIcon != null) {
                    Icon(
                        imageVector = primaryIcon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Surface(
            onClick = onSecondaryClick,
            enabled = enabled,
            interactionSource = secondaryInteraction,
            color = if (enabled) secondaryColor else secondaryColor.copy(alpha = 0.4f),
            contentColor = onSecondaryColor,
            shape = RoundedCornerShape(
                topStart = 8.dp,
                bottomStart = 8.dp,
                topEnd = 24.dp,
                bottomEnd = 24.dp
            ),
            modifier = Modifier
                .width(56.dp)
                .fillMaxHeight()
                .bouncyPress(interactionSource = secondaryInteraction)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = secondaryIcon,
                    contentDescription = "More options",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun ExpressiveWaveProgress(
    progress: Float,
    statusText: String,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = ExpressiveMotion.SmoothSettleSpec,
        label = "expressive_progress"
    )
    val transition = rememberInfiniteTransition(label = "wave_motion")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            val activeWidth = size.width * animatedProgress
            val midY = size.height / 2f
            val amplitude = 5.dp.toPx()
            val wavelength = 36.dp.toPx()

            if (activeWidth < size.width) {
                drawLine(
                    color = trackColor,
                    start = Offset(activeWidth, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            if (activeWidth > 0f) {
                val path = Path()
                val step = 4f
                var x = 0f
                val firstY = midY + amplitude * sin((x / wavelength) * 2f * PI.toFloat() + phase)
                path.moveTo(x, firstY)
                while (x <= activeWidth) {
                    val y = midY + amplitude * sin((x / wavelength) * 2f * PI.toFloat() + phase)
                    path.lineTo(x, y)
                    x += step
                }
                val endY = midY + amplitude * sin((activeWidth / wavelength) * 2f * PI.toFloat() + phase)
                path.lineTo(activeWidth, endY)

                drawPath(
                    path = path,
                    color = activeColor,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningSpeedSheet(
    title: String,
    speed: Float,
    totalDurationSeconds: Double?,
    defaultSpeedForReset: Float?,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snapped = snapListeningSpeed(speed)
    val speedLabel = formatSpeedLabel(snapped)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = speedLabel,
                style = MaterialTheme.typography.displaySmall.tabular().copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.primary
            )

            if (totalDurationSeconds != null && totalDurationSeconds > 0.0) {
                Spacer(modifier = Modifier.height(6.dp))
                val adjusted = adjustDurationForSpeed(totalDurationSeconds, snapped)
                val saved = (totalDurationSeconds - adjusted).coerceAtLeast(0.0)
                val durationSummary = if (saved >= 60.0) {
                    "${formatCompactDuration(adjusted)} • saves ${formatCompactDuration(saved)}"
                } else {
                    "${formatCompactDuration(adjusted)} total"
                }
                Text(
                    text = durationSummary,
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                val decreaseInteraction = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = { onSpeedChange(snapListeningSpeed(snapped - LISTENING_SPEED_STEP)) },
                    enabled = snapped > MIN_LISTENING_SPEED,
                    interactionSource = decreaseInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .bouncyPress(interactionSource = decreaseInteraction, pressedScale = 0.88f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Decrease speed"
                    )
                }

                Slider(
                    value = snapped,
                    onValueChange = { raw -> onSpeedChange(snapListeningSpeed(raw)) },
                    valueRange = MIN_LISTENING_SPEED..MAX_LISTENING_SPEED,
                    steps = 29,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .semantics { stateDescription = speedLabel }
                )

                val increaseInteraction = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = { onSpeedChange(snapListeningSpeed(snapped + LISTENING_SPEED_STEP)) },
                    enabled = snapped < MAX_LISTENING_SPEED,
                    interactionSource = increaseInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .bouncyPress(interactionSource = increaseInteraction, pressedScale = 0.88f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Increase speed"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                LISTENING_SPEED_PRESETS.forEachIndexed { index, preset ->
                    SegmentedButton(
                        selected = abs(snapped - preset) < 0.01f,
                        onClick = { onSpeedChange(preset) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = LISTENING_SPEED_PRESETS.size
                        ),
                        icon = {},
                        label = {
                            Text(
                                text = formatSpeedLabel(preset).removeSuffix("×"),
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            if (defaultSpeedForReset != null && abs(snapped - snapListeningSpeed(defaultSpeedForReset)) >= 0.01f) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = { onSpeedChange(snapListeningSpeed(defaultSpeedForReset)) }) {
                    Text("Reset to default (${formatSpeedLabel(defaultSpeedForReset)})")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBookDetailsSheet(
    book: SavedBookRecord,
    isBusy: Boolean,
    openLibraryChoices: List<OpenLibraryCoverCandidate>,
    onPickCover: () -> Unit,
    onPasteCover: () -> Unit,
    onFetchCover: (title: String, author: String) -> Unit,
    onSelectOpenLibraryCover: (OpenLibraryCoverCandidate) -> Unit,
    onDismissOpenLibraryChoices: () -> Unit,
    onResetCover: () -> Unit,
    onPreviewAccent: (customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onCommitAccent: (customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onSave: (title: String, author: String, customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coverSwatches = rememberCachedCoverPaletteSwatches(book.coverFilePath, book.updatedAtMillis)
    val autoColor = rememberCachedCoverSeedColor(book.coverFilePath, book.updatedAtMillis)
    ModalBottomSheet(
        onDismissRequest = {
            onDismissOpenLibraryChoices()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        EditBookDetailsContent(
            book = book,
            coverSwatches = coverSwatches,
            autoColor = autoColor,
            isBusy = isBusy,
            openLibraryChoices = openLibraryChoices,
            onPickCover = onPickCover,
            onPasteCover = onPasteCover,
            onFetchCover = onFetchCover,
            onSelectOpenLibraryCover = onSelectOpenLibraryCover,
            onDismissOpenLibraryChoices = onDismissOpenLibraryChoices,
            onResetCover = onResetCover,
            onPreviewAccent = onPreviewAccent,
            onCommitAccent = onCommitAccent,
            onSave = onSave
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditBookDetailsContent(
    book: SavedBookRecord,
    coverSwatches: List<Color>,
    autoColor: Color?,
    isBusy: Boolean,
    openLibraryChoices: List<OpenLibraryCoverCandidate>,
    onPickCover: () -> Unit,
    onPasteCover: () -> Unit,
    onFetchCover: (title: String, author: String) -> Unit,
    onSelectOpenLibraryCover: (OpenLibraryCoverCandidate) -> Unit,
    onDismissOpenLibraryChoices: () -> Unit,
    onResetCover: () -> Unit,
    onPreviewAccent: (customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onCommitAccent: (customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onSave: (title: String, author: String, customAccentColor: Int?, accentIntensity: Float) -> Unit
) {
    // guard: key draft fields only by book.id so live accent updates do not reset typed text
    var draftTitle by remember(book.id) { mutableStateOf(book.title) }
    var draftAuthor by remember(book.id) { mutableStateOf(book.author) }
    var draftAccentColor by remember(book.id) { mutableStateOf(book.customAccentColor) }
    var draftIntensity by remember(book.id) { mutableStateOf(clampAccentIntensity(book.accentIntensity)) }
    val activeSeedColor = draftAccentColor?.let { Color(it) } ?: autoColor
    val canResetCover = book.coverFilePath.isNotBlank() || !book.audioFileUri.isNullOrBlank()
    val view = LocalView.current
    val performIntensityTick = {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }

    CoverTheme(
        coverAccentColor = activeSeedColor,
        enabled = activeSeedColor != null,
        intensity = draftIntensity
    ) {
        val activePreviewColor = MaterialTheme.colorScheme.primary
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Edit Book Details",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BookCoverThumbnail(
                    coverPath = book.coverFilePath,
                    refreshKey = book.updatedAtMillis,
                    size = 84.dp
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val pickInteraction = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = onPickCover,
                            enabled = !isBusy,
                            interactionSource = pickInteraction,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .bouncyPress(interactionSource = pickInteraction)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Pick image",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        val pasteInteraction = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = onPasteCover,
                            enabled = !isBusy,
                            interactionSource = pasteInteraction,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .bouncyPress(interactionSource = pasteInteraction)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Paste",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val fetchInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = { onFetchCover(draftTitle.trim(), draftAuthor.trim()) },
                            enabled = !isBusy && draftTitle.isNotBlank(),
                            interactionSource = fetchInteraction,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .bouncyPress(interactionSource = fetchInteraction)
                        ) {
                            Text(
                                text = "Open Library",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        val resetInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = onResetCover,
                            enabled = !isBusy && canResetCover,
                            interactionSource = resetInteraction,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .bouncyPress(interactionSource = resetInteraction)
                        ) {
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (openLibraryChoices.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Choose a cover",
                                style = MaterialTheme.typography.titleSmall
                            )
                            IconButton(
                                onClick = onDismissOpenLibraryChoices,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close cover choices",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(
                                items = openLibraryChoices,
                                key = { it.coverId }
                            ) { candidate ->
                                val bitmap = remember(candidate.coverId, candidate.previewBytes) {
                                    candidate.previewBytes?.let { bytes ->
                                        runCatching {
                                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                        }.getOrNull()
                                    }
                                }
                                val itemInteraction = remember { MutableInteractionSource() }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .width(68.dp)
                                        .bouncyPress(interactionSource = itemInteraction, pressedScale = 0.94f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(
                                            enabled = !isBusy,
                                            interactionSource = itemInteraction,
                                            indication = LocalIndication.current,
                                            onClick = { onSelectOpenLibraryCover(candidate) }
                                        )
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(width = 68.dp, height = 100.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    ) {
                                        if (bitmap != null) {
                                            Image(
                                                bitmap = bitmap,
                                                contentDescription = candidate.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Text(
                                        text = candidate.subtitle.ifBlank { candidate.title },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Accent Color",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(activePreviewColor)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    )
                }

                FilterChip(
                    selected = draftAccentColor == null,
                    onClick = {
                        draftAccentColor = null
                        onCommitAccent(null, draftIntensity)
                    },
                    label = { Text("Auto (from cover)") }
                )

                if (coverSwatches.isNotEmpty()) {
                    Text(
                        text = "From cover",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        coverSwatches.forEachIndexed { index, swatch ->
                            val swatchArgb = (0xFF shl 24) or
                                ((swatch.red * 255f).toInt().coerceIn(0, 255) shl 16) or
                                ((swatch.green * 255f).toInt().coerceIn(0, 255) shl 8) or
                                (swatch.blue * 255f).toInt().coerceIn(0, 255)
                            AccentSwatchButton(
                                color = swatch,
                                selected = draftAccentColor == swatchArgb,
                                label = "Cover color ${index + 1}",
                                onClick = {
                                    draftAccentColor = swatchArgb
                                    onCommitAccent(swatchArgb, draftIntensity)
                                }
                            )
                        }
                    }
                }

                Text(
                    text = "Presets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BOOK_ACCENT_PRESET_SWATCHES.forEach { preset ->
                        AccentSwatchButton(
                            color = Color(preset.argb),
                            selected = draftAccentColor == preset.argb,
                            label = preset.label,
                            onClick = {
                                draftAccentColor = preset.argb
                                onCommitAccent(preset.argb, draftIntensity)
                            }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Color & glow intensity",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (abs(draftIntensity - DEFAULT_ACCENT_INTENSITY) >= 0.01f) {
                            TextButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    draftIntensity = DEFAULT_ACCENT_INTENSITY
                                    onCommitAccent(draftAccentColor, DEFAULT_ACCENT_INTENSITY)
                                }
                            ) {
                                Text("Reset")
                            }
                        }
                        Text(
                            text = "${(draftIntensity * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Slider(
                    value = draftIntensity,
                    onValueChange = { raw ->
                        val snapped = clampAccentIntensity(raw)
                        if (abs(snapped - draftIntensity) >= 0.001f) {
                            draftIntensity = snapped
                            performIntensityTick()
                            onPreviewAccent(draftAccentColor, snapped)
                        }
                    },
                    onValueChangeFinished = {
                        onCommitAccent(draftAccentColor, draftIntensity)
                    },
                    valueRange = MIN_ACCENT_INTENSITY..MAX_ACCENT_INTENSITY,
                    steps = 39,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            BouncyPrimaryButton(
                text = "Save",
                enabled = draftTitle.isNotBlank() && !isBusy,
                onClick = {
                    onSave(draftTitle.trim(), draftAuthor.trim(), draftAccentColor, draftIntensity)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AccentSwatchButton(
    color: Color,
    selected: Boolean,
    label: String,
    onClick: () -> Unit
) {
    val iconTint = if (color.luminance() > 0.45f) Color(0xFF1A1916) else Color(0xFFFFFFFF)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = CircleShape
            )
            .clickable(onClickLabel = label, onClick = onClick)
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected $label",
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun EditBookDetailsPreview() {
    val sampleBook = SavedBookRecord(
        id = "preview-edit",
        title = "Project Hail Mary",
        author = "Andy Weir",
        customAccentColor = 0xFFF4C430.toInt(),
        accentIntensity = 1.35f,
        audioFileUri = "content://local/book.m4b"
    )
    AbcdTheme {
        Surface {
            EditBookDetailsContent(
                book = sampleBook,
                coverSwatches = listOf(
                    Color(0xFFF4C430),
                    Color(0xFF1E3A8A),
                    Color(0xFFC85A32),
                    Color(0xFF4A8B71)
                ),
                autoColor = Color(0xFFF4C430),
                isBusy = false,
                openLibraryChoices = emptyList(),
                onPickCover = {},
                onPasteCover = {},
                onFetchCover = { _, _ -> },
                onSelectOpenLibraryCover = {},
                onDismissOpenLibraryChoices = {},
                onResetCover = {},
                onPreviewAccent = { _, _ -> },
                onCommitAccent = { _, _ -> },
                onSave = { _, _, _, _ -> }
            )
        }
    }
}
