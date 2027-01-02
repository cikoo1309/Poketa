package com.poketa.app

import android.os.Process
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.DateFormats
import com.poketa.app.di.AppContainer
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.DashboardScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class DashboardScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun waitForText(text: String, substring: Boolean = false, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun scrollToText(text: String) {
        composeRule.onNode(
            hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        ).performScrollToNode(hasText(text))
    }

    private fun clickTextNearLabel(label: String, actionText: String) {
        val labelNode = composeRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().first()
        val actions = composeRule.onAllNodesWithText(actionText, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("No action $actionText near $label", actions.isNotEmpty())
        val index = actions.indices.minBy {
            abs(actions[it].boundsInRoot.center.y - labelNode.boundsInRoot.center.y)
        }
        composeRule.onAllNodesWithText(actionText, useUnmergedTree = true)[index].performClick()
    }

    private fun awaitAppInitialization(container: AppContainer) {
        val processStartMillis =
            System.currentTimeMillis() - SystemClock.uptimeMillis() + Process.getStartUptimeMillis()
        runBlocking {
            withTimeout(30_000) {
                while (container.preferences.current().lastInsightScanEpochMillis < processStartMillis) {
                    delay(50)
                }
            }
        }
    }

    private fun clearDashboardData(container: AppContainer) {
        val db = container.database
        runBlocking {
            db.billDao().deleteAllOccurrences()
            db.billDao().deleteAllBills()
            db.savingsDao().deleteAllContributions()
            db.savingsDao().deleteAllGoals()
            db.budgetDao().deleteAll()
            db.transactionDao().deleteAll()
            db.insightDao().deleteAll()
        }
    }

    private fun setOpeningBalance(container: AppContainer, amount: Long) {
        val accountDao = container.database.accountDao()
        runBlocking {
            val account = accountDao.get() ?: AccountEntity()
            accountDao.upsert(account.copy(openingBalance = amount))
        }
    }

    @Test
    fun emptyDashboard_showsGuidanceAndAllNavigationCallbacks() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val today = LocalDate.now(DateFormats.DEFAULT_ZONE)
        val month = YearMonth.from(today)
        var memoryClicks = 0
        var assistantClicks = 0
        var insightClicks = 0
        var transactionClicks = 0
        val planTabs = mutableListOf<Int>()
        val originalOpening = runBlocking { container.database.accountDao().get()?.openingBalance ?: 0L }

        awaitAppInitialization(container)
        clearDashboardData(container)
        setOpeningBalance(container, 0L)

        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    DashboardScreen(
                        vm = vm,
                        onOpenInsights = { insightClicks++ },
                        onOpenTransactions = { transactionClicks++ },
                        onOpenAssistant = { assistantClicks++ },
                        onOpenMemory = { memoryClicks++ },
                        onOpenPlanTab = { planTabs.add(it) }
                    )
                }
            }
            waitForText("Ringkasan keuanganmu")
            waitForText("Rp 0")
            waitForText("Setelah tagihan belum lunas: Rp 0")
            waitForText("Pemasukan bulan ini")
            waitForText("Pengeluaran bersih")

            composeRule.onNodeWithContentDescription("Pusat Memori").performClick()
            composeRule.onNodeWithText("Tanya Asisten").performClick()
            composeRule.onNodeWithText("Lihat Wawasan").performClick()

            scrollToText("Catat")
            composeRule.onNodeWithText("Catat").performClick()
            scrollToText("Anggaran")
            composeRule.onNodeWithText("Anggaran").performClick()
            scrollToText("Tabungan")
            composeRule.onNodeWithText("Tabungan").performClick()
            scrollToText("Tagihan")
            composeRule.onNodeWithText("Tagihan").performClick()

            scrollToText("Belum ada yang mendesak")
            waitForText("Belum ada yang mendesak")
            assertTrue(
                composeRule.onAllNodesWithText("Lihat semua").fetchSemanticsNodes().isEmpty()
            )

            scrollToText("Anggaran bulan ini")
            waitForText("Belum ada anggaran untuk ${DateFormats.formatMonthYear(month)}.")
            clickTextNearLabel("Anggaran bulan ini", "Kelola")
            scrollToText("Buat anggaran pertama")
            composeRule.onNodeWithText("Buat anggaran pertama").performClick()

            scrollToText("Target tabungan")
            waitForText("Belum ada target tabungan aktif.")
            clickTextNearLabel("Target tabungan", "Kelola")
            scrollToText("Buat target")
            composeRule.onNodeWithText("Buat target").performClick()

            scrollToText("Tagihan mendatang")
            waitForText("Tidak ada tagihan belum lunas dalam 30 hari ke depan.")
            clickTextNearLabel("Tagihan mendatang", "Kelola")

            scrollToText("Belum ada transaksi")
            waitForText("Belum ada transaksi")
            composeRule.onNodeWithText("Catat transaksi").performClick()

            scrollToText("Semua perhitungan dan AI berjalan lokal di perangkatmu.")
            waitForText("Semua perhitungan dan AI berjalan lokal di perangkatmu.")

            assertEquals(1, memoryClicks)
            assertEquals(1, assistantClicks)
            assertEquals(1, insightClicks)
            assertEquals(2, transactionClicks)
            assertEquals(listOf(0, 1, 2, 0, 0, 1, 1, 2), planTabs)
        } finally {
            clearDashboardData(container)
            setOpeningBalance(container, originalOpening)
        }
    }

    @Test
    fun populatedDashboard_showsSummariesListsAndCardCallbacks() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val today = LocalDate.now(DateFormats.DEFAULT_ZONE)
        val month = YearMonth.from(today)
        val previousMonth = month.minusMonths(1)
        val suffix = System.nanoTime()
        val expenseCategoryName = "Uji Dasbor $suffix"
        val incomeCategoryName = "Uji Masuk $suffix"
        val goalName = "Uji Dana Darurat $suffix"
        val completedGoalName = "Uji Target Selesai $suffix"
        val billOverdueName = "Uji Tagihan Lewat $suffix"
        val billNearName = "Uji Tagihan Dekat $suffix"
        val billFarName = "Uji Tagihan Jauh $suffix"
        val insightP1 = "Wawasan P1 Dasbor $suffix"
        val insightP2 = "Wawasan P2 Dasbor $suffix"
        val insightP3 = "Wawasan P3 Dasbor $suffix"
        val incomeDescription = "Gaji uji $suffix"
        val expenseDescription = "Belanja uji $suffix"
        val refundDescription = "Refund uji $suffix"
        val overdueDue = today.minusDays(1)
        val nearDue = today.plusDays(3)
        val farDue = today.plusDays(40)
        val incomeSubtitle = "${DateFormats.formatDate(today)} · $incomeDescription · Pemasukan"
        val expenseSubtitle = "${DateFormats.formatDate(today)} · $expenseDescription"
        val refundSubtitle = "${DateFormats.formatDate(today)} · $refundDescription · Refund"
        var expenseCategoryId = -1L
        var incomeCategoryId = -1L
        var memoryClicks = 0
        var assistantClicks = 0
        var insightClicks = 0
        var transactionClicks = 0
        val planTabs = mutableListOf<Int>()
        val originalOpening = runBlocking { db.accountDao().get()?.openingBalance ?: 0L }

        awaitAppInitialization(container)
        clearDashboardData(container)
        try {
            runBlocking {
                val account = db.accountDao().get() ?: AccountEntity()
                db.accountDao().upsert(account.copy(openingBalance = 1_000_000L))
                expenseCategoryId = db.categoryDao().insert(
                    CategoryEntity(name = expenseCategoryName, kind = CategoryKind.EXPENSE, iconKey = "food")
                )
                incomeCategoryId = db.categoryDao().insert(
                    CategoryEntity(name = incomeCategoryName, kind = CategoryKind.INCOME, iconKey = "salary")
                )
                db.transactionDao().insert(
                    TransactionEntity(
                        type = TransactionType.INCOME,
                        amount = 2_500_000L,
                        categoryId = incomeCategoryId,
                        date = today,
                        description = incomeDescription,
                        idempotencyKey = "ui-dashboard-income-$suffix"
                    )
                )
                db.transactionDao().insert(
                    TransactionEntity(
                        type = TransactionType.EXPENSE,
                        amount = 350_000L,
                        categoryId = expenseCategoryId,
                        date = today,
                        description = expenseDescription,
                        idempotencyKey = "ui-dashboard-expense-$suffix"
                    )
                )
                db.transactionDao().insert(
                    TransactionEntity(
                        type = TransactionType.REFUND,
                        amount = 50_000L,
                        categoryId = expenseCategoryId,
                        date = today,
                        description = refundDescription,
                        idempotencyKey = "ui-dashboard-refund-$suffix"
                    )
                )
                db.budgetDao().insert(
                    BudgetEntity(
                        categoryId = expenseCategoryId,
                        limitAmount = 500_000L,
                        periodYear = month.year,
                        periodMonth = month.monthValue
                    )
                )
                db.budgetDao().insert(
                    BudgetEntity(
                        categoryId = expenseCategoryId,
                        limitAmount = 999_000L,
                        periodYear = previousMonth.year,
                        periodMonth = previousMonth.monthValue
                    )
                )
                val goalId = db.savingsDao().insertGoal(
                    SavingsGoalEntity(
                        name = goalName,
                        targetAmount = 1_000_000L,
                        status = GoalStatus.ACTIVE
                    )
                )
                db.savingsDao().insertContribution(
                    GoalContributionEntity(
                        goalId = goalId,
                        amount = 250_000L,
                        date = today,
                        note = "Kontribusi uji $suffix",
                        idempotencyKey = "ui-dashboard-contribution-$suffix"
                    )
                )
                db.savingsDao().insertGoal(
                    SavingsGoalEntity(
                        name = completedGoalName,
                        targetAmount = 100_000L,
                        status = GoalStatus.COMPLETED,
                        completedAt = Instant.now()
                    )
                )
                val overdueBillId = db.billDao().insertBill(
                    BillEntity(
                        name = billOverdueName,
                        amount = 50_000L,
                        categoryId = expenseCategoryId,
                        recurrence = BillRecurrence.ONCE,
                        dueDayOfMonth = overdueDue.dayOfMonth,
                        startDate = overdueDue,
                        idempotencyKey = "ui-dashboard-bill-overdue-$suffix"
                    )
                )
                db.billDao().insertOccurrence(
                    BillOccurrenceEntity(
                        billId = overdueBillId,
                        periodKey = "overdue-$suffix",
                        dueDate = overdueDue,
                        amount = 50_000L,
                        status = BillStatus.SCHEDULED
                    )
                )
                val nearBillId = db.billDao().insertBill(
                    BillEntity(
                        name = billNearName,
                        amount = 125_000L,
                        categoryId = expenseCategoryId,
                        recurrence = BillRecurrence.ONCE,
                        dueDayOfMonth = nearDue.dayOfMonth,
                        startDate = nearDue,
                        idempotencyKey = "ui-dashboard-bill-near-$suffix"
                    )
                )
                db.billDao().insertOccurrence(
                    BillOccurrenceEntity(
                        billId = nearBillId,
                        periodKey = "near-$suffix",
                        dueDate = nearDue,
                        amount = 125_000L,
                        status = BillStatus.SCHEDULED
                    )
                )
                val farBillId = db.billDao().insertBill(
                    BillEntity(
                        name = billFarName,
                        amount = 70_000L,
                        categoryId = expenseCategoryId,
                        recurrence = BillRecurrence.ONCE,
                        dueDayOfMonth = farDue.dayOfMonth,
                        startDate = farDue,
                        idempotencyKey = "ui-dashboard-bill-far-$suffix"
                    )
                )
                db.billDao().insertOccurrence(
                    BillOccurrenceEntity(
                        billId = farBillId,
                        periodKey = "far-$suffix",
                        dueDate = farDue,
                        amount = 70_000L,
                        status = BillStatus.SCHEDULED
                    )
                )
                db.insightDao().insertIgnore(
                    InsightEntity(
                        dedupKey = "ui-dashboard-p1-$suffix",
                        kind = InsightKind.BILL_DUE,
                        priority = InsightPriority.P1,
                        title = insightP1,
                        body = "Isi P1 $suffix",
                        evidenceJson = "[]",
                        analysisPeriod = "Periode uji",
                        calculationResult = "Hasil uji",
                        dataCompleteness = "Data uji",
                        reliability = "Keyakinan uji",
                        score = 0.2,
                        createdAt = Instant.now()
                    )
                )
                db.insightDao().insertIgnore(
                    InsightEntity(
                        dedupKey = "ui-dashboard-p2-$suffix",
                        kind = InsightKind.BUDGET_WARNING,
                        priority = InsightPriority.P2,
                        title = insightP2,
                        body = "Isi P2 $suffix",
                        evidenceJson = "[]",
                        analysisPeriod = "Periode uji",
                        calculationResult = "Hasil uji",
                        dataCompleteness = "Data uji",
                        reliability = "Keyakinan uji",
                        score = 0.8,
                        createdAt = Instant.now()
                    )
                )
                db.insightDao().insertIgnore(
                    InsightEntity(
                        dedupKey = "ui-dashboard-p3-$suffix",
                        kind = InsightKind.DATA_INTEGRITY,
                        priority = InsightPriority.P3,
                        title = insightP3,
                        body = "Isi P3 $suffix",
                        evidenceJson = "[]",
                        analysisPeriod = "Periode uji",
                        calculationResult = "Hasil uji",
                        dataCompleteness = "Data uji",
                        reliability = "Keyakinan uji",
                        score = 0.95,
                        createdAt = Instant.now()
                    )
                )
            }

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    DashboardScreen(
                        vm = vm,
                        onOpenInsights = { insightClicks++ },
                        onOpenTransactions = { transactionClicks++ },
                        onOpenAssistant = { assistantClicks++ },
                        onOpenMemory = { memoryClicks++ },
                        onOpenPlanTab = { planTabs.add(it) }
                    )
                }
            }
            waitForText("Ringkasan keuanganmu")
            waitForText("Rp 3.200.000")
            waitForText("Setelah tagihan belum lunas: Rp 3.025.000")
            waitForText("Rp 2.500.000")
            waitForText("Rp 300.000")

            composeRule.onNodeWithContentDescription("Pusat Memori").performClick()
            composeRule.onNodeWithText("Tanya Asisten").performClick()
            composeRule.onNodeWithText("Lihat Wawasan").performClick()

            scrollToText("Catat")
            composeRule.onNodeWithText("Catat").performClick()
            scrollToText("Anggaran")
            composeRule.onNodeWithText("Anggaran").performClick()
            scrollToText("Tabungan")
            composeRule.onNodeWithText("Tabungan").performClick()
            scrollToText("Tagihan")
            composeRule.onNodeWithText("Tagihan").performClick()

            scrollToText("Perlu perhatian")
            waitForText("Lihat semua")
            composeRule.onNodeWithText("Lihat semua").performClick()
            scrollToText(insightP1)
            waitForText(insightP1)
            waitForText("P1 · Segera")
            composeRule.onNode(hasText(insightP1) and hasClickAction()).performClick()
            scrollToText(insightP2)
            waitForText(insightP2)
            waitForText("P2 · Perhatikan")
            assertTrue(
                composeRule.onAllNodesWithText(insightP3).fetchSemanticsNodes().isEmpty()
            )
            assertTrue(
                composeRule.onAllNodesWithText("P3 · Info").fetchSemanticsNodes().isEmpty()
            )

            scrollToText("Anggaran bulan ini")
            scrollToText("Rp 300.000 / Rp 500.000")
            waitForText("Rp 300.000 / Rp 500.000")
            waitForText("60%")
            assertTrue(
                composeRule.onAllNodesWithText("Rp 0 / Rp 999.000").fetchSemanticsNodes().isEmpty()
            )
            composeRule.onNode(hasText("Rp 300.000 / Rp 500.000") and hasClickAction()).performClick()

            scrollToText("Target tabungan")
            scrollToText(goalName)
            waitForText(goalName)
            waitForText("25%")
            waitForText("Rp 250.000 dari Rp 1.000.000")
            assertTrue(
                composeRule.onAllNodesWithText(completedGoalName).fetchSemanticsNodes().isEmpty()
            )
            composeRule.onNode(hasText(goalName) and hasClickAction()).performClick()

            scrollToText("Tagihan mendatang")
            scrollToText(billOverdueName)
            waitForText(billOverdueName)
            waitForText("Terlambat 1 hari")
            waitForText("Jatuh tempo ${DateFormats.formatDate(overdueDue)}")
            waitForText("Rp 50.000")
            scrollToText(billNearName)
            waitForText(billNearName)
            waitForText("3 hari lagi")
            waitForText("Jatuh tempo ${DateFormats.formatDate(nearDue)}")
            waitForText("Rp 125.000")
            assertTrue(
                composeRule.onAllNodesWithText(billFarName).fetchSemanticsNodes().isEmpty()
            )

            scrollToText("Transaksi terakhir")
            waitForText("Semua")
            composeRule.onNodeWithText("Semua").performClick()
            scrollToText(incomeSubtitle)
            waitForText(incomeSubtitle)
            waitForText("+Rp 2.500.000")
            scrollToText(expenseSubtitle)
            waitForText(expenseSubtitle)
            waitForText("-Rp 350.000")
            scrollToText(refundSubtitle)
            waitForText(refundSubtitle)
            waitForText("+Rp 50.000")

            scrollToText("Semua perhitungan dan AI berjalan lokal di perangkatmu.")
            waitForText("Semua perhitungan dan AI berjalan lokal di perangkatmu.")

            assertEquals(1, memoryClicks)
            assertEquals(1, assistantClicks)
            assertEquals(3, insightClicks)
            assertEquals(2, transactionClicks)
            assertEquals(listOf(0, 1, 2, 0, 1), planTabs)
        } finally {
            clearDashboardData(container)
            runBlocking {
                if (expenseCategoryId > 0L) db.categoryDao().getById(expenseCategoryId)?.let { db.categoryDao().delete(it) }
                if (incomeCategoryId > 0L) db.categoryDao().getById(incomeCategoryId)?.let { db.categoryDao().delete(it) }
            }
            setOpeningBalance(container, originalOpening)
        }
    }
}
