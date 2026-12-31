package com.cheezari.chaptercompanion

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

const val MIN_LISTENING_SPEED = 1.0f
const val MAX_LISTENING_SPEED = 2.5f
const val LISTENING_SPEED_STEP = 0.05f
val LISTENING_SPEED_PRESETS = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f)

data class SilencePause(
    val id: Long,
    val startSeconds: Double,
    val silenceDurationSeconds: Double? = null, // null = manually inserted break
    val isSelected: Boolean = true,
    val presetOption: String = "[Sequential Chapter]",
    val customTitle: String = ""
)

data class FinalChapter(
    val startSeconds: Double,
    val title: String,
    val durationSeconds: Double? = null
)

data class RawProbedChapter(
    val startSeconds: Double,
    val endSeconds: Double?,
    val rawTitle: String?
)

data class AudioBookMetadata(
    val displayName: String,
    val extension: String,
    val title: String,
    val author: String,
    val coverBytes: ByteArray?,
    val totalDurationSeconds: Double?,
    val chapters: List<FinalChapter>
)

fun snapListeningSpeed(rawSpeed: Float): Float {
    if (!rawSpeed.isFinite()) return MIN_LISTENING_SPEED
    val steps = (rawSpeed / LISTENING_SPEED_STEP).roundToInt()
    val snapped = steps * LISTENING_SPEED_STEP
    return snapped.coerceIn(MIN_LISTENING_SPEED, MAX_LISTENING_SPEED)
}

fun resolveEffectiveSpeed(bookOverride: Float?, defaultSpeed: Float): Float {
    return snapListeningSpeed(bookOverride ?: defaultSpeed)
}

fun normalizeBookSpeedOverride(selectedSpeed: Float, defaultSpeed: Float): Float? {
    val snappedSelected = snapListeningSpeed(selectedSpeed)
    val snappedDefault = snapListeningSpeed(defaultSpeed)
    // product: clear the book override when it matches the default so future default changes apply
    return if (abs(snappedSelected - snappedDefault) < 0.005f) null else snappedSelected
}

fun adjustDurationForSpeed(durationSeconds: Double, speed: Float): Double {
    if (!durationSeconds.isFinite() || durationSeconds <= 0.0) return 0.0
    val safeSpeed = snapListeningSpeed(speed).toDouble()
    return durationSeconds / safeSpeed
}

fun formatSpeedLabel(speed: Float): String {
    val snapped = snapListeningSpeed(speed)
    val hundredths = (snapped * 100f).roundToInt()
    val text = when {
        hundredths % 10 == 0 -> String.format(Locale.US, "%.1f", snapped)
        else -> String.format(Locale.US, "%.2f", snapped)
    }
    return "${text}×"
}

fun formatCompactDuration(totalSeconds: Double): String {
    if (!totalSeconds.isFinite() || totalSeconds <= 0.0) return "0m"
    val rounded = totalSeconds.roundToInt().coerceAtLeast(0)
    val hours = rounded / 3600
    val minutes = (rounded % 3600) / 60
    val seconds = rounded % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        minutes > 0 -> "${minutes}m"
        else -> "${seconds}s"
    }
}

fun parseProbedChapters(
    rawChapters: List<RawProbedChapter>,
    totalDurationSeconds: Double?
): List<FinalChapter> {
    if (rawChapters.isEmpty()) return emptyList()
    val sorted = rawChapters
        .filter { it.startSeconds.isFinite() && it.startSeconds >= 0.0 }
        .sortedBy { it.startSeconds }
    val validTotal = totalDurationSeconds?.takeIf { it.isFinite() && it > 0.0 }
    return sorted.mapIndexed { idx, ch ->
        val rawEnd = ch.endSeconds?.takeIf { it.isFinite() && it > ch.startSeconds }
        val nextStart = sorted.getOrNull(idx + 1)?.startSeconds?.takeIf { it > ch.startSeconds }
        val inferredEnd = rawEnd ?: nextStart ?: validTotal?.takeIf { it > ch.startSeconds }
        val duration = inferredEnd?.let { (it - ch.startSeconds).coerceAtLeast(0.0) }
        val cleanTitle = ch.rawTitle?.trim()?.takeIf { it.isNotEmpty() } ?: "Chapter ${idx + 1}"
        FinalChapter(
            startSeconds = ch.startSeconds,
            title = cleanTitle,
            durationSeconds = duration
        )
    }
}

