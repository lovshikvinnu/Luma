package com.lovshikvinnu.luma.platform.notifications

import android.app.Notification
import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderChannelMigrationTest {

    private fun untouchedLegacy(
        id: String = LumaNotificationHelper.LEGACY_CHANNEL_BLINK_REMINDERS,
        name: String = "Blink reminders",
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
    ) = LegacyChannelSnapshot(
        id = id,
        name = name,
        description = "Gentle reminders when no blink has been detected.",
        importance = importance,
        userSetImportance = false,
        userSetSound = false,
        hasCustomSound = false,
        vibrationEnabled = false,
        hasVibrationPattern = false,
        showLights = false,
        lightColor = 0,
        bypassDnd = false,
        lockscreenVisibility = CHANNEL_VISIBILITY_NO_OVERRIDE,
        showBadge = true,
    )

    @Test
    fun freshInstallUsesHighImportanceSilentDefaultsWithoutLegacyLabel() {
        val plan = ReminderChannelMigrationPolicy.plan(
            baseName = "Blink reminders",
            legacy = null,
        )

        assertEquals(NotificationManager.IMPORTANCE_HIGH, plan.targetImportance)
        assertFalse(plan.preserveLegacyAudioAndAttributes)
        assertFalse(plan.enableVibration)
        assertFalse(plan.copyVibrationPattern)
        assertFalse(plan.enableLights)
        assertEquals(0, plan.lightColor)
        assertFalse(plan.bypassDnd)
        assertNull(plan.lockscreenVisibility)
        assertTrue(plan.showBadge)
        assertNull(plan.updatedLegacyName)
    }

    @Test
    fun unmodifiedLegacyDefaultUpgradesToHighAndRelabelsLegacy() {
        val plan = ReminderChannelMigrationPolicy.plan(
            baseName = "Blink reminders",
            legacy = untouchedLegacy(),
        )

        assertEquals(NotificationManager.IMPORTANCE_HIGH, plan.targetImportance)
        assertFalse(plan.preserveLegacyAudioAndAttributes)
        assertFalse(plan.enableVibration)
        assertEquals("Blink reminders (legacy)", plan.updatedLegacyName)
    }

    @Test
    fun disabledLegacyChannelPreservesImportanceNone() {
        val plan = ReminderChannelMigrationPolicy.plan(
            baseName = "Blink reminders",
            legacy = untouchedLegacy(importance = NotificationManager.IMPORTANCE_NONE),
        )

        assertEquals(NotificationManager.IMPORTANCE_NONE, plan.targetImportance)
        assertEquals("Blink reminders (legacy)", plan.updatedLegacyName)
    }

    @Test
    fun userLockedLowAndMinAndDefaultImportanceBelowHighArePreserved() {
        val lowPlan = ReminderChannelMigrationPolicy.plan(
            baseName = "Blink reminders",
            legacy = untouchedLegacy(importance = NotificationManager.IMPORTANCE_LOW).copy(
                userSetImportance = true,
            ),
        )
        assertEquals(NotificationManager.IMPORTANCE_LOW, lowPlan.targetImportance)

        val minPlan = ReminderChannelMigrationPolicy.plan(
            baseName = "Screen-break reminders",
            legacy = untouchedLegacy(
                id = LumaNotificationHelper.LEGACY_CHANNEL_SCREEN_BREAK_REMINDERS,
                name = "Screen-break reminders",
                importance = NotificationManager.IMPORTANCE_MIN,
            ),
        )
        assertEquals(NotificationManager.IMPORTANCE_MIN, minPlan.targetImportance)

        val lockedDefaultPlan = ReminderChannelMigrationPolicy.plan(
            baseName = "Blink reminders",
            legacy = untouchedLegacy(importance = NotificationManager.IMPORTANCE_DEFAULT).copy(
                userSetImportance = true,
            ),
        )
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, lockedDefaultPlan.targetImportance)
    }

    @Test
    fun userLockedSoundVibrationLightsDndLockscreenAndBadgeArePreserved() {
        val customLegacy = untouchedLegacy().copy(
            userSetSound = true,
            hasCustomSound = true,
            vibrationEnabled = true,
            hasVibrationPattern = true,
            showLights = true,
            lightColor = 0xFF00FF00.toInt(),
            bypassDnd = true,
            lockscreenVisibility = Notification.VISIBILITY_SECRET,
            showBadge = false,
        )

        val plan = ReminderChannelMigrationPolicy.plan(
            baseName = "Screen-break reminders",
            legacy = customLegacy,
        )

        assertEquals(NotificationManager.IMPORTANCE_HIGH, plan.targetImportance)
        assertTrue(plan.preserveLegacyAudioAndAttributes)
        assertTrue(plan.enableVibration)
        assertTrue(plan.copyVibrationPattern)
        assertTrue(plan.enableLights)
        assertEquals(0xFF00FF00.toInt(), plan.lightColor)
        assertTrue(plan.bypassDnd)
        assertEquals(Notification.VISIBILITY_SECRET, plan.lockscreenVisibility)
        assertFalse(plan.showBadge)
    }

    @Test
    fun alreadyRelabeledLegacyChannelDoesNotRelabelAgain() {
        val plan = ReminderChannelMigrationPolicy.plan(
            baseName = "Blink reminders",
            legacy = untouchedLegacy(name = "Blink reminders (legacy)"),
        )

        assertNull(plan.updatedLegacyName)
    }
}
