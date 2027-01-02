package com.poketa.app

import android.icu.text.DateFormat
import android.icu.text.DisplayContext
import android.icu.util.TimeZone
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.formatDateButton
import com.poketa.app.ui.screens.TransactionsScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class TransactionsScreenTest {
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

    private fun pickerDateDescription(date: LocalDate): String {
        val formatter = DateFormat.getInstanceForSkeleton("yMMMMEEEEd", Locale.getDefault())
        formatter.setContext(DisplayContext.CAPITALIZATION_FOR_STANDALONE)
        formatter.timeZone = TimeZone.GMT_ZONE
        return formatter.format(Date(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()))
    }

    @Test
    fun transactionCrudAndRapidDoubleTap_saveOnceEditAndDelete() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val note = "ui-tx-$suffix"
        val editedNote = "$note-edit"
        val categoryName = "Uji UI $suffix"
        lateinit var vm: PoketaViewModel
        var categoryId = -1L
        var transactionId: Long? = null

        runBlocking {
            container.repository.ensureSeeded()
            val added = container.repository.addCategory(categoryName, CategoryKind.EXPENSE)
            assertTrue(added is OpResult.Success)
            categoryId = (added as OpResult.Success).data
        }
        try {
            vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    TransactionsScreen(vm)
                }
            }
            waitForText("Transaksi")
            composeRule.onNodeWithContentDescription("Tambah transaksi").performClick()
            waitForText("Catat Transaksi")

            composeRule.onNodeWithText("Nominal").performTextInput("12345")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Pilih kategori").performClick()
            waitForText(categoryName)
            composeRule.onNodeWithText(categoryName).performClick()
            composeRule.onNodeWithText("Catatan (opsional)").performTextInput(note)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Transaksi").performScrollTo().performTouchInput {
                click()
                click()
            }

            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.transactionDao().getAll().count { it.description == note } == 1
                }
            }
            waitForTextGone("Catat Transaksi")
            val saved = runBlocking { db.transactionDao().getAll().single { it.description == note } }
            transactionId = saved.id
            assertEquals(12_345L, saved.amount)
            assertEquals(categoryId, saved.categoryId)
            assertEquals(1, runBlocking { db.transactionDao().getAll().count { it.description == note } })

            waitForText(note, substring = true)
            composeRule.onNodeWithText(note, substring = true).performClick()
            waitForText("Ubah Transaksi")
            composeRule.onNodeWithText("12345").performTextClearance()
            composeRule.onNodeWithText("Nominal").performTextInput("54321")
            composeRule.onNodeWithText(note).performTextClearance()
            composeRule.onNodeWithText("Catatan (opsional)").performTextInput(editedNote)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Perubahan").performScrollTo().performClick()

            composeRule.waitUntil(20_000) {
                runBlocking {
                    val updated = db.transactionDao().getById(saved.id)
                    updated?.amount == 54_321L && updated.description == editedNote
                }
            }
            waitForTextGone("Ubah Transaksi")
            val updated = runBlocking { db.transactionDao().getById(saved.id) }
            assertEquals(54_321L, updated?.amount)
            assertEquals(editedNote, updated?.description)

            waitForText(editedNote, substring = true)
            composeRule.onNodeWithText(editedNote, substring = true).performClick()
            waitForText("Ubah Transaksi")
            composeRule.onNodeWithContentDescription("Hapus transaksi").performClick()
            waitForText("Hapus transaksi?")
            composeRule.onNodeWithText("Hapus").performClick()

            composeRule.waitUntil(20_000) {
                runBlocking { db.transactionDao().getById(saved.id) == null }
            }
            transactionId = null
            waitForTextGone("Ubah Transaksi")
            assertTrue(
                composeRule.onAllNodesWithText(editedNote, substring = true)
                    .fetchSemanticsNodes().isEmpty()
            )
            assertNull(runBlocking { db.transactionDao().getById(saved.id) })
        } finally {
            transactionId?.let { id -> runBlocking { db.transactionDao().deleteById(id) } }
            runBlocking {
                db.transactionDao().getAll()
                    .filter { it.description == note || it.description == editedNote }
                    .forEach { db.transactionDao().deleteById(it.id) }
                db.categoryDao().getById(categoryId)?.let { db.categoryDao().delete(it) }
            }
        }
    }

    @Test
    fun transactionDatePickerSelectionAndCancel_persistChosenDateAndKeepDateOnCancel() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val note = "ui-date-$suffix"
        val categoryName = "Uji Tanggal $suffix"
        val today = LocalDate.now()
        val chosenDay = if (today.dayOfMonth == 1) 2 else 1
        val chosenDate = today.withDayOfMonth(chosenDay)
        val todayLabel = formatDateButton(today)
        val chosenLabel = formatDateButton(chosenDate)
        val chosenDayLabel = pickerDateDescription(chosenDate)
        var categoryId = -1L
        var transactionId: Long? = null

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
                    TransactionsScreen(vm)
                }
            }
            waitForText("Transaksi")
            composeRule.onNodeWithContentDescription("Tambah transaksi").performClick()
            waitForText("Catat Transaksi")
            waitForText(todayLabel)

            fun openDatePicker() {
                composeRule.onNodeWithText("Ubah").performClick()
                waitForText("Tanggal transaksi")
                waitForText("Pilih")
            }

            fun cancelDatePicker() {
                val pilih = composeRule.onNode(hasText("Pilih") and hasClickAction()).fetchSemanticsNode()
                val batalMatcher = hasText("Batal") and hasClickAction() and hasAnyAncestor(isDialog())
                val batalNodes = composeRule.onAllNodes(batalMatcher).fetchSemanticsNodes()
                val nearest = batalNodes.indices.minBy {
                    abs(batalNodes[it].boundsInRoot.center.y - pilih.boundsInRoot.center.y)
                }
                composeRule.onAllNodes(batalMatcher)[nearest].performClick()
                waitForTextGone("Pilih")
            }

            openDatePicker()
            cancelDatePicker()
            waitForText(todayLabel)

            openDatePicker()
            composeRule.onNode(hasText(chosenDayLabel) and hasClickAction()).performClick()
            composeRule.onNodeWithText("Pilih").performClick()
            waitForTextGone("Pilih")
            waitForText(chosenLabel)

            composeRule.onNodeWithText("Nominal").performTextInput("23456")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Pilih kategori").performClick()
            waitForText(categoryName)
            composeRule.onNodeWithText(categoryName).performClick()
            composeRule.onNodeWithText("Catatan (opsional)").performTextInput(note)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Transaksi").performScrollTo().performClick()

            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.transactionDao().getAll().any { it.description == note && it.date == chosenDate }
                }
            }
            waitForTextGone("Catat Transaksi")
            val saved = runBlocking { db.transactionDao().getAll().single { it.description == note } }
            transactionId = saved.id
            assertEquals(chosenDate, saved.date)
            assertEquals(23_456L, saved.amount)
            assertEquals(categoryId, saved.categoryId)

            waitForText(note, substring = true)
            composeRule.onNodeWithText(note, substring = true).performClick()
            waitForText("Ubah Transaksi")
            waitForText(chosenLabel)
            openDatePicker()
            cancelDatePicker()
            waitForText(chosenLabel)
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone("Ubah Transaksi")
            assertEquals(chosenDate, runBlocking { db.transactionDao().getById(saved.id)?.date })
        } finally {
            runBlocking {
                transactionId?.let { id -> db.transactionDao().deleteById(id) }
                db.transactionDao().getAll()
                    .filter { it.description == note }
                    .forEach { db.transactionDao().deleteById(it.id) }
                if (categoryId != -1L) db.categoryDao().getById(categoryId)?.let { db.categoryDao().delete(it) }
            }
        }
    }

    @Test
    fun searchAndTypeFilters_showOnlyMatchingTransactionsAndEmptyState() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val expenseCategoryName = "Cari Keluar $suffix"
        val incomeCategoryName = "Cari Masuk $suffix"
        val alpha = "alpha-$suffix"
        val beta = "beta-$suffix"
        val gamma = "gamma-$suffix"
        val missing = "tidak-ada-$suffix"
        var expenseCategoryId = -1L
        var incomeCategoryId = -1L
        val transactionIds = mutableListOf<Long>()

        try {
            runBlocking {
                container.repository.ensureSeeded()
                val expenseCategory = container.repository.addCategory(expenseCategoryName, CategoryKind.EXPENSE)
                assertTrue(expenseCategory is OpResult.Success)
                expenseCategoryId = (expenseCategory as OpResult.Success).data
                val incomeCategory = container.repository.addCategory(incomeCategoryName, CategoryKind.INCOME)
                assertTrue(incomeCategory is OpResult.Success)
                incomeCategoryId = (incomeCategory as OpResult.Success).data

                val addedExpense = container.repository.addTransaction(
                    type = TransactionType.EXPENSE,
                    amount = 11_111L,
                    categoryId = expenseCategoryId,
                    date = LocalDate.now(),
                    description = alpha,
                    idempotencyKey = "ui-filter-expense-$suffix"
                )
                assertTrue(addedExpense is OpResult.Success)
                transactionIds += (addedExpense as OpResult.Success).data
                val addedIncome = container.repository.addTransaction(
                    type = TransactionType.INCOME,
                    amount = 22_222L,
                    categoryId = incomeCategoryId,
                    date = LocalDate.now(),
                    description = beta,
                    idempotencyKey = "ui-filter-income-$suffix"
                )
                assertTrue(addedIncome is OpResult.Success)
                transactionIds += (addedIncome as OpResult.Success).data
                val addedRefund = container.repository.addTransaction(
                    type = TransactionType.REFUND,
                    amount = 3_333L,
                    categoryId = expenseCategoryId,
                    date = LocalDate.now(),
                    description = gamma,
                    idempotencyKey = "ui-filter-refund-$suffix"
                )
                assertTrue(addedRefund is OpResult.Success)
                transactionIds += (addedRefund as OpResult.Success).data
            }

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    TransactionsScreen(vm)
                }
            }
            waitForText("Transaksi")
            composeRule.waitUntil(20_000) {
                composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNode(hasSetTextAction()).performTextInput(suffix.toString())
            Espresso.closeSoftKeyboard()
            waitForText(alpha, substring = true)
            waitForText(beta, substring = true)
            waitForText(gamma, substring = true)

            fun clickFilter(label: String) {
                composeRule.onNode(hasText(label) and hasClickAction()).performClick()
            }

            clickFilter("Masuk")
            waitForText(beta, substring = true)
            assertTrue(composeRule.onAllNodesWithText(alpha, substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithText(gamma, substring = true).fetchSemanticsNodes().isEmpty())

            clickFilter("Refund")
            waitForText(gamma, substring = true)
            assertTrue(composeRule.onAllNodesWithText(alpha, substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithText(beta, substring = true).fetchSemanticsNodes().isEmpty())

            clickFilter("Keluar")
            waitForText(alpha, substring = true)
            assertTrue(composeRule.onAllNodesWithText(beta, substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithText(gamma, substring = true).fetchSemanticsNodes().isEmpty())

            clickFilter("Semua")
            waitForText(alpha, substring = true)
            waitForText(beta, substring = true)
            waitForText(gamma, substring = true)

            composeRule.onNode(hasSetTextAction()).performTextClearance()
            composeRule.onNode(hasSetTextAction()).performTextInput(missing)
            waitForText("Tidak ada yang cocok")
            waitForText("Coba ubah kata kunci pencarian atau filter jenis transaksi.")
            assertTrue(composeRule.onAllNodesWithText(alpha, substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithText(beta, substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithText(gamma, substring = true).fetchSemanticsNodes().isEmpty())

            composeRule.onNode(hasSetTextAction()).performTextClearance()
            composeRule.onNode(hasSetTextAction()).performTextInput(expenseCategoryName)
            Espresso.closeSoftKeyboard()
            waitForText(alpha, substring = true)
            waitForText(gamma, substring = true)
            assertTrue(composeRule.onAllNodesWithText(beta, substring = true).fetchSemanticsNodes().isEmpty())
        } finally {
            runBlocking {
                transactionIds.forEach { id -> db.transactionDao().deleteById(id) }
                db.transactionDao().getAll()
                    .filter { it.description in setOf(alpha, beta, gamma) }
                    .forEach { db.transactionDao().deleteById(it.id) }
                listOf(expenseCategoryId, incomeCategoryId).forEach { id ->
                    if (id != -1L) db.categoryDao().getById(id)?.let { db.categoryDao().delete(it) }
                }
            }
        }
    }
}
