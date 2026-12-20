package com.poketa.app.proactive.detection

import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind

object InsightReconciler {
    val statefulKinds: Set<InsightKind> = setOf(
        InsightKind.BILL_DUE,
        InsightKind.BILL_OVERDUE,
        InsightKind.BUDGET_WARNING,
        InsightKind.BUDGET_EXCEEDED,
        InsightKind.SPENDING_ANOMALY,
        InsightKind.DATA_INTEGRITY
    )

    fun staleIds(active: List<InsightEntity>, currentKeys: Set<String>): List<Long> =
        active.filter { it.kind in statefulKinds && it.dedupKey !in currentKeys }.map { it.id }

    fun merged(prior: InsightEntity, draft: InsightDraft, evidenceJson: String): InsightEntity? {
        if (prior.dismissedAt != null) return null
        return prior.copy(
            title = draft.title,
            body = draft.body,
            evidenceJson = evidenceJson,
            analysisPeriod = draft.analysisPeriod,
            calculationResult = draft.calculationResult,
            dataCompleteness = draft.dataCompleteness,
            reliability = draft.reliability,
            entityType = draft.entityType,
            entityRef = draft.entityRef,
            score = draft.score
        )
    }
}
