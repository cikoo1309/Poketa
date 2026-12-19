package com.poketa.app.proactive.detection

import com.google.gson.Gson
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightFeedback
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.util.DateFormats
import com.poketa.app.data.local.PoketaDatabase
import java.time.Instant
import java.time.LocalDate

class InsightService(
    private val db: PoketaDatabase,
    private val detector: InsightDetector = InsightDetector(),
    private val gson: Gson = Gson()
) {
    private val dao = db.insightDao()
    private val statefulKinds = setOf(
        InsightKind.BILL_DUE,
        InsightKind.BILL_OVERDUE,
        InsightKind.BUDGET_WARNING,
        InsightKind.BUDGET_EXCEEDED,
        InsightKind.SPENDING_ANOMALY,
        InsightKind.DATA_INTEGRITY
    )

    suspend fun computeDrafts(
        today: LocalDate = LocalDate.now(DateFormats.DEFAULT_ZONE),
        now: Instant = Instant.now()
    ): List<InsightDraft> {
        val categories = db.categoryDao().getAll()
        val transactions = db.transactionDao().getAll()
        val budgets = db.budgetDao().getAll()
        val goals = db.savingsDao().getGoals()
        val contributions = db.savingsDao().getAllContributions()
        val bills = db.billDao().getBills()
        val occurrences = db.billDao().getAllOccurrences()
        return detector.detect(
            today = today,
            now = now,
            categories = categories,
            transactions = transactions,
            budgets = budgets,
            goals = goals,
            contributions = contributions,
            bills = bills,
            occurrences = occurrences
        )
    }

    suspend fun refresh(
        today: LocalDate = LocalDate.now(DateFormats.DEFAULT_ZONE),
        now: Instant = Instant.now()
    ): Int {
        val drafts = computeDrafts(today, now)
        val currentKeys = drafts.map { it.dedupKey }.toSet()
        val active = dao.getActive()
        val staleIds = active
            .filter { it.kind in statefulKinds && it.dedupKey !in currentKeys }
            .map { it.id }
        if (staleIds.isNotEmpty()) dao.dismissAll(staleIds, now)

        var created = 0
        for (draft in drafts) {
            val prior = dao.getByDedupKey(draft.dedupKey)
            if (prior == null) {
                val id = dao.insertIgnore(draft.toEntity())
                if (id != -1L) created++
            } else if (prior.dismissedAt == null) {
                val updated = prior.copy(
                    title = draft.title,
                    body = draft.body,
                    evidenceJson = gson.toJson(draft.evidence),
                    analysisPeriod = draft.analysisPeriod,
                    calculationResult = draft.calculationResult,
                    dataCompleteness = draft.dataCompleteness,
                    reliability = draft.reliability,
                    entityType = draft.entityType,
                    entityRef = draft.entityRef,
                    score = draft.score
                )
                if (updated != prior) dao.update(updated)
            }
        }
        return created
    }

    suspend fun dismiss(id: Long, now: Instant = Instant.now()) {
        dao.dismiss(id, now)
    }

    suspend fun setFeedback(id: Long, feedback: InsightFeedback) {
        dao.setFeedback(id, feedback)
    }

    private fun InsightDraft.toEntity(): InsightEntity = InsightEntity(
        dedupKey = dedupKey,
        kind = kind,
        priority = priority,
        title = title,
        body = body,
        evidenceJson = gson.toJson(evidence),
        analysisPeriod = analysisPeriod,
        calculationResult = calculationResult,
        dataCompleteness = dataCompleteness,
        reliability = reliability,
        entityType = entityType,
        entityRef = entityRef,
        score = score,
        createdAt = createdAt
    )
}
