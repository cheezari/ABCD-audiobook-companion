package com.cheezari.chaptercompanion

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

data class ChapterSummarySection(
    val chapterNumber: Int,
    val heading: String,
    val body: String,
    val positionIndex: Int = chapterNumber
)

private val PART_HEADER_REGEX = Regex("""^(?:#+\s*)?(?i:part)\s+(?:\d+|[IVXLCDM]+)\b.*""")

fun parseChapterSummarySections(rawText: String): List<ChapterSummarySection> {
    val cleanedRaw = rawText.lines()
        .filterNot { it.trim().startsWith("```") }
        .joinToString("\n")
    if (cleanedRaw.isBlank()) return emptyList()
    val lines = cleanedRaw.lines()
    val sections = mutableListOf<ChapterSummarySection>()
    var currentHeading = ""
    val currentBody = StringBuilder()
    var autoNum = 1
    var sawExplicitHeader = false
    var pendingPartHeading: String? = null

    fun flush() {
        val cleanedBody = currentBody.toString().replace("**", "").trim()
        val rawHeading = currentHeading.replace("**", "").trimStart('#').trim()
        if (cleanedBody.isBlank() && PART_HEADER_REGEX.matches(rawHeading)) {
            // product: fold empty part dividers into the next chapter so positions stay aligned
            pendingPartHeading = rawHeading
            currentHeading = ""
            currentBody.clear()
            return
        }
        if (rawHeading.isNotBlank() || cleanedBody.isNotBlank()) {
            val baseHeading = rawHeading.ifBlank { "Chapter $autoNum" }
            val matchedNum = Regex("""(?i)\bchapter\s+(\d+)""").find(baseHeading)
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: autoNum
            val chapterNum = matchedNum.coerceAtLeast(1)
            val headingText = if (pendingPartHeading != null) {
                "$pendingPartHeading — $baseHeading"
            } else {
                baseHeading
            }
            pendingPartHeading = null
            sections.add(
                ChapterSummarySection(
                    chapterNumber = chapterNum,
                    heading = headingText,
                    body = cleanedBody,
                    positionIndex = sections.size + 1
                )
            )
            // order: keep unnumbered trailing sections (like Epilogue) ahead of prior numbered chapters
            autoNum = maxOf(autoNum, chapterNum) + 1
            currentHeading = ""
            currentBody.clear()
        }
    }

    val headerRegex = Regex(
        """^\s*(?:#+\s*|\*\*\s*)?(?:(?i:chapter|part|section)\s+(?:\d+|[IVXLCDM]+)\b.*|(?i:prologue|epilogue)(?:\s*[:\-—].*)?(?:\*\*)?)$"""
    )
    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            if (currentBody.isNotEmpty()) currentBody.appendLine()
            continue
        }
        if (headerRegex.matches(trimmed) && trimmed.length <= 120) {
            if (!sawExplicitHeader) {
                // guard: drop unheaded intro chatter before the first chapter heading
                currentBody.clear()
                sawExplicitHeader = true
            } else {
                flush()
            }
            currentHeading = trimmed.trimStart('#').trim().replace("**", "").trim()
        } else {
            currentBody.appendLine(line)
        }
    }
    if (sawExplicitHeader) {
        flush()
    }

    if (sections.isEmpty()) {
        return listOf(
            ChapterSummarySection(
                chapterNumber = 1,
                heading = "Summary",
                body = cleanedRaw.replace("**", "").trim()
            )
        )
    }
    return sections
}

fun findSectionIndexForChapter(
    sections: List<ChapterSummarySection>,
    chapterNumber: Int
): Int {
    if (sections.isEmpty()) return 0
    val exactIndex = sections.indexOfFirst { it.positionIndex == chapterNumber }
    if (exactIndex >= 0) return exactIndex
    val priorIndex = sections.indexOfLast { it.positionIndex <= chapterNumber }
    return if (priorIndex >= 0) priorIndex else 0
}

private val NON_CHAPTER_LABELS = setOf(
    "intro",
    "introduction",
    "credits",
    "opening credits",
    "closing credits",
    "end credits",
    "outro",
    "foreword",
    "afterword",
    "dedication",
    "copyright",
    "acknowledgments",
    "acknowledgements",
    "about the author",
    "about the narrator"
)

private val CHAPTER_NUMBER_REGEX = Regex("""(?i)\b(?:chapter|ch\.?|part)\s+(\d+)\b""")

