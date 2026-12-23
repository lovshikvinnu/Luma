package com.lovshikvinnu.luma.domain.reminder

import com.lovshikvinnu.luma.domain.vision.BlinkEvent
import com.lovshikvinnu.luma.domain.vision.BlinkStateTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderEngineTest {

    @Test
    fun defaultThresholdAndCooldownMatchWindows() {
        val engine = ReminderEngine()
        assertEquals(15.0, engine.thresholdSeconds, 1e-9)
        assertEquals(30.0, engine.cooldownSeconds, 1e-9)
    }

    @Test
    fun reminderTriggersOnlyWhenThresholdReached() {
        val engine = ReminderEngine(ReminderConfig(thresholdSeconds = 15.0, cooldownSeconds = 30.0))

        assertNull(engine.evaluate(timestampS = 5.0, faceDetected = true, elapsedWithoutBlinkS = 5.0))
        assertNull(engine.evaluate(timestampS = 14.9, faceDetected = true, elapsedWithoutBlinkS = 14.9))

        val event = engine.evaluate(timestampS = 15.0, faceDetected = true, elapsedWithoutBlinkS = 15.0)
        assertNotNull(event)
        assertEquals(15.0, event!!.timestampS, 1e-9)
        assertEquals(15.0, event.elapsedWithoutBlinkS, 1e-9)
        assertTrue(event.message.lowercase().contains("blink"))
    }

    @Test
    fun respectsCooldownAndAvoidsRepeats() {
        val engine = ReminderEngine(ReminderConfig(thresholdSeconds = 15.0, cooldownSeconds = 30.0))

        assertNotNull(engine.evaluate(timestampS = 20.0, faceDetected = true, elapsedWithoutBlinkS = 15.0))
        assertNull(engine.evaluate(timestampS = 21.0, faceDetected = true, elapsedWithoutBlinkS = 16.0))
        assertNull(engine.evaluate(timestampS = 49.9, faceDetected = true, elapsedWithoutBlinkS = 44.9))

        assertNotNull(engine.evaluate(timestampS = 50.0, faceDetected = true, elapsedWithoutBlinkS = 45.0))
    }

    @Test
    fun thresholdAndCooldownAreIndependentWhenThresholdExceedsCooldown() {
        val engine = ReminderEngine(ReminderConfig(thresholdSeconds = 45.0, cooldownSeconds = 10.0))
        val tracker = BlinkStateTracker()

        tracker.update(0.0, faceDetected = true)
        var elapsed = tracker.update(45.0, faceDetected = true)
        assertNotNull(engine.evaluate(45.0, true, elapsed))

        elapsed = tracker.update(46.0, faceDetected = true, blinkEvent = BlinkEvent(46.0, 0.12, 0.11))
        assertEquals(0.0, elapsed, 1e-9)

        elapsed = tracker.update(60.0, faceDetected = true)
        assertNull(engine.evaluate(60.0, true, elapsed))

        elapsed = tracker.update(91.0, faceDetected = true)
        assertNotNull(engine.evaluate(91.0, true, elapsed))
    }

    @Test
    fun reminderSuppressedWhenFaceNotDetected() {
        val engine = ReminderEngine(ReminderConfig(thresholdSeconds = 15.0, cooldownSeconds = 30.0))
        assertNull(engine.evaluate(timestampS = 20.0, faceDetected = false, elapsedWithoutBlinkS = 20.0))
        assertNull(engine.lastReminderTimestampS)
    }

    @Test
    fun runtimeConfigUpdatePreservesCooldownHistoryAndResetClears() {
        val engine = ReminderEngine(ReminderConfig(thresholdSeconds = 15.0, cooldownSeconds = 30.0))
        assertNotNull(engine.evaluate(timestampS = 15.0, faceDetected = true, elapsedWithoutBlinkS = 15.0))

        engine.updateConfig(ReminderConfig(thresholdSeconds = 45.0, cooldownSeconds = 60.0))
        assertNull(engine.evaluate(timestampS = 45.0, faceDetected = true, elapsedWithoutBlinkS = 45.0))
        assertNotNull(engine.evaluate(timestampS = 75.0, faceDetected = true, elapsedWithoutBlinkS = 75.0))

        engine.reset()
        assertEquals(0.0, engine.remainingCooldownS(80.0), 1e-9)
    }
}
