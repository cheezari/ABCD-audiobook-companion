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

enum class SummaryPromptStyle(val label: String, val shortDescription: String) {
    BULLETS("Bullets", "Short event bullets per chapter."),
    COMPANION("Companion", "Labeled cards with characters, events, and ending status."),
    CUSTOM("Custom", "Uses your own prompt instructions.")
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
    val defaultListeningSpeed: Float = 1.0f
)

fun loadAppPreferences(context: Context): AppPreferencesState {
    val prefs = context.getSharedPreferences("abcd_prefs", Context.MODE_PRIVATE)
    val themeName = prefs.getString("theme_mode", ThemeModeOption.SYSTEM.name)
    val themeMode = runCatching { ThemeModeOption.valueOf(themeName ?: "") }
        .getOrDefault(ThemeModeOption.SYSTEM)

    val accentName = prefs.getString("accent_preset", AccentPreset.AMBER.name)
    val accentPreset = runCatching { AccentPreset.valueOf(accentName ?: "") }
        .getOrDefault(AccentPreset.AMBER)

    val promptStyleName = prefs.getString("summary_prompt_style", SummaryPromptStyle.BULLETS.name)
    val summaryPromptStyle = runCatching { SummaryPromptStyle.valueOf(promptStyleName ?: "") }
        .getOrDefault(SummaryPromptStyle.BULLETS)

    return AppPreferencesState(
        openRouterApiKey = prefs.getString("openrouter_api_key", "") ?: "",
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
        defaultListeningSpeed = snapListeningSpeed(prefs.getFloat("default_listening_speed", 1.0f))
    )
}

fun saveAppPreferences(context: Context, state: AppPreferencesState) {
    val prefs = context.getSharedPreferences("abcd_prefs", Context.MODE_PRIVATE)
    prefs.edit()
        .putString("openrouter_api_key", state.openRouterApiKey.trim())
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

fun validateIntRange(rawText: String, min: Int, max: Int, label: String): String? {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return "$label cannot be empty ($min–$max)."
    val parsed = trimmed.toIntOrNull() ?: return "$label must be a whole number ($min–$max)."
    if (parsed !in min..max) return "$label must be between $min and $max."
    return null
}
fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

suspend fun <T> executeWithRetry(
    maxRetries: Int,
    onRetry: (attempt: Int, maxAttempts: Int, waitMs: Long, reason: String) -> Unit = { _, _, _, _ -> },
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
            val reason = when {
                t is SocketTimeoutException || msg.contains("timeout", ignoreCase = true) -> "Request timed out"
                msg.contains("503") || msg.contains("UNAVAILABLE", ignoreCase = true) -> "Server busy (503)"
                msg.contains("429") -> "Rate limited (429)"
                else -> "Temporary network error"
            }
            onRetry(attempt, safeMaxRetries, waitMs, reason)
            delay(waitMs)
        }
    }

    throw lastError ?: RuntimeException("Operation failed after $safeMaxRetries attempts.")
}

fun formatDiagnosticReport(
    status: String,
    sourceExtension: String,
    chapterCount: Int,
    ffmpegLog: String,
    lastError: String
): String {
    val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    return buildString {
        appendLine("ABCD - Audiobook Chapter Decoder Diagnostic Report")
        appendLine("Generated: $timestamp")
        appendLine("Format: ${sourceExtension.lowercase(Locale.US).ifBlank { "none" }} | Chapters: $chapterCount")
        appendLine("Status: $status")
        if (lastError.isNotBlank()) {
            appendLine("--- Last Error ---")
            appendLine(lastError.trim())
        }
        if (ffmpegLog.isNotBlank()) {
            appendLine("--- FFmpeg Log (Tail) ---")
            appendLine(ffmpegLog.trim().takeLast(2500))
        }
    }
}