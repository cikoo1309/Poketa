package com.poketa.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.ApprovalStatus
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class UiSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun onboardingMemoryPinAndRetentionUi_workOnDevice() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container

        composeRule.waitUntil(25_000) {
            composeRule.onAllNodesWithText("Lewati").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Ringkasan keuanganmu").fetchSemanticsNodes().isNotEmpty()
        }
        if (composeRule.onAllNodesWithText("Lewati").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Lewati").performClick()
            waitForText("Mulai Pakai Poketa")
            composeRule.onNodeWithText("Mulai Pakai Poketa").performClick()
        }
        waitForText("Ringkasan keuanganmu")

        val suffix = System.nanoTime()
        val memoryId = "instrumented-ui-memory-$suffix"
        val content = "Memori uji instrumentasi $suffix"
        runBlocking {
            container.memoryEngine.clearAllMemories()
            container.database.memoryDao().upsertItem(
                MemoryItemEntity(
                    id = memoryId,
                    type = MemoryType.FINANCIAL_FACT,
                    content = content,
                    state = MemoryState.CONFIRMED,
                    sourceType = MemorySourceType.USER_INPUT,
                    approvalStatus = ApprovalStatus.APPROVED,
                    createdAt = Instant.now(),
                    updatedAt = Instant.now(),
                    lastVerifiedAt = Instant.now()
                )
            )
        }

        composeRule.onNodeWithContentDescription("Pusat Memori").performClick()
        waitForText("Pusat Memori")
        waitForText(content)

        composeRule.onNodeWithContentDescription("Sematkan memori").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Lepas sematan memori")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(runBlocking { container.database.memoryDao().getItem(memoryId)?.pinned == true })

        composeRule.onNodeWithContentDescription("Lepas sematan memori").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Sematkan memori")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(runBlocking { container.database.memoryDao().getItem(memoryId)?.pinned == true })

        composeRule.onNodeWithText("Preferensi").performClick()
        waitForText("Retensi memori")
        composeRule.onNodeWithText("90 hari").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(10_000) {
            runBlocking { container.memoryEngine.preferences().retentionDays == 90 }
        }
        composeRule.onNodeWithText("Selamanya").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            runBlocking { container.memoryEngine.preferences().retentionDays == 0 }
        }

        val stored = runBlocking { container.database.memoryDao().getItem(memoryId) }
        assertNotNull(stored)
        runBlocking { container.memoryEngine.deleteMemory(memoryId) }
    }
}
