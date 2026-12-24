package com.lovshikvinnu.luma.ui

import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.domain.model.ReminderSettingsConfig
import com.lovshikvinnu.luma.domain.model.StopReason
import com.lovshikvinnu.luma.domain.reminder.ReminderUiState
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import java.util.Locale

internal enum class HeroStatusTone {
    ACTIVE,
    STARTING,
    ATTENTION,
    IDLE,
}

internal data class HeroStatusPresentation(
    val badge: String,
    val headline: String,
    val detail: String,
    val tone: HeroStatusTone,
)

internal fun buildHeroStatus(
    state: MonitoringState,
    vision: VisionSnapshot,
): HeroStatusPresentation {
    if (state.isMonitoring) {
        return when (vision.cameraStatus) {
            CameraStatus.ACTIVE -> HeroStatusPresentation(
                badge = "Monitoring",
                headline = "Blink monitoring is active",
                detail = if (vision.faceDetected) {
                    "Face tracked locally in memory. Continues while you use other apps."
                } else {
                    "Camera is active. Position your face in front camera view to track blinks."
                },
                tone = HeroStatusTone.ACTIVE,
            )

            CameraStatus.STARTING -> HeroStatusPresentation(
                badge = "Starting",
                headline = "Starting front camera",
                detail = "Preparing local blink detection.",
                tone = HeroStatusTone.STARTING,
            )

            CameraStatus.UNAVAILABLE, CameraStatus.ERROR -> HeroStatusPresentation(
                badge = "Unavailable",
                headline = "Camera temporarily unavailable",
                detail = "Front camera could not be opened. Check that no other app is using it.",
                tone = HeroStatusTone.ATTENTION,
            )

            CameraStatus.STOPPED -> HeroStatusPresentation(
                badge = "Monitoring",
                headline = "Monitoring active",
                detail = "Preparing camera session.",
                tone = HeroStatusTone.STARTING,
            )
        }
    }

    return when (state.stopReason) {
        StopReason.CAMERA_PERMISSION_MISSING -> HeroStatusPresentation(
            badge = "Permission needed",
            headline = "Camera permission required",
            detail = "Allow front-camera access to detect blinks locally.",
            tone = HeroStatusTone.ATTENTION,
        )

        StopReason.BATTERY_SAVER -> HeroStatusPresentation(
            badge = "Paused",
            headline = "Paused for Battery Saver",
            detail = "Monitoring stopped automatically per your Battery Saver setting.",
            tone = HeroStatusTone.IDLE,
        )

        StopReason.SCREEN_OFF -> HeroStatusPresentation(
            badge = "Paused",
            headline = "Paused while screen is off",
            detail = "Camera resources are released whenever the screen turns off.",
            tone = HeroStatusTone.IDLE,
        )

        StopReason.REQUIRES_APP_TO_RESUME -> HeroStatusPresentation(
            badge = "Paused",
            headline = "Ready to resume",
            detail = "Monitoring paused while backgrounded. Tap Start to resume.",
            tone = HeroStatusTone.IDLE,
        )

        StopReason.CAMERA_ERROR -> HeroStatusPresentation(
            badge = "Unavailable",
            headline = "Front camera unavailable",
            detail = "Luma couldn't access the front camera right now. Tap Start monitoring to try again.",
            tone = HeroStatusTone.ATTENTION,
        )

        StopReason.USER_STOPPED -> HeroStatusPresentation(
            badge = "Stopped",
            headline = "Monitoring stopped",
            detail = "Camera is off. Tap Start monitoring whenever you're ready.",
            tone = HeroStatusTone.IDLE,
        )

        StopReason.MANUAL_MODE_REQUIRES_START -> HeroStatusPresentation(
            badge = "Stopped",
            headline = "Manual mode active",
            detail = "Tap Start monitoring to begin a blink-monitoring session.",
            tone = HeroStatusTone.IDLE,
        )

        StopReason.NOT_STARTED, StopReason.NONE -> HeroStatusPresentation(
            badge = "Stopped",
            headline = "Monitoring is off",
            detail = "Tap Start monitoring to begin local blink and screen-break tracking.",
            tone = HeroStatusTone.IDLE,
        )
    }
}

internal fun formatMinutesSeconds(secondsDouble: Double): String {
    val totalSeconds = secondsDouble.toInt().coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

internal fun screenBreakIntervalSeconds(): Double =
    ReminderSettingsConfig.FIXED_SCREEN_BREAK_INTERVAL_MINUTES * 60.0

internal fun formatScreenBreakRemaining(accumulatedSeconds: Double): String {
    val remaining = (screenBreakIntervalSeconds() - accumulatedSeconds).coerceAtLeast(0.0)
    val total = remaining.toInt()
    val minutes = total / 60
    val seconds = total % 60
    return if (minutes > 0) {
        "${minutes}m ${String.format(Locale.US, "%02d", seconds)}s left"
    } else {
        "${seconds}s left"
    }
}

internal fun formatBlinkSummaryLine(
    state: MonitoringState,
    vision: VisionSnapshot,
    reminderState: ReminderUiState,
): String {
    if (!reminderState.notificationsEnabled) {
        return "Notifications are turned off — blink alerts won't appear."
    }
    if (reminderState.blinkReminderActive) {
        return "Blink reminder shown — blink naturally to dismiss."
    }
    if (!state.isMonitoring) {
        return "Reminders armed at ${reminderState.blinkThresholdSeconds}s threshold · ${reminderState.blinkCooldownSeconds}s cooldown."
    }
    if (vision.timerPaused || !vision.faceDetected) {
        return "Timer paused while waiting for face detection."
    }
    return "Reminding after ${reminderState.blinkThresholdSeconds}s without a blink."
}
