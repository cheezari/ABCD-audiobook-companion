package com.cheezari.chaptercompanion

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

const val AUDIO_STATE_PLAYABLE = "PLAYABLE"
const val AUDIO_STATE_SUMMARY_ONLY = "SUMMARY_ONLY"
internal const val LEGACY_LIBRARY_FILE_NAME = "abcd_library_books.json"

private fun normalizeAudioState(raw: String): String {
    return if (raw == AUDIO_STATE_PLAYABLE) AUDIO_STATE_PLAYABLE else AUDIO_STATE_SUMMARY_ONLY
}

sealed interface LegacyLibraryParseResult {
    data class Success(val books: List<SavedBookRecord>) : LegacyLibraryParseResult
    data class Corrupt(val reason: String) : LegacyLibraryParseResult
}

data class ExportRecord(
    val id: String,
    val exportedAtMillis: Long,
    val fileLabel: String,
    val chapterCount: Int
)

data class SavedBookRecord(
    val id: String,
    val title: String,
    val author: String,
    val sourceFileName: String = "",
    val sourceExtension: String = "mp3",
    val coverFilePath: String = "",
    val lastListenedChapter: Int = 1,
    val savedSummaryText: String = "",
    val chapters: List<FinalChapter> = emptyList(),
    val exportHistory: List<ExportRecord> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val totalDurationSeconds: Double? = null,
    val listeningSpeedOverride: Float? = null,
    val isRead: Boolean = false,
    val audioState: String = AUDIO_STATE_SUMMARY_ONLY,
    val currentPositionMs: Long = 0L,
    val highestUnlockedChapter: Int = 0,
    val syncSummariesWithPlayback: Boolean = true,
    val audioFileUri: String? = null,
    val customAccentColor: Int? = null,
    val summaryChapterOffset: Int = 0,
    val accentIntensity: Float = DEFAULT_ACCENT_INTENSITY
) {
    fun toJson(): JSONObject = JSONObject().apply {
        // product: exclude audioFileUri because SAF URIs are device-specific and not portable across backups
        put("id", id)
        put("title", title)
        put("author", author)
        put("sourceFileName", sourceFileName)
        put("sourceExtension", sourceExtension)
        put("coverFilePath", coverFilePath)
        put("lastListenedChapter", lastListenedChapter)
        put("savedSummaryText", savedSummaryText)
        put("updatedAtMillis", updatedAtMillis)
        put("isRead", isRead)
        put("audioState", normalizeAudioState(audioState))
        put("currentPositionMs", currentPositionMs.coerceAtLeast(0L))
        put("highestUnlockedChapter", highestUnlockedChapter.coerceAtLeast(0))
        put("syncSummariesWithPlayback", syncSummariesWithPlayback)
        put("summaryChapterOffset", clampSummaryChapterOffset(summaryChapterOffset))
        put("accentIntensity", clampAccentIntensity(accentIntensity).toDouble())
        if (customAccentColor != null) {
            put("customAccentColor", customAccentColor)
        }
        if (totalDurationSeconds != null && totalDurationSeconds.isFinite() && totalDurationSeconds > 0.0) {
            put("totalDurationSeconds", totalDurationSeconds)
        }
        if (listeningSpeedOverride != null && listeningSpeedOverride.isFinite()) {
            put("listeningSpeedOverride", snapListeningSpeed(listeningSpeedOverride).toDouble())
        }
        put("chapters", JSONArray().apply {
            chapters.forEach { ch ->
                put(JSONObject().apply {
                    put("startSeconds", ch.startSeconds)
                    put("title", ch.title)
                    if (ch.durationSeconds != null && ch.durationSeconds.isFinite() && ch.durationSeconds >= 0.0) {
                        put("durationSeconds", ch.durationSeconds)
                    }
                })
            }
        })
        put("exportHistory", JSONArray().apply {
            exportHistory.forEach { rec ->
                put(JSONObject().apply {
                    put("id", rec.id)
                    put("exportedAtMillis", rec.exportedAtMillis)
                    put("fileLabel", rec.fileLabel)
                    put("chapterCount", rec.chapterCount)
                })
            }
        })
    }

    companion object {
        fun fromJson(obj: JSONObject): SavedBookRecord {
            val chArray = obj.optJSONArray("chapters") ?: JSONArray()
            val parsedChapters = buildList {
                for (i in 0 until chArray.length()) {
                    val item = chArray.optJSONObject(i) ?: continue
                    add(
                        FinalChapter(
                            startSeconds = item.optDouble("startSeconds", 0.0)
                                .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                            title = item.optString("title", "Chapter ${i + 1}"),
                            durationSeconds = if (item.has("durationSeconds") && !item.isNull("durationSeconds")) {
                                item.optDouble("durationSeconds")
                                    .takeIf { it.isFinite() && it >= 0.0 }
                            } else {
                                null
                            }
                        )
                    )
                }
            }

            val histArray = obj.optJSONArray("exportHistory") ?: JSONArray()
            val parsedHistory = buildList {
                for (i in 0 until histArray.length()) {
                    val item = histArray.optJSONObject(i) ?: continue
                    add(
                        ExportRecord(
                            id = item.optString("id", UUID.randomUUID().toString()),
                            exportedAtMillis = item.optLong("exportedAtMillis", 0L),
                            fileLabel = item.optString("fileLabel", "Chapterized Copy"),
                            chapterCount = item.optInt("chapterCount", 0)
                        )
                    )
                }
            }

            val parsedLastListenedChapter = obj.optInt("lastListenedChapter", 1).coerceAtLeast(1)
            val parsedHighestUnlockedChapter = if (
                obj.has("highestUnlockedChapter") && !obj.isNull("highestUnlockedChapter")
            ) {
                obj.optInt("highestUnlockedChapter", 0).coerceAtLeast(0)
            } else {
                parsedLastListenedChapter
            }

            return SavedBookRecord(
                id = obj.optString("id", UUID.randomUUID().toString()),
                title = obj.optString("title", "Untitled Book"),
                author = obj.optString("author", ""),
                sourceFileName = obj.optString("sourceFileName", ""),
                sourceExtension = obj.optString("sourceExtension", "mp3"),
                coverFilePath = obj.optString("coverFilePath", ""),
                lastListenedChapter = parsedLastListenedChapter,
                savedSummaryText = obj.optString("savedSummaryText", ""),
                chapters = parsedChapters,
                exportHistory = parsedHistory,
                updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
                totalDurationSeconds = if (obj.has("totalDurationSeconds") && !obj.isNull("totalDurationSeconds")) {
                    obj.optDouble("totalDurationSeconds")
                        .takeIf { it.isFinite() && it > 0.0 }
                } else {
                    null
                },
                listeningSpeedOverride = if (obj.has("listeningSpeedOverride") && !obj.isNull("listeningSpeedOverride")) {
                    obj.optDouble("listeningSpeedOverride")
                        .takeIf { it.isFinite() }
                        ?.let { snapListeningSpeed(it.toFloat()) }
                } else {
                    null
                },
                isRead = obj.optBoolean("isRead", false),
                audioState = normalizeAudioState(obj.optString("audioState", AUDIO_STATE_SUMMARY_ONLY)),
                currentPositionMs = obj.optLong("currentPositionMs", 0L).coerceAtLeast(0L),
                highestUnlockedChapter = parsedHighestUnlockedChapter,
                syncSummariesWithPlayback = obj.optBoolean("syncSummariesWithPlayback", true),
                customAccentColor = if (obj.has("customAccentColor") && !obj.isNull("customAccentColor")) {
                    obj.optInt("customAccentColor")
                } else {
                    null
                },
                summaryChapterOffset = clampSummaryChapterOffset(obj.optInt("summaryChapterOffset", 0)),
                accentIntensity = if (obj.has("accentIntensity") && !obj.isNull("accentIntensity")) {
                    clampAccentIntensity(obj.optDouble("accentIntensity", DEFAULT_ACCENT_INTENSITY.toDouble()).toFloat())
                } else {
                    DEFAULT_ACCENT_INTENSITY
                }
            )
        }
    }
}

