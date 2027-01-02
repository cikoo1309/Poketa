package com.poketa.app.data.prefs

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

internal object UserSettingsKeys {
    val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
    val themeMode = stringPreferencesKey("theme_mode")
    val soundEnabled = booleanPreferencesKey("sound_enabled")
    val soundVolume = floatPreferencesKey("sound_volume")
    val hapticsEnabled = booleanPreferencesKey("haptics_enabled")
    val reducedMotion = booleanPreferencesKey("reduced_motion")
    val notificationsEnabled = booleanPreferencesKey("notifications_enabled")
    val billAlerts = booleanPreferencesKey("bill_alerts")
    val budgetAlerts = booleanPreferencesKey("budget_alerts")
    val spendingChanges = booleanPreferencesKey("spending_changes")
    val savingsProgress = booleanPreferencesKey("savings_progress")
    val personalInsights = booleanPreferencesKey("personal_insights")
    val immediateDelivery = booleanPreferencesKey("immediate_delivery")
    val dailyDigest = booleanPreferencesKey("daily_digest")
    val quietHoursEnabled = booleanPreferencesKey("quiet_hours_enabled")
    val quietStartHour = intPreferencesKey("quiet_start_hour")
    val quietEndHour = intPreferencesKey("quiet_end_hour")
    val maxDailyOrdinary = intPreferencesKey("max_daily_ordinary")
    val cooldownMinutes = intPreferencesKey("cooldown_minutes")
    val aiBackend = stringPreferencesKey("ai_backend")
    val lastDigestEpochDay = longPreferencesKey("last_digest_epoch_day")
    val lastInsightScanEpochMillis = longPreferencesKey("last_insight_scan_epoch_millis")
}

internal fun Preferences.toUserSettings(defaults: UserSettings = UserSettings()): UserSettings =
    UserSettings(
        onboardingCompleted = this[UserSettingsKeys.onboardingCompleted] ?: defaults.onboardingCompleted,
        themeMode = this[UserSettingsKeys.themeMode]?.let(ThemeMode::fromKey) ?: defaults.themeMode,
        soundEnabled = this[UserSettingsKeys.soundEnabled] ?: defaults.soundEnabled,
        soundVolume = (this[UserSettingsKeys.soundVolume] ?: defaults.soundVolume).coerceIn(0f, 1f),
        hapticsEnabled = this[UserSettingsKeys.hapticsEnabled] ?: defaults.hapticsEnabled,
        reducedMotion = this[UserSettingsKeys.reducedMotion] ?: defaults.reducedMotion,
        notificationsEnabled = this[UserSettingsKeys.notificationsEnabled] ?: defaults.notificationsEnabled,
        billAlerts = this[UserSettingsKeys.billAlerts] ?: defaults.billAlerts,
        budgetAlerts = this[UserSettingsKeys.budgetAlerts] ?: defaults.budgetAlerts,
        spendingChanges = this[UserSettingsKeys.spendingChanges] ?: defaults.spendingChanges,
        savingsProgress = this[UserSettingsKeys.savingsProgress] ?: defaults.savingsProgress,
        personalInsights = this[UserSettingsKeys.personalInsights] ?: defaults.personalInsights,
        immediateDelivery = this[UserSettingsKeys.immediateDelivery] ?: defaults.immediateDelivery,
        dailyDigest = this[UserSettingsKeys.dailyDigest] ?: defaults.dailyDigest,
        quietHoursEnabled = this[UserSettingsKeys.quietHoursEnabled] ?: defaults.quietHoursEnabled,
        quietStartHour = (this[UserSettingsKeys.quietStartHour] ?: defaults.quietStartHour).coerceIn(0, 23),
        quietEndHour = (this[UserSettingsKeys.quietEndHour] ?: defaults.quietEndHour).coerceIn(0, 23),
        maxDailyOrdinary = (this[UserSettingsKeys.maxDailyOrdinary] ?: defaults.maxDailyOrdinary).coerceIn(0, 10),
        cooldownMinutes = (this[UserSettingsKeys.cooldownMinutes] ?: defaults.cooldownMinutes).coerceIn(0, 1440),
        aiBackend = this[UserSettingsKeys.aiBackend] ?: defaults.aiBackend,
        lastDigestEpochDay = this[UserSettingsKeys.lastDigestEpochDay] ?: defaults.lastDigestEpochDay,
        lastInsightScanEpochMillis = this[UserSettingsKeys.lastInsightScanEpochMillis] ?: defaults.lastInsightScanEpochMillis
    )
