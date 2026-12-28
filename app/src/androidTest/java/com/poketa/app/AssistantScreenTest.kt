package com.poketa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.ProposalState
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.AssistantScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssistantScreenTest {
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
    fun chatLocalAnswerCreatesPendingProposalThenClearsAndOpensMemory() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val dao = db.memoryDao()
        val prefs = container.preferences
        val suffix = System.nanoTime()
        val question = "Ingat bahwa saya ingin menabung untuk dana darurat $suffix"
        val originalBackend = runBlocking { prefs.current().aiBackend }
        val originalMemoryPrefs = runBlocking { dao.getPreferences() }
        var openedMemory = false
        var createdProposalId: Long? = null

        runBlocking {
            prefs.setAiBackend("local")
            val effective = originalMemoryPrefs ?: MemoryPreferenceEntity()
            if (!effective.allowInferredProposals || !effective.requireApprovalForConversationFacts) {
                dao.upsertPreferences(
                    effective.copy(
                        allowInferredProposals = true,
                        requireApprovalForConversationFacts = true
                    )
                )
            }
        }
        try {
            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    AssistantScreen(
                        vm = vm,
                        onOpenMemory = { openedMemory = true },
                        onOpenModels = {}
                    )
                }
            }
            waitForText("Asisten Poketa")
            waitForText("Mesin lokal deterministik · tanpa model AI")
            waitForText("Coba tanyakan")

            composeRule.onNodeWithText("Berapa saldo aktualku?").performClick()
            waitForText("Saldo aktualmu tercatat", substring = true)
            waitForText("Mesin lokal (tanpa model AI)")
            waitForText("Sumber data: Saldo aktual (Finance Core), Saldo proyeksi (Finance Core)")
            assertTrue(
                composeRule.onAllNodesWithText("Berapa saldo aktualku?")
                    .fetchSemanticsNodes().isNotEmpty()
            )

            composeRule.onNode(hasSetTextAction()).performTextInput(question)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithContentDescription("Kirim").performClick()
            waitForText("1 usulan memori menunggu persetujuanmu di Pusat Memori.")
            composeRule.waitUntil(20_000) {
                runBlocking {
                    dao.getAllProposals().any { it.sourceSnippet == question }
                }
            }
            val proposal = runBlocking {
                dao.getAllProposals().single { it.sourceSnippet == question }
            }
            createdProposalId = proposal.id
            assertEquals(ProposalState.PENDING, proposal.state)
            assertEquals(MemoryType.FINANCIAL_FACT, proposal.type)
            assertTrue(proposal.content.contains("menabung untuk dana darurat $suffix"))
            assertNotNull(runBlocking { dao.getProposal(proposal.id) })
            assertTrue(
                runBlocking { dao.getItems().none { it.sourceRef == "proposal:${proposal.id}" } }
            )

            composeRule.onNodeWithContentDescription("Bersihkan percakapan").performClick()
            waitForText("Coba tanyakan")
            waitForTextGone(question)
            assertTrue(vm.chat.value.isEmpty())

            composeRule.onNodeWithContentDescription("Pusat Memori").performClick()
            assertTrue(openedMemory)
        } finally {
            val proposalId = createdProposalId
            runBlocking {
                dao.getAllProposals()
                    .filter { it.sourceSnippet == question || it.id == proposalId }
                    .forEach { proposal ->
                        dao.getItems()
                            .filter { it.sourceRef == "proposal:${proposal.id}" }
                            .forEach { container.memoryEngine.deleteMemory(it.id) }
                    }
                val ids = dao.getAllProposals()
                    .filter { it.sourceSnippet == question || it.id == proposalId }
                    .map { it.id }
                if (ids.isNotEmpty()) {
                    db.openHelper.writableDatabase.execSQL(
                        "DELETE FROM memory_proposals WHERE id IN (${ids.joinToString(",")})"
                    )
                }
                val current = dao.getPreferences()
                if (originalMemoryPrefs == null) {
                    if (current != null) dao.deleteAllPreferences()
                } else {
                    dao.upsertPreferences(originalMemoryPrefs)
                }
                prefs.setAiBackend(originalBackend)
            }
        }
    }
}
