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

const val MIN_SUMMARY_CHAPTER_OFFSET = -99
const val MAX_SUMMARY_CHAPTER_OFFSET = 99

fun clampSummaryChapterOffset(offset: Int): Int {
    return offset.coerceIn(MIN_SUMMARY_CHAPTER_OFFSET, MAX_SUMMARY_CHAPTER_OFFSET)
}

fun mapAudioChapterToSummaryChapter(
    audioChapter: Int,
    summaryChapterOffset: Int
): Int {
    return audioChapter.coerceAtLeast(1) + summaryChapterOffset
}

fun computeCompletedSummaryChapter(
    playbackAudioChapter: Int,
    summaryChapterOffset: Int
): Int {
    val completedAudioChapter = (playbackAudioChapter.coerceAtLeast(1) - 1).coerceAtLeast(0)
    if (completedAudioChapter == 0) return 0
    return (completedAudioChapter + summaryChapterOffset).coerceAtLeast(0)
}

fun computeSyncedUnlockChapter(
    currentHighestUnlocked: Int,
    playbackChapter: Int,
    syncEnabled: Boolean,
    summaryChapterOffset: Int
): Int {
    val safeCurrent = currentHighestUnlocked.coerceAtLeast(0)
    if (!syncEnabled) return safeCurrent
    // product: unlock only completed chapters so listening mid-chapter never spoils that recap
    return maxOf(safeCurrent, computeCompletedSummaryChapter(playbackChapter, summaryChapterOffset))
}

fun computeSyncedUnlockOnChapterTransition(
    currentHighestUnlocked: Int,
    previousChapter: Int,
    playbackChapter: Int,
    syncEnabled: Boolean,
    summaryChapterOffset: Int
): Int {
    val safeCurrent = currentHighestUnlocked.coerceAtLeast(0)
    // product: advance only when entering a later chapter so staying in Ch. N preserves Match Chapter N
    if (playbackChapter <= previousChapter.coerceAtLeast(1)) return safeCurrent
    return computeSyncedUnlockChapter(safeCurrent, playbackChapter, syncEnabled, summaryChapterOffset)
}

fun computeSyncedUnlockOnBookCompletion(
    currentHighestUnlocked: Int,
    totalAudioChapters: Int,
    syncEnabled: Boolean,
    summaryChapterOffset: Int
): Int {
    val safeCurrent = currentHighestUnlocked.coerceAtLeast(0)
    if (!syncEnabled || totalAudioChapters <= 0) return safeCurrent
    return maxOf(safeCurrent, (totalAudioChapters + summaryChapterOffset).coerceAtLeast(0))
}

