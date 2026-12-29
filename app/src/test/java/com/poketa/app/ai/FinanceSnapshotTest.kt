package com.poketa.app.ai

import com.poketa.app.core.finance.BudgetProgress
import com.poketa.app.core.finance.CategorySpend
import com.poketa.app.core.finance.MonthlySummary
import com.poketa.app.core.finance.SavingsProgress
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.BudgetState
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.SavingsGoalEntity
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class FinanceSnapshotTest {

    private val today = LocalDate.parse("2026-12-20")

    private fun largeSnapshot(): FinanceSnapshot {
        val categoryNames = listOf(
            "Makan & Minuman",
            "Transportasi",
            "Tagihan Rumah",
            "Belanja Harian",
            "Kesehatan",
            "Pendidikan",
            "Hiburan",
            "Pakaian",
            "Perawatan Diri",
            "Hadiah & Donasi",
            "Asuransi",
            "Pajak",
            "Cicilan",
            "Internet & Pulsa",
            "Kopi & Camilan",
            "Olahraga",
            "Perjalanan",
            "Perabotan",
            "Hewan Pelihara",
            "Biaya Admin",
            "Langganan Digital",
            "Servis Kendaraan",
            "Obat & Vitamin",
            "Dana Darurat"
        ).mapIndexed { index, name -> (index + 1L) to name }.toMap()

        val categorySpending = categoryNames.map { (id, _) ->
            CategorySpend(
                categoryId = id,
                total = 200_000L + id * 75_000L,
                transactionCount = id.toInt() + 2,
                sharePercent = id.toFloat()
            )
        }
        val budgets = categoryNames.entries.take(18).map { (id, name) ->
            val limit = 1_500_000L + id * 250_000L
            val budget = BudgetEntity(
                id = id,
                categoryId = id,
                limitAmount = limit,
                periodYear = 2026,
                periodMonth = 12
            )
            val used = limit * 2 / 3
            BudgetProgress(
                budget = budget,
                used = used,
                remaining = limit - used,
                exceededBy = 0L,
                utilizationPercent = 66f,
                state = BudgetState.SAFE
            ) to name
        }
        val goals = (1L..12L).map { id ->
            val goal = SavingsGoalEntity(
                id = id,
                name = "Target Tabungan Nomor $id",
                targetAmount = 5_000_000L * id,
                status = GoalStatus.ACTIVE,
                createdAt = Instant.parse("2026-11-01T00:00:00Z")
            )
            val target = goal.targetAmount
            val saved = target / 4
            GoalBrief(
                goal = goal,
                progress = SavingsProgress(
                    goal = goal,
                    saved = saved,
                    remaining = target - saved,
                    percent = 25,
                    fraction = 0.25f,
                    contributionCount = 3,
                    isCompleted = false
                )
            )
        }
        val upcomingBills = (1L..20L).map { id ->
            val occurrence = BillOccurrenceEntity(
                id = id,
                billId = id,
                periodKey = "M:2026-12",
                dueDate = today.plusDays(id),
                amount = 150_000L + id * 50_000L,
                status = BillStatus.SCHEDULED
            )
            UpcomingBillItem(
                occurrence = occurrence,
                billName = "Tagihan Bulanan Nomor $id",
                effectiveStatus = BillStatus.SCHEDULED,
                daysUntil = id
            )
        }
        val insights = (1L..15L).map { id ->
            InsightEntity(
                id = id,
                dedupKey = "large-snapshot-$id",
                kind = InsightKind.BUDGET_WARNING,
                priority = InsightPriority.P1,
                title = "Peringatan Anggaran Nomor $id",
                body = "Pengeluaran kategori keuangan nomor $id telah mencapai 85% dari anggaran bulan ini. " +
                    "Tinjau kembali rencana pengeluaran sebelum akhir bulan.",
                evidenceJson = "{}",
                analysisPeriod = "2026-12",
                calculationResult = "utilization=85%",
                dataCompleteness = "complete",
                reliability = "high"
            )
        }
        return FinanceSnapshot(
            today = today,
            accountName = "Dompet Utama",
            openingBalance = 1_000_000L,
            actualBalance = 1_500_000L,
            projectedBalance = 1_100_000L,
            month = MonthlySummary(
                yearMonth = YearMonth.of(2026, 12),
                income = 5_000_000L,
                expenses = 3_500_000L,
                refunds = 0L,
                netExpenses = 3_500_000L,
                netCashFlow = 1_500_000L,
                savingsRatePercent = 30,
                transactionCount = 120
            ),
            categorySpending = categorySpending,
            categoryNames = categoryNames,
            budgets = budgets,
            goals = goals,
            upcomingBills = upcomingBills,
            bills = emptyList(),
            insights = insights,
            transactionCount = 120
        )
    }

    @Test
    fun largeRealisticData_fullPromptExceedsBudgetButCompactPromptFits() {
        val snapshot = largeSnapshot()
        val question = "Bagaimana ringkasan keuangan dan anggaran saya bulan ini?"
        val fullBase = PromptBuilder.systemPrompt(snapshot, emptyList())
        val compactBase = PromptBuilder.systemPrompt(snapshot, emptyList(), compact = true)

        assertTrue(
            PromptBudget.estimateTokens(fullBase) + PromptBudget.estimateTokens(question) + 8 >
                PromptBudget.INPUT_BUDGET_TOKENS
        )
        assertTrue(
            PromptBudget.estimateTokens(compactBase) + PromptBudget.estimateTokens(question) + 8 <=
                PromptBudget.INPUT_BUDGET_TOKENS
        )
        assertTrue(compactBase.contains("Saldo aktual: Rp 1.500.000"))
        assertTrue(compactBase.contains("Makan & Minuman"))
        assertTrue(compactBase.contains("dan 18 kategori lain"))
        assertTrue(compactBase.contains("dan 12 anggaran lain"))
        assertTrue(compactBase.contains("dan 6 target lain"))
        assertTrue(compactBase.contains("dan 14 tagihan lain"))
        assertTrue(compactBase.contains("dan 12 wawasan lain"))
        assertTrue(!compactBase.contains("Hiburan:"))
        assertTrue(!compactBase.contains("Target Tabungan Nomor 7"))
        assertTrue(!compactBase.contains("Tagihan Bulanan Nomor 7"))
        assertTrue(!compactBase.contains("Peringatan Anggaran Nomor 4"))
    }

    @Test
    fun largeRealisticData_fittedCompactPromptStaysWithinInputBudget() {
        val snapshot = largeSnapshot()
        val question = "Bagaimana ringkasan keuangan dan anggaran saya bulan ini?"
        val compactBase = PromptBuilder.systemPrompt(snapshot, emptyList(), compact = true)
        val memoryLines = (1..PromptBudget.MAX_MEMORY_LINES).map { index ->
            "- [FINANCIAL_FACT] Pengguna memiliki target tabungan dana pendidikan anak nomor $index senilai Rp 50.000.000 pada tahun 2028"
        }
        val history = (1..PromptBudget.MAX_HISTORY_TURNS).map { index ->
            ChatTurn(
                if (index % 2 == 0) ChatTurn.ROLE_MODEL else ChatTurn.ROLE_USER,
                "Pertanyaan dan jawaban sebelumnya nomor $index tentang ringkasan keuangan bulanan."
            )
        }

        val fitted = PromptBudget.fit(compactBase, memoryLines, history, question)
        val fittedTokens = PromptBudget.estimateTokens(compactBase) +
            PromptBudget.estimateTokens(question) + 8 +
            fitted.memoryLines.sumOf { PromptBudget.estimateTokens(it) + 1 } +
            fitted.history.sumOf { PromptBudget.estimateTokens(it.content) + 1 }

        assertTrue(fittedTokens <= PromptBudget.INPUT_BUDGET_TOKENS)
        assertTrue(fitted.memoryLines.isNotEmpty())
        assertTrue(fitted.truncated)
        assertTrue(fitted.memoryLines.size <= PromptBudget.MAX_MEMORY_LINES)
        assertTrue(fitted.history.size <= PromptBudget.MAX_HISTORY_TURNS)

        val lowBudget = PromptBudget.inputBudgetTokens(ModelCatalog.QWEN_06_INT4_4GB.contextTokens)
        val compactTokens = PromptBudget.estimateTokens(compactBase) + PromptBudget.estimateTokens(question) + 8
        val shortBase = PromptBuilder.systemPrompt(snapshot, emptyList(), compact = true, shortContext = true)
        val shortTokens = PromptBudget.estimateTokens(shortBase) + PromptBudget.estimateTokens(question) + 8
        assertTrue(compactTokens > lowBudget)
        assertTrue(shortTokens <= lowBudget)

        val fittedLow = PromptBudget.fit(shortBase, memoryLines, history, question, lowBudget)
        val lowFittedTokens = shortTokens +
            fittedLow.memoryLines.sumOf { PromptBudget.estimateTokens(it) + 1 } +
            fittedLow.history.sumOf { PromptBudget.estimateTokens(it.content) + 1 }
        assertTrue(lowFittedTokens <= lowBudget)
        assertTrue(fittedLow.memoryLines.isNotEmpty())
        assertTrue(fittedLow.truncated)
        assertTrue(shortBase.contains("Saldo aktual: Rp 1.500.000"))
    }
}
