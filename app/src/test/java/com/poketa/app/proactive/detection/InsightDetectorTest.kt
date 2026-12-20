package com.poketa.app.proactive.detection

import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class InsightDetectorTest {

    private val detector = InsightDetector()
    private val today = LocalDate.parse("2026-12-20")
    private val now = Instant.parse("2026-12-20T03:00:00Z")

    private fun detect(
        categories: List<CategoryEntity> = emptyList(),
        transactions: List<TransactionEntity> = emptyList(),
        budgets: List<BudgetEntity> = emptyList(),
        goals: List<SavingsGoalEntity> = emptyList(),
        contributions: List<GoalContributionEntity> = emptyList(),
        bills: List<BillEntity> = emptyList(),
        occurrences: List<BillOccurrenceEntity> = emptyList()
    ) = detector.detect(today, now, categories, transactions, budgets, goals, contributions, bills, occurrences)

    private fun contribution(id: Long, goalId: Long, amount: Long, date: String = "2026-12-01") =
        GoalContributionEntity(
            id = id,
            goalId = goalId,
            amount = amount,
            date = LocalDate.parse(date),
            idempotencyKey = "contrib-$id"
        )

    private fun goal(
        id: Long,
        name: String = "Dana Darurat",
        target: Long = 10_000_000,
        status: GoalStatus = GoalStatus.ACTIVE
    ) = SavingsGoalEntity(
        id = id,
        name = name,
        targetAmount = target,
        status = status,
        createdAt = Instant.parse("2026-11-01T00:00:00Z")
    )

    private fun bill(id: Long, name: String, active: Boolean = true) = BillEntity(
        id = id,
        name = name,
        amount = 300_000,
        recurrence = BillRecurrence.MONTHLY,
        dueDayOfMonth = 20,
        startDate = LocalDate.parse("2026-01-01"),
        isActive = active,
        idempotencyKey = "bill-$id"
    )

    private fun occurrence(
        id: Long,
        billId: Long,
        dueDate: String,
        status: BillStatus = BillStatus.SCHEDULED,
        transactionId: Long? = null
    ) = BillOccurrenceEntity(
        id = id,
        billId = billId,
        periodKey = "M:${dueDate.substring(0, 7)}",
        dueDate = LocalDate.parse(dueDate),
        amount = 300_000,
        status = status,
        transactionId = transactionId
    )

    @Test
    fun completedGoal_stillProducesSavingsCompletedInsight() {
        val drafts = detect(
            goals = listOf(goal(7, status = GoalStatus.COMPLETED)),
            contributions = listOf(contribution(1, 7, 10_000_000))
        )
        assertEquals(1, drafts.size)
        val draft = drafts.single()
        assertEquals(InsightKind.SAVINGS_COMPLETED, draft.kind)
        assertEquals(InsightPriority.P3, draft.priority)
        assertEquals("savings-completed:7", draft.dedupKey)
        assertTrue(draft.evidence.any { it.contains("Dana Darurat") })
    }

    @Test
    fun activeGoalWithEnoughContributions_isTreatedAsCompleted() {
        val drafts = detect(
            goals = listOf(goal(8, target = 5_000_000)),
            contributions = listOf(contribution(1, 8, 6_000_000))
        )
        val kinds = drafts.map { it.kind }
        assertEquals(listOf(InsightKind.SAVINGS_COMPLETED), kinds)
        assertEquals("savings-completed:8", drafts.single().dedupKey)
    }

    @Test
    fun archivedGoal_isIgnored() {
        val drafts = detect(
            goals = listOf(goal(9, status = GoalStatus.ARCHIVED)),
            contributions = listOf(contribution(1, 9, 10_000_000))
        )
        assertTrue(drafts.isEmpty())
    }

    @Test
    fun savingsProgress_emitsHighestMilestoneOnly() {
        val drafts = detect(
            goals = listOf(goal(10, target = 1_000_000)),
            contributions = listOf(contribution(1, 10, 600_000))
        )
        assertEquals(1, drafts.size)
        assertEquals(InsightKind.SAVINGS_PROGRESS, drafts.single().kind)
        assertEquals("savings-milestone:10:50", drafts.single().dedupKey)
        assertTrue(drafts.single().calculationResult.contains("60%"))
    }

    @Test
    fun goalWithoutContributions_producesNoInsight() {
        assertTrue(detect(goals = listOf(goal(11))).isEmpty())
        val zero = detect(
            goals = listOf(goal(11)),
            contributions = listOf(contribution(1, 11, 0))
        )
        assertTrue(zero.isEmpty())
    }

    @Test
    fun overdueBill_producesP1OverdueInsight() {
        val drafts = detect(
            bills = listOf(bill(1, "Listrik")),
            occurrences = listOf(occurrence(1, 1, "2026-12-17", BillStatus.DUE))
        )
        assertEquals(1, drafts.size)
        val draft = drafts.single()
        assertEquals(InsightKind.BILL_OVERDUE, draft.kind)
        assertEquals(InsightPriority.P1, draft.priority)
        assertEquals("bill-overdue:1", draft.dedupKey)
        assertTrue(draft.title.contains("3 hari"))
    }

    @Test
    fun upcomingBillWithinThreeDays_producesDueInsight() {
        val drafts = detect(
            bills = listOf(bill(2, "Internet")),
            occurrences = listOf(occurrence(2, 2, "2026-12-22", BillStatus.SCHEDULED))
        )
        val draft = drafts.single()
        assertEquals(InsightKind.BILL_DUE, draft.kind)
        assertEquals("bill-due:2", draft.dedupKey)
        assertTrue(draft.title.contains("dalam 2 hari"))
    }

    @Test
    fun farFutureOrInactiveBills_produceNoInsight() {
        val future = detect(
            bills = listOf(bill(3, "Asuransi")),
            occurrences = listOf(occurrence(3, 3, "2026-12-31", BillStatus.SCHEDULED))
        )
        assertTrue(future.isEmpty())

        val inactive = detect(
            bills = listOf(bill(4, "Langganan", active = false)),
            occurrences = listOf(occurrence(4, 4, "2026-12-18", BillStatus.DUE))
        )
        assertTrue(inactive.isEmpty())
    }

    @Test
    fun budgetExceededAndWarning_onlyForCurrentMonth() {
        val categories = listOf(
            CategoryEntity(id = 1, name = "Makan", kind = CategoryKind.EXPENSE),
            CategoryEntity(id = 2, name = "Transportasi", kind = CategoryKind.EXPENSE)
        )
        val transactions = listOf(
            TransactionEntity(id = 1, type = TransactionType.EXPENSE, amount = 1_200_000, categoryId = 1, date = today, idempotencyKey = "t1"),
            TransactionEntity(id = 2, type = TransactionType.EXPENSE, amount = 850_000, categoryId = 2, date = today, idempotencyKey = "t2")
        )
        val budgets = listOf(
            BudgetEntity(id = 1, categoryId = 1, limitAmount = 1_000_000, periodYear = 2026, periodMonth = 12),
            BudgetEntity(id = 2, categoryId = 2, limitAmount = 1_000_000, periodYear = 2026, periodMonth = 12),
            BudgetEntity(id = 3, categoryId = 1, limitAmount = 1_000, periodYear = 2026, periodMonth = 11)
        )
        val drafts = detect(categories = categories, transactions = transactions, budgets = budgets)
        val byKind = drafts.associateBy { it.kind }
        assertEquals(setOf(InsightKind.BUDGET_EXCEEDED, InsightKind.BUDGET_WARNING), byKind.keys)
        assertEquals("budget-exceeded:1:2026-12", byKind.getValue(InsightKind.BUDGET_EXCEEDED).dedupKey)
        assertEquals("budget-warning:2:2026-12", byKind.getValue(InsightKind.BUDGET_WARNING).dedupKey)
        assertTrue(byKind.getValue(InsightKind.BUDGET_WARNING).title.contains("Transportasi"))
    }

    @Test
    fun paidOccurrenceWithoutTransaction_producesP0IntegrityInsight() {
        val drafts = detect(
            bills = listOf(bill(5, "Air")),
            occurrences = listOf(occurrence(5, 5, "2026-12-10", BillStatus.PAID, transactionId = null))
        )
        val draft = drafts.single()
        assertEquals(InsightKind.DATA_INTEGRITY, draft.kind)
        assertEquals(InsightPriority.P0, draft.priority)
        assertEquals("integrity:paid-without-tx:5", draft.dedupKey)
    }

    @Test
    fun paidOccurrenceWithTransaction_isConsistentAndSilent() {
        val drafts = detect(
            bills = listOf(bill(6, "Air")),
            occurrences = listOf(occurrence(6, 6, "2026-12-10", BillStatus.PAID, transactionId = 99))
        )
        assertTrue(drafts.isEmpty())
    }

    @Test
    fun results_areSortedByPriorityThenScore() {
        val categories = listOf(CategoryEntity(id = 1, name = "Makan", kind = CategoryKind.EXPENSE))
        val drafts = detect(
            categories = categories,
            transactions = listOf(
                TransactionEntity(id = 1, type = TransactionType.EXPENSE, amount = 1_200_000, categoryId = 1, date = today, idempotencyKey = "t1")
            ),
            budgets = listOf(BudgetEntity(id = 1, categoryId = 1, limitAmount = 1_000_000, periodYear = 2026, periodMonth = 12)),
            goals = listOf(goal(12, status = GoalStatus.COMPLETED)),
            contributions = listOf(contribution(1, 12, 10_000_000)),
            bills = listOf(bill(7, "Listrik")),
            occurrences = listOf(occurrence(7, 7, "2026-12-18", BillStatus.DUE))
        )
        val order = mapOf(
            InsightPriority.P0 to 0,
            InsightPriority.P1 to 1,
            InsightPriority.P2 to 2,
            InsightPriority.P3 to 3
        )
        val ranks = drafts.map { order.getValue(it.priority) }
        assertEquals(ranks.sorted(), ranks)
        assertEquals(InsightPriority.P1, drafts.first().priority)
        assertEquals(InsightPriority.P3, drafts.last().priority)
        assertFalse(drafts.map { it.dedupKey }.let { it.size != it.toSet().size })
    }
}
