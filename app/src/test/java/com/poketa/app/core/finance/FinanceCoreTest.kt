package com.poketa.app.core.finance

import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.BudgetState
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceCoreTest {

    private fun tx(
        type: TransactionType,
        amount: Long,
        date: String,
        categoryId: Long? = 1L,
        id: Long = 0L,
        description: String? = null
    ) = TransactionEntity(
        id = id,
        type = type,
        amount = amount,
        categoryId = categoryId,
        date = LocalDate.parse(date),
        description = description,
        idempotencyKey = "test-$id-${type}-${amount}-${date}"
    )

    @Test
    fun actualBalance_combinesOpeningIncomeExpenseAndRefund() {
        val transactions = listOf(
            tx(TransactionType.INCOME, 5_000_000, "2026-12-01", categoryId = 100),
            tx(TransactionType.EXPENSE, 1_250_000, "2026-12-02"),
            tx(TransactionType.REFUND, 250_000, "2026-12-03"),
            tx(TransactionType.EXPENSE, 75_000, "2026-12-04")
        )
        val balance = FinanceCore.actualBalance(1_000_000, transactions)
        assertEquals(1_000_000L + 5_000_000L - 1_250_000L + 250_000L - 75_000L, balance)
    }

    @Test
    fun actualBalance_refundIsNotCountedAsIncomeInMonthlySummary() {
        val transactions = listOf(
            tx(TransactionType.INCOME, 5_000_000, "2026-12-01", categoryId = 100),
            tx(TransactionType.EXPENSE, 1_000_000, "2026-12-02"),
            tx(TransactionType.REFUND, 200_000, "2026-12-03")
        )
        val summary = FinanceCore.monthlySummary(transactions, YearMonth.of(2026, 12))
        assertEquals(5_000_000L, summary.income)
        assertEquals(1_000_000L, summary.expenses)
        assertEquals(200_000L, summary.refunds)
        assertEquals(800_000L, summary.netExpenses)
        assertEquals(4_200_000L, summary.netCashFlow)
        assertEquals(84, summary.savingsRatePercent)
    }

    @Test
    fun monthlySummary_respectsMonthAndYearBoundaries() {
        val transactions = listOf(
            tx(TransactionType.EXPENSE, 100_000, "2026-11-30"),
            tx(TransactionType.EXPENSE, 200_000, "2026-12-01"),
            tx(TransactionType.EXPENSE, 300_000, "2026-12-31"),
            tx(TransactionType.EXPENSE, 400_000, "2027-01-01")
        )
        val december = FinanceCore.monthlySummary(transactions, YearMonth.of(2026, 12))
        assertEquals(500_000L, december.expenses)
        assertEquals(2, december.transactionCount)
        val january = FinanceCore.monthlySummary(transactions, YearMonth.of(2027, 1))
        assertEquals(400_000L, january.expenses)
    }

    @Test
    fun monthlySummary_leapYearFebruary() {
        val transactions = listOf(
            tx(TransactionType.EXPENSE, 10_000, "2028-02-29"),
            tx(TransactionType.EXPENSE, 20_000, "2028-03-01")
        )
        val summary = FinanceCore.monthlySummary(transactions, YearMonth.of(2028, 2))
        assertEquals(10_000L, summary.expenses)
    }

    @Test
    fun monthlySummary_noIncomeHasNoSavingsRate() {
        val summary = FinanceCore.monthlySummary(
            listOf(tx(TransactionType.EXPENSE, 50_000, "2026-12-05")),
            YearMonth.of(2026, 12)
        )
        assertNull(summary.savingsRatePercent)
        assertEquals(-50_000L, summary.netCashFlow)
    }

    @Test
    fun budgetProgress_calculatesUsedRemainingAndSafeState() {
        val budget = BudgetEntity(id = 1, categoryId = 1, limitAmount = 1_000_000, periodYear = 2026, periodMonth = 12)
        val transactions = listOf(
            tx(TransactionType.EXPENSE, 400_000, "2026-12-02"),
            tx(TransactionType.REFUND, 50_000, "2026-12-03"),
            tx(TransactionType.EXPENSE, 150_000, "2026-12-04"),
            tx(TransactionType.EXPENSE, 999_000, "2026-11-30"),
            tx(TransactionType.EXPENSE, 999_000, "2026-12-04", categoryId = 2)
        )
        val progress = FinanceCore.budgetProgress(budget, transactions)
        assertEquals(500_000L, progress.used)
        assertEquals(500_000L, progress.remaining)
        assertEquals(BudgetState.SAFE, progress.state)
        assertEquals(50.0f, progress.utilizationPercent)
    }

    @Test
    fun budgetProgress_warningAtEightyPercent() {
        val budget = BudgetEntity(id = 1, categoryId = 1, limitAmount = 1_000_000, periodYear = 2026, periodMonth = 12)
        val transactions = listOf(tx(TransactionType.EXPENSE, 800_000, "2026-12-02"))
        val progress = FinanceCore.budgetProgress(budget, transactions)
        assertEquals(BudgetState.WARNING, progress.state)
        assertEquals(200_000L, progress.remaining)
        assertEquals(80.0f, progress.utilizationPercent)
    }

    @Test
    fun budgetProgress_exactlyAtLimitIsNotExceeded() {
        val budget = BudgetEntity(id = 1, categoryId = 1, limitAmount = 500_000, periodYear = 2026, periodMonth = 12)
        val progress = FinanceCore.budgetProgress(
            budget,
            listOf(tx(TransactionType.EXPENSE, 500_000, "2026-12-02"))
        )
        assertEquals(BudgetState.WARNING, progress.state)
        assertEquals(0L, progress.remaining)
        assertEquals(0L, progress.exceededBy)
    }

    @Test
    fun budgetProgress_overBudget() {
        val budget = BudgetEntity(id = 1, categoryId = 1, limitAmount = 500_000, periodYear = 2026, periodMonth = 12)
        val progress = FinanceCore.budgetProgress(
            budget,
            listOf(tx(TransactionType.EXPENSE, 650_000, "2026-12-02"))
        )
        assertEquals(BudgetState.EXCEEDED, progress.state)
        assertEquals(-150_000L, progress.remaining)
        assertEquals(150_000L, progress.exceededBy)
        assertEquals(130.0f, progress.utilizationPercent)
    }

    @Test
    fun budgetProgress_zeroLimitIsHandled() {
        val budget = BudgetEntity(id = 1, categoryId = 1, limitAmount = 0, periodYear = 2026, periodMonth = 12)
        val untouched = FinanceCore.budgetProgress(budget, emptyList())
        assertEquals(BudgetState.SAFE, untouched.state)
        assertEquals(0f, untouched.utilizationPercent)
        val spent = FinanceCore.budgetProgress(
            budget,
            listOf(tx(TransactionType.EXPENSE, 1_000, "2026-12-02"))
        )
        assertEquals(BudgetState.EXCEEDED, spent.state)
        assertEquals(1_000L, spent.exceededBy)
    }

    @Test
    fun budgetProgress_uncategorizedSpendingDoesNotAffectCategoryBudget() {
        val budget = BudgetEntity(id = 1, categoryId = 1, limitAmount = 100_000, periodYear = 2026, periodMonth = 12)
        val progress = FinanceCore.budgetProgress(
            budget,
            listOf(tx(TransactionType.EXPENSE, 50_000, "2026-12-02", categoryId = null))
        )
        assertEquals(0L, progress.used)
    }

    @Test
    fun savingsProgress_tracksContributionsWithoutTouchingBalance() {
        val goal = SavingsGoalEntity(id = 7, name = "Dana Darurat", targetAmount = 10_000_000, status = GoalStatus.ACTIVE)
        val contributions = listOf(
            GoalContributionEntity(id = 1, goalId = 7, amount = 2_500_000, date = LocalDate.parse("2026-12-01"), idempotencyKey = "a"),
            GoalContributionEntity(id = 2, goalId = 7, amount = 1_500_000, date = LocalDate.parse("2026-12-05"), idempotencyKey = "b"),
            GoalContributionEntity(id = 3, goalId = 8, amount = 9_000_000, date = LocalDate.parse("2026-12-05"), idempotencyKey = "c")
        )
        val progress = FinanceCore.savingsProgress(goal, contributions)
        assertEquals(4_000_000L, progress.saved)
        assertEquals(6_000_000L, progress.remaining)
        assertEquals(40, progress.percent)
        assertEquals(0.4f, progress.fraction, 0.0001f)
        assertFalse(progress.isCompleted)
        assertEquals(0L, FinanceCore.actualBalance(0L, emptyList()))
    }

    @Test
    fun savingsProgress_completedGoalClampsDisplay() {
        val goal = SavingsGoalEntity(id = 7, name = "Laptop", targetAmount = 5_000_000)
        val contributions = listOf(
            GoalContributionEntity(id = 1, goalId = 7, amount = 6_000_000, date = LocalDate.parse("2026-12-01"), idempotencyKey = "a")
        )
        val progress = FinanceCore.savingsProgress(goal, contributions)
        assertEquals(0L, progress.remaining)
        assertEquals(100, progress.percent)
        assertEquals(1f, progress.fraction, 0.0001f)
        assertTrue(progress.isCompleted)
    }

    @Test
    fun billStatusTransitions() {
        val due = LocalDate.parse("2026-12-20")
        assertEquals(BillStatus.SCHEDULED, FinanceCore.effectiveBillStatus(BillStatus.SCHEDULED, due, LocalDate.parse("2026-12-19")))
        assertEquals(BillStatus.DUE, FinanceCore.effectiveBillStatus(BillStatus.SCHEDULED, due, due))
        assertEquals(BillStatus.OVERDUE, FinanceCore.effectiveBillStatus(BillStatus.SCHEDULED, due, LocalDate.parse("2026-12-21")))
        assertEquals(BillStatus.OVERDUE, FinanceCore.effectiveBillStatus(BillStatus.DUE, due, LocalDate.parse("2026-12-21")))
        assertEquals(BillStatus.PAID, FinanceCore.effectiveBillStatus(BillStatus.PAID, due, LocalDate.parse("2027-01-30")))
        assertEquals(BillStatus.SKIPPED, FinanceCore.effectiveBillStatus(BillStatus.SKIPPED, due, LocalDate.parse("2027-01-30")))
        assertEquals(BillStatus.CANCELLED, FinanceCore.effectiveBillStatus(BillStatus.CANCELLED, due, LocalDate.parse("2027-01-30")))
    }

    @Test
    fun clampDueDate_handlesLeapYearsAndShortMonths() {
        assertEquals(LocalDate.parse("2028-02-29"), FinanceCore.clampDueDate(2028, 2, 31))
        assertEquals(LocalDate.parse("2026-02-28"), FinanceCore.clampDueDate(2026, 2, 31))
        assertEquals(LocalDate.parse("2026-04-30"), FinanceCore.clampDueDate(2026, 4, 31))
        assertEquals(LocalDate.parse("2026-12-31"), FinanceCore.clampDueDate(2026, 12, 31))
    }

    @Test
    fun occurrencePlan_monthlyIsStableAndIdempotent() {
        val bill = BillEntity(
            id = 3,
            name = "Listrik",
            amount = 350_000,
            recurrence = BillRecurrence.MONTHLY,
            dueDayOfMonth = 31,
            startDate = LocalDate.parse("2026-01-15"),
            idempotencyKey = "bill-3"
        )
        val plans = FinanceCore.occurrencePlan(
            bill,
            from = LocalDate.parse("2026-01-01"),
            through = LocalDate.parse("2026-04-30")
        )
        assertEquals(
            listOf(
                BillOccurrencePlan("M:2026-01", LocalDate.parse("2026-01-31"), 350_000),
                BillOccurrencePlan("M:2026-02", LocalDate.parse("2026-02-28"), 350_000),
                BillOccurrencePlan("M:2026-03", LocalDate.parse("2026-03-31"), 350_000),
                BillOccurrencePlan("M:2026-04", LocalDate.parse("2026-04-30"), 350_000)
            ),
            plans
        )
        val again = FinanceCore.occurrencePlan(bill, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-04-30"))
        assertEquals(plans.map { it.periodKey }.toSet().size, again.size)
    }

    @Test
    fun occurrencePlan_respectsStartAndEndDate() {
        val bill = BillEntity(
            id = 4,
            name = "Langganan",
            amount = 50_000,
            recurrence = BillRecurrence.MONTHLY,
            dueDayOfMonth = 10,
            startDate = LocalDate.parse("2026-03-20"),
            endDate = LocalDate.parse("2026-05-31"),
            idempotencyKey = "bill-4"
        )
        val plans = FinanceCore.occurrencePlan(bill, LocalDate.parse("2026-03-01"), LocalDate.parse("2026-08-31"))
        assertEquals(listOf("M:2026-04", "M:2026-05"), plans.map { it.periodKey })
    }

    @Test
    fun occurrencePlan_inactiveBillProducesNothing() {
        val bill = BillEntity(
            id = 5,
            name = "Berhenti",
            amount = 50_000,
            recurrence = BillRecurrence.MONTHLY,
            dueDayOfMonth = 10,
            startDate = LocalDate.parse("2026-01-10"),
            isActive = false,
            idempotencyKey = "bill-5"
        )
        assertTrue(FinanceCore.occurrencePlan(bill, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")).isEmpty())
    }

    @Test
    fun occurrencePlan_yearlyWeeklyAndOnce() {
        val yearly = BillEntity(
            id = 6, name = "Asuransi", amount = 1_200_000, recurrence = BillRecurrence.YEARLY,
            dueDayOfMonth = 31, startDate = LocalDate.parse("2024-02-29"), idempotencyKey = "bill-6"
        )
        val yearlyPlans = FinanceCore.occurrencePlan(yearly, LocalDate.parse("2024-01-01"), LocalDate.parse("2026-12-31"))
        assertEquals(
            listOf(LocalDate.parse("2024-02-29"), LocalDate.parse("2025-02-28"), LocalDate.parse("2026-02-28")),
            yearlyPlans.map { it.dueDate }
        )

        val weekly = BillEntity(
            id = 7, name = "Harian", amount = 20_000, recurrence = BillRecurrence.WEEKLY,
            startDate = LocalDate.parse("2026-12-01"), idempotencyKey = "bill-7"
        )
        val weeklyPlans = FinanceCore.occurrencePlan(weekly, LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-22"))
        assertEquals(
            listOf("2026-12-01", "2026-12-08", "2026-12-15", "2026-12-22"),
            weeklyPlans.map { it.dueDate.toString() }
        )

        val once = BillEntity(
            id = 8, name = "Servis", amount = 300_000, recurrence = BillRecurrence.ONCE,
            startDate = LocalDate.parse("2026-12-15"), idempotencyKey = "bill-8"
        )
        val oncePlans = FinanceCore.occurrencePlan(once, LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"))
        assertEquals(listOf(BillOccurrencePlan("O:2026-12-15", LocalDate.parse("2026-12-15"), 300_000)), oncePlans)
    }

    @Test
    fun projectedBalance_subtractsOnlyUnpaidObligationsInPeriod() {
        val unpaidDue = BillOccurrenceEntity(id = 1, billId = 1, periodKey = "M:2026-12", dueDate = LocalDate.parse("2026-12-20"), amount = 300_000, status = BillStatus.DUE)
        val unpaidScheduled = BillOccurrenceEntity(id = 2, billId = 2, periodKey = "M:2026-12", dueDate = LocalDate.parse("2026-12-28"), amount = 200_000, status = BillStatus.SCHEDULED)
        val paid = BillOccurrenceEntity(id = 3, billId = 3, periodKey = "M:2026-12", dueDate = LocalDate.parse("2026-12-10"), amount = 500_000, status = BillStatus.PAID)
        val skipped = BillOccurrenceEntity(id = 4, billId = 4, periodKey = "M:2026-12", dueDate = LocalDate.parse("2026-12-12"), amount = 400_000, status = BillStatus.SKIPPED)
        val projected = FinanceCore.projectedBalance(1_000_000, listOf(unpaidDue, unpaidScheduled, paid, skipped))
        assertEquals(500_000L, projected)
        val eligible = FinanceCore.eligibleUnpaidWithin(
            listOf(unpaidDue, unpaidScheduled, paid, skipped),
            LocalDate.parse("2026-12-19"),
            LocalDate.parse("2026-12-31")
        )
        assertEquals(listOf(1L, 2L), eligible.map { it.id })
    }

    @Test
    fun amountValidation_rejectsInvalidValues() {
        assertEquals(AmountValidation.VALID, MoneyRules.validateAmount(1))
        assertEquals(AmountValidation.ZERO, MoneyRules.validateAmount(0))
        assertEquals(AmountValidation.NEGATIVE, MoneyRules.validateAmount(-5))
        assertEquals(AmountValidation.TOO_LARGE, MoneyRules.validateAmount(MoneyRules.MAX_AMOUNT + 1))
        assertEquals(AmountValidation.VALID, MoneyRules.validateAmount(MoneyRules.MAX_AMOUNT))
    }

    @Test
    fun overflowProtection_saturatesInsteadOfWrapping() {
        val hugeIncome = listOf(
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 1),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 2),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 3),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 4),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 5),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 6),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 7),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 8),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 9),
            tx(TransactionType.INCOME, MoneyRules.MAX_AMOUNT, "2026-12-01", categoryId = 100, id = 10)
        )
        assertEquals(Long.MAX_VALUE, FinanceCore.actualBalance(Long.MAX_VALUE - 10, hugeIncome))
    }

    @Test
    fun financialDateValidation() {
        val today = LocalDate.parse("2026-12-19")
        assertTrue(MoneyRules.isValidFinancialDate(LocalDate.parse("2026-12-19"), today))
        assertFalse(MoneyRules.isValidFinancialDate(LocalDate.parse("1999-12-31"), today))
        assertFalse(MoneyRules.isValidFinancialDate(today.plusYears(11), today))
    }
}
