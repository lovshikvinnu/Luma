package com.lovshikvinnu.luma.domain.policy

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringStatus
import com.lovshikvinnu.luma.domain.model.StopReason
import org.junit.Assert.assertEquals
import org.junit.Test

class MonitoringPolicyEngineTest {

    private fun baseInputs(
        monitoringMode: MonitoringMode = MonitoringMode.CONTINUOUS,
        batterySaverPolicy: BatterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
        screenOn: Boolean = true,
        batterySaverActive: Boolean = false,
        cameraPermissionGranted: Boolean = true,
        userExplicitlyStopped: Boolean = false,
        manualSessionActive: Boolean = false,
        appInForeground: Boolean = true,
        serviceRunning: Boolean = false,
        serviceStartBlocked: Boolean = false,
        cameraError: Boolean = false,
    ) = MonitoringInputs(
        monitoringMode = monitoringMode,
        batterySaverPolicy = batterySaverPolicy,
        screenOn = screenOn,
        batterySaverActive = batterySaverActive,
        cameraPermissionGranted = cameraPermissionGranted,
        userExplicitlyStopped = userExplicitlyStopped,
        manualSessionActive = manualSessionActive,
        appInForeground = appInForeground,
        serviceRunning = serviceRunning,
        serviceStartBlocked = serviceStartBlocked,
        cameraError = cameraError,
    )

    @Test
    fun missingCameraPermissionAlwaysStopsMonitoring() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
                cameraPermissionGranted = false,
                manualSessionActive = true,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.CAMERA_PERMISSION_MISSING, decision.stopReason)
    }

    @Test
    fun screenOffAlwaysStopsEvenWhenBatterySaverPolicyIsAllow() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
                screenOn = false,
                batterySaverActive = true,
                manualSessionActive = true,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.SCREEN_OFF, decision.stopReason)
    }

    @Test
    fun batterySaverStopsWhenPolicyIsStop() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                batterySaverActive = true,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.BATTERY_SAVER, decision.stopReason)
    }

    @Test
    fun batterySaverAllowsWhenPolicyIsAllowAndScreenOn() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
                batterySaverActive = true,
            ),
        )
        assertEquals(MonitoringStatus.MONITORING, decision.status)
        assertEquals(StopReason.NONE, decision.stopReason)
    }

    @Test
    fun explicitStopPreventsContinuousMonitoring() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                userExplicitlyStopped = true,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.USER_STOPPED, decision.stopReason)
    }

    @Test
    fun continuousModeMonitorsWhenPermitted() {
        val decision = MonitoringPolicyEngine.evaluate(baseInputs(monitoringMode = MonitoringMode.CONTINUOUS))
        assertEquals(MonitoringStatus.MONITORING, decision.status)
        assertEquals(StopReason.NONE, decision.stopReason)
    }

    @Test
    fun manualModeRequiresActiveSession() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(monitoringMode = MonitoringMode.MANUAL, manualSessionActive = false),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.MANUAL_MODE_REQUIRES_START, decision.stopReason)
    }

    @Test
    fun manualModeMonitorsWhenSessionActive() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(monitoringMode = MonitoringMode.MANUAL, manualSessionActive = true),
        )
        assertEquals(MonitoringStatus.MONITORING, decision.status)
        assertEquals(StopReason.NONE, decision.stopReason)
    }

    @Test
    fun manualModeStopsUnderBatterySaverStopPolicyEvenWithActiveSession() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.MANUAL,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                batterySaverActive = true,
                manualSessionActive = true,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.BATTERY_SAVER, decision.stopReason)
    }

    @Test
    fun backgroundWithoutRunningServiceRequiresAppToResume() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                appInForeground = false,
                serviceRunning = false,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.REQUIRES_APP_TO_RESUME, decision.stopReason)
    }

    @Test
    fun backgroundWithRunningServiceContinuesMonitoring() {
        val continuousBg = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                appInForeground = false,
                serviceRunning = true,
            ),
        )
        assertEquals(MonitoringStatus.MONITORING, continuousBg.status)
        assertEquals(StopReason.NONE, continuousBg.stopReason)

        val manualBg = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.MANUAL,
                manualSessionActive = true,
                appInForeground = false,
                serviceRunning = true,
            ),
        )
        assertEquals(MonitoringStatus.MONITORING, manualBg.status)
        assertEquals(StopReason.NONE, manualBg.stopReason)
    }

    @Test
    fun fatalCameraErrorStopsContinuousModeEvenWhileForegrounded() {
        val decision = MonitoringPolicyEngine.evaluate(
            baseInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                appInForeground = true,
                cameraError = true,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, decision.status)
        assertEquals(StopReason.CAMERA_ERROR, decision.stopReason)
    }
}
