package com.lovshikvinnu.luma.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun defaultsAreManualStopBatterySaverAndNotExplicitlyStopped() = runBlocking {
        val file = tempFolder.newFile("defaults.preferences_pb")
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val repository = DataStoreSettingsRepository(dataStore)

            val settings = repository.settings.first()
            assertEquals(
                LumaSettings(
                    monitoringMode = MonitoringMode.MANUAL,
                    batterySaverPolicy = BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                    userExplicitlyStopped = false,
                    screenBreakAccumulatedS = 0.0,
                    blinkThresholdSeconds = 15,
                    blinkCooldownSeconds = 30,
                    screenBreakEnabled = true,
                ),
                settings,
            )
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun explicitStopAndStartPersistAcrossRecreatedDataStoreInstance() = runBlocking {
        val file = tempFolder.newFile("recreation.preferences_pb")

        // First process: Continuous mode enabled, user presses Stop.
        val job1 = Job()
        val scope1 = CoroutineScope(Dispatchers.IO + job1)
        try {
            val dataStore1 = PreferenceDataStoreFactory.create(scope = scope1, produceFile = { file })
            val repo1 = DataStoreSettingsRepository(dataStore1)
            repo1.setMonitoringMode(MonitoringMode.CONTINUOUS)
            repo1.setUserExplicitlyStopped(true)
            assertTrue(repo1.settings.first().userExplicitlyStopped)
        } finally {
            job1.cancelAndJoin()
        }

        // Simulated process recreation: new DataStore + repository pointing at same file.
        val job2 = Job()
        val scope2 = CoroutineScope(Dispatchers.IO + job2)
        try {
            val dataStore2 = PreferenceDataStoreFactory.create(scope = scope2, produceFile = { file })
            val repo2 = DataStoreSettingsRepository(dataStore2)
            val restored = repo2.settings.first()

            assertEquals(MonitoringMode.CONTINUOUS, restored.monitoringMode)
            assertTrue(restored.userExplicitlyStopped)

            // User presses Start again -> clears explicit Stop.
            repo2.setUserExplicitlyStopped(false)
            assertFalse(repo2.settings.first().userExplicitlyStopped)
        } finally {
            job2.cancelAndJoin()
        }

        // Third process: verify cleared state also persisted.
        val job3 = Job()
        val scope3 = CoroutineScope(Dispatchers.IO + job3)
        try {
            val dataStore3 = PreferenceDataStoreFactory.create(scope = scope3, produceFile = { file })
            val repo3 = DataStoreSettingsRepository(dataStore3)
            val restoredAfterStart = repo3.settings.first()

            assertEquals(MonitoringMode.CONTINUOUS, restoredAfterStart.monitoringMode)
            assertFalse(restoredAfterStart.userExplicitlyStopped)
        } finally {
            job3.cancelAndJoin()
        }
    }

    @Test
    fun screenBreakAccumulatedTimePersistsAcrossRecreatedDataStore() = runBlocking {
        val file = tempFolder.newFile("screen_break.preferences_pb")

        val job1 = Job()
        val scope1 = CoroutineScope(Dispatchers.IO + job1)
        try {
            val dataStore1 = PreferenceDataStoreFactory.create(scope = scope1, produceFile = { file })
            val repo1 = DataStoreSettingsRepository(dataStore1)
            repo1.setScreenBreakAccumulatedS(742.5)
            assertEquals(742.5, repo1.settings.first().screenBreakAccumulatedS, 1e-9)
        } finally {
            job1.cancelAndJoin()
        }

        val job2 = Job()
        val scope2 = CoroutineScope(Dispatchers.IO + job2)
        try {
            val dataStore2 = PreferenceDataStoreFactory.create(scope = scope2, produceFile = { file })
            val repo2 = DataStoreSettingsRepository(dataStore2)
            assertEquals(742.5, repo2.settings.first().screenBreakAccumulatedS, 1e-9)

            repo2.setScreenBreakAccumulatedS(0.0)
            assertEquals(0.0, repo2.settings.first().screenBreakAccumulatedS, 1e-9)
        } finally {
            job2.cancelAndJoin()
        }
    }

    @Test
    fun reminderSettingsPersistPresetsCustomValuesAndMigrateExistingInstalls() = runBlocking {
        val file = tempFolder.newFile("reminder_settings.preferences_pb")

        // Existing install: only legacy fields written; new reminder keys absent.
        val job1 = Job()
        val scope1 = CoroutineScope(Dispatchers.IO + job1)
        try {
            val dataStore1 = PreferenceDataStoreFactory.create(scope = scope1, produceFile = { file })
            val repo1 = DataStoreSettingsRepository(dataStore1)
            repo1.setMonitoringMode(MonitoringMode.CONTINUOUS)
            repo1.setScreenBreakAccumulatedS(300.0)

            val migrated = repo1.settings.first()
            assertEquals(MonitoringMode.CONTINUOUS, migrated.monitoringMode)
            assertEquals(300.0, migrated.screenBreakAccumulatedS, 1e-9)
            assertEquals(15, migrated.blinkThresholdSeconds)
            assertEquals(30, migrated.blinkCooldownSeconds)
            assertTrue(migrated.screenBreakEnabled)

            // Presets, custom values, boundaries, and disable screen-break.
            repo1.setBlinkThresholdSeconds(45)
            assertEquals(45, repo1.settings.first().blinkThresholdSeconds)
            repo1.setBlinkThresholdSeconds(5)
            assertEquals(5, repo1.settings.first().blinkThresholdSeconds)
            repo1.setBlinkThresholdSeconds(120)
            assertEquals(120, repo1.settings.first().blinkThresholdSeconds)

            repo1.setBlinkCooldownSeconds(10)
            assertEquals(10, repo1.settings.first().blinkCooldownSeconds)
            repo1.setBlinkCooldownSeconds(300)
            assertEquals(300, repo1.settings.first().blinkCooldownSeconds)

            repo1.setScreenBreakEnabled(false)
            assertFalse(repo1.settings.first().screenBreakEnabled)

            // Reject invalid out-of-range writes.
            var rejectedThreshold = false
            try {
                repo1.setBlinkThresholdSeconds(4)
            } catch (_: IllegalArgumentException) {
                rejectedThreshold = true
            }
            assertTrue(rejectedThreshold)

            var rejectedCooldown = false
            try {
                repo1.setBlinkCooldownSeconds(301)
            } catch (_: IllegalArgumentException) {
                rejectedCooldown = true
            }
            assertTrue(rejectedCooldown)
        } finally {
            job1.cancelAndJoin()
        }

        // Process recreation preserves custom reminder values.
        val job2 = Job()
        val scope2 = CoroutineScope(Dispatchers.IO + job2)
        try {
            val dataStore2 = PreferenceDataStoreFactory.create(scope = scope2, produceFile = { file })
            val repo2 = DataStoreSettingsRepository(dataStore2)
            val restored = repo2.settings.first()
            assertEquals(120, restored.blinkThresholdSeconds)
            assertEquals(300, restored.blinkCooldownSeconds)
            assertFalse(restored.screenBreakEnabled)
        } finally {
            job2.cancelAndJoin()
        }
    }
}
