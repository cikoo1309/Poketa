package com.poketa.app.proactive

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.poketa.app.MainActivity
import com.poketa.app.R
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.util.DateFormats
import com.poketa.app.data.local.PoketaDatabase
import com.poketa.app.data.prefs.UserPreferences
import java.time.Instant
import java.time.ZoneId

class ProactiveNotifier(
    private val context: Context,
    private val prefs: UserPreferences,
    private val db: PoketaDatabase
) {
    private val insightDao = db.insightDao()
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannels()
    }

    fun createChannels() {
        val alerts = NotificationChannel(
            NotificationPolicy.channelAlerts(),
            "Peringatan penting",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Tagihan jatuh tempo, anggaran terlampaui, dan peringatan integritas data."
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }
        val insights = NotificationChannel(
            NotificationPolicy.channelInsights(),
            "Wawasan keuangan",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Perubahan pola pengeluaran dan kemajuan target tabungan."
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }
        val digest = NotificationChannel(
            NotificationPolicy.channelDigest(),
            "Ringkasan harian",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Ringkasan hal yang perlu diperhatikan, maksimal sekali sehari."
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannels(listOf(alerts, insights, digest))
    }

    fun cancelAll() {
        manager.cancelAll()
    }

    fun hasPermission(): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    suspend fun dispatchPendingInsights(
        now: Instant = Instant.now(),
        zone: ZoneId = DateFormats.DEFAULT_ZONE
    ): Int {
        val settings = prefs.current()
        if (!settings.notificationsEnabled) return 0
        if (!hasPermission()) return 0

        val zdt = now.atZone(zone)
        val today = zdt.toLocalDate()
        val startOfDay = today.atStartOfDay(zone).toInstant()
        var ordinaryCount = insightDao.countNotifiedSince(startOfDay)
        val lastByKind = InsightKind.entries.associateWith { kind ->
            insightDao.lastNotifiedAtForKind(kind.name)
        }.toMutableMap()

        var sent = 0
        val pending = insightDao.getUnnotified().sortedWith(
            compareBy<InsightEntity> { priorityRank(it.priority) }.thenByDescending { it.score }
        )
        val notifiedIds = ArrayList<Long>()
        for (insight in pending) {
            val inputs = PolicyInputs(
                settings = settings,
                hasNotificationPermission = true,
                now = zdt,
                ordinaryNotifiedToday = ordinaryCount,
                lastNotifiedAtByKind = lastByKind,
                lastDigestEpochDay = settings.lastDigestEpochDay
            )
            val result = NotificationPolicy.decideInsight(inputs, insight.kind, insight.priority)
            if (result.decision == PolicyDecision.ALLOW) {
                if (postInsight(insight)) {
                    notifiedIds += insight.id
                    sent++
                    if (insight.priority != InsightPriority.P0) {
                        ordinaryCount++
                        lastByKind[insight.kind] = now
                    }
                }
            }
        }
        if (notifiedIds.isNotEmpty()) {
            insightDao.markNotified(notifiedIds, now)
        }

        val digestInputs = PolicyInputs(
            settings = settings,
            hasNotificationPermission = true,
            now = zdt,
            ordinaryNotifiedToday = ordinaryCount,
            lastNotifiedAtByKind = lastByKind,
            lastDigestEpochDay = settings.lastDigestEpochDay
        )
        if (NotificationPolicy.decideDigest(digestInputs, today.toEpochDay()).decision == PolicyDecision.ALLOW) {
            val active = insightDao.getActive().sortedWith(
                compareBy<InsightEntity> { priorityRank(it.priority) }.thenByDescending { it.score }
            )
            if (active.isNotEmpty() && postDigest(active)) {
                prefs.setLastDigestEpochDay(today.toEpochDay())
                sent++
            }
        }
        return sent
    }

    private fun priorityRank(priority: InsightPriority): Int = when (priority) {
        InsightPriority.P0 -> 0
        InsightPriority.P1 -> 1
        InsightPriority.P2 -> 2
        InsightPriority.P3 -> 3
    }

    private fun genericPublicVersion(channelId: String): android.app.Notification {
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_poketa)
            .setContentTitle("Poketa")
            .setContentText("Kamu punya pembaruan. Buka aplikasi untuk melihat detail.")
            .build()
    }

    private fun contentIntent(insightId: Long, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_INSIGHT_ID, insightId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postInsight(insight: InsightEntity): Boolean {
        val channelId = NotificationPolicy.channelFor(insight.kind)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_poketa)
            .setContentTitle(insight.title)
            .setContentText(insight.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(insight.body))
            .setPriority(
                if (insight.priority == InsightPriority.P0 || insight.priority == InsightPriority.P1) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setCategory(
                if (insight.kind == InsightKind.BILL_DUE || insight.kind == InsightKind.BILL_OVERDUE) {
                    NotificationCompat.CATEGORY_REMINDER
                } else if (insight.priority == InsightPriority.P0) {
                    NotificationCompat.CATEGORY_ERROR
                } else {
                    NotificationCompat.CATEGORY_RECOMMENDATION
                }
            )
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(genericPublicVersion(channelId))
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setWhen(insight.createdAt.toEpochMilli())
            .setShowWhen(true)
            .setContentIntent(contentIntent(insight.id, insight.id.toInt()))
        return try {
            manager.notify(insight.id.toInt(), builder.build())
            true
        } catch (e: SecurityException) {
            false
        }
    }

    private fun postDigest(active: List<InsightEntity>): Boolean {
        val channelId = NotificationPolicy.channelDigest()
        val top = active.take(3).joinToString("\n") { "- ${it.title}" }
        val more = if (active.size > 3) "\nDan ${active.size - 3} hal lainnya." else ""
        val body = "Ada ${active.size} hal yang perlu diperhatikan:\n$top$more"
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_poketa)
            .setContentTitle("Ringkasan harian Poketa")
            .setContentText("Ada ${active.size} hal yang perlu diperhatikan hari ini")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(genericPublicVersion(channelId))
            .setAutoCancel(true)
            .setContentIntent(contentIntent(-1L, NotificationPolicy.DIGEST_NOTIFICATION_ID))
        return try {
            manager.notify(NotificationPolicy.DIGEST_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            false
        }
    }

    companion object {
        const val EXTRA_INSIGHT_ID = "insight_id"
    }
}
