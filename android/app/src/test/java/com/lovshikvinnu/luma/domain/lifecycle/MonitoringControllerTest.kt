package com.lovshikvinnu.luma.domain.lifecycle

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringStatus
import com.lovshikvinnu.luma.domain.model.StopReason
import org.junit.Assert.assertEquals
import org.junit.Test

class MonitoringControllerTest {

    private fun controllerWithPermission(
        mode: MonitoringMode,
        batterySaverPolicy: BatterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
    ) = MonitoringController(
        initialInputs = MonitoringInputs(
            monitoringMode = mode,
            batterySaverPolicy = batterySaverPolicy,
            screenOn = true,
            batterySaverActive = false,
            cameraPermissionGranted = true,
            userExplicitlyStopped = false,
            manualSessionActive = false,
        ),
    )

    @Test
    fun continuousModeAutoStartsOnLaunchAndResumesAfterScreenOn() {
        val controller = controllerWithPermission(MonitoringMode.CONTINUOUS)
        controller.onAppLaunched()
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onScreenStateChanged(screenOn = false)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.SCREEN_OFF, controller.state.value.stopReason)

        controller.onScreenStateChanged(screenOn = true)
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)
    }

    @Test
    fun continuousModeDoesNotAutoResumeAfterExplicitStop() {
        val controller = controllerWithPermission(MonitoringMode.CONTINUOUS)
        controller.onStopRequested()
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.USER_STOPPED, controller.state.value.stopReason)

        controller.onScreenStateChanged(screenOn = false)
        controller.onScreenStateChanged(screenOn = true)
        controller.onAppLaunched()
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.USER_STOPPED, controller.state.value.stopReason)

        controller.onStartRequested()
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)
    }

    @Test
    fun manualModeDoesNotAutoStartOrResumeAfterScreenOff() {
        val controller = controllerWithPermission(MonitoringMode.MANUAL)
        controller.onAppLaunched()
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.MANUAL_MODE_REQUIRES_START, controller.state.value.stopReason)

        controller.onStartRequested()
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onScreenStateChanged(screenOn = false)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.SCREEN_OFF, controller.state.value.stopReason)

        controller.onScreenStateChanged(screenOn = true)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.MANUAL_MODE_REQUIRES_START, controller.state.value.stopReason)
    }

    @Test
    fun batterySaverPolicyTogglesMonitoringCorrectly() {
        val controller = controllerWithPermission(
            mode = MonitoringMode.CONTINUOUS,
            batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
        )
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onBatterySaverChanged(true)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.BATTERY_SAVER, controller.state.value.stopReason)

        controller.onSettingsChanged(
            LumaSettings(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
            ),
        )
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        // Screen-off still overrides ALLOW_DURING_BATTERY_SAVER
        controller.onScreenStateChanged(false)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.SCREEN_OFF, controller.state.value.stopReason)
    }

    @Test
    fun revokingPermissionStopsMonitoringAndClearsManualSession() {
        val controller = controllerWithPermission(MonitoringMode.MANUAL)
        controller.onStartRequested()
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onCameraPermissionChanged(false)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.CAMERA_PERMISSION_MISSING, controller.state.value.stopReason)

        controller.onCameraPermissionChanged(true)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.MANUAL_MODE_REQUIRES_START, controller.state.value.stopReason)
    }

    @Test
    fun switchingFromContinuousToManualStopsUntilExplicitStart() {
        val controller = controllerWithPermission(MonitoringMode.CONTINUOUS)
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onSettingsChanged(
            LumaSettings(
                monitoringMode = MonitoringMode.MANUAL,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.MANUAL_MODE_REQUIRES_START, controller.state.value.stopReason)
    }
}
