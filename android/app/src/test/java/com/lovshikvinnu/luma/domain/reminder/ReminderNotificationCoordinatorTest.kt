package com.lovshikvinnu.luma.domain.reminder

import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderNotificationCoordinatorTest {

    private class FakeNotifier(var permissionGranted: Boolean = true) : ReminderNotifier {
        var blinkShownCount = 0
        var blinkCancelCount = 0
        var breakShownCount = 0
        var breakCancelCount = 0

        override fun canPostNotifications(): Boolean = permissionGranted

        override fun showBlinkReminder(event: ReminderEvent): Boolean {
            if (!permissionGranted) return false
            blinkShownCount += 1
            return true
        }

        override fun cancelBlinkReminder() {
            blinkCancelCount += 1
        }

        override fun showScreenBreakReminder(event: ScreenBreakEvent): Boolean {
            if (!permissionGranted) return false
            breakShownCount += 1
            return true
        }

        override fun cancelScreenBreakReminder() {
            breakCancelCount += 1
        }
    }

    @Test
    fun avoidsDuplicateBlinkRemindersWhileActiveAndDismissesOnValidatedBlink() {
        val notifier = FakeNotifier(permissionGranted = true)
        val persistedValues = mutableListOf<Double>()
        val coordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(ReminderConfig(thresholdSeconds = 15.0, cooldownSeconds = 30.0)),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = notifier,
            onPersistScreenBreakAccumulated = { persistedValues.add(it) },
        )

        coordinator.startSession(restoredAccumulatedS = 0.0, nowS = 0.0)
        coordinator.onVisionSnapshot(
            VisionSnapshot(
                cameraStatus = CameraStatus.ACTIVE,
                faceDetected = true,
                totalBlinks = 0,
                timeSinceLastBlinkS = 15.0,
            ),
            nowS = 15.0,
        )

        assertEquals(1, notifier.blinkShownCount)
        assertTrue(coordinator.uiState.value.blinkReminderActive)

        // Repeated overdue frames while same reminder is active must NOT spam duplicates.
        coordinator.onVisionSnapshot(
            VisionSnapshot(
                cameraStatus = CameraStatus.ACTIVE,
                faceDetected = true,
                totalBlinks = 0,
                timeSinceLastBlinkS = 50.0,
            ),
            nowS = 50.0,
        )
        assertEquals(1, notifier.blinkShownCount)

        // Validated blink cancels blink reminder.
        coordinator.onVisionSnapshot(
            VisionSnapshot(
                cameraStatus = CameraStatus.ACTIVE,
                faceDetected = true,
                totalBlinks = 1,
                timeSinceLastBlinkS = 0.0,
                lastBlinkTimestampS = 51.0,
            ),
            nowS = 51.0,
        )
        assertEquals(1, notifier.blinkCancelCount)
        assertFalse(coordinator.uiState.value.blinkReminderActive)
    }

    @Test
    fun manualDismissClearsActiveFlagAndAllowsSubsequentReminderAfterCooldown() {
        val notifier = FakeNotifier(permissionGranted = true)
        val coordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(ReminderConfig(thresholdSeconds = 15.0, cooldownSeconds = 30.0)),
            screenBreakTracker = ScreenBreakTracker(),
            notifier = notifier,
        )

        coordinator.startSession(restoredAccumulatedS = 0.0, nowS = 0.0)
        coordinator.onVisionSnapshot(
            VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, faceDetected = true, timeSinceLastBlinkS = 15.0),
            nowS = 15.0,
        )
        assertTrue(coordinator.uiState.value.blinkReminderActive)

        coordinator.onBlinkReminderDismissed()
        assertFalse(coordinator.uiState.value.blinkReminderActive)
        assertEquals(1, notifier.blinkCancelCount)

        // Inside 30s cooldown -> does not re-trigger yet.
        coordinator.onVisionSnapshot(
            VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, faceDetected = true, timeSinceLastBlinkS = 35.0),
            nowS = 35.0,
        )
        assertEquals(1, notifier.blinkShownCount)

        // After 30s cooldown -> triggers again.
        coordinator.onVisionSnapshot(
            VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, faceDetected = true, timeSinceLastBlinkS = 45.0),
            nowS = 45.0,
        )
        assertEquals(2, notifier.blinkShownCount)
        assertTrue(coordinator.uiState.value.blinkReminderActive)
    }

    @Test
    fun screenBreakIsIndependentOfBlinksAndPersistsOnStop() {
        val notifier = FakeNotifier(permissionGranted = true)
        val persistedValues = mutableListOf<Double>()
        val coordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = notifier,
            onPersistScreenBreakAccumulated = { persistedValues.add(it) },
        )

        coordinator.startSession(restoredAccumulatedS = 700.0, nowS = 100.0)
        coordinator.onVisionSnapshot(
            VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, faceDetected = true, totalBlinks = 0, timeSinceLastBlinkS = 15.0),
            nowS = 100.0,
        )

        assertEquals(500_000L, coordinator.remainingScreenBreakDelayMs(100.0))

        // Trigger at +500s (total 1200s active).
        val breakEvent = coordinator.evaluateScreenBreak(nowS = 600.0)
        assertEquals(ScreenBreakTracker.SCREEN_BREAK_TITLE, breakEvent?.title)
        assertEquals(1, notifier.breakShownCount)
        assertTrue(coordinator.uiState.value.screenBreakReminderActive)
        assertEquals(0.0, persistedValues.last(), 1e-9)

        // A blink clears ONLY the blink reminder; screen break stays active.
        coordinator.onVisionSnapshot(
            VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, faceDetected = true, totalBlinks = 1, timeSinceLastBlinkS = 0.0),
            nowS = 601.0,
        )
        assertFalse(coordinator.uiState.value.blinkReminderActive)
        assertTrue(coordinator.uiState.value.screenBreakReminderActive)
        assertEquals(0, notifier.breakCancelCount)

        // Stop session after 46 more seconds (600 -> 646) -> persists 46.0s and cancels blink notification, not break.
        coordinator.stopSession(nowS = 646.0)
        assertEquals(46.0, persistedValues.last(), 1e-9)
        assertNull(coordinator.remainingScreenBreakDelayMs(646.0))
    }

    @Test
    fun deniedNotificationPermissionDegradesGracefullyWithoutClaimingActiveReminders() {
        val notifier = FakeNotifier(permissionGranted = false)
        val coordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = notifier,
        )

        coordinator.startSession(restoredAccumulatedS = 1190.0, nowS = 0.0)
        coordinator.onVisionSnapshot(
            VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, faceDetected = true, timeSinceLastBlinkS = 20.0),
            nowS = 0.0,
        )
        coordinator.evaluateScreenBreak(nowS = 10.0)

        assertEquals(0, notifier.blinkShownCount)
        assertEquals(0, notifier.breakShownCount)
        assertFalse(coordinator.uiState.value.notificationsEnabled)
        assertFalse(coordinator.uiState.value.blinkReminderActive)
        assertFalse(coordinator.uiState.value.screenBreakReminderActive)
    }

    @Test
    fun screenBreakProgressesAndPersistsWithoutVisionSnapshotsAndRefreshesOnReconnect() {
        val notifier = FakeNotifier(permissionGranted = true)
        val persistedValues = mutableListOf<Double>()
        val coordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = notifier,
            onPersistScreenBreakAccumulated = { persistedValues.add(it) },
        )

        coordinator.startSession(restoredAccumulatedS = 0.0, nowS = 100.0)
        coordinator.startScreenBreakTracking(nowS = 100.0)
        // Idempotent repeat call must not reset or double count.
        coordinator.startScreenBreakTracking(nowS = 100.0)

        // Simulate MainActivity reconnecting after 42.5s -> UI state refreshes without checkpointing yet.
        coordinator.refreshUiState(nowS = 142.5)
        assertEquals(42.5, coordinator.uiState.value.accumulatedScreenBreakS, 1e-9)
        assertTrue(persistedValues.isEmpty())

        // Periodic 60s checkpoint advances and persists cleanly without any onVisionSnapshot call.
        assertNull(coordinator.checkpointScreenBreak(nowS = 160.0))
        assertEquals(60.0, coordinator.uiState.value.accumulatedScreenBreakS, 1e-9)
        assertEquals(60.0, persistedValues.last(), 1e-9)

        // Advance to 1200s total active time -> triggers screen break cleanly.
        val triggerEvent = coordinator.checkpointScreenBreak(nowS = 1300.0)
        assertEquals(1200.0, triggerEvent?.accumulatedActiveS ?: -1.0, 1e-9)
        assertEquals(1, notifier.breakShownCount)
        assertTrue(coordinator.uiState.value.screenBreakReminderActive)
        assertEquals(0.0, persistedValues.last(), 1e-9)
    }

    @Test
    fun pauseResumeAndRestorationAvoidDoubleCounting() {
        val notifier = FakeNotifier(permissionGranted = true)
        val persisted = mutableListOf<Double>()

        val firstCoordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = notifier,
            onPersistScreenBreakAccumulated = { persisted.add(it) },
        )
        firstCoordinator.startSession(restoredAccumulatedS = 0.0, nowS = 10.0)
        firstCoordinator.startScreenBreakTracking(nowS = 10.0)
        firstCoordinator.pauseScreenBreakTracking(nowS = 260.0)
        assertEquals(250.0, persisted.last(), 1e-9)
        // Re-pausing while already paused must be a no-op.
        firstCoordinator.pauseScreenBreakTracking(nowS = 500.0)
        assertEquals(250.0, firstCoordinator.uiState.value.accumulatedScreenBreakS, 1e-9)

        // Recreate coordinator/service at a later monotonic timestamp and restore accumulated 250s.
        val restoredPersisted = mutableListOf<Double>()
        val recreatedCoordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(),
            screenBreakTracker = ScreenBreakTracker(intervalSeconds = 1200.0),
            notifier = notifier,
            onPersistScreenBreakAccumulated = { restoredPersisted.add(it) },
        )
        recreatedCoordinator.startSession(restoredAccumulatedS = persisted.last(), nowS = 10_000.0)
        recreatedCoordinator.startScreenBreakTracking(nowS = 10_000.0)

        recreatedCoordinator.refreshUiState(nowS = 10_949.0)
        assertEquals(1199.0, recreatedCoordinator.uiState.value.accumulatedScreenBreakS, 1e-9)
        assertNull(recreatedCoordinator.checkpointScreenBreak(nowS = 10_949.0))
        assertEquals(0, notifier.breakShownCount)

        val breakEvent = recreatedCoordinator.checkpointScreenBreak(nowS = 10_950.0)
        assertEquals(1200.0, breakEvent?.accumulatedActiveS ?: -1.0, 1e-9)
        assertEquals(1, notifier.breakShownCount)
        assertEquals(0.0, restoredPersisted.last(), 1e-9)
    }
}
