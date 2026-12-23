package com.lovshikvinnu.luma.domain.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlinkStateTrackerTest {

    @Test
    fun tracksBlinksAndResetsElapsedTimer() {
        val tracker = BlinkStateTracker()

        assertEquals(0.0, tracker.update(0.0, faceDetected = true), 1e-9)
        assertEquals(3.5, tracker.update(3.5, faceDetected = true), 1e-9)

        val blink = BlinkEvent(timestampS = 4.0, durationS = 0.14, minEar = 0.11)
        val elapsed = tracker.update(4.0, faceDetected = true, blinkEvent = blink)

        assertEquals(0.0, elapsed, 1e-9)
        assertEquals(1, tracker.totalBlinks)
        assertEquals(4.0, tracker.lastBlinkTimestampS)
        assertEquals(2.2, tracker.update(6.2, faceDetected = true), 1e-9)
    }

    @Test
    fun pausesElapsedTimerWhenFaceIsLost() {
        val tracker = BlinkStateTracker()

        tracker.update(0.0, faceDetected = true)
        assertEquals(5.0, tracker.update(5.0, faceDetected = true), 1e-9)

        assertEquals(6.0, tracker.update(6.0, faceDetected = false), 1e-9)
        assertFalse(tracker.trackingActive)

        assertEquals(6.0, tracker.update(16.0, faceDetected = false), 1e-9)
        assertEquals(6.0, tracker.update(26.0, faceDetected = false), 1e-9)

        assertEquals(6.0, tracker.update(26.0, faceDetected = true), 1e-9)
        assertTrue(tracker.trackingActive)
        assertEquals(8.5, tracker.update(28.5, faceDetected = true), 1e-9)
    }

    @Test
    fun doesNotCountTimeBeforeFirstFaceDetection() {
        val tracker = BlinkStateTracker()

        assertEquals(0.0, tracker.update(0.0, faceDetected = false), 1e-9)
        assertEquals(0.0, tracker.update(12.0, faceDetected = false), 1e-9)
        assertEquals(0.0, tracker.update(12.5, faceDetected = true), 1e-9)
        assertEquals(1.5, tracker.update(14.0, faceDetected = true), 1e-9)
    }

    @Test
    fun resetClearsAllSessionState() {
        val tracker = BlinkStateTracker()
        tracker.update(0.0, faceDetected = true)
        tracker.update(2.0, faceDetected = true, blinkEvent = BlinkEvent(2.0, 0.12, 0.13))
        tracker.update(5.0, faceDetected = true)

        tracker.reset()
        assertEquals(0, tracker.totalBlinks)
        assertNull(tracker.lastBlinkTimestampS)
        assertEquals(0.0, tracker.elapsedWithoutBlinkS, 1e-9)
        assertFalse(tracker.trackingActive)
    }

    @Test
    fun inferenceRateGateAdaptsBetweenActiveAndNoFaceRates() {
        val gate = InferenceRateGate(activeInferenceFps = 10.0, noFaceInferenceFps = 4.0)

        // First frame always allowed.
        assertTrue(gate.shouldRunInference(0.0))
        gate.recordInference(0.0, faceDetected = false)

        // No-face rate = 4 FPS (0.25s interval).
        assertFalse(gate.shouldRunInference(0.10))
        assertFalse(gate.shouldRunInference(0.20))
        assertTrue(gate.shouldRunInference(0.25))

        // Face detected -> switches to active rate 10 FPS (0.10s interval).
        gate.recordInference(0.25, faceDetected = true)
        assertFalse(gate.shouldRunInference(0.30))
        assertTrue(gate.shouldRunInference(0.35))
    }
}
