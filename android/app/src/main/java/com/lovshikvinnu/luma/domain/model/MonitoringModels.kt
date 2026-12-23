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

data class LumaSettings(
    val monitoringMode: MonitoringMode = MonitoringMode.MANUAL,
    val batterySaverPolicy: BatterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
    val userExplicitlyStopped: Boolean = false,
    val screenBreakAccumulatedS: Double = 0.0,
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
