package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenRouterClientTest {

    @Test
    fun parseOpenRouterSummaryResponseReturnsValidContent() {
        val body = """
            {"choices":[{"finish_reason":"stop","message":{"content":"Chapter 1\nAlice leaves."}}]}
        """.trimIndent()
        assertEquals("Chapter 1\nAlice leaves.", parseOpenRouterSummaryResponse(body))
    }

    @Test
    fun parseOpenRouterSummaryResponseJoinsArrayContentParts() {
        val body = """
            {"choices":[{"finish_reason":"stop","message":{"content":[{"text":"Chapter 1"},{"text":"Alice leaves."}]}}]}
        """.trimIndent()
        assertEquals("Chapter 1\nAlice leaves.", parseOpenRouterSummaryResponse(body))
    }

    @Test
    fun parseOpenRouterSummaryResponseThrowsOnMissingChoices() {
        val ex = assertThrows(IncompleteSummaryException::class.java) {
            parseOpenRouterSummaryResponse("""{"choices":[]}""")
        }
        assertEquals("Model returned no summary.", ex.message)
    }

    @Test
    fun parseOpenRouterSummaryResponseThrowsOnBlankContent() {
        val body = """{"choices":[{"finish_reason":"stop","message":{"content":"   "}}]}"""
        val ex = assertThrows(IncompleteSummaryException::class.java) {
            parseOpenRouterSummaryResponse(body)
        }
        assertEquals("Model returned an empty summary.", ex.message)
    }

    @Test
    fun parseOpenRouterSummaryResponseThrowsOnLengthFinishReason() {
        val body = """{"choices":[{"finish_reason":"length","message":{"content":"Chapter 1\nCut off"}}]}"""
        val ex = assertThrows(IncompleteSummaryException::class.java) {
            parseOpenRouterSummaryResponse(body)
        }
        assertEquals(
            "Model stopped early (response cut off). Keeping previous summary.",
            ex.message
        )
    }
}
