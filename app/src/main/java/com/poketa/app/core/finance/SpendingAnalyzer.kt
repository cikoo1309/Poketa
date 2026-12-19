package com.poketa.app.core.finance

import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

data class AnomalyResult(
    val categoryId: Long,
    val currentMonthSpending: Long,
    val baselineAverage: Long,
    val monthsWithData: Int,
    val lookbackMonths: Int,
    val ratio: Float,
    val difference: Long,
    val provisional: Boolean
)

object SpendingAnalyzer {
    const val DEFAULT_LOOKBACK_MONTHS = 6
    const val MIN_MONTHS_WITH_DATA = 3
    const val THRESHOLD_RATIO = 1.5
    const val MIN_DELTA = 100_000L
    const val MIN_CURRENT_SPEND = 100_000L

    fun detectAnomaly(
        transactions: List<TransactionEntity>,
        categoryId: Long,
        currentMonth: YearMonth,
        lookbackMonths: Int = DEFAULT_LOOKBACK_MONTHS,
        minMonthsWithData: Int = MIN_MONTHS_WITH_DATA,
        thresholdRatio: Double = THRESHOLD_RATIO,
        minDelta: Long = MIN_DELTA
    ): AnomalyResult? {
        val currentFrom = currentMonth.atDay(1)
        val currentTo = currentMonth.atEndOfMonth()
        val current = FinanceCore.netSpendingForCategory(transactions, categoryId, currentFrom, currentTo)
        if (current < MIN_CURRENT_SPEND) return null
        val monthTotals = ArrayList<Long>()
        for (offset in 1..lookbackMonths) {
            val ym = currentMonth.minusMonths(offset.toLong())
            val spend = FinanceCore.netSpendingForCategory(
                transactions,
                categoryId,
                ym.atDay(1),
                ym.atEndOfMonth()
            )
            if (spend > 0L) monthTotals.add(spend)
        }
        if (monthTotals.size < minMonthsWithData) return null
        val total = MoneyRules.sumCapped(monthTotals)
        val average = total / monthTotals.size
        if (average <= 0L) return null
        val ratioValue = BigDecimal.valueOf(current)
            .divide(BigDecimal.valueOf(average), 4, RoundingMode.HALF_UP)
        val exceedsRatio = ratioValue >= BigDecimal.valueOf(thresholdRatio)
        val difference = current - average
        if (!exceedsRatio || difference < minDelta) return null
        return AnomalyResult(
            categoryId = categoryId,
            currentMonthSpending = current,
            baselineAverage = average,
            monthsWithData = monthTotals.size,
            lookbackMonths = lookbackMonths,
            ratio = ratioValue.toFloat(),
            difference = difference,
            provisional = monthTotals.size < lookbackMonths
        )
    }

    fun spentInRange(
        transactions: List<TransactionEntity>,
        categoryId: Long?,
        from: LocalDate,
        to: LocalDate
    ): Long = FinanceCore.netSpendingForCategory(transactions, categoryId, from, to)

    fun expenseTransactions(
        transactions: List<TransactionEntity>,
        from: LocalDate,
        to: LocalDate
    ): List<TransactionEntity> = transactions.filter {
        it.type == TransactionType.EXPENSE && !it.date.isBefore(from) && !it.date.isAfter(to)
    }
}
