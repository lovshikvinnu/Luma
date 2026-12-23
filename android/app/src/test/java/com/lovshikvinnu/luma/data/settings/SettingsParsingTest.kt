package com.lovshikvinnu.luma.data.settings

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import org.junit.Assert.assertEquals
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
}
