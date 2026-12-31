package com.cheezari.chaptercompanion

import kotlin.math.abs
import kotlin.math.roundToLong

val INJECTOR_PREVIEW_SPEEDS = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

fun nextInjectorPreviewSpeed(currentSpeed: Float): Float {
    val index = INJECTOR_PREVIEW_SPEEDS.indexOfFirst { abs(it - currentSpeed) < 0.01f }
    val nextIndex = if (index >= 0) (index + 1) % INJECTOR_PREVIEW_SPEEDS.size else 0
    return INJECTOR_PREVIEW_SPEEDS[nextIndex]
}

fun formatChapterCountComparison(selectedCount: Int, expectedCount: Int): String {
    val safeSelected = selectedCount.coerceAtLeast(0)
    val safeExpected = expectedCount.coerceAtLeast(1)
    return when {
        safeSelected == safeExpected -> "$safeSelected selected • Matches ~$safeExpected target"
        safeSelected > safeExpected -> "$safeSelected selected • Target ~$safeExpected (try higher dB or longer silence)"
        else -> "$safeSelected selected • Target ~$safeExpected (try lower dB or shorter silence)"
    }
}

enum class FlagReviewStatus {
    UNREVIEWED,
    APPROVED,
    REJECTED
}

enum class FlagSource {
    EXISTING,
    DETECTED,
    MANUAL
}

data class ChapterFlagItem(
    val id: Long,
    val startSeconds: Double,
    val title: String,
    val status: FlagReviewStatus = FlagReviewStatus.UNREVIEWED,
    val source: FlagSource = FlagSource.DETECTED
)

data class ChapterFlagReviewState(
    val flags: List<ChapterFlagItem>,
    val activeIndex: Int = 0
)

fun resolvePreloadedInjectorChapters(
    bookChapters: List<FinalChapter>,
    probedChapters: List<FinalChapter>
): List<FinalChapter> {
    return bookChapters.ifEmpty { probedChapters }
}

fun fromExistingChapters(
    chapters: List<FinalChapter>,
    startId: Long = 10_000L
): ChapterFlagReviewState {
    val valid = chapters
        .filter { it.startSeconds.isFinite() && it.startSeconds >= 0.0 }
        .sortedBy { it.startSeconds }
    if (valid.isEmpty()) return ChapterFlagReviewState(emptyList(), 0)
    val items = valid.mapIndexed { index, chapter ->
        ChapterFlagItem(
            id = startId + index,
            startSeconds = chapter.startSeconds,
            title = chapter.title.trim().ifBlank { "Chapter ${index + 1}" },
            status = FlagReviewStatus.APPROVED,
            source = FlagSource.EXISTING
        )
    }
    return ChapterFlagReviewState(flags = items, activeIndex = 0)
}

fun mergeDetectedSilenceFlags(
    existingState: ChapterFlagReviewState,
    detectedPauses: List<SilencePause>,
    duplicateToleranceSeconds: Double = 2.0
): ChapterFlagReviewState {
    val keptFlags = existingState.flags.filter { it.source != FlagSource.DETECTED }
    val activeKeptTimes = keptFlags
        .filter { it.status != FlagReviewStatus.REJECTED }
        .map { it.startSeconds }
    val tolerance = if (duplicateToleranceSeconds.isFinite() && duplicateToleranceSeconds > 0.0) {
        duplicateToleranceSeconds
    } else {
        0.0
    }
    val detectedFlags = fromSilencePauses(detectedPauses).flags
        .map { it.copy(source = FlagSource.DETECTED) }
        .filter { flag ->
            tolerance <= 0.0 || activeKeptTimes.none { keptTime ->
                abs(flag.startSeconds - keptTime) <= tolerance
            }
        }
    val combined = (keptFlags + detectedFlags).sortedBy { it.startSeconds }
    val firstUnreviewed = combined.indexOfFirst { it.status == FlagReviewStatus.UNREVIEWED }
    return ChapterFlagReviewState(
        flags = combined,
        activeIndex = if (firstUnreviewed >= 0) firstUnreviewed else 0
    )
}

fun fromSilencePauses(pauses: List<SilencePause>): ChapterFlagReviewState {
    if (pauses.isEmpty()) return ChapterFlagReviewState(emptyList(), 0)
    val sorted = pauses.sortedBy { it.startSeconds }
    val selectedTitles = sorted
        .filter { it.isSelected }
        .zip(computeFinalChapters(sorted))
        .associate { (pause, chapter) -> pause.id to chapter.title }

    val items = sorted.mapIndexed { index, pause ->
        val title = selectedTitles[pause.id] ?: fallbackFlagTitle(pause, index + 1)
        val status = if (pause.isSelected) FlagReviewStatus.UNREVIEWED else FlagReviewStatus.REJECTED
        val source = if (pause.silenceDurationSeconds == null) FlagSource.MANUAL else FlagSource.DETECTED
        ChapterFlagItem(
            id = pause.id,
            startSeconds = pause.startSeconds,
            title = title,
            status = status,
            source = source
        )
    }
    val firstUnreviewed = items.indexOfFirst { it.status == FlagReviewStatus.UNREVIEWED }
    return ChapterFlagReviewState(
        flags = items,
        activeIndex = if (firstUnreviewed >= 0) firstUnreviewed else 0
    )
}

