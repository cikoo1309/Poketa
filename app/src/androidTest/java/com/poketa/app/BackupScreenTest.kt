package com.poketa.app

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.BackupScreen
import com.poketa.app.ui.theme.PoketaTheme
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
}
