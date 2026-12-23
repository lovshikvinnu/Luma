package com.lovshikvinnu.luma.data.settings

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.ReminderSettingsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsParsingTest {

    @Test
    fun parsesValidMonitoringModes() {
        assertEquals(
            MonitoringMode.CONTINUOUS,
            DataStoreSettingsRepository.parseMonitoringMode("CONTINUOUS"),
        )
        assertEquals(
            MonitoringMode.MANUAL,
            DataStoreSettingsRepository.parseMonitoringMode("MANUAL"),
        )
    }

    @Test
    fun fallsBackToManualForUnknownOrNullMode() {
        assertEquals(MonitoringMode.MANUAL, DataStoreSettingsRepository.parseMonitoringMode(null))
        assertEquals(MonitoringMode.MANUAL, DataStoreSettingsRepository.parseMonitoringMode("INVALID"))
    }

    @Test
    fun parsesValidBatterySaverPolicies() {
        assertEquals(
            BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
            DataStoreSettingsRepository.parseBatterySaverPolicy("STOP_DURING_BATTERY_SAVER"),
        )
        assertEquals(
            BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
            DataStoreSettingsRepository.parseBatterySaverPolicy("ALLOW_DURING_BATTERY_SAVER"),
        )
    }

    @Test
    fun fallsBackToStopPolicyForUnknownOrNullValue() {
        assertEquals(
            BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
            DataStoreSettingsRepository.parseBatterySaverPolicy(null),
        )
        assertEquals(
            BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
            DataStoreSettingsRepository.parseBatterySaverPolicy("UNKNOWN"),
        )
    }

    @Test
    fun validatesBlinkThresholdBoundsAndPresets() {
        assertEquals(listOf(10, 15, 20, 30, 45, 60), ReminderSettingsConfig.BLINK_THRESHOLD_PRESETS_S)
        assertTrue(ReminderSettingsConfig.isValidBlinkThreshold(5))
        assertTrue(ReminderSettingsConfig.isValidBlinkThreshold(120))
        assertFalse(ReminderSettingsConfig.isValidBlinkThreshold(4))
        assertFalse(ReminderSettingsConfig.isValidBlinkThreshold(121))

        assertEquals(5, ReminderSettingsConfig.parseBlinkThresholdInput(" 5 "))
        assertEquals(27, ReminderSettingsConfig.parseBlinkThresholdInput("27"))
        assertEquals(120, ReminderSettingsConfig.parseBlinkThresholdInput("120"))
        assertNull(ReminderSettingsConfig.parseBlinkThresholdInput("4"))
        assertNull(ReminderSettingsConfig.parseBlinkThresholdInput("121"))
        assertNull(ReminderSettingsConfig.parseBlinkThresholdInput("abc"))
        assertNull(ReminderSettingsConfig.parseBlinkThresholdInput(""))
    }

    @Test
    fun validatesBlinkCooldownBounds() {
        assertTrue(ReminderSettingsConfig.isValidBlinkCooldown(10))
        assertTrue(ReminderSettingsConfig.isValidBlinkCooldown(300))
        assertFalse(ReminderSettingsConfig.isValidBlinkCooldown(9))
        assertFalse(ReminderSettingsConfig.isValidBlinkCooldown(301))

        assertEquals(10, ReminderSettingsConfig.parseBlinkCooldownInput("10"))
        assertEquals(75, ReminderSettingsConfig.parseBlinkCooldownInput("75"))
        assertEquals(300, ReminderSettingsConfig.parseBlinkCooldownInput("300"))
        assertNull(ReminderSettingsConfig.parseBlinkCooldownInput("9"))
        assertNull(ReminderSettingsConfig.parseBlinkCooldownInput("301"))
        assertNull(ReminderSettingsConfig.parseBlinkCooldownInput(" "))
    }

    @Test
    fun parsesAndClampsPersistedThresholdAndCooldownWithSafeMigrationDefaults() {
        assertEquals(15, DataStoreSettingsRepository.parseBlinkThresholdSeconds(null))
        assertEquals(5, DataStoreSettingsRepository.parseBlinkThresholdSeconds(1))
        assertEquals(42, DataStoreSettingsRepository.parseBlinkThresholdSeconds(42))
        assertEquals(120, DataStoreSettingsRepository.parseBlinkThresholdSeconds(999))

        assertEquals(30, DataStoreSettingsRepository.parseBlinkCooldownSeconds(null))
        assertEquals(10, DataStoreSettingsRepository.parseBlinkCooldownSeconds(2))
        assertEquals(90, DataStoreSettingsRepository.parseBlinkCooldownSeconds(90))
        assertEquals(300, DataStoreSettingsRepository.parseBlinkCooldownSeconds(999))
    }
}
