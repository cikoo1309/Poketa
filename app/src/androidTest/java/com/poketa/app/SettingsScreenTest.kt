package com.poketa.app

import android.Manifest
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.ApprovalStatus
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.Money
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
    fun notificationQuietHoursAndDisplayToggles_persistUserSettings() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val prefs = app.container.preferences
        val original = runBlocking { prefs.current() }
        runBlocking {
            prefs.setNotificationsEnabled(true)
            prefs.setImmediateDelivery(true)
            prefs.setDailyDigest(true)
            prefs.setBillAlerts(true)
            prefs.setBudgetAlerts(true)
            prefs.setSpendingChanges(true)
            prefs.setSavingsProgress(true)
            prefs.setPersonalInsights(true)
            prefs.setQuietHoursEnabled(true)
            prefs.setQuietStartHour(21)
            prefs.setQuietEndHour(8)
            prefs.setMaxDailyOrdinary(2)
            prefs.setCooldownMinutes(360)
            prefs.setHapticsEnabled(true)
            prefs.setReducedMotion(false)
            prefs.setSoundEnabled(true)
        }

        fun waitForPrefs(predicate: (com.poketa.app.data.prefs.UserSettings) -> Boolean) {
            composeRule.waitUntil(10_000) {
                runBlocking { predicate(prefs.current()) }
            }
            composeRule.waitForIdle()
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
            waitForText("Notifikasi")
            waitForText("21:00")
            waitForText("08:00")
            waitForText("2 per hari")
            waitForText("6 jam")

            composeRule.onNode(hasText("21:00") and hasClickAction())
                .performScrollTo().performClick()
            composeRule.onNode(hasText("20:00") and hasClickAction())
                .performScrollTo().performClick()
            waitForPrefs { it.quietStartHour == 20 }
            waitForText("20:00")

            composeRule.onNode(hasText("08:00") and hasClickAction())
                .performScrollTo().performClick()
            composeRule.onNode(hasText("06:00") and hasClickAction())
                .performScrollTo().performClick()
            waitForPrefs { it.quietEndHour == 6 }
            waitForText("06:00")

            composeRule.onNode(hasText("2 per hari") and hasClickAction())
                .performScrollTo().performClick()
            composeRule.onNode(hasText("4 per hari") and hasClickAction()).performClick()
            waitForPrefs { it.maxDailyOrdinary == 4 }
            waitForText("4 per hari")

            composeRule.onNode(hasText("6 jam") and hasClickAction())
                .performScrollTo().performClick()
            composeRule.onNode(hasText("15 menit") and hasClickAction()).performClick()
            waitForPrefs { it.cooldownMinutes == 15 }
            waitForText("15 menit")

            toggleForLabel("Pengiriman langsung").assertIsOn().performClick()
            waitForPrefs { !it.immediateDelivery }
            toggleForLabel("Ringkasan harian").assertIsOn().performClick()
            waitForPrefs { !it.dailyDigest }
            toggleForLabel("Tagihan & jatuh tempo").assertIsOn().performClick()
            waitForPrefs { !it.billAlerts }
            toggleForLabel("Anggaran").assertIsOn().performClick()
            waitForPrefs { !it.budgetAlerts }
            toggleForLabel("Perubahan pengeluaran").assertIsOn().performClick()
            waitForPrefs { !it.spendingChanges }
            toggleForLabel("Progres tabungan").assertIsOn().performClick()
            waitForPrefs { !it.savingsProgress }
            toggleForLabel("Wawasan personal").assertIsOn().performClick()
            waitForPrefs { !it.personalInsights }

            toggleForLabel("Jam tenang").assertIsOn().performClick()
            waitForPrefs { !it.quietHoursEnabled }
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Mulai").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithText("Selesai").fetchSemanticsNodes().isEmpty()
            }
            toggleForLabel("Jam tenang").assertIsOff().performClick()
            waitForPrefs { it.quietHoursEnabled }
            waitForText("Mulai")
            waitForText("20:00")
            waitForText("06:00")

            toggleForLabel("Aktifkan notifikasi").assertIsOn().performClick()
            waitForPrefs { !it.notificationsEnabled }
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Pengiriman langsung").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithText("Ringkasan harian").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithText("Jam tenang").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithText("Mulai").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithText("Batas notifikasi biasa per hari").fetchSemanticsNodes().isEmpty()
            }
            toggleForLabel("Aktifkan notifikasi").assertIsOff().performClick()
            waitForPrefs { it.notificationsEnabled }
            waitForText("Pengiriman langsung")
            toggleForLabel("Pengiriman langsung").assertIsOff()
            toggleForLabel("Ringkasan harian").assertIsOff()
            toggleForLabel("Jam tenang").assertIsOn()
            waitForText("20:00")
            waitForText("06:00")

            toggleForLabel("Getaran").assertIsOn().performClick()
            waitForPrefs { !it.hapticsEnabled }
            toggleForLabel("Kurangi animasi").assertIsOff().performClick()
            waitForPrefs { it.reducedMotion }
            toggleForLabel("Kurangi animasi").assertIsOn()

            runBlocking {
                val saved = prefs.current()
                assertTrue(saved.notificationsEnabled)
                assertFalse(saved.immediateDelivery)
                assertFalse(saved.dailyDigest)
                assertFalse(saved.billAlerts)
                assertFalse(saved.budgetAlerts)
                assertFalse(saved.spendingChanges)
                assertFalse(saved.savingsProgress)
                assertFalse(saved.personalInsights)
                assertTrue(saved.quietHoursEnabled)
                assertEquals(20, saved.quietStartHour)
                assertEquals(6, saved.quietEndHour)
                assertEquals(4, saved.maxDailyOrdinary)
                assertEquals(15, saved.cooldownMinutes)
                assertFalse(saved.hapticsEnabled)
                assertTrue(saved.reducedMotion)
            }
        } finally {
            runBlocking {
                prefs.setNotificationsEnabled(original.notificationsEnabled)
                prefs.setImmediateDelivery(original.immediateDelivery)
                prefs.setDailyDigest(original.dailyDigest)
                prefs.setBillAlerts(original.billAlerts)
                prefs.setBudgetAlerts(original.budgetAlerts)
                prefs.setSpendingChanges(original.spendingChanges)
                prefs.setSavingsProgress(original.savingsProgress)
                prefs.setPersonalInsights(original.personalInsights)
                prefs.setQuietHoursEnabled(original.quietHoursEnabled)
                prefs.setQuietStartHour(original.quietStartHour)
                prefs.setQuietEndHour(original.quietEndHour)
                prefs.setMaxDailyOrdinary(original.maxDailyOrdinary)
                prefs.setCooldownMinutes(original.cooldownMinutes)
                prefs.setHapticsEnabled(original.hapticsEnabled)
                prefs.setReducedMotion(original.reducedMotion)
                prefs.setSoundEnabled(original.soundEnabled)
            }
        }
    }

    @Test
    fun openingBalanceSheet_cancelThenSaveUpdatesAccountAndDisplayedBalances() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val repo = container.repository
        val initialOpening = 1_250_000L
        val attemptedOpening = 9_999_999L
        val savedOpening = 2_750_000L
        val expenseAmount = 125_000L
        var originalAccount: AccountEntity? = null
        var originalMemoryPreferences: MemoryPreferenceEntity? = null
        var transactionId = -1L
        var transactions: List<TransactionEntity> = emptyList()

        runBlocking {
            repo.ensureSeeded()
            originalAccount = db.accountDao().get()
            assertNotNull(originalAccount)
            val memoryPreferences = db.memoryDao().getPreferences() ?: MemoryPreferenceEntity()
            originalMemoryPreferences = memoryPreferences
            db.memoryDao().upsertPreferences(memoryPreferences.copy(autoCaptureAppEvents = false))
            db.accountDao().upsert(originalAccount!!.copy(openingBalance = initialOpening))
            val categoryId = db.categoryDao().getAll().first { it.kind == CategoryKind.EXPENSE }.id
            val added = repo.addTransaction(
                type = TransactionType.EXPENSE,
                amount = expenseAmount,
                categoryId = categoryId,
                date = LocalDate.now(),
                description = "Opening balance test ${System.nanoTime()}"
            )
            assertTrue(added is OpResult.Success)
            transactionId = (added as OpResult.Success).data
            transactions = db.transactionDao().getAll()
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
            waitForText("Saldo awal")
            val initialActual = FinanceCore.actualBalance(initialOpening, transactions)
            waitForText("Saldo aktual saat ini ${Money.format(initialActual)}")

            composeRule.onNodeWithText("Ubah").performClick()
            waitForText("Ubah Saldo Awal")
            composeRule.onNode(hasSetTextAction()).performTextReplacement(attemptedOpening.toString())
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone("Ubah Saldo Awal")
            composeRule.waitForIdle()
            assertEquals(initialOpening, runBlocking { db.accountDao().get()?.openingBalance })
            waitForText("Saldo aktual saat ini ${Money.format(initialActual)}")

            composeRule.onNodeWithText("Ubah").performClick()
            waitForText("Ubah Saldo Awal")
            val reopenedValue = composeRule.onNode(hasSetTextAction()).fetchSemanticsNode()
                .config[SemanticsProperties.EditableText].text
            assertEquals(initialOpening.toString(), reopenedValue)
            composeRule.onNodeWithText("Batal").performClick()

            composeRule.onNodeWithText("Ubah").performClick()
            waitForText("Ubah Saldo Awal")
            composeRule.onNode(hasSetTextAction()).performTextReplacement(savedOpening.toString())
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan Saldo Awal").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { db.accountDao().get()?.openingBalance == savedOpening }
            }
            waitForTextGone("Ubah Saldo Awal")
            val savedActual = FinanceCore.actualBalance(savedOpening, transactions)
            waitForText("Saldo aktual saat ini ${Money.format(savedActual)}")
            assertTrue(
                composeRule.onAllNodesWithText(Money.format(savedOpening)).fetchSemanticsNodes().isNotEmpty()
            )
        } finally {
            runBlocking {
                if (transactionId > 0L) db.transactionDao().deleteById(transactionId)
                originalAccount?.let { db.accountDao().upsert(it) }
                originalMemoryPreferences?.let { db.memoryDao().upsertPreferences(it) }
            }
        }
    }

    @Test
    fun settingsNavigationRows_invokeMatchingCallbacks() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val opened = mutableListOf<String>()
        var wiped = false
        val vm = PoketaViewModel(app)
        composeRule.setContent {
            PoketaTheme {
                SettingsScreen(
                    vm = vm,
                    onOpenCategories = { opened += "categories" },
                    onOpenBackup = { opened += "backup" },
                    onOpenModels = { opened += "models" },
                    onOpenMemory = { opened += "memory" },
                    onOpenInsights = { opened += "insights" },
                    onDataWiped = { wiped = true }
                )
            }
        }
        waitForText("Model AI lokal")

        val rows = listOf(
            "Model AI lokal" to "models",
            "Pusat Memori" to "memory",
            "Wawasan" to "insights",
            "Kategori" to "categories",
            "Cadangan & Pemulihan" to "backup"
        )
        rows.forEach { (title, route) ->
            composeRule.onNode(hasText(title) and hasClickAction())
                .performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(rows.takeWhile { it.second != route }.map { it.second } + route, opened)
        }
        assertFalse(wiped)
    }

    private class DeniedNotificationsContext(base: android.content.Context) : ContextWrapper(base) {
        override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
            if (permission == Manifest.permission.POST_NOTIFICATIONS) {
                PackageManager.PERMISSION_DENIED
            } else {
                super.checkPermission(permission, pid, uid)
            }

        override fun checkSelfPermission(permission: String): Int =
            if (permission == Manifest.permission.POST_NOTIFICATIONS) {
                PackageManager.PERMISSION_DENIED
            } else {
                super.checkSelfPermission(permission)
            }
    }

    @Test
    fun notificationPermissionRequest_deniedThenGrantedUpdatesBannerAndPill() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val prefs = app.container.preferences
        val original = runBlocking { prefs.current() }
        runBlocking { prefs.setNotificationsEnabled(true) }

        var permissionResult = false
        val requestedPermissions = mutableListOf<String>()
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?
            ) {
                requestedPermissions += input as String
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, permissionResult as O)
            }
        }
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
        val context = DeniedNotificationsContext(app)

        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalContext provides context,
                    LocalActivityResultRegistryOwner provides owner
                ) {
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
            }
            waitForText("Notifikasi")
            waitForText("Izinkan notifikasi")
            composeRule.onNodeWithText("Izinkan notifikasi").performScrollTo().performClick()
            composeRule.waitUntil(10_000) { requestedPermissions.size == 1 }
            composeRule.onNodeWithText("Izinkan notifikasi").assertIsDisplayed()
            assertTrue(
                composeRule.onAllNodesWithText("Izin notifikasi aktif")
                    .fetchSemanticsNodes().isEmpty()
            )

            permissionResult = true
            composeRule.onNodeWithText("Izinkan notifikasi").performScrollTo().performClick()
            composeRule.waitUntil(10_000) { requestedPermissions.size == 2 }
            waitForText("Izin notifikasi aktif")
            waitForTextGone("Izinkan notifikasi")
            assertEquals(
                listOf(
                    Manifest.permission.POST_NOTIFICATIONS,
                    Manifest.permission.POST_NOTIFICATIONS
                ),
                requestedPermissions
            )
        } finally {
            runBlocking { prefs.setNotificationsEnabled(original.notificationsEnabled) }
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