const val LIBRARY_BACKUP_FORMAT = "abcd_library_backup"
const val LIBRARY_BACKUP_VERSION = 1
private const val MAX_IMPORT_BACKUP_BYTES = 25 * 1024 * 1024
private const val MAX_COVER_BACKUP_BYTES = 1024 * 1024

data class LibraryImportMergeResult(
    val mergedBooks: List<SavedBookRecord>,
    val addedCount: Int,
    val updatedCount: Int
)

fun mergeImportedBooks(
    existing: List<SavedBookRecord>,
    imported: List<SavedBookRecord>
): LibraryImportMergeResult {
    val dedupedImported = LinkedHashMap<String, SavedBookRecord>()
    imported.forEach { book ->
        val current = dedupedImported[book.id]
        if (current == null || book.updatedAtMillis >= current.updatedAtMillis) {
            dedupedImported[book.id] = book
        }
    }

    val mergedMap = existing.associateBy { it.id }.toMutableMap()
    var addedCount = 0
    var updatedCount = 0

    dedupedImported.values.forEach { incoming ->
        val existingBook = mergedMap[incoming.id]
        if (existingBook != null) {
            val coverPath = incoming.coverFilePath.ifBlank { existingBook.coverFilePath }
            // guard: keep audioState aligned with local book_files rows because backups omit SAF URIs
            val hasLocalAudioFile = !existingBook.audioFileUri.isNullOrBlank()
            val reconciledAudioState = if (hasLocalAudioFile) {
                AUDIO_STATE_PLAYABLE
            } else {
                AUDIO_STATE_SUMMARY_ONLY
            }
            mergedMap[incoming.id] = incoming.copy(
                coverFilePath = coverPath,
                audioState = reconciledAudioState,
                audioFileUri = existingBook.audioFileUri,
                customAccentColor = incoming.customAccentColor ?: existingBook.customAccentColor
            )
            updatedCount += 1
        } else {
            mergedMap[incoming.id] = incoming.copy(
                audioState = AUDIO_STATE_SUMMARY_ONLY,
                audioFileUri = null
            )
            addedCount += 1
        }
    }

    return LibraryImportMergeResult(
        mergedBooks = mergedMap.values.sortedByDescending { it.updatedAtMillis },
        addedCount = addedCount,
        updatedCount = updatedCount
    )
}

