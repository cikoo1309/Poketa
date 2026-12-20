package com.poketa.app.proactive.detection

import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.finance.PriorityEngine
import com.poketa.app.core.finance.PriorityInputs
import com.poketa.app.core.finance.SpendingAnalyzer
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.BudgetState
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.Money
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class InsightDraft(
    val dedupKey: String,
    val kind: InsightKind,
    val priority: InsightPriority,
    val title: String,
    val body: String,
    val evidence: List<String>,
    val analysisPeriod: String,
    val calculationResult: String,
    val dataCompleteness: String,
    val reliability: String,
    val entityType: String?,
    val entityRef: String?,
    val score: Double,
    val createdAt: Instant
)

class InsightDetector {

    fun detect(
        today: LocalDate,
        now: Instant,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        goals: List<SavingsGoalEntity>,
        contributions: List<GoalContributionEntity>,
        bills: List<BillEntity>,
        occurrences: List<BillOccurrenceEntity>
    ): List<InsightDraft> {
        val drafts = ArrayList<InsightDraft>()
        val categoryNames = categories.associate { it.id to it.name }
        val billsById = bills.associateBy { it.id }
        drafts += detectBills(today, now, billsById, occurrences)
        drafts += detectBudgets(today, now, categoryNames, transactions, budgets)
        drafts += detectSavings(now, goals, contributions)
        drafts += detectAnomalies(today, now, categories, transactions)
        drafts += detectIntegrity(now, billsById, occurrences)
        val order = mapOf(
            InsightPriority.P0 to 0,
            InsightPriority.P1 to 1,
            InsightPriority.P2 to 2,
            InsightPriority.P3 to 3
        )
        return drafts.sortedWith(
            compareBy<InsightDraft> { order[it.priority] ?: 9 }.thenByDescending { it.score }
        )
    }

    private fun detectBills(
        today: LocalDate,
        now: Instant,
        billsById: Map<Long, BillEntity>,
        occurrences: List<BillOccurrenceEntity>
    ): List<InsightDraft> {
        val result = ArrayList<InsightDraft>()
        for (occ in occurrences) {
            val bill = billsById[occ.billId] ?: continue
            if (!bill.isActive) continue
            val status = FinanceCore.effectiveBillStatus(occ.status, occ.dueDate, today)
            val days = ChronoUnit.DAYS.between(today, occ.dueDate)
            when {
                status == BillStatus.OVERDUE -> {
                    val late = -days
                    result += InsightDraft(
                        dedupKey = "bill-overdue:${occ.id}",
                        kind = InsightKind.BILL_OVERDUE,
                        priority = PriorityEngine.priorityFor(InsightKind.BILL_OVERDUE),
                        title = "Tagihan ${bill.name} terlambat $late hari",
                        body = "Tagihan ${bill.name} sebesar ${Money.format(occ.amount)} sudah melewati jatuh tempo " +
                            "${DateFormats.formatDate(occ.dueDate)}. Jika sudah dibayar, tandai lunas agar catatannya rapi.",
                        evidence = listOf(
                            "Tagihan: ${bill.name} (#${bill.id})",
                            "Jatuh tempo: ${DateFormats.formatDate(occ.dueDate)}",
                            "Status: terlambat $late hari",
                            "Nominal: ${Money.format(occ.amount)}"
                        ),
                        analysisPeriod = "Per ${DateFormats.formatDate(today)}",
                        calculationResult = "Terlambat $late hari",
                        dataCompleteness = "Tagihan dan status pembayaran berasal dari data yang kamu catat di Poketa.",
                        reliability = "Tinggi - dihitung langsung dari jadwal tagihan",
                        entityType = "bill_occurrence",
                        entityRef = occ.id.toString(),
                        score = PriorityEngine.score(PriorityInputs(75, 95, 100, 90, 50)),
                        createdAt = now
                    )
                }
                status == BillStatus.DUE || (status == BillStatus.SCHEDULED && days in 0..3) -> {
                    val dueText = when {
                        days == 0L -> "hari ini"
                        days == 1L -> "besok"
                        else -> "dalam $days hari"
                    }
                    result += InsightDraft(
                        dedupKey = "bill-due:${occ.id}",
                        kind = InsightKind.BILL_DUE,
                        priority = PriorityEngine.priorityFor(InsightKind.BILL_DUE),
                        title = "Tagihan ${bill.name} jatuh tempo $dueText",
                        body = "Siapkan ${Money.format(occ.amount)} untuk tagihan ${bill.name} yang jatuh tempo " +
                            "${DateFormats.formatDate(occ.dueDate)}.",
                        evidence = listOf(
                            "Tagihan: ${bill.name} (#${bill.id})",
                            "Jatuh tempo: ${DateFormats.formatDate(occ.dueDate)}",
                            "Nominal: ${Money.format(occ.amount)}"
                        ),
                        analysisPeriod = "Per ${DateFormats.formatDate(today)}",
                        calculationResult = "Jatuh tempo $dueText",
                        dataCompleteness = "Tagihan dan status pembayaran berasal dari data yang kamu catat di Poketa.",
                        reliability = "Tinggi - dihitung langsung dari jadwal tagihan",
                        entityType = "bill_occurrence",
                        entityRef = occ.id.toString(),
                        score = PriorityEngine.score(PriorityInputs(70, if (days <= 1L) 90 else 65, 100, 90, 50)),
                        createdAt = now
                    )
                }
            }
        }
        return result
    }

