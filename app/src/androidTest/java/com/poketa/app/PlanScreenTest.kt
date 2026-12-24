package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import com.poketa.app.ui.PoketaViewModel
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
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PlanScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun waitForText(text: String, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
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
}
