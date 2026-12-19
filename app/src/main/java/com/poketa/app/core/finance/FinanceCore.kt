package com.poketa.app.core.finance

import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.BudgetState
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class AmountValidation { VALID, ZERO, NEGATIVE, TOO_LARGE }

object MoneyRules {
    const val MAX_AMOUNT: Long = 999_999_999_999L
    const val CURRENCY: String = "IDR"
    const val MIN_VALID_YEAR: Int = 2000
    const val MAX_FUTURE_YEARS: Long = 10L

    fun validateAmount(amount: Long): AmountValidation = when {
        amount < 0L -> AmountValidation.NEGATIVE
        amount == 0L -> AmountValidation.ZERO
        amount > MAX_AMOUNT -> AmountValidation.TOO_LARGE
        else -> AmountValidation.VALID
    }

    fun addCapped(a: Long, b: Long): Long = try {
        Math.addExact(a, b)
    } catch (_: ArithmeticException) {
        if (b >= 0L) Long.MAX_VALUE else Long.MIN_VALUE
    }

    fun sumCapped(values: Iterable<Long>): Long = values.fold(0L) { acc, v -> addCapped(acc, v) }

    fun subtractCapped(a: Long, b: Long): Long = try {
        Math.subtractExact(a, b)
    } catch (_: ArithmeticException) {
        if (b >= 0L) Long.MIN_VALUE else Long.MAX_VALUE
    }

    fun isValidFinancialDate(date: LocalDate, today: LocalDate): Boolean {
        if (date.year < MIN_VALID_YEAR) return false
        val latest = today.plusYears(MAX_FUTURE_YEARS)
        return !date.isAfter(latest)
    }
}

data class CategorySpend(
    val categoryId: Long?,
    val total: Long,
    val transactionCount: Int,
    val sharePercent: Float
)

data class MonthlySummary(
    val yearMonth: YearMonth,
    val income: Long,
    val expenses: Long,
    val refunds: Long,
    val netExpenses: Long,
    val netCashFlow: Long,
    val savingsRatePercent: Int?,
    val transactionCount: Int
)

data class BudgetProgress(
    val budget: BudgetEntity,
    val used: Long,
    val remaining: Long,
    val exceededBy: Long,
    val utilizationPercent: Float,
    val state: BudgetState
)

data class SavingsProgress(
    val goal: SavingsGoalEntity,
    val saved: Long,
    val remaining: Long,
    val percent: Int,
    val fraction: Float,
    val contributionCount: Int,
    val isCompleted: Boolean
)

data class BillOccurrencePlan(
    val periodKey: String,
    val dueDate: LocalDate,
    val amount: Long
)

object FinanceCore {

    fun isInMonth(date: LocalDate, yearMonth: YearMonth): Boolean =
        date.year == yearMonth.year && date.monthValue == yearMonth.monthValue

    fun actualBalance(openingBalance: Long, transactions: List<TransactionEntity>): Long {
        var balance = openingBalance
        for (tx in transactions) {
            balance = when (tx.type) {
                TransactionType.INCOME, TransactionType.REFUND -> MoneyRules.addCapped(balance, tx.amount)
                TransactionType.EXPENSE -> MoneyRules.subtractCapped(balance, tx.amount)
            }
        }
        return balance
    }

    fun projectedBalance(actualBalance: Long, unpaidObligations: List<BillOccurrenceEntity>): Long {
        var projected = actualBalance
        for (occurrence in unpaidObligations) {
            if (occurrence.status !in UNPAID_BILL_STATUSES) continue
            projected = MoneyRules.subtractCapped(projected, occurrence.amount)
        }
        return projected
    }

    fun monthlySummary(transactions: List<TransactionEntity>, yearMonth: YearMonth): MonthlySummary {
        var income = 0L
        var expenses = 0L
        var refunds = 0L
        var count = 0
        for (tx in transactions) {
            if (!isInMonth(tx.date, yearMonth)) continue
            count++
            when (tx.type) {
                TransactionType.INCOME -> income = MoneyRules.addCapped(income, tx.amount)
                TransactionType.EXPENSE -> expenses = MoneyRules.addCapped(expenses, tx.amount)
                TransactionType.REFUND -> refunds = MoneyRules.addCapped(refunds, tx.amount)
            }
        }
        val netExpenses = MoneyRules.subtractCapped(expenses, refunds)
        val netCashFlow = MoneyRules.subtractCapped(income, netExpenses)
        val savingsRate = if (income > 0L) {
            BigDecimal.valueOf(netCashFlow)
                .multiply(BigDecimal(100))
                .divide(BigDecimal.valueOf(income), 0, RoundingMode.HALF_UP)
                .toInt()
        } else {
            null
        }
        return MonthlySummary(
            yearMonth = yearMonth,
            income = income,
            expenses = expenses,
            refunds = refunds,
            netExpenses = netExpenses,
            netCashFlow = netCashFlow,
            savingsRatePercent = savingsRate,
            transactionCount = count
        )
    }

