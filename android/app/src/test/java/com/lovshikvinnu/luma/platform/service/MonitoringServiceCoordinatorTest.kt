package com.lovshikvinnu.luma.platform.service

import com.lovshikvinnu.luma.domain.lifecycle.MonitoringController
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringStatus
import com.lovshikvinnu.luma.domain.model.StopReason
import com.lovshikvinnu.luma.platform.notifications.ResumeFallbackNotifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoringServiceCoordinatorTest {

    private class FakeLauncher(var allowStart: Boolean = true) : MonitoringServiceLauncher {
        var startCalls = 0
        var stopCalls = 0

        override fun startMonitoringService(): Boolean {
            startCalls += 1
            return allowStart
        }

        override fun stopMonitoringService() {
            stopCalls += 1
        }
    }

    private class FakeResumeNotifier : ResumeFallbackNotifier {
        var showCalls = 0
        var cancelCalls = 0
        var visible = false

        override fun showTapToResume() {
            showCalls += 1
            visible = true
        }

        override fun cancelTapToResume() {
            cancelCalls += 1
            visible = false
        }
    }

    private fun createController(mode: MonitoringMode) = MonitoringController(
        initialInputs = MonitoringInputs(
            monitoringMode = mode,
            batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
            screenOn = true,
            batterySaverActive = false,
            cameraPermissionGranted = true,
            userExplicitlyStopped = false,
            manualSessionActive = false,
            appInForeground = true,
            serviceRunning = false,
        ),
    )

    @Test
    fun avoidsDuplicateServiceStartAndContinuesInBackground() {
        val controller = createController(MonitoringMode.CONTINUOUS)
        val launcher = FakeLauncher()
        val notifier = FakeResumeNotifier()
        val coordinator = MonitoringServiceCoordinator(controller, launcher, notifier)

        coordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.startCalls)

        // Repeated state notifications while start is in flight do not re-launch service.
        controller.onAppLaunched()
        coordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.startCalls)

        // Service reports running, user switches to another app -> stays running, no stop.
        controller.onServiceRunningChanged(true)
        coordinator.onStateChanged(controller.state.value)
        controller.onAppForegroundChanged(false)
        coordinator.onStateChanged(controller.state.value)

        assertEquals(1, launcher.startCalls)
        assertEquals(0, launcher.stopCalls)
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)
    }

    @Test
    fun screenOffStopsServiceAndUnlockInBackgroundShowsFallbackWithoutStartingService() {
        val controller = createController(MonitoringMode.CONTINUOUS)
        val launcher = FakeLauncher()
        val notifier = FakeResumeNotifier()
        val coordinator = MonitoringServiceCoordinator(controller, launcher, notifier)

        coordinator.onStateChanged(controller.state.value)
        controller.onServiceRunningChanged(true)
        coordinator.onStateChanged(controller.state.value)
        controller.onAppForegroundChanged(false)
        coordinator.onStateChanged(controller.state.value)

        // Screen off -> stops running service.
        controller.onScreenStateChanged(false)
        coordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.stopCalls)
        controller.onServiceRunningChanged(false)
        coordinator.onStateChanged(controller.state.value)
        assertFalse(notifier.visible)

        // Unlock while still in background -> NEVER calls startMonitoringService; shows fallback!
        controller.onScreenStateChanged(true)
        coordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.startCalls)
        assertEquals(1, notifier.showCalls)
        assertTrue(notifier.visible)
        assertEquals(StopReason.REQUIRES_APP_TO_RESUME, controller.state.value.stopReason)

        // User reopens Luma -> cancels fallback and starts service from foreground.
        controller.onAppForegroundChanged(true)
        coordinator.onStateChanged(controller.state.value)
        assertFalse(notifier.visible)
        assertEquals(2, launcher.startCalls)
    }

    @Test
    fun failedServiceStartDoesNotLoopAndShowsFallback() {
        val controller = createController(MonitoringMode.CONTINUOUS)
        val launcher = FakeLauncher(allowStart = false)
        val notifier = FakeResumeNotifier()
        val coordinator = MonitoringServiceCoordinator(controller, launcher, notifier)

        coordinator.onStateChanged(controller.state.value)
        coordinator.onStateChanged(controller.state.value)

        assertEquals(1, launcher.startCalls)
        assertEquals(StopReason.REQUIRES_APP_TO_RESUME, controller.state.value.stopReason)
        assertTrue(notifier.visible)
    }

    @Test
    fun batterySaverAndPermissionLossStopServiceImmediately() {
        val controller = createController(MonitoringMode.MANUAL)
        val launcher = FakeLauncher()
        val notifier = FakeResumeNotifier()
        val coordinator = MonitoringServiceCoordinator(controller, launcher, notifier)

        controller.onStartRequested()
        coordinator.onStateChanged(controller.state.value)
        controller.onServiceRunningChanged(true)
        coordinator.onStateChanged(controller.state.value)

        controller.onBatterySaverChanged(true)
        coordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.stopCalls)
        assertEquals(StopReason.BATTERY_SAVER, controller.state.value.stopReason)

        // Recover and start again, then revoke camera permission.
        controller.onServiceRunningChanged(false)
        controller.onBatterySaverChanged(false)
        controller.onStartRequested()
        coordinator.onStateChanged(controller.state.value)
        controller.onServiceRunningChanged(true)
        coordinator.onStateChanged(controller.state.value)

        controller.onCameraPermissionChanged(false)
        coordinator.onStateChanged(controller.state.value)
        assertEquals(2, launcher.stopCalls)
        assertEquals(StopReason.CAMERA_PERMISSION_MISSING, controller.state.value.stopReason)
    }

    @Test
    fun fatalCameraErrorWhileForegroundedDoesNotRelaunchServiceUntilUserStarts() {
        val controller = createController(MonitoringMode.CONTINUOUS)
        val launcher = FakeLauncher()
        val notifier = FakeResumeNotifier()
        val coordinator = MonitoringServiceCoordinator(controller, launcher, notifier)

        // Initial foreground launch starts service once.
        coordinator.onStateChanged(controller.state.value)
        controller.onServiceRunningChanged(true)
        coordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.startCalls)

        // Fatal camera error occurs while app is still foregrounded.
        controller.onCameraError()
        coordinator.onStateChanged(controller.state.value)

        // Subsequent teardown serviceRunning=false and foreground transitions must NOT restart service.
        controller.onServiceRunningChanged(false)
        coordinator.onStateChanged(controller.state.value)
        controller.onAppForegroundChanged(false)
        coordinator.onStateChanged(controller.state.value)
        controller.onAppForegroundChanged(true)
        coordinator.onStateChanged(controller.state.value)

        assertEquals(1, launcher.startCalls)
        assertEquals(0, launcher.stopCalls)
        assertFalse(notifier.visible)
        assertEquals(StopReason.CAMERA_ERROR, controller.state.value.stopReason)

        // Only an intentional user Start retries launching the service.
        controller.onStartRequested()
        coordinator.onStateChanged(controller.state.value)
        assertEquals(2, launcher.startCalls)
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)
    }
}
