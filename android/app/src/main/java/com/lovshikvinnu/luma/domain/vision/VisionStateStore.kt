package com.lovshikvinnu.luma.domain.vision

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide observable state bridge for live camera/blink telemetry.
 * Updated exclusively by MonitoringForegroundService while running and observed by UI.
 */
class VisionStateStore {
    private val _snapshot = MutableStateFlow(VisionSnapshot())
    val snapshot: StateFlow<VisionSnapshot> = _snapshot.asStateFlow()

    fun update(snapshot: VisionSnapshot) {
        _snapshot.value = snapshot
    }

    fun resetToStopped() {
        _snapshot.value = VisionSnapshot(cameraStatus = CameraStatus.STOPPED)
    }

    fun resetPreservingError() {
        val current = _snapshot.value
        if (current.cameraStatus == CameraStatus.ERROR ||
            current.cameraStatus == CameraStatus.UNAVAILABLE
        ) {
            return
        }
        _snapshot.value = VisionSnapshot(cameraStatus = CameraStatus.STOPPED)
    }
}