fun computeFinalChaptersWithDurations(
    pauses: List<SilencePause>,
    totalDurationSeconds: Double?
): List<FinalChapter> {
    val base = computeFinalChapters(pauses)
    if (base.isEmpty()) return emptyList()
    val validTotal = totalDurationSeconds?.takeIf { it.isFinite() && it > 0.0 }
    return base.mapIndexed { idx, chapter ->
        val nextStart = base.getOrNull(idx + 1)?.startSeconds?.takeIf { it > chapter.startSeconds }
        val endSeconds = nextStart ?: validTotal?.takeIf { it > chapter.startSeconds }
        val duration = endSeconds?.let { (it - chapter.startSeconds).coerceAtLeast(0.0) }
        chapter.copy(durationSeconds = duration)
    }
}

fun formatHms(totalSeconds: Double): String {
    val safeSec = if (!totalSeconds.isFinite() || totalSeconds < 0.0) 0L else totalSeconds.toLong()
    val hours = safeSec / 3600
    val minutes = (safeSec % 3600) / 60
    val seconds = safeSec % 60
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

/**
 * Parses a timestamp string entered either as seconds ("95" or "95.5")
 * or as "hh:mm:ss" / "mm:ss" ("00:01:35" or "01:35").
 */
fun parseTimestampInput(rawInput: String): Double? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null

    if (":" in trimmed) {
        val parts = trimmed.split(":")
        if (parts.size !in 2..3) return null
        val nums = parts.map { it.trim().toDoubleOrNull() }
        if (nums.any { it == null || !it.isFinite() || it < 0.0 }) return null

        return if (parts.size == 3) {
            val h = nums[0]!!
            val m = nums[1]!!
            val s = nums[2]!!
            (h * 3600.0) + (m * 60.0) + s
        } else {
            val m = nums[0]!!
            val s = nums[1]!!
            (m * 60.0) + s
        }
    }

    val sec = trimmed.toDoubleOrNull() ?: return null
    return if (sec.isFinite() && sec >= 0.0) sec else null
}

/**
 * Sorts pauses chronologically first so manual insertions and +1s/-1s nudges
 * always produce clean, in-order sequential chapter numbers across selected pauses.
 */
fun computeFinalChapters(pauses: List<SilencePause>): List<FinalChapter> {
    val sortedSelected = pauses
        .filter { it.isSelected }
        .sortedBy { it.startSeconds }

    var seqChapterNum = 1
    val results = mutableListOf<FinalChapter>()

    for (pause in sortedSelected) {
        val title = when (pause.presetOption) {
            "[Sequential Chapter]" -> {
                val label = "Chapter $seqChapterNum"
                seqChapterNum += 1
                label
            }
            "[Custom Freetext]" -> {
                pause.customTitle.trim().ifBlank {
                    "Chapter $seqChapterNum".also { seqChapterNum += 1 }
                }
            }
            else -> {
                if (pause.presetOption.startsWith("Chapter ")) {
                    val parsed = pause.presetOption.removePrefix("Chapter ").trim().toIntOrNull()
                    if (parsed != null) seqChapterNum = parsed + 1
                }
                pause.presetOption
            }
        }

        results.add(FinalChapter(startSeconds = pause.startSeconds, title = title))
    }

    return results
}

fun ephemeralInjectorDir(context: Context): File =
    File(context.cacheDir, "ephemeral_injector").apply { mkdirs() }

fun clearEphemeralInjectorCache(context: Context) {
    val dir = File(context.cacheDir, "ephemeral_injector")
    if (dir.exists()) {
        dir.deleteRecursively()
    }
}

