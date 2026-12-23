package com.lovshikvinnu.luma.domain.lifecycle

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringStatus
import com.lovshikvinnu.luma.domain.model.StopReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun continuousModeStaysStoppedAfterControllerRecreationWhenExplicitStopRestored() {
        val controller1 = controllerWithPermission(MonitoringMode.CONTINUOUS)
        controller1.onAppLaunched()
        assertEquals(MonitoringStatus.MONITORING, controller1.state.value.status)

        controller1.onStopRequested()
        assertEquals(MonitoringStatus.STOPPED, controller1.state.value.status)
        assertTrue(controller1.state.value.inputs.userExplicitlyStopped)

        // Simulate process recreation: fresh controller starts in default MANUAL mode,
        // restores persisted settings with userExplicitlyStopped = true, then launches.
        val controller2 = controllerWithPermission(MonitoringMode.MANUAL)
        controller2.restoreSettings(
            LumaSettings(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                userExplicitlyStopped = true,
            ),
        )
        controller2.onAppLaunched()

        assertEquals(MonitoringStatus.STOPPED, controller2.state.value.status)
        assertEquals(StopReason.USER_STOPPED, controller2.state.value.stopReason)

        // Changing settings (without pressing Start) must not clear explicit Stop.
        controller2.onSettingsChanged(
            LumaSettings(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
                userExplicitlyStopped = true,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, controller2.state.value.status)
        assertEquals(StopReason.USER_STOPPED, controller2.state.value.stopReason)

        // Explicit Start clears it.
        controller2.onStartRequested()
        assertFalse(controller2.state.value.inputs.userExplicitlyStopped)
        assertEquals(MonitoringStatus.MONITORING, controller2.state.value.status)
    }

    @Test
    fun screenOffAndBatterySaverStopsDoNotSetExplicitStopFlag() {
        val controller1 = controllerWithPermission(MonitoringMode.CONTINUOUS)
        controller1.onAppLaunched()
        assertEquals(MonitoringStatus.MONITORING, controller1.state.value.status)

        controller1.onScreenStateChanged(screenOn = false)
        assertEquals(StopReason.SCREEN_OFF, controller1.state.value.stopReason)
        assertFalse(controller1.state.value.inputs.userExplicitlyStopped)

        controller1.onScreenStateChanged(screenOn = true)
        controller1.onBatterySaverChanged(true)
        assertEquals(StopReason.BATTERY_SAVER, controller1.state.value.stopReason)
        assertFalse(controller1.state.value.inputs.userExplicitlyStopped)

        // Recreating controller when screen is on and Battery Saver is off resumes Continuous mode.
        val controller2 = controllerWithPermission(MonitoringMode.MANUAL)
        controller2.restoreSettings(
            LumaSettings(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                userExplicitlyStopped = controller1.state.value.inputs.userExplicitlyStopped,
            ),
        )
        controller2.onAppLaunched()
        assertEquals(MonitoringStatus.MONITORING, controller2.state.value.status)
    }

    @Test
    fun restoreSettingsRunsOnlyOncePerControllerInstance() {
        val controller = controllerWithPermission(MonitoringMode.MANUAL)
        controller.restoreSettings(
            LumaSettings(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                userExplicitlyStopped = false,
            ),
        )
        controller.onAppLaunched()
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onStopRequested()
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)

        // Subsequent restoreSettings call (e.g. activity recreation in same process) is ignored.
        controller.restoreSettings(
            LumaSettings(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                userExplicitlyStopped = false,
            ),
        )
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.USER_STOPPED, controller.state.value.stopReason)
    }

    @Test
    fun switchingToBackgroundContinuesWhenForegroundServiceIsRunning() {
        val continuous = controllerWithPermission(MonitoringMode.CONTINUOUS)
        continuous.onAppLaunched()
        continuous.onServiceRunningChanged(true)
        assertEquals(MonitoringStatus.MONITORING, continuous.state.value.status)

        continuous.onAppForegroundChanged(false)
        assertEquals(MonitoringStatus.MONITORING, continuous.state.value.status)

        // Screen off stops monitoring and clears manual session; unlock in background requires app.
        continuous.onScreenStateChanged(false)
        continuous.onServiceRunningChanged(false)
        assertEquals(MonitoringStatus.STOPPED, continuous.state.value.status)
        assertEquals(StopReason.SCREEN_OFF, continuous.state.value.stopReason)

        continuous.onScreenStateChanged(true)
        assertEquals(MonitoringStatus.STOPPED, continuous.state.value.status)
        assertEquals(StopReason.REQUIRES_APP_TO_RESUME, continuous.state.value.stopReason)
        assertFalse(continuous.state.value.inputs.userExplicitlyStopped)

        // Returning to Luma resumes Continuous mode automatically.
        continuous.onAppForegroundChanged(true)
        assertEquals(MonitoringStatus.MONITORING, continuous.state.value.status)

        // Manual mode continues in background while service is running, and stays stopped after screen-off.
        val manual = controllerWithPermission(MonitoringMode.MANUAL)
        manual.onStartRequested()
        manual.onServiceRunningChanged(true)
        manual.onAppForegroundChanged(false)
        assertEquals(MonitoringStatus.MONITORING, manual.state.value.status)

        manual.onScreenStateChanged(false)
        manual.onServiceRunningChanged(false)
        manual.onScreenStateChanged(true)
        manual.onAppForegroundChanged(true)
        assertEquals(MonitoringStatus.STOPPED, manual.state.value.status)
        assertEquals(StopReason.MANUAL_MODE_REQUIRES_START, manual.state.value.stopReason)
    }

    @Test
    fun blockedServiceStartPreventsLoopUntilUserStartsOrForegrounds() {
        val controller = controllerWithPermission(MonitoringMode.CONTINUOUS)
        controller.onAppLaunched()
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onServiceStartBlocked()
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.REQUIRES_APP_TO_RESUME, controller.state.value.stopReason)

        controller.onStartRequested()
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)
    }

    @Test
    fun fatalCameraErrorStopsMonitoringUntilExplicitStart() {
        val controller = controllerWithPermission(MonitoringMode.CONTINUOUS)
        controller.onAppLaunched()
        controller.onServiceRunningChanged(true)
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)

        controller.onCameraError()
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.CAMERA_ERROR, controller.state.value.stopReason)
        assertFalse(controller.state.value.inputs.serviceRunning)
        assertTrue(controller.state.value.inputs.cameraError)

        // Lifecycle transitions without explicit user Start must NOT clear cameraError.
        controller.onAppForegroundChanged(false)
        controller.onAppForegroundChanged(true)
        controller.onScreenStateChanged(false)
        controller.onScreenStateChanged(true)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.CAMERA_ERROR, controller.state.value.stopReason)

        // Intentional Start clears cameraError and allows retry.
        controller.onStartRequested()
        assertFalse(controller.state.value.inputs.cameraError)
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)
    }
}
