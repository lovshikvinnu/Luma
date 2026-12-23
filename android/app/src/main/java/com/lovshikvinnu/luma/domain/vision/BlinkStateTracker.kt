package com.lovshikvinnu.luma.domain.vision

/**
 * Pure-Kotlin port of Windows luma/core/blink_state.py.
 *
 * Advances time-since-last-blink only while a face is actively tracked,
 * pausing on temporary face loss.
 */
class BlinkStateTracker {
    var totalBlinks: Int = 0
        private set

    var lastBlinkTimestampS: Double? = null
        private set

    var elapsedWithoutBlinkS: Double = 0.0
        private set

    var trackingActive: Boolean = false
        private set

    private var lastTickTs: Double? = null

    fun reset() {
        totalBlinks = 0
        lastBlinkTimestampS = null
        elapsedWithoutBlinkS = 0.0
        lastTickTs = null
        trackingActive = false
    }

    fun update(
        timestampS: Double,
        faceDetected: Boolean,
        blinkEvent: BlinkEvent? = null,
    ): Double {
        val prevTs = lastTickTs
        if (prevTs != null && trackingActive) {
            val delta = timestampS - prevTs
            if (delta > 0.0) {
                elapsedWithoutBlinkS += delta
            }
        }

        lastTickTs = timestampS

        if (!faceDetected) {
            trackingActive = false
            return elapsedWithoutBlinkS
        }

        trackingActive = true
        if (blinkEvent != null) {
            totalBlinks += 1
            lastBlinkTimestampS = blinkEvent.timestampS
            elapsedWithoutBlinkS = 0.0
        }

        return elapsedWithoutBlinkS
    }
}

/**
 * Adaptive inference rate gate matching Windows monitoring_worker.py intervals:
 * higher rate when a face is actively tracked, lower rate when no face is present.
 */
class InferenceRateGate(
    activeInferenceFps: Double = 13.5,
    noFaceInferenceFps: Double = 4.0,
) {
    private val activeIntervalS: Double = 1.0 / activeInferenceFps
    private val noFaceIntervalS: Double = 1.0 / noFaceInferenceFps
    private var lastInferenceTimestampS: Double? = null
    private var lastFaceDetected: Boolean = false

    fun reset() {
        lastInferenceTimestampS = null
        lastFaceDetected = false
    }

    fun shouldRunInference(timestampS: Double): Boolean {
        val lastTs = lastInferenceTimestampS ?: return true
        val requiredInterval = if (lastFaceDetected) activeIntervalS else noFaceIntervalS
        return (timestampS - lastTs) + 1e-9 >= requiredInterval
    }

    fun recordInference(timestampS: Double, faceDetected: Boolean) {
        lastInferenceTimestampS = timestampS
        lastFaceDetected = faceDetected
    }
}