    fun netSpendingForCategory(
        transactions: List<TransactionEntity>,
        categoryId: Long?,
        from: LocalDate,
        toInclusive: LocalDate
    ): Long {
        var expenses = 0L
        var refunds = 0L
        for (tx in transactions) {
            if (tx.categoryId != categoryId) continue
            if (tx.date.isBefore(from) || tx.date.isAfter(toInclusive)) continue
            when (tx.type) {
                TransactionType.EXPENSE -> expenses = MoneyRules.addCapped(expenses, tx.amount)
                TransactionType.REFUND -> refunds = MoneyRules.addCapped(refunds, tx.amount)
                TransactionType.INCOME -> Unit
            }
        }
        return MoneyRules.subtractCapped(expenses, refunds).coerceAtLeast(0L)
    }

    fun categorySpending(
        transactions: List<TransactionEntity>,
        from: LocalDate,
        toInclusive: LocalDate
    ): List<CategorySpend> {
        val expenseByCategory = HashMap<Long?, Long>()
        val refundByCategory = HashMap<Long?, Long>()
        val countByCategory = HashMap<Long?, Int>()
        for (tx in transactions) {
            if (tx.date.isBefore(from) || tx.date.isAfter(toInclusive)) continue
            when (tx.type) {
                TransactionType.EXPENSE -> {
                    expenseByCategory[tx.categoryId] =
                        MoneyRules.addCapped(expenseByCategory[tx.categoryId] ?: 0L, tx.amount)
                    countByCategory[tx.categoryId] = (countByCategory[tx.categoryId] ?: 0) + 1
                }
                TransactionType.REFUND -> {
                    refundByCategory[tx.categoryId] =
                        MoneyRules.addCapped(refundByCategory[tx.categoryId] ?: 0L, tx.amount)
                }
                TransactionType.INCOME -> Unit
            }
        }
        val netByCategory = HashMap<Long?, Long>()
        for (key in expenseByCategory.keys) {
            val net = MoneyRules.subtractCapped(
                expenseByCategory[key] ?: 0L,
                refundByCategory[key] ?: 0L
            )
            if (net > 0L) netByCategory[key] = net
        }
        val total = MoneyRules.sumCapped(netByCategory.values)
        return netByCategory.map { (categoryId, net) ->
            CategorySpend(
                categoryId = categoryId,
                total = net,
                transactionCount = countByCategory[categoryId] ?: 0,
                sharePercent = percentOf(net, total)
            )
        }.sortedWith(compareByDescending<CategorySpend> { it.total }.thenBy { it.categoryId ?: Long.MAX_VALUE })
    }

    fun budgetProgress(budget: BudgetEntity, transactions: List<TransactionEntity>): BudgetProgress {
        val yearMonth = YearMonth.of(budget.periodYear, budget.periodMonth)
        val from = yearMonth.atDay(1)
        val to = yearMonth.atEndOfMonth()
        val used = netSpendingForCategory(transactions, budget.categoryId, from, to)
        val limit = budget.limitAmount
        val state = when {
            limit <= 0L -> if (used > 0L) BudgetState.EXCEEDED else BudgetState.SAFE
            used > limit -> BudgetState.EXCEEDED
            meetsThreshold(used, limit, 80) -> BudgetState.WARNING
            else -> BudgetState.SAFE
        }
        val remaining = MoneyRules.subtractCapped(limit, used)
        val exceededBy = if (used > limit) MoneyRules.subtractCapped(used, limit) else 0L
        val utilization = when {
            limit <= 0L -> if (used > 0L) 100f else 0f
            else -> BigDecimal.valueOf(used)
                .multiply(BigDecimal(100))
                .divide(BigDecimal.valueOf(limit), 1, RoundingMode.HALF_UP)
                .toFloat()
        }
        return BudgetProgress(
            budget = budget,
            used = used,
            remaining = remaining,
            exceededBy = exceededBy,
            utilizationPercent = utilization,
            state = state
        )
    }

    fun meetsThreshold(used: Long, limit: Long, thresholdPercent: Int): Boolean {
        if (limit <= 0L) return used > 0L
        return BigDecimal.valueOf(used).multiply(BigDecimal(100)) >=
            BigDecimal.valueOf(limit).multiply(BigDecimal(thresholdPercent))
    }