// guard: include a unique token so swapping to a different file with the same name resets Compose state
internal fun buildStagedInputFileName(fileName: String, token: String): String {
    val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val safeToken = token.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "stage" }
    return "input_${safeToken}_$safeName"
}

suspend fun copyUriToCache(context: Context, uri: Uri, fileName: String): File =
    withContext(Dispatchers.IO) {
        val outFile = File(
            ephemeralInjectorDir(context),
            buildStagedInputFileName(fileName, UUID.randomUUID().toString())
        )
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not open selected audiobook file.")
        outFile
    }

fun extractEmbeddedCoverBytesFromUri(context: Context, uri: Uri): ByteArray? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.embeddedPicture
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

suspend fun probeAudioBookMetadata(context: Context, uri: Uri): AudioBookMetadata =
    withContext(Dispatchers.IO) {
        var displayName = uri.lastPathSegment ?: "Selected Audio"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                displayName = cursor.getString(nameIndex) ?: displayName
            }
        }
        val extension = displayName.substringAfterLast('.', missingDelimiterValue = "mp3")
            .lowercase(Locale.US)
            .ifBlank { "mp3" }

        var title = ""
        var author = ""
        var coverBytes: ByteArray? = null
        var retrieverDurationSec: Double? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            author = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            coverBytes = retriever.embeddedPicture
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (durMs != null && durMs > 0L) {
                retrieverDurationSec = durMs / 1000.0
            }
        } catch (_: Throwable) {
            // compat: continue to FFprobe when MediaMetadataRetriever fails on a container
        } finally {
            retriever.release()
        }

        var probeDurationSec: Double? = null
        var rawChapters: List<RawProbedChapter> = emptyList()

        fun extractFromMediaInfo(targetPath: String): Boolean {
            val session = FFprobeKit.getMediaInformation(targetPath)
            val info = session.mediaInformation ?: return false
            val dur = info.duration?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
            if (dur != null) {
                probeDurationSec = dur
            }
            val tags = info.tags
            if (title.isBlank() && tags != null) {
                title = tags.optString("title", "").ifBlank { tags.optString("TITLE", "") }
            }
            if (author.isBlank() && tags != null) {
                author = tags.optString("artist", "")
                    .ifBlank { tags.optString("album_artist", "") }
                    .ifBlank { tags.optString("ARTIST", "") }
            }
            val chapterList = info.chapters
            if (!chapterList.isNullOrEmpty()) {
                rawChapters = chapterList.mapNotNull { ch ->
                    val startSec = ch.startTime?.toDoubleOrNull()
                        ?: return@mapNotNull null
                    val endSec = ch.endTime?.toDoubleOrNull()
                    val chTitle = ch.tags?.let { chTags ->
                        chTags.optString("title", "").ifBlank { chTags.optString("TITLE", "") }
                    }?.takeIf { it.isNotBlank() }
                    RawProbedChapter(
                        startSeconds = startSec,
                        endSeconds = endSec,
                        rawTitle = chTitle
                    )
                }
            }
            return true
        }

        val safOk = try {
            val safParam = FFmpegKitConfig.getSafParameterForRead(context, uri)
            if (safParam.isNullOrBlank()) false else extractFromMediaInfo(safParam)
        } catch (_: Throwable) {
            false
        }

        // compat: some SAF providers disallow seeking, so fall back to a temporary file deleted immediately
        if (!safOk) {
            val tempDir = File(context.cacheDir, "probe_tmp").apply { mkdirs() }
            val tempFile = File(tempDir, "probe_${System.nanoTime()}.$extension")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (tempFile.exists() && tempFile.length() > 0L) {
                    extractFromMediaInfo(tempFile.absolutePath)
                }
            } catch (_: Throwable) {
                // guard: keep metadata already read from MediaMetadataRetriever
            } finally {
                tempFile.delete()
                if (tempDir.listFiles().isNullOrEmpty()) {
                    tempDir.delete()
                }
            }
        }

        val totalDuration = probeDurationSec ?: retrieverDurationSec
        val chapters = parseProbedChapters(rawChapters, totalDuration)

        AudioBookMetadata(
            displayName = displayName,
            extension = extension,
            title = title,
            author = author,
            coverBytes = coverBytes,
            totalDurationSeconds = totalDuration,
            chapters = chapters
        )
    }

