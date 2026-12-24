package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.SettingsScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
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
}
