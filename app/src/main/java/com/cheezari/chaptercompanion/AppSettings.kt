package com.cheezari.chaptercompanion

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ThemeModeOption(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class LibraryFilterOption(val label: String) {
    ALL("All"),
    BOOKS("Books"),
    SAVED_SUMMARIES("Summaries"),
    READ("Read")
}

enum class LibrarySortOption(val label: String) {
    RECENT("Recent"),
    TITLE("Title"),
    AUTHOR("Author"),
    PROGRESS("Progress")
}

enum class AccentPreset(val label: String, val hexColor: Long) {
    AMBER("Warm Amber", 0xFFD49A2A),
    SAGE("Forest Sage", 0xFF5A8F7B),
    SLATE_BLUE("Nordic Slate", 0xFF5C7AEA),
    TERRACOTTA("Terracotta", 0xFFC86D51),
    PLUM("Quiet Plum", 0xFF8C6BB1)
}

const val OPENROUTER_FREE_MODEL = "openrouter/free"
const val OPENROUTER_AUTO_MODEL = "openrouter/auto"
const val OPENROUTER_SUMMARY_TEMPERATURE = 0.3

enum class SummaryPromptStyle(val label: String) {
    BULLETS("Bullets"),
    COMPANION("Companion"),
    PREMIUM("Premium"),
    CUSTOM("Custom")
}

data class SummaryPromptMessages(
    val systemPrompt: String,
    val userPrompt: String
)

private val BULLETS_SYSTEM_PROMPT = """
    You write spoiler-safe audiobook chapter recaps for listeners catching up on a book.
    Follow these rules strictly:
    - Start directly with Prologue or Chapter 1. Do not add an intro, title, or closing note.
    - Cover every chapter in order. Never group chapters (never write "Chapters 1-3").
    - Never mention or hint at events from later chapters.
    - Use plain text only. Do not use Markdown (no **, *, #, or ---).
    - Name specific characters, places, and plot actions. Avoid vague filler like "things get tense."
    - If you are unsure of exact chapter details for a lesser-known book, say "Details unavailable" instead of inventing plot points.

    Use this exact format for every chapter:
    Chapter 1: <Short Chapter Title or 3-5 Word Topic>
    • <Key event 1>
    • <Key event 2>
    • <Key event 3 (optional)>
""".trimIndent()

private val COMPANION_SYSTEM_PROMPT = """
    You write spoiler-safe audiobook recaps so a listener can resume after a break.
    Follow these rules strictly:
    - Start directly with Prologue or Chapter 1. No intro or outro text.
    - One section per chapter. Never merge chapters.
    - Do not reveal or foreshadow events from future chapters.
    - Plain text only. Never use Markdown (no **, *, _, or #).
    - Keep each line concrete and specific. Avoid phrases like "In this chapter."

    Use this exact layout for every chapter:
    Chapter 1: <Short Title or Topic>
    Characters: <2-5 main characters in this chapter>
    Events: <2-3 concise sentences of what actually happens>
    Status: <1 sentence on where the plot or characters stand at chapter end>
""".trimIndent()

fun resolveOpenRouterModel(useFreeApisOnly: Boolean): String {
    return if (useFreeApisOnly) OPENROUTER_FREE_MODEL else OPENROUTER_AUTO_MODEL
}

fun buildOpenRouterSummaryPrompts(
    style: SummaryPromptStyle,
    customPrompt: String,
    title: String,
    author: String
): SummaryPromptMessages {
    val authorClause = if (author.isNotBlank()) " by $author" else ""
    return when (style) {
        SummaryPromptStyle.BULLETS -> SummaryPromptMessages(
            systemPrompt = BULLETS_SYSTEM_PROMPT,
            userPrompt = """Write a chapter-by-chapter recap for "$title"$authorClause."""
        )
        SummaryPromptStyle.COMPANION -> SummaryPromptMessages(
            systemPrompt = COMPANION_SYSTEM_PROMPT,
            userPrompt = """Create spoiler-safe catch-up cards for "$title"$authorClause."""
        )
        SummaryPromptStyle.PREMIUM -> SummaryPromptMessages(
            systemPrompt = "You write spoiler-safe audiobook chapter summaries. Follow every content and formatting rule in the user prompt strictly.",
            userPrompt = buildExternalAiSummaryPrompt(title = title, author = author)
        )
        SummaryPromptStyle.CUSTOM -> {
            val trimmed = customPrompt.trim()
            if (trimmed.isEmpty()) {
                SummaryPromptMessages(
                    systemPrompt = BULLETS_SYSTEM_PROMPT,
                    userPrompt = """Write a chapter-by-chapter recap for "$title"$authorClause."""
                )
            } else {
                SummaryPromptMessages(
                    systemPrompt = trimmed,
                    userPrompt = """Provide a chapter-by-chapter summary for "$title"$authorClause."""
                )
            }
        }
    }
}

fun buildExternalAiSummaryPrompt(title: String, author: String): String {
    val cleanTitle = title.trim().ifBlank { "this book" }
    val authorClause = if (author.isNotBlank()) " by ${author.trim()}" else ""
    return """
        Write a spoiler-safe chapter-by-chapter summary of "$cleanTitle"$authorClause for my audiobook companion app.

        Content and pacing rules:
        - Use the book's real structure (Chapter 1, Chapter 2... or Part 1, Part 2... plus Prologue/Epilogue if present).
        - Use the book's real chapter title ONLY if the book actually has one (for example: "Chapter 1: The Boy Who Lived"). If chapters are untitled, write ONLY "Chapter 1" with no invented title or theme.
        - Never merge chapters (never write "Chapters 1-3").
        - Keep every chapter strictly spoiler-free for later chapters. Do not foreshadow future events.
        - Write in plain prose. Do NOT use bullet points, beat labels, bold text, or a closing "Status:" line.
        - Put each distinct event or scene shift in its own separate paragraph instead of combining multiple events into one paragraph.
        - Keep each event balanced and crisp (1-2 clear sentences per event): name the key characters, what specifically happens, and why it matters, while skipping minor side details and play-by-play dialogue. Avoid both vague generalities and overly dense recaps.
        - Scale the number of events to each chapter's actual length and importance:
          - Short or transitional chapter: 1 to 2 events.
          - Standard chapter: 2 to 3 events.
          - Long or major chapter: 3 to 4 events.

        Strict formatting rules:
        - Put the ENTIRE summary inside ONE ```text code block so I can copy exact line breaks with one tap.
        - Inside the code block, output ONLY the summary. No greeting, book title header, or closing note.
        - Plain text only inside the code block (no **, *, #, or ---).
        - Leave ONE blank line between every event paragraph, and ONE blank line before each new chapter heading.

        Follow this exact layout inside the code block:
        Chapter 1: Real Title If One Exists
        First event in 1-2 clear sentences naming the characters, the specific action, and its key takeaway.

        Second event on its own line in 1-2 clear sentences, separated by a blank line.

        Chapter 2
        Single balanced event in 1-2 clear sentences for a short transitional chapter.
    """.trimIndent()
}

data class AppPreferencesState(
    val openRouterApiKey: String = "",
    val useFreeApisOnly: Boolean = true,
    val summaryPromptStyle: SummaryPromptStyle = SummaryPromptStyle.BULLETS,
    val customSummaryPrompt: String = "",
    val defaultNoiseDb: Int = -20,
    val defaultSilenceSec: Int = 2,
    val maxRetries: Int = 3,
    val timeoutSeconds: Int = 30,
    val themeMode: ThemeModeOption = ThemeModeOption.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.AMBER,
    val matchCoverAccent: Boolean = true,
    val useDynamicColor: Boolean = false,
    val defaultListeningSpeed: Float = 1.0f,
    val skipSilenceEnabled: Boolean = false,
    val volumeBoostDb: Int = 0,
    val jumpSeconds: Int = 15,
    val autoRewindSeconds: Int = 3,
    val showUnadjustedPlayerTime: Boolean = false,
    val libraryFilter: LibraryFilterOption = LibraryFilterOption.ALL,
    val librarySort: LibrarySortOption = LibrarySortOption.RECENT,
    val betaUpdatesEnabled: Boolean = false
)

fun clampVolumeBoostDb(raw: Int): Int = raw.coerceIn(0, 15)

fun normalizeJumpSeconds(raw: Int): Int = if (raw == 30) 30 else 15

fun clampAutoRewindSeconds(raw: Int): Int = raw.coerceIn(0, 10)

const val APP_PREFS_NAME = "abcd_prefs"
// mirror: backup_rules.xml and data_extraction_rules.xml exclude abcd_secrets.xml from backups.
const val SECRETS_PREFS_NAME = "abcd_secrets"
private const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"

internal fun resolveMigratedSecret(secretValue: String?, legacyValue: String?): Pair<String, Boolean> {
    val resolved = secretValue?.trim().orEmpty().ifEmpty { legacyValue?.trim().orEmpty() }
    return resolved to (legacyValue != null)
}

fun loadAppPreferences(context: Context): AppPreferencesState {
    val prefs = context.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
    val secretPrefs = context.getSharedPreferences(SECRETS_PREFS_NAME, Context.MODE_PRIVATE)
    val (openRouterApiKey, shouldRemoveLegacy) = resolveMigratedSecret(
        secretValue = secretPrefs.getString(KEY_OPENROUTER_API_KEY, null),
        legacyValue = prefs.getString(KEY_OPENROUTER_API_KEY, null)
    )
    if (shouldRemoveLegacy) {
        if (openRouterApiKey.isNotBlank()) {
            secretPrefs.edit().putString(KEY_OPENROUTER_API_KEY, openRouterApiKey).apply()
        }
        prefs.edit().remove(KEY_OPENROUTER_API_KEY).apply()
    }

    val themeName = prefs.getString("theme_mode", ThemeModeOption.SYSTEM.name)
    val themeMode = runCatching { ThemeModeOption.valueOf(themeName ?: "") }
        .getOrDefault(ThemeModeOption.SYSTEM)

    val accentName = prefs.getString("accent_preset", AccentPreset.AMBER.name)
    val accentPreset = runCatching { AccentPreset.valueOf(accentName ?: "") }
        .getOrDefault(AccentPreset.AMBER)

    val promptStyleName = prefs.getString("summary_prompt_style", SummaryPromptStyle.BULLETS.name)
    val summaryPromptStyle = runCatching { SummaryPromptStyle.valueOf(promptStyleName ?: "") }
        .getOrDefault(SummaryPromptStyle.BULLETS)

    val libraryFilterName = prefs.getString("library_filter", LibraryFilterOption.ALL.name)
    val libraryFilter = runCatching { LibraryFilterOption.valueOf(libraryFilterName ?: "") }
        .getOrDefault(LibraryFilterOption.ALL)

    val librarySortName = prefs.getString("library_sort", LibrarySortOption.RECENT.name)
    val librarySort = runCatching { LibrarySortOption.valueOf(librarySortName ?: "") }
        .getOrDefault(LibrarySortOption.RECENT)

    return AppPreferencesState(
        openRouterApiKey = openRouterApiKey,
        useFreeApisOnly = prefs.getBoolean("use_free_apis_only", true),
        summaryPromptStyle = summaryPromptStyle,
        customSummaryPrompt = prefs.getString("custom_summary_prompt", "") ?: "",
        defaultNoiseDb = prefs.getInt("default_noise_db", -20).coerceIn(-80, 0),
        defaultSilenceSec = prefs.getInt("default_silence_sec", 2).coerceIn(1, 60),
        maxRetries = prefs.getInt("max_retries", 3).coerceIn(1, 5),
        timeoutSeconds = prefs.getInt("timeout_seconds", 30).coerceIn(10, 120),
        themeMode = themeMode,
        accentPreset = accentPreset,
        matchCoverAccent = prefs.getBoolean("match_cover_accent", true),
        useDynamicColor = prefs.getBoolean("use_dynamic_color", false),
        defaultListeningSpeed = snapListeningSpeed(prefs.getFloat("default_listening_speed", 1.0f)),
        skipSilenceEnabled = prefs.getBoolean("skip_silence_enabled", false),
        volumeBoostDb = clampVolumeBoostDb(prefs.getInt("volume_boost_db", 0)),
        jumpSeconds = normalizeJumpSeconds(prefs.getInt("jump_seconds", 15)),
        autoRewindSeconds = clampAutoRewindSeconds(prefs.getInt("auto_rewind_seconds", 3)),
        showUnadjustedPlayerTime = prefs.getBoolean("show_unadjusted_player_time", false),
        libraryFilter = libraryFilter,
        librarySort = librarySort,
        betaUpdatesEnabled = prefs.getBoolean("beta_updates_enabled", false)
    )
}

fun saveAppPreferences(context: Context, state: AppPreferencesState) {
    val prefs = context.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
    val secretPrefs = context.getSharedPreferences(SECRETS_PREFS_NAME, Context.MODE_PRIVATE)
    val trimmedKey = state.openRouterApiKey.trim()
    secretPrefs.edit().apply {
        if (trimmedKey.isEmpty()) remove(KEY_OPENROUTER_API_KEY) else putString(KEY_OPENROUTER_API_KEY, trimmedKey)
    }.apply()
    prefs.edit()
        .remove(KEY_OPENROUTER_API_KEY)
        .putBoolean("use_free_apis_only", state.useFreeApisOnly)
        .putString("summary_prompt_style", state.summaryPromptStyle.name)
        .putString("custom_summary_prompt", state.customSummaryPrompt.trim())
        .putInt("default_noise_db", state.defaultNoiseDb.coerceIn(-80, 0))
        .putInt("default_silence_sec", state.defaultSilenceSec.coerceIn(1, 60))
        .putInt("max_retries", state.maxRetries.coerceIn(1, 5))
        .putInt("timeout_seconds", state.timeoutSeconds.coerceIn(10, 120))
        .putString("theme_mode", state.themeMode.name)
        .putString("accent_preset", state.accentPreset.name)
        .putBoolean("match_cover_accent", state.matchCoverAccent)
        .putBoolean("use_dynamic_color", state.useDynamicColor)
        .putFloat("default_listening_speed", snapListeningSpeed(state.defaultListeningSpeed))
        .putBoolean("skip_silence_enabled", state.skipSilenceEnabled)
        .putInt("volume_boost_db", clampVolumeBoostDb(state.volumeBoostDb))
        .putInt("jump_seconds", normalizeJumpSeconds(state.jumpSeconds))
        .putInt("auto_rewind_seconds", clampAutoRewindSeconds(state.autoRewindSeconds))
        .putBoolean("show_unadjusted_player_time", state.showUnadjustedPlayerTime)
        .putString("library_filter", state.libraryFilter.name)
        .putString("library_sort", state.librarySort.name)
        .putBoolean("beta_updates_enabled", state.betaUpdatesEnabled)
        .apply()
}

fun updateAndSavePreferences(
    context: Context,
    current: AppPreferencesState,
    transform: (AppPreferencesState) -> AppPreferencesState
): AppPreferencesState {
    val updated = transform(current)
    saveAppPreferences(context, updated)
    return updated
}

fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun readTextFromClipboard(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = clipboard?.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
}

suspend fun <T> executeWithRetry(
    maxRetries: Int,
    block: suspend () -> T
): T {
    val safeMaxRetries = maxRetries.coerceIn(1, 5)
    var lastError: Throwable? = null

    for (attempt in 1..safeMaxRetries) {
        try {
            return block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            lastError = t
            val msg = t.message.orEmpty()
            val isRetryable = t is SocketTimeoutException ||
                    t is IOException ||
                    msg.contains("timeout", ignoreCase = true) ||
                    msg.contains("503") ||
                    msg.contains("502") ||
                    msg.contains("504") ||
                    msg.contains("429") ||
                    msg.contains("UNAVAILABLE", ignoreCase = true)

            if (!isRetryable || attempt >= safeMaxRetries) {
                throw t
            }

            val waitMs = (1000L * (1L shl (attempt - 1))).coerceAtMost(8000L)
            delay(waitMs)
        }
    }

    throw lastError ?: RuntimeException("Operation failed after $safeMaxRetries attempts.")
}

private val OPENROUTER_KEY_REGEX = Regex("""sk-or-[A-Za-z0-9_-]+""")
private val CONTENT_URI_REGEX = Regex("""content://[^\s'"]+""")
private val FILE_URI_REGEX = Regex("""file://[^\s'"]+""")
private val DEVICE_PATH_REGEX = Regex("""/(?:storage|sdcard|data|mnt|proc)/[^\s'":]+""")
private val FFMPEG_QUOTED_PATH_REGEX = Regex("""\b(from|to)\s+'[^']*'""", RegexOption.IGNORE_CASE)
private val METADATA_LINE_REGEX = Regex(
    """^(\s*(?:title|artist|album|album_artist|composer|comment|author|description|synopsis)\s*[:=])[^\r\n]*$""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
)

fun redactDiagnosticText(raw: String): String {
    if (raw.isEmpty()) return raw
    // order: redact quoted FFmpeg paths before bare paths so spaces inside filenames do not leak.
    return raw
        .replace(FFMPEG_QUOTED_PATH_REGEX) { "${it.groupValues[1]} '[REDACTED_PATH]'" }
        .replace(OPENROUTER_KEY_REGEX, "[REDACTED_KEY]")
        .replace(CONTENT_URI_REGEX, "[REDACTED_URI]")
        .replace(FILE_URI_REGEX, "[REDACTED_PATH]")
        .replace(DEVICE_PATH_REGEX, "[REDACTED_PATH]")
        .replace(METADATA_LINE_REGEX) { "${it.groupValues[1]} [REDACTED]" }
}

fun formatDiagnosticReport(
    status: String,
    sourceExtension: String,
    chapterCount: Int,
    ffmpegLog: String,
    lastError: String
): String {
    val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    val safeStatus = redactDiagnosticText(status)
    val safeError = redactDiagnosticText(lastError.trim())
    // guard: redact before tail truncation so a boundary cut never leaves a partial key or path suffix.
    val safeLogTail = redactDiagnosticText(ffmpegLog.trim()).takeLast(2500)
    return buildString {
        appendLine("ABCD - Audiobook Chapter Decoder Diagnostic Report")
        appendLine("Generated: $timestamp")
        appendLine("Format: ${sourceExtension.lowercase(Locale.US).ifBlank { "none" }} | Chapters: $chapterCount")
        appendLine("Status: $safeStatus")
        if (safeError.isNotBlank()) {
            appendLine("--- Last Error ---")
            appendLine(safeError)
        }
        if (safeLogTail.isNotBlank()) {
            appendLine("--- FFmpeg Log (Tail) ---")
            appendLine(safeLogTail)
        }
    }
}