fun resolveChapterDurationsForSummaries(
    sections: List<ChapterSummarySection>,
    chapters: List<FinalChapter>
): Map<Int, Double> {
    if (sections.isEmpty() || chapters.isEmpty()) return emptyMap()
    val withDurations = chapters.filter { it.durationSeconds != null && it.durationSeconds > 0.0 }
    if (withDurations.isEmpty()) return emptyMap()

    val numberedMap = mutableMapOf<Int, Double>()
    var prologueDuration: Double? = null
    var epilogueDuration: Double? = null

    val mainChapters = mutableListOf<FinalChapter>()
    for (ch in withDurations) {
        val dur = ch.durationSeconds ?: continue
        val lower = ch.title.trim().lowercase()
        when {
            lower.contains("prologue") -> {
                prologueDuration = prologueDuration ?: dur
            }
            lower.contains("epilogue") -> {
                epilogueDuration = epilogueDuration ?: dur
            }
            NON_CHAPTER_LABELS.any { lower == it || lower.startsWith("$it ") || lower.startsWith("$it:") } -> {
                continue
            }
            else -> {
                mainChapters.add(ch)
                val matched = CHAPTER_NUMBER_REGEX.find(ch.title)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (matched != null && matched !in numberedMap) {
                    numberedMap[matched] = dur
                }
            }
        }
    }

    val result = mutableMapOf<Int, Double>()
    var ordinalIdx = 0
    sections.forEachIndexed { idx, sec ->
        val lowerHeading = sec.heading.trim().lowercase()
        val matchedDuration: Double? = when {
            lowerHeading.contains("prologue") -> prologueDuration
            lowerHeading.contains("epilogue") -> epilogueDuration
            else -> {
                val explicitNum = numberedMap[sec.chapterNumber]
                if (explicitNum != null) {
                    explicitNum
                } else {
                    val candidate = mainChapters.getOrNull(ordinalIdx)?.durationSeconds
                    ordinalIdx += 1
                    candidate
                }
            }
        }
        if (matchedDuration != null && matchedDuration > 0.0) {
            result[idx] = matchedDuration
        }
    }
    return result
}

internal fun isSummaryChapterLocked(
    chapterPositionIndex: Int,
    highestUnlockedChapter: Int
): Boolean {
    return chapterPositionIndex > highestUnlockedChapter.coerceAtLeast(0)
}

internal fun formatSummaryChapterDropdownLabel(displayedChapter: Int): String {
    return "Chapter ${displayedChapter.coerceAtLeast(1)}"
}

