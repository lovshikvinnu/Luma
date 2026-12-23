package com.lovshikvinnu.luma.domain.vision

import kotlin.math.hypot

data class Point2D(
    val x: Double,
    val y: Double,
)

data class EyeLandmarks(
    val left: List<Point2D>,
    val right: List<Point2D>,
) {
    init {
        require(left.size == 6) { "Expected 6 left eye landmarks, got ${left.size}" }
        require(right.size == 6) { "Expected 6 right eye landmarks, got ${right.size}" }
    }
}

data class EyeEarResult(
    val leftEar: Double,
    val rightEar: Double,
    val averageEar: Double,
)

/**
 * Pure-Kotlin port of Windows luma/core/ear.py and landmark extraction scaling.
 *
 * Point ordering follows the standard EAR convention:
 * (corner_a, upper_a, upper_b, corner_b, lower_b, lower_a).
 */
object EyeAspectRatio {
    val RIGHT_EYE_INDICES = intArrayOf(33, 160, 158, 133, 153, 144)
    val LEFT_EYE_INDICES = intArrayOf(362, 385, 387, 263, 373, 380)
    private val REQUIRED_MAX_INDEX = maxOf(RIGHT_EYE_INDICES.max(), LEFT_EYE_INDICES.max())
    private const val MIN_HORIZONTAL_DISTANCE = 1e-6

    fun calculateEar(eyePoints: List<Point2D>): Double {
        require(eyePoints.size == 6) {
            "Expected exactly 6 eye landmarks, got ${eyePoints.size}"
        }
        for ((idx, pt) in eyePoints.withIndex()) {
            require(pt.x.isFinite() && pt.y.isFinite()) {
                "Landmark $idx has non-finite coordinates: (${pt.x}, ${pt.y})"
            }
        }

        val p1 = eyePoints[0]
        val p2 = eyePoints[1]
        val p3 = eyePoints[2]
        val p4 = eyePoints[3]
        val p5 = eyePoints[4]
        val p6 = eyePoints[5]

        val horizontal = hypot(p1.x - p4.x, p1.y - p4.y)
        require(horizontal > MIN_HORIZONTAL_DISTANCE) {
            "Horizontal eye distance is zero or degenerate"
        }

        val verticalA = hypot(p2.x - p6.x, p2.y - p6.y)
        val verticalB = hypot(p3.x - p5.x, p3.y - p5.y)
        return (verticalA + verticalB) / (2.0 * horizontal)
    }

    fun calculateEyeEars(landmarks: EyeLandmarks): EyeEarResult {
        val leftEar = calculateEar(landmarks.left)
        val rightEar = calculateEar(landmarks.right)
        val avgEar = (leftEar + rightEar) / 2.0
        return EyeEarResult(leftEar = leftEar, rightEar = rightEar, averageEar = avgEar)
    }

    /**
     * Returns the upright (width, height) dimensions after applying MediaPipe's
     * clockwise rotationDegrees so normalized landmarks scale without aspect distortion.
     */
    fun uprightDimensions(rawWidth: Int, rawHeight: Int, rotationDegrees: Int): Pair<Int, Int> {
        require(rawWidth > 0 && rawHeight > 0) {
            "Frame dimensions must be positive: ${rawWidth}x$rawHeight"
        }
        val normalized = ((rotationDegrees % 360) + 360) % 360
        require(normalized % 90 == 0) {
            "rotationDegrees must be a multiple of 90, got $rotationDegrees"
        }
        return if (normalized == 90 || normalized == 270) {
            rawHeight to rawWidth
        } else {
            rawWidth to rawHeight
        }
    }

    fun extractEyeLandmarks(
        normalizedLandmarks: List<Point2D>,
        rawFrameWidth: Int,
        rawFrameHeight: Int,
        rotationDegrees: Int = 0,
    ): EyeLandmarks? {
        if (normalizedLandmarks.size <= REQUIRED_MAX_INDEX) {
            return null
        }
        val (uprightW, uprightH) = uprightDimensions(rawFrameWidth, rawFrameHeight, rotationDegrees)

        fun toPixelPoints(indices: IntArray): List<Point2D> =
            indices.map { idx ->
                val lm = normalizedLandmarks[idx]
                Point2D(lm.x * uprightW, lm.y * uprightH)
            }

        return EyeLandmarks(
            left = toPixelPoints(LEFT_EYE_INDICES),
            right = toPixelPoints(RIGHT_EYE_INDICES),
        )
    }
}
