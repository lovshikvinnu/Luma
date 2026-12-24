package com.lovshikvinnu.luma.ui

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.domain.model.MonitoringStatus
import com.lovshikvinnu.luma.domain.model.StopReason
import com.lovshikvinnu.luma.domain.reminder.ReminderUiState
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LumaUiFormattersTest {

    private fun baseInputs() = MonitoringInputs(
        monitoringMode = MonitoringMode.MANUAL,
        batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
        screenOn = true,
        batterySaverActive = false,
        cameraPermissionGranted = true,
        userExplicitlyStopped = false,
        manualSessionActive = false,
    )

    @Test
    fun heroStatusMapsMonitoringStartingPausedStoppedAndErrorStatesCleanly() {
        val activeHero = buildHeroStatus(
            state = MonitoringState(
                status = MonitoringStatus.MONITORING,
                stopReason = StopReason.NONE,
                inputs = baseInputs(),
            ),
            vision = VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, faceDetected = true),
        )
        assertEquals("Monitoring", activeHero.badge)
        assertEquals(HeroStatusTone.ACTIVE, activeHero.tone)

        val startingHero = buildHeroStatus(
            state = MonitoringState(
                status = MonitoringStatus.MONITORING,
                stopReason = StopReason.NONE,
                inputs = baseInputs(),
            ),
            vision = VisionSnapshot(cameraStatus = CameraStatus.STARTING),
        )
        assertEquals("Starting", startingHero.badge)
        assertEquals(HeroStatusTone.STARTING, startingHero.tone)

        val batterySaverHero = buildHeroStatus(
            state = MonitoringState(
                status = MonitoringStatus.STOPPED,
                stopReason = StopReason.BATTERY_SAVER,
                inputs = baseInputs(),
            ),
            vision = VisionSnapshot(),
        )
        assertEquals("Paused", batterySaverHero.badge)
        assertEquals(HeroStatusTone.IDLE, batterySaverHero.tone)

        val errorHero = buildHeroStatus(
            state = MonitoringState(
                status = MonitoringStatus.STOPPED,
                stopReason = StopReason.CAMERA_ERROR,
                inputs = baseInputs(),
            ),
            vision = VisionSnapshot(
                cameraStatus = CameraStatus.ERROR,
                errorMessage = "java.lang.IllegalStateException: CameraX internal failure",
            ),
        )
        assertEquals("Unavailable", errorHero.badge)
        assertEquals(HeroStatusTone.ATTENTION, errorHero.tone)
        assertFalse(errorHero.detail.contains("IllegalStateException"))
        assertFalse(errorHero.detail.contains("CameraX"))
    }

    @Test
    fun formatsScreenBreakProgressAndRemainingTime() {
        assertEquals("00:00", formatMinutesSeconds(0.0))
        assertEquals("07:15", formatMinutesSeconds(435.9))
        assertEquals("20m 00s left", formatScreenBreakRemaining(0.0))
        assertEquals("12m 45s left", formatScreenBreakRemaining(435.0))
        assertEquals("45s left", formatScreenBreakRemaining(1155.0))
        assertEquals("0s left", formatScreenBreakRemaining(1300.0))
    }

    @Test
    fun formatsBlinkSummaryRespectingNotificationAndActiveStates() {
        val stopped = MonitoringState(
            status = MonitoringStatus.STOPPED,
            stopReason = StopReason.USER_STOPPED,
            inputs = baseInputs(),
        )
        val blockedLine = formatBlinkSummaryLine(
            state = stopped,
            vision = VisionSnapshot(),
            reminderState = ReminderUiState(notificationsEnabled = false),
        )
        assertEquals("Notifications are turned off — blink alerts won't appear.", blockedLine)

        val armedLine = formatBlinkSummaryLine(
            state = stopped,
            vision = VisionSnapshot(),
            reminderState = ReminderUiState(
                notificationsEnabled = true,
                blinkThresholdSeconds = 20,
                blinkCooldownSeconds = 60,
            ),
        )
        assertEquals("Reminders armed at 20s threshold · 60s cooldown.", armedLine)
    }
}
