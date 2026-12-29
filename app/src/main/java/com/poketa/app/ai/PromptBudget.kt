package com.poketa.app.ai

object PromptBudget {
    const val MAX_CONTEXT_TOKENS = 2048
    const val MAX_OUTPUT_TOKENS = 512
    const val LOW_CONTEXT_OUTPUT_TOKENS = 256
    const val INPUT_BUDGET_TOKENS = MAX_CONTEXT_TOKENS - MAX_OUTPUT_TOKENS
    const val MAX_HISTORY_TURNS = 6
    const val MAX_MEMORY_LINES = 10

    data class Fitted(
        val memoryLines: List<String>,
        val history: List<ChatTurn>,
        val truncated: Boolean
    )

    fun estimateTokens(text: String): Int = if (text.isEmpty()) 0 else (text.length + 3) / 4

    fun effectiveContextTokens(modelContextTokens: Int): Int = minOf(MAX_CONTEXT_TOKENS, modelContextTokens)

    fun outputTokenLimit(modelContextTokens: Int): Int {
        val effective = effectiveContextTokens(modelContextTokens)
        return if (effective < MAX_CONTEXT_TOKENS) {
            minOf(LOW_CONTEXT_OUTPUT_TOKENS, (effective / 5).coerceAtLeast(1))
        } else {
            MAX_OUTPUT_TOKENS
        }
    }

    fun inputBudgetTokens(modelContextTokens: Int): Int =
        (effectiveContextTokens(modelContextTokens) - outputTokenLimit(modelContextTokens)).coerceAtLeast(0)

    fun fit(
        systemPromptWithoutMemory: String,
        memoryLines: List<String>,
        history: List<ChatTurn>,
        question: String,
        budgetTokens: Int = INPUT_BUDGET_TOKENS
    ): Fitted {
        val baseTokens = estimateTokens(systemPromptWithoutMemory) + estimateTokens(question) + 8
        var remaining = budgetTokens - baseTokens
        val fittedMemory = ArrayList<String>()
        for (line in memoryLines.take(MAX_MEMORY_LINES)) {
            val cost = estimateTokens(line) + 1
            if (cost > remaining) break
            fittedMemory += line
            remaining -= cost
        }
        val fittedHistory = ArrayDeque<ChatTurn>()
        for (turn in history.takeLast(MAX_HISTORY_TURNS).asReversed()) {
            val cost = estimateTokens(turn.content) + 1
            if (cost > remaining) break
            fittedHistory.addFirst(turn)
            remaining -= cost
        }
        val truncated = fittedMemory.size < memoryLines.size || fittedHistory.size < history.size
        return Fitted(fittedMemory, fittedHistory.toList(), truncated)
    }
}