    fun savingsProgress(
        goal: SavingsGoalEntity,
        contributions: List<GoalContributionEntity>
    ): SavingsProgress {
        val saved = MoneyRules.sumCapped(contributions.filter { it.goalId == goal.id }.map { it.amount })
        val remaining = (MoneyRules.subtractCapped(goal.targetAmount, saved)).coerceAtLeast(0L)
        val fraction = if (goal.targetAmount > 0L) {
            (BigDecimal.valueOf(saved)
                .divide(BigDecimal.valueOf(goal.targetAmount), 6, RoundingMode.DOWN)
                .toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        val percent = if (goal.targetAmount > 0L) {
            BigDecimal.valueOf(saved)
                .multiply(BigDecimal(100))
                .divide(BigDecimal.valueOf(goal.targetAmount), 0, RoundingMode.FLOOR)
                .toInt()
                .coerceIn(0, 100)
        } else {
            if (saved > 0L) 100 else 0
        }
        return SavingsProgress(
            goal = goal,
            saved = saved,
            remaining = remaining,
            percent = percent,
            fraction = fraction,
            contributionCount = contributions.count { it.goalId == goal.id },
            isCompleted = saved >= goal.targetAmount && goal.targetAmount > 0L
        )
    }

    fun effectiveBillStatus(stored: BillStatus, dueDate: LocalDate, today: LocalDate): BillStatus =
        when (stored) {
            BillStatus.SCHEDULED, BillStatus.DUE -> when {
                today.isAfter(dueDate) -> BillStatus.OVERDUE
                today == dueDate -> BillStatus.DUE
                else -> BillStatus.SCHEDULED
            }
            else -> stored
        }

    fun clampDueDate(year: Int, month: Int, dueDay: Int): LocalDate {
        val length = YearMonth.of(year, month).lengthOfMonth()
        val day = dueDay.coerceIn(1, length)
        return LocalDate.of(year, month, day)
    }

    fun occurrencePlan(bill: BillEntity, from: LocalDate, through: LocalDate): List<BillOccurrencePlan> {
        if (!bill.isActive) return emptyList()
        if (through.isBefore(from)) return emptyList()
        val end = bill.endDate
        val plans = ArrayList<BillOccurrencePlan>()
        fun add(key: String, dueDate: LocalDate) {
            if (dueDate.isBefore(bill.startDate)) return
            if (end != null && dueDate.isAfter(end)) return
            if (dueDate.isBefore(from) || dueDate.isAfter(through)) return
            plans.add(BillOccurrencePlan(key, dueDate, bill.amount))
        }
        when (bill.recurrence) {
            BillRecurrence.ONCE -> add("O:${bill.startDate}", bill.startDate)
            BillRecurrence.WEEKLY -> {
                val start = bill.startDate
                val daysBetween = ChronoUnit.DAYS.between(start, from)
                var step = if (daysBetween > 0) (daysBetween + 6) / 7 else 0L
                var count = 0
                while (count < 600) {
                    val due = start.plusWeeks(step)
                    if (due.isAfter(through)) break
                    add("W:$due", due)
                    step++
                    count++
                }
            }
            BillRecurrence.MONTHLY -> {
                val first = YearMonth.from(maxOf(from, bill.startDate.minusMonths(1)))
                var ym = first
                val last = YearMonth.from(through)
                var guard = 0
                while (!ym.isAfter(last) && guard < 600) {
                    val due = clampDueDate(ym.year, ym.monthValue, bill.dueDayOfMonth)
                    add("M:${ym.year}-${ym.monthValue.toString().padStart(2, '0')}", due)
                    ym = ym.plusMonths(1)
                    guard++
                }
            }
            BillRecurrence.YEARLY -> {
                val firstYear = maxOf(from.year, bill.startDate.year)
                for (year in firstYear..through.year) {
                    if (year - firstYear > 200) break
                    val due = clampDueDate(year, bill.startDate.monthValue, bill.dueDayOfMonth)
                    add("Y:$year", due)
                }
            }
        }
        return plans
    }

    fun eligibleUnpaidWithin(
        occurrences: List<BillOccurrenceEntity>,
        from: LocalDate,
        throughInclusive: LocalDate
    ): List<BillOccurrenceEntity> = occurrences.filter {
        it.status in UNPAID_BILL_STATUSES && !it.dueDate.isAfter(throughInclusive) && !it.dueDate.isBefore(from)
    }

    private fun percentOf(part: Long, total: Long): Float {
        if (total <= 0L) return 0f
        return BigDecimal.valueOf(part)
            .multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP)
            .toFloat()
    }

    val UNPAID_BILL_STATUSES: Set<BillStatus> = setOf(
        BillStatus.SCHEDULED,
        BillStatus.DUE,
        BillStatus.OVERDUE
    )
}
