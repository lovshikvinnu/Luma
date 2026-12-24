package com.lovshikvinnu.luma.domain.reminder

/**
 * Pure-Kotlin port of Windows luma/core/screen_break.py.
 *
 * Accumulates active monitoring time on a monotonic clock independently of blink detection
 * and VisionSnapshot frequency, preserving accumulated time across pauses and restorations.
 */
data class ScreenBreakEvent(
    val timestampS: Double,
    val accumulatedActiveS: Double,
    val title: String,
    val message: String,
)

class ScreenBreakTracker(
    enabled: Boolean = true,
    val intervalSeconds: Double = DEFAULT_INTERVAL_SECONDS,
) {
    init {
        require(intervalSeconds > 0.0) {
            "intervalSeconds must be > 0, got $intervalSeconds"
        }
    }

    var enabled: Boolean = enabled
        private set

    var accumulatedActiveS: Double = 0.0
        private set

    var isRunning: Boolean = false
        private set

    private var lastTickTs: Double? = null

    fun restoreAccumulated(accumulatedS: Double) {
        if (!enabled) {
            accumulatedActiveS = 0.0
            return
        }
        val clamped = accumulatedS.coerceIn(0.0, intervalSeconds)
        accumulatedActiveS = clamped
    }

    fun setEnabled(enabled: Boolean, timestampS: Double) {
        if (enabled == this.enabled) return
        this.enabled = enabled
        if (!enabled) {
            accumulatedActiveS = 0.0
            lastTickTs = null
        } else {
            accumulatedActiveS = 0.0
            lastTickTs = if (isRunning) timestampS else null
        }
    }

    fun start(timestampS: Double) {
        if (isRunning) return
        isRunning = true
        lastTickTs = if (enabled) timestampS else null
    }

    fun pause(timestampS: Double) {
        if (!isRunning) return
        val last = lastTickTs
        if (enabled && last != null) {
            val delta = timestampS - last
            if (delta > 0.0) {
                accumulatedActiveS += delta
            }
        }
        isRunning = false
        lastTickTs = null
    }

    fun reset() {
        accumulatedActiveS = 0.0
        isRunning = false
        lastTickTs = null
    }

    fun remainingSeconds(timestampS: Double): Double {
        if (!enabled) return intervalSeconds
        val current = currentAccumulatedSeconds(timestampS)
        return (intervalSeconds - current).coerceAtLeast(0.0)
    }

    fun currentAccumulatedSeconds(timestampS: Double): Double {
        if (!isRunning || !enabled) return accumulatedActiveS
        val last = lastTickTs ?: return accumulatedActiveS
        val delta = (timestampS - last).coerceAtLeast(0.0)
        return accumulatedActiveS + delta
    }

    fun tick(timestampS: Double): ScreenBreakEvent? {
        if (!isRunning || !enabled) return null

        val last = lastTickTs
        if (last != null) {
            val delta = timestampS - last
            if (delta > 0.0) {
                accumulatedActiveS += delta
            }
        }
        lastTickTs = timestampS

        if (accumulatedActiveS < intervalSeconds) {
            return null
        }

        val triggeredS = accumulatedActiveS
        accumulatedActiveS = 0.0
        return ScreenBreakEvent(
            timestampS = timestampS,
            accumulatedActiveS = triggeredS,
            title = SCREEN_BREAK_TITLE,
            message = SCREEN_BREAK_MESSAGE,
        )
    }

    companion object {
        const val DEFAULT_INTERVAL_SECONDS = 20.0 * 60.0 // 1200.0 s
        const val SCREEN_BREAK_TITLE = "Time for a break!"
        const val SCREEN_BREAK_MESSAGE =
            "You've been at your screen for 20 minutes. Look away, get up, and take a " +
                "short walk. Your eyes and body deserve a little break."
    }
}
