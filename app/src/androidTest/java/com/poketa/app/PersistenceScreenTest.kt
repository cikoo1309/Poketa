package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import com.poketa.app.ui.PoketaApp
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PersistenceScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun waitForText(text: String, substring: Boolean = false, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun savedStateRestoreWithFreshViewModel_keepsBackupRouteAndReloadsPersistedData() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val repo = container.repository
        val prefs = container.preferences
        val suffix = System.nanoTime()
        val categoryName = "Restart $suffix"
        val note = "restart-tx-$suffix"
        val originalVolume = runBlocking { prefs.current().soundVolume }
        val persistedVolume = if (abs(originalVolume - 0.35f) > 0.05f) 0.35f else 0.85f
        var categoryId = -1L
        var transactionId = -1L

        try {
            runBlocking {
                repo.ensureSeeded()
                val addedCategory = repo.addCategory(categoryName, CategoryKind.EXPENSE)
                assertTrue(addedCategory is OpResult.Success)
                categoryId = (addedCategory as OpResult.Success).data
                val addedTransaction = repo.addTransaction(
                    type = TransactionType.EXPENSE,
                    amount = 42_321L,
                    categoryId = categoryId,
                    date = LocalDate.now(),
                    description = note
                )
                assertTrue(addedTransaction is OpResult.Success)
                transactionId = (addedTransaction as OpResult.Success).data
                prefs.setSoundVolume(persistedVolume)
            }

            val originalVm = PoketaViewModel(app)
            var currentVm = originalVm
            val restorationTester = StateRestorationTester(composeRule)
            restorationTester.setContent {
                PoketaTheme {
                    PoketaApp(vm = currentVm, startOnboarding = false)
                }
            }
            waitForText("Ringkasan keuanganmu")
            composeRule.onNodeWithContentDescription("Pengaturan").performClick()
            waitForText("Pengaturan")
            composeRule.onNodeWithText("Cadangan & Pemulihan").performScrollTo().performClick()
            waitForText("Cadangan & Pemulihan")

            val restoredVm = PoketaViewModel(app)
            assertNotSame(originalVm, restoredVm)
            currentVm = restoredVm
            restorationTester.emulateSavedInstanceStateRestore()

            waitForText("Cadangan & Pemulihan")
            composeRule.waitUntil(20_000) {
                abs(restoredVm.settings.value.soundVolume - persistedVolume) < 0.001f &&
                    restoredVm.categories.value.any { it.id == categoryId && it.name == categoryName } &&
                    restoredVm.transactions.value.any { it.id == transactionId && it.description == note }
            }

            composeRule.onNodeWithContentDescription("Kembali").performClick()
            waitForText("Pengaturan")
            composeRule.onNodeWithContentDescription("Transaksi").performClick()
            composeRule.waitUntil(20_000) {
                composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNode(hasSetTextAction()).performTextInput(suffix.toString())
            Espresso.closeSoftKeyboard()
            waitForText(note, substring = true)
        } finally {
            runBlocking {
                if (transactionId != -1L) db.transactionDao().deleteById(transactionId)
                db.transactionDao().getAll()
                    .filter { it.description == note }
                    .forEach { db.transactionDao().deleteById(it.id) }
                if (categoryId != -1L) {
                    db.categoryDao().getById(categoryId)?.let { db.categoryDao().delete(it) }
                }
                prefs.setSoundVolume(originalVolume)
            }
        }
    }
}
