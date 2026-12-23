package com.lovshikvinnu.luma.platform.service

import com.lovshikvinnu.luma.domain.lifecycle.MonitoringController
import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.domain.model.StopReason
import com.lovshikvinnu.luma.platform.notifications.ResumeFallbackNotifier

interface MonitoringServiceLauncher {
    fun startMonitoringService(): Boolean
    fun stopMonitoringService()
}

/**
 * Bridges MonitoringController state transitions to MonitoringForegroundService start/stop calls
 * without starting a camera foreground service from the background or issuing duplicate starts.
 */
class MonitoringServiceCoordinator(
    private val monitoringController: MonitoringController,
    private val serviceLauncher: MonitoringServiceLauncher,
    private val resumeNotifier: ResumeFallbackNotifier,
) {
    private var startInFlight = false

    fun onStateChanged(state: MonitoringState) {
        if (state.isMonitoring) {
            resumeNotifier.cancelTapToResume()
            if (state.inputs.serviceRunning) {
                startInFlight = false
                return
            }
            if (!startInFlight && state.inputs.appInForeground) {
                startInFlight = true
                val started = serviceLauncher.startMonitoringService()
                if (!started) {
                    startInFlight = false
                    monitoringController.onServiceStartBlocked()
                }
            }
            return
        }

        startInFlight = false
        if (state.inputs.serviceRunning) {
            serviceLauncher.stopMonitoringService()
        }

        if (state.stopReason == StopReason.REQUIRES_APP_TO_RESUME) {
            resumeNotifier.showTapToResume()
        } else {
            resumeNotifier.cancelTapToResume()
        }
    }
}
