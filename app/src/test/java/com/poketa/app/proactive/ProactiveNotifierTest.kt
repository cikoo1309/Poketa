package com.poketa.app.proactive

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.data.local.PoketaDatabase
import com.poketa.app.data.prefs.UserPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProactiveNotifierTest {
    private lateinit var app: Application
    private lateinit var db: PoketaDatabase
    private lateinit var prefs: UserPreferences
    private lateinit var notifier: ProactiveNotifier
    private lateinit var manager: NotificationManager
    private lateinit var shadowManager: ShadowNotificationManager

    private val zone: ZoneId = ZoneId.of("Asia/Jakarta")

    @Before
    fun setUp() = runBlocking {
        app = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(app, PoketaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = UserPreferences(app)
        prefs.resetAll()
        notifier = ProactiveNotifier(app, prefs, db)
        manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowManager = shadowOf(manager)
        shadowManager.setNotificationsEnabled(true)
        grantPermission()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant()

    private fun grantPermission() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun denyPermission() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private suspend fun configure(
        dailyDigest: Boolean = false,
        quietHours: Boolean = false,
        maxDailyOrdinary: Int = 2,
        immediateDelivery: Boolean = true
    ) {
        prefs.setDailyDigest(dailyDigest)
        prefs.setQuietHoursEnabled(quietHours)
        prefs.setMaxDailyOrdinary(maxDailyOrdinary)
        prefs.setImmediateDelivery(immediateDelivery)
    }

    private suspend fun insertInsight(
        dedupKey: String,
        kind: InsightKind,
        priority: InsightPriority,
        score: Double = 0.5,
        title: String = "Judul $dedupKey",
        body: String = "Isi $dedupKey",
        createdAt: Instant = at(20, 1),
        dismissedAt: Instant? = null
    ): Long = db.insightDao().insertIgnore(
        InsightEntity(
            dedupKey = dedupKey,
            kind = kind,
            priority = priority,
            title = title,
            body = body,
            evidenceJson = "[]",
            analysisPeriod = "2026-12",
            calculationResult = "hasil",
            dataCompleteness = "Data tercatat",
            reliability = "Tinggi",
            score = score,
            createdAt = createdAt,
            dismissedAt = dismissedAt
        )
    )

    @Test
    fun init_createsPrivateChannelsWithExpectedImportance() {
        val channels = shadowManager.notificationChannels.associateBy { it.id }

        assertEquals(3, channels.size)
        assertEquals(
            NotificationManager.IMPORTANCE_HIGH,
            channels.getValue(NotificationPolicy.channelAlerts()).importance
        )
        assertEquals(
            NotificationManager.IMPORTANCE_DEFAULT,
            channels.getValue(NotificationPolicy.channelInsights()).importance
        )
        assertEquals(
            NotificationManager.IMPORTANCE_DEFAULT,
            channels.getValue(NotificationPolicy.channelDigest()).importance
        )
        channels.values.forEach { channel ->
            assertEquals(Notification.VISIBILITY_PRIVATE, channel.lockscreenVisibility)
            assertTrue(channel.name.toString().isNotBlank())
            assertTrue(!channel.description.isNullOrBlank())
        }
    }

    @Test
    fun dispatch_postsEligibleInsightWithPrivateVisibilityAndGenericPublicVersion() = runBlocking {
        configure()
        val createdAt = at(20, 1)
        val id = insertInsight(
            dedupKey = "bill-due-1",
            kind = InsightKind.BILL_DUE,
            priority = InsightPriority.P1,
            score = 0.8,
            title = "Tagihan Listrik jatuh tempo",
            body = "Tagihan Listrik Rp 350.000 jatuh tempo besok.",
            createdAt = createdAt
        )
        val now = at(20, 10)

        val sent = notifier.dispatchPendingInsights(now, zone)

        assertEquals(1, sent)
        assertEquals(1, shadowManager.size())
        val notification = shadowManager.getNotification(id.toInt())!!
        assertEquals(NotificationPolicy.channelAlerts(), notification.channelId)
        assertEquals(Notification.CATEGORY_REMINDER, notification.category)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(createdAt.toEpochMilli(), notification.`when`)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals(
            "Tagihan Listrik jatuh tempo",
            notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        )
        assertEquals(
            "Tagihan Listrik Rp 350.000 jatuh tempo besok.",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        )

        val publicVersion = notification.publicVersion
        assertNotNull(publicVersion)
        assertEquals(
            "Poketa",
            publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        )
        val publicText = publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertEquals("Kamu punya pembaruan. Buka aplikasi untuk melihat detail.", publicText)
        assertFalse(publicText.contains("Rp"))
        assertFalse(publicText.contains("Listrik"))

        val intent = shadowOf(notification.contentIntent).savedIntent
        assertEquals(id, intent.getLongExtra(ProactiveNotifier.EXTRA_INSIGHT_ID, -1L))
        assertEquals(now, db.insightDao().getById(id)!!.notifiedAt)
    }

    @Test
    fun dispatch_respectsDailyCapAndPrioritizesHigherRankedInsights() = runBlocking {
        configure(maxDailyOrdinary = 2)
        val budget = insertInsight("budget-warning", InsightKind.BUDGET_WARNING, InsightPriority.P1, score = 0.6)
        val bill = insertInsight("bill-due", InsightKind.BILL_DUE, InsightPriority.P1, score = 0.9)
        val anomaly = insertInsight("anomaly", InsightKind.SPENDING_ANOMALY, InsightPriority.P2, score = 0.99)

        val sent = notifier.dispatchPendingInsights(at(20, 10), zone)

        assertEquals(2, sent)
        assertEquals(2, shadowManager.size())
        assertNotNull(shadowManager.getNotification(bill.toInt()))
        assertNotNull(shadowManager.getNotification(budget.toInt()))
        assertNull(shadowManager.getNotification(anomaly.toInt()))
        assertNotNull(db.insightDao().getById(bill)!!.notifiedAt)
        assertNotNull(db.insightDao().getById(budget)!!.notifiedAt)
        assertNull(db.insightDao().getById(anomaly)!!.notifiedAt)

        val savings = insertInsight("savings", InsightKind.SAVINGS_PROGRESS, InsightPriority.P3, score = 1.0)
        val secondRun = notifier.dispatchPendingInsights(at(20, 11), zone)
        assertEquals(0, secondRun)
        assertNull(db.insightDao().getById(savings)!!.notifiedAt)
    }

    @Test
    fun dispatch_respectsChannelPreference() = runBlocking {
        configure()
        prefs.setBillAlerts(false)
        val bill = insertInsight("bill", InsightKind.BILL_DUE, InsightPriority.P1, score = 0.9)
        val budget = insertInsight("budget", InsightKind.BUDGET_WARNING, InsightPriority.P2, score = 0.8)

        val sent = notifier.dispatchPendingInsights(at(20, 10), zone)

        assertEquals(1, sent)
        assertNull(shadowManager.getNotification(bill.toInt()))
        assertNotNull(shadowManager.getNotification(budget.toInt()))
        assertNull(db.insightDao().getById(bill)!!.notifiedAt)
        assertNotNull(db.insightDao().getById(budget)!!.notifiedAt)
    }

    @Test
    fun dispatch_p0BypassesQuietHoursCapsAndImmediateDeliveryWithoutCountingAsOrdinary() = runBlocking {
        configure(maxDailyOrdinary = 0, immediateDelivery = false, quietHours = true)
        val p0 = insertInsight(
            dedupKey = "integrity",
            kind = InsightKind.DATA_INTEGRITY,
            priority = InsightPriority.P0,
            title = "Data keuangan perlu dicek",
            body = "Ada transaksi yang perlu ditinjau."
        )
        val ordinary = insertInsight("bill", InsightKind.BILL_DUE, InsightPriority.P1, score = 0.9)
        val now = at(20, 22)

        val sent = notifier.dispatchPendingInsights(now, zone)

        assertEquals(1, sent)
        assertEquals(1, shadowManager.size())
        val notification = shadowManager.getNotification(p0.toInt())!!
        assertEquals(NotificationPolicy.channelAlerts(), notification.channelId)
        assertEquals(Notification.CATEGORY_ERROR, notification.category)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(now, db.insightDao().getById(p0)!!.notifiedAt)
        assertNull(db.insightDao().getById(ordinary)!!.notifiedAt)
        assertEquals(0, db.insightDao().countNotifiedSince(at(20, 0)))
    }

    @Test
    fun dispatch_cooldownIsPerKindAcrossRuns() = runBlocking {
        configure(maxDailyOrdinary = 3)
        val first = insertInsight("bill-1", InsightKind.BILL_DUE, InsightPriority.P1, score = 0.9, createdAt = at(20, 10))
        val sent1 = notifier.dispatchPendingInsights(at(20, 10), zone)
        assertEquals(1, sent1)
        assertEquals(at(20, 10), db.insightDao().getById(first)!!.notifiedAt)

        val blocked = insertInsight(
            "bill-2",
            InsightKind.BILL_DUE,
            InsightPriority.P1,
            score = 0.9,
            createdAt = at(20, 10, 1)
        )
        val sent2 = notifier.dispatchPendingInsights(at(20, 10, 5), zone)
        assertEquals(0, sent2)
        assertNull(db.insightDao().getById(blocked)!!.notifiedAt)

        val otherKind = insertInsight(
            "budget-1",
            InsightKind.BUDGET_WARNING,
            InsightPriority.P2,
            score = 0.7,
            createdAt = at(20, 10, 2)
        )
        val sent3 = notifier.dispatchPendingInsights(at(20, 10, 6), zone)
        assertEquals(1, sent3)
        assertEquals(at(20, 10, 6), db.insightDao().getById(otherKind)!!.notifiedAt)

        val sent4 = notifier.dispatchPendingInsights(at(20, 16, 35), zone)
        assertEquals(1, sent4)
        assertEquals(at(20, 16, 35), db.insightDao().getById(blocked)!!.notifiedAt)
    }

    @Test
    fun dispatch_quietHoursDeferOrdinaryAndDigestUntilWindowEnds() = runBlocking {
        configure(quietHours = true, dailyDigest = true)
        val id = insertInsight("bill-q", InsightKind.BILL_DUE, InsightPriority.P1, score = 0.9)

        val night = notifier.dispatchPendingInsights(at(20, 22), zone)
        assertEquals(0, night)
        assertEquals(0, shadowManager.size())
        assertNull(db.insightDao().getById(id)!!.notifiedAt)

        val morningNow = at(21, 8)
        val morningSent = notifier.dispatchPendingInsights(morningNow, zone)
        assertEquals(2, morningSent)
        assertNotNull(shadowManager.getNotification(id.toInt()))
        assertNotNull(shadowManager.getNotification(NotificationPolicy.DIGEST_NOTIFICATION_ID))
        assertEquals(morningNow, db.insightDao().getById(id)!!.notifiedAt)
    }

    @Test
    fun dispatch_digestPostedOncePerDaySeparateFromOrdinaryCap() = runBlocking {
        configure(quietHours = false, maxDailyOrdinary = 1, dailyDigest = true)
        val bill = insertInsight(
            "bill",
            InsightKind.BILL_DUE,
            InsightPriority.P1,
            score = 0.9,
            title = "Tagihan Listrik"
        )
        val budget = insertInsight(
            "budget",
            InsightKind.BUDGET_WARNING,
            InsightPriority.P2,
            score = 0.8,
            title = "Anggaran Makan"
        )
        val anomaly = insertInsight(
            "anomaly",
            InsightKind.SPENDING_ANOMALY,
            InsightPriority.P2,
            score = 0.5,
            title = "Pengeluaran Transportasi"
        )
        val savings = insertInsight(
            "savings",
            InsightKind.SAVINGS_PROGRESS,
            InsightPriority.P3,
            score = 0.7,
            title = "Target Dana Darurat"
        )
        val day1 = at(20, 10)

        val sent1 = notifier.dispatchPendingInsights(day1, zone)

        assertEquals(2, sent1)
        assertNotNull(shadowManager.getNotification(bill.toInt()))
        assertNull(shadowManager.getNotification(budget.toInt()))
        val digest = shadowManager.getNotification(NotificationPolicy.DIGEST_NOTIFICATION_ID)!!
        assertEquals(NotificationPolicy.channelDigest(), digest.channelId)
        assertEquals(Notification.CATEGORY_STATUS, digest.category)
        assertEquals(Notification.VISIBILITY_PRIVATE, digest.visibility)
        assertNotNull(digest.publicVersion)
        assertEquals(
            "Ringkasan harian Poketa",
            digest.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        )
        assertEquals(
            "Ada 4 hal yang perlu diperhatikan hari ini",
            digest.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        )
        val bigText = digest.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        assertTrue(bigText.contains("Ada 4 hal yang perlu diperhatikan:"))
        assertTrue(bigText.contains("- Tagihan Listrik"))
        assertTrue(bigText.contains("- Anggaran Makan"))
        assertTrue(bigText.contains("- Pengeluaran Transportasi"))
        assertTrue(bigText.contains("Dan 1 hal lainnya."))
        assertFalse(bigText.contains("Target Dana Darurat"))
        assertEquals(LocalDate.of(2026, 12, 20).toEpochDay(), prefs.current().lastDigestEpochDay)

        val newBill = insertInsight(
            "bill-2",
            InsightKind.BILL_DUE,
            InsightPriority.P1,
            score = 0.95,
            title = "Tagihan Air",
            createdAt = at(20, 2)
        )
        val sent2 = notifier.dispatchPendingInsights(at(20, 11), zone)
        assertEquals(0, sent2)
        assertNull(db.insightDao().getById(newBill)!!.notifiedAt)
        assertNull(db.insightDao().getById(savings)!!.notifiedAt)
        assertEquals(2, shadowManager.size())

        val sent3 = notifier.dispatchPendingInsights(at(21, 10), zone)
        assertEquals(2, sent3)
        assertEquals(at(21, 10), db.insightDao().getById(newBill)!!.notifiedAt)
        assertEquals(LocalDate.of(2026, 12, 21).toEpochDay(), prefs.current().lastDigestEpochDay)
        val digest2 = shadowManager.getNotification(NotificationPolicy.DIGEST_NOTIFICATION_ID)!!
        val bigText2 = digest2.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        assertTrue(bigText2.contains("Ada 5 hal yang perlu diperhatikan:"))
        assertTrue(bigText2.contains("- Tagihan Air"))
        assertTrue(bigText2.contains("Dan 2 hal lainnya."))
    }

    @Test
    fun dispatch_withNoActiveInsights_DoesNotPostDigest() = runBlocking {
        configure(dailyDigest = true)
        insertInsight("dismissed", InsightKind.BILL_DUE, InsightPriority.P1, dismissedAt = at(20, 1))

        val sent = notifier.dispatchPendingInsights(at(20, 10), zone)

        assertEquals(0, sent)
        assertEquals(0, shadowManager.size())
        assertEquals(0L, prefs.current().lastDigestEpochDay)
    }

    @Test
    fun dispatch_handlesPermissionRevocationMasterSwitchAndDismissedInsights() = runBlocking {
        configure()
        denyPermission()
        val eligible = insertInsight("bill", InsightKind.BILL_DUE, InsightPriority.P1, score = 0.9)
        assertEquals(0, notifier.dispatchPendingInsights(at(20, 10), zone))
        assertEquals(0, shadowManager.size())
        assertNull(db.insightDao().getById(eligible)!!.notifiedAt)
        assertFalse(notifier.hasPermission())

        grantPermission()
        val dismissed = insertInsight(
            "dismissed",
            InsightKind.BUDGET_WARNING,
            InsightPriority.P2,
            score = 0.8,
            dismissedAt = at(20, 1)
        )
        val sent1 = notifier.dispatchPendingInsights(at(20, 10), zone)
        assertEquals(1, sent1)
        assertEquals(1, shadowManager.size())
        assertNotNull(shadowManager.getNotification(eligible.toInt()))
        assertNull(shadowManager.getNotification(dismissed.toInt()))
        assertNull(db.insightDao().getById(dismissed)!!.notifiedAt)

        shadowManager.setNotificationsEnabled(false)
        assertFalse(notifier.hasPermission())
        val second = insertInsight("budget-2", InsightKind.BUDGET_WARNING, InsightPriority.P2, score = 0.7)
        assertEquals(0, notifier.dispatchPendingInsights(at(20, 10, 5), zone))
        assertNull(db.insightDao().getById(second)!!.notifiedAt)

        shadowManager.setNotificationsEnabled(true)
        prefs.setNotificationsEnabled(false)
        assertEquals(0, notifier.dispatchPendingInsights(at(20, 10, 6), zone))
        assertNull(db.insightDao().getById(second)!!.notifiedAt)

        prefs.setNotificationsEnabled(true)
        val sent2 = notifier.dispatchPendingInsights(at(20, 10, 7), zone)
        assertEquals(1, sent2)
        assertNotNull(shadowManager.getNotification(second.toInt()))
    }

    @Test
    fun cancelAll_removesPostedNotifications() = runBlocking {
        configure()
        insertInsight("bill", InsightKind.BILL_DUE, InsightPriority.P1, score = 0.9)
        assertEquals(1, notifier.dispatchPendingInsights(at(20, 10), zone))
        assertEquals(1, shadowManager.size())

        notifier.cancelAll()

        assertEquals(0, shadowManager.size())
    }
}
