package com.cheezari.chaptercompanion

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val SETTINGS_NOISE_PRESETS = listOf(-30, -25, -20, -15)
private val SETTINGS_SILENCE_PRESETS = listOf(1, 2, 3, 5)
private val SETTINGS_JUMP_PRESETS = listOf(15, 30)
private val SETTINGS_AUTO_REWIND_PRESETS = listOf(0, 3, 5, 10)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppPreferencesState,
    cacheSizeLabel: String,
    hasDiagnostics: Boolean,
    savedBookCount: Int,
    isBusy: Boolean,
    currentVersionName: String,
    currentVersionCode: Int,
    isCheckingUpdate: Boolean,
    isDownloadingUpdate: Boolean,
    downloadProgress: Float,
    availableUpdate: AppUpdateInfo?,
    showUpdateSheet: Boolean,
    onBack: () -> Unit,
    onUpdateSettings: ((AppPreferencesState) -> AppPreferencesState) -> Unit,
    onExportLibrary: () -> Unit,
    onImportLibrary: () -> Unit,
    onClearCache: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onDismissUpdateSheet: () -> Unit,
    onDownloadAndInstallUpdate: (AppUpdateInfo) -> Unit,
    snackbarHost: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showApiKeySheet by remember { mutableStateOf(false) }
    var apiKeyDraft by remember(settings.openRouterApiKey) { mutableStateOf(settings.openRouterApiKey) }
    var showCustomPromptSheet by remember { mutableStateOf(false) }
    var customPromptDraft by remember(settings.customSummaryPrompt) { mutableStateOf(settings.customSummaryPrompt) }
    var showNetworkSheet by remember { mutableStateOf(false) }
    var retriesDraft by remember(settings.maxRetries) { mutableIntStateOf(settings.maxRetries) }
    var timeoutDraft by remember(settings.timeoutSeconds) { mutableIntStateOf(settings.timeoutSeconds) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        AuroraBackground()

        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            snackbarHost = snackbarHost,
            topBar = {
                LargeTopAppBar(
                    title = {
                        Text(
                            text = "Settings",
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
                                contentDescription = "Back to Library"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    scrollBehavior = scrollBehavior
                )
            }
        ) { innerPadding ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "appearance") {
                    SettingsIsland(
                        title = "Appearance",
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Text(
                                text = "Theme",
                                style = MaterialTheme.typography.labelLarge
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ThemeModeOption.entries.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = settings.themeMode == mode,
                                        onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = ThemeModeOption.entries.size
                                        ),
                                        label = { Text(mode.label, maxLines = 1) }
                                    )
                                }
                            }

                            Text(
                                text = "Accent Color",
                                style = MaterialTheme.typography.labelLarge
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AccentPreset.entries.forEach { preset ->
                                    val selected = !settings.useDynamicColor && settings.accentPreset == preset
                                    ColorSwatchCircle(
                                        color = Color(preset.hexColor),
                                        selected = selected,
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(
                                                    accentPreset = preset,
                                                    useDynamicColor = false
                                                )
                                            }
                                        }
                                    )
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    FilterChip(
                                        selected = settings.useDynamicColor,
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(useDynamicColor = !it.useDynamicColor)
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Palette,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("Dynamic") }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        IslandSwitchRow(
                            title = "Match book cover color",
                            summary = { Text("Tints the active card and Book Page only") },
                            checked = settings.matchCoverAccent,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(matchCoverAccent = checked) }
                            },
                            leading = { Icon(Icons.Rounded.Palette, contentDescription = null) }
                        )
                    }
                }

                item(key = "listening_summaries") {
                    SettingsIsland(
                        title = "Listening & Summaries",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        IslandRow(
                            title = "Default Listening Speed",
                            summary = {
                                Text(
                                    text = "${formatSpeedLabel(settings.defaultListeningSpeed)} • Books without a custom speed follow this",
                                    style = MaterialTheme.typography.bodyMedium.tabular()
                                )
                            },
                            leading = { Icon(Icons.Rounded.Speed, contentDescription = null) },
                            onClick = { showSpeedSheet = true }
                        )
                        IslandSwitchRow(
                            title = "Skip silence",
                            summary = { Text("Shortens pauses during playback") },
                            checked = settings.skipSilenceEnabled,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(skipSilenceEnabled = checked) }
                            },
                            leading = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) }
                        )
                        IslandSwitchRow(
                            title = "Show 1× timings",
                            summary = { Text("Shows 1× elapsed and 1× total duration below the player percentage") },
                            checked = settings.showUnadjustedPlayerTime,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(showUnadjustedPlayerTime = checked) }
                            },
                            leading = { Icon(Icons.Rounded.Schedule, contentDescription = null) }
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                        ) {
                            val boostLabel = if (settings.volumeBoostDb == 0) "0 dB (Off)" else "+${settings.volumeBoostDb} dB"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Volume Boost",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = boostLabel,
                                    style = MaterialTheme.typography.labelLarge.tabular()
                                )
                            }
                            Slider(
                                value = settings.volumeBoostDb.toFloat(),
                                onValueChange = { raw ->
                                    val clamped = clampVolumeBoostDb(raw.roundToInt())
                                    onUpdateSettings { it.copy(volumeBoostDb = clamped) }
                                },
                                valueRange = 0f..15f,
                                steps = 14,
                                colors = SliderDefaults.colors(
                                    // ux: secondaryContainer island hides the default secondaryContainer inactive track
                                    inactiveTrackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.24f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { stateDescription = boostLabel }
                            )

                            PresetChipRow(
                                title = "Jump Length",
                                presets = SETTINGS_JUMP_PRESETS,
                                selectedValue = settings.jumpSeconds,
                                onSelect = { preset ->
                                    onUpdateSettings { it.copy(jumpSeconds = normalizeJumpSeconds(preset)) }
                                }
                            )

                            PresetChipRow(
                                title = "Auto-rewind",
                                presets = SETTINGS_AUTO_REWIND_PRESETS,
                                selectedValue = settings.autoRewindSeconds,
                                onSelect = { preset ->
                                    onUpdateSettings { it.copy(autoRewindSeconds = clampAutoRewindSeconds(preset)) }
                                }
                            )
                        }
                        IslandRow(
                            title = "OpenRouter API Key",
                            summary = {
                                Text(
                                    if (settings.openRouterApiKey.isNotBlank()) "Configured" else "Not set"
                                )
                            },
                            leading = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            onClick = {
                                apiKeyDraft = settings.openRouterApiKey
                                showApiKeySheet = true
                            }
                        )
                        IslandSwitchRow(
                            title = "Use free models only",
                            summary = {
                                Text(
                                    if (settings.useFreeApisOnly) "Routes through openrouter/free"
                                    else "Allows paid models via openrouter/auto"
                                )
                            },
                            checked = settings.useFreeApisOnly,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(useFreeApisOnly = checked) }
                            },
                            leading = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) }
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Summary Style",
                                style = MaterialTheme.typography.labelLarge
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SummaryPromptStyle.entries.forEachIndexed { index, style ->
                                    SegmentedButton(
                                        selected = settings.summaryPromptStyle == style,
                                        onClick = { onUpdateSettings { it.copy(summaryPromptStyle = style) } },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = SummaryPromptStyle.entries.size
                                        ),
                                        label = { Text(style.label, maxLines = 1) }
                                    )
                                }
                            }
                            Text(
                                text = if (settings.summaryPromptStyle == SummaryPromptStyle.CUSTOM) {
                                    "Custom: uses your prompt below. Empty prompt falls back to Bullets."
                                } else {
                                    "Bullets: quick event list per chapter. Companion: labeled characters, events, and ending status."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
                            )
                        }
                        if (settings.summaryPromptStyle == SummaryPromptStyle.CUSTOM) {
                            IslandRow(
                                title = "Custom Summary Prompt",
                                summary = {
                                    Text(
                                        if (settings.customSummaryPrompt.isNotBlank()) "Configured • Tap to edit"
                                        else "Not set • Falls back to Bullets"
                                    )
                                },
                                leading = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
                                onClick = {
                                    customPromptDraft = settings.customSummaryPrompt
                                    showCustomPromptSheet = true
                                }
                            )
                        }
                        IslandRow(
                            title = "Network Options",
                            summary = {
                                Text(
                                    "${settings.maxRetries} retries • ${settings.timeoutSeconds}s timeout",
                                    style = MaterialTheme.typography.bodyMedium.tabular()
                                )
                            },
                            leading = { Icon(Icons.Rounded.NetworkCheck, contentDescription = null) },
                            onClick = {
                                retriesDraft = settings.maxRetries
                                timeoutDraft = settings.timeoutSeconds
                                showNetworkSheet = true
                            }
                        )
                    }
                }

                item(key = "injector_defaults") {
                    SettingsIsland(
                        title = "Chapter Injector Defaults",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Text(
                                text = "Noise Threshold: ${settings.defaultNoiseDb} dB",
                                style = MaterialTheme.typography.titleSmall.tabular()
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(defaultNoiseDb = (it.defaultNoiseDb - 1).coerceIn(-80, 0))
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Lower noise threshold")
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    SETTINGS_NOISE_PRESETS.forEach { preset ->
                                        FilterChip(
                                            selected = settings.defaultNoiseDb == preset,
                                            onClick = { onUpdateSettings { it.copy(defaultNoiseDb = preset) } },
                                            label = {
                                                Text(
                                                    text = "$preset",
                                                    style = MaterialTheme.typography.labelMedium.tabular()
                                                )
                                            }
                                        )
                                    }
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(defaultNoiseDb = (it.defaultNoiseDb + 1).coerceIn(-80, 0))
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Raise noise threshold")
                                }
                            }

                            Text(
                                text = "Minimum Silence: ${settings.defaultSilenceSec}s",
                                style = MaterialTheme.typography.titleSmall.tabular()
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(defaultSilenceSec = (it.defaultSilenceSec - 1).coerceIn(1, 60))
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease silence")
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    SETTINGS_SILENCE_PRESETS.forEach { preset ->
                                        FilterChip(
                                            selected = settings.defaultSilenceSec == preset,
                                            onClick = { onUpdateSettings { it.copy(defaultSilenceSec = preset) } },
                                            label = {
                                                Text(
                                                    text = "${preset}s",
                                                    style = MaterialTheme.typography.labelMedium.tabular()
                                                )
                                            }
                                        )
                                    }
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(defaultSilenceSec = (it.defaultSilenceSec + 1).coerceIn(1, 60))
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase silence")
                                }
                            }
                        }
                    }
                }

                item(key = "storage_diagnostics") {
                    SettingsIsland(
                        title = "Storage & Diagnostics",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        IslandRow(
                            title = "Export Library",
                            summary = {
                                Text(
                                    if (savedBookCount == 0) {
                                        "No books saved yet"
                                    } else {
                                        val noun = if (savedBookCount == 1) "book" else "books"
                                        "Save $savedBookCount $noun, chapters, and summaries to JSON"
                                    }
                                )
                            },
                            enabled = savedBookCount > 0 && !isBusy,
                            leading = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                            onClick = onExportLibrary
                        )
                        IslandRow(
                            title = "Import Library",
                            summary = {
                                Text("Restore or merge books and summaries from a JSON backup")
                            },
                            enabled = !isBusy,
                            leading = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                            onClick = onImportLibrary
                        )
                        IslandRow(
                            title = "Cache Used",
                            summary = {
                                Text(
                                    text = "$cacheSizeLabel • Injector files clear automatically",
                                    style = MaterialTheme.typography.bodyMedium.tabular()
                                )
                            },
                            leading = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                            onClick = { showClearCacheConfirm = true }
                        )
                        IslandRow(
                            title = "Copy Diagnostics",
                            summary = {
                                Text(if (hasDiagnostics) "Ready to copy" else "No recent logs or errors")
                            },
                            enabled = hasDiagnostics,
                            leading = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
                            onClick = onCopyDiagnostics
                        )
                    }
                }

                item(key = "app_updates") {
                    SettingsIsland(
                        title = "App Updates",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        IslandSwitchRow(
                            title = "Beta updates",
                            summary = { Text("Include pre-release and branch test builds") },
                            checked = settings.betaUpdatesEnabled,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(betaUpdatesEnabled = checked) }
                            },
                            leading = { Icon(Icons.Rounded.Science, contentDescription = null) }
                        )
                        IslandRow(
                            title = "Check for updates",
                            summary = {
                                val text = when {
                                    isDownloadingUpdate -> {
                                        val percent = (downloadProgress * 100f).toInt().coerceIn(0, 100)
                                        "Downloading update... $percent%"
                                    }
                                    isCheckingUpdate -> "Checking GitHub Releases..."
                                    availableUpdate != null -> {
                                        "Update available: v${availableUpdate.versionName} • Tap to install"
                                    }
                                    else -> "Current version: v$currentVersionName (Build $currentVersionCode)"
                                }
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodyMedium.tabular()
                                )
                            },
                            enabled = !isCheckingUpdate && !isDownloadingUpdate,
                            leading = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
                            onClick = {
                                if (availableUpdate != null) {
                                    onOpenUpdateSheet()
                                } else {
                                    onCheckForUpdates()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showSpeedSheet) {
        ListeningSpeedSheet(
            title = "Default Listening Speed",
            speed = settings.defaultListeningSpeed,
            totalDurationSeconds = null,
            defaultSpeedForReset = null,
            onSpeedChange = { speed ->
                onUpdateSettings { it.copy(defaultListeningSpeed = snapListeningSpeed(speed)) }
            },
            onDismiss = { showSpeedSheet = false }
        )
    }

    if (showApiKeySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showApiKeySheet = false },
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
                Text("OpenRouter API Key", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                BouncyPrimaryButton(
                    text = "Save Key",
                    onClick = {
                        onUpdateSettings { it.copy(openRouterApiKey = apiKeyDraft.trim()) }
                        showApiKeySheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showCustomPromptSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCustomPromptSheet = false },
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
                Text("Custom Summary Prompt", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Start each chapter with \"Chapter 1:\" so spoiler locks work.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = customPromptDraft,
                    onValueChange = { customPromptDraft = it },
                    label = { Text("Prompt Instructions") },
                    minLines = 4,
                    maxLines = 8,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                BouncyPrimaryButton(
                    text = "Save Prompt",
                    onClick = {
                        onUpdateSettings { it.copy(customSummaryPrompt = customPromptDraft.trim()) }
                        showCustomPromptSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showNetworkSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showNetworkSheet = false },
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
                Text("Network Options", style = MaterialTheme.typography.headlineSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Retries: $retriesDraft",
                        style = MaterialTheme.typography.titleMedium.tabular()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = { retriesDraft = (retriesDraft - 1).coerceIn(1, 5) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Fewer retries")
                        }
                        FilledTonalIconButton(
                            onClick = { retriesDraft = (retriesDraft + 1).coerceIn(1, 5) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "More retries")
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Timeout: ${timeoutDraft}s",
                        style = MaterialTheme.typography.titleMedium.tabular()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = { timeoutDraft = (timeoutDraft - 5).coerceIn(10, 120) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Shorter timeout")
                        }
                        FilledTonalIconButton(
                            onClick = { timeoutDraft = (timeoutDraft + 5).coerceIn(10, 120) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Longer timeout")
                        }
                    }
                }
                BouncyPrimaryButton(
                    text = "Save",
                    onClick = {
                        onUpdateSettings {
                            it.copy(maxRetries = retriesDraft, timeoutSeconds = timeoutDraft)
                        }
                        showNetworkSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showClearCacheConfirm) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showClearCacheConfirm = false },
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
                    text = "Clear App Cache?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Deletes all temporary files ($cacheSizeLabel). Your saved books and summaries stay safe.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { showClearCacheConfirm = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            showClearCacheConfirm = false
                            onClearCache()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Clear")
                    }
                }
            }
        }
    }

    if (showUpdateSheet && availableUpdate != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sizeLabel = formatApkSizeMb(availableUpdate.apkSizeBytes)
        val metaLine = buildList {
            add("v${availableUpdate.versionName}")
            if (availableUpdate.versionCode != null) add("Build ${availableUpdate.versionCode}")
            if (sizeLabel.isNotBlank()) add(sizeLabel)
        }.joinToString(" • ")

        ModalBottomSheet(
            onDismissRequest = { if (!isDownloadingUpdate) onDismissUpdateSheet() },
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
                    text = if (availableUpdate.isPrerelease) "Beta Update Available" else "Update Available",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (availableUpdate.releaseNotes.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = availableUpdate.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (isDownloadingUpdate) {
                    if (downloadProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismissUpdateSheet,
                        enabled = !isDownloadingUpdate,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Later")
                    }
                    BouncyPrimaryButton(
                        text = if (isDownloadingUpdate) "Downloading..." else "Download & Install",
                        onClick = { onDownloadAndInstallUpdate(availableUpdate) },
                        enabled = !isDownloadingUpdate,
                        modifier = Modifier.weight(1.4f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetChipRow(
    title: String,
    presets: List<Int>,
    selectedValue: Int,
    onSelect: (Int) -> Unit
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
    )
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        presets.forEach { preset ->
            val selected = selectedValue == preset
            FilterChip(
                selected = selected,
                onClick = { onSelect(preset) },
                leadingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else null,
                colors = chipColors,
                label = {
                    Text(
                        text = "${preset}s",
                        style = MaterialTheme.typography.labelMedium.tabular()
                    )
                }
            )
        }
    }
}

@Composable
private fun ColorSwatchCircle(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(color)
            .then(
                if (selected) {
                    Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected accent",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
