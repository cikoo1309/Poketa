package com.poketa.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.poketa.app.cognitive.memory.MemoryEngine
import com.poketa.app.core.model.ApprovalStatus
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.security.BackupCrypto
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.OpResult
import com.poketa.app.data.local.PoketaDatabase
import com.poketa.app.proactive.InsightRefreshWorker
import com.poketa.app.proactive.NotificationPolicy
import com.poketa.app.proactive.ProactiveScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class RuntimeIntegrationTest {
    private lateinit var app: PoketaApplication

    private val container get() = app.container

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        awaitSeeded()
    }

    private suspend fun awaitSeeded() {
        withTimeout(20_000) {
            while (container.database.categoryDao().count() == 0 || container.database.accountDao().get() == null) {
                delay(100)
            }
        }
    }

    @Test
    fun databaseAndKeystore_openEncryptedAndPersist() = runBlocking {
        val db = container.database
        assertTrue(db.categoryDao().count() >= 13)
        assertNotNull(db.accountDao().get())

        val file = app.getDatabasePath(PoketaDatabase.DATABASE_NAME)
        assertTrue("database file missing", file.exists())
        assertTrue("database file empty", file.length() > 0)
        val header = ByteArray(16)
        file.inputStream().use { assertEquals(16, it.read(header)) }
        assertFalse(
            "database must not be plaintext SQLite",
            header.contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
        )

        val crypto = container.cryptoManager
        val passphrase = crypto.getOrCreateDatabasePassphrase()
        assertEquals(32, passphrase.size)
        assertArrayEquals(passphrase, crypto.getOrCreateDatabasePassphrase())

        val securePrefs = app.getSharedPreferences("poketa_secure_store", Context.MODE_PRIVATE)
        val encoded = securePrefs.getString("db_passphrase_v1", null)
        assertNotNull("keystore-wrapped passphrase missing", encoded)
        assertArrayEquals(passphrase, crypto.decryptFromBase64(encoded!!))

        val plaintext = "poketa-instrumented-keystore".toByteArray()
        assertArrayEquals(plaintext, crypto.decrypt(crypto.encrypt(plaintext)))
    }

    @Test
    fun backupEncryptedExportAndRestore_roundTripsOnDevice() = runBlocking {
        val db = container.database
        val category = db.categoryDao().getByKind(CategoryKind.EXPENSE).first()
        val key = "instrumented-backup-${System.nanoTime()}"
        val txId = db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 12_345L,
                categoryId = category.id,
                date = LocalDate.now(),
                createdAt = Instant.now(),
                description = "Instrumented backup",
                idempotencyKey = key
            )
        )
        val passphrase = "instrumented-pass-123".toCharArray()
        val bytes = container.backupManager.exportEncrypted(passphrase)
        assertTrue(BackupCrypto.isEncrypted(bytes))
        assertTrue(bytes.isNotEmpty())

        db.transactionDao().deleteById(txId)
        assertNull(db.transactionDao().getById(txId))

        val wrongPass = container.backupManager.restoreFromFile(bytes, "wrong-pass".toCharArray())
        assertTrue("wrong passphrase should fail", wrongPass is OpResult.Failure)

        val restored = container.backupManager.restoreFromFile(bytes, passphrase)
        assertTrue("restore should succeed: $restored", restored is OpResult.Success)
        val after = db.transactionDao().getById(txId)
        assertNotNull("restored transaction missing", after)
        assertEquals(12_345L, after!!.amount)
        assertEquals(key, after.idempotencyKey)
        assertEquals(category.id, after.categoryId)
        db.transactionDao().deleteById(txId)
    }

    @Test
    fun memoryRetention_prunesOldNonPinnedOnDevice() = runBlocking {
        val engine: MemoryEngine = container.memoryEngine
        val originalPrefs = engine.preferences()
        val now = Instant.now()
        val suffix = System.nanoTime()
        val oldId = "instrumented-old-$suffix"
        val pinnedId = "instrumented-pinned-$suffix"
        val recentId = "instrumented-recent-$suffix"
        val dao = container.database.memoryDao()
        try {
            dao.upsertItem(
                MemoryItemEntity(
                    id = oldId,
                    type = MemoryType.FINANCIAL_FACT,
                    content = "Old non-pinned memory",
                    state = MemoryState.CONFIRMED,
                    sourceType = MemorySourceType.USER_INPUT,
                    approvalStatus = ApprovalStatus.APPROVED,
                    createdAt = now.minus(Duration.ofDays(60)),
                    updatedAt = now.minus(Duration.ofDays(60)),
                    lastVerifiedAt = now.minus(Duration.ofDays(60))
                )
            )
            dao.upsertItem(
                MemoryItemEntity(
                    id = pinnedId,
                    type = MemoryType.FINANCIAL_FACT,
                    content = "Old pinned memory",
                    state = MemoryState.CONFIRMED,
                    sourceType = MemorySourceType.USER_INPUT,
                    approvalStatus = ApprovalStatus.APPROVED,
                    createdAt = now.minus(Duration.ofDays(60)),
                    updatedAt = now.minus(Duration.ofDays(60)),
                    lastVerifiedAt = now.minus(Duration.ofDays(60)),
                    pinned = true
                )
            )
            dao.upsertItem(
                MemoryItemEntity(
                    id = recentId,
                    type = MemoryType.FINANCIAL_FACT,
                    content = "Recent memory",
                    state = MemoryState.CONFIRMED,
                    sourceType = MemorySourceType.USER_INPUT,
                    approvalStatus = ApprovalStatus.APPROVED,
                    createdAt = now.minus(Duration.ofDays(5)),
                    updatedAt = now.minus(Duration.ofDays(5)),
                    lastVerifiedAt = now.minus(Duration.ofDays(5))
                )
            )
            engine.updatePreferences(originalPrefs.copy(retentionDays = 30))
            val removed = engine.pruneExpiredMemories(now)
            assertEquals(1, removed)
            assertNull(dao.getItem(oldId))
            assertNotNull(dao.getItem(pinnedId))
            assertNotNull(dao.getItem(recentId))
        } finally {
            engine.updatePreferences(originalPrefs)
            engine.deleteMemory(oldId)
            engine.deleteMemory(pinnedId)
            engine.deleteMemory(recentId)
        }
    }

    @Test
    fun workManager_schedulesAndExecutesInsightRefreshWorker() = runBlocking {
        ProactiveScheduler.schedule(app)
        val workManager = WorkManager.getInstance(app)
        val scheduled = workManager.getWorkInfosForUniqueWork(InsightRefreshWorker.WORK_NAME)
            .get(15, TimeUnit.SECONDS)
        assertTrue("periodic insight work should be scheduled", scheduled.isNotEmpty())
        assertTrue(
            "scheduled work state was ${scheduled.map { it.state }}",
            scheduled.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
        )

        val before = container.preferences.current().lastInsightScanEpochMillis
        val request = OneTimeWorkRequestBuilder<InsightRefreshWorker>().build()
        workManager.enqueue(request).result.get(15, TimeUnit.SECONDS)
        var info: WorkInfo? = null
        withTimeout(45_000) {
            while (true) {
                info = workManager.getWorkInfoById(request.id).get(5, TimeUnit.SECONDS)
                if (info?.state?.isFinished == true) break
                delay(500)
            }
        }
        assertEquals("worker result was ${info?.state}", WorkInfo.State.SUCCEEDED, info?.state)
        val after = container.preferences.current().lastInsightScanEpochMillis
        assertTrue("last insight scan timestamp was not updated", after >= before && after > 0L)
    }

    @Test
    fun proactiveNotifier_postsPrivateNotificationOnDevice() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.grantRuntimePermission(
            app.packageName,
            Manifest.permission.POST_NOTIFICATIONS
        )
        delay(500)

        container.preferences.setNotificationsEnabled(true)
        container.preferences.setImmediateDelivery(true)
        container.preferences.setQuietHoursEnabled(false)
        container.preferences.setDailyDigest(false)
        container.preferences.setMaxDailyOrdinary(10)
        container.preferences.setCooldownMinutes(0)
        container.proactiveNotifier.cancelAll()
        delay(300)

        val title = "Instrumented bill alert"
        val body = "Bill overdue notification body"
        val insightId = container.database.insightDao().insertIgnore(
            InsightEntity(
                dedupKey = "instrumented-notification-${System.nanoTime()}",
                kind = InsightKind.BILL_OVERDUE,
                priority = InsightPriority.P0,
                title = title,
                body = body,
                evidenceJson = "[]",
                analysisPeriod = "2026-12",
                calculationResult = "instrumented",
                dataCompleteness = "Data tercatat",
                reliability = "Tinggi",
                score = 0.9,
                createdAt = Instant.now()
            )
        )
        assertTrue(insightId > 0L)

        container.proactiveNotifier.dispatchPendingInsights(
            now = Instant.now(),
            zone = DateFormats.DEFAULT_ZONE
        )

        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val active = manager.activeNotifications.firstOrNull {
            it.packageName == app.packageName && it.id == insightId.toInt()
        }
        assertNotNull("posted notification missing", active)
        val notification = active!!.notification
        assertEquals(NotificationPolicy.channelAlerts(), notification.channelId)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(title, notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals(body, notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertNotNull(notification.contentIntent)
        val publicVersion = notification.publicVersion
        assertNotNull("private notification should have a public version", publicVersion)
        assertEquals(
            "Poketa",
            publicVersion!!.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        )
        assertNotNull(container.database.insightDao().getById(insightId)?.notifiedAt)
        manager.cancel(insightId.toInt())
    }
}
