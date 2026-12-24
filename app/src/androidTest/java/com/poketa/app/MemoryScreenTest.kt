package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.ProposalState
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.MemoryScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MemoryScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun waitForText(text: String, substring: Boolean = false, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun proposals_approveEditAndRejectFlows() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val dao = db.memoryDao()
        val suffix = System.nanoTime()
        val approveContent = "Target uji setujui $suffix"
        val editContent = "Target uji sunting $suffix"
        val editedContent = "$editContent (disunting)"
        val rejectContent = "Target uji tolak $suffix"
        val proposalIds = mutableListOf<Long>()

        try {
            val approveId = runBlocking {
                dao.insertProposal(
                    MemoryProposalEntity(
                        type = MemoryType.GOAL,
                        content = approveContent,
                        reason = "Alasan uji setujui"
                    )
                )
            }
            proposalIds += approveId

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    MemoryScreen(vm = vm, onBack = {}, onOpenAssistant = {})
                }
            }
            composeRule.onAllNodesWithText("Usulan", substring = true).onFirst().performClick()
            waitForText(approveContent)
            composeRule.onNodeWithText("Setujui").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getProposal(approveId)?.state == ProposalState.APPROVED }
            }
            val approvedItem = runBlocking {
                dao.getItems().single { it.sourceRef == "proposal:$approveId" }
            }
            assertEquals(approveContent, approvedItem.content)
            assertEquals(MemoryState.CONFIRMED, approvedItem.state)

            val editId = runBlocking {
                dao.insertProposal(
                    MemoryProposalEntity(
                        type = MemoryType.GOAL,
                        content = editContent,
                        reason = "Alasan uji sunting"
                    )
                )
            }
            proposalIds += editId
            waitForText(editContent)
            composeRule.onNodeWithText("Sunting sebelum menyetujui").performClick()
            waitForText("Sunting usulan memori")
            composeRule.onNode(hasSetTextAction()).performTextClearance()
            composeRule.onNode(hasSetTextAction()).performTextInput(editedContent)
            composeRule.onNodeWithText("Setujui & simpan").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getProposal(editId)?.state == ProposalState.APPROVED }
            }
            val editedItem = runBlocking {
                dao.getItems().single { it.sourceRef == "proposal:$editId" }
            }
            assertEquals(editedContent, editedItem.content)
            assertEquals(MemoryState.CONFIRMED, editedItem.state)

            val rejectId = runBlocking {
                dao.insertProposal(
                    MemoryProposalEntity(
                        type = MemoryType.GOAL,
                        content = rejectContent,
                        reason = "Alasan uji tolak"
                    )
                )
            }
            proposalIds += rejectId
            waitForText(rejectContent)
            composeRule.onNodeWithText("Tolak").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getProposal(rejectId)?.state == ProposalState.REJECTED }
            }
            val rejected = runBlocking { dao.getProposal(rejectId) }
            assertNotNull(rejected)
            assertEquals(ProposalState.REJECTED, rejected?.state)
            assertTrue(
                runBlocking { dao.getItems().none { it.sourceRef == "proposal:$rejectId" } }
            )
        } finally {
            runBlocking {
                proposalIds.forEach { id ->
                    dao.getItems()
                        .filter { it.sourceRef == "proposal:$id" }
                        .forEach { container.memoryEngine.deleteMemory(it.id) }
                }
                if (proposalIds.isNotEmpty()) {
                    db.openHelper.writableDatabase.execSQL(
                        "DELETE FROM memory_proposals WHERE id IN (${proposalIds.joinToString(",")})"
                    )
                }
            }
        }
    }
}
