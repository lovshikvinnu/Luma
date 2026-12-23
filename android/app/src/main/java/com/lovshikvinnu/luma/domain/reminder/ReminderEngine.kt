package com.lovshikvinnu.luma.domain.reminder

import java.util.Locale
import kotlin.math.max

data class ReminderConfig(
    val thresholdSeconds: Double = 15.0,
    val cooldownSeconds: Double = 30.0,
) {
    init {
        require(thresholdSeconds > 0.0) {
            "thresholdSeconds must be > 0, got $thresholdSeconds"
        }
        require(cooldownSeconds >= 0.0) {
            "cooldownSeconds must be >= 0, got $cooldownSeconds"
        }
    }
}

data class ReminderEvent(
    val timestampS: Double,
    val elapsedWithoutBlinkS: Double,
    val message: String,
)

/**
 * Pure-Kotlin port of Windows luma/core/reminder.py.
 *
 * Fires only when a face is actively tracked, face-tracked inactivity meets thresholdSeconds,
 * and monotonic cooldownSeconds have elapsed since the previous reminder.
 */
class ReminderEngine(
    initialConfig: ReminderConfig = ReminderConfig(),
) {
    private var config: ReminderConfig = initialConfig
    private var lastReminderTs: Double? = null

    val thresholdSeconds: Double
        get() = config.thresholdSeconds

    val cooldownSeconds: Double
        get() = config.cooldownSeconds

    val lastReminderTimestampS: Double?
        get() = lastReminderTs

    fun updateConfig(newConfig: ReminderConfig) {
        config = newConfig
    }

    fun reset() {
        lastReminderTs = null
    }

    fun remainingCooldownS(timestampS: Double): Double {
        val last = lastReminderTs ?: return 0.0
        val elapsed = timestampS - last
        return max(0.0, config.cooldownSeconds - elapsed)
    }

    fun evaluate(
        timestampS: Double,
        faceDetected: Boolean,
        elapsedWithoutBlinkS: Double,
    ): ReminderEvent? {
        if (!faceDetected) {
            return null
        }

        if (elapsedWithoutBlinkS < config.thresholdSeconds) {
            return null
        }

        val last = lastReminderTs
        if (last != null) {
            val sinceLast = timestampS - last
            if (sinceLast < config.cooldownSeconds) {
                return null
            }
        }

        lastReminderTs = timestampS
        val message = String.format(
            Locale.US,
            "Time to blink — no blink detected for %.1f s.",
            elapsedWithoutBlinkS,
        )
        return ReminderEvent(
            timestampS = timestampS,
            elapsedWithoutBlinkS = elapsedWithoutBlinkS,
            message = message,
        )
    }
}
