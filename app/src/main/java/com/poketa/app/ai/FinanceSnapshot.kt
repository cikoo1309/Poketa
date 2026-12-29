package com.poketa.app.ai

import com.poketa.app.core.finance.BudgetProgress
import com.poketa.app.core.finance.CategorySpend
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.finance.MonthlySummary
import com.poketa.app.core.finance.SavingsProgress
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.Money
import com.poketa.app.data.local.PoketaDatabase
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private fun inlinePromptText(text: String): String = PromptBuilder.sanitizeInline(text)

data class UpcomingBillItem(
    val occurrence: BillOccurrenceEntity,
    val billName: String,
    val effectiveStatus: BillStatus,
    val daysUntil: Long
)

data class GoalBrief(
    val goal: SavingsGoalEntity,
    val progress: SavingsProgress
)

data class FinanceSnapshot(
    val today: LocalDate,
    val accountName: String,
    val openingBalance: Long,
    val actualBalance: Long,
    val projectedBalance: Long,
    val month: MonthlySummary,
    val categorySpending: List<CategorySpend>,
    val categoryNames: Map<Long, String>,
    val budgets: List<Pair<BudgetProgress, String>>,
    val goals: List<GoalBrief>,
    val upcomingBills: List<UpcomingBillItem>,
    val bills: List<BillEntity>,
    val insights: List<InsightEntity>,
    val transactionCount: Int
) {
    fun categoryName(id: Long?): String = id?.let { categoryNames[it] } ?: "Tanpa Kategori"

    fun allowedAmounts(): Set<Long> {
        val base = ArrayList<Long>()
        base += openingBalance
        base += actualBalance
        base += projectedBalance
        base += month.income
        base += month.expenses
        base += month.refunds
        base += month.netExpenses
        base += month.netCashFlow
        categorySpending.forEach { base += it.total }
        budgets.forEach { (p, _) ->
            base += p.used
            base += p.budget.limitAmount
            base += p.remaining
            base += p.exceededBy
        }
        goals.forEach {
            base += it.progress.saved
            base += it.goal.targetAmount
            base += it.progress.remaining
        }
        upcomingBills.forEach { base += it.occurrence.amount }
        val positive = base.filter { it > 0L }.distinct().take(24)
        val result = HashSet<Long>()
        base.forEach { result += abs(it) }
        for (i in positive.indices) {
            for (j in i until positive.size) {
                result += positive[i] + positive[j]
                result += abs(positive[i] - positive[j])
            }
        }
        return result
    }

    fun toPromptText(compact: Boolean = false, shortContext: Boolean = false): String = buildString {
        val listLimit = when {
            shortContext -> SHORT_CONTEXT_LIST_LIMIT
            compact -> COMPACT_LIST_LIMIT
            else -> Int.MAX_VALUE
        }
        val insightLimit = when {
            shortContext -> SHORT_CONTEXT_INSIGHT_LIMIT
            compact -> COMPACT_INSIGHT_LIMIT
            else -> 6
        }
        val categoryLimit = listLimit
        val budgetLimit = listLimit
        val goalLimit = listLimit
        val billLimit = listLimit
        appendLine("Tanggal hari ini: ${DateFormats.formatDate(today)}")
        appendLine("Akun: ${inlinePromptText(accountName)} (saldo awal ${Money.format(openingBalance)})")
        appendLine("Saldo aktual: ${Money.format(actualBalance)}")
        appendLine("Saldo proyeksi setelah tagihan belum lunas: ${Money.format(projectedBalance)}")
        appendLine(
            "Ringkasan ${DateFormats.formatMonthYear(month.yearMonth)}: pemasukan ${Money.format(month.income)}, " +
                "pengeluaran kotor ${Money.format(month.expenses)}, pengembalian dana ${Money.format(month.refunds)}, " +
                "pengeluaran bersih ${Money.format(month.netExpenses)}, arus kas bersih ${Money.format(month.netCashFlow)}, " +
                "rasio tabungan ${month.savingsRatePercent?.let { "$it%" } ?: "tidak tersedia (belum ada pemasukan)"}, " +
                "${month.transactionCount} transaksi"
        )
        if (categorySpending.isEmpty()) {
            appendLine("Pengeluaran per kategori bulan ini: belum ada transaksi pengeluaran tercatat")
        } else {
            appendLine("Pengeluaran bersih per kategori bulan ini:")
            val shownCategories = categorySpending.take(categoryLimit)
            shownCategories.forEach { spend ->
                appendLine("- ${inlinePromptText(categoryName(spend.categoryId))}: ${Money.format(spend.total)} (${spend.transactionCount} transaksi, ${spend.sharePercent}%)")
            }
            if (categorySpending.size > shownCategories.size) {
                appendLine("- ... dan ${categorySpending.size - shownCategories.size} kategori lain tidak ditampilkan karena batas panjang konteks.")
            }
        }
        if (budgets.isEmpty()) {
            appendLine("Anggaran bulan ini: belum ada anggaran yang ditetapkan")
        } else {
            appendLine("Anggaran bulan ini:")
            val shownBudgets = budgets.take(budgetLimit)
            shownBudgets.forEach { (p, name) ->
                appendLine("- ${inlinePromptText(name)}: terpakai ${Money.format(p.used)} dari batas ${Money.format(p.budget.limitAmount)}, sisa ${Money.format(p.remaining)}, status ${p.state}, utilization ${p.utilizationPercent}%")
            }
            if (budgets.size > shownBudgets.size) {
                appendLine("- ... dan ${budgets.size - shownBudgets.size} anggaran lain tidak ditampilkan karena batas panjang konteks.")
            }
        }
        if (goals.isEmpty()) {
            appendLine("Target tabungan: belum ada")
        } else {
            appendLine("Target tabungan:")
            val shownGoals = goals.take(goalLimit)
            shownGoals.forEach { brief ->
                appendLine("- ${inlinePromptText(brief.goal.name)}: terkumpul ${Money.format(brief.progress.saved)} dari ${Money.format(brief.goal.targetAmount)} (${brief.progress.percent}%), status ${brief.goal.status}, sisa ${Money.format(brief.progress.remaining)}")
            }
            if (goals.size > shownGoals.size) {
                appendLine("- ... dan ${goals.size - shownGoals.size} target lain tidak ditampilkan karena batas panjang konteks.")
            }
        }
        if (upcomingBills.isEmpty()) {
            appendLine("Tagihan belum lunas/jatuh tempo: tidak ada")
        } else {
            appendLine("Tagihan belum lunas (termasuk yang terlambat):")
            val shownBills = upcomingBills.take(billLimit)
            shownBills.forEach { item ->
                val timing = when {
                    item.daysUntil < 0 -> "terlambat ${-item.daysUntil} hari"
                    item.daysUntil == 0L -> "jatuh tempo hari ini"
                    else -> "jatuh tempo dalam ${item.daysUntil} hari"
                }
                appendLine("- ${inlinePromptText(item.billName)}: ${Money.format(item.occurrence.amount)}, ${DateFormats.formatDate(item.occurrence.dueDate)}, $timing, status ${item.effectiveStatus}")
            }
            if (upcomingBills.size > shownBills.size) {
                appendLine("- ... dan ${upcomingBills.size - shownBills.size} tagihan lain tidak ditampilkan karena batas panjang konteks.")
            }
        }
        if (insights.isEmpty()) {
            appendLine("Wawasan aktif: tidak ada")
        } else {
            appendLine("Wawasan aktif:")
            val shownInsights = insights.take(insightLimit)
            shownInsights.forEach { appendLine("- [${it.priority}] ${inlinePromptText(it.title)}: ${inlinePromptText(it.body)}") }
            if (insights.size > shownInsights.size) {
                appendLine("- ... dan ${insights.size - shownInsights.size} wawasan lain tidak ditampilkan karena batas panjang konteks.")
            }
        }
        appendLine("Total transaksi tercatat: $transactionCount")
    }

    companion object {
        private const val COMPACT_LIST_LIMIT = 6
        private const val COMPACT_INSIGHT_LIMIT = 3
        private const val SHORT_CONTEXT_LIST_LIMIT = 3
        private const val SHORT_CONTEXT_INSIGHT_LIMIT = 2
    }
}