suspend fun runSilenceDetection(
    inputFile: File,
    noiseDb: Int = -20,
    minDurationSec: Int = 2
): Pair<List<Pair<Double, Double>>, String> = withContext(Dispatchers.IO) {
    require(inputFile.exists() && inputFile.length() > 0L) {
        "Cached input audio file is missing or empty."
    }

    val args = arrayOf(
        "-i",
        inputFile.absolutePath,
        "-af",
        "silencedetect=noise=${noiseDb}dB:d=${minDurationSec}",
        "-f",
        "null",
        "-"
    )

    val logBuilder = StringBuilder()
    val detectedPairs = mutableListOf<Pair<Double, Double>>()
    var pendingStart: Double? = null

    try {
        val session = FFmpegKit.executeWithArguments(args)
        session.logs?.forEach { log ->
            val msg = log?.message.orEmpty()
            if (msg.isNotEmpty()) {
                logBuilder.appendLine(msg)

                if ("silence_start:" in msg) {
                    val afterStart = msg.substringAfter("silence_start:").trim()
                    val numToken = afterStart.substringBefore(" ").trim()
                    pendingStart = numToken.toDoubleOrNull()
                }

                if ("silence_duration:" in msg && pendingStart != null) {
                    val afterDur = msg.substringAfter("silence_duration:").trim()
                    val durToken = afterDur.substringBefore(" ").trim()
                    val durSec = durToken.toDoubleOrNull()
                    if (durSec != null) {
                        detectedPairs.add(pendingStart!! to durSec)
                        pendingStart = null
                    }
                }
            }
        }
        if (!ReturnCode.isSuccess(session.returnCode)) {
            throw RuntimeException("Silence detection failed:\n${logBuilder.toString().takeLast(800)}")
        }
    } catch (t: Throwable) {
        if (t is RuntimeException && t.message?.startsWith("Silence detection failed:") == true) throw t
        throw RuntimeException("FFmpeg native execution failed: ${t.message ?: t::class.java.simpleName}")
    }

    detectedPairs to logBuilder.toString()
}

// format: FFmpeg ;FFMETADATA1 requires escaping \, =, ;, # and stripping newlines
internal fun escapeFfmetadataValue(value: String): String {
    return value
        .replace("\r\n", " ")
        .replace("\r", " ")
        .replace("\n", " ")
        .replace("\\", "\\\\")
        .replace("=", "\\=")
        .replace(";", "\\;")
        .replace("#", "\\#")
}

internal fun buildChapterFfmetadata(
    chapters: List<FinalChapter>,
    totalDurationSeconds: Double?
): String {
    val orderedChapters = chapters.sortedBy { it.startSeconds }
    val totalDurationMs = totalDurationSeconds
        ?.takeIf { it.isFinite() && it > 0.0 }
        ?.let { (it * 1000.0).toLong() }

    val sb = StringBuilder()
    sb.appendLine(";FFMETADATA1")
    sb.appendLine()

    orderedChapters.forEachIndexed { idx, ch ->
        val startMs = (ch.startSeconds * 1000.0).toLong().coerceAtLeast(0L)
        val endMs = if (idx < orderedChapters.lastIndex) {
            (orderedChapters[idx + 1].startSeconds * 1000.0).toLong().coerceAtLeast(startMs + 1000L)
        } else {
            // format: fall back to a 60s final chapter when total duration is unknown
            totalDurationMs?.coerceAtLeast(startMs + 1000L) ?: (startMs + 60_000L)
        }

        sb.appendLine("[CHAPTER]")
        sb.appendLine("TIMEBASE=1/1000")
        sb.appendLine("START=$startMs")
        sb.appendLine("END=$endMs")
        sb.appendLine("title=${escapeFfmetadataValue(ch.title)}")
        sb.appendLine()
    }

    return sb.toString()
}

