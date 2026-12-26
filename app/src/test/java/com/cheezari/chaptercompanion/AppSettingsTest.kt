package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun resolveOpenRouterModelHonorsFreeOnlyToggle() {
        assertEquals(OPENROUTER_FREE_MODEL, resolveOpenRouterModel(useFreeApisOnly = true))
        assertEquals(OPENROUTER_AUTO_MODEL, resolveOpenRouterModel(useFreeApisOnly = false))
    }

    @Test
    fun formatDiagnosticReportIncludesMetadataAndError() {
        val report = formatDiagnosticReport(
            status = "Export error",
            sourceExtension = "m4b",
            chapterCount = 12,
            ffmpegLog = "stream copy ok",
            lastError = "mux failed"
        )
        assertTrue(report.contains("Format: m4b | Chapters: 12"))
        assertTrue(report.contains("mux failed"))
        assertTrue(report.contains("stream copy ok"))
    }

    @Test
    fun buildOpenRouterSummaryPromptsBuildsBulletsAndCompanion() {
        val bullets = buildOpenRouterSummaryPrompts(
            style = SummaryPromptStyle.BULLETS,
            customPrompt = "",
            title = "Dune",
            author = "Frank Herbert"
        )
        assertTrue(bullets.systemPrompt.contains("• <Key event 1>"))
        assertEquals("""Write a chapter-by-chapter recap for "Dune" by Frank Herbert.""", bullets.userPrompt)

        val companion = buildOpenRouterSummaryPrompts(
            style = SummaryPromptStyle.COMPANION,
            customPrompt = "",
            title = "Dune",
            author = ""
        )
        assertTrue(companion.systemPrompt.contains("Characters:"))
        assertTrue(companion.systemPrompt.contains("Status:"))
        assertEquals("""Create spoiler-safe catch-up cards for "Dune".""", companion.userPrompt)
    }

    @Test
    fun buildOpenRouterSummaryPromptsHandlesCustomAndBlankFallback() {
        val custom = buildOpenRouterSummaryPrompts(
            style = SummaryPromptStyle.CUSTOM,
            customPrompt = "  List only major clues.  ",
            title = "Dune",
            author = "Frank Herbert"
        )
        assertEquals("List only major clues.", custom.systemPrompt)
        assertEquals("""Provide a chapter-by-chapter summary for "Dune" by Frank Herbert.""", custom.userPrompt)

        val fallback = buildOpenRouterSummaryPrompts(
            style = SummaryPromptStyle.CUSTOM,
            customPrompt = "   ",
            title = "Dune",
            author = "Frank Herbert"
        )
        val bullets = buildOpenRouterSummaryPrompts(
            style = SummaryPromptStyle.BULLETS,
            customPrompt = "",
            title = "Dune",
            author = "Frank Herbert"
        )
        assertEquals(bullets, fallback)
    }

    @Test
    fun buildExternalAiSummaryPromptFormatsTitleAuthorAndRules() {
        val withAuthor = buildExternalAiSummaryPrompt(title = "Dune", author = "Frank Herbert")
        assertTrue(withAuthor.contains(""""Dune" by Frank Herbert"""))
        assertTrue(withAuthor.contains("```text"))
        assertTrue(withAuthor.contains("Write in plain prose."))
        assertTrue(withAuthor.contains("real chapter title ONLY"))

        val withoutAuthor = buildExternalAiSummaryPrompt(title = "Dune", author = "  ")
        assertTrue(withoutAuthor.contains(""""Dune" for my audiobook companion app."""))
        assertTrue(!withoutAuthor.contains(""""Dune" by """))
    }
}
