package com.poketa.app.core.finance

import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class IntelligenceRulesTest {

    private fun expense(amount: Long, date: String, categoryId: Long = 1L, id: Long = 0L) = TransactionEntity(
        id = id,
        type = TransactionType.EXPENSE,
        amount = amount,
        categoryId = categoryId,
        date = LocalDate.parse(date),
        idempotencyKey = "exp-$id-$amount-$date"
    )

    @Test
    fun anomaly_requiresAtLeastThreeMonthsOfHistory() {
        val transactions = listOf(
            expense(500_000, "2026-10-10", id = 1),
            expense(500_000, "2026-11-10", id = 2),
            expense(2_000_000, "2026-12-10", id = 3)
        )
        assertNull(SpendingAnalyzer.detectAnomaly(transactions, 1L, YearMonth.of(2026, 12)))
    }

    @Test
    fun anomaly_detectsMeaningfulIncreaseAgainstThreeMonthBaseline() {
        val transactions = listOf(
            expense(400_000, "2026-09-10", id = 1),
            expense(500_000, "2026-10-10", id = 2),
            expense(600_000, "2026-11-10", id = 3),
            expense(1_500_000, "2026-12-10", id = 4)
        )
        val result = SpendingAnalyzer.detectAnomaly(transactions, 1L, YearMonth.of(2026, 12))
        assertNotNull(result)
        result!!
        assertEquals(500_000L, result.baselineAverage)
        assertEquals(3, result.monthsWithData)
        assertEquals(1_500_000L, result.currentMonthSpending)
        assertEquals(1_000_000L, result.difference)
        assertTrue(result.ratio >= 3f)
        assertTrue(result.provisional)
    }

    @Test
    fun anomaly_suppressesSmallOrNormalChanges() {
        val normal = listOf(
            expense(400_000, "2026-09-10", id = 1),
            expense(500_000, "2026-10-10", id = 2),
            expense(600_000, "2026-11-10", id = 3),
            expense(700_000, "2026-12-10", id = 4)
        )
        assertNull(SpendingAnalyzer.detectAnomaly(normal, 1L, YearMonth.of(2026, 12)))

        val smallDelta = listOf(
            expense(50_000, "2026-09-10", id = 1),
            expense(50_000, "2026-10-10", id = 2),
            expense(50_000, "2026-11-10", id = 3),
            expense(95_000, "2026-12-10", id = 4)
        )
        assertNull(SpendingAnalyzer.detectAnomaly(smallDelta, 1L, YearMonth.of(2026, 12)))
    }

    @Test
    fun anomaly_ignoresOtherCategoriesAndIncome() {
        val transactions = listOf(
            expense(400_000, "2026-09-10", id = 1),
            expense(500_000, "2026-10-10", id = 2),
            expense(600_000, "2026-11-10", id = 3),
            expense(2_000_000, "2026-12-10", id = 4, categoryId = 2L),
            TransactionEntity(
                id = 5,
                type = TransactionType.INCOME,
                amount = 5_000_000,
                categoryId = 1L,
                date = LocalDate.parse("2026-12-01"),
                idempotencyKey = "income-1"
            )
        )
        assertNull(SpendingAnalyzer.detectAnomaly(transactions, 1L, YearMonth.of(2026, 12)))
    }

    @Test
    fun priorityScore_usesDocumentedWeights() {
        val score = PriorityEngine.score(PriorityInputs(100, 100, 100, 100, 100))
        assertEquals(100.0, score, 0.001)
        val low = PriorityEngine.score(PriorityInputs(0, 0, 0, 0, 0))
        assertEquals(0.0, low, 0.001)
        val mixed = PriorityEngine.score(PriorityInputs(80, 60, 100, 50, 20))
        assertEquals(72.5, mixed, 0.001)
    }

    @Test
    fun priorityClassification_isExplicit() {
        assertEquals(InsightPriority.P0, PriorityEngine.priorityFor(InsightKind.DATA_INTEGRITY))
        assertEquals(InsightPriority.P1, PriorityEngine.priorityFor(InsightKind.BILL_DUE))
        assertEquals(InsightPriority.P1, PriorityEngine.priorityFor(InsightKind.BILL_OVERDUE))
        assertEquals(InsightPriority.P1, PriorityEngine.priorityFor(InsightKind.BUDGET_EXCEEDED))
        assertEquals(InsightPriority.P2, PriorityEngine.priorityFor(InsightKind.BUDGET_WARNING))
        assertEquals(InsightPriority.P2, PriorityEngine.priorityFor(InsightKind.SPENDING_ANOMALY))
        assertEquals(InsightPriority.P3, PriorityEngine.priorityFor(InsightKind.SAVINGS_PROGRESS))
        assertEquals(InsightPriority.P3, PriorityEngine.priorityFor(InsightKind.SAVINGS_COMPLETED))
    }

    @Test
    fun priorityRanking_ordersByPriorityThenScore() {
        val ranked = PriorityEngine.rankEligible(
            listOf(
                ScoredInsight(InsightPriority.P2, 90.0, "a"),
                ScoredInsight(InsightPriority.P1, 40.0, "b"),
                ScoredInsight(InsightPriority.P1, 70.0, "c"),
                ScoredInsight(InsightPriority.P3, 99.0, "d")
            )
        )
        assertEquals(listOf("c", "b", "a", "d"), ranked.map { it.dedupKey })
    }

    @Test
    fun moneyFormatting_isIndonesianRupiah() {
        assertEquals("Rp 0", Money.format(0))
        assertEquals("Rp 1.234.567", Money.format(1_234_567))
        assertEquals("-Rp 5.000", Money.format(-5_000))
        assertEquals("Rp 1,5 jt", Money.formatCompact(1_500_000))
        assertEquals("+Rp 250.000", Money.formatSigned(true, 250_000))
        assertEquals("-Rp 250.000", Money.formatSigned(false, 250_000))
    }

    @Test
    fun moneyParsing_handlesCommonIndonesianInput() {
        assertEquals(1_500_000L, Money.parseInput("Rp 1.500.000"))
        assertEquals(1_500_000L, Money.parseInput("1.500.000"))
        assertEquals(25_000L, Money.parseInput("25000"))
        assertNull(Money.parseInput(""))
        assertNull(Money.parseInput("abc"))
        assertNull(Money.parseInput("-1000"))
        assertNull(Money.parseInput("12,5"))
        assertNull(Money.parseInput("9999999999999999"))
    }

    @Test
    fun categorySpending_netOfRefundsAndShares() {
        val transactions = listOf(
            TransactionEntity(id = 1, type = TransactionType.EXPENSE, amount = 600_000, categoryId = 1, date = LocalDate.parse("2026-12-02"), idempotencyKey = "1"),
            TransactionEntity(id = 2, type = TransactionType.EXPENSE, amount = 400_000, categoryId = 2, date = LocalDate.parse("2026-12-03"), idempotencyKey = "2"),
            TransactionEntity(id = 3, type = TransactionType.REFUND, amount = 100_000, categoryId = 1, date = LocalDate.parse("2026-12-04"), idempotencyKey = "3"),
            TransactionEntity(id = 4, type = TransactionType.EXPENSE, amount = 999_000, categoryId = 3, date = LocalDate.parse("2026-11-04"), idempotencyKey = "4")
        )
        val spending = FinanceCore.categorySpending(
            transactions,
            LocalDate.parse("2026-12-01"),
            LocalDate.parse("2026-12-31")
        )
        assertEquals(2, spending.size)
        assertEquals(1L, spending[0].categoryId)
        assertEquals(500_000L, spending[0].total)
        assertEquals(55.6f, spending[0].sharePercent, 0.05f)
        assertEquals(2L, spending[1].categoryId)
        assertEquals(400_000L, spending[1].total)
    }
}
