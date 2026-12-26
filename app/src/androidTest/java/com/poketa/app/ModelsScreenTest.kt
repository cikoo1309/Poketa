package com.poketa.app

import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.ai.ModelCatalog
import com.poketa.app.ai.ModelSpec
import com.poketa.app.data.prefs.UserPreferences
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.ModelsScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.RandomAccessFile

@RunWith(AndroidJUnit4::class)
class ModelsScreenTest {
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

    private fun scrollTo(matcher: androidx.compose.ui.test.SemanticsMatcher) {
        composeRule.onNode(hasScrollAction()).performScrollToNode(matcher)
        composeRule.waitForIdle()
    }

    private fun waitForPrefs(prefs: UserPreferences, predicate: (com.poketa.app.data.prefs.UserSettings) -> Boolean) {
        composeRule.waitUntil(10_000) {
            runBlocking { predicate(prefs.current()) }
        }
        composeRule.waitForIdle()
    }

    private fun createSparseModelFile(file: File, spec: ModelSpec) {
        file.parentFile?.mkdirs()
        RandomAccessFile(file, "rw").use { it.setLength(spec.sizeBytes) }
        assertTrue(file.isFile)
        assertTrue(file.length() == spec.sizeBytes)
    }

    private fun metaLine(app: PoketaApplication, spec: ModelSpec): String =
        "${Formatter.formatShortFileSize(app, spec.sizeBytes)} · min. RAM ${spec.minRamGb} GB · konteks ${spec.contextTokens} token"

    private fun lowRamWarning(totalRam: Int, spec: ModelSpec): String =
        "RAM perangkatmu ± $totalRam GB, di bawah anjuran ${spec.minRamGb} GB. Bisa dicoba, tetapi mungkin lambat atau gagal dimuat."

    @Test
    fun modelCards_ramWarnings_andEngineSelection_workThroughRealScreen() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val prefs = container.preferences
        val spec = ModelCatalog.QWEN_06_4BIT
        val installedFile = container.modelManager.fileFor(spec)
        val backupFile = File(installedFile.parentFile, installedFile.name + ".d075-test-backup")
        backupFile.delete()
        val hadOriginalFile = installedFile.exists()
        if (hadOriginalFile) assertTrue(installedFile.renameTo(backupFile))
        val originalSettings = runBlocking { prefs.current() }

