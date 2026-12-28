package com.poketa.app

import android.icu.text.DateFormat
import android.icu.text.DisplayContext
import android.icu.util.TimeZone
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.formatDateButton
import com.poketa.app.ui.screens.PlanScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PlanScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun waitForText(text: String, substring: Boolean = false, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTextGone(text: String, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun clickBottomMostText(text: String) {
        val nodes = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("No node with text $text", nodes.isNotEmpty())
        val index = nodes.indices.maxBy { nodes[it].boundsInRoot.center.y }
        composeRule.onAllNodesWithText(text, useUnmergedTree = true)[index].performClick()
    }

    private fun clickActionNearLabel(label: String, description: String) {
        val labelNode = composeRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().first()
        val actions = composeRule.onAllNodesWithContentDescription(description, useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("No action $description near $label", actions.isNotEmpty())
        val index = actions.indices.minBy {
            abs(actions[it].boundsInRoot.center.y - labelNode.boundsInRoot.center.y)
        }
        composeRule.onAllNodesWithContentDescription(description, useUnmergedTree = true)[index].performClick()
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

    private fun pickerDateDescription(date: LocalDate): String {
        val formatter = DateFormat.getInstanceForSkeleton("yMMMMEEEEd", Locale.getDefault())
        formatter.setContext(DisplayContext.CAPITALIZATION_FOR_STANDALONE)
        formatter.timeZone = TimeZone.GMT_ZONE
        return formatter.format(Date(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()))
    }

    private fun chooseDateInPicker(title: String, chosen: LocalDate) {
        waitForText(title)
        waitForText("Pilih")
        composeRule.onNode(hasText(pickerDateDescription(chosen)) and hasClickAction()).performClick()
        composeRule.onNode(hasText("Pilih") and hasClickAction()).performClick()
        waitForTextGone("Pilih")
    }

    @Test
    fun billPayment_marksOccurrencePaidAndCreatesLinkedExpense() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val billName = "000 Tagihan Uji $suffix"
        val today = LocalDate.now()
        var billId = -1L
        var occurrenceId = -1L
        var bill: BillEntity? = null

        runBlocking {
            container.repository.ensureSeeded()
            val category = db.categoryDao().getByKind(CategoryKind.EXPENSE)
                .first { it.name == "Tagihan & Utilitas" }
            val insertedBill = BillEntity(
                name = billName,
                amount = 98_765L,
                categoryId = category.id,
                recurrence = BillRecurrence.ONCE,
                dueDayOfMonth = today.dayOfMonth,
                startDate = today,
                idempotencyKey = "ui-bill-$suffix"
            )
            billId = db.billDao().insertBill(insertedBill)
            bill = db.billDao().getBill(billId)
            occurrenceId = db.billDao().insertOccurrence(
                BillOccurrenceEntity(
                    billId = billId,
                    periodKey = "ui-period-$suffix",
                    dueDate = today,
                    amount = 98_765L,
                    status = BillStatus.SCHEDULED
                )
            )
        }
        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    PlanScreen(vm = vm, tab = 2, onSelectTab = {})
                }
            }
            waitForText(billName)
            composeRule.onAllNodesWithText("Lunasi").onFirst().performClick()
            waitForText("Tandai Tagihan Lunas")
            composeRule.onNodeWithText("Tandai Lunas").performClick()

            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.billDao().getOccurrenceById(occurrenceId)?.status == BillStatus.PAID
                }
            }
            val paid = runBlocking { db.billDao().getOccurrenceById(occurrenceId) }
            assertNotNull(paid)
            assertEquals(BillStatus.PAID, paid?.status)
            val transactionId = paid?.transactionId
            assertNotNull(transactionId)
            val transaction = runBlocking { db.transactionDao().getById(transactionId!!) }
            assertNotNull(transaction)
            assertEquals(TransactionType.EXPENSE, transaction?.type)
            assertEquals(98_765L, transaction?.amount)
            assertEquals(bill?.categoryId, transaction?.categoryId)
            assertEquals(occurrenceId, transaction?.billOccurrenceId)
            assertEquals("Pembayaran tagihan $billName", transaction?.description)
            assertEquals("bill-paid:$occurrenceId", transaction?.idempotencyKey)
            assertEquals(transactionId, paid?.transactionId)
        } finally {
            runBlocking {
                val paymentTx = db.transactionDao().getByIdempotencyKey("bill-paid:$occurrenceId")
                bill?.let { db.billDao().deleteBill(it.id) }
                paymentTx?.let { db.transactionDao().deleteById(it.id) }
                db.transactionDao().getAll()
                    .filter { it.description == "Pembayaran tagihan $billName" }
                    .forEach { db.transactionDao().deleteById(it.id) }
            }
        }
    }

    @Test
    fun budgetCrud_addEditAndDelete() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val categoryName = "000 Anggaran Uji $suffix"
        val month = YearMonth.now()
        var categoryId = -1L
        var budgetId = -1L

        runBlocking {
            container.repository.ensureSeeded()
            val added = container.repository.addCategory(categoryName, CategoryKind.EXPENSE)
            assertTrue(added is OpResult.Success)
            categoryId = (added as OpResult.Success).data
        }
        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    PlanScreen(vm = vm, tab = 0, onSelectTab = {})
                }
            }
            clickBottomMostText("Anggaran")
            waitForText("Buat Anggaran")
            composeRule.onNodeWithText("Pilih kategori").performClick()
            waitForText(categoryName)
            composeRule.onNodeWithText(categoryName).performClick()
            composeRule.onNodeWithText("Batas anggaran").performTextInput("50000")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Anggaran").performClick()

            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.budgetDao().getForCategoryPeriod(categoryId, month.year, month.monthValue)?.limitAmount == 50_000L
                }
            }
            val created = runBlocking {
                db.budgetDao().getForCategoryPeriod(categoryId, month.year, month.monthValue)
            }
            assertNotNull(created)
            budgetId = created!!.id
            waitForText(categoryName)

            composeRule.onNodeWithText(categoryName).performClick()
            waitForText("Ubah Anggaran")
            composeRule.onNodeWithText("50000").performTextClearance()
            composeRule.onNodeWithText("Batas anggaran").performTextInput("75000")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Perubahan").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.budgetDao().getById(budgetId)?.limitAmount == 75_000L }
            }
            assertEquals(75_000L, runBlocking { db.budgetDao().getById(budgetId)?.limitAmount })
            waitForText(categoryName)

            composeRule.onAllNodesWithContentDescription("Hapus anggaran").onFirst().performClick()
            waitForText("Hapus anggaran?")
            composeRule.onNodeWithText("Hapus").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.budgetDao().getById(budgetId) == null }
            }
            budgetId = -1L
            assertNull(runBlocking { db.budgetDao().getById(created.id) })
        } finally {
            runBlocking {
                if (budgetId != -1L) db.budgetDao().deleteById(budgetId)
                db.categoryDao().getById(categoryId)?.let { db.categoryDao().delete(it) }
            }
        }
    }

    @Test
    fun goalCrud_createEditContributionWithLinkedExpenseAndDelete() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val goalName = "000 Target Uji $suffix"
        val editedGoalName = "$goalName ubah"
        val note = "ui-goal-$suffix"
        var goalId = -1L
        var contributionId = -1L
        var linkedTransactionId: Long? = null

        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    PlanScreen(vm = vm, tab = 1, onSelectTab = {})
                }
            }
            composeRule.onNodeWithText("Target", useUnmergedTree = true).performClick()
            waitForText("Buat Target Tabungan")
            composeRule.onNodeWithText("Nama target").performTextInput(goalName)
            composeRule.onNodeWithText("Jumlah target").performTextInput("100000")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Buat Target").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.savingsDao().getGoals().any { it.name == goalName } }
            }
            goalId = runBlocking { db.savingsDao().getGoals().single { it.name == goalName }.id }
            waitForText(goalName)
            waitForTextGone("Buat Target Tabungan")

            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(goalName))
            clickActionNearLabel(goalName, "Ubah target")
            waitForText("Ubah Target Tabungan")
            composeRule.onNode(hasSetTextAction() and hasText(goalName)).performTextClearance()
            composeRule.onNodeWithText("Nama target").performTextInput(editedGoalName)
            composeRule.onNodeWithText("100000").performTextClearance()
            composeRule.onNodeWithText("Jumlah target").performTextInput("150000")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Perubahan").performScrollTo().performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.savingsDao().getGoal(goalId)?.targetAmount == 150_000L }
            }
            val edited = runBlocking { db.savingsDao().getGoal(goalId) }
            assertEquals(editedGoalName, edited?.name)
            assertEquals(150_000L, edited?.targetAmount)
            waitForTextGone("Ubah Target Tabungan")
            waitForText(editedGoalName)

            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(editedGoalName))
            clickTextNearLabel(editedGoalName, "Catat Kontribusi")
            waitForText("Simpan Kontribusi")
            composeRule.onNodeWithText("Nominal kontribusi").performTextInput("25000")
            composeRule.onNodeWithText("Catatan (opsional)").performTextInput(note)
            Espresso.closeSoftKeyboard()
            composeRule.onNode(isToggleable()).performScrollTo().performClick()
            composeRule.onNodeWithText("Simpan Kontribusi").performScrollTo().performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.savingsDao().getContributions(goalId).any { it.amount == 25_000L } }
            }
            val contribution = runBlocking {
                db.savingsDao().getContributions(goalId).single { it.amount == 25_000L }
            }
            contributionId = contribution.id
            assertEquals(note, contribution.note)
            val txId = contribution.linkedTransactionId
            assertNotNull(txId)
            linkedTransactionId = txId
            val linkedTx = runBlocking { db.transactionDao().getById(txId!!) }
            assertNotNull(linkedTx)
            assertEquals(25_000L, linkedTx?.amount)
            assertEquals("Kontribusi tabungan: $editedGoalName", linkedTx?.description)
            val savingsCategory = runBlocking {
                db.categoryDao().getByKind(CategoryKind.EXPENSE).single { it.name == "Tabungan" }
            }
            assertEquals(savingsCategory.id, linkedTx?.categoryId)

            waitForTextGone("Simpan Kontribusi")
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(editedGoalName))
            clickActionNearLabel(editedGoalName, "Hapus target")
            waitForText("Hapus target tabungan?")
            composeRule.onNodeWithText("Hapus").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.savingsDao().getGoal(goalId) == null }
            }
            goalId = -1L
            contributionId = -1L
            linkedTransactionId = null
            assertNull(runBlocking { db.savingsDao().getGoal(edited!!.id) })
        } finally {
            runBlocking {
                if (contributionId != -1L) {
                    db.savingsDao().getContribution(contributionId)?.linkedTransactionId?.let { txId ->
                        db.transactionDao().getById(txId)?.let { db.transactionDao().deleteById(txId) }
                    }
                    db.savingsDao().deleteContribution(contributionId)
                }
                linkedTransactionId?.let { txId ->
                    db.transactionDao().getById(txId)?.let { db.transactionDao().deleteById(txId) }
                }
                if (goalId != -1L) {
                    db.savingsDao().getContributions(goalId).forEach { contribution ->
                        contribution.linkedTransactionId?.let { txId ->
                            db.transactionDao().getById(txId)?.let { db.transactionDao().deleteById(txId) }
                        }
                        db.savingsDao().deleteContribution(contribution.id)
                    }
                    db.savingsDao().deleteGoal(goalId)
                }
            }
        }
    }

    @Test
    fun billAddEditSkipDeactivateReactivateAndDelete() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val categoryName = "000 Kategori Tagihan $suffix"
        val billName = "000 Tagihan UI $suffix"
        val editedBillName = "$billName ubah"
        val today = LocalDate.now()
        val dueDay = if (today.dayOfMonth == 15) 16 else 15
        var categoryId = -1L
        var billId = -1L

        runBlocking {
            container.repository.ensureSeeded()
            val added = container.repository.addCategory(categoryName, CategoryKind.EXPENSE)
            assertTrue(added is OpResult.Success)
            categoryId = (added as OpResult.Success).data
        }
        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    PlanScreen(vm = vm, tab = 2, onSelectTab = {})
                }
            }
            clickBottomMostText("Tagihan")
            waitForText("Tambah Tagihan")
            composeRule.onNodeWithText("Ubah").performScrollTo().performClick()
            waitForText("Pilih")
            val pilihNode = composeRule.onAllNodesWithText("Pilih", useUnmergedTree = true).fetchSemanticsNodes().first()
            val batalMatcher = hasText("Batal") and hasClickAction() and hasAnyAncestor(isDialog())
            val batalNodes = composeRule.onAllNodes(batalMatcher).fetchSemanticsNodes()
            val batalIndex = batalNodes.indices.minBy { abs(batalNodes[it].boundsInRoot.center.y - pilihNode.boundsInRoot.center.y) }
            composeRule.onAllNodes(batalMatcher)[batalIndex].performClick()
            waitForTextGone("Pilih")

            composeRule.onNodeWithText("Nama tagihan").performScrollTo().performTextInput(billName)
            composeRule.onNodeWithText("Nominal tagihan").performScrollTo().performTextInput("45000")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Pakai kategori default saat bayar").performScrollTo().performClick()
            waitForText(categoryName)
            composeRule.onNodeWithText(categoryName).performClick()
            composeRule.onNode(hasText("Bulanan") and hasClickAction()).performScrollTo().performClick()
            composeRule.onNode(hasSetTextAction() and hasText("Tanggal jatuh tempo (1–31)"))
                .performScrollTo()
                .performTextReplacement(dueDay.toString())
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Tagihan").performScrollTo().performClick()

            waitForTextGone("Tambah Tagihan")
            composeRule.waitUntil(20_000) {
                vm.bills.value.any { it.name == billName }
            }
            val created = runBlocking { db.billDao().getBills().single { it.name == billName } }
            billId = created.id
            assertEquals(45_000L, created.amount)
            assertEquals(categoryId, created.categoryId)
            assertEquals(BillRecurrence.MONTHLY, created.recurrence)
            assertEquals(dueDay, created.dueDayOfMonth)
            assertEquals(today, created.startDate)
            assertTrue(created.isActive)

            val expectedKeys = runBlocking {
                FinanceCore.occurrencePlan(created, today.minusMonths(2), today.plusMonths(3)).map { it.periodKey }
            }
            assertTrue(expectedKeys.isNotEmpty())
            val initialOccurrences = runBlocking { db.billDao().getOccurrencesForBill(billId) }
            assertEquals(expectedKeys, initialOccurrences.map { it.periodKey })
            assertTrue(initialOccurrences.all { it.amount == 45_000L && it.dueDate.dayOfMonth == dueDay && it.status == BillStatus.SCHEDULED })
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(billName))
            waitForText(billName)

            clickActionNearLabel(billName, "Ubah tagihan")
            waitForText("Ubah Tagihan")
            composeRule.onNode(hasSetTextAction() and hasText(billName)).performTextReplacement(editedBillName)
            composeRule.onNode(hasSetTextAction() and hasText("Nominal tagihan")).performTextReplacement("60000")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Perubahan").performScrollTo().performClick()
            waitForTextGone("Ubah Tagihan")
            composeRule.waitUntil(20_000) {
                vm.bills.value.any { it.id == billId && it.name == editedBillName && it.amount == 60_000L }
            }
            val edited = runBlocking { db.billDao().getBill(billId) }
            assertEquals(editedBillName, edited?.name)
            assertEquals(60_000L, edited?.amount)
            val editedOccurrences = runBlocking { db.billDao().getOccurrencesForBill(billId) }
            assertEquals(expectedKeys, editedOccurrences.map { it.periodKey })
            assertTrue(editedOccurrences.all { it.amount == 60_000L && it.status == BillStatus.SCHEDULED })

            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(editedBillName))
            clickTextNearLabel(editedBillName, "Lewati")
            waitForText("Lewati jadwal ini?")
            composeRule.onNode(hasText("Lewati") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
            composeRule.waitUntil(20_000) {
                runBlocking {
                    val occurrences = db.billDao().getOccurrencesForBill(billId)
                    occurrences.size == expectedKeys.size &&
                        occurrences.count { it.status == BillStatus.SKIPPED } == 1 &&
                        occurrences.count { it.status == BillStatus.SCHEDULED } == expectedKeys.size - 1 &&
                        occurrences.all { it.amount == 60_000L }
                }
            }
            waitForTextGone("Lewati jadwal ini?")
            val skipped = runBlocking { db.billDao().getOccurrencesForBill(billId).single { it.status == BillStatus.SKIPPED } }

            clickTextNearLabel(editedBillName, "Hentikan tagihan")
            composeRule.waitUntil(20_000) {
                runBlocking {
                    val bill = db.billDao().getBill(billId)
                    val occurrences = db.billDao().getOccurrencesForBill(billId)
                    bill?.isActive == false &&
                        occurrences.size == expectedKeys.size &&
                        occurrences.single { it.id == skipped.id }.status == BillStatus.SKIPPED &&
                        occurrences.filter { it.id != skipped.id }.all { it.status == BillStatus.CANCELLED }
                }
            }
            composeRule.waitUntil(20_000) {
                vm.bills.value.any { it.id == billId && !it.isActive }
            }
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(editedBillName))
            waitForText("Aktifkan kembali")

            clickTextNearLabel(editedBillName, "Aktifkan kembali")
            composeRule.waitUntil(20_000) {
                runBlocking {
                    val bill = db.billDao().getBill(billId)
                    val occurrences = db.billDao().getOccurrencesForBill(billId)
                    bill?.isActive == true &&
                        occurrences.size == expectedKeys.size &&
                        occurrences.single { it.id == skipped.id }.status == BillStatus.SKIPPED &&
                        occurrences.filter { it.id != skipped.id }.all { it.status == BillStatus.SCHEDULED && it.amount == 60_000L }
                }
            }
            composeRule.waitUntil(20_000) {
                vm.bills.value.any { it.id == billId && it.isActive }
            }
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(editedBillName))

            clickActionNearLabel(editedBillName, "Hapus tagihan")
            waitForText("Hapus tagihan?")
            composeRule.onNode(hasText("Hapus") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.billDao().getBill(created.id) == null }
            }
            billId = -1L
            assertTrue(runBlocking { db.billDao().getOccurrencesForBill(created.id).isEmpty() })
            composeRule.waitUntil(20_000) {
                vm.bills.value.none { it.id == created.id }
            }
        } finally {
            runBlocking {
                db.billDao().getBills()
                    .filter { it.name == billName || it.name == editedBillName || it.id == billId }
                    .forEach { db.billDao().deleteBill(it.id) }
                db.categoryDao().getById(categoryId)?.let { db.categoryDao().delete(it) }
            }
        }
    }

    @Test
    fun goalContributionHistoryExpandAndDeleteWithLinkedExpense() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val goalName = "000 Target Riwayat $suffix"
        val note = "ui-history-$suffix"
        val today = LocalDate.now()
        var goalId = -1L

        try {
            runBlocking {
                container.repository.ensureSeeded()
                val saved = container.repository.saveGoal(
                    goalId = null,
                    name = goalName,
                    targetAmount = 50_000L,
                    targetDate = null
                )
                assertTrue(saved is OpResult.Success)
                goalId = (saved as OpResult.Success).data
                val added = container.repository.addContribution(
                    goalId = goalId,
                    amount = 50_000L,
                    date = today,
                    note = note,
                    linkToExpense = true,
                    idempotencyKey = "ui-history-$suffix"
                )
                assertTrue(added is OpResult.Success)
            }
            val completedGoal = runBlocking { db.savingsDao().getGoal(goalId) }
            assertEquals(GoalStatus.COMPLETED, completedGoal?.status)
            val seededContribution = runBlocking { db.savingsDao().getContributions(goalId).single() }
            val contributionId = seededContribution.id
            val linkedTransactionId = seededContribution.linkedTransactionId
            assertNotNull(linkedTransactionId)

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    PlanScreen(vm = vm, tab = 1, onSelectTab = {})
                }
            }
            waitForText("Target tercapai")
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(goalName))
            waitForText(goalName)
            waitForText("Target ini sudah tercapai. Terima kasih sudah konsisten!")
            waitForText("Tercapai")

            clickTextNearLabel(goalName, "Riwayat kontribusi (1)")
            waitForText("Sembunyikan riwayat kontribusi")
            waitForText(note, substring = true)
            waitForText("tercatat sebagai pengeluaran", substring = true)

            clickActionNearLabel(goalName, "Hapus kontribusi")
            waitForText("Hapus kontribusi?")
            waitForText("Transaksi pengeluaran yang tertaut juga ikut dihapus.", substring = true)
            composeRule.onNode(hasText("Batal") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
            waitForTextGone("Hapus kontribusi?")
            assertNotNull(runBlocking { db.savingsDao().getContribution(contributionId) })
            assertNotNull(runBlocking { db.transactionDao().getById(linkedTransactionId!!) })
            assertEquals(GoalStatus.COMPLETED, runBlocking { db.savingsDao().getGoal(goalId) }?.status)

            clickActionNearLabel(goalName, "Hapus kontribusi")
            waitForText("Hapus kontribusi?")
            composeRule.onNode(hasText("Hapus") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
            waitForTextGone("Hapus kontribusi?")
            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.savingsDao().getContributions(goalId).isEmpty() &&
                        db.savingsDao().getGoal(goalId)?.status == GoalStatus.ACTIVE
                }
            }
            assertNull(runBlocking { db.transactionDao().getById(linkedTransactionId!!) })
            val reopened = runBlocking { db.savingsDao().getGoal(goalId) }
            assertEquals(GoalStatus.ACTIVE, reopened?.status)
            assertNull(reopened?.completedAt)
            composeRule.waitUntil(20_000) {
                vm.goals.value.any { it.id == goalId && it.status == GoalStatus.ACTIVE } &&
                    vm.contributions.value.none { it.goalId == goalId }
            }
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(goalName))
            waitForText("Belum ada kontribusi untuk target ini.")
            waitForText("Catat Kontribusi")
        } finally {
            runBlocking {
                db.savingsDao().getGoals()
                    .filter { it.name == goalName || it.id == goalId }
                    .forEach { goal ->
                        db.savingsDao().getContributions(goal.id).forEach { contribution ->
                            contribution.linkedTransactionId?.let { txId ->
                                db.transactionDao().getById(txId)?.let { db.transactionDao().deleteById(txId) }
                            }
                            db.savingsDao().deleteContribution(contribution.id)
                        }
                        db.savingsDao().deleteGoal(goal.id)
                    }
                db.transactionDao().getAll()
                    .filter { it.description == "Kontribusi tabungan: $goalName" }
                    .forEach { db.transactionDao().deleteById(it.id) }
            }
        }
    }

    @Test
    fun goalTargetAndContributionDatePickers_persistChosenDates() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val goalName = "000 Target Tanggal $suffix"
        val contributionNote = "ui-goal-date-$suffix"
        val today = LocalDate.now()
        val initialTarget = today.plusMonths(3)
        val chosenTarget = initialTarget.withDayOfMonth(if (initialTarget.dayOfMonth == 15) 16 else 15)
        val chosenContribution = today.withDayOfMonth(if (today.dayOfMonth == 1) 2 else 1)
        var goalId = -1L

        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    PlanScreen(vm = vm, tab = 1, onSelectTab = {})
                }
            }
            composeRule.onNodeWithText("Target", useUnmergedTree = true).performClick()
            waitForText("Buat Target Tabungan")
            composeRule.onNodeWithText("Nama target").performTextInput(goalName)
            composeRule.onNodeWithText("Jumlah target").performTextInput("200000")
            Espresso.closeSoftKeyboard()
            composeRule.onNode(isToggleable()).performScrollTo().performClick()
            waitForText(formatDateButton(initialTarget))
            composeRule.onNodeWithText("Ubah").performScrollTo().performClick()
            chooseDateInPicker("Tanggal target", chosenTarget)
            waitForText(formatDateButton(chosenTarget))
            composeRule.onNodeWithText("Buat Target").performScrollTo().performClick()
            waitForTextGone("Buat Target Tabungan")

            composeRule.waitUntil(20_000) {
                runBlocking { db.savingsDao().getGoals().any { it.name == goalName } }
            }
            val goal = runBlocking { db.savingsDao().getGoals().single { it.name == goalName } }
            goalId = goal.id
            assertEquals(chosenTarget, goal.targetDate)
            assertEquals(200_000L, goal.targetAmount)

            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(goalName))
            waitForText(goalName)
            waitForText("Target tanggal ${formatDateButton(chosenTarget)}")

            clickTextNearLabel(goalName, "Catat Kontribusi")
            waitForText("Simpan Kontribusi")
            waitForText(formatDateButton(today))
            composeRule.onNodeWithText("Nominal kontribusi").performTextInput("15000")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Ubah").performScrollTo().performClick()
            chooseDateInPicker("Tanggal kontribusi", chosenContribution)
            waitForText(formatDateButton(chosenContribution))
            composeRule.onNodeWithText("Catatan (opsional)").performScrollTo().performTextInput(contributionNote)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Kontribusi").performScrollTo().performClick()
            waitForTextGone("Simpan Kontribusi")

            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.savingsDao().getContributions(goalId).any { it.note == contributionNote }
                }
            }
            val contribution = runBlocking {
                db.savingsDao().getContributions(goalId).single { it.note == contributionNote }
            }
            assertEquals(chosenContribution, contribution.date)
            assertEquals(15_000L, contribution.amount)
            assertNull(contribution.linkedTransactionId)

            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(goalName))
            waitForText(goalName)
            clickTextNearLabel(goalName, "Riwayat kontribusi (1)")
            waitForText("${formatDateButton(chosenContribution)} · $contributionNote", substring = true)
        } finally {
            runBlocking {
                db.savingsDao().getGoals()
                    .filter { it.name == goalName || it.id == goalId }
                    .forEach { goal ->
                        db.savingsDao().getContributions(goal.id).forEach { contribution ->
                            contribution.linkedTransactionId?.let { txId ->
                                db.transactionDao().getById(txId)?.let { db.transactionDao().deleteById(txId) }
                            }
                            db.savingsDao().deleteContribution(contribution.id)
                        }
                        db.savingsDao().deleteGoal(goal.id)
                    }
            }
        }
    }

    @Test
    fun billStartEndAndPaymentDatePickers_persistChosenDates() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val billName = "000 Tagihan Tanggal $suffix"
        val today = LocalDate.now()
        val chosenStart = today.withDayOfMonth(if (today.dayOfMonth == 1) 2 else 1)
        val initialEnd = today.plusMonths(6)
        val chosenEnd = initialEnd.withDayOfMonth(if (initialEnd.dayOfMonth == 15) 16 else 15)
        val chosenPayment = today.withDayOfMonth(if (today.dayOfMonth == 1) 2 else 1)
        var billId = -1L

        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    PlanScreen(vm = vm, tab = 2, onSelectTab = {})
                }
            }
            clickBottomMostText("Tagihan")
            waitForText("Tambah Tagihan")
            waitForText(formatDateButton(today))
            composeRule.onNodeWithText("Ubah").performScrollTo().performClick()
            chooseDateInPicker("Tanggal mulai", chosenStart)
            waitForText(formatDateButton(chosenStart))
            composeRule.onNodeWithText("Nama tagihan").performScrollTo().performTextInput(billName)
            composeRule.onNodeWithText("Nominal tagihan").performScrollTo().performTextInput("45000")
            Espresso.closeSoftKeyboard()
            composeRule.onNode(hasText("Bulanan") and hasClickAction()).performScrollTo().performClick()
            composeRule.onNode(isToggleable()).performScrollTo().performClick()
            composeRule.onAllNodesWithText("Ubah").onLast().performScrollTo().performClick()
            chooseDateInPicker("Tanggal berakhir", chosenEnd)
            waitForText(formatDateButton(chosenEnd))
            composeRule.onNodeWithText("Simpan Tagihan").performScrollTo().performClick()
            waitForTextGone("Tambah Tagihan")

            composeRule.waitUntil(20_000) {
                vm.bills.value.any { it.name == billName }
            }
            val created = runBlocking { db.billDao().getBills().single { it.name == billName } }
            billId = created.id
            assertEquals(45_000L, created.amount)
            assertEquals(BillRecurrence.MONTHLY, created.recurrence)
            assertEquals(chosenStart, created.startDate)
            assertEquals(chosenEnd, created.endDate)
            assertTrue(created.isActive)

            val occurrences = runBlocking { db.billDao().getOccurrencesForBill(billId) }
            val expectedKeys = runBlocking {
                FinanceCore.occurrencePlan(created, today.minusMonths(2), today.plusMonths(3)).map { it.periodKey }
            }
            assertTrue(expectedKeys.isNotEmpty())
            assertEquals(expectedKeys, occurrences.map { it.periodKey })
            assertTrue(occurrences.all { !it.dueDate.isBefore(chosenStart) && !it.dueDate.isAfter(chosenEnd) })

            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(billName))
            waitForText(billName)
            clickTextNearLabel(billName, "Lunasi")
            waitForText("Tandai Tagihan Lunas")
            waitForText(formatDateButton(today))
            composeRule.onNodeWithText("Ubah").performClick()
            chooseDateInPicker("Tanggal pembayaran", chosenPayment)
            waitForText(formatDateButton(chosenPayment))
            composeRule.onNodeWithText("Tandai Lunas").performClick()
            waitForTextGone("Tandai Tagihan Lunas")

            composeRule.waitUntil(20_000) {
                runBlocking { db.billDao().getOccurrencesForBill(billId).any { it.status == BillStatus.PAID } }
            }
            val paid = runBlocking {
                db.billDao().getOccurrencesForBill(billId).single { it.status == BillStatus.PAID }
            }
            val transactionId = paid.transactionId
            assertNotNull(transactionId)
            val payment = runBlocking { db.transactionDao().getById(transactionId!!) }
            assertNotNull(payment)
            assertEquals(chosenPayment, payment?.date)
            assertEquals(45_000L, payment?.amount)
            assertEquals("Pembayaran tagihan $billName", payment?.description)
            assertEquals(paid.id, payment?.billOccurrenceId)
        } finally {
            runBlocking {
                db.billDao().getBills()
                    .filter { it.name == billName || it.id == billId }
                    .forEach { bill ->
                        db.billDao().getOccurrencesForBill(bill.id)
                            .filter { it.status == BillStatus.PAID }
                            .forEach { occurrence ->
                                occurrence.transactionId?.let { txId ->
                                    db.transactionDao().getById(txId)?.let { db.transactionDao().deleteById(txId) }
                                }
                                db.transactionDao().getByIdempotencyKey("bill-paid:${occurrence.id}")
                                    ?.let { db.transactionDao().deleteById(it.id) }
                            }
                        db.transactionDao().getAll()
                            .filter { it.description == "Pembayaran tagihan $billName" }
                            .forEach { db.transactionDao().deleteById(it.id) }
                        db.billDao().deleteBill(bill.id)
                    }
                db.transactionDao().getAll()
                    .filter { it.description == "Pembayaran tagihan $billName" }
                    .forEach { db.transactionDao().deleteById(it.id) }
            }
        }
    }
}