fun defaultLibraryBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
    val datePart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
    return "abcd_library_backup_$datePart.json"
}

fun formatLibraryExportSummary(bookCount: Int): String {
    return if (bookCount == 1) {
        "Exported 1 book to backup."
    } else {
        "Exported $bookCount books to backup."
    }
}

fun formatLibraryImportSummary(result: LibraryImportMergeResult): String {
    return when {
        result.updatedCount == 0 -> {
            val noun = if (result.addedCount == 1) "book" else "books"
            "Imported ${result.addedCount} $noun."
        }
        result.addedCount == 0 -> {
            val noun = if (result.updatedCount == 1) "book" else "books"
            "Updated ${result.updatedCount} $noun from backup."
        }
        else -> {
            "Imported ${result.addedCount} new and updated ${result.updatedCount} existing."
        }
    }
}

private val baseHttpClient: OkHttpClient by lazy { OkHttpClient() }

fun parseLegacyLibraryJson(rawText: String): LegacyLibraryParseResult {
    if (rawText.isBlank()) return LegacyLibraryParseResult.Success(emptyList())
    return try {
        val array = JSONArray(rawText)
        val books = buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i)
                    ?: return LegacyLibraryParseResult.Corrupt("Book entry at index $i is not a JSON object.")
                add(SavedBookRecord.fromJson(obj))
            }
        }.sortedByDescending { it.updatedAtMillis }
        LegacyLibraryParseResult.Success(books)
    } catch (e: Exception) {
        // guard: omit exception text because org.json errors can echo book titles or summaries
        LegacyLibraryParseResult.Corrupt("Legacy library JSON could not be parsed (${e.javaClass.simpleName}).")
    }
}

private fun libraryFile(context: Context): File =
    File(context.filesDir, LEGACY_LIBRARY_FILE_NAME)

private fun coversDir(context: Context): File =
    File(context.filesDir, "book_covers").apply { mkdirs() }

