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
