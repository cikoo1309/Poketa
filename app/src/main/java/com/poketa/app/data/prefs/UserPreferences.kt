package com.poketa.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.7f,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val billAlerts: Boolean = true,
    val budgetAlerts: Boolean = true,
    val spendingChanges: Boolean = true,
    val savingsProgress: Boolean = true,
    val personalInsights: Boolean = true,
    val immediateDelivery: Boolean = true,
    val dailyDigest: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 21,
    val quietEndHour: Int = 8,
    val maxDailyOrdinary: Int = 2,
    val cooldownMinutes: Int = 360,
    val aiBackend: String = "auto",
    val lastDigestEpochDay: Long = 0L,
    val lastInsightScanEpochMillis: Long = 0L
)

private val Context.poketaDataStore: DataStore<Preferences> by preferencesDataStore(name = "poketa_settings")

class UserPreferences(private val context: Context) {

    private object Keys {
        val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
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

    private val defaults = UserSettings()

    private val dataFlow: Flow<Preferences> = context.poketaDataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val settings: Flow<UserSettings> = dataFlow.map { p ->
        UserSettings(
            onboardingCompleted = p[Keys.onboardingCompleted] ?: defaults.onboardingCompleted,
            soundEnabled = p[Keys.soundEnabled] ?: defaults.soundEnabled,
            soundVolume = (p[Keys.soundVolume] ?: defaults.soundVolume).coerceIn(0f, 1f),
            hapticsEnabled = p[Keys.hapticsEnabled] ?: defaults.hapticsEnabled,
            reducedMotion = p[Keys.reducedMotion] ?: defaults.reducedMotion,
            notificationsEnabled = p[Keys.notificationsEnabled] ?: defaults.notificationsEnabled,
            billAlerts = p[Keys.billAlerts] ?: defaults.billAlerts,
            budgetAlerts = p[Keys.budgetAlerts] ?: defaults.budgetAlerts,
            spendingChanges = p[Keys.spendingChanges] ?: defaults.spendingChanges,
            savingsProgress = p[Keys.savingsProgress] ?: defaults.savingsProgress,
            personalInsights = p[Keys.personalInsights] ?: defaults.personalInsights,
            immediateDelivery = p[Keys.immediateDelivery] ?: defaults.immediateDelivery,
            dailyDigest = p[Keys.dailyDigest] ?: defaults.dailyDigest,
            quietHoursEnabled = p[Keys.quietHoursEnabled] ?: defaults.quietHoursEnabled,
            quietStartHour = (p[Keys.quietStartHour] ?: defaults.quietStartHour).coerceIn(0, 23),
            quietEndHour = (p[Keys.quietEndHour] ?: defaults.quietEndHour).coerceIn(0, 23),
            maxDailyOrdinary = (p[Keys.maxDailyOrdinary] ?: defaults.maxDailyOrdinary).coerceIn(0, 10),
            cooldownMinutes = (p[Keys.cooldownMinutes] ?: defaults.cooldownMinutes).coerceIn(0, 1440),
            aiBackend = p[Keys.aiBackend] ?: defaults.aiBackend,
            lastDigestEpochDay = p[Keys.lastDigestEpochDay] ?: defaults.lastDigestEpochDay,
            lastInsightScanEpochMillis = p[Keys.lastInsightScanEpochMillis] ?: defaults.lastInsightScanEpochMillis
        )
    }

    suspend fun current(): UserSettings = settings.first()

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.poketaDataStore.edit(block)
    }

    suspend fun resetAll() = edit { it.clear() }

    suspend fun setOnboardingCompleted(value: Boolean) = edit { it[Keys.onboardingCompleted] = value }
    suspend fun setSoundEnabled(value: Boolean) = edit { it[Keys.soundEnabled] = value }
    suspend fun setSoundVolume(value: Float) = edit { it[Keys.soundVolume] = value.coerceIn(0f, 1f) }
    suspend fun setHapticsEnabled(value: Boolean) = edit { it[Keys.hapticsEnabled] = value }
    suspend fun setReducedMotion(value: Boolean) = edit { it[Keys.reducedMotion] = value }
    suspend fun setNotificationsEnabled(value: Boolean) = edit { it[Keys.notificationsEnabled] = value }
    suspend fun setBillAlerts(value: Boolean) = edit { it[Keys.billAlerts] = value }
    suspend fun setBudgetAlerts(value: Boolean) = edit { it[Keys.budgetAlerts] = value }
    suspend fun setSpendingChanges(value: Boolean) = edit { it[Keys.spendingChanges] = value }
    suspend fun setSavingsProgress(value: Boolean) = edit { it[Keys.savingsProgress] = value }
    suspend fun setPersonalInsights(value: Boolean) = edit { it[Keys.personalInsights] = value }
    suspend fun setImmediateDelivery(value: Boolean) = edit { it[Keys.immediateDelivery] = value }
    suspend fun setDailyDigest(value: Boolean) = edit { it[Keys.dailyDigest] = value }
    suspend fun setQuietHoursEnabled(value: Boolean) = edit { it[Keys.quietHoursEnabled] = value }
    suspend fun setQuietStartHour(value: Int) = edit { it[Keys.quietStartHour] = value.coerceIn(0, 23) }
    suspend fun setQuietEndHour(value: Int) = edit { it[Keys.quietEndHour] = value.coerceIn(0, 23) }
    suspend fun setMaxDailyOrdinary(value: Int) = edit { it[Keys.maxDailyOrdinary] = value.coerceIn(0, 10) }
    suspend fun setCooldownMinutes(value: Int) = edit { it[Keys.cooldownMinutes] = value.coerceIn(0, 1440) }
    suspend fun setAiBackend(value: String) = edit { it[Keys.aiBackend] = value }
    suspend fun setLastDigestEpochDay(value: Long) = edit { it[Keys.lastDigestEpochDay] = value }
    suspend fun setLastInsightScanEpochMillis(value: Long) = edit { it[Keys.lastInsightScanEpochMillis] = value }
}
