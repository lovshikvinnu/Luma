package com.lovshikvinnu.luma.domain.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EyeAspectRatioTest {

    private fun makeEye(horizontalWidth: Double = 10.0, verticalOpening: Double = 3.0): List<Point2D> {
        val hw = horizontalWidth / 2.0
        val vo = verticalOpening / 2.0
        return listOf(
            Point2D(-hw, 0.0),
            Point2D(-hw / 2.0, -vo),
            Point2D(hw / 2.0, -vo),
            Point2D(hw, 0.0),
            Point2D(hw / 2.0, vo),
            Point2D(-hw / 2.0, vo),
        )
    }

    @Test
    fun openEyeEarMatchesFormula() {
        val eye = makeEye(horizontalWidth = 10.0, verticalOpening = 3.0)
        assertEquals(0.30, EyeAspectRatio.calculateEar(eye), 1e-9)
    }

    @Test
    fun closedEyeEarIsLow() {
        val eye = makeEye(horizontalWidth = 10.0, verticalOpening = 0.8)
        assertEquals(0.08, EyeAspectRatio.calculateEar(eye), 1e-9)
    }

    @Test
    fun fullyClosedEyeEarIsZero() {
        val eye = makeEye(horizontalWidth = 10.0, verticalOpening = 0.0)
        assertEquals(0.0, EyeAspectRatio.calculateEar(eye), 1e-9)
    }

    @Test
    fun earIsScaleInvariant() {
        val small = makeEye(horizontalWidth = 10.0, verticalOpening = 2.8)
        val large = makeEye(horizontalWidth = 100.0, verticalOpening = 28.0)
        assertEquals(EyeAspectRatio.calculateEar(small), EyeAspectRatio.calculateEar(large), 1e-9)
    }

    @Test
    fun calculateEyeEarsReturnsLeftRightAndAverage() {
        val left = makeEye(horizontalWidth = 10.0, verticalOpening = 3.2) // 0.32
        val right = makeEye(horizontalWidth = 10.0, verticalOpening = 2.4) // 0.24
        val result = EyeAspectRatio.calculateEyeEars(EyeLandmarks(left = left, right = right))

        assertEquals(0.32, result.leftEar, 1e-9)
        assertEquals(0.24, result.rightEar, 1e-9)
        assertEquals(0.28, result.averageEar, 1e-9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsWrongLandmarkCount() {
        EyeAspectRatio.calculateEar(List(5) { Point2D(0.0, 0.0) })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroHorizontalDistance() {
        val degenerate = listOf(
            Point2D(5.0, 0.0),
            Point2D(5.0, -1.0),
            Point2D(5.0, -1.0),
            Point2D(5.0, 0.0),
            Point2D(5.0, 1.0),
            Point2D(5.0, 1.0),
        )
        EyeAspectRatio.calculateEar(degenerate)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonFiniteCoordinates() {
        val bad = makeEye().toMutableList()
        bad[2] = Point2D(Double.NaN, 0.0)
        EyeAspectRatio.calculateEar(bad)
    }

    @Test
    fun earRemainsConsistentAcrossPortraitAndLandscapeRotationsInRawCoordinateSpace() {
        // MediaPipe FaceLandmarker outputs normalized coordinates projected back into the
        // raw input image dimensions (640x480), even when rotationDegrees is 90 or 270.
        // Place an eye of pixel width 60px and height 18px (EAR = 0.30) in raw 640x480 space.
        fun buildNormalizedLandmarks(rawW: Int, rawH: Int): List<Point2D> {
            val list = MutableList(478) { Point2D(0.0, 0.0) }
            val cx = rawW / 2.0
            val cy = rawH / 2.0
            val eyePixels = makeEye(horizontalWidth = 60.0, verticalOpening = 18.0)

            fun assign(indices: IntArray, xOffset: Double) {
                indices.forEachIndexed { i, lmIdx ->
                    list[lmIdx] = Point2D(
                        (cx + xOffset + eyePixels[i].x) / rawW,
                        (cy + eyePixels[i].y) / rawH,
                    )
                }
            }
            assign(EyeAspectRatio.LEFT_EYE_INDICES, -80.0)
            assign(EyeAspectRatio.RIGHT_EYE_INDICES, 80.0)
            return list
        }

        val normalizedLandmarks = buildNormalizedLandmarks(640, 480)
        for (rotation in listOf(0, 90, 180, 270, -90)) {
            val extracted = EyeAspectRatio.extractEyeLandmarks(
                normalizedLandmarks = normalizedLandmarks,
                rawFrameWidth = 640,
                rawFrameHeight = 480,
                rotationDegrees = rotation,
            )!!
            val ears = EyeAspectRatio.calculateEyeEars(extracted)
            assertEquals("Open EAR mismatch for rotation=$rotation", 0.30, ears.averageEar, 1e-6)
        }
        assertTrue(EyeAspectRatio.extractEyeLandmarks(emptyList(), 640, 480, 0) == null)
        assertNull(EyeAspectRatio.extractEyeLandmarks(List(100) { Point2D(0.5, 0.5) }, 640, 480, 90))
    }

    @Test(expected = IllegalArgumentException::class)
    fun extractEyeLandmarksRejectsNon90DegreeRotation() {
        EyeAspectRatio.extractEyeLandmarks(List(478) { Point2D(0.5, 0.5) }, 640, 480, 45)
    }

    @Test(expected = IllegalArgumentException::class)
    fun extractEyeLandmarksRejectsNonPositiveDimensions() {
        EyeAspectRatio.extractEyeLandmarks(List(478) { Point2D(0.5, 0.5) }, 0, 480, 0)
    }
}
