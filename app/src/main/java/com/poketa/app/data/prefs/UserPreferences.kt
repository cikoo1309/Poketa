package com.poketa.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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

    private val defaults = UserSettings()

    private val dataFlow: Flow<Preferences> = context.poketaDataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val settings: Flow<UserSettings> = dataFlow.map { it.toUserSettings(defaults) }

    suspend fun current(): UserSettings = settings.first()

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.poketaDataStore.edit(block)
    }

    suspend fun resetAll() = edit { it.clear() }

    suspend fun setOnboardingCompleted(value: Boolean) = edit { it[UserSettingsKeys.onboardingCompleted] = value }
    suspend fun setThemeMode(value: ThemeMode) = edit { it[UserSettingsKeys.themeMode] = value.key }
    suspend fun setSoundEnabled(value: Boolean) = edit { it[UserSettingsKeys.soundEnabled] = value }
    suspend fun setSoundVolume(value: Float) = edit { it[UserSettingsKeys.soundVolume] = value.coerceIn(0f, 1f) }
    suspend fun setHapticsEnabled(value: Boolean) = edit { it[UserSettingsKeys.hapticsEnabled] = value }
    suspend fun setReducedMotion(value: Boolean) = edit { it[UserSettingsKeys.reducedMotion] = value }
    suspend fun setNotificationsEnabled(value: Boolean) = edit { it[UserSettingsKeys.notificationsEnabled] = value }
    suspend fun setBillAlerts(value: Boolean) = edit { it[UserSettingsKeys.billAlerts] = value }
    suspend fun setBudgetAlerts(value: Boolean) = edit { it[UserSettingsKeys.budgetAlerts] = value }
    suspend fun setSpendingChanges(value: Boolean) = edit { it[UserSettingsKeys.spendingChanges] = value }
    suspend fun setSavingsProgress(value: Boolean) = edit { it[UserSettingsKeys.savingsProgress] = value }
    suspend fun setPersonalInsights(value: Boolean) = edit { it[UserSettingsKeys.personalInsights] = value }
    suspend fun setImmediateDelivery(value: Boolean) = edit { it[UserSettingsKeys.immediateDelivery] = value }
    suspend fun setDailyDigest(value: Boolean) = edit { it[UserSettingsKeys.dailyDigest] = value }
    suspend fun setQuietHoursEnabled(value: Boolean) = edit { it[UserSettingsKeys.quietHoursEnabled] = value }
    suspend fun setQuietStartHour(value: Int) = edit { it[UserSettingsKeys.quietStartHour] = value.coerceIn(0, 23) }
    suspend fun setQuietEndHour(value: Int) = edit { it[UserSettingsKeys.quietEndHour] = value.coerceIn(0, 23) }
    suspend fun setMaxDailyOrdinary(value: Int) = edit { it[UserSettingsKeys.maxDailyOrdinary] = value.coerceIn(0, 10) }
    suspend fun setCooldownMinutes(value: Int) = edit { it[UserSettingsKeys.cooldownMinutes] = value.coerceIn(0, 1440) }
    suspend fun setAiBackend(value: String) = edit { it[UserSettingsKeys.aiBackend] = value }
    suspend fun setLastDigestEpochDay(value: Long) = edit { it[UserSettingsKeys.lastDigestEpochDay] = value }
    suspend fun setLastInsightScanEpochMillis(value: Long) = edit { it[UserSettingsKeys.lastInsightScanEpochMillis] = value }
}
