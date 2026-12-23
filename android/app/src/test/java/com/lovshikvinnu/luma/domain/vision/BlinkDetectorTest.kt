package com.lovshikvinnu.luma.domain.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlinkDetectorTest {

    private fun feedSequence(
        detector: BlinkDetector,
        sequence: List<Pair<Double, Double?>>,
    ): List<BlinkEvent> = sequence.mapNotNull { (ts, ear) -> detector.update(ear, ts) }

    @Test
    fun detectsSingleValidBlink() {
        val detector = BlinkDetector(
            BlinkDetectionConfig(
                earThreshold = 0.21,
                earHysteresis = 0.02,
                minBlinkDurationS = 0.05,
                maxBlinkDurationS = 0.50,
                minConsecutiveClosedFrames = 2,
            ),
        )

        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.30,
                0.04 to 0.29,
                0.08 to 0.16,
                0.12 to 0.12,
                0.16 to 0.15,
                0.20 to 0.28,
                0.24 to 0.30,
            ),
        )

        assertEquals(1, events.size)
        assertEquals(0.12, events[0].durationS, 1e-6)
        assertEquals(0.12, events[0].minEar, 1e-6)
        assertEquals(EyeState.OPEN, detector.state)
    }

    @Test
    fun detectsMultipleBlinksInSequence() {
        val detector = BlinkDetector(BlinkDetectionConfig(minConsecutiveClosedFrames = 2))
        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.30,
                0.03 to 0.30,
                0.06 to 0.15,
                0.10 to 0.11,
                0.14 to 0.14,
                0.18 to 0.29,
                0.50 to 0.31,
                0.80 to 0.30,
                0.84 to 0.18,
                0.88 to 0.13,
                0.94 to 0.28,
            ),
        )
        assertEquals(2, events.size)
    }

    @Test
    fun rejectsSingleFrameNoiseGlitch() {
        val detector = BlinkDetector(BlinkDetectionConfig(minConsecutiveClosedFrames = 2))
        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.30,
                0.06 to 0.12,
                0.12 to 0.29,
            ),
        )
        assertTrue(events.isEmpty())
    }

    @Test
    fun rejectsBlinkShorterThanMinDuration() {
        val detector = BlinkDetector(
            BlinkDetectionConfig(minBlinkDurationS = 0.08, minConsecutiveClosedFrames = 2),
        )
        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.30,
                0.01 to 0.15,
                0.03 to 0.14,
                0.05 to 0.30,
            ),
        )
        assertTrue(events.isEmpty())
    }

    @Test
    fun rejectsProlongedClosureAboveMaxDuration() {
        val detector = BlinkDetector(
            BlinkDetectionConfig(maxBlinkDurationS = 0.45, minConsecutiveClosedFrames = 2),
        )
        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.30,
                0.10 to 0.14,
                0.30 to 0.12,
                0.50 to 0.13,
                0.70 to 0.30,
            ),
        )
        assertTrue(events.isEmpty())
    }

    @Test
    fun hysteresisPreventsBoundaryChatterFalseBlinks() {
        val detector = BlinkDetector(
            BlinkDetectionConfig(
                earThreshold = 0.21,
                earHysteresis = 0.03,
                minBlinkDurationS = 0.05,
                maxBlinkDurationS = 0.50,
                minConsecutiveClosedFrames = 2,
            ),
        )
        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.30,
                0.04 to 0.20,
                0.08 to 0.22,
                0.12 to 0.20,
                0.16 to 0.22,
                0.20 to 0.28,
            ),
        )
        assertEquals(1, events.size)
        assertEquals(0.16, events[0].durationS, 1e-6)
    }

    @Test
    fun faceLossDuringClosureDoesNotCreateFalseBlink() {
        val detector = BlinkDetector(BlinkDetectionConfig(minConsecutiveClosedFrames = 2))
        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.30,
                0.04 to 0.12,
                0.08 to 0.11,
                0.12 to null,
                0.50 to 0.30,
            ),
        )
        assertTrue(events.isEmpty())
    }

    @Test
    fun startingWithClosedEyesDoesNotEmitFalseBlink() {
        val detector = BlinkDetector(BlinkDetectionConfig(minConsecutiveClosedFrames = 2))
        val events = feedSequence(
            detector,
            listOf(
                0.00 to 0.12,
                0.04 to 0.11,
                0.08 to 0.12,
                0.12 to 0.30,
            ),
        )
        assertTrue(events.isEmpty())
        assertEquals(EyeState.OPEN, detector.state)
    }

    @Test
    fun nonFiniteEarResetsSafely() {
        val detector = BlinkDetector(BlinkDetectionConfig(minConsecutiveClosedFrames = 2))
        detector.update(0.30, 0.0)
        detector.update(0.12, 0.04)
        detector.update(0.12, 0.08)
        assertNull(detector.update(Double.NaN, 0.12))
        assertEquals(EyeState.UNKNOWN, detector.state)
        assertNull(detector.update(0.30, 0.16))
        assertEquals(EyeState.OPEN, detector.state)
    }
}
