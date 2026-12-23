package com.lovshikvinnu.luma.domain.reminder

import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

interface ReminderNotifier {
    fun canPostNotifications(): Boolean
    fun showBlinkReminder(event: ReminderEvent): Boolean
    fun cancelBlinkReminder()
    fun showScreenBreakReminder(event: ScreenBreakEvent): Boolean
    fun cancelScreenBreakReminder()
}

data class ReminderUiState(
    val blinkReminderActive: Boolean = false,
    val screenBreakReminderActive: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val accumulatedScreenBreakS: Double = 0.0,
)

/**
 * Coordinates blink inactivity reminders and independent 20-minute screen-break reminders.
 *
 * Guarantees:
 * - No duplicate blink reminder notifications while one is already active.
 * - Validated blink dismisses only the blink reminder, never the screen-break reminder.
 * - Notification permission denial degrades gracefully without claiming reminders are active.
 */
class ReminderNotificationCoordinator(
    private val reminderEngine: ReminderEngine,
    private val screenBreakTracker: ScreenBreakTracker,
    private val notifier: ReminderNotifier,
    private val onPersistScreenBreakAccumulated: (Double) -> Unit = {},
    private val debugLog: (String) -> Unit = {},
) {
    private val _uiState = MutableStateFlow(
        ReminderUiState(notificationsEnabled = notifier.canPostNotifications()),
    )
    val uiState: StateFlow<ReminderUiState> = _uiState.asStateFlow()

    private var lastObservedTotalBlinks = 0
    private var lastCheckpointAccumulatedS = 0.0
    private var blinkReminderActive = false
    private var screenBreakReminderActive = false

    fun refreshNotificationPermissionState() {
        val enabled = notifier.canPostNotifications()
        if (!enabled) {
            blinkReminderActive = false
            screenBreakReminderActive = false
        }
        publishState(notificationsEnabled = enabled)
    }

    fun startSession(restoredAccumulatedS: Double, nowS: Double) {
        lastObservedTotalBlinks = 0
        blinkReminderActive = false
        reminderEngine.reset()
        screenBreakTracker.reset()
        screenBreakTracker.restoreAccumulated(restoredAccumulatedS)
        lastCheckpointAccumulatedS = screenBreakTracker.accumulatedActiveS
        debugLog(
            "startSession restoredS=${formatSec(screenBreakTracker.accumulatedActiveS)} nowS=${formatSec(nowS)}",
        )
        publishState()
    }

    fun startScreenBreakTracking(nowS: Double) {
        if (screenBreakTracker.isRunning) return
        screenBreakTracker.start(nowS)
        debugLog(
            "screenBreak started nowS=${formatSec(nowS)} accS=${formatSec(screenBreakTracker.accumulatedActiveS)}",
        )
        publishState(nowS = nowS)
    }

    fun pauseScreenBreakTracking(nowS: Double) {
        if (!screenBreakTracker.isRunning) return
        screenBreakTracker.pause(nowS)
        persistScreenBreakIfNeeded(force = true)
        debugLog("screenBreak paused accS=${formatSec(screenBreakTracker.accumulatedActiveS)}")
        publishState()
    }

    fun refreshUiState(nowS: Double) {
        val notificationsEnabled = notifier.canPostNotifications()
        if (!notificationsEnabled && (blinkReminderActive || screenBreakReminderActive)) {
            blinkReminderActive = false
            screenBreakReminderActive = false
        }
        publishState(notificationsEnabled = notificationsEnabled, nowS = nowS)
    }

    fun checkpointScreenBreak(
        nowS: Double,
        forcePersist: Boolean = false,
    ): ScreenBreakEvent? {
        val notificationsEnabled = notifier.canPostNotifications()
        if (!notificationsEnabled && (blinkReminderActive || screenBreakReminderActive)) {
            blinkReminderActive = false
            screenBreakReminderActive = false
        }

        if (!screenBreakTracker.isRunning) {
            if (forcePersist) {
                persistScreenBreakIfNeeded(force = true)
            }
            publishState(notificationsEnabled = notificationsEnabled, nowS = nowS)
            return null
        }

        val event = screenBreakTracker.tick(nowS)
        if (event != null) {
            handleScreenBreakTriggered(event, notificationsEnabled)
            persistScreenBreakIfNeeded(force = true)
        } else {
            val currentAcc = screenBreakTracker.accumulatedActiveS
            if (forcePersist || currentAcc - lastCheckpointAccumulatedS >= CHECKPOINT_INTERVAL_S) {
                persistScreenBreakIfNeeded(force = true)
                debugLog("screenBreak checkpoint accS=${formatSec(currentAcc)} forced=$forcePersist")
            }
        }
        publishState(notificationsEnabled = notificationsEnabled, nowS = nowS)
        return event
    }

    fun nextCheckpointOrTriggerDelayMs(
        nowS: Double,
        checkpointIntervalS: Double = CHECKPOINT_INTERVAL_S,
    ): Long? {
        if (!screenBreakTracker.isRunning || !screenBreakTracker.enabled) return null
        val currentAcc = screenBreakTracker.currentAccumulatedSeconds(nowS)
        val remainingToTriggerS = screenBreakTracker.remainingSeconds(nowS)
        val elapsedSinceCheckpointS = (currentAcc - lastCheckpointAccumulatedS).coerceAtLeast(0.0)
        val remainingToCheckpointS = (checkpointIntervalS - elapsedSinceCheckpointS).coerceAtLeast(1.0)
        val waitS = minOf(remainingToTriggerS, remainingToCheckpointS)
        return (waitS * 1000.0).toLong().coerceAtLeast(1L)
    }

    fun onVisionSnapshot(snapshot: VisionSnapshot, nowS: Double) {
        val notificationsEnabled = notifier.canPostNotifications()
        if (!notificationsEnabled && (blinkReminderActive || screenBreakReminderActive)) {
            blinkReminderActive = false
            screenBreakReminderActive = false
        }

        if (snapshot.cameraStatus != CameraStatus.ACTIVE) {
            pauseScreenBreakTracking(nowS)
            publishState(notificationsEnabled = notificationsEnabled)
            return
        }

        if (!screenBreakTracker.isRunning) {
            startScreenBreakTracking(nowS)
        }

        val blinkOccurred = snapshot.totalBlinks > lastObservedTotalBlinks
        lastObservedTotalBlinks = snapshot.totalBlinks

        if (blinkOccurred) {
            if (blinkReminderActive) {
                notifier.cancelBlinkReminder()
                blinkReminderActive = false
                debugLog("blinkReminder cancelled by validated blink totalBlinks=${snapshot.totalBlinks}")
            }
            publishState(notificationsEnabled = notificationsEnabled, nowS = nowS)
            return
        }

        if (!blinkReminderActive && snapshot.faceDetected) {
            val event = reminderEngine.evaluate(
                timestampS = nowS,
                faceDetected = true,
                elapsedWithoutBlinkS = snapshot.timeSinceLastBlinkS,
            )
            if (event != null && notificationsEnabled) {
                val posted = notifier.showBlinkReminder(event)
                blinkReminderActive = posted
                debugLog(
                    "blinkReminder evaluated elapsedS=${formatSec(event.elapsedWithoutBlinkS)} posted=$posted",
                )
            }
        }

        publishState(notificationsEnabled = notificationsEnabled, nowS = nowS)
    }

    fun evaluateScreenBreak(nowS: Double): ScreenBreakEvent? =
        checkpointScreenBreak(nowS = nowS, forcePersist = false)

    fun remainingScreenBreakDelayMs(nowS: Double): Long? {
        if (!screenBreakTracker.isRunning || !screenBreakTracker.enabled) return null
        val remainingS = screenBreakTracker.remainingSeconds(nowS)
        return (remainingS * 1000.0).toLong().coerceAtLeast(1L)
    }

    fun onBlinkReminderDismissed() {
        notifier.cancelBlinkReminder()
        blinkReminderActive = false
        debugLog("blinkReminder manually dismissed")
        publishState()
    }

    fun onScreenBreakReminderDismissed() {
        notifier.cancelScreenBreakReminder()
        screenBreakReminderActive = false
        debugLog("screenBreakReminder manually dismissed")
        publishState()
    }

    fun stopSession(nowS: Double) {
        if (screenBreakTracker.isRunning) {
            screenBreakTracker.pause(nowS)
        }
        persistScreenBreakIfNeeded(force = true)
        if (blinkReminderActive) {
            notifier.cancelBlinkReminder()
            blinkReminderActive = false
        }
        reminderEngine.reset()
        lastObservedTotalBlinks = 0
        debugLog("stopSession persistedS=${formatSec(screenBreakTracker.accumulatedActiveS)}")
        publishState()
    }

    private fun handleScreenBreakTriggered(
        event: ScreenBreakEvent,
        notificationsEnabled: Boolean,
    ) {
        if (notificationsEnabled) {
            val posted = notifier.showScreenBreakReminder(event)
            if (posted) {
                screenBreakReminderActive = true
            }
            debugLog("screenBreak triggered accS=${formatSec(event.accumulatedActiveS)} posted=$posted")
        } else {
            debugLog("screenBreak triggered accS=${formatSec(event.accumulatedActiveS)} notificationsDisabled")
        }
    }

    private fun persistScreenBreakIfNeeded(force: Boolean) {
        val value = screenBreakTracker.accumulatedActiveS
        if (force || kotlin.math.abs(value - lastCheckpointAccumulatedS) >= CHECKPOINT_INTERVAL_S) {
            lastCheckpointAccumulatedS = value
            onPersistScreenBreakAccumulated(value)
        }
    }

    private fun publishState(
        notificationsEnabled: Boolean = notifier.canPostNotifications(),
        nowS: Double? = null,
    ) {
        val acc = if (nowS != null) {
            screenBreakTracker.currentAccumulatedSeconds(nowS)
        } else {
            screenBreakTracker.accumulatedActiveS
        }
        _uiState.value = ReminderUiState(
            blinkReminderActive = blinkReminderActive && notificationsEnabled,
            screenBreakReminderActive = screenBreakReminderActive && notificationsEnabled,
            notificationsEnabled = notificationsEnabled,
            accumulatedScreenBreakS = acc,
        )
    }

    private fun formatSec(value: Double): String = String.format(Locale.US, "%.1f", value)

    companion object {
        internal const val CHECKPOINT_INTERVAL_S = 60.0
    }
}