fun approveActiveFlag(state: ChapterFlagReviewState): ChapterFlagReviewState {
    return setActiveStatusAndAdvance(state, FlagReviewStatus.APPROVED)
}

fun rejectActiveFlag(state: ChapterFlagReviewState): ChapterFlagReviewState {
    return setActiveStatusAndAdvance(state, FlagReviewStatus.REJECTED)
}

fun nudgeActiveFlag(
    state: ChapterFlagReviewState,
    deltaSeconds: Double,
    maxSeconds: Double?
): ChapterFlagReviewState {
    if (state.activeIndex !in state.flags.indices || !deltaSeconds.isFinite()) return state
    val current = state.flags[state.activeIndex]
    val upperBound = maxSeconds?.takeIf { it.isFinite() && it >= 0.0 }
    val raw = current.startSeconds + deltaSeconds
    val clamped = if (upperBound != null) raw.coerceIn(0.0, upperBound) else raw.coerceAtLeast(0.0)
    val updated = state.flags.toMutableList().apply {
        this[state.activeIndex] = current.copy(startSeconds = clamped)
    }.sortedBy { it.startSeconds }
    val nextActive = updated.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
    return ChapterFlagReviewState(flags = updated, activeIndex = nextActive)
}

fun addFlagAt(
    state: ChapterFlagReviewState,
    id: Long,
    seconds: Double,
    title: String
): ChapterFlagReviewState {
    val safeSeconds = if (seconds.isFinite() && seconds >= 0.0) seconds else 0.0
    val cleanTitle = title.trim().ifBlank { "Chapter ${state.flags.size + 1}" }
    val item = ChapterFlagItem(
        id = id,
        startSeconds = safeSeconds,
        title = cleanTitle,
        status = FlagReviewStatus.APPROVED,
        source = FlagSource.MANUAL
    )
    val updated = (state.flags + item).sortedBy { it.startSeconds }
    val nextActive = updated.indexOfLast { it.id == id }.coerceAtLeast(0)
    return ChapterFlagReviewState(flags = updated, activeIndex = nextActive)
}

fun renameActiveFlag(
    state: ChapterFlagReviewState,
    title: String
): ChapterFlagReviewState {
    if (state.activeIndex !in state.flags.indices) return state
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return state
    val updated = state.flags.toMutableList().apply {
        this[state.activeIndex] = this[state.activeIndex].copy(title = cleanTitle)
    }
    return state.copy(flags = updated)
}

fun toSelectedSilencePauses(state: ChapterFlagReviewState): List<SilencePause> {
    return state.flags
        .sortedBy { it.startSeconds }
        .filter { it.status != FlagReviewStatus.REJECTED }
        .map { flag ->
            SilencePause(
                id = flag.id,
                startSeconds = flag.startSeconds,
                silenceDurationSeconds = null,
                isSelected = true,
                presetOption = "[Custom Freetext]",
                customTitle = flag.title
            )
        }
}

fun computePreRollPositionMs(
    flagStartSeconds: Double,
    preRollSeconds: Double = 2.0
): Long {
    if (!flagStartSeconds.isFinite()) return 0L
    val safePreRoll = if (preRollSeconds.isFinite() && preRollSeconds > 0.0) preRollSeconds else 0.0
    return ((flagStartSeconds - safePreRoll).coerceAtLeast(0.0) * 1_000.0).roundToLong()
}

private fun setActiveStatusAndAdvance(
    state: ChapterFlagReviewState,
    status: FlagReviewStatus
): ChapterFlagReviewState {
    if (state.activeIndex !in state.flags.indices) return state
    val updated = state.flags.toMutableList().apply {
        this[state.activeIndex] = this[state.activeIndex].copy(status = status)
    }
    val nextAfter = ((state.activeIndex + 1)..updated.lastIndex)
        .firstOrNull { updated[it].status == FlagReviewStatus.UNREVIEWED }
    val nextBefore = (0 until state.activeIndex)
        .firstOrNull { updated[it].status == FlagReviewStatus.UNREVIEWED }
    val nextActive = nextAfter ?: nextBefore ?: state.activeIndex
    return ChapterFlagReviewState(flags = updated, activeIndex = nextActive)
}

private fun fallbackFlagTitle(pause: SilencePause, fallbackNumber: Int): String {
    return when (pause.presetOption) {
        "[Sequential Chapter]" -> "Chapter $fallbackNumber"
        "[Custom Freetext]" -> pause.customTitle.trim().ifBlank { "Chapter $fallbackNumber" }
        else -> pause.presetOption.trim().ifBlank { "Chapter $fallbackNumber" }
    }
}
