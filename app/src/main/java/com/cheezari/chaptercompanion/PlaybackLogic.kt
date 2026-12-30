package com.cheezari.chaptercompanion

import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class ListeningEventType {
    PLAY,
    PAUSE,
    SEEK,
    CHAPTER_CHANGE,
    AUDIO_MISSING
}

enum class ListeningTriggerSource {
    UI,
    NOTIFICATION,
    BLUETOOTH,
    HEADSET_UNPLUG,
    AUDIO_FOCUS,
    AUTO_REWIND,
    HISTORY_UNDO
}

private fun FinalChapter.startMs(): Long {
    if (!startSeconds.isFinite()) return 0L
    return (startSeconds * 1_000.0).roundToLong().coerceAtLeast(0L)
}

fun resolveChapterIndexForPosition(
    chapters: List<FinalChapter>,
    positionMs: Long
): Int {
    if (chapters.isEmpty()) return 1
    val safePositionMs = positionMs.coerceAtLeast(0L)
    val index = chapters.indexOfLast { it.startMs() <= safePositionMs }
    return if (index >= 0) index + 1 else 1
}

fun computeSyncedUnlockChapter(
    currentHighestUnlocked: Int,
    playbackChapter: Int,
    syncEnabled: Boolean
): Int {
    val safeCurrent = currentHighestUnlocked.coerceAtLeast(1)
    if (!syncEnabled) return safeCurrent
    // product: summary unlocks only advance with playback so rewinding never hides read chapters
    return maxOf(safeCurrent, playbackChapter)
}

fun computeSyncedUnlockOnChapterTransition(
    currentHighestUnlocked: Int,
    previousChapter: Int,
    playbackChapter: Int,
    syncEnabled: Boolean
): Int {
    val safeCurrent = currentHighestUnlocked.coerceAtLeast(1)
    // product: advance only when entering a later chapter so staying in Ch. N preserves Match Chapter N
    if (playbackChapter <= previousChapter.coerceAtLeast(1)) return safeCurrent
    return computeSyncedUnlockChapter(safeCurrent, playbackChapter, syncEnabled)
}

fun computeAutoRewindPositionMs(
    positionMs: Long,
    pausedDurationMs: Long,
    autoRewindSeconds: Int,
    minPauseThresholdMs: Long = 30_000L
): Long {
    val safePositionMs = positionMs.coerceAtLeast(0L)
    if (autoRewindSeconds <= 0 || pausedDurationMs < minPauseThresholdMs) {
        return safePositionMs
    }
    val rewindMs = autoRewindSeconds.toLong() * 1_000L
    return (safePositionMs - rewindMs).coerceAtLeast(0L)
}

fun computeSeekTargetMs(
    positionMs: Long,
    deltaMs: Long,
    totalDurationMs: Long
): Long {
    val maxMs = totalDurationMs.coerceAtLeast(0L)
    val baseMs = positionMs.coerceIn(0L, maxMs)
    if (deltaMs >= 0L) {
        val remainingMs = maxMs - baseMs
        return if (deltaMs >= remainingMs) maxMs else baseMs + deltaMs
    }
    // guard: avoid Long.MIN_VALUE overflow when negating negative seek deltas
    if (deltaMs == Long.MIN_VALUE) return 0L
    val backwardMs = -deltaMs
    return if (backwardMs >= baseMs) 0L else baseMs - backwardMs
}

fun computePreviousChapterTargetMs(
    chapters: List<FinalChapter>,
    positionMs: Long,
    restartThresholdMs: Long = 3_000L
): Long {
    if (chapters.isEmpty()) return 0L
    val safePositionMs = positionMs.coerceAtLeast(0L)
    val currentIndex = resolveChapterIndexForPosition(chapters, safePositionMs) - 1
    val currentStartMs = chapters[currentIndex].startMs()
    if (safePositionMs < currentStartMs) return 0L
    val safeThresholdMs = restartThresholdMs.coerceAtLeast(0L)
    if (safePositionMs - currentStartMs > safeThresholdMs) {
        return currentStartMs
    }
    if (currentIndex == 0) return currentStartMs
    return chapters[currentIndex - 1].startMs()
}

