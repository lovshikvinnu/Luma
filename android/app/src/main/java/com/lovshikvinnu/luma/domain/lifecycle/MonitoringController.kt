package com.lovshikvinnu.luma.domain.lifecycle

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.domain.policy.MonitoringPolicyEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates monitoring lifecycle state transitions without owning camera resources.
 * Camera ownership lives exclusively in MonitoringForegroundService.
 */
class MonitoringController(
    initialInputs: MonitoringInputs = MonitoringInputs(
        monitoringMode = MonitoringMode.MANUAL,
        batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
        screenOn = true,
        batterySaverActive = false,
        cameraPermissionGranted = false,
        userExplicitlyStopped = false,
        manualSessionActive = false,
    ),
) {
    private val _state = MutableStateFlow(evaluateState(initialInputs))
    val state: StateFlow<MonitoringState> = _state.asStateFlow()

    private var hasRestoredSettings = false

    /**
     * Restores persisted settings (including explicit Stop state) once on startup before
     * evaluating whether Continuous mode may start.
     */
    fun restoreSettings(settings: LumaSettings) {
        if (hasRestoredSettings) return
        hasRestoredSettings = true
        updateInputs { current ->
            current.copy(
                monitoringMode = settings.monitoringMode,
                batterySaverPolicy = settings.batterySaverPolicy,
                userExplicitlyStopped = settings.userExplicitlyStopped,
                manualSessionActive = if (settings.monitoringMode == MonitoringMode.MANUAL) {
                    false
                } else {
                    current.manualSessionActive
                },
            )
        }
    }

    fun onSettingsChanged(settings: LumaSettings) {
        updateInputs { current ->
            val modeChanged = current.monitoringMode != settings.monitoringMode
            current.copy(
                monitoringMode = settings.monitoringMode,
                batterySaverPolicy = settings.batterySaverPolicy,
                manualSessionActive = if (modeChanged && settings.monitoringMode == MonitoringMode.MANUAL) {
                    false
                } else {
                    current.manualSessionActive
                },
            )
        }
    }

    fun onAppLaunched() {
        updateInputs { current -> current }
    }

    fun onStartRequested() {
        hasRestoredSettings = true
        updateInputs { current ->
            current.copy(
                userExplicitlyStopped = false,
                manualSessionActive = true,
                serviceStartBlocked = false,
                cameraError = false,
            )
        }
    }

    fun onStopRequested() {
        hasRestoredSettings = true
        updateInputs { current ->
            current.copy(
                userExplicitlyStopped = true,
                manualSessionActive = false,
                serviceStartBlocked = false,
                cameraError = false,
            )
        }
    }

    fun onScreenStateChanged(screenOn: Boolean) {
        updateInputs { current ->
            current.copy(
                screenOn = screenOn,
                // Manual mode must remain stopped after screen-off -> screen-on.
                manualSessionActive = if (!screenOn) false else current.manualSessionActive,
                serviceStartBlocked = if (!screenOn) false else current.serviceStartBlocked,
            )
        }
    }

    fun onBatterySaverChanged(batterySaverActive: Boolean) {
        updateInputs { current ->
            current.copy(batterySaverActive = batterySaverActive)
        }
    }

    fun onCameraPermissionChanged(granted: Boolean) {
        updateInputs { current ->
            current.copy(
                cameraPermissionGranted = granted,
                manualSessionActive = if (!granted) false else current.manualSessionActive,
                serviceStartBlocked = if (!granted) false else current.serviceStartBlocked,
            )
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        updateInputs { current ->
            current.copy(
                appInForeground = inForeground,
                serviceStartBlocked = if (inForeground) false else current.serviceStartBlocked,
            )
        }
    }

    fun onServiceRunningChanged(running: Boolean) {
        updateInputs { current ->
            current.copy(
                serviceRunning = running,
                serviceStartBlocked = if (running) false else current.serviceStartBlocked,
            )
        }
    }

    fun onServiceStartBlocked() {
        updateInputs { current ->
            current.copy(
                serviceRunning = false,
                serviceStartBlocked = true,
                manualSessionActive = false,
            )
        }
    }

    /**
     * Records a fatal camera initialization/runtime error atomically with service teardown
     * so foreground policy does not automatically relaunch the service until an explicit user retry.
     */
    fun onCameraError() {
        updateInputs { current ->
            current.copy(
                serviceRunning = false,
                manualSessionActive = false,
                cameraError = true,
            )
        }
    }

    private fun updateInputs(transform: (MonitoringInputs) -> MonitoringInputs) {
        val nextInputs = transform(_state.value.inputs)
        _state.value = evaluateState(nextInputs)
    }

    private fun evaluateState(inputs: MonitoringInputs): MonitoringState {
        val decision = MonitoringPolicyEngine.evaluate(inputs)
        return MonitoringState(
            status = decision.status,
            stopReason = decision.stopReason,
            inputs = inputs,
        )
    }
}
