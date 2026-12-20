package com.poketa.app.proactive.detection

import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class InsightReconcilerTest {

    private val now = Instant.parse("2026-12-20T03:00:00Z")

    private fun entity(
        id: Long,
        kind: InsightKind,
        key: String = "key-$id",
        dismissedAt: Instant? = null
    ) = InsightEntity(
        id = id,
        dedupKey = key,
        kind = kind,
        priority = InsightPriority.P2,
        title = "Judul $id",
        body = "Isi $id",
        evidenceJson = "[]",
        analysisPeriod = "2026-12",
        calculationResult = "hasil",
        dataCompleteness = "lengkap",
        reliability = "tinggi",
        createdAt = now,
        dismissedAt = dismissedAt
    )

    private fun draft(key: String = "key-1") = InsightDraft(
        dedupKey = key,
        kind = InsightKind.BUDGET_WARNING,
        priority = InsightPriority.P1,
        title = "Judul baru",
        body = "Isi baru",
        evidence = listOf("bukti"),
        analysisPeriod = "2026-12",
        calculationResult = "hasil baru",
        dataCompleteness = "sebagian",
        reliability = "sedang",
        entityType = "BUDGET",
        entityRef = "7",
        score = 0.9,
        createdAt = now
    )

    @Test
    fun staleIds_marksMissingStatefulInsightsOnly() {
        val active = listOf(
            entity(1, InsightKind.BILL_DUE, "bill-1"),
            entity(2, InsightKind.BUDGET_WARNING, "budget-1"),
            entity(3, InsightKind.SAVINGS_COMPLETED, "goal-done")
        )
        val stale = InsightReconciler.staleIds(active, setOf("budget-1"))
        assertEquals(listOf(1L), stale)
    }

    @Test
    fun staleIds_ignoresNonStatefulKinds() {
        val active = listOf(
            entity(5, InsightKind.SAVINGS_PROGRESS, "savings-1"),
            entity(6, InsightKind.SAVINGS_COMPLETED, "savings-done")
        )
        assertTrue(InsightReconciler.staleIds(active, emptySet()).isEmpty())
    }

    @Test
    fun staleIds_returnsEmptyWhenAllCurrent() {
        val active = listOf(
            entity(1, InsightKind.BILL_OVERDUE, "bill-overdue"),
            entity(2, InsightKind.SPENDING_ANOMALY, "anomaly")
        )
        assertTrue(InsightReconciler.staleIds(active, setOf("bill-overdue", "anomaly")).isEmpty())
    }

    @Test
    fun staleIds_includesDataIntegrityWhenMissing() {
        val active = listOf(entity(9, InsightKind.DATA_INTEGRITY, "integrity"))
        assertEquals(listOf(9L), InsightReconciler.staleIds(active, emptySet()))
    }

    @Test
    fun merged_updatesContentFieldsAndPreservesIdentity() {
        val prior = entity(4, InsightKind.BUDGET_WARNING, "key-1")
        val merged = InsightReconciler.merged(prior, draft("key-1"), """["bukti"]""")
        assertNotNull(merged)
        merged!!
        assertEquals(4L, merged.id)
        assertEquals(prior.createdAt, merged.createdAt)
        assertEquals(prior.dedupKey, merged.dedupKey)
        assertEquals("Judul baru", merged.title)
        assertEquals("Isi baru", merged.body)
        assertEquals("""["bukti"]""", merged.evidenceJson)
        assertEquals("BUDGET", merged.entityType)
        assertEquals("7", merged.entityRef)
        assertEquals(0.9, merged.score, 0.0001)
    }

    @Test
    fun merged_returnsNullWhenPriorDismissed() {
        val prior = entity(4, InsightKind.BUDGET_WARNING, "key-1", dismissedAt = now)
        assertNull(InsightReconciler.merged(prior, draft("key-1"), "[]"))
    }

    @Test
    fun merged_returnsEqualCopyWhenNothingChanged() {
        val prior = entity(1, InsightKind.BUDGET_WARNING, "key-1").copy(
            priority = InsightPriority.P1,
            title = "Judul baru",
            body = "Isi baru",
            evidenceJson = """["bukti"]""",
            analysisPeriod = "2026-12",
            calculationResult = "hasil baru",
            dataCompleteness = "sebagian",
            reliability = "sedang",
            entityType = "BUDGET",
            entityRef = "7",
            score = 0.9
        )
        val merged = InsightReconciler.merged(prior, draft("key-1"), """["bukti"]""")
        assertEquals(prior, merged)
    }
}
