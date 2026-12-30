package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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

    @Test
    fun buildOpenRouterChapterCountPromptsFormatsTitleAndAuthor() {
        val withAuthor = buildOpenRouterChapterCountPrompts(title = " Project Hail Mary ", author = " Andy Weir ")
        assertTrue(withAuthor.userPrompt.contains(""""Project Hail Mary" by Andy Weir"""))
        assertTrue(withAuthor.systemPrompt.contains("COUNT: UNKNOWN"))

        val withoutAuthor = buildOpenRouterChapterCountPrompts(title = "Dune", author = "  ")
        assertEquals("""How many chapters are in "Dune"?""", withoutAuthor.userPrompt)
    }

    @Test
    fun parseOpenRouterChapterCountResponseHandlesCountNoteUnknownAndBounds() {
        val valid = """{"choices":[{"finish_reason":"stop","message":{"content":"COUNT: 30\nNOTE: Prologue + 28 chapters + Epilogue"}}]}"""
        assertEquals(
            ExpectedChapterCountResult(30, "Prologue + 28 chapters + Epilogue"),
            parseOpenRouterChapterCountResponse(valid)
        )

        val bare = """{"choices":[{"finish_reason":"stop","message":{"content":"24"}}]}"""
        assertEquals(ExpectedChapterCountResult(24, ""), parseOpenRouterChapterCountResponse(bare))

        val unknown = """{"choices":[{"finish_reason":"stop","message":{"content":"COUNT: UNKNOWN\nNOTE: Varies by edition"}}]}"""
        assertNull(parseOpenRouterChapterCountResponse(unknown))

        val zero = """{"choices":[{"finish_reason":"stop","message":{"content":"COUNT: 0"}}]}"""
        assertNull(parseOpenRouterChapterCountResponse(zero))

        val huge = """{"choices":[{"finish_reason":"stop","message":{"content":"COUNT: 999"}}]}"""
        assertNull(parseOpenRouterChapterCountResponse(huge))

        assertNull(parseOpenRouterChapterCountResponse("""{"choices":[]}"""))
    }
}