    private fun detectBudgets(
        today: LocalDate,
        now: Instant,
        categoryNames: Map<Long, String>,
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>
    ): List<InsightDraft> {
        val result = ArrayList<InsightDraft>()
        val current = YearMonth.from(today)
        val periodText = DateFormats.formatMonthYear(current)
        for (budget in budgets) {
            if (budget.periodYear != current.year || budget.periodMonth != current.monthValue) continue
            val progress = FinanceCore.budgetProgress(budget, transactions)
            val name = categoryNames[budget.categoryId] ?: "Tanpa Kategori"
            val evidence = listOf(
                "Anggaran #${budget.id} untuk kategori $name",
                "Terpakai: ${Money.format(progress.used)}",
                "Batas anggaran: ${Money.format(budget.limitAmount)}",
                "Transaksi pengeluaran & pengembalian dana pada $periodText"
            )
            when (progress.state) {
                BudgetState.EXCEEDED -> result += InsightDraft(
                    dedupKey = "budget-exceeded:${budget.id}:${current.year}-${current.monthValue}",
                    kind = InsightKind.BUDGET_EXCEEDED,
                    priority = PriorityEngine.priorityFor(InsightKind.BUDGET_EXCEEDED),
                    title = "Anggaran $name terlampaui",
                    body = "Pengeluaran $name bulan ini ${Money.format(progress.used)}, melebihi anggaran " +
                        "${Money.format(budget.limitAmount)} sebesar ${Money.format(progress.exceededBy)}. " +
                        "Pertimbangkan untuk menahan pengeluaran kategori ini sampai bulan depan.",
                    evidence = evidence,
                    analysisPeriod = periodText,
                    calculationResult = "Terpakai ${progress.utilizationPercent}% dari anggaran",
                    dataCompleteness = "Berdasarkan transaksi yang tercatat pada kategori $name di $periodText. Transaksi yang belum dicatat tidak ikut terhitung.",
                    reliability = "Tinggi - dihitung dari transaksi tercatat",
                    entityType = "budget",
                    entityRef = budget.id.toString(),
                    score = PriorityEngine.score(PriorityInputs(80, 80, 95, 85, 50)),
                    createdAt = now
                )
                BudgetState.WARNING -> result += InsightDraft(
                    dedupKey = "budget-warning:${budget.id}:${current.year}-${current.monthValue}",
                    kind = InsightKind.BUDGET_WARNING,
                    priority = PriorityEngine.priorityFor(InsightKind.BUDGET_WARNING),
                    title = "Anggaran $name hampir habis",
                    body = "Anggaran $name bulan ini sudah terpakai ${progress.utilizationPercent}%. " +
                        "Sisa anggaran ${Money.format(progress.remaining.coerceAtLeast(0L))}.",
                    evidence = evidence,
                    analysisPeriod = periodText,
                    calculationResult = "Terpakai ${progress.utilizationPercent}% dari anggaran",
                    dataCompleteness = "Berdasarkan transaksi yang tercatat pada kategori $name di $periodText.",
                    reliability = "Tinggi - dihitung dari transaksi tercatat",
                    entityType = "budget",
                    entityRef = budget.id.toString(),
                    score = PriorityEngine.score(PriorityInputs(60, 60, 95, 80, 45)),
                    createdAt = now
                )
                BudgetState.SAFE -> Unit
            }
        }
        return result
    }

