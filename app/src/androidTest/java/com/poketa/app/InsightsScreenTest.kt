package com.poketa.app

import android.os.Process
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.Gson
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightFeedback
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.data.local.InsightDao
import com.poketa.app.di.AppContainer
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.screens.InsightsScreen
import com.poketa.app.ui.theme.PoketaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class InsightsScreenTest {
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

    private fun titleY(text: String): Float =
        composeRule.onAllNodesWithText(text).onFirst().fetchSemanticsNode().boundsInRoot.center.y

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

    private fun seedInsight(
        dao: InsightDao,
        dedupKey: String,
        kind: InsightKind,
        priority: InsightPriority,
        title: String,
        body: String,
        score: Double,
        evidence: List<String> = emptyList(),
        analysisPeriod: String = "Periode uji",
        calculationResult: String = "Hasil uji",
        dataCompleteness: String = "Data uji",
        reliability: String = "Keyakinan uji",
        createdAt: Instant = Instant.now()
    ): Long = runBlocking {
        dao.insertIgnore(
            InsightEntity(
                dedupKey = dedupKey,
                kind = kind,
                priority = priority,
                title = title,
                body = body,
                evidenceJson = Gson().toJson(evidence),
                analysisPeriod = analysisPeriod,
                calculationResult = calculationResult,
                dataCompleteness = dataCompleteness,
                reliability = reliability,
                score = score,
                createdAt = createdAt
            )
        )
    }

    @Test
    fun insightCards_orderedByPriorityAndScore_withPillsKindsAndBack() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val dao = container.database.insightDao()
        val suffix = System.nanoTime()
        val titleP1 = "Wawasan P1 $suffix"
        val titleP2High = "Wawasan P2 skor tinggi $suffix"
        val titleP2Low = "Wawasan P2 skor rendah $suffix"
        val titleP3 = "Wawasan P3 $suffix"
        var backPressed = false

        awaitAppInitialization(container)
        runBlocking { dao.deleteAll() }
        try {
            seedInsight(
                dao, "ui-insight-$suffix-p3", InsightKind.DATA_INTEGRITY, InsightPriority.P3,
                titleP3, "Isi P3 $suffix", 0.95, createdAt = Instant.parse("2026-01-04T00:00:00Z")
            )
            seedInsight(
                dao, "ui-insight-$suffix-p2-low", InsightKind.BUDGET_WARNING, InsightPriority.P2,
                titleP2Low, "Isi P2 rendah $suffix", 0.5, createdAt = Instant.parse("2026-01-03T00:00:00Z")
            )
            seedInsight(
                dao, "ui-insight-$suffix-p2-high", InsightKind.SAVINGS_PROGRESS, InsightPriority.P2,
                titleP2High, "Isi P2 tinggi $suffix", 0.8, createdAt = Instant.parse("2026-01-02T00:00:00Z")
            )
            seedInsight(
                dao, "ui-insight-$suffix-p1", InsightKind.BILL_DUE, InsightPriority.P1,
                titleP1, "Isi P1 $suffix", 0.2, createdAt = Instant.parse("2026-01-01T00:00:00Z")
            )

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    InsightsScreen(vm = vm, onBack = { backPressed = true })
                }
            }
            waitForText("Wawasan")
            waitForText(titleP1)
            waitForText(titleP2High)
            waitForText(titleP2Low)
            waitForText(titleP3)

            waitForText("P1 · Segera")
            assertEquals(2, composeRule.onAllNodesWithText("P2 · Perhatikan").fetchSemanticsNodes().size)
            waitForText("P3 · Info")
            waitForText("Tagihan")
            waitForText("Tabungan")
            waitForText("Anggaran")
            waitForText("Integritas data")
            waitForText("Isi P1 $suffix")
            waitForText("Isi P3 $suffix")

            val orderedTitles = listOf(titleP1, titleP2High, titleP2Low, titleP3)
            val positions = orderedTitles.map { titleY(it) }
            assertTrue(
                "Expected priority/score order $orderedTitles but y positions were $positions",
                positions.zipWithNext().all { (upper, lower) -> upper < lower }
            )

            composeRule.onNodeWithContentDescription("Kembali").performClick()
            assertTrue(backPressed)
        } finally {
            runBlocking { dao.deleteAll() }
        }
    }

    @Test
    fun evidenceExpansion_feedbackToggleAndDismissFlow_workThroughRealScreen() {
        val app = ApplicationProvider.getApplicationContext<PoketaApplication>()
        val container = app.container
        val db = container.database
        val dao = db.insightDao()
        val prefs = container.preferences
        val suffix = System.nanoTime()
        val title = "Wawasan rinci $suffix"
        val body = "Penjelasan wawasan $suffix"
        val evidence = listOf("Bukti satu $suffix", "Bukti dua $suffix")
        val period = "Periode analisis $suffix"
        val calc = "Hasil perhitungan $suffix"
        val completeness = "Kelengkapan data $suffix"
        val reliability = "Tingkat keyakinan $suffix"

        awaitAppInitialization(container)
        val originalScan = runBlocking { prefs.current().lastInsightScanEpochMillis }
        runBlocking {
            dao.deleteAll()
            prefs.setLastInsightScanEpochMillis(1L)
        }
        try {
            val insightId = seedInsight(
                dao = dao,
                dedupKey = "ui-insight-$suffix",
                kind = InsightKind.BUDGET_WARNING,
                priority = InsightPriority.P1,
                title = title,
                body = body,
                score = 0.87,
                evidence = evidence,
                analysisPeriod = period,
                calculationResult = calc,
                dataCompleteness = completeness,
                reliability = reliability
            )
            assertTrue(insightId > 0L)

            val vm = PoketaViewModel(app)
            composeRule.setContent {
                PoketaTheme {
                    InsightsScreen(vm = vm, onBack = {})
                }
            }
            waitForText(title)
            waitForText(body)
            assertTrue(
                composeRule.onAllNodesWithText("• Bukti satu $suffix").fetchSemanticsNodes().isEmpty()
            )

            composeRule.onNodeWithText("Lihat bukti & perhitungan").performClick()
            waitForText("• Bukti satu $suffix")
            waitForText("• Bukti dua $suffix")
            waitForText("Bukti")
            waitForText("Periode analisis")
            waitForText(period)
            waitForText("Hasil perhitungan")
            waitForText(calc)
            waitForText("Kelengkapan data")
            waitForText(completeness)
            waitForText("Tingkat keyakinan")
            waitForText(reliability)
            waitForText("Skor relevansi")
            waitForText("0.87")
            waitForText("Dibuat")

            composeRule.onNodeWithText("Sembunyikan bukti").performClick()
            waitForTextGone("• Bukti satu $suffix")
            waitForText("Lihat bukti & perhitungan")

            composeRule.onNodeWithContentDescription("Berguna").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getById(insightId)?.feedback == InsightFeedback.USEFUL }
            }
            composeRule.onNodeWithContentDescription("Berguna").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getById(insightId)?.feedback == InsightFeedback.NONE }
            }
            composeRule.onNodeWithContentDescription("Tidak berguna").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getById(insightId)?.feedback == InsightFeedback.NOT_USEFUL }
            }

            composeRule.onAllNodesWithContentDescription("Sembunyikan wawasan").onFirst().performClick()
            waitForText("Sembunyikan wawasan ini?")
            waitForText(title, substring = true)
            composeRule.onNodeWithText("Batal").performClick()
            waitForTextGone("Sembunyikan wawasan ini?")
            assertNull(runBlocking { dao.getById(insightId)?.dismissedAt })
            waitForText(title)

            composeRule.onAllNodesWithContentDescription("Sembunyikan wawasan").onFirst().performClick()
            waitForText("Sembunyikan wawasan ini?")
            composeRule.onNodeWithText("Sembunyikan").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { dao.getById(insightId)?.dismissedAt != null }
            }
            waitForTextGone(title)
            waitForText("Belum ada wawasan aktif")
            waitForText("Periksa sekarang")

            composeRule.onNodeWithText("Periksa sekarang").performClick()
            composeRule.waitUntil(20_000) {
                runBlocking { prefs.current().lastInsightScanEpochMillis > 1L }
            }
            assertTrue(runBlocking { prefs.current().lastInsightScanEpochMillis > 1L })
        } finally {
            runBlocking {
                dao.deleteAll()
                prefs.setLastInsightScanEpochMillis(originalScan)
            }
        }
    }
}
