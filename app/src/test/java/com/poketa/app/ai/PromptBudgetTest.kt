package com.poketa.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptBudgetTest {

    @Test
    fun estimateTokens_roundsUpByFourChars() {
        assertEquals(0, PromptBudget.estimateTokens(""))
        assertEquals(1, PromptBudget.estimateTokens("abc"))
        assertEquals(1, PromptBudget.estimateTokens("abcd"))
        assertEquals(2, PromptBudget.estimateTokens("abcde"))
    }

    @Test
    fun fit_keepsShortMemoryAndHistoryUnchanged() {
        val history = listOf(ChatTurn("user", "Halo"), ChatTurn("model", "Hai"))
        val fitted = PromptBudget.fit("sistem singkat", listOf("- [GOAL] Dana darurat"), history, "Berapa saldo?")
        assertEquals(listOf("- [GOAL] Dana darurat"), fitted.memoryLines)
        assertEquals(history, fitted.history)
        assertFalse(fitted.truncated)

        assertEquals(2048, PromptBudget.effectiveContextTokens(4096))
        assertEquals(512, PromptBudget.outputTokenLimit(4096))
        assertEquals(1536, PromptBudget.inputBudgetTokens(4096))
        assertEquals(1280, PromptBudget.effectiveContextTokens(1280))
        assertEquals(256, PromptBudget.outputTokenLimit(1280))
        assertEquals(1024, PromptBudget.inputBudgetTokens(1280))
    }

    @Test
    fun fit_trimsMemoryLinesWhenOverBudget() {
        val longLine = "x".repeat(2000)
        val lines = listOf(longLine, longLine, longLine, longLine)
        val fitted = PromptBudget.fit("sistem", lines, emptyList(), "tanya")
        assertTrue(fitted.memoryLines.isNotEmpty())
        assertTrue(fitted.memoryLines.size < lines.size)
        assertTrue(fitted.truncated)

        val lowBudget = PromptBudget.inputBudgetTokens(1280)
        val tight = PromptBudget.fit("sistem", lines, emptyList(), "tanya", lowBudget)
        assertTrue(tight.memoryLines.isNotEmpty())
        assertTrue(tight.memoryLines.size < fitted.memoryLines.size)
        assertTrue(tight.truncated)
    }

    @Test
    fun fit_keepsOnlyNewestTurnsWhenHistoryExceedsBudget() {
        val turns = (1..6).map { ChatTurn(if (it % 2 == 0) "model" else "user", "t$it" + "y".repeat(1200)) }
        val fitted = PromptBudget.fit("sistem", emptyList(), turns, "tanya")
        assertTrue(fitted.history.isNotEmpty())
        assertTrue(fitted.history.size < 6)
        assertEquals(turns.last(), fitted.history.last())
        assertTrue(fitted.truncated)
    }

    @Test
    fun fit_limitsHistoryToSixMostRecentTurns() {
        val turns = (1..8).map { ChatTurn(if (it % 2 == 0) "model" else "user", "pesan $it") }
        val fitted = PromptBudget.fit("sistem", emptyList(), turns, "tanya")
        assertEquals(6, fitted.history.size)
        assertEquals(turns.takeLast(6), fitted.history)
        assertTrue(fitted.truncated)
    }

    @Test
    fun fit_limitsMemoryToTenLines() {
        val lines = (1..15).map { "- memori $it" }
        val fitted = PromptBudget.fit("sistem", lines, emptyList(), "tanya")
        assertEquals(10, fitted.memoryLines.size)
        assertTrue(fitted.truncated)
    }

    @Test
    fun fit_handlesOversizedBasePrompt() {
        val fitted = PromptBudget.fit("s".repeat(20_000), listOf("- memori"), listOf(ChatTurn("user", "halo")), "tanya")
        assertTrue(fitted.memoryLines.isEmpty())
        assertTrue(fitted.history.isEmpty())
        assertTrue(fitted.truncated)
    }
}