fun shouldAutoUnlinkSummariesForCountMismatch(
    audioChapterCount: Int,
    summaryText: String,
    syncSummariesWithPlayback: Boolean,
    summaryChapterOffset: Int
): Boolean {
    if (!syncSummariesWithPlayback || summaryChapterOffset != 0 || audioChapterCount <= 0 || summaryText.isBlank()) {
        return false
    }
    val sections = parseChapterSummarySections(summaryText)
    return sections.isNotEmpty() && sections.size != audioChapterCount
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

data class ChapterBarSegment(
    val chapterNumber: Int,
    val startMs: Long,
    val endMs: Long,
    val startFraction: Float,
    val endFraction: Float
)

data class ChapterBarVisualRect(
    val chapterNumber: Int,
    val startMs: Long,
    val endMs: Long,
    val leftPx: Float,
    val rightPx: Float
)

data class UnadjustedPlayerTimeLines(
    val chapterLine: String?,
    val bookLine: String
)

fun computeChapterBarSegments(
    chapters: List<FinalChapter>,
    totalDurationMs: Long
): List<ChapterBarSegment> {
    if (totalDurationMs <= 0L) return emptyList()
    if (chapters.size <= 1) {
        return listOf(
            ChapterBarSegment(
                chapterNumber = 1,
                startMs = 0L,
                endMs = totalDurationMs,
                startFraction = 0f,
                endFraction = 1f
            )
        )
    }

    val starts = LongArray(chapters.size)
    var prevStart = 0L
    for (i in chapters.indices) {
        val rawStart = if (i == 0) 0L else chapters[i].startMs()
        val clamped = rawStart.coerceIn(prevStart, totalDurationMs)
        starts[i] = clamped
        prevStart = clamped
    }

    val totalFloat = totalDurationMs.toDouble()
    return List(chapters.size) { index ->
        val startMs = starts[index]
        val endMs = if (index < chapters.lastIndex) starts[index + 1] else totalDurationMs
        ChapterBarSegment(
            chapterNumber = index + 1,
            startMs = startMs,
            endMs = endMs,
            startFraction = (startMs.toDouble() / totalFloat).toFloat().coerceIn(0f, 1f),
            endFraction = (endMs.toDouble() / totalFloat).toFloat().coerceIn(0f, 1f)
        )
    }
}

fun layoutChapterBarRects(
    segments: List<ChapterBarSegment>,
    totalWidthPx: Float,
    preferredGapPx: Float,
    minSegmentWidthPx: Float
): List<ChapterBarVisualRect> {
    if (segments.isEmpty() || totalWidthPx <= 0f) return emptyList()
    val count = segments.size
    if (count == 1) {
        val only = segments[0]
        return listOf(
            ChapterBarVisualRect(
                chapterNumber = only.chapterNumber,
                startMs = only.startMs,
                endMs = only.endMs,
                leftPx = 0f,
                rightPx = totalWidthPx
            )
        )
    }

    val gapCount = count - 1
    val gapPx = minOf(preferredGapPx.coerceAtLeast(0f), (totalWidthPx * 0.35f) / gapCount)
    val availableWidth = (totalWidthPx - gapPx * gapCount).coerceAtLeast(0f)
    val effectiveMinWidth = minOf(minSegmentWidthPx.coerceAtLeast(0f), availableWidth / count)
    val extraWidth = (availableWidth - effectiveMinWidth * count).coerceAtLeast(0f)

    val weights = FloatArray(count) { index ->
        (segments[index].endFraction - segments[index].startFraction).coerceAtLeast(0f)
    }
    val totalWeight = weights.sum()

    var cursorX = 0f
    return List(count) { index ->
        val segment = segments[index]
        val weightFraction = if (totalWeight > 0f) weights[index] / totalWeight else 1f / count
        val width = effectiveMinWidth + extraWidth * weightFraction
        val left = cursorX.coerceIn(0f, totalWidthPx)
        val right = if (index == count - 1) {
            totalWidthPx
        } else {
            (left + width).coerceIn(left, totalWidthPx)
        }
        cursorX = right + gapPx
        ChapterBarVisualRect(
            chapterNumber = segment.chapterNumber,
            startMs = segment.startMs,
            endMs = segment.endMs,
            leftPx = left,
            rightPx = right
        )
    }
}

fun mapChapterBarXToPositionMs(
    xPx: Float,
    rects: List<ChapterBarVisualRect>,
    totalWidthPx: Float,
    totalDurationMs: Long,
    isRtl: Boolean
): Long {
    if (rects.isEmpty() || totalWidthPx <= 0f || totalDurationMs <= 0L) return 0L
    val visualX = (if (isRtl) totalWidthPx - xPx else xPx).coerceIn(0f, totalWidthPx)
    if (visualX <= rects.first().leftPx) return rects.first().startMs.coerceIn(0L, totalDurationMs)
    if (visualX >= rects.last().rightPx) return rects.last().endMs.coerceIn(0L, totalDurationMs)

    for (index in rects.indices) {
        val rect = rects[index]
        if (visualX <= rect.rightPx) {
            val width = rect.rightPx - rect.leftPx
            val fraction = if (width > 0f) ((visualX - rect.leftPx) / width).coerceIn(0f, 1f) else 0f
            val spanMs = (rect.endMs - rect.startMs).coerceAtLeast(0L)
            return (rect.startMs + (spanMs.toDouble() * fraction).roundToLong()).coerceIn(0L, totalDurationMs)
        }
        val next = rects.getOrNull(index + 1) ?: return rect.endMs.coerceIn(0L, totalDurationMs)
        if (visualX < next.leftPx) {
            return next.startMs.coerceIn(0L, totalDurationMs)
        }
    }
    return rects.last().endMs.coerceIn(0L, totalDurationMs)
}

fun computeChapterBarPlayheadX(
    positionMs: Long,
    rects: List<ChapterBarVisualRect>,
    totalWidthPx: Float,
    isRtl: Boolean
): Float {
    if (rects.isEmpty() || totalWidthPx <= 0f) return 0f
    val safePos = positionMs.coerceAtLeast(0L)
    val index = rects.indexOfLast { it.startMs <= safePos }.coerceAtLeast(0)
    val rect = rects[index]
    val spanMs = rect.endMs - rect.startMs
    val u = if (spanMs > 0L) {
        ((safePos - rect.startMs).toDouble() / spanMs.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        if (safePos >= rect.endMs) 1f else 0f
    }
    val ltrX = (rect.leftPx + (rect.rightPx - rect.leftPx) * u).coerceIn(0f, totalWidthPx)
    return if (isRtl) (totalWidthPx - ltrX).coerceIn(0f, totalWidthPx) else ltrX
}

fun shouldDismissPlayerOnSwipeDown(
    dragOffsetPx: Float,
    velocityYPxPerSec: Float,
    distanceThresholdPx: Float,
    velocityThresholdPxPerSec: Float
): Boolean {
    if (dragOffsetPx <= 0f) return false
    if (dragOffsetPx >= distanceThresholdPx) return true
    return velocityYPxPerSec >= velocityThresholdPxPerSec && dragOffsetPx >= distanceThresholdPx * 0.2f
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

fun formatUnadjustedPlayerTimeLines(
    positionMs: Long,
    totalDurationMs: Long,
    chapterTime: ChapterTimeProgress?
): UnadjustedPlayerTimeLines? {
    if (totalDurationMs <= 0L) return null
    val clampedBookMs = positionMs.coerceIn(0L, totalDurationMs)
    val bookLine = "Book 1× ${formatHms(clampedBookMs / 1_000.0)} / ${formatHms(totalDurationMs / 1_000.0)}"
    val chapterLine = if (chapterTime != null && chapterTime.durationMs > 0L) {
        val clampedChapterMs = chapterTime.elapsedMs.coerceIn(0L, chapterTime.durationMs)
        "Chapter 1× ${formatHms(clampedChapterMs / 1_000.0)} / ${formatHms(chapterTime.durationMs / 1_000.0)}"
    } else {
        null
    }
    return UnadjustedPlayerTimeLines(
        chapterLine = chapterLine,
        bookLine = bookLine
    )
}
