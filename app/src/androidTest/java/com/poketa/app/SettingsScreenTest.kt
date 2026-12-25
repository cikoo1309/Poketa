package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.ApprovalStatus
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.SettingsScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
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

    private val sliderMatcher = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)

    private fun toggleForLabel(label: String): SemanticsNodeInteraction {
        composeRule.onNodeWithText(label).performScrollTo()
        val labelNode = composeRule.onNodeWithText(label).fetchSemanticsNode()
        val toggles = composeRule.onAllNodes(isToggleable())
        val nodes = toggles.fetchSemanticsNodes()
        val index = nodes.indexOfFirst {
            abs(it.boundsInRoot.center.y - labelNode.boundsInRoot.center.y) < 48f
        }
        assertTrue("No toggle found for $label", index >= 0)
        return toggles[index]
    }

    @Test
    fun soundToggleAndVolumeSlider_persistPreferences() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val prefs = app.container.preferences
        val original = runBlocking { prefs.current() }
        runBlocking {
            prefs.setSoundEnabled(true)
            prefs.setSoundVolume(0.4f)
        }
        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    SettingsScreen(
                        vm = vm,
                        onOpenCategories = {},
                        onOpenBackup = {},
                        onOpenModels = {},
                        onOpenMemory = {},
                        onOpenInsights = {},
                        onDataWiped = {}
                    )
                }
            }
            waitForText("Tampilan & efek")
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodes(sliderMatcher).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Kurangi animasi").performScrollTo()
            composeRule.onNode(sliderMatcher).performScrollTo()
                .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(0.25f) }
            composeRule.waitUntil(10_000) {
                runBlocking { abs(prefs.current().soundVolume - 0.25f) < 0.01f }
            }

            val soundSwitch = toggleForLabel("Efek suara")
            soundSwitch.performClick()
            composeRule.waitUntil(10_000) {
                runBlocking { !prefs.current().soundEnabled }
            }
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodes(sliderMatcher).fetchSemanticsNodes().isEmpty()
            }
            assertFalse(runBlocking { prefs.current().soundEnabled })

            toggleForLabel("Efek suara").performClick()
            composeRule.waitUntil(10_000) {
                runBlocking { prefs.current().soundEnabled }
            }
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodes(sliderMatcher).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNode(sliderMatcher).performScrollTo()
                .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(0.75f) }
            composeRule.waitUntil(10_000) {
                runBlocking { abs(prefs.current().soundVolume - 0.75f) < 0.01f }
            }
            assertTrue(runBlocking { prefs.current().soundEnabled })
        } finally {
            runBlocking {
                prefs.setSoundEnabled(original.soundEnabled)
                prefs.setSoundVolume(original.soundVolume)
            }
        }
    }

    @Test
    fun wipeAllDataConfirmation_cancelsThenClearsDataAndReseedsDefaults() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val repo = container.repository
        val prefs = container.preferences
        val suffix = System.nanoTime()
        val categoryName = "000 Hapus Kategori $suffix"
        val memoryId = "wipe-memory-$suffix"
        val proposalContent = "Usulan hapus $suffix"
        val today = LocalDate.now()
        val original = runBlocking { prefs.current() }
        var wiped = false
        var defaultCategoryCount = 0
        var categoryId = -1L
        var transactionId = -1L
        var budgetId = -1L
        var goalId = -1L
        var billId = -1L
        var proposalId = -1L

        runBlocking {
            repo.ensureSeeded()
            defaultCategoryCount = db.categoryDao().getAll().count { it.isDefault }
            val addedCategory = repo.addCategory(categoryName, CategoryKind.EXPENSE)
            assertTrue(addedCategory is OpResult.Success)
            categoryId = (addedCategory as OpResult.Success).data
            val addedTx = repo.addTransaction(
                type = TransactionType.EXPENSE,
                amount = 54_321L,
                categoryId = categoryId,
                date = today,
                description = "Wipe tx $suffix"
            )
            assertTrue(addedTx is OpResult.Success)
            transactionId = (addedTx as OpResult.Success).data
            val savedBudget = repo.saveBudget(categoryId, 750_000L, today.year, today.monthValue)
            assertTrue(savedBudget is OpResult.Success)
            budgetId = (savedBudget as OpResult.Success).data
            val savedGoal = repo.saveGoal(null, "Target hapus $suffix", 2_000_000L, today.plusDays(30))
            assertTrue(savedGoal is OpResult.Success)
            goalId = (savedGoal as OpResult.Success).data
            val savedBill = repo.saveBill(
                billId = null,
                name = "Tagihan hapus $suffix",
                amount = 123_000L,
                categoryId = categoryId,
                recurrence = BillRecurrence.MONTHLY,
                dueDayOfMonth = 15,
                startDate = today,
                endDate = null
            )
            assertTrue(savedBill is OpResult.Success)
            billId = (savedBill as OpResult.Success).data
            assertTrue(repo.setOpeningBalance(777_000L) is OpResult.Success)
            val contribution = repo.addContribution(
                goalId = goalId,
                amount = 100_000L,
                date = today,
                note = "Kontribusi hapus $suffix",
                linkToExpense = false
            )
            assertTrue(contribution is OpResult.Success)
            db.memoryDao().upsertItem(
                MemoryItemEntity(
                    id = memoryId,
                    type = MemoryType.FINANCIAL_FACT,
                    content = "Memori hapus $suffix",
                    state = MemoryState.CONFIRMED,
                    sourceType = MemorySourceType.USER_INPUT,
                    approvalStatus = ApprovalStatus.APPROVED
                )
            )
            proposalId = db.memoryDao().insertProposal(
                MemoryProposalEntity(
                    type = MemoryType.GOAL,
                    content = proposalContent,
                    reason = "Alasan hapus"
                )
            )
            prefs.setOnboardingCompleted(true)
            prefs.setSoundVolume(0.25f)
            prefs.setNotificationsEnabled(false)
            prefs.setAiBackend("local")
            prefs.setLastDigestEpochDay(99L)
            prefs.setLastInsightScanEpochMillis(123L)
        }

        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    SettingsScreen(
                        vm = vm,
                        onOpenCategories = {},
                        onOpenBackup = {},
                        onOpenModels = {},
                        onOpenMemory = {},
                        onOpenInsights = {},
                        onDataWiped = { wiped = true }
                    )
                }
            }
            waitForText("Pengaturan")
            val wipeButton = hasText("Hapus semua data") and hasClickAction()
            composeRule.onNode(wipeButton).performScrollTo().performClick()
            waitForText("Hapus semua data Poketa?")
            composeRule.waitUntil(20_000) {
                composeRule.onAllNodesWithText("Tindakan ini tidak dapat dibatalkan.", substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone("Hapus semua data Poketa?")
            assertFalse(wiped)
            assertNotNull(runBlocking { db.transactionDao().getById(transactionId) })
            assertNotNull(runBlocking { db.memoryDao().getItem(memoryId) })
            assertNotNull(runBlocking { db.memoryDao().getProposal(proposalId) })
            assertTrue(runBlocking { prefs.current().onboardingCompleted })

            composeRule.onNode(wipeButton).performScrollTo().performClick()
            waitForText("Hapus semua data Poketa?")
            composeRule.onNodeWithText("Ya, hapus semuanya").performClick()
            composeRule.waitUntil(30_000) { wiped }
            waitForTextGone("Hapus semua data Poketa?")

            runBlocking {
                assertEquals(0, db.transactionDao().count())
                assertTrue(db.budgetDao().getAll().isEmpty())
                assertTrue(db.savingsDao().getGoals().isEmpty())
                assertTrue(db.savingsDao().getAllContributions().isEmpty())
                assertTrue(db.billDao().getBills().isEmpty())
                assertTrue(db.billDao().getAllOccurrences().isEmpty())
                assertTrue(db.insightDao().getAll().isEmpty())
                assertTrue(db.memoryDao().getItems().isEmpty())
                assertTrue(db.memoryDao().getAllProposals().isEmpty())
                assertNull(db.categoryDao().getById(categoryId))
                val categories = db.categoryDao().getAll()
                assertEquals(defaultCategoryCount, categories.size)
                assertTrue(categories.all { it.isDefault })
                assertTrue(categories.any { it.name == "Makan & Minum" && it.kind == CategoryKind.EXPENSE })
                assertTrue(categories.any { it.name == "Gaji" && it.kind == CategoryKind.INCOME })
                val account = db.accountDao().get()
                assertNotNull(account)
                assertEquals("Dompet Utama", account?.name)
                assertEquals(0L, account?.openingBalance)
                assertEquals(MemoryPreferenceEntity(), db.memoryDao().getPreferences())

                val settings = prefs.current()
                assertFalse(settings.onboardingCompleted)
                assertTrue(settings.soundEnabled)
                assertEquals(0.7f, settings.soundVolume, 0.001f)
                assertTrue(settings.notificationsEnabled)
                assertEquals("auto", settings.aiBackend)
                assertEquals(0L, settings.lastDigestEpochDay)
                assertTrue(settings.lastInsightScanEpochMillis > 0L)
            }
        } finally {
            if (!wiped) {
                runBlocking {
                    if (billId > 0L) db.billDao().getBill(billId)?.let { db.billDao().deleteBill(billId) }
                    if (goalId > 0L) db.savingsDao().getGoal(goalId)?.let { db.savingsDao().deleteGoal(goalId) }
                    if (budgetId > 0L) db.budgetDao().deleteById(budgetId)
                    if (transactionId > 0L) db.transactionDao().deleteById(transactionId)
                    if (categoryId > 0L) db.categoryDao().getById(categoryId)?.let { db.categoryDao().delete(it) }
                    if (memoryId.isNotEmpty()) db.memoryDao().deleteItem(memoryId)
                    if (proposalId > 0L) {
                        db.openHelper.writableDatabase.execSQL("DELETE FROM memory_proposals WHERE id = $proposalId")
                    }
                    prefs.setOnboardingCompleted(original.onboardingCompleted)
                    prefs.setSoundVolume(original.soundVolume)
                    prefs.setNotificationsEnabled(original.notificationsEnabled)
                    prefs.setAiBackend(original.aiBackend)
                    prefs.setLastDigestEpochDay(original.lastDigestEpochDay)
                    prefs.setLastInsightScanEpochMillis(original.lastInsightScanEpochMillis)
                }
            }
        }
    }
}