    private fun detectSavings(
        now: Instant,
        goals: List<SavingsGoalEntity>,
        contributions: List<GoalContributionEntity>
    ): List<InsightDraft> {
        val result = ArrayList<InsightDraft>()
        for (goal in goals) {
            if (goal.status == GoalStatus.ARCHIVED) continue
            val progress = FinanceCore.savingsProgress(goal, contributions)
            if (progress.saved <= 0L) continue
            val evidence = listOf(
                "Target ${goal.name} (#${goal.id})",
                "Terkumpul: ${Money.format(progress.saved)} dari ${Money.format(goal.targetAmount)}",
                "Jumlah kontribusi: ${progress.contributionCount}"
            )
            if (progress.isCompleted) {
                result += InsightDraft(
                    dedupKey = "savings-completed:${goal.id}",
                    kind = InsightKind.SAVINGS_COMPLETED,
                    priority = PriorityEngine.priorityFor(InsightKind.SAVINGS_COMPLETED),
                    title = "Target ${goal.name} tercapai",
                    body = "Selamat! Kamu sudah mengumpulkan ${Money.format(progress.saved)} untuk target " +
                        "\"${goal.name}\" senilai ${Money.format(goal.targetAmount)}.",
                    evidence = evidence,
                    analysisPeriod = "Sejak ${DateFormats.formatDate(goal.createdAt.atZone(DateFormats.DEFAULT_ZONE).toLocalDate())}",
                    calculationResult = "Progres ${progress.percent}%",
                    dataCompleteness = "Berdasarkan kontribusi yang kamu catat pada target ini.",
                    reliability = "Tinggi - dihitung dari catatan kontribusi",
                    entityType = "savings_goal",
                    entityRef = goal.id.toString(),
                    score = PriorityEngine.score(PriorityInputs(50, 40, 95, 85, 80)),
                    createdAt = now
                )
            } else if (goal.status == GoalStatus.ACTIVE) {
                val milestone = when {
                    progress.percent >= 75 -> 75
                    progress.percent >= 50 -> 50
                    progress.percent >= 25 -> 25
                    else -> 0
                }
                if (milestone > 0) {
                    result += InsightDraft(
                        dedupKey = "savings-milestone:${goal.id}:$milestone",
                        kind = InsightKind.SAVINGS_PROGRESS,
                        priority = PriorityEngine.priorityFor(InsightKind.SAVINGS_PROGRESS),
                        title = "Target ${goal.name} sudah $milestone%",
                        body = "Kamu sudah mengumpulkan ${Money.format(progress.saved)} dari ${Money.format(goal.targetAmount)}. " +
                            "Sisa ${Money.format(progress.remaining)} lagi untuk mencapai target.",
                        evidence = evidence,
                        analysisPeriod = "Sejak ${DateFormats.formatDate(goal.createdAt.atZone(DateFormats.DEFAULT_ZONE).toLocalDate())}",
                        calculationResult = "Progres ${progress.percent}%",
                        dataCompleteness = "Berdasarkan kontribusi yang kamu catat pada target ini.",
                        reliability = "Tinggi - dihitung dari catatan kontribusi",
                        entityType = "savings_goal",
                        entityRef = goal.id.toString(),
                        score = PriorityEngine.score(PriorityInputs(35, 30, 95, 80, 65)),
                        createdAt = now
                    )
                }
            }
        }
        return result
    }

