package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue(report.contains("Status: Export error"))
        assertTrue(report.contains("mux failed"))
        assertTrue(report.contains("stream copy ok"))
    }

    @Test
    fun formatDiagnosticReportRedactsPrivateDetails() {
        val rawLog = """
            Input #0, mov,mp4, from '/storage/emulated/0/Audiobooks/Secret Book.m4b':
              Metadata:
                title           : Secret Book Title
                artist          : Private Author
                album           : Private Series
            Stream mapping:
              Stream #0:0 -> #0:0 (copy)
            Output #0, mp3, to '/data/user/0/com.cheezari.chaptercompanion/cache/ephemeral_injector/out.mp3':
        """.trimIndent()
        val rawError = "Failed opening content://com.android.externalstorage/Secret%20Book.m4b with key sk-or-v1-abc123def456"

        val report = formatDiagnosticReport(
            status = "Export error",
            sourceExtension = "m4b",
            chapterCount = 12,
            ffmpegLog = rawLog,
            lastError = rawError
        )

        assertTrue(report.contains("Format: m4b | Chapters: 12"))
        assertTrue(!report.contains("Secret Book"))
        assertTrue(!report.contains("Private Author"))
        assertTrue(!report.contains("Private Series"))
        assertTrue(!report.contains("/storage/emulated/0/"))
        assertTrue(!report.contains("/data/user/0/"))
        assertTrue(!report.contains("content://com.android"))
        assertTrue(!report.contains("sk-or-v1-"))
        assertTrue(report.contains("Stream #0:0 -> #0:0 (copy)"))
    }

    @Test
    fun redactDiagnosticTextCoversAllPathsKeysAndMetadata() {
        val raw = """
            Failed reading file:///sdcard/Books/MyBook.m4b
            Paths: /sdcard/Music/a.mp3 /mnt/media_rw/b.m4b /proc/123/fd/4
            Token: sk-or-v1-xyz_987
              ALBUM_ARTIST=Secret Narrator
              Composer: Secret Composer
              comment : Private Note
              author: Jane Doe
              description = Secret plot
              Synopsis: Ending twist
        """.trimIndent()

        val redacted = redactDiagnosticText(raw)

        assertTrue(redacted.contains("Failed reading [REDACTED_PATH]"))
        assertTrue(!redacted.contains("file://"))
        assertTrue(!redacted.contains("/sdcard/"))
        assertTrue(!redacted.contains("/mnt/"))
        assertTrue(!redacted.contains("/proc/"))
        assertTrue(redacted.contains("Token: [REDACTED_KEY]"))
        assertTrue(!redacted.contains("sk-or-"))
        assertTrue(!redacted.contains("Secret Narrator"))
        assertTrue(!redacted.contains("Secret Composer"))
        assertTrue(!redacted.contains("Private Note"))
        assertTrue(!redacted.contains("Jane Doe"))
        assertTrue(!redacted.contains("Secret plot"))
        assertTrue(!redacted.contains("Ending twist"))
        assertTrue(redacted.contains("ALBUM_ARTIST= [REDACTED]"))
        assertTrue(redacted.contains("Composer: [REDACTED]"))
        assertTrue(redacted.contains("Synopsis: [REDACTED]"))

        val report = formatDiagnosticReport(
            status = "Failed at /storage/emulated/0/book.m4b",
            sourceExtension = "m4b",
            chapterCount = 1,
            ffmpegLog = "",
            lastError = ""
        )
        assertTrue(report.contains("Status: Failed at [REDACTED_PATH]"))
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
    fun buildOpenRouterSummaryPromptsPremiumMatchesExternalCopyPrompt() {
        val external = buildExternalAiSummaryPrompt(title = "Dune", author = "Frank Herbert")
        val premium = buildOpenRouterSummaryPrompts(
            style = SummaryPromptStyle.PREMIUM,
            customPrompt = "",
            title = "Dune",
            author = "Frank Herbert"
        )
        assertEquals(external, premium.userPrompt)
        assertTrue(premium.systemPrompt.contains("spoiler-safe"))
        assertEquals(
            listOf(
                SummaryPromptStyle.BULLETS,
                SummaryPromptStyle.COMPANION,
                SummaryPromptStyle.PREMIUM,
                SummaryPromptStyle.CUSTOM
            ),
            SummaryPromptStyle.entries
        )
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

    @Test
    fun resolveMigratedSecretPrefersNewStoreAndFlagsLegacyCleanup() {
        assertEquals(Pair("new-key", true), resolveMigratedSecret("new-key", "old-key"))
        assertEquals(Pair("old-key", true), resolveMigratedSecret("", "old-key"))
        assertEquals(Pair("old-key", true), resolveMigratedSecret(null, "old-key"))
        assertEquals(Pair("new-key", false), resolveMigratedSecret("new-key", null))
        assertEquals(Pair("", false), resolveMigratedSecret(null, null))
    }

    @Test
    fun appPreferencesStateUsesExpectedPlayerDefaults() {
        val defaults = AppPreferencesState()
        assertFalse(defaults.skipSilenceEnabled)
        assertEquals(0, defaults.volumeBoostDb)
        assertEquals(15, defaults.jumpSeconds)
        assertEquals(3, defaults.autoRewindSeconds)
        assertFalse(defaults.showUnadjustedPlayerTime)
        assertEquals(LibraryFilterOption.ALL, defaults.libraryFilter)
        assertEquals(LibrarySortOption.RECENT, defaults.librarySort)
    }

    @Test
    fun playerSettingClampingAndNormalizationEnforceBounds() {
        assertEquals(0, clampVolumeBoostDb(-5))
        assertEquals(0, clampVolumeBoostDb(0))
        assertEquals(8, clampVolumeBoostDb(8))
        assertEquals(15, clampVolumeBoostDb(15))
        assertEquals(15, clampVolumeBoostDb(20))

        assertEquals(15, normalizeJumpSeconds(15))
        assertEquals(30, normalizeJumpSeconds(30))
        assertEquals(15, normalizeJumpSeconds(45))
        assertEquals(15, normalizeJumpSeconds(0))
        assertEquals(15, normalizeJumpSeconds(-15))

        assertEquals(0, clampAutoRewindSeconds(-2))
        assertEquals(0, clampAutoRewindSeconds(0))
        assertEquals(3, clampAutoRewindSeconds(3))
        assertEquals(10, clampAutoRewindSeconds(10))
        assertEquals(10, clampAutoRewindSeconds(20))
    }
}
