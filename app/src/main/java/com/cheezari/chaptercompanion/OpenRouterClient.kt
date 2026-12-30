package com.cheezari.chaptercompanion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val baseOpenRouterHttpClient: OkHttpClient by lazy { OkHttpClient() }

class IncompleteSummaryException(message: String) : RuntimeException(message)

data class ExpectedChapterCountResult(
    val chapterCount: Int,
    val note: String
)

private val CHAPTER_COUNT_SYSTEM_PROMPT = """
    You report the expected total number of chapters in an audiobook or book.
    Follow these rules strictly:
    - Count Prologue and Epilogue if the book includes them, and explain briefly in NOTE.
    - Respond with plain text only in this exact format:
    COUNT: <integer or UNKNOWN>
    NOTE: <short phrase under 10 words>
    - If you are not reasonably sure, output COUNT: UNKNOWN instead of guessing.
""".trimIndent()

private val COUNT_LINE_REGEX = Regex("""COUNT:\s*(\d+)""", RegexOption.IGNORE_CASE)
private val BARE_INT_REGEX = Regex("""^\s*(\d{1,3})\s*$""")
private val NOTE_LINE_REGEX = Regex("""NOTE:\s*(.+)""", RegexOption.IGNORE_CASE)

internal fun buildOpenRouterChapterCountPrompts(
    title: String,
    author: String
): SummaryPromptMessages {
    val cleanTitle = title.trim()
    val authorClause = if (author.isNotBlank()) " by ${author.trim()}" else ""
    return SummaryPromptMessages(
        systemPrompt = CHAPTER_COUNT_SYSTEM_PROMPT,
        userPrompt = """How many chapters are in "$cleanTitle"$authorClause?"""
    )
}

private fun extractOpenRouterMessageContent(bodyStr: String): String {
    val json = JSONObject(bodyStr)
    val choices = json.optJSONArray("choices")
        ?: throw IncompleteSummaryException("Model returned no summary.")
    val firstChoice = choices.optJSONObject(0)
        ?: throw IncompleteSummaryException("Model returned no summary.")
    val message = firstChoice.optJSONObject("message")
        ?: throw IncompleteSummaryException("Model returned no summary.")
    if (firstChoice.optString("finish_reason") == "length") {
        throw IncompleteSummaryException("Model stopped early (response cut off). Keeping previous summary.")
    }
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
    return text.trim().ifBlank {
        throw IncompleteSummaryException("Model returned an empty summary.")
    }
}

internal fun parseOpenRouterSummaryResponse(bodyStr: String): String {
    return extractOpenRouterMessageContent(bodyStr)
}

internal fun parseOpenRouterChapterCountResponse(bodyStr: String): ExpectedChapterCountResult? {
    val text = runCatching { extractOpenRouterMessageContent(bodyStr) }.getOrNull() ?: return null
    val countStr = COUNT_LINE_REGEX.find(text)?.groupValues?.get(1)
        ?: BARE_INT_REGEX.matchEntire(text)?.groupValues?.get(1)
        ?: return null
    val count = countStr.toIntOrNull()?.takeIf { it in 1..500 } ?: return null
    val note = NOTE_LINE_REGEX.find(text)?.groupValues?.get(1)?.trim()?.take(80).orEmpty()
    return ExpectedChapterCountResult(chapterCount = count, note = note)
}

suspend fun fetchOpenRouterChapterSummaries(
    apiKey: String,
    useFreeApisOnly: Boolean,
    promptStyle: SummaryPromptStyle,
    customPrompt: String,
    title: String,
    author: String,
    timeoutSeconds: Int
): String = withContext(Dispatchers.IO) {
    val prompts = buildOpenRouterSummaryPrompts(
        style = promptStyle,
        customPrompt = customPrompt,
        title = title,
        author = author
    )

    val payload = JSONObject().apply {
        put("model", resolveOpenRouterModel(useFreeApisOnly))
        put("temperature", OPENROUTER_SUMMARY_TEMPERATURE)
        put("messages", JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", prompts.systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", prompts.userPrompt)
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
        parseOpenRouterSummaryResponse(bodyStr)
    }
}

suspend fun fetchOpenRouterExpectedChapterCount(
    apiKey: String,
    useFreeApisOnly: Boolean,
    title: String,
    author: String,
    timeoutSeconds: Int
): ExpectedChapterCountResult? = withContext(Dispatchers.IO) {
    val prompts = buildOpenRouterChapterCountPrompts(title = title, author = author)

    val payload = JSONObject().apply {
        put("model", resolveOpenRouterModel(useFreeApisOnly))
        put("temperature", 0.1)
        put("max_tokens", 120)
        put("messages", JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", prompts.systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", prompts.userPrompt)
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
        parseOpenRouterChapterCountResponse(bodyStr)
    }
}
