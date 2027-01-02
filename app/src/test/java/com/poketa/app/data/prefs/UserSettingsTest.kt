package com.poketa.app.data.prefs

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Test

class UserSettingsTest {

    @Test
    fun emptyPreferences_mapsToDefaults() {
        assertEquals(UserSettings(), emptyPreferences().toUserSettings())
    }

    @Test
    fun storedValues_mapAllFields() {
        val prefs = preferencesOf(
            UserSettingsKeys.onboardingCompleted to true,
            UserSettingsKeys.themeMode to "dark",
            UserSettingsKeys.soundEnabled to false,
            UserSettingsKeys.soundVolume to 0.25f,
            UserSettingsKeys.hapticsEnabled to false,
            UserSettingsKeys.reducedMotion to true,
            UserSettingsKeys.notificationsEnabled to false,
            UserSettingsKeys.billAlerts to false,
            UserSettingsKeys.budgetAlerts to false,
            UserSettingsKeys.spendingChanges to false,
            UserSettingsKeys.savingsProgress to false,
            UserSettingsKeys.personalInsights to false,
            UserSettingsKeys.immediateDelivery to false,
            UserSettingsKeys.dailyDigest to false,
            UserSettingsKeys.quietHoursEnabled to false,
            UserSettingsKeys.quietStartHour to 22,
            UserSettingsKeys.quietEndHour to 7,
            UserSettingsKeys.maxDailyOrdinary to 4,
            UserSettingsKeys.cooldownMinutes to 90,
            UserSettingsKeys.aiBackend to "qwen3-0.6b-w4a32",
            UserSettingsKeys.lastDigestEpochDay to 20_000L,
            UserSettingsKeys.lastInsightScanEpochMillis to 1_234_567L
        )

        val expected = UserSettings(
            onboardingCompleted = true,
            themeMode = ThemeMode.DARK,
            soundEnabled = false,
            soundVolume = 0.25f,
            hapticsEnabled = false,
            reducedMotion = true,
            notificationsEnabled = false,
            billAlerts = false,
            budgetAlerts = false,
            spendingChanges = false,
            savingsProgress = false,
            personalInsights = false,
            immediateDelivery = false,
            dailyDigest = false,
            quietHoursEnabled = false,
            quietStartHour = 22,
            quietEndHour = 7,
            maxDailyOrdinary = 4,
            cooldownMinutes = 90,
            aiBackend = "qwen3-0.6b-w4a32",
            lastDigestEpochDay = 20_000L,
            lastInsightScanEpochMillis = 1_234_567L
        )

        assertEquals(expected, prefs.toUserSettings())
    }

    @Test
    fun storedValues_areCoercedToValidRanges() {
        val prefs = preferencesOf(
            UserSettingsKeys.soundVolume to 1.5f,
            UserSettingsKeys.quietStartHour to 30,
            UserSettingsKeys.quietEndHour to -5,
            UserSettingsKeys.maxDailyOrdinary to 99,
            UserSettingsKeys.cooldownMinutes to -10
        )

        val mapped = prefs.toUserSettings()

        assertEquals(1f, mapped.soundVolume, 0f)
        assertEquals(23, mapped.quietStartHour)
        assertEquals(0, mapped.quietEndHour)
        assertEquals(10, mapped.maxDailyOrdinary)
        assertEquals(0, mapped.cooldownMinutes)
    }

    @Test
    fun soundVolume_belowRangeIsCoercedToZero() {
        val mapped = preferencesOf(UserSettingsKeys.soundVolume to -0.5f).toUserSettings()
        assertEquals(0f, mapped.soundVolume, 0f)
    }

    @Test
    fun unknownThemeMode_fallsBackToSystem() {
        val mapped = preferencesOf(UserSettingsKeys.themeMode to "sepia").toUserSettings()
        assertEquals(ThemeMode.SYSTEM, mapped.themeMode)
    }

    @Test
    fun missingKeys_fallBackToProvidedDefaults() {
        val defaults = UserSettings(
            onboardingCompleted = true,
            soundVolume = 0.4f,
            quietStartHour = 20,
            cooldownMinutes = 120
        )
        val mapped = preferencesOf(
            UserSettingsKeys.soundEnabled to false,
            UserSettingsKeys.cooldownMinutes to 45
        ).toUserSettings(defaults)

        assertEquals(true, mapped.onboardingCompleted)
        assertEquals(false, mapped.soundEnabled)
        assertEquals(0.4f, mapped.soundVolume, 0f)
        assertEquals(20, mapped.quietStartHour)
        assertEquals(45, mapped.cooldownMinutes)
    }
}
