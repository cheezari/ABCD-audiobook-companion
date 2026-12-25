package com.cheezari.chaptercompanion

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

private enum class AppTab(val label: String) {
    CHAPTERIZER("Chapterizer"),
    LIBRARY("Library"),
    SETTINGS("Settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChapterDecoderRoot()
        }
    }
}

@Composable
fun ChapterDecoderRoot() {
    val context = LocalContext.current
    var appSettings by remember { mutableStateOf(loadAppPreferences(context)) }
    var coverAccentColor by remember { mutableStateOf<Color?>(null) }

    AbcdTheme(
        themeMode = appSettings.themeMode,
        accentPreset = appSettings.accentPreset,
        coverAccentColor = coverAccentColor,
        matchCoverAccent = appSettings.matchCoverAccent
    ) {
        ChapterDecoderApp(
            appSettings = appSettings,
            onSettingsUpdated = { updated -> appSettings = updated },
            onCoverAccentExtracted = { seed -> coverAccentColor = seed }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterDecoderApp(
    appSettings: AppPreferencesState,
    onSettingsUpdated: (AppPreferencesState) -> Unit,
    onCoverAccentExtracted: (Color?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(AppTab.CHAPTERIZER) }

    // Saved Library state
    var savedBooks by remember { mutableStateOf(loadSavedBooks(context)) }
    var activeBookId by remember { mutableStateOf(savedBooks.firstOrNull()?.id ?: UUID.randomUUID().toString()) }
    var currentChapterBookmark by remember {
        mutableIntStateOf(savedBooks.firstOrNull()?.lastListenedChapter ?: 1)
    }
    var hasSelectedSource by remember { mutableStateOf(false) }

    // Manual book lookup fields in Library
    var manualBookTitle by remember { mutableStateOf("") }
    var manualBookAuthor by remember { mutableStateOf("") }

    // Cache size state
    var cacheSizeLabel by remember { mutableStateOf(formatCacheSizeLabel(context)) }

    // Raw text states so typing and backspacing are never blocked
    var noiseDbText by remember(appSettings.defaultNoiseDb) { mutableStateOf(appSettings.defaultNoiseDb.toString()) }
    var silenceSecText by remember(appSettings.defaultSilenceSec) { mutableStateOf(appSettings.defaultSilenceSec.toString()) }
    var retriesText by remember(appSettings.maxRetries) { mutableStateOf(appSettings.maxRetries.toString()) }
    var timeoutSecText by remember(appSettings.timeoutSeconds) { mutableStateOf(appSettings.timeoutSeconds.toString()) }

    val noiseDbError = validateIntRange(noiseDbText, -80, 0, "Noise (dB)")
    val silenceSecError = validateIntRange(silenceSecText, 1, 60, "Silence (s)")
    val retriesError = validateIntRange(retriesText, 1, 5, "Retries")
    val timeoutSecError = validateIntRange(timeoutSecText, 10, 120, "Timeout (s)")

    var cachedInputFile by remember { mutableStateOf<File?>(null) }
    var cachedOutputFile by remember { mutableStateOf<File?>(null) }

    var fileName by remember { mutableStateOf("No audiobook selected") }
    var sourceExtension by remember { mutableStateOf("mp3") }
    var bookTitle by remember { mutableStateOf("") }
    var bookAuthor by remember { mutableStateOf("") }
    var activeCoverPath by remember { mutableStateOf("") }

    var pauses by remember { mutableStateOf<List<SilencePause>>(emptyList()) }
    var lockedChapters by remember { mutableStateOf<List<FinalChapter>>(emptyList()) }

    var summaryText by remember { mutableStateOf("") }
    var lastFfmpegLog by remember { mutableStateOf("") }
    var lastErrorMessage by remember { mutableStateOf("") }

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }

    fun refreshCacheLabel() {
        cacheSizeLabel = formatCacheSizeLabel(context)
    }

    fun upsertBookRecord(
        bookId: String = activeBookId,
        titleVal: String = bookTitle.ifBlank { fileName.substringBeforeLast('.').ifBlank { "Untitled Book" } },
        authorVal: String = bookAuthor,
        srcFileName: String = if (fileName == "No audiobook selected") "" else fileName,
        srcExt: String = sourceExtension,
        coverPath: String = activeCoverPath,
        bookmarkCh: Int = currentChapterBookmark,
        summaryVal: String = summaryText,
        chaptersVal: List<FinalChapter> = lockedChapters,
        newExport: ExportRecord? = null
    ): SavedBookRecord {
        val existing = savedBooks.firstOrNull { it.id == bookId }
        val mergedHistory = if (newExport != null) {
            listOf(newExport) + (existing?.exportHistory ?: emptyList())
        } else {
            existing?.exportHistory ?: emptyList()
        }

        val record = SavedBookRecord(
            id = bookId,
            title = titleVal.trim().ifBlank { "Untitled Book" },
            author = authorVal.trim(),
            sourceFileName = srcFileName.ifBlank { existing?.sourceFileName ?: "" },
            sourceExtension = srcExt.ifBlank { existing?.sourceExtension ?: "mp3" },
            coverFilePath = coverPath.ifBlank { existing?.coverFilePath ?: "" },
            lastListenedChapter = bookmarkCh.coerceAtLeast(1),
            savedSummaryText = summaryVal.ifBlank { existing?.savedSummaryText ?: "" },
            chapters = if (chaptersVal.isNotEmpty()) chaptersVal else (existing?.chapters ?: emptyList()),
            exportHistory = mergedHistory,
            updatedAtMillis = System.currentTimeMillis()
        )

        val updatedList = (listOf(record) + savedBooks.filterNot { it.id == bookId })
            .sortedByDescending { it.updatedAtMillis }
        savedBooks = updatedList
        saveSavedBooks(context, updatedList)
        activeBookId = record.id
        return record
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri: Uri? ->
        val outFile = cachedOutputFile
        if (destUri != null && outFile != null && outFile.exists()) {
            isBusy = true
            statusMessage = "Saving chapterized copy..."
            scope.launch {
                try {
                    exportCacheFileToUri(context, outFile, destUri)
                    withContext(Dispatchers.IO) { outFile.delete() }
                    cachedOutputFile = null
                    lastErrorMessage = ""
                    val baseName = (bookTitle.ifBlank { fileName.substringBeforeLast('.') })
                        .replace(Regex("[^A-Za-z0-9._ -]"), "_")
                        .trim()
                        .ifBlank { "Audiobook" }
                    val rec = ExportRecord(
                        id = UUID.randomUUID().toString(),
                        exportedAtMillis = System.currentTimeMillis(),
                        fileLabel = "${baseName}_Chapterized.$sourceExtension",
                        chapterCount = lockedChapters.size
                    )
                    upsertBookRecord(newExport = rec)
                    refreshCacheLabel()
                    statusMessage = "Saved copy. Ready in Voice Audiobook Player."
                } catch (t: Throwable) {
                    val errMsg = t.message ?: "Save failed."
                    lastErrorMessage = errMsg
                    statusMessage = "Save error: $errMsg"
                } finally {
                    isBusy = false
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val previousInput = cachedInputFile
            val newId = UUID.randomUUID().toString()
            activeBookId = newId
            cachedInputFile = null
            cachedOutputFile = null
            bookTitle = ""
            bookAuthor = ""
            summaryText = ""
            activeCoverPath = ""
            pauses = emptyList()
            lockedChapters = emptyList()
            lastErrorMessage = ""
            lastFfmpegLog = ""
            currentChapterBookmark = 1
            onCoverAccentExtracted(null)

            isBusy = true
            statusMessage = "Staging audiobook in cache..."
            scope.launch {
                try {
                    val (extracted, seedColor, copied, savedCover) = withContext(Dispatchers.IO) {
                        previousInput?.delete()
                        val meta = extractAudioMetadata(context, uri)
                        val staged = copyUriToCache(context, uri, meta.displayName)
                        var cover = saveCoverBytesToDisk(context, newId, meta.coverBytes)
                        if (cover.isBlank()) {
                            val lookupTitle = meta.title.ifBlank { meta.displayName.substringBeforeLast('.') }
                            cover = fetchBookCoverFromOpenLibrary(
                                context = context,
                                bookId = newId,
                                title = lookupTitle,
                                author = meta.artist
                            )
                        }
                        val seed = extractSeedColorFromCoverBytes(meta.coverBytes)
                            ?: if (cover.isNotBlank() && File(cover).exists()) {
                                extractSeedColorFromCoverBytes(File(cover).readBytes())
                            } else {
                                null
                            }
                        Quad(meta, seed, staged, cover)
                    }

                    onCoverAccentExtracted(seedColor)
                    fileName = extracted.displayName
                    val ext = extracted.displayName.substringAfterLast('.', missingDelimiterValue = "mp3")
                        .lowercase(Locale.US)
                        .ifBlank { "mp3" }
                    sourceExtension = ext
                    bookTitle = extracted.title
                    bookAuthor = extracted.artist
                    cachedInputFile = copied
                    activeCoverPath = savedCover
                    hasSelectedSource = true
                    upsertBookRecord(
                        bookId = newId,
                        titleVal = extracted.title.ifBlank { extracted.displayName.substringBeforeLast('.') },
                        authorVal = extracted.artist,
                        srcFileName = extracted.displayName,
                        srcExt = ext,
                        coverPath = savedCover,
                        bookmarkCh = 1,
                        summaryVal = "",
                        chaptersVal = emptyList()
                    )
                    refreshCacheLabel()
                    statusMessage = "Ready (${ext.uppercase(Locale.US)}): ${extracted.displayName}"
                } catch (t: Throwable) {
                    val errMsg = t.message ?: "Copy error."
                    lastErrorMessage = errMsg
                    statusMessage = "Copy error: $errMsg"
                } finally {
                    isBusy = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (bookTitle.isNotBlank()) bookTitle else "ABCD Chapter Decoder",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (bookAuthor.isNotBlank()) bookAuthor else "Calm chapter companion for Voice",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                AppTab.entries.forEach { tab ->
                    val navIcon = when (tab) {
                        AppTab.CHAPTERIZER -> Icons.Rounded.GraphicEq
                        AppTab.LIBRARY -> Icons.AutoMirrored.Rounded.MenuBook
                        AppTab.SETTINGS -> Icons.Rounded.Settings
                    }
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = {
                            if (tab == AppTab.SETTINGS) refreshCacheLabel()
                            currentTab = tab
                        },
                        label = { Text(tab.label) },
                        icon = { Icon(imageVector = navIcon, contentDescription = null) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (currentTab) {
                    AppTab.SETTINGS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Appearance",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(text = "Theme", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemeModeOption.entries.forEach { mode ->
                                    FilterChip(
                                        selected = appSettings.themeMode == mode,
                                        onClick = {
                                            onSettingsUpdated(
                                                updateAndSavePreferences(context, appSettings) {
                                                    it.copy(themeMode = mode)
                                                }
                                            )
                                        },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }

                            Text(text = "Accent", style = MaterialTheme.typography.titleSmall)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AccentPreset.entries.take(3).forEach { preset ->
                                    FilterChip(
                                        selected = appSettings.accentPreset == preset,
                                        onClick = {
                                            onSettingsUpdated(
                                                updateAndSavePreferences(context, appSettings) {
                                                    it.copy(accentPreset = preset)
                                                }
                                            )
                                        },
                                        label = { Text(preset.label, maxLines = 1) }
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AccentPreset.entries.drop(3).forEach { preset ->
                                    FilterChip(
                                        selected = appSettings.accentPreset == preset,
                                        onClick = {
                                            onSettingsUpdated(
                                                updateAndSavePreferences(context, appSettings) {
                                                    it.copy(accentPreset = preset)
                                                }
                                            )
                                        },
                                        label = { Text(preset.label, maxLines = 1) }
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Match cover accent",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = appSettings.matchCoverAccent,
                                    onCheckedChange = { checked ->
                                        onSettingsUpdated(
                                            updateAndSavePreferences(context, appSettings) {
                                                it.copy(matchCoverAccent = checked)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Silence & OpenRouter",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            OutlinedTextField(
                                value = appSettings.openRouterApiKey,
                                onValueChange = { newKey ->
                                    onSettingsUpdated(
                                        updateAndSavePreferences(context, appSettings) {
                                            it.copy(openRouterApiKey = newKey)
                                        }
                                    )
                                },
                                label = { Text("OpenRouter API Key") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Use free APIs only",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (appSettings.useFreeApisOnly) {
                                            "Routes through openrouter/free to avoid paid usage."
                                        } else {
                                            "Allows paid OpenRouter models via openrouter/auto."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = appSettings.useFreeApisOnly,
                                    onCheckedChange = { checked ->
                                        onSettingsUpdated(
                                            updateAndSavePreferences(context, appSettings) {
                                                it.copy(useFreeApisOnly = checked)
                                            }
                                        )
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    OutlinedTextField(
                                        value = noiseDbText,
                                        onValueChange = { raw ->
                                            noiseDbText = raw
                                            raw.trim().toIntOrNull()?.takeIf { it in -80..0 }?.let { valid ->
                                                onSettingsUpdated(
                                                    updateAndSavePreferences(context, appSettings) {
                                                        it.copy(defaultNoiseDb = valid)
                                                    }
                                                )
                                            }
                                        },
                                        label = { Text("Noise (dB)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                        singleLine = true,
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
                                        value = silenceSecText,
                                        onValueChange = { raw ->
                                            silenceSecText = raw
                                            raw.trim().toIntOrNull()?.takeIf { it in 1..60 }?.let { valid ->
                                                onSettingsUpdated(
                                                    updateAndSavePreferences(context, appSettings) {
                                                        it.copy(defaultSilenceSec = valid)
                                                    }
                                                )
                                            }
                                        },
                                        label = { Text("Silence (s)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    OutlinedTextField(
                                        value = retriesText,
                                        onValueChange = { raw ->
                                            retriesText = raw
                                            raw.trim().toIntOrNull()?.takeIf { it in 1..5 }?.let { valid ->
                                                onSettingsUpdated(
                                                    updateAndSavePreferences(context, appSettings) {
                                                        it.copy(maxRetries = valid)
                                                    }
                                                )
                                            }
                                        },
                                        label = { Text("Retries") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (retriesError != null) {
                                        Text(
                                            text = retriesError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    OutlinedTextField(
                                        value = timeoutSecText,
                                        onValueChange = { raw ->
                                            timeoutSecText = raw
                                            raw.trim().toIntOrNull()?.takeIf { it in 10..120 }?.let { valid ->
                                                onSettingsUpdated(
                                                    updateAndSavePreferences(context, appSettings) {
                                                        it.copy(timeoutSeconds = valid)
                                                    }
                                                )
                                            }
                                        },
                                        label = { Text("Timeout (s)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (timeoutSecError != null) {
                                        Text(
                                            text = timeoutSecError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Cache & Storage",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Cache used: $cacheSizeLabel",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(
                                onClick = {
                                    isBusy = true
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) { clearAppCacheFiles(context) }
                                            cachedInputFile = null
                                            cachedOutputFile = null
                                            refreshCacheLabel()
                                            statusMessage = "Cleared cached audio and temporary files."
                                        } finally {
                                            isBusy = false
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .bouncyPress()
                            ) {
                                Text("Clear Cache")
                            }
                        }
                    }
                        }
                }

                AppTab.LIBRARY -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Add Book (No Audio Needed)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = manualBookTitle,
                                onValueChange = { manualBookTitle = it },
                                label = { Text("Book Title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = manualBookAuthor,
                                onValueChange = { manualBookAuthor = it },
                                label = { Text("Author (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val t = manualBookTitle.trim()
                                    if (t.isBlank()) {
                                        statusMessage = "Enter a book title first."
                                        return@Button
                                    }
                                    val newId = UUID.randomUUID().toString()
                                    activeBookId = newId
                                    bookTitle = t
                                    bookAuthor = manualBookAuthor.trim()
                                    currentChapterBookmark = 1
                                    summaryText = ""
                                    lockedChapters = emptyList()
                                    pauses = emptyList()
                                    cachedInputFile = null
                                    cachedOutputFile = null
                                    hasSelectedSource = true
                                    fileName = "Manual / Audible Entry"
                                    activeCoverPath = ""

                                    isBusy = true
                                    statusMessage = "Fetching cover and saving book..."
                                    scope.launch {
                                        try {
                                            val (coverPath, seedColor) = withContext(Dispatchers.IO) {
                                                val path = fetchBookCoverFromOpenLibrary(
                                                    context = context,
                                                    bookId = newId,
                                                    title = t,
                                                    author = bookAuthor
                                                )
                                                val seed = if (path.isNotBlank() && File(path).exists()) {
                                                    extractSeedColorFromCoverBytes(File(path).readBytes())
                                                } else {
                                                    null
                                                }
                                                path to seed
                                            }
                                            activeCoverPath = coverPath
                                            onCoverAccentExtracted(seedColor)
                                            upsertBookRecord(
                                                bookId = newId,
                                                titleVal = t,
                                                authorVal = bookAuthor,
                                                srcFileName = "Manual / Audible Entry",
                                                coverPath = coverPath,
                                                bookmarkCh = 1,
                                                summaryVal = "",
                                                chaptersVal = emptyList()
                                            )
                                            manualBookTitle = ""
                                            manualBookAuthor = ""
                                            statusMessage = "Added '$t' to Library."
                                        } finally {
                                            isBusy = false
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .bouncyPress()
                            ) {
                                Text("Save & Fetch Cover")
                            }
                        }
                    }

                    if (savedBooks.isEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = "No saved books yet. Pick an audiobook in Chapterizer or add one above.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        savedBooks.forEach { book ->
                            val bitmap: ImageBitmap? = remember(book.coverFilePath) {
                                if (book.coverFilePath.isNotBlank() && File(book.coverFilePath).exists()) {
                                    BitmapFactory.decodeFile(book.coverFilePath)?.asImageBitmap()
                                } else {
                                    null
                                }
                            }
                            val formatter = remember {
                                SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
                            }

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (bitmap != null) {
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                modifier = Modifier.size(64.dp)
                                            ) {
                                                Image(
                                                    bitmap = bitmap,
                                                    contentDescription = book.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = book.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 2
                                            )
                                            if (book.author.isNotBlank()) {
                                                Text(
                                                    text = book.author,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = "Ch. ${book.lastListenedChapter}  •  ${book.exportHistory.size} exports",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val previousInput = cachedInputFile
                                                cachedInputFile = null
                                                cachedOutputFile = null
                                                pauses = emptyList()
                                                activeBookId = book.id
                                                bookTitle = book.title
                                                bookAuthor = book.author
                                                fileName = book.sourceFileName.ifBlank { "No audiobook selected" }
                                                sourceExtension = book.sourceExtension
                                                activeCoverPath = book.coverFilePath
                                                currentChapterBookmark = book.lastListenedChapter
                                                summaryText = book.savedSummaryText
                                                lockedChapters = book.chapters
                                                hasSelectedSource = true
                                                lastErrorMessage = ""
                                                lastFfmpegLog = ""
                                                currentTab = AppTab.CHAPTERIZER
                                                statusMessage = "Opened '${book.title}'."
                                                scope.launch {
                                                    val seed = withContext(Dispatchers.IO) {
                                                        previousInput?.delete()
                                                        if (book.coverFilePath.isNotBlank() && File(book.coverFilePath).exists()) {
                                                            extractSeedColorFromCoverBytes(File(book.coverFilePath).readBytes())
                                                        } else {
                                                            null
                                                        }
                                                    }
                                                    onCoverAccentExtracted(seed)
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .bouncyPress()
                                        ) {
                                            Text("Open")
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                val filtered = savedBooks.filterNot { it.id == book.id }
                                                savedBooks = filtered
                                                saveSavedBooks(context, filtered)
                                                if (book.id == activeBookId) {
                                                    activeBookId = UUID.randomUUID().toString()
                                                }
                                                if (book.coverFilePath.isNotBlank() && book.coverFilePath == activeCoverPath) {
                                                    activeCoverPath = ""
                                                    onCoverAccentExtracted(null)
                                                }
                                                if (book.coverFilePath.isNotBlank()) {
                                                    scope.launch(Dispatchers.IO) {
                                                        File(book.coverFilePath).delete()
                                                    }
                                                }
                                                statusMessage = "Removed '${book.title}' from Library."
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .bouncyPress()
                                        ) {
                                            Text("Remove")
                                        }
                                    }

                                    if (book.exportHistory.isNotEmpty()) {
                                        HorizontalDivider()
                                        Text(
                                            text = "Recent Exports",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        book.exportHistory.take(3).forEach { exp ->
                                            Text(
                                                text = "${formatter.format(Date(exp.exportedAtMillis))} • ${exp.fileLabel} (${exp.chapterCount} ch)",
                                                style = MaterialTheme.typography.bodySmall,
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

                AppTab.CHAPTERIZER -> {
                    ChapterizerTab(
                        apiKey = appSettings.openRouterApiKey,
                        useFreeApisOnly = appSettings.useFreeApisOnly,
                        defaultNoiseDb = appSettings.defaultNoiseDb,
                        defaultSilenceSec = appSettings.defaultSilenceSec,
                        maxRetries = appSettings.maxRetries,
                        timeoutSeconds = appSettings.timeoutSeconds,
                        cachedInputFile = cachedInputFile,
                        fileName = fileName,
                        sourceExtension = sourceExtension,
                        bookTitle = bookTitle,
                        bookAuthor = bookAuthor,
                        coverPath = activeCoverPath,
                        pauses = pauses,
                        lockedChapters = lockedChapters,
                        summaryText = summaryText,
                        currentChapterBookmark = currentChapterBookmark,
                        hasSelectedSource = hasSelectedSource,
                        onPickAudiobookFile = { filePickerLauncher.launch(arrayOf("audio/*")) },
                        onBookMetadataChanged = { newTitle, newAuthor ->
                            bookTitle = newTitle
                            bookAuthor = newAuthor
                        },
                        onPausesChanged = { updated -> pauses = updated },
                        onLockedChaptersChanged = { updated -> lockedChapters = updated },
                        onSummaryChanged = { updated -> summaryText = updated },
                        onCurrentChapterBookmarkChange = { nextChapter ->
                            val safeChapter = nextChapter.coerceAtLeast(1)
                            currentChapterBookmark = safeChapter
                            if (hasSelectedSource || savedBooks.any { it.id == activeBookId }) {
                                upsertBookRecord(bookmarkCh = safeChapter)
                            }
                        },
                        onFfmpegLog = { log -> lastFfmpegLog = log },
                        onError = { err -> lastErrorMessage = err },
                        onExportRequested = { builtFile, _, ext, title, origName ->
                            cachedOutputFile = builtFile
                            sourceExtension = ext
                            val baseName = title.ifBlank { origName.substringBeforeLast('.') }
                                .replace(Regex("[^A-Za-z0-9._ -]"), "_")
                                .trim()
                                .ifBlank { "Audiobook" }
                            saveCopyLauncher.launch("${baseName}_Chapterized.$ext")
                        },
                        onBookSavedOrUpdated = { title, author, summary, chapters ->
                            hasSelectedSource = true
                            upsertBookRecord(
                                titleVal = title,
                                authorVal = author,
                                summaryVal = summary,
                                chaptersVal = chapters
                            )
                        },
                        onResetSource = {
                            val previousInput = cachedInputFile
                            val previousOutput = cachedOutputFile
                            cachedInputFile = null
                            cachedOutputFile = null
                            fileName = "No audiobook selected"
                            bookTitle = ""
                            bookAuthor = ""
                            activeCoverPath = ""
                            pauses = emptyList()
                            lockedChapters = emptyList()
                            summaryText = ""
                            lastErrorMessage = ""
                            lastFfmpegLog = ""
                            currentChapterBookmark = 1
                            hasSelectedSource = false
                            onCoverAccentExtracted(null)
                            scope.launch(Dispatchers.IO) {
                                previousInput?.delete()
                                previousOutput?.delete()
                            }
                        }
                    )
                }
            }
            }

            if (statusMessage.isNotBlank() || lastErrorMessage.isNotBlank() || lastFfmpegLog.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (lastErrorMessage.isNotBlank()) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (statusMessage.isNotBlank()) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (lastErrorMessage.isNotBlank()) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        if (lastErrorMessage.isNotBlank() || lastFfmpegLog.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val report = formatDiagnosticReport(
                                        status = statusMessage,
                                        sourceExtension = sourceExtension,
                                        chapterCount = lockedChapters.size,
                                        ffmpegLog = lastFfmpegLog,
                                        lastError = lastErrorMessage
                                    )
                                    copyTextToClipboard(context, "ABCD Diagnostics", report)
                                    statusMessage = "Copied diagnostic report to clipboard."
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Copy Diagnostics")
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private data class AudioMeta(
    val displayName: String,
    val title: String,
    val artist: String,
    val coverBytes: ByteArray?
)

private fun extractAudioMetadata(context: Context, uri: Uri): AudioMeta {
    var displayName = uri.lastPathSegment ?: "Selected Audio"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (nameIndex >= 0 && cursor.moveToFirst()) {
            displayName = cursor.getString(nameIndex) ?: displayName
        }
    }

    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: ""
        val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: ""
        val cover = retriever.embeddedPicture
        AudioMeta(displayName = displayName, title = title, artist = artist, coverBytes = cover)
    } catch (_: Throwable) {
        AudioMeta(displayName = displayName, title = "", artist = "", coverBytes = null)
    } finally {
        retriever.release()
    }
}

private val baseOpenRouterHttpClient: OkHttpClient by lazy { OkHttpClient() }

suspend fun fetchOpenRouterChapterSummaries(
    apiKey: String,
    useFreeApisOnly: Boolean,
    title: String,
    author: String,
    timeoutSeconds: Int
): String = withContext(Dispatchers.IO) {
    val authorClause = if (author.isNotBlank()) " by $author" else ""
    val prompt =
        "Provide a concise, chapter-by-chapter context summary for the well-known book '$title'$authorClause. " +
                "Format it clearly with Chapter numbers and short summary bullet points so a listener can catch up on context."

    val payload = JSONObject().apply {
        put("model", resolveOpenRouterModel(useFreeApisOnly))
        put("messages", JSONArray().apply {
            put(JSONObject().apply {
                put("role", "user")
                put("content", prompt)
            })
        })
    }

    val safeTimeout = timeoutSeconds.coerceIn(10, 120).toLong()
    val client = baseOpenRouterHttpClient.newBuilder()
        .connectTimeout(safeTimeout, TimeUnit.SECONDS)
        .readTimeout(safeTimeout, TimeUnit.SECONDS)
        .writeTimeout(safeTimeout, TimeUnit.SECONDS)
        .build()

    val requestBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    // guard: pass API key in Authorization header to keep it out of URLs and logs
    val request = Request.Builder()
        .url("https://openrouter.ai/api/v1/chat/completions")
        .addHeader("Authorization", "Bearer $apiKey")
        .addHeader("X-Title", "ABCD")
        .post(requestBody)
        .build()

    client.newCall(request).execute().use { response ->
        val bodyStr = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw RuntimeException("HTTP ${response.code}: $bodyStr")
        }
        val json = JSONObject(bodyStr)
        val choices = json.optJSONArray("choices") ?: return@withContext "No summary returned."
        val firstChoice = choices.optJSONObject(0) ?: return@withContext "No summary returned."
        val message = firstChoice.optJSONObject("message") ?: return@withContext "No summary returned."
        val rawContent = message.opt("content")
        val text = when (rawContent) {
            is String -> rawContent
            is JSONArray -> buildList {
                for (i in 0 until rawContent.length()) {
                    val partText = rawContent.optJSONObject(i)?.optString("text")
                    if (!partText.isNullOrBlank()) add(partText)
                }
            }.joinToString("\n")
            else -> ""
        }
        text.trim().ifBlank { "No summary returned." }
    }
}