fun loadSavedBooks(context: Context): List<SavedBookRecord> {
    val file = libraryFile(context)
    if (!file.exists()) return emptyList()
    return try {
        when (val result = parseLegacyLibraryJson(file.readText())) {
            is LegacyLibraryParseResult.Success -> result.books
            is LegacyLibraryParseResult.Corrupt -> emptyList()
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveSavedBooks(context: Context, books: List<SavedBookRecord>) {
    val array = JSONArray()
    books.forEach { array.put(it.toJson()) }
    val target = libraryFile(context)
    val temp = File(target.parentFile, "${target.name}.tmp")
    val jsonText = array.toString(2)
    temp.writeText(jsonText)
    if (!temp.renameTo(target)) {
        target.writeText(jsonText)
        temp.delete()
    }
}

private const val MAX_COVER_IMAGE_DIMENSION_PX = 1024
private const val MAX_COVER_INPUT_BYTES = 20 * 1024 * 1024

private fun decodeDownsampledBitmap(bytes: ByteArray, maxDimensionPx: Int = MAX_COVER_IMAGE_DIMENSION_PX): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDimensionPx * 2 || bounds.outHeight / sampleSize > maxDimensionPx * 2) {
        sampleSize *= 2
    }
    val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions) ?: return null
    val largestSide = maxOf(decoded.width, decoded.height)
    if (largestSide <= maxDimensionPx) return decoded

    val scale = maxDimensionPx.toFloat() / largestSide.toFloat()
    val targetWidth = (decoded.width * scale).toInt().coerceAtLeast(1)
    val targetHeight = (decoded.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
    if (scaled !== decoded) {
        decoded.recycle()
    }
    return scaled
}

fun saveCoverBytesToDisk(context: Context, bookId: String, bytes: ByteArray?): String {
    if (bytes == null || bytes.isEmpty()) return ""
    // perf: downsample large gallery covers before compressing to JPEG to cap memory and backup size
    val decoded = decodeDownsampledBitmap(bytes) ?: return ""
    // guard: sanitize imported book IDs to prevent path traversal in cover directory
    val safeId = bookId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { UUID.randomUUID().toString() }
    val outFile = File(coversDir(context), "$safeId.jpg")
    try {
        FileOutputStream(outFile).use { fos ->
            decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
    } finally {
        decoded.recycle()
    }
    return outFile.absolutePath
}

fun saveCoverUriToDisk(context: Context, bookId: String, uri: Uri): String {
    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_COVER_INPUT_BYTES) return ""
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }.getOrNull() ?: return ""
    return saveCoverBytesToDisk(context, bookId, bytes)
}

suspend fun exportLibraryBackupToUri(
    context: Context,
    books: List<SavedBookRecord>,
    destUri: Uri
): Int = withContext(Dispatchers.IO) {
    val booksArray = JSONArray()
    books.forEach { book ->
        val bookJson = book.toJson()
        // guard: omit internal app file paths from portable backup files
        bookJson.remove("coverFilePath")
        if (book.coverFilePath.isNotBlank()) {
            val coverFile = File(book.coverFilePath)
            if (coverFile.isFile && coverFile.length() in 1..MAX_COVER_BACKUP_BYTES) {
                val coverBytes = runCatching { coverFile.readBytes() }.getOrNull()
                if (coverBytes != null && coverBytes.isNotEmpty()) {
                    bookJson.put("coverBase64", Base64.encodeToString(coverBytes, Base64.NO_WRAP))
                }
            }
        }
        booksArray.put(bookJson)
    }

    val root = JSONObject().apply {
        put("format", LIBRARY_BACKUP_FORMAT)
        put("version", LIBRARY_BACKUP_VERSION)
        put("exportedAtMillis", System.currentTimeMillis())
        put("books", booksArray)
    }

    val outputStream = context.contentResolver.openOutputStream(destUri, "wt")
        ?: context.contentResolver.openOutputStream(destUri)
        ?: throw IllegalStateException("Could not open backup destination.")

    outputStream.use { out ->
        out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        out.flush()
    }
    books.size
}

suspend fun importLibraryBackupFromUri(
    context: Context,
    sourceUri: Uri
): List<SavedBookRecord> = withContext(Dispatchers.IO) {
    val inputStream = context.contentResolver.openInputStream(sourceUri)
        ?: throw IllegalStateException("Could not open backup file.")

    val rawBytes = inputStream.use { input ->
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > MAX_IMPORT_BACKUP_BYTES) {
                throw IllegalArgumentException("Backup file is too large.")
            }
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    }

    val trimmed = String(rawBytes, Charsets.UTF_8).trim()
    if (trimmed.isBlank()) {
        throw IllegalArgumentException("Backup file is empty.")
    }

    val booksArray = when {
        trimmed.startsWith("{") -> {
            val obj = JSONObject(trimmed)
            val fmt = obj.optString("format", "")
            if (fmt.isNotBlank() && fmt != LIBRARY_BACKUP_FORMAT) {
                throw IllegalArgumentException("Not a valid ABCD library backup file.")
            }
            obj.optJSONArray("books")
                ?: throw IllegalArgumentException("Backup file is missing a books list.")
        }
        trimmed.startsWith("[") -> JSONArray(trimmed)
        else -> throw IllegalArgumentException("Not a valid JSON backup file.")
    }

    buildList {
        for (i in 0 until booksArray.length()) {
            val item = booksArray.optJSONObject(i) ?: continue
            val parsed = SavedBookRecord.fromJson(item)
            val safeId = parsed.id.trim().ifBlank { UUID.randomUUID().toString() }
            val coverBase64 = item.optString("coverBase64", "")
            val restoredCoverPath = if (coverBase64.isNotBlank()) {
                runCatching { Base64.decode(coverBase64, Base64.DEFAULT) }
                    .getOrNull()
                    ?.let { saveCoverBytesToDisk(context, safeId, it) }
                    .orEmpty()
            } else {
                ""
            }
            add(parsed.copy(id = safeId, coverFilePath = restoredCoverPath))
        }
    }
}

data class OpenLibraryCoverCandidate(
    val coverId: Int,
    val title: String,
    val subtitle: String,
    val previewBytes: ByteArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OpenLibraryCoverCandidate) return false
        return coverId == other.coverId &&
            title == other.title &&
            subtitle == other.subtitle &&
            previewBytes.contentEquals(other.previewBytes)
    }

    override fun hashCode(): Int {
        var result = coverId
        result = 31 * result + title.hashCode()
        result = 31 * result + subtitle.hashCode()
        result = 31 * result + (previewBytes?.contentHashCode() ?: 0)
        return result
    }
}

internal fun parseOpenLibraryCoverCandidates(
    jsonBody: String,
    maxCount: Int = 6
): List<OpenLibraryCoverCandidate> {
    if (jsonBody.isBlank() || maxCount <= 0) return emptyList()
    val docs = runCatching { JSONObject(jsonBody).optJSONArray("docs") }.getOrNull() ?: return emptyList()
    val seenIds = mutableSetOf<Int>()
    val candidates = mutableListOf<OpenLibraryCoverCandidate>()
    for (i in 0 until docs.length()) {
        if (candidates.size >= maxCount) break
        val item = docs.optJSONObject(i) ?: continue
        val coverId = item.optInt("cover_i", -1)
        if (coverId <= 0 || !seenIds.add(coverId)) continue
        val title = item.optString("title", "").trim().ifBlank { "Untitled" }
        val author = item.optJSONArray("author_name")?.optString(0, "")?.trim().orEmpty()
        val year = item.optInt("first_publish_year", 0)
        val subtitle = buildList {
            if (author.isNotBlank()) add(author)
            if (year > 0) add(year.toString())
        }.joinToString(" • ")
        candidates.add(
            OpenLibraryCoverCandidate(
                coverId = coverId,
                title = title,
                subtitle = subtitle
            )
        )
    }
    return candidates
}

fun readImageBytesFromClipboard(context: Context): ByteArray? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = clipboard.primaryClip ?: return null
    for (i in 0 until clip.itemCount) {
        val uri = clip.getItemAt(i)?.uri ?: continue
        if (uri.scheme != "content") continue
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        if (mime.isNotBlank() && !mime.startsWith("image/", ignoreCase = true)) continue
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_COVER_INPUT_BYTES) return@use null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        }.getOrNull()
        if (bytes != null && bytes.isNotEmpty()) return bytes
    }
    return null
}

suspend fun searchOpenLibraryCoverCandidates(
    title: String,
    author: String,
    maxCount: Int = 6
): List<OpenLibraryCoverCandidate> = withContext(Dispatchers.IO) {
    if (title.isBlank() || maxCount <= 0) return@withContext emptyList()
    val client = baseHttpClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    try {
        val qTitle = URLEncoder.encode(title.trim(), "UTF-8")
        val qAuthor = if (author.isNotBlank()) "&author=" + URLEncoder.encode(author.trim(), "UTF-8") else ""
        val searchUrl = "https://openlibrary.org/search.json?title=$qTitle$qAuthor&limit=10&fields=title,author_name,cover_i,first_publish_year"
        val searchReq = Request.Builder().url(searchUrl).build()
        val parsed = client.newCall(searchReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            parseOpenLibraryCoverCandidates(resp.body?.string().orEmpty(), maxCount = maxCount)
        }
        if (parsed.isEmpty()) return@withContext emptyList()

        coroutineScope {
            parsed.map { candidate ->
                async(Dispatchers.IO) {
                    val thumbUrl = "https://covers.openlibrary.org/b/id/${candidate.coverId}-M.jpg?default=false"
                    val bytes = runCatching {
                        client.newCall(Request.Builder().url(thumbUrl).build()).execute().use { resp ->
                            if (!resp.isSuccessful) null else resp.body?.bytes()?.takeIf { it.isNotEmpty() }
                        }
                    }.getOrNull()
                    if (bytes != null) candidate.copy(previewBytes = bytes) else null
                }
            }.awaitAll().filterNotNull()
        }
    } catch (_: Throwable) {
        emptyList()
    }
}

suspend fun downloadOpenLibraryCoverToDisk(
    context: Context,
    bookId: String,
    candidate: OpenLibraryCoverCandidate
): String = withContext(Dispatchers.IO) {
    val client = baseHttpClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
    val imgUrl = "https://covers.openlibrary.org/b/id/${candidate.coverId}-L.jpg?default=false"
    val largeBytes = runCatching {
        client.newCall(Request.Builder().url(imgUrl).build()).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()?.takeIf { it.isNotEmpty() }
        }
    }.getOrNull()
    val bytesToSave = largeBytes ?: candidate.previewBytes ?: return@withContext ""
    saveCoverBytesToDisk(context, bookId, bytesToSave)
}

suspend fun fetchBookCoverFromOpenLibrary(
    context: Context,
    bookId: String,
    title: String,
    author: String
): String = withContext(Dispatchers.IO) {
    if (title.isBlank()) return@withContext ""
    val client = baseHttpClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    try {
        val qTitle = URLEncoder.encode(title.trim(), "UTF-8")
        val qAuthor = if (author.isNotBlank()) "&author=" + URLEncoder.encode(author.trim(), "UTF-8") else ""
        val searchUrl = "https://openlibrary.org/search.json?title=$qTitle$qAuthor&limit=1"
        val searchReq = Request.Builder().url(searchUrl).build()
        val coverId: Int? = client.newCall(searchReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val docs = JSONObject(body).optJSONArray("docs") ?: return@use null
            val first = docs.optJSONObject(0) ?: return@use null
            val id = first.optInt("cover_i", -1)
            if (id > 0) id else null
        } ?: return@withContext ""

        val imgUrl = "https://covers.openlibrary.org/b/id/$coverId-L.jpg"
        val imgReq = Request.Builder().url(imgUrl).build()
        client.newCall(imgReq).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext ""
            val bytes = resp.body?.bytes() ?: return@withContext ""
            saveCoverBytesToDisk(context, bookId, bytes)
        }
    } catch (_: Throwable) {
        ""
    }
}

fun formatCacheSizeLabel(context: Context): String {
    val bytes = calculateCacheBytes(context)
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

fun calculateCacheBytes(context: Context): Long {
    fun dirBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
    return dirBytes(context.cacheDir) + dirBytes(context.externalCacheDir)
}

fun clearAppCacheFiles(context: Context) {
    fun cleanDir(dir: File?) {
        if (dir == null || !dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                child.deleteRecursively()
            } else {
                child.delete()
            }
        }
    }
    cleanDir(context.cacheDir)
    cleanDir(context.externalCacheDir)
}