fun computeNextChapterTargetMs(
    chapters: List<FinalChapter>,
    positionMs: Long,
    totalDurationMs: Long
): Long {
    val safeTotalMs = totalDurationMs.coerceAtLeast(0L)
    if (chapters.isEmpty()) return safeTotalMs
    val currentIndex = resolveChapterIndexForPosition(chapters, positionMs) - 1
    val nextIndex = currentIndex + 1
    if (nextIndex >= chapters.size) return safeTotalMs
    val nextStartMs = chapters[nextIndex].startMs()
    return if (safeTotalMs > 0L) nextStartMs.coerceAtMost(safeTotalMs) else nextStartMs
}

fun computeChapterNotchFractions(
    chapters: List<FinalChapter>,
    totalDurationMs: Long
): List<Float> {
    if (totalDurationMs <= 0L || chapters.size <= 1) return emptyList()
    val raw = chapters.mapNotNull { chapter ->
        if (!chapter.startSeconds.isFinite()) return@mapNotNull null
        val startMs = chapter.startMs()
        if (startMs <= 0L || startMs >= totalDurationMs) return@mapNotNull null
        val fraction = (startMs.toDouble() / totalDurationMs.toDouble()).toFloat()
        if (fraction in 0.005f..0.995f) fraction else null
    }.sorted()

    val deduped = mutableListOf<Float>()
    for (fraction in raw) {
        if (deduped.isEmpty() || fraction - deduped.last() >= 0.001f) {
            deduped.add(fraction)
        }
    }
    return deduped
}

fun computeListenedPercent(
    positionMs: Long,
    totalDurationMs: Long
): Int {
    if (totalDurationMs <= 0L) return 0
    val clamped = positionMs.coerceIn(0L, totalDurationMs)
    return ((clamped.toDouble() / totalDurationMs.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
}

data class ChapterTimeProgress(
    val elapsedMs: Long,
    val remainingMs: Long,
    val durationMs: Long
)

fun computeChapterTimeProgress(
    chapters: List<FinalChapter>,
    positionMs: Long,
    totalDurationMs: Long
): ChapterTimeProgress? {
    if (chapters.isEmpty()) return null
    val safePos = positionMs.coerceAtLeast(0L)
    val currentIndex = resolveChapterIndexForPosition(chapters, safePos) - 1
    val chapter = chapters[currentIndex]
    val chapterStartMs = chapter.startMs()
    val chapterEndMs = if (currentIndex + 1 < chapters.size) {
        val nextStartMs = chapters[currentIndex + 1].startMs()
        val clampedNext = if (totalDurationMs > 0L) nextStartMs.coerceAtMost(totalDurationMs) else nextStartMs
        clampedNext.coerceAtLeast(chapterStartMs)
    } else if (totalDurationMs > chapterStartMs) {
        totalDurationMs
    } else {
        val durationSec = chapter.durationSeconds
        if (durationSec != null && durationSec.isFinite() && durationSec > 0.0) {
            chapterStartMs + (durationSec * 1_000.0).roundToLong().coerceAtLeast(0L)
        } else {
            chapterStartMs
        }
    }
    val chapterDurationMs = (chapterEndMs - chapterStartMs).coerceAtLeast(0L)
    val elapsedMs = (safePos - chapterStartMs).coerceIn(0L, chapterDurationMs)
    val remainingMs = (chapterDurationMs - elapsedMs).coerceAtLeast(0L)
    return ChapterTimeProgress(
        elapsedMs = elapsedMs,
        remainingMs = remainingMs,
        durationMs = chapterDurationMs
    )
}

fun formatUnadjustedProgressSummary(
    positionMs: Long,
    totalDurationMs: Long
): String {
    if (totalDurationMs <= 0L) return ""
    val clamped = positionMs.coerceIn(0L, totalDurationMs)
    return "1× ${formatHms(clamped / 1_000.0)} / ${formatHms(totalDurationMs / 1_000.0)}"
}