object FinanceSnapshotBuilder {
    suspend fun build(db: PoketaDatabase, today: LocalDate = LocalDate.now(DateFormats.DEFAULT_ZONE)): FinanceSnapshot {
        val account = db.accountDao().get()
        val categories = db.categoryDao().getAll()
        val transactions = db.transactionDao().getAll()
        val budgets = db.budgetDao().getAll()
        val goals = db.savingsDao().getGoals()
        val contributions = db.savingsDao().getAllContributions()
        val bills = db.billDao().getBills()
        val occurrences = db.billDao().getAllOccurrences()
        val insights = db.insightDao().getActive()
        val categoryNames = categories.associate { it.id to it.name }
        val month = YearMonth.from(today)
        val opening = account?.openingBalance ?: 0L
        val actual = FinanceCore.actualBalance(opening, transactions)
        val unpaid = FinanceCore.eligibleUnpaidWithin(occurrences, today.minusYears(1), today.plusDays(30))
            .filter { occ ->
                val bill = bills.firstOrNull { it.id == occ.billId }
                bill?.isActive == true
            }
        val projected = FinanceCore.projectedBalance(actual, unpaid)
        val billsById = bills.associateBy { it.id }
        val upcoming = unpaid.map { occ ->
            val bill = billsById[occ.billId]
            UpcomingBillItem(
                occurrence = occ,
                billName = bill?.name ?: "Tagihan",
                effectiveStatus = FinanceCore.effectiveBillStatus(occ.status, occ.dueDate, today),
                daysUntil = ChronoUnit.DAYS.between(today, occ.dueDate)
            )
        }.sortedBy { it.occurrence.dueDate }
        val monthBudgets = budgets.filter { it.periodYear == month.year && it.periodMonth == month.monthValue }
            .map { FinanceCore.budgetProgress(it, transactions) to (categoryNames[it.categoryId] ?: "Tanpa Kategori") }
        val goalBriefs = goals.filter { it.status != GoalStatus.ARCHIVED }
            .map { GoalBrief(it, FinanceCore.savingsProgress(it, contributions)) }
        return FinanceSnapshot(
            today = today,
            accountName = account?.name ?: "Dompet Utama",
            openingBalance = opening,
            actualBalance = actual,
            projectedBalance = projected,
            month = FinanceCore.monthlySummary(transactions, month),
            categorySpending = FinanceCore.categorySpending(transactions, month.atDay(1), month.atEndOfMonth()),
            categoryNames = categoryNames,
            budgets = monthBudgets,
            goals = goalBriefs,
            upcomingBills = upcoming,
            bills = bills,
            insights = insights,
            transactionCount = transactions.size
        )
    }
}