        try {
            createSparseModelFile(installedFile, spec)
            runBlocking { prefs.setAiBackend("local") }
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    ModelsScreen(vm = vm, onBack = {})
                }
            }

            waitForText("Model AI Lokal")
            waitForText("100% di perangkat")
            val totalRam = container.modelManager.totalRamGb()
            waitForText("± $totalRam GB")
            waitForText("Mesin jawaban aktif")
            waitForText("Mesin lokal deterministik")

            for (model in ModelCatalog.ALL) {
                scrollTo(hasText(model.displayName))
                composeRule.onNodeWithText(model.displayName).assertExists()
                composeRule.onNodeWithText(model.recommendedFor).assertExists()
                composeRule.onNodeWithText(model.description).assertExists()
                val meta = metaLine(app, model)
                scrollTo(hasText(meta))
                composeRule.onNodeWithText(meta).assertExists()
                if (totalRam < model.minRamGb) {
                    val warning = lowRamWarning(totalRam, model)
                    assertTrue(composeRule.onAllNodesWithText(warning).fetchSemanticsNodes().isNotEmpty())
                }
                if (model.id == spec.id) {
                    scrollTo(hasText("Pakai model ini") and hasClickAction())
                    composeRule.onNode(hasText("Pakai model ini") and hasClickAction()).assertExists()
                    scrollTo(hasText("Hapus") and hasClickAction())
                    composeRule.onNode(hasText("Hapus") and hasClickAction()).assertExists()
                } else {
                    scrollTo(hasText(model.displayName))
                    assertTrue(composeRule.onAllNodesWithText("Unduh model").fetchSemanticsNodes().isNotEmpty())
                    assertTrue(composeRule.onAllNodesWithText("Belum ada").fetchSemanticsNodes().isNotEmpty())
                }
            }

            scrollTo(hasText("Pilih mesin jawaban"))
            composeRule.onNode(hasText("Mesin lokal deterministik (tanpa model)") and hasClickAction())
                .performClick()
            composeRule.onNode(hasText("Otomatis (pilih model terpasang sesuai RAM)") and hasClickAction())
                .performClick()
            waitForPrefs(prefs) { it.aiBackend == "auto" }
            waitForText("Otomatis (pilih model terpasang sesuai RAM)")

            scrollTo(hasText("Pakai model ini") and hasClickAction())
            composeRule.onNode(hasText("Pakai model ini") and hasClickAction()).performClick()
            waitForPrefs(prefs) { it.aiBackend == spec.id }
            waitForText("Sedang dipilih")
            scrollTo(hasText("Pilih mesin jawaban"))
            composeRule.onNode(hasText(spec.displayName) and hasClickAction()).assertExists()

            composeRule.onNode(hasText(spec.displayName) and hasClickAction()).performClick()
            composeRule.onNode(hasText("Mesin lokal deterministik (tanpa model)") and hasClickAction())
                .performClick()
            waitForPrefs(prefs) { it.aiBackend == "local" }
            waitForText("Mesin lokal deterministik")
            scrollTo(hasText("Pakai model ini") and hasClickAction())
            composeRule.onNode(hasText("Pakai model ini") and hasClickAction()).assertExists()
            assertTrue(composeRule.onAllNodesWithText("Sedang dipilih").fetchSemanticsNodes().isEmpty())
        } finally {
            runBlocking { prefs.setAiBackend(originalSettings.aiBackend) }
            installedFile.delete()
            if (hadOriginalFile) assertTrue(backupFile.renameTo(installedFile))
        }
    }

    @Test
    fun installedModelDelete_cancelThenConfirm_andBack_workThroughRealScreen() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val prefs = container.preferences
        val spec = ModelCatalog.QWEN_06_4BIT
        val installedFile = container.modelManager.fileFor(spec)
        val backupFile = File(installedFile.parentFile, installedFile.name + ".d075-test-backup")
        backupFile.delete()
        val hadOriginalFile = installedFile.exists()
        if (hadOriginalFile) assertTrue(installedFile.renameTo(backupFile))
        val originalSettings = runBlocking { prefs.current() }
        var backPressed = false

        try {
            createSparseModelFile(installedFile, spec)
            runBlocking { prefs.setAiBackend(spec.id) }
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    ModelsScreen(vm = vm, onBack = { backPressed = true })
                }
            }

            waitForText("Model AI Lokal")
            scrollTo(hasText("Terpasang"))
            composeRule.onNodeWithText("Terpasang").assertExists()
            scrollTo(hasText("Sedang dipilih"))
            composeRule.onNodeWithText("Sedang dipilih").assertExists()

            scrollTo(hasText("Hapus") and hasClickAction())
            composeRule.onNode(hasText("Hapus") and hasClickAction()).performClick()
            val dialogTitle = "Hapus model ${spec.displayName}?"
            val dialogBody = "Berkas model akan dihapus dari perangkat. Kamu perlu mengunduh ulang untuk memakainya lagi. Setelah dihapus, asisten kembali ke mesin lokal deterministik bila tidak ada model lain."
            waitForText(dialogTitle)
            composeRule.onNodeWithText(dialogBody).assertExists().assertIsDisplayed()
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone(dialogTitle)
            assertTrue(installedFile.exists())
            assertTrue(runBlocking { prefs.current().aiBackend == spec.id })

            scrollTo(hasText("Hapus") and hasClickAction())
            composeRule.onNode(hasText("Hapus") and hasClickAction()).performClick()
            waitForText(dialogTitle)
            composeRule.onNode(hasText("Hapus") and hasClickAction() and hasAnyAncestor(isDialog()))
                .performClick()
            composeRule.waitUntil(10_000) { !installedFile.exists() }
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Terpasang").fetchSemanticsNodes().isEmpty()
            }
            assertTrue(composeRule.onAllNodesWithText("Sedang dipilih").fetchSemanticsNodes().isEmpty())
            scrollTo(hasText("Unduh model") and hasClickAction())
            assertTrue(composeRule.onAllNodesWithText("Unduh model").fetchSemanticsNodes().isNotEmpty())
            assertTrue(runBlocking { prefs.current().aiBackend == spec.id })

            scrollTo(hasText("Pilih mesin jawaban"))
            waitForText("Mesin lokal deterministik")
            composeRule.onNode(hasText("Otomatis (pilih model terpasang sesuai RAM)") and hasClickAction())
                .assertExists()
            composeRule.onNodeWithContentDescription("Kembali").performClick()
            composeRule.waitForIdle()
            assertTrue(backPressed)
            assertFalse(installedFile.exists())
        } finally {
            runBlocking { prefs.setAiBackend(originalSettings.aiBackend) }
            installedFile.delete()
            if (hadOriginalFile) assertTrue(backupFile.renameTo(installedFile))
        }
    }
}
