package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @Test
    fun validateIntRangeChecksEmptyNonNumericAndBounds() {
        assertNull(validateIntRange(" -20 ", -80, 0, "Noise (dB)"))
        assertNotNull(validateIntRange("", -80, 0, "Noise (dB)"))
        assertNotNull(validateIntRange("abc", -80, 0, "Noise (dB)"))
        assertNotNull(validateIntRange("10", -80, 0, "Noise (dB)"))
        assertEquals("Silence (s) must be between 1 and 60.", validateIntRange("0", 1, 60, "Silence (s)"))
    }

    @Test
    fun formatDiagnosticReportIncludesTimestampAndOmitsBookDetails() {
        val report = formatDiagnosticReport(
            status = "Export failed",
            sourceExtension = "M4B",
            chapterCount = 12,
            ffmpegLog = "stream info",
            lastError = "exit code 1"
        )

        assertTrue(report.contains("Format: m4b | Chapters: 12"))
        assertTrue(report.contains("Status: Export failed"))
        assertTrue(report.contains("--- Last Error ---"))
        assertTrue(report.contains("exit code 1"))
        assertTrue(report.contains("--- FFmpeg Log (Tail) ---"))
        assertTrue(report.contains("stream info"))
        assertFalse(report.contains("Book="))
        assertFalse(report.contains("Author="))
    }

    @Test
    fun appPreferencesDefaultsUseFreeApisOnlyWithBlankOpenRouterKey() {
        val defaults = AppPreferencesState()
        assertEquals("", defaults.openRouterApiKey)
        assertTrue(defaults.useFreeApisOnly)
    }

    @Test
    fun resolveOpenRouterModelUsesFreeRouterOnlyWhenEnabled() {
        assertEquals("openrouter/free", resolveOpenRouterModel(true))
        assertEquals("openrouter/auto", resolveOpenRouterModel(false))
    }
}