internal fun buildInjectChapterFfmpegArgs(
    inputPath: String,
    metadataPath: String,
    outputPath: String,
    extension: String,
    bookTitle: String,
    bookAuthor: String,
    stripVideo: Boolean
): List<String> {
    val cleanExt = extension.lowercase(Locale.US).removePrefix(".").ifBlank { "mp3" }
    return buildList {
        add("-y")
        add("-i")
        add(inputPath)
        add("-i")
        add(metadataPath)
        if (stripVideo) {
            add("-map")
            add("0:a")
        }
        // format: keep source tags from input 0 while replacing chapters from input 1
        add("-map_metadata")
        add("0")
        add("-map_chapters")
        add("1")
        if (bookTitle.isNotBlank()) {
            add("-metadata")
            add("title=${bookTitle.trim()}")
        }
        if (bookAuthor.isNotBlank()) {
            add("-metadata")
            add("artist=${bookAuthor.trim()}")
        }
        add("-c")
        add("copy")
        if (cleanExt == "mp3") {
            add("-id3v2_version")
            add("3")
        }
        add(outputPath)
    }
}

suspend fun injectChaptersWithoutReencodeInCache(
    context: Context,
    inputFile: File,
    extension: String,
    bookTitle: String,
    bookAuthor: String,
    chapters: List<FinalChapter>,
    totalDurationSeconds: Double? = null
): Pair<File, String> = withContext(Dispatchers.IO) {
    require(chapters.isNotEmpty()) { "Select at least one chapter marker before exporting." }
    require(inputFile.exists() && inputFile.length() > 0L) { "Input file not found in cache." }

    val cleanExt = extension.lowercase(Locale.US).removePrefix(".").ifBlank { "mp3" }
    val injectorDir = ephemeralInjectorDir(context)
    val metaFile = File(injectorDir, "ffmetadata.txt")
    val ffmetadataContent = buildChapterFfmetadata(
        chapters = chapters,
        totalDurationSeconds = totalDurationSeconds
    )

    val outputFile = File(injectorDir, "chapterized_copy.$cleanExt")
    val logBuilder = StringBuilder()

    try {
        metaFile.writeText(ffmetadataContent)
        if (outputFile.exists()) outputFile.delete()

        fun buildArgs(stripVideo: Boolean): Array<String> = buildInjectChapterFfmpegArgs(
            inputPath = inputFile.absolutePath,
            metadataPath = metaFile.absolutePath,
            outputPath = outputFile.absolutePath,
            extension = cleanExt,
            bookTitle = bookTitle,
            bookAuthor = bookAuthor,
            stripVideo = stripVideo
        ).toTypedArray()

        var session = FFmpegKit.executeWithArguments(buildArgs(stripVideo = false))
        session.logs?.forEach { log ->
            log?.message?.let { logBuilder.appendLine(it) }
        }

        // compat: retry with -map 0:a when embedded cover art breaks lossless muxing
        if (!ReturnCode.isSuccess(session.returnCode) || !outputFile.exists() || outputFile.length() == 0L) {
            if (outputFile.exists()) outputFile.delete()
            logBuilder.appendLine("--- Retrying without embedded cover art (-map 0:a) ---")
            session = FFmpegKit.executeWithArguments(buildArgs(stripVideo = true))
            session.logs?.forEach { log ->
                log?.message?.let { logBuilder.appendLine(it) }
            }
        }

        val logsStr = logBuilder.toString()
        if (!ReturnCode.isSuccess(session.returnCode) || !outputFile.exists() || outputFile.length() == 0L) {
            throw RuntimeException("Metadata injection failed:\n${logsStr.takeLast(800)}")
        }
        outputFile to logsStr
    } catch (t: Throwable) {
        if (t is RuntimeException && t.message?.startsWith("Metadata injection failed:") == true) throw t
        throw RuntimeException("Metadata injection error: ${t.message ?: t::class.java.simpleName}")
    } finally {
        metaFile.delete()
    }
}

suspend fun exportCacheFileToUri(context: Context, sourceFile: File, destUri: Uri) =
    withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: throw IllegalStateException("Could not write to destination file.")
    }