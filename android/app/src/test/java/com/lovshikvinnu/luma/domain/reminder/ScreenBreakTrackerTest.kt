package com.lovshikvinnu.luma.domain.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenBreakTrackerTest {

    @Test
    fun triggersAt20MinutesAndRepeatsOnSubsequentIntervals() {
        val tracker = ScreenBreakTracker(enabled = true)
        assertEquals(1200.0, tracker.intervalSeconds, 1e-9)

        tracker.start(timestampS = 0.0)
        assertNull(tracker.tick(timestampS = 600.0))
        assertNull(tracker.tick(timestampS = 1199.9))
        assertEquals(1199.9, tracker.accumulatedActiveS, 1e-9)

        val ev1 = tracker.tick(timestampS = 1200.0)
        assertNotNull(ev1)
        assertEquals(ScreenBreakTracker.SCREEN_BREAK_TITLE, ev1!!.title)
        assertEquals(ScreenBreakTracker.SCREEN_BREAK_MESSAGE, ev1.message)
        assertEquals(1200.0, ev1.accumulatedActiveS, 1e-9)
        assertEquals(0.0, tracker.accumulatedActiveS, 1e-9)

        assertNull(tracker.tick(timestampS = 2399.0))
        val ev2 = tracker.tick(timestampS = 2400.0)
        assertNotNull(ev2)
        assertEquals(1200.0, ev2!!.accumulatedActiveS, 1e-9)
    }

    @Test
    fun pausesOnStopAndRestoresAccumulatedTimeAcrossRecreation() {
        val tracker1 = ScreenBreakTracker(enabled = true, intervalSeconds = 1200.0)
        tracker1.start(timestampS = 0.0)
        assertNull(tracker1.tick(timestampS = 700.0))
        tracker1.pause(timestampS = 750.0)
        assertFalse(tracker1.isRunning)
        assertEquals(750.0, tracker1.accumulatedActiveS, 1e-9)

        // Recreate tracker (simulating service destruction / process recreation).
        val tracker2 = ScreenBreakTracker(enabled = true, intervalSeconds = 1200.0)
        tracker2.restoreAccumulated(tracker1.accumulatedActiveS)
        assertEquals(750.0, tracker2.accumulatedActiveS, 1e-9)
        assertEquals(450.0, tracker2.remainingSeconds(timestampS = 5000.0), 1e-9)

        tracker2.start(timestampS = 5000.0)
        assertTrue(tracker2.isRunning)
        assertNull(tracker2.tick(timestampS = 5449.0))
        val ev = tracker2.tick(timestampS = 5450.0)
        assertNotNull(ev)
        assertEquals(1200.0, ev!!.accumulatedActiveS, 1e-9)
    }

    @Test
    fun disabledTrackerDoesNotAccumulateOrTrigger() {
        val tracker = ScreenBreakTracker(enabled = false)
        tracker.start(timestampS = 0.0)
        assertNull(tracker.tick(timestampS = 1500.0))
        assertEquals(0.0, tracker.accumulatedActiveS, 1e-9)
    }
}
