package com.poketa.app.core.finance

import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority

data class PriorityInputs(
    val financialImpact: Int,
    val urgency: Int,
    val evidenceQuality: Int,
    val personalRelevance: Int,
    val novelty: Int
) {
    fun clamped(): PriorityInputs = PriorityInputs(
        financialImpact = financialImpact.coerceIn(0, 100),
        urgency = urgency.coerceIn(0, 100),
        evidenceQuality = evidenceQuality.coerceIn(0, 100),
        personalRelevance = personalRelevance.coerceIn(0, 100),
        novelty = novelty.coerceIn(0, 100)
    )
}

object PriorityEngine {
    const val WEIGHT_FINANCIAL_IMPACT = 0.30
    const val WEIGHT_URGENCY = 0.25
    const val WEIGHT_EVIDENCE_QUALITY = 0.25
    const val WEIGHT_PERSONAL_RELEVANCE = 0.15
    const val WEIGHT_NOVELTY = 0.05

    fun score(inputs: PriorityInputs): Double {
        val c = inputs.clamped()
        val raw = c.financialImpact * WEIGHT_FINANCIAL_IMPACT +
            c.urgency * WEIGHT_URGENCY +
            c.evidenceQuality * WEIGHT_EVIDENCE_QUALITY +
            c.personalRelevance * WEIGHT_PERSONAL_RELEVANCE +
            c.novelty * WEIGHT_NOVELTY
        return (Math.round(raw * 10.0) / 10.0).coerceIn(0.0, 100.0)
    }

    fun priorityFor(kind: InsightKind): InsightPriority = when (kind) {
        InsightKind.DATA_INTEGRITY -> InsightPriority.P0
        InsightKind.BILL_OVERDUE, InsightKind.BILL_DUE, InsightKind.BUDGET_EXCEEDED -> InsightPriority.P1
        InsightKind.BUDGET_WARNING, InsightKind.SPENDING_ANOMALY -> InsightPriority.P2
        InsightKind.SAVINGS_PROGRESS, InsightKind.SAVINGS_COMPLETED -> InsightPriority.P3
    }

    fun rankEligible(insights: List<ScoredInsight>): List<ScoredInsight> {
        val priorityOrder = mapOf(
            InsightPriority.P0 to 0,
            InsightPriority.P1 to 1,
            InsightPriority.P2 to 2,
            InsightPriority.P3 to 3
        )
        return insights.sortedWith(
            compareBy<ScoredInsight> { priorityOrder[it.priority] ?: 9 }
                .thenByDescending { it.score }
        )
    }
}

data class ScoredInsight(
    val priority: InsightPriority,
    val score: Double,
    val dedupKey: String
)
