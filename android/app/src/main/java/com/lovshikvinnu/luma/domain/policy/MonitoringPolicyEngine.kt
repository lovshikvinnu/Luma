package com.lovshikvinnu.luma.domain.policy

import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.MonitoringInputs
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringStatus
import com.lovshikvinnu.luma.domain.model.StopReason

data class MonitoringDecision(
    val status: MonitoringStatus,
    val stopReason: StopReason,
)

/**
 * Pure, side-effect-free policy engine for Luma's locked monitoring rules.
 *
 * Priority order:
 * 1. Missing/revoked camera permission always stops monitoring.
 * 2. Screen off always stops monitoring (overrides Battery Saver allow policy).
 * 3. Battery Saver active with STOP_DURING_BATTERY_SAVER stops monitoring.
 * 4. Explicit user Stop prevents automatic restart.
 * 5. Continuous mode monitors when permitted; Manual mode requires an active manual session.
 */
object MonitoringPolicyEngine {

    fun evaluate(inputs: MonitoringInputs): MonitoringDecision {
        if (!inputs.cameraPermissionGranted) {
            return MonitoringDecision(MonitoringStatus.STOPPED, StopReason.CAMERA_PERMISSION_MISSING)
        }

        if (!inputs.screenOn) {
            return MonitoringDecision(MonitoringStatus.STOPPED, StopReason.SCREEN_OFF)
        }

        if (
            inputs.batterySaverActive &&
            inputs.batterySaverPolicy == BatterySaverPolicy.STOP_DURING_BATTERY_SAVER
        ) {
            return MonitoringDecision(MonitoringStatus.STOPPED, StopReason.BATTERY_SAVER)
        }

        if (inputs.userExplicitlyStopped) {
            return MonitoringDecision(MonitoringStatus.STOPPED, StopReason.USER_STOPPED)
        }

        if (!inputs.appInForeground) {
            return MonitoringDecision(MonitoringStatus.STOPPED, StopReason.APP_IN_BACKGROUND)
        }

        return when (inputs.monitoringMode) {
            MonitoringMode.CONTINUOUS -> {
                MonitoringDecision(MonitoringStatus.MONITORING, StopReason.NONE)
            }

            MonitoringMode.MANUAL -> {
                if (inputs.manualSessionActive) {
                    MonitoringDecision(MonitoringStatus.MONITORING, StopReason.NONE)
                } else {
                    MonitoringDecision(MonitoringStatus.STOPPED, StopReason.MANUAL_MODE_REQUIRES_START)
                }
            }
        }
    }
}