    private fun detectAnomalies(
        today: LocalDate,
        now: Instant,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>
    ): List<InsightDraft> {
        val result = ArrayList<InsightDraft>()
        val current = YearMonth.from(today)
        for (category in categories) {
            if (category.kind != CategoryKind.EXPENSE) continue
            val anomaly = SpendingAnalyzer.detectAnomaly(transactions, category.id, current) ?: continue
            val reliability = if (anomaly.provisional) {
                "Sedang - data historis masih terbatas (${anomaly.monthsWithData} dari ${anomaly.lookbackMonths} bulan)"
            } else {
                "Sedang-Tinggi - berbasis ${anomaly.monthsWithData} bulan data"
            }
            result += InsightDraft(
                dedupKey = "anomaly:${category.id}:${current.year}-${current.monthValue}",
                kind = InsightKind.SPENDING_ANOMALY,
                priority = PriorityEngine.priorityFor(InsightKind.SPENDING_ANOMALY),
                title = "Pengeluaran ${category.name} naik signifikan",
                body = "Pengeluaran ${category.name} bulan ini ${Money.format(anomaly.currentMonthSpending)}, " +
                    "lebih tinggi ${Money.format(anomaly.difference)} dibanding rata-rata " +
                    "${anomaly.monthsWithData} bulan sebelumnya (${Money.format(anomaly.baselineAverage)}). " +
                    "Ini adalah sinyal awal, bukan kesimpulan - periksa transaksi terkait untuk memastikan penyebabnya.",
                evidence = listOf(
                    "Kategori: ${category.name} (#${category.id})",
                    "Bulan berjalan: ${Money.format(anomaly.currentMonthSpending)}",
                    "Rata-rata ${anomaly.monthsWithData} bulan sebelumnya: ${Money.format(anomaly.baselineAverage)}",
                    "Selisih: ${Money.format(anomaly.difference)}",
                    "Ambang batas: minimal ${SpendingAnalyzer.THRESHOLD_RATIO}x rata-rata dan selisih minimal ${Money.format(SpendingAnalyzer.MIN_DELTA)}"
                ),
                analysisPeriod = "${DateFormats.formatMonthYear(current)} dibanding ${anomaly.lookbackMonths} bulan sebelumnya",
                calculationResult = "Rasio ${"%.2f".format(java.util.Locale.US, anomaly.ratio)}x rata-rata",
                dataCompleteness = "Hanya membandingkan bulan yang memiliki pengeluaran tercatat pada kategori ${category.name}.",
                reliability = reliability,
                entityType = "category",
                entityRef = category.id.toString(),
                score = PriorityEngine.score(
                    PriorityInputs(55, 45, if (anomaly.provisional) 70 else 85, 70, 60)
                ),
                createdAt = now
            )
        }
        return result
    }

    private fun detectIntegrity(
        now: Instant,
        billsById: Map<Long, BillEntity>,
        occurrences: List<BillOccurrenceEntity>
    ): List<InsightDraft> {
        val result = ArrayList<InsightDraft>()
        for (occ in occurrences) {
            if (occ.status == BillStatus.PAID && occ.transactionId == null) {
                val bill = billsById[occ.billId]
                val name = bill?.name ?: "Tanpa nama"
                result += InsightDraft(
                    dedupKey = "integrity:paid-without-tx:${occ.id}",
                    kind = InsightKind.DATA_INTEGRITY,
                    priority = PriorityEngine.priorityFor(InsightKind.DATA_INTEGRITY),
                    title = "Data pembayaran tagihan perlu diperiksa",
                    body = "Tagihan $name periode ${occ.periodKey} berstatus lunas, tetapi transaksi pembayarannya " +
                        "tidak ditemukan. Periksa kembali catatan tagihan agar saldo dan riwayat pembayaran tetap akurat.",
                    evidence = listOf(
                        "Tagihan: $name (#${occ.billId})",
                        "Periode: ${occ.periodKey}",
                        "Status tersimpan: PAID",
                        "transactionId: tidak ada"
                    ),
                    analysisPeriod = "Saat pemeriksaan data",
                    calculationResult = "1 tagihan lunas tanpa transaksi tertaut",
                    dataCompleteness = "Pemeriksaan integritas lokal atas tabel tagihan dan transaksi.",
                    reliability = "Tinggi - pemeriksaan konsistensi basis data",
                    entityType = "bill_occurrence",
                    entityRef = occ.id.toString(),
                    score = PriorityEngine.score(PriorityInputs(100, 100, 100, 80, 40)),
                    createdAt = now
                )
            }
        }
        return result
    }
}
