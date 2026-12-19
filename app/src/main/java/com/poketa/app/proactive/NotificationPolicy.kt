package com.poketa.app.proactive

import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.data.prefs.UserSettings
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

enum class PolicyDecision { ALLOW, DENY }

data class PolicyResult(val decision: PolicyDecision, val reason: String)

data class PolicyInputs(
    val settings: UserSettings,
    val hasNotificationPermission: Boolean,
    val now: ZonedDateTime,
    val ordinaryNotifiedToday: Int,
    val lastNotifiedAtByKind: Map<InsightKind, Instant?>,
    val lastDigestEpochDay: Long
)

object NotificationPolicy {
    const val DIGEST_NOTIFICATION_ID = 9001

    fun channelFor(kind: InsightKind): String = when (kind) {
        InsightKind.BILL_DUE, InsightKind.BILL_OVERDUE -> channelAlerts()
        InsightKind.BUDGET_WARNING, InsightKind.BUDGET_EXCEEDED -> channelAlerts()
        InsightKind.DATA_INTEGRITY -> channelAlerts()
        InsightKind.SPENDING_ANOMALY -> channelInsights()
        InsightKind.SAVINGS_PROGRESS, InsightKind.SAVINGS_COMPLETED -> channelInsights()
    }

    fun channelAlerts(): String = "poketa_alerts"
    fun channelInsights(): String = "poketa_insights"
    fun channelDigest(): String = "poketa_digest"

    fun isQuietHour(now: ZonedDateTime, settings: UserSettings): Boolean {
        if (!settings.quietHoursEnabled) return false
        val hour = now.hour
        val start = settings.quietStartHour
        val end = settings.quietEndHour
        if (start == end) return false
        return if (start < end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }
    }

    fun channelEnabled(settings: UserSettings, kind: InsightKind): Boolean = when (kind) {
        InsightKind.BILL_DUE, InsightKind.BILL_OVERDUE -> settings.billAlerts
        InsightKind.BUDGET_WARNING, InsightKind.BUDGET_EXCEEDED -> settings.budgetAlerts
        InsightKind.SPENDING_ANOMALY -> settings.spendingChanges
        InsightKind.SAVINGS_PROGRESS, InsightKind.SAVINGS_COMPLETED -> settings.savingsProgress
        InsightKind.DATA_INTEGRITY -> true
    }

    fun decideInsight(inputs: PolicyInputs, kind: InsightKind, priority: InsightPriority): PolicyResult {
        val s = inputs.settings
        if (!s.notificationsEnabled) return PolicyResult(PolicyDecision.DENY, "Notifikasi dinonaktifkan di Pengaturan")
        if (!inputs.hasNotificationPermission) {
            return PolicyResult(PolicyDecision.DENY, "Izin notifikasi belum diberikan")
        }
        if (priority == InsightPriority.P0) {
            return PolicyResult(PolicyDecision.ALLOW, "Prioritas P0: melewati batas, jeda, dan jam tenang")
        }
        if (!channelEnabled(s, kind)) {
            return PolicyResult(PolicyDecision.DENY, "Jenis peringatan ini dimatikan di preferensi")
        }
        if (!s.immediateDelivery) {
            return PolicyResult(PolicyDecision.DENY, "Pengiriman langsung dimatikan; akan masuk ringkasan harian")
        }
        if (isQuietHour(inputs.now, s)) {
            return PolicyResult(PolicyDecision.DENY, "Dalam jam tenang")
        }
        if (s.maxDailyOrdinary <= 0 || inputs.ordinaryNotifiedToday >= s.maxDailyOrdinary) {
            return PolicyResult(PolicyDecision.DENY, "Batas notifikasi biasa harian tercapai")
        }
        val last = inputs.lastNotifiedAtByKind[kind]
        if (last != null && s.cooldownMinutes > 0) {
            val elapsedMinutes = (inputs.now.toInstant().toEpochMilli() - last.toEpochMilli()) / 60000.0
            if (elapsedMinutes < s.cooldownMinutes) {
                return PolicyResult(PolicyDecision.DENY, "Masih dalam jeda ${s.cooldownMinutes} menit untuk jenis ini")
            }
        }
        return PolicyResult(PolicyDecision.ALLOW, "Diizinkan")
    }

    fun decideDigest(inputs: PolicyInputs, todayEpochDay: Long): PolicyResult {
        val s = inputs.settings
        if (!s.notificationsEnabled) return PolicyResult(PolicyDecision.DENY, "Notifikasi dinonaktifkan di Pengaturan")
        if (!inputs.hasNotificationPermission) {
            return PolicyResult(PolicyDecision.DENY, "Izin notifikasi belum diberikan")
        }
        if (!s.dailyDigest) return PolicyResult(PolicyDecision.DENY, "Ringkasan harian dimatikan")
        if (!s.personalInsights) return PolicyResult(PolicyDecision.DENY, "Wawasan pribadi dimatikan")
        if (inputs.lastDigestEpochDay == todayEpochDay) {
            return PolicyResult(PolicyDecision.DENY, "Ringkasan harian hari ini sudah dikirim")
        }
        if (isQuietHour(inputs.now, s)) return PolicyResult(PolicyDecision.DENY, "Dalam jam tenang")
        return PolicyResult(PolicyDecision.ALLOW, "Diizinkan")
    }

    fun quietHoursLabel(settings: UserSettings): String {
        if (!settings.quietHoursEnabled) return "Nonaktif"
        return "%02d:00-%02d:00".format(settings.quietStartHour, settings.quietEndHour)
    }

    fun inQuietRange(hour: Int, settings: UserSettings): Boolean =
        isQuietHour(ZonedDateTime.now().with(LocalTime.of(hour, 0)), settings)
}
