package com.lovshikvinnu.luma.domain.model

enum class MonitoringMode {
    CONTINUOUS,
    MANUAL,
}

enum class BatterySaverPolicy {
    STOP_DURING_BATTERY_SAVER,
    ALLOW_DURING_BATTERY_SAVER,
}

enum class MonitoringStatus {
    STOPPED,
    MONITORING,
}

enum class StopReason {
    NONE,
    NOT_STARTED,
    USER_STOPPED,
    SCREEN_OFF,
    BATTERY_SAVER,
    CAMERA_PERMISSION_MISSING,
    MANUAL_MODE_REQUIRES_START,
    REQUIRES_APP_TO_RESUME,
    CAMERA_ERROR,
}

object ReminderSettingsConfig {
    const val MIN_BLINK_THRESHOLD_S = 5
    const val MAX_BLINK_THRESHOLD_S = 120
    const val DEFAULT_BLINK_THRESHOLD_S = 15
    val BLINK_THRESHOLD_PRESETS_S = listOf(10, 15, 20, 30, 45, 60)

    const val MIN_BLINK_COOLDOWN_S = 10
    const val MAX_BLINK_COOLDOWN_S = 300
    const val DEFAULT_BLINK_COOLDOWN_S = 30

    const val DEFAULT_SCREEN_BREAK_ENABLED = true
    const val FIXED_SCREEN_BREAK_INTERVAL_MINUTES = 20

    fun isValidBlinkThreshold(seconds: Int): Boolean =
        seconds in MIN_BLINK_THRESHOLD_S..MAX_BLINK_THRESHOLD_S

    fun isValidBlinkCooldown(seconds: Int): Boolean =
        seconds in MIN_BLINK_COOLDOWN_S..MAX_BLINK_COOLDOWN_S

    fun parseBlinkThresholdInput(raw: String): Int? =
        raw.trim().toIntOrNull()?.takeIf(::isValidBlinkThreshold)

    fun parseBlinkCooldownInput(raw: String): Int? =
        raw.trim().toIntOrNull()?.takeIf(::isValidBlinkCooldown)

    fun clampBlinkThreshold(seconds: Int): Int =
        seconds.coerceIn(MIN_BLINK_THRESHOLD_S, MAX_BLINK_THRESHOLD_S)

    fun clampBlinkCooldown(seconds: Int): Int =
        seconds.coerceIn(MIN_BLINK_COOLDOWN_S, MAX_BLINK_COOLDOWN_S)
}

data class LumaSettings(
    val monitoringMode: MonitoringMode = MonitoringMode.MANUAL,
    val batterySaverPolicy: BatterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
    val userExplicitlyStopped: Boolean = false,
    val screenBreakAccumulatedS: Double = 0.0,
    val blinkThresholdSeconds: Int = ReminderSettingsConfig.DEFAULT_BLINK_THRESHOLD_S,
    val blinkCooldownSeconds: Int = ReminderSettingsConfig.DEFAULT_BLINK_COOLDOWN_S,
    val screenBreakEnabled: Boolean = ReminderSettingsConfig.DEFAULT_SCREEN_BREAK_ENABLED,
)

data class MonitoringInputs(
    val monitoringMode: MonitoringMode,
    val batterySaverPolicy: BatterySaverPolicy,
    val screenOn: Boolean,
    val batterySaverActive: Boolean,
    val cameraPermissionGranted: Boolean,
    val userExplicitlyStopped: Boolean,
    val manualSessionActive: Boolean,
    val appInForeground: Boolean = true,
    val serviceRunning: Boolean = false,
    val serviceStartBlocked: Boolean = false,
    val cameraError: Boolean = false,
)

data class MonitoringState(
    val status: MonitoringStatus = MonitoringStatus.STOPPED,
    val stopReason: StopReason = StopReason.NOT_STARTED,
    val inputs: MonitoringInputs = MonitoringInputs(
        monitoringMode = MonitoringMode.MANUAL,
        batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
        screenOn = true,
        batterySaverActive = false,
        cameraPermissionGranted = false,
        userExplicitlyStopped = false,
        manualSessionActive = false,
    ),
) {
    val isMonitoring: Boolean get() = status == MonitoringStatus.MONITORING
}
