package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.util.OpResult
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.TransactionsScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
            composeRule.onNodeWithText("Catat", useUnmergedTree = true).performClick()
            waitForText("Catat Transaksi")

            composeRule.onNodeWithText("Nominal").performTextInput("12345")
            composeRule.onNodeWithText("Pilih kategori").performClick()
            waitForText(categoryName)
            composeRule.onNodeWithText(categoryName).performClick()
            composeRule.onNodeWithText("Catatan (opsional)").performTextInput(note)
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
}