@Composable
fun SpoilerSafeSummaryCard(
    summaryText: String,
    currentChapter: Int,
    onCurrentChapterChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    audioChapters: List<FinalChapter> = emptyList(),
    listeningSpeed: Float = 1.0f,
    highestUnlockedChapter: Int = currentChapter,
    manualControlsEnabled: Boolean = true
) {
    val sections = remember(summaryText) { parseChapterSummarySections(summaryText) }
    val durationMap = remember(sections, audioChapters) {
        resolveChapterDurationsForSummaries(sections, audioChapters)
    }
    val maxSectionChapter = remember(sections) {
        sections.maxOfOrNull { it.positionIndex } ?: 1
    }
    val safeHighestUnlocked = highestUnlockedChapter.coerceAtLeast(0)
    val visibleAnchorChapter = if (safeHighestUnlocked == 0) {
        0
    } else {
        minOf(currentChapter.coerceAtLeast(1), safeHighestUnlocked)
    }
    val revealedChapters = remember(summaryText) { mutableStateMapOf<Int, Boolean>() }
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var dropdownExpanded by remember { mutableStateOf(false) }

    if (sections.isEmpty()) return

    val initialPage = remember(summaryText) {
        findSectionIndexForChapter(sections, visibleAnchorChapter.coerceAtLeast(1))
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { sections.size }
    )

    LaunchedEffect(visibleAnchorChapter, sections) {
        val targetPage = findSectionIndexForChapter(sections, visibleAnchorChapter.coerceAtLeast(1))
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    val displayedChapter = sections.getOrNull(pagerState.currentPage)?.positionIndex
        ?: visibleAnchorChapter.coerceAtLeast(1)
    val isDisplayedChapterLocked = isSummaryChapterLocked(displayedChapter, safeHighestUnlocked)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        onClick = { dropdownExpanded = true },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.primary.copy(alpha = 0.14f),
                        contentColor = colors.onPrimaryContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            if (isDisplayedChapterLocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Locked",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = formatSummaryChapterDropdownLabel(displayedChapter),
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Jump to chapter",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        sections.forEachIndexed { index, sec ->
                            // product: gate locked titles strictly by highestUnlockedChapter so rewinding preserves unlocks
                            val isLockedInMenu = isSummaryChapterLocked(sec.positionIndex, safeHighestUnlocked)
                            val isBookmarked = sec.positionIndex == visibleAnchorChapter
                            DropdownMenuItem(
                                text = {
                                    // product: never show titles for chapters past the bookmark in the quick-jump menu
                                    Text(
                                        text = if (isLockedInMenu) "Chapter ${sec.positionIndex}" else sec.heading,
                                        style = if (isLockedInMenu) {
                                            MaterialTheme.typography.bodyMedium.tabular()
                                        } else {
                                            MaterialTheme.typography.bodyMedium.bookText()
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    when {
                                        isLockedInMenu -> Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        isBookmarked -> Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    dropdownExpanded = false
                                    if (manualControlsEnabled) {
                                        onCurrentChapterChange(sec.positionIndex)
                                    }
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                }
                            )
                        }
                    }
                }

                if (manualControlsEnabled) {
                    Spacer(modifier = Modifier.width(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = { onCurrentChapterChange((currentChapter - 1).coerceAtLeast(0)) },
                            enabled = currentChapter > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Previous chapter"
                            )
                        }
                        FilledTonalIconButton(
                            onClick = {
                                onCurrentChapterChange(
                                    (currentChapter + 1).coerceAtMost(maxOf(maxSectionChapter, currentChapter))
                                )
                            },
                            enabled = currentChapter < maxSectionChapter,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Next chapter"
                            )
                        }
                    }
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val sec = sections[page]
            val isSpoiler = isSummaryChapterLocked(sec.positionIndex, safeHighestUnlocked)
            val isRevealed = !isSpoiler || (revealedChapters[page] == true)
            val isCurrent = sec.positionIndex == visibleAnchorChapter
            val baseDuration = durationMap[page]
            val durationLabel = baseDuration?.let { dur ->
                formatCompactDuration(adjustDurationForSpeed(dur, listeningSpeed))
            }

            val cardColor = when {
                isCurrent -> colors.primaryContainer.copy(alpha = 0.88f)
                isSpoiler && !isRevealed -> colors.surfaceContainerLow
                else -> colors.surfaceContainerHigh
            }
            val contentColor = when {
                isCurrent -> colors.onPrimaryContainer
                else -> colors.onSurface
            }

            Surface(
                color = cardColor,
                contentColor = contentColor,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp)
                    .animateContentSize()
            ) {
                if (isSpoiler && !isRevealed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // product: hide heading text for locked chapters so swiping never spoils plot
                            Text(
                                text = "Chapter ${sec.positionIndex}",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                fontWeight = FontWeight.SemiBold
                            )
                            if (durationLabel != null) {
                                Text(
                                    text = durationLabel,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceContainerHighest,
                            contentColor = colors.onSurfaceVariant,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable { revealedChapters[page] = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Reveal Chapter ${sec.positionIndex}",
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Text(
                            text = "Tap lock to reveal Chapter ${sec.positionIndex}",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Hidden to avoid spoilers while swiping",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ShapedBadge(
                                containerColor = if (isCurrent) colors.primary else colors.secondaryContainer,
                                contentColor = if (isCurrent) colors.onPrimary else colors.onSecondaryContainer,
                                shape = if (isCurrent) RoundedCornerShape(12.dp) else CircleShape,
                                size = 38.dp
                            ) {
                                Text(
                                    text = sec.chapterNumber.toString(),
                                    style = MaterialTheme.typography.labelLarge.tabular()
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Text(
                                text = sec.heading,
                                style = MaterialTheme.typography.titleMedium.bookText(),
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            if (durationLabel != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = durationLabel,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (isCurrent) {
                                        colors.onPrimaryContainer
                                    } else {
                                        colors.onSurfaceVariant
                                    }
                                )
                            }

                            if (isSpoiler) {
                                TextButton(
                                    onClick = { revealedChapters[page] = false },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Hide")
                                }
                            }
                        }

                        if (sec.body.isNotBlank()) {
                            Text(
                                text = sec.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor.copy(alpha = 0.92f)
                            )
                        }

                        if (isSpoiler && manualControlsEnabled) {
                            TextButton(
                                onClick = { onCurrentChapterChange(sec.positionIndex) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text("Unlock through Chapter ${sec.positionIndex}")
                            }
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = {
                    val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                    scope.launch { pagerState.animateScrollToPage(prev) }
                },
                enabled = pagerState.currentPage > 0,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous chapter card"
                )
            }

            Text(
                text = "${pagerState.currentPage + 1} / ${sections.size} • Swipe chapters",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = colors.onSurfaceVariant
            )

            IconButton(
                onClick = {
                    val next = (pagerState.currentPage + 1).coerceAtMost(sections.lastIndex)
                    scope.launch { pagerState.animateScrollToPage(next) }
                },
                enabled = pagerState.currentPage < sections.lastIndex,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next chapter card"
                )
            }
        }
    }
}
