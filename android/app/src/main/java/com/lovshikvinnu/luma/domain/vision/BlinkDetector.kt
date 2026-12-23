package com.lovshikvinnu.luma.domain.vision

enum class EyeState {
    UNKNOWN,
    OPEN,
    CLOSED,
}

data class BlinkEvent(
    val timestampS: Double,
    val durationS: Double,
    val minEar: Double,
)

/**
 * Pure-Kotlin port of Windows luma/core/blink_detector.py.
 *
 * Detects blinks as temporally validated open -> closed -> open EAR transitions.
 */
class BlinkDetector(
    private val config: BlinkDetectionConfig = BlinkDetectionConfig(),
) {
    val closeThreshold: Double = config.earThreshold
    val openThreshold: Double = config.earThreshold + config.earHysteresis

    var state: EyeState = EyeState.UNKNOWN
        private set

    private var closedStartTs: Double? = null
    private var closedFrameCount: Int = 0
    private var minEarInClosure: Double = 1.0

    fun reset() {
        state = EyeState.UNKNOWN
        closedStartTs = null
        closedFrameCount = 0
        minEarInClosure = 1.0
    }

    fun update(ear: Double?, timestampS: Double): BlinkEvent? {
        if (ear == null || !ear.isFinite()) {
            reset()
            return null
        }

        if (state == EyeState.UNKNOWN) {
            if (ear >= openThreshold) {
                state = EyeState.OPEN
            }
            return null
        }

        if (state == EyeState.OPEN) {
            if (ear < closeThreshold) {
                state = EyeState.CLOSED
                closedStartTs = timestampS
                closedFrameCount = 1
                minEarInClosure = ear
            }
            return null
        }

        // Current state is CLOSED.
        if (ear < openThreshold) {
            closedFrameCount += 1
            if (ear < minEarInClosure) {
                minEarInClosure = ear
            }
            return null
        }

        // Transition CLOSED -> OPEN: validate duration and frame count.
        val closedStart = closedStartTs
        val closedFrames = closedFrameCount
        val minEar = minEarInClosure

        state = EyeState.OPEN
        closedStartTs = null
        closedFrameCount = 0
        minEarInClosure = 1.0

        if (closedStart == null) {
            return null
        }

        val duration = timestampS - closedStart
        if (closedFrames < config.minConsecutiveClosedFrames) {
            return null
        }
        if (duration < config.minBlinkDurationS || duration > config.maxBlinkDurationS) {
            return null
        }

        return BlinkEvent(
            timestampS = timestampS,
            durationS = duration,
            minEar = minEar,
        )
    }
}
