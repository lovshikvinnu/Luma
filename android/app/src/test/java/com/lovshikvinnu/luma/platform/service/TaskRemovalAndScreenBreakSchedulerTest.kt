package com.lovshikvinnu.luma.platform.service

import com.lovshikvinnu.luma.domain.lifecycle.MonitoringController
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringStatus
import com.lovshikvinnu.luma.domain.model.StopReason
import com.lovshikvinnu.luma.domain.reminder.ReminderConfig
import com.lovshikvinnu.luma.domain.reminder.ReminderEngine
import com.lovshikvinnu.luma.domain.reminder.ReminderEvent
import com.lovshikvinnu.luma.domain.reminder.ReminderNotificationCoordinator
import com.lovshikvinnu.luma.domain.reminder.ReminderNotifier
import com.lovshikvinnu.luma.domain.reminder.ScreenBreakEvent
import com.lovshikvinnu.luma.domain.reminder.ScreenBreakTracker
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.platform.notifications.ResumeFallbackNotifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskRemovalAndScreenBreakSchedulerTest {

    private class FakeReminderNotifier : ReminderNotifier {
        var breakShownCount = 0
        var breakCancelCount = 0
        override fun canPostNotifications(): Boolean = true
        override fun showBlinkReminder(event: ReminderEvent): Boolean = true
        override fun cancelBlinkReminder() = Unit
        override fun showScreenBreakReminder(event: ScreenBreakEvent): Boolean {
            breakShownCount += 1
            return true
        }
        override fun cancelScreenBreakReminder() {
            breakCancelCount += 1
        }
    }

    private class FakeLauncher : MonitoringServiceLauncher {
        var startCalls = 0
        var stopCalls = 0
        override fun startMonitoringService(): Boolean {
            startCalls += 1
            return true
        }
        override fun stopMonitoringService() {
            stopCalls += 1
        }
    }

    private class FakeResumeNotifier : ResumeFallbackNotifier {
        var showCalls = 0
        override fun showTapToResume() {
            showCalls += 1
        }
        override fun cancelTapToResume() = Unit
    }

    @Test
    fun taskRemovalPreservesMonitoringDoesNotSetExplicitStopAndDoesNotDuplicateTimerJobs() = runTest {
        val persistedValues = mutableListOf<Double>()
        val reminderNotifier = FakeReminderNotifier()
        val coordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(ReminderConfig()),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = reminderNotifier,
            onPersistScreenBreakAccumulated = { persistedValues.add(it) },
        )

        val controller = MonitoringController(
            initialInputs = MonitoringInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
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
        val launcher = FakeLauncher()
        val serviceCoordinator = MonitoringServiceCoordinator(controller, launcher, FakeResumeNotifier())
        serviceCoordinator.onStateChanged(controller.state.value)
        controller.onServiceRunningChanged(true)
        serviceCoordinator.onStateChanged(controller.state.value)

        // User removes task from Recents -> ProcessLifecycle moves appInForeground to false.
        controller.onAppForegroundChanged(false)
        serviceCoordinator.onStateChanged(controller.state.value)

        coordinator.startSession(restoredAccumulatedS = 0.0, nowS = 0.0)
        coordinator.startScreenBreakTracking(nowS = 0.0)

        var tickCount = 0
        val scheduler = ScreenBreakScheduler(
            scope = this,
            coordinator = coordinator,
            monotonicSeconds = { testScheduler.currentTime / 1000.0 },
            onCycleTick = { tickCount += 1 },
        )
        scheduler.ensureRunning()

        // Repeated ensureRunning() before advancing must keep a single active timer job.
        repeat(5) { scheduler.ensureRunning() }

        // Advance 25s, invoke repeated task-removal continuity calls (idempotent checkpoint + job guard).
        advanceTimeBy(25_000L)
        runCurrent()
        repeat(3) {
            TaskRemovalContinuity.handleTaskRemoved(
                isMonitoring = controller.state.value.isMonitoring,
                terminatingWithError = false,
                cameraStatus = CameraStatus.ACTIVE,
                nowS = testScheduler.currentTime / 1000.0,
                coordinator = coordinator,
                scheduler = scheduler,
            )
        }
        runCurrent()

        assertEquals(1, launcher.startCalls)
        assertEquals(0, launcher.stopCalls)
        assertEquals(MonitoringStatus.MONITORING, controller.state.value.status)
        assertEquals(StopReason.NONE, controller.state.value.stopReason)
        assertFalse(controller.state.value.inputs.userExplicitlyStopped)
        assertTrue(scheduler.isRunning)
        assertEquals(0, tickCount)
        assertEquals(25.0, persistedValues.last(), 1e-9)

        persistedValues.clear()

        // Advance 60s without any onVisionSnapshot calls -> single periodic persistence at 85s total.
        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(listOf(85.0), persistedValues)
        assertEquals(85.0, coordinator.uiState.value.accumulatedScreenBreakS, 1e-9)

        // Advance remaining 1115s -> triggers 20-minute break reminder cleanly without duplicate jobs.
        advanceTimeBy(1_115_000L)
        runCurrent()
        assertEquals(1, reminderNotifier.breakShownCount)
        assertEquals(0.0, persistedValues.last(), 1e-9)

        // Screen-off stops monitoring cleanly without setting explicit Stop.
        controller.onScreenStateChanged(false)
        serviceCoordinator.onStateChanged(controller.state.value)
        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.SCREEN_OFF, controller.state.value.stopReason)
        assertFalse(controller.state.value.inputs.userExplicitlyStopped)
        assertEquals(1, launcher.stopCalls)

        scheduler.cancel()
    }

    @Test
    fun explicitStopStillStopsMonitoringAndSetsUserExplicitlyStoppedAfterTaskRemoval() {
        val controller = MonitoringController(
            initialInputs = MonitoringInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                screenOn = true,
                batterySaverActive = false,
                cameraPermissionGranted = true,
                userExplicitlyStopped = false,
                manualSessionActive = false,
                appInForeground = false,
                serviceRunning = true,
            ),
        )
        val launcher = FakeLauncher()
        val coordinator = MonitoringServiceCoordinator(controller, launcher, FakeResumeNotifier())

        controller.onStopRequested()
        coordinator.onStateChanged(controller.state.value)

        assertEquals(MonitoringStatus.STOPPED, controller.state.value.status)
        assertEquals(StopReason.USER_STOPPED, controller.state.value.stopReason)
        assertTrue(controller.state.value.inputs.userExplicitlyStopped)
        assertEquals(1, launcher.stopCalls)
    }

    @Test
    fun reminderSettingsChangesDoNotRestartServiceAndToggleStopsOrRestartsFreshScheduler() = runTest {
        val persistedValues = mutableListOf<Double>()
        val reminderNotifier = FakeReminderNotifier()
        val coordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(ReminderConfig()),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = reminderNotifier,
            onPersistScreenBreakAccumulated = { persistedValues.add(it) },
        )

        val controller = MonitoringController(
            initialInputs = MonitoringInputs(
                monitoringMode = MonitoringMode.CONTINUOUS,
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
        val launcher = FakeLauncher()
        val serviceCoordinator = MonitoringServiceCoordinator(controller, launcher, FakeResumeNotifier())
        serviceCoordinator.onStateChanged(controller.state.value)
        controller.onServiceRunningChanged(true)
        serviceCoordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.startCalls)
        assertEquals(0, launcher.stopCalls)

        // Changing reminder settings must not restart or stop the foreground service.
        controller.onSettingsChanged(
            LumaSettings(
                monitoringMode = MonitoringMode.CONTINUOUS,
                batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                blinkThresholdSeconds = 45,
                blinkCooldownSeconds = 60,
                screenBreakEnabled = false,
            ),
        )
        serviceCoordinator.onStateChanged(controller.state.value)
        assertEquals(1, launcher.startCalls)
        assertEquals(0, launcher.stopCalls)

        // Scheduler runs when enabled, stops immediately when disabled, and starts fresh 20m when re-enabled.
        coordinator.startSession(restoredAccumulatedS = 0.0, nowS = 0.0)
        coordinator.startScreenBreakTracking(nowS = 0.0)
        val scheduler = ScreenBreakScheduler(
            scope = this,
            coordinator = coordinator,
            monotonicSeconds = { testScheduler.currentTime / 1000.0 },
        )
        scheduler.ensureRunning()
        assertTrue(scheduler.isRunning)

        advanceTimeBy(300_000L)
        runCurrent()
        assertEquals(300.0, persistedValues.last(), 1e-9)

        coordinator.applySettings(
            blinkThresholdSeconds = 45,
            blinkCooldownSeconds = 60,
            screenBreakEnabled = false,
            nowS = testScheduler.currentTime / 1000.0,
        )
        scheduler.cancel()
        assertFalse(scheduler.isRunning)
        assertEquals(1, reminderNotifier.breakCancelCount)
        assertEquals(0.0, persistedValues.last(), 1e-9)

        // Re-enable at 400s -> fresh 1200s interval (triggers at 1600s, not 1300s).
        advanceTimeBy(100_000L)
        coordinator.applySettings(
            blinkThresholdSeconds = 45,
            blinkCooldownSeconds = 60,
            screenBreakEnabled = true,
            nowS = testScheduler.currentTime / 1000.0,
        )
        scheduler.ensureRunning()
        assertTrue(scheduler.isRunning)

        advanceTimeBy(900_000L)
        runCurrent()
        assertEquals(0, reminderNotifier.breakShownCount)

        advanceTimeBy(300_000L)
        runCurrent()
        assertEquals(1, reminderNotifier.breakShownCount)

        scheduler.cancel()
    }
}
