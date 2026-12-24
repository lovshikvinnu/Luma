package com.lovshikvinnu.luma.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.ReminderSettingsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lumaDataStore: DataStore<Preferences> by preferencesDataStore(name = "luma_settings")

interface SettingsRepository {
    val settings: Flow<LumaSettings>
    suspend fun setMonitoringMode(mode: MonitoringMode)
    suspend fun setBatterySaverPolicy(policy: BatterySaverPolicy)
    suspend fun setUserExplicitlyStopped(stopped: Boolean)
    suspend fun setScreenBreakAccumulatedS(seconds: Double)
    suspend fun setBlinkThresholdSeconds(seconds: Int)
    suspend fun setBlinkCooldownSeconds(seconds: Int)
    suspend fun setScreenBreakEnabled(enabled: Boolean)
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.lumaDataStore)

    override val settings: Flow<LumaSettings> = dataStore.data.map { prefs ->
        val rawAccumulated = prefs[KEY_SCREEN_BREAK_ACCUMULATED_S] ?: 0.0
        val screenBreakEnabled = prefs[KEY_SCREEN_BREAK_ENABLED]
            ?: ReminderSettingsConfig.DEFAULT_SCREEN_BREAK_ENABLED
        LumaSettings(
            monitoringMode = parseMonitoringMode(prefs[KEY_MONITORING_MODE]),
            batterySaverPolicy = parseBatterySaverPolicy(prefs[KEY_BATTERY_SAVER_POLICY]),
            userExplicitlyStopped = prefs[KEY_USER_EXPLICITLY_STOPPED] ?: false,
            screenBreakAccumulatedS = if (screenBreakEnabled && rawAccumulated.isFinite() && rawAccumulated >= 0.0) {
                rawAccumulated
            } else {
                0.0
            },
            blinkThresholdSeconds = parseBlinkThresholdSeconds(prefs[KEY_BLINK_THRESHOLD_S]),
            blinkCooldownSeconds = parseBlinkCooldownSeconds(prefs[KEY_BLINK_COOLDOWN_S]),
            screenBreakEnabled = screenBreakEnabled,
        )
    }

    override suspend fun setMonitoringMode(mode: MonitoringMode) {
        dataStore.edit { prefs ->
            prefs[KEY_MONITORING_MODE] = mode.name
        }
    }

    override suspend fun setBatterySaverPolicy(policy: BatterySaverPolicy) {
        dataStore.edit { prefs ->
            prefs[KEY_BATTERY_SAVER_POLICY] = policy.name
        }
    }

    override suspend fun setUserExplicitlyStopped(stopped: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_USER_EXPLICITLY_STOPPED] = stopped
        }
    }

    override suspend fun setScreenBreakAccumulatedS(seconds: Double) {
        val safeSeconds = if (seconds.isFinite() && seconds >= 0.0) seconds else 0.0
        dataStore.edit { prefs ->
            val enabled = prefs[KEY_SCREEN_BREAK_ENABLED]
                ?: ReminderSettingsConfig.DEFAULT_SCREEN_BREAK_ENABLED
            prefs[KEY_SCREEN_BREAK_ACCUMULATED_S] = if (enabled) safeSeconds else 0.0
        }
    }

    override suspend fun setBlinkThresholdSeconds(seconds: Int) {
        require(ReminderSettingsConfig.isValidBlinkThreshold(seconds)) {
            "blinkThresholdSeconds must be between ${ReminderSettingsConfig.MIN_BLINK_THRESHOLD_S} " +
                "and ${ReminderSettingsConfig.MAX_BLINK_THRESHOLD_S}, got $seconds"
        }
        dataStore.edit { prefs ->
            prefs[KEY_BLINK_THRESHOLD_S] = seconds
        }
    }

    override suspend fun setBlinkCooldownSeconds(seconds: Int) {
        require(ReminderSettingsConfig.isValidBlinkCooldown(seconds)) {
            "blinkCooldownSeconds must be between ${ReminderSettingsConfig.MIN_BLINK_COOLDOWN_S} " +
                "and ${ReminderSettingsConfig.MAX_BLINK_COOLDOWN_S}, got $seconds"
        }
        dataStore.edit { prefs ->
            prefs[KEY_BLINK_COOLDOWN_S] = seconds
        }
    }

    override suspend fun setScreenBreakEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            val previouslyEnabled = prefs[KEY_SCREEN_BREAK_ENABLED]
                ?: ReminderSettingsConfig.DEFAULT_SCREEN_BREAK_ENABLED
            prefs[KEY_SCREEN_BREAK_ENABLED] = enabled
            if (!enabled || !previouslyEnabled) {
                prefs[KEY_SCREEN_BREAK_ACCUMULATED_S] = 0.0
            }
        }
    }

    companion object {
        private val KEY_MONITORING_MODE = stringPreferencesKey("monitoring_mode")
        private val KEY_BATTERY_SAVER_POLICY = stringPreferencesKey("battery_saver_policy")
        private val KEY_USER_EXPLICITLY_STOPPED = booleanPreferencesKey("user_explicitly_stopped")
        private val KEY_SCREEN_BREAK_ACCUMULATED_S = doublePreferencesKey("screen_break_accumulated_s")
        private val KEY_BLINK_THRESHOLD_S = intPreferencesKey("blink_threshold_seconds")
        private val KEY_BLINK_COOLDOWN_S = intPreferencesKey("blink_cooldown_seconds")
        private val KEY_SCREEN_BREAK_ENABLED = booleanPreferencesKey("screen_break_enabled")

        internal fun parseMonitoringMode(raw: String?): MonitoringMode =
            MonitoringMode.entries.firstOrNull { it.name == raw } ?: MonitoringMode.MANUAL

        internal fun parseBatterySaverPolicy(raw: String?): BatterySaverPolicy =
            BatterySaverPolicy.entries.firstOrNull { it.name == raw }
                ?: BatterySaverPolicy.STOP_DURING_BATTERY_SAVER

        internal fun parseBlinkThresholdSeconds(raw: Int?): Int =
            raw?.let(ReminderSettingsConfig::clampBlinkThreshold)
                ?: ReminderSettingsConfig.DEFAULT_BLINK_THRESHOLD_S

        internal fun parseBlinkCooldownSeconds(raw: Int?): Int =
            raw?.let(ReminderSettingsConfig::clampBlinkCooldown)
                ?: ReminderSettingsConfig.DEFAULT_BLINK_COOLDOWN_S
    }
}
