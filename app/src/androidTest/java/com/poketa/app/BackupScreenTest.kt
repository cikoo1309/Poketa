package com.poketa.app

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.JsonParser
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.BackupScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackupScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private class ImmediateResultRegistry(
        private val result: (Any?) -> Any?
    ) : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            @Suppress("UNCHECKED_CAST")
            dispatchResult(requestCode, result(input) as O)
        }
    }

    @Test
    fun restoreFailure_showsInlineErrorAndKeepsSheetOpen() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val vm = PoketaViewModel(app)
        val invalidFile = File(app.cacheDir, "invalid-backup-${System.nanoTime()}.pokb")
        invalidFile.writeText("bukan cadangan")
        try {
            val registry = ImmediateResultRegistry { Uri.fromFile(invalidFile) }
            val owner = object : ActivityResultRegistryOwner {
                override val activityResultRegistry: ActivityResultRegistry = registry
            }
            composeRule.setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    PoketaTheme {
                        BackupScreen(vm = vm, onBack = {})
                    }
                }
            }

            composeRule.onNodeWithText("Pilih berkas cadangan").performScrollTo().performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Pulihkan Cadangan").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Pulihkan Sekarang").performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Berkas cadangan bukan JSON yang valid")
                    .fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithText("Berkas cadangan bukan JSON yang valid").assertIsDisplayed()
            composeRule.onNodeWithText("Pulihkan Cadangan").assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithText("Memulihkan…").fetchSemanticsNodes().isEmpty())
        } finally {
            invalidFile.delete()
        }
    }

    @Test
    fun encryptedExport_validatesPassphraseThenWritesEncryptedFile() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val vm = PoketaViewModel(app)
        val exportFile = File(app.cacheDir, "export-${System.nanoTime()}.pokb")
        try {
            val owner = object : ActivityResultRegistryOwner {
                override val activityResultRegistry: ActivityResultRegistry =
                    ImmediateResultRegistry { Uri.fromFile(exportFile) }
            }
            composeRule.setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    PoketaTheme {
                        BackupScreen(vm = vm, onBack = {})
                    }
                }
            }

            composeRule.onNodeWithText("Ekspor terenkripsi").performScrollTo().performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Ekspor Terenkripsi").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Lanjutkan ke pemilih berkas").performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Frasa sandi minimal 8 karakter")
                    .fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithText("Frasa sandi").performTextInput("rahasia123")
            composeRule.onNodeWithText("Ulangi frasa sandi").performTextInput("beda12345")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Lanjutkan ke pemilih berkas").performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Ulangan frasa sandi tidak sama")
                    .fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithText("Ulangi frasa sandi").performTextClearance()
            composeRule.onNodeWithText("Ulangi frasa sandi").performTextInput("rahasia123")
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Lanjutkan ke pemilih berkas").performClick()
            composeRule.waitUntil(20_000) {
                exportFile.length() > 100
            }
            val header = exportFile.readBytes().copyOfRange(0, 4).toString(Charsets.US_ASCII)
            assertTrue("Expected POKB header but got $header", header == "POKB")
        } finally {
            exportFile.delete()
        }
    }

    @Test
    fun plainExportConfirmationAndRestoreSuccess_roundTripsThroughUi() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val db = app.container.database
        val vm = PoketaViewModel(app)
        val exportFile = File(app.cacheDir, "plain-export-${System.nanoTime()}.json")
        val beforeTransactions = runBlocking { db.transactionDao().getAll() }
        val beforeMemory = runBlocking { db.memoryDao().getItems() }
        try {
            val owner = object : ActivityResultRegistryOwner {
                override val activityResultRegistry: ActivityResultRegistry =
                    ImmediateResultRegistry { Uri.fromFile(exportFile) }
            }
            composeRule.setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    PoketaTheme {
                        BackupScreen(vm = vm, onBack = {})
                    }
                }
            }

            composeRule.onNode(hasText("Ekspor JSON polos") and hasClickAction())
                .performScrollTo().performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Ekspor tanpa enkripsi?")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Ya, ekspor polos").performClick()
            composeRule.waitUntil(20_000) { exportFile.length() > 0 }
            val json = JsonParser.parseString(exportFile.readText()).asJsonObject
            assertEquals("poketa-backup", json["format"].asString)
            assertEquals(1, json["version"].asInt)
            assertTrue(json.has("account"))
            assertEquals(
                beforeTransactions.size,
                json.getAsJsonArray("transactions")?.size() ?: 0
            )
            assertEquals(beforeMemory.size, json.getAsJsonArray("memoryItems")?.size() ?: 0)

            composeRule.onNodeWithText("Pilih berkas cadangan").performScrollTo().performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Pulihkan Cadangan")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Pulihkan Sekarang").performClick()
            composeRule.waitUntil(20_000) {
                composeRule.onAllNodesWithText("Pulihkan Cadangan")
                    .fetchSemanticsNodes().isEmpty()
            }
            val afterTransactions = runBlocking { db.transactionDao().getAll() }
            val afterMemory = runBlocking { db.memoryDao().getItems() }
            assertEquals(
                beforeTransactions.map { it.id to it.amount }.toSet(),
                afterTransactions.map { it.id to it.amount }.toSet()
            )
            assertEquals(
                beforeMemory.map { it.id to it.content }.toSet(),
                afterMemory.map { it.id to it.content }.toSet()
            )
        } finally {
            exportFile.delete()
        }
    }
}
