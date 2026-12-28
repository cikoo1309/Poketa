package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.CategoriesScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class CategoriesScreenTest {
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

    private fun clickDeleteNearLabel(label: String) {
        val labels = composeRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("No label $label", labels.isNotEmpty())
        val labelNode = labels.first()
        val actions = composeRule.onAllNodesWithContentDescription("Hapus kategori", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("No delete action near $label", actions.isNotEmpty())
        val index = actions.indices.minBy {
            abs(actions[it].boundsInRoot.center.y - labelNode.boundsInRoot.center.y)
        }
        composeRule.onAllNodesWithContentDescription("Hapus kategori", useUnmergedTree = true)[index].performClick()
    }

    @Test
    fun categoryTabsAddAndDeleteFlows_workThroughRealScreen() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val suffix = System.nanoTime()
        val expenseName = "000 Kategori Keluar $suffix"
        val incomeName = "000 Kategori Masuk $suffix"
        var backClicks = 0
        var expenseId = -1L
        var incomeId = -1L

        try {
            runBlocking { container.repository.ensureSeeded() }
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    CategoriesScreen(vm = vm, onBack = { backClicks++ })
                }
            }
            waitForText("Kategori")
            waitForText("Makan & Minum")
            val defaultLabel = composeRule.onAllNodesWithText("Makan & Minum", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .first()
            assertTrue(
                "Default category should not expose delete",
                composeRule.onAllNodesWithContentDescription("Hapus kategori", useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .none { abs(it.boundsInRoot.center.y - defaultLabel.boundsInRoot.center.y) < 48f }
            )

            clickBottomMostText("Kategori")
            waitForText("Tambah Kategori Pengeluaran")
            composeRule.onNodeWithText("Nama kategori").performTextInput(expenseName)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Kategori").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.categoryDao().getByKind(CategoryKind.EXPENSE).any { it.name == expenseName }
                }
            }
            expenseId = runBlocking {
                db.categoryDao().getByKind(CategoryKind.EXPENSE).single { it.name == expenseName }.id
            }
            waitForTextGone("Tambah Kategori Pengeluaran")
            composeRule.waitUntil(20_000) {
                vm.categories.value.any { it.name == expenseName }
            }
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(expenseName))
            waitForText(expenseName)
            val addedExpense = runBlocking { db.categoryDao().getById(expenseId) }
            assertNotNull(addedExpense)
            assertFalse(addedExpense!!.isDefault)
            assertEquals(CategoryKind.EXPENSE, addedExpense.kind)
            assertTrue(composeRule.onAllNodesWithText("Kustom").fetchSemanticsNodes().isNotEmpty())

            composeRule.onNode(hasText("Pemasukan") and hasClickAction()).performClick()
            waitForTextGone(expenseName)
            clickBottomMostText("Kategori")
            waitForText("Tambah Kategori Pemasukan")
            composeRule.onNodeWithText("Nama kategori").performTextInput(incomeName)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Kategori").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking {
                    db.categoryDao().getByKind(CategoryKind.INCOME).any { it.name == incomeName }
                }
            }
            incomeId = runBlocking {
                db.categoryDao().getByKind(CategoryKind.INCOME).single { it.name == incomeName }.id
            }
            waitForTextGone("Tambah Kategori Pemasukan")
            composeRule.waitUntil(20_000) {
                vm.categories.value.any { it.name == incomeName }
            }
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(incomeName))
            waitForText(incomeName)
            val addedIncome = runBlocking { db.categoryDao().getById(incomeId) }
            assertNotNull(addedIncome)
            assertFalse(addedIncome!!.isDefault)
            assertEquals(CategoryKind.INCOME, addedIncome.kind)
            assertTrue(
                composeRule.onAllNodesWithText(expenseName, useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()
            )

            composeRule.onNode(hasText("Pengeluaran") and hasClickAction()).performClick()
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(expenseName))
            waitForText(expenseName)
            assertTrue(
                composeRule.onAllNodesWithText(incomeName, useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()
            )

            clickDeleteNearLabel(expenseName)
            waitForText("Hapus kategori \"$expenseName\"?")
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone("Hapus kategori \"$expenseName\"?")
            assertNotNull(runBlocking { db.categoryDao().getById(expenseId) })

            clickDeleteNearLabel(expenseName)
            waitForText("Hapus kategori \"$expenseName\"?")
            composeRule.onNodeWithText("Hapus").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.categoryDao().getById(expenseId) == null }
            }
            expenseId = -1L
            waitForTextGone(expenseName)

            composeRule.onNode(hasText("Pemasukan") and hasClickAction()).performClick()
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(incomeName))
            waitForText(incomeName)
            clickDeleteNearLabel(incomeName)
            waitForText("Hapus kategori \"$incomeName\"?")
            composeRule.onNodeWithText("Hapus").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.categoryDao().getById(incomeId) == null }
            }
            incomeId = -1L
            waitForTextGone(incomeName)

            composeRule.onNodeWithContentDescription("Kembali").performClick()
            assertEquals(1, backClicks)
        } finally {
            runBlocking {
                listOf(expenseName, incomeName).forEach { name ->
                    db.categoryDao().getAll()
                        .filter { it.name == name }
                        .forEach { db.categoryDao().delete(it) }
                }
                if (expenseId != -1L) db.categoryDao().getById(expenseId)?.let { db.categoryDao().delete(it) }
                if (incomeId != -1L) db.categoryDao().getById(incomeId)?.let { db.categoryDao().delete(it) }
            }
        }
    }
}
