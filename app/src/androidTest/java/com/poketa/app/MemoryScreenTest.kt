package com.poketa.app

import android.os.Process
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poketa.app.core.model.ApprovalStatus
import com.poketa.app.core.model.MemoryEventEntity
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemoryRelationEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemorySummaryEntity
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.ProposalState
import com.poketa.app.data.local.PoketaDatabase
import com.poketa.app.di.AppContainer
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.MemoryScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class MemoryScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class MemorySnapshot(
        val items: List<MemoryItemEntity>,
        val evidence: List<MemoryEvidenceEntity>,
        val proposals: List<MemoryProposalEntity>,
        val events: List<MemoryEventEntity>,
        val summaries: List<MemorySummaryEntity>,
        val relations: List<MemoryRelationEntity>,
        val preferences: MemoryPreferenceEntity?
    )

    private fun waitForText(text: String, substring: Boolean = false, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTextGone(text: String, substring: Boolean = false, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun awaitAppInitialization(container: AppContainer) {
        val processStartMillis =
            System.currentTimeMillis() - SystemClock.uptimeMillis() + Process.getStartUptimeMillis()
        runBlocking {
            withTimeout(30_000) {
                while (container.preferences.current().lastInsightScanEpochMillis < processStartMillis) {
                    delay(50)
                }
            }
        }
    }

    private fun snapshotMemory(db: PoketaDatabase): MemorySnapshot = runBlocking {
        val dao = db.memoryDao()
        MemorySnapshot(
            items = dao.getItems(),
            evidence = dao.getAllEvidence(),
            proposals = dao.getAllProposals(),
            events = dao.getAllEvents(),
            summaries = dao.getSummaries(),
            relations = dao.getAllRelations(),
            preferences = dao.getPreferences()
        )
    }

    private fun clearMemoryTables(db: PoketaDatabase) {
        runBlocking {
            db.withTransaction {
                val dao = db.memoryDao()
                dao.deleteAllSummaries()
                dao.deleteAllRelations()
                dao.deleteAllEvidence()
                dao.deleteAllProposals()
                dao.deleteAllEvents()
                dao.deleteAllItems()
            }
        }
    }

    private fun restoreMemory(db: PoketaDatabase, snapshot: MemorySnapshot) {
        runBlocking {
            db.withTransaction {
                val dao = db.memoryDao()
                dao.deleteAllSummaries()
                dao.deleteAllRelations()
                dao.deleteAllEvidence()
                dao.deleteAllProposals()
                dao.deleteAllEvents()
                dao.deleteAllItems()
                if (snapshot.preferences != null) {
                    dao.upsertPreferences(snapshot.preferences)
                } else {
                    dao.deleteAllPreferences()
                }
                snapshot.items.forEach { dao.upsertItem(it) }
                snapshot.proposals.forEach { dao.insertProposal(it) }
                snapshot.evidence.forEach { dao.insertEvidence(it) }
                snapshot.relations.forEach { dao.insertRelation(it) }
                snapshot.events.forEach { dao.insertEvent(it) }
                snapshot.summaries.forEach { dao.insertSummary(it) }
            }
        }
    }

    private fun toggleForLabel(label: String): SemanticsNodeInteraction {
        composeRule.onNodeWithText(label).performScrollTo()
        val labelNode = composeRule.onNodeWithText(label).fetchSemanticsNode()
        val toggles = composeRule.onAllNodes(isToggleable())
        val nodes = toggles.fetchSemanticsNodes()
        val index = nodes.indices.minByOrNull {
            abs(nodes[it].boundsInRoot.center.y - labelNode.boundsInRoot.center.y)
        }
        assertNotNull(index)
        return toggles[index!!]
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
            Espresso.closeSoftKeyboard()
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

    @Test
    fun memoryItems_evidenceEditDeleteAndClearAll_workThroughRealScreen() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val dao = db.memoryDao()
        awaitAppInitialization(container)
        val snapshot = snapshotMemory(db)
        val suffix = System.nanoTime()
        val firstId = "instrumented-memory-edit-$suffix"
        val firstContent = "Target darurat uji $suffix"
        val editedContent = "$firstContent (disunting)"
        val secondId = "instrumented-memory-keep-$suffix"
        val secondContent = "Kebiasaan uji $suffix"
        val proposalContent = "Usulan hapus memori $suffix"
        val now = Instant.now()
        var proposalId = -1L
        var backPressed = false

        try {
            clearMemoryTables(db)
            runBlocking {
                dao.upsertItem(
                    MemoryItemEntity(
                        id = firstId,
                        type = MemoryType.GOAL,
                        content = firstContent,
                        state = MemoryState.CONFIRMED,
                        sourceType = MemorySourceType.USER_INPUT,
                        approvalStatus = ApprovalStatus.APPROVED,
                        createdAt = now.minusSeconds(300),
                        updatedAt = now.minusSeconds(120),
                        lastVerifiedAt = now.minusSeconds(120)
                    )
                )
                dao.insertEvidence(
                    MemoryEvidenceEntity(
                        memoryId = firstId,
                        kind = "USER_INPUT",
                        description = "Bukti awal uji $suffix",
                        createdAt = now.minusSeconds(300)
                    )
                )
                dao.upsertItem(
                    MemoryItemEntity(
                        id = secondId,
                        type = MemoryType.BEHAVIORAL,
                        content = secondContent,
                        state = MemoryState.OBSERVED,
                        sourceType = MemorySourceType.APP_EVENT,
                        approvalStatus = ApprovalStatus.NOT_REQUIRED,
                        createdAt = now.minusSeconds(600),
                        updatedAt = now.minusSeconds(400),
                        lastVerifiedAt = now.minusSeconds(400)
                    )
                )
                dao.insertEvidence(
                    MemoryEvidenceEntity(
                        memoryId = secondId,
                        kind = "APP_EVENT",
                        description = "Bukti kedua uji $suffix",
                        createdAt = now.minusSeconds(600)
                    )
                )
                proposalId = dao.insertProposal(
                    MemoryProposalEntity(
                        type = MemoryType.GOAL,
                        content = proposalContent,
                        reason = "Alasan hapus $suffix"
                    )
                )
            }

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    MemoryScreen(vm = vm, onBack = { backPressed = true }, onOpenAssistant = {})
                }
            }
            waitForText("Pusat Memori")
            waitForText(firstContent)
            waitForText(secondContent)
            waitForText("Usulan (1)")

            assertTrue(
                composeRule.onAllNodesWithText("Bukti awal uji $suffix", substring = true)
                    .fetchSemanticsNodes().isEmpty()
            )
            composeRule.onAllNodesWithText("Lihat bukti").onFirst().performClick()
            waitForText("Bukti awal uji $suffix", substring = true)
            composeRule.onNodeWithText("Sembunyikan bukti").performClick()
            waitForTextGone("Bukti awal uji $suffix", substring = true)

            composeRule.onAllNodesWithContentDescription("Sunting memori").onFirst().performClick()
            waitForText("Sunting memori")
            composeRule.onNode(hasSetTextAction()).performTextClearance()
            composeRule.onNode(hasSetTextAction()).performTextInput(editedContent)
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithText("Simpan").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getItem(firstId)?.content == editedContent }
            }
            waitForTextGone(firstContent)
            waitForText(editedContent)
            runBlocking {
                val edited = dao.getItem(firstId)
                assertNotNull(edited)
                assertEquals(MemoryState.CONFIRMED, edited?.state)
                assertEquals(ApprovalStatus.APPROVED, edited?.approvalStatus)
                assertTrue(
                    dao.getEvidence(firstId).any {
                        it.kind == "USER_EDIT" && it.description == "Konten memori diedit langsung oleh pengguna"
                    }
                )
                assertTrue(
                    dao.getAllEvents().any { it.memoryId == firstId && it.eventType == "USER_EDITED" }
                )
            }

            composeRule.onAllNodesWithContentDescription("Hapus memori").onFirst().performClick()
            waitForText("Hapus memori ini?")
            waitForText(
                "Poketa akan melupakan: \"$editedContent\". Tindakan ini tidak dapat dibatalkan.",
                substring = true
            )
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone("Hapus memori ini?")
            assertNotNull(runBlocking { dao.getItem(firstId) })
            assertTrue(runBlocking { dao.getEvidence(firstId).isNotEmpty() })

            composeRule.onAllNodesWithContentDescription("Hapus memori").onFirst().performClick()
            waitForText("Hapus memori ini?")
            composeRule.onNodeWithText("Hapus").performClick()
            composeRule.waitUntil(20_000) { runBlocking { dao.getItem(firstId) == null } }
            waitForTextGone("Hapus memori ini?")
            waitForTextGone(editedContent)
            runBlocking {
                assertTrue(dao.getEvidence(firstId).isEmpty())
                assertTrue(dao.getAllEvents().none { it.memoryId == firstId })
                assertTrue(
                    dao.getAllEvents().any {
                        it.eventType == "MEMORY_DELETED" && it.description.contains("(GOAL)")
                    }
                )
                val summaries = dao.getSummaries()
                assertTrue(
                    summaries.any { it.memoryIdsCsv.contains(secondId) && it.content.contains(secondContent) }
                )
                assertTrue(summaries.none { it.content.contains(firstContent) })
                assertEquals(secondContent, dao.getItem(secondId)?.content)
            }
            waitForText("Ringkasan memori")

            val clearButton = hasText("Hapus semua memori AI") and hasClickAction()
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Hapus semua memori AI"))
            composeRule.onNode(clearButton).performClick()
            waitForText("Hapus semua memori AI?")
            waitForText(
                "Data transaksi, anggaran, tabungan, dan tagihanmu tidak terpengaruh.",
                substring = true
            )
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone("Hapus semua memori AI?")
            assertNotNull(runBlocking { dao.getItem(secondId) })
            assertNotNull(runBlocking { dao.getProposal(proposalId) })

            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Hapus semua memori AI"))
            composeRule.onNode(clearButton).performClick()
            waitForText("Hapus semua memori AI?")
            composeRule.onNodeWithText("Hapus semua").performClick()
            composeRule.waitUntil(30_000) {
                runBlocking { dao.getItems().isEmpty() && dao.getAllProposals().isEmpty() }
            }
            waitForTextGone("Hapus semua memori AI?")
            waitForText("Belum ada memori tersimpan")
            waitForTextGone("Usulan (1)")
            runBlocking {
                assertTrue(dao.getItems().isEmpty())
                assertTrue(dao.getAllEvidence().isEmpty())
                assertTrue(dao.getAllRelations().isEmpty())
                assertTrue(dao.getSummaries().isEmpty())
                assertTrue(dao.getAllProposals().isEmpty())
                val events = dao.getAllEvents()
                assertEquals(1, events.size)
                assertEquals("MEMORY_CLEARED", events.single().eventType)
                assertEquals("Semua data memori AI dihapus pengguna", events.single().description)
                assertEquals(snapshot.preferences, dao.getPreferences())
            }

            composeRule.onNodeWithText("Preferensi").performClick()
            waitForText("Aktivitas memori terakhir")
            composeRule.onNodeWithText("Aktivitas memori terakhir").performScrollTo()
            waitForText("Semua data memori AI dihapus pengguna")
            waitForText("MEMORY_CLEARED", substring = true)
            composeRule.onNodeWithContentDescription("Kembali").performClick()
            assertTrue(backPressed)
        } finally {
            restoreMemory(db, snapshot)
        }
    }

    @Test
    fun preferencesTab_switchesEventsAndSummaryRebuild_workThroughRealScreen() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val dao = db.memoryDao()
        awaitAppInitialization(container)
        val snapshot = snapshotMemory(db)
        val suffix = System.nanoTime()
        val itemId = "instrumented-memory-summary-$suffix"
        val itemContent = "Target ringkasan uji $suffix"
        val now = Instant.now()

        try {
            clearMemoryTables(db)
            runBlocking {
                dao.upsertPreferences(MemoryPreferenceEntity())
                dao.upsertItem(
                    MemoryItemEntity(
                        id = itemId,
                        type = MemoryType.GOAL,
                        content = itemContent,
                        state = MemoryState.CONFIRMED,
                        sourceType = MemorySourceType.USER_INPUT,
                        approvalStatus = ApprovalStatus.APPROVED,
                        createdAt = now,
                        updatedAt = now,
                        lastVerifiedAt = now
                    )
                )
            }

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    MemoryScreen(vm = vm, onBack = {}, onOpenAssistant = {})
                }
            }
            waitForText("Pusat Memori")
            waitForText(itemContent)
            assertTrue(
                composeRule.onAllNodesWithText("Ringkasan memori").fetchSemanticsNodes().isEmpty()
            )
            composeRule.onNodeWithContentDescription("Bangun ulang ringkasan").performClick()
            composeRule.waitUntil(20_000) { runBlocking { dao.getSummaries().isNotEmpty() } }
            val summary = runBlocking { dao.getSummaries().first() }
            assertTrue(summary.content.startsWith("Ringkasan 1 memori aktif: 1 terkonfirmasi, 0 teramati."))
            assertTrue(summary.memoryIdsCsv.contains(itemId))
            waitForText("Ringkasan memori")

            composeRule.onNodeWithText("Preferensi").performClick()
            waitForText("Kendali memori")
            waitForText("Belum ada aktivitas memori.")

            toggleForLabel("Tangkap peristiwa aplikasi").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getPreferences()?.autoCaptureAppEvents == false }
            }
            composeRule.waitForIdle()
            toggleForLabel("Izinkan usulan dari kesimpulan").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getPreferences()?.allowInferredProposals == false }
            }
            composeRule.waitForIdle()
            toggleForLabel("Wajib persetujuan untuk fakta percakapan").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getPreferences()?.requireApprovalForConversationFacts == false }
            }
            composeRule.waitForIdle()

            runBlocking {
                assertEquals(
                    MemoryPreferenceEntity(
                        autoCaptureAppEvents = false,
                        allowInferredProposals = false,
                        requireApprovalForConversationFacts = false,
                        retentionDays = 0
                    ),
                    dao.getPreferences()
                )
                val events = dao.getAllEvents()
                assertEquals(3, events.size)
                assertTrue(
                    events.all {
                        it.eventType == "PREFERENCES_UPDATED" &&
                            it.description == "Preferensi memori diperbarui pengguna"
                    }
                )
                assertEquals(itemContent, dao.getItem(itemId)?.content)
            }
            composeRule.onNodeWithText("Aktivitas memori terakhir").performScrollTo()
            waitForText("Preferensi memori diperbarui pengguna")
            assertEquals(
                3,
                composeRule.onAllNodesWithText("PREFERENCES_UPDATED", substring = true)
                    .fetchSemanticsNodes().size
            )
        } finally {
            restoreMemory(db, snapshot)
        }
    }
}
