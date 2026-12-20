package com.poketa.app.proactive

import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.data.prefs.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class NotificationPolicyTest {

    private val zone: ZoneId = ZoneId.of("Asia/Jakarta")

    private fun at(hour: Int, minute: Int = 0): ZonedDateTime =
        ZonedDateTime.of(2026, 12, 20, hour, minute, 0, 0, zone)

    private fun inputs(
        settings: UserSettings = UserSettings(),
        now: ZonedDateTime = at(10),
        permission: Boolean = true,
        ordinaryToday: Int = 0,
        lastByKind: Map<InsightKind, Instant?> = emptyMap(),
        lastDigestDay: Long = 0L
    ) = PolicyInputs(
        settings = settings,
        hasNotificationPermission = permission,
        now = now,
        ordinaryNotifiedToday = ordinaryToday,
        lastNotifiedAtByKind = lastByKind,
        lastDigestEpochDay = lastDigestDay
    )

    @Test
    fun quietHours_handlesOvernightWindowAndBoundaries() {
        val settings = UserSettings(quietHoursEnabled = true, quietStartHour = 21, quietEndHour = 8)
        assertTrue(NotificationPolicy.isQuietHour(at(21), settings))
        assertTrue(NotificationPolicy.isQuietHour(at(23, 59), settings))
        assertTrue(NotificationPolicy.isQuietHour(at(0), settings))
        assertTrue(NotificationPolicy.isQuietHour(at(7, 59), settings))
        assertFalse(NotificationPolicy.isQuietHour(at(8), settings))
        assertFalse(NotificationPolicy.isQuietHour(at(20, 59), settings))
    }

    @Test
    fun quietHours_daytimeWindowAndDisabledState() {
        val daytime = UserSettings(quietHoursEnabled = true, quietStartHour = 13, quietEndHour = 15)
        assertFalse(NotificationPolicy.isQuietHour(at(12, 59), daytime))
        assertTrue(NotificationPolicy.isQuietHour(at(13), daytime))
        assertTrue(NotificationPolicy.isQuietHour(at(14, 59), daytime))
        assertFalse(NotificationPolicy.isQuietHour(at(15), daytime))

        val disabled = UserSettings(quietHoursEnabled = false)
        assertFalse(NotificationPolicy.isQuietHour(at(23), disabled))

        val zeroLength = UserSettings(quietHoursEnabled = true, quietStartHour = 21, quietEndHour = 21)
        assertFalse(NotificationPolicy.isQuietHour(at(21), zeroLength))
    }

    @Test
    fun channelMapping_groupsAlertsAndInsights() {
        assertEquals(NotificationPolicy.channelAlerts(), NotificationPolicy.channelFor(InsightKind.BILL_DUE))
        assertEquals(NotificationPolicy.channelAlerts(), NotificationPolicy.channelFor(InsightKind.BILL_OVERDUE))
        assertEquals(NotificationPolicy.channelAlerts(), NotificationPolicy.channelFor(InsightKind.BUDGET_WARNING))
        assertEquals(NotificationPolicy.channelAlerts(), NotificationPolicy.channelFor(InsightKind.BUDGET_EXCEEDED))
        assertEquals(NotificationPolicy.channelAlerts(), NotificationPolicy.channelFor(InsightKind.DATA_INTEGRITY))
        assertEquals(NotificationPolicy.channelInsights(), NotificationPolicy.channelFor(InsightKind.SPENDING_ANOMALY))
        assertEquals(NotificationPolicy.channelInsights(), NotificationPolicy.channelFor(InsightKind.SAVINGS_PROGRESS))
        assertEquals(NotificationPolicy.channelInsights(), NotificationPolicy.channelFor(InsightKind.SAVINGS_COMPLETED))
    }

    @Test
    fun ordinaryInsight_allowedWhenAllConditionsPass() {
        val result = NotificationPolicy.decideInsight(
            inputs(),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.ALLOW, result.decision)
    }

    @Test
    fun masterSwitchAndPermission_blockEverythingIncludingP0() {
        val disabled = NotificationPolicy.decideInsight(
            inputs(settings = UserSettings(notificationsEnabled = false)),
            InsightKind.DATA_INTEGRITY,
            InsightPriority.P0
        )
        assertEquals(PolicyDecision.DENY, disabled.decision)

        val noPermission = NotificationPolicy.decideInsight(
            inputs(permission = false),
            InsightKind.DATA_INTEGRITY,
            InsightPriority.P0
        )
        assertEquals(PolicyDecision.DENY, noPermission.decision)
    }

    @Test
    fun p0_bypassesChannelQuietHoursDailyCapCooldownAndImmediateDelivery() {
        val settings = UserSettings(
            immediateDelivery = false,
            quietHoursEnabled = true,
            quietStartHour = 21,
            quietEndHour = 8,
            maxDailyOrdinary = 0,
            cooldownMinutes = 360
        )
        val result = NotificationPolicy.decideInsight(
            inputs(
                settings = settings,
                now = at(23),
                ordinaryToday = 99,
                lastByKind = mapOf(InsightKind.DATA_INTEGRITY to at(22).toInstant())
            ),
            InsightKind.DATA_INTEGRITY,
            InsightPriority.P0
        )
        assertEquals(PolicyDecision.ALLOW, result.decision)
    }

    @Test
    fun channelPreferences_disableTheirOwnKindsOnly() {
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideInsight(
                inputs(settings = UserSettings(billAlerts = false)),
                InsightKind.BILL_OVERDUE,
                InsightPriority.P1
            ).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideInsight(
                inputs(settings = UserSettings(budgetAlerts = false)),
                InsightKind.BUDGET_EXCEEDED,
                InsightPriority.P1
            ).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideInsight(
                inputs(settings = UserSettings(spendingChanges = false)),
                InsightKind.SPENDING_ANOMALY,
                InsightPriority.P2
            ).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideInsight(
                inputs(settings = UserSettings(savingsProgress = false)),
                InsightKind.SAVINGS_PROGRESS,
                InsightPriority.P3
            ).decision
        )
        assertEquals(
            PolicyDecision.ALLOW,
            NotificationPolicy.decideInsight(
                inputs(settings = UserSettings(savingsProgress = false)),
                InsightKind.BILL_DUE,
                InsightPriority.P1
            ).decision
        )
    }

    @Test
    fun immediateDeliveryOff_defersOrdinaryInsightsToDigest() {
        val result = NotificationPolicy.decideInsight(
            inputs(settings = UserSettings(immediateDelivery = false)),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.DENY, result.decision)
    }

    @Test
    fun quietHours_blockOrdinaryInsightsOnly() {
        val result = NotificationPolicy.decideInsight(
            inputs(now = at(22)),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.DENY, result.decision)
    }

    @Test
    fun dailyCap_blocksOnceOrdinaryLimitReached() {
        val below = NotificationPolicy.decideInsight(
            inputs(ordinaryToday = 1),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.ALLOW, below.decision)

        val atLimit = NotificationPolicy.decideInsight(
            inputs(ordinaryToday = 2),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.DENY, atLimit.decision)

        val zeroLimit = NotificationPolicy.decideInsight(
            inputs(settings = UserSettings(maxDailyOrdinary = 0), ordinaryToday = 0),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.DENY, zeroLimit.decision)
    }

    @Test
    fun cooldown_isPerKindAndConfigurable() {
        val withinCooldown = NotificationPolicy.decideInsight(
            inputs(
                now = at(10),
                lastByKind = mapOf(InsightKind.BILL_DUE to at(9).toInstant())
            ),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.DENY, withinCooldown.decision)

        val outsideCooldown = NotificationPolicy.decideInsight(
            inputs(
                now = at(10),
                lastByKind = mapOf(InsightKind.BILL_DUE to at(3).toInstant())
            ),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.ALLOW, outsideCooldown.decision)

        val otherKindUnaffected = NotificationPolicy.decideInsight(
            inputs(
                now = at(10),
                lastByKind = mapOf(InsightKind.BILL_DUE to at(9).toInstant())
            ),
            InsightKind.BUDGET_WARNING,
            InsightPriority.P2
        )
        assertEquals(PolicyDecision.ALLOW, otherKindUnaffected.decision)

        val cooldownDisabled = NotificationPolicy.decideInsight(
            inputs(
                settings = UserSettings(cooldownMinutes = 0),
                now = at(10),
                lastByKind = mapOf(InsightKind.BILL_DUE to at(9, 59).toInstant())
            ),
            InsightKind.BILL_DUE,
            InsightPriority.P1
        )
        assertEquals(PolicyDecision.ALLOW, cooldownDisabled.decision)
    }

    @Test
    fun digest_allowedOncePerDayWhenConditionsPass() {
        val now = at(10)
        val today = now.toLocalDate().toEpochDay()
        assertEquals(
            PolicyDecision.ALLOW,
            NotificationPolicy.decideDigest(inputs(now = now, lastDigestDay = today - 1), today).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideDigest(inputs(now = now, lastDigestDay = today), today).decision
        )
    }

    @Test
    fun digest_respectsSwitchesPermissionQuietHoursAndAlreadySent() {
        val now = at(10)
        val today = now.toLocalDate().toEpochDay()
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideDigest(
                inputs(settings = UserSettings(dailyDigest = false), now = now),
                today
            ).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideDigest(
                inputs(settings = UserSettings(personalInsights = false), now = now),
                today
            ).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideDigest(
                inputs(settings = UserSettings(notificationsEnabled = false), now = now),
                today
            ).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideDigest(inputs(permission = false, now = now), today).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideDigest(inputs(now = at(22)), today).decision
        )
        assertEquals(
            PolicyDecision.DENY,
            NotificationPolicy.decideDigest(inputs(now = now, lastDigestDay = today), today).decision
        )
    }

    @Test
    fun quietHoursLabel_formatsRangeOrDisabled() {
        assertEquals("Nonaktif", NotificationPolicy.quietHoursLabel(UserSettings(quietHoursEnabled = false)))
        assertEquals(
            "21:00-08:00",
            NotificationPolicy.quietHoursLabel(
                UserSettings(quietHoursEnabled = true, quietStartHour = 21, quietEndHour = 8)
            )
        )
    }
}
