package com.lovshikvinnu.luma.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lumaDataStore: DataStore<Preferences> by preferencesDataStore(name = "luma_settings")

interface SettingsRepository {
    val settings: Flow<LumaSettings>
    suspend fun setMonitoringMode(mode: MonitoringMode)
    suspend fun setBatterySaverPolicy(policy: BatterySaverPolicy)
    suspend fun setUserExplicitlyStopped(stopped: Boolean)
    suspend fun setScreenBreakAccumulatedS(seconds: Double)
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.lumaDataStore)

    override val settings: Flow<LumaSettings> = dataStore.data.map { prefs ->
        val rawAccumulated = prefs[KEY_SCREEN_BREAK_ACCUMULATED_S] ?: 0.0
        LumaSettings(
            monitoringMode = parseMonitoringMode(prefs[KEY_MONITORING_MODE]),
            batterySaverPolicy = parseBatterySaverPolicy(prefs[KEY_BATTERY_SAVER_POLICY]),
            userExplicitlyStopped = prefs[KEY_USER_EXPLICITLY_STOPPED] ?: false,
            screenBreakAccumulatedS = if (rawAccumulated.isFinite() && rawAccumulated >= 0.0) {
                rawAccumulated
            } else {
                0.0
            },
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
            prefs[KEY_SCREEN_BREAK_ACCUMULATED_S] = safeSeconds
        }
    }

    companion object {
        private val KEY_MONITORING_MODE = stringPreferencesKey("monitoring_mode")
        private val KEY_BATTERY_SAVER_POLICY = stringPreferencesKey("battery_saver_policy")
        private val KEY_USER_EXPLICITLY_STOPPED = booleanPreferencesKey("user_explicitly_stopped")
        private val KEY_SCREEN_BREAK_ACCUMULATED_S = doublePreferencesKey("screen_break_accumulated_s")

        internal fun parseMonitoringMode(raw: String?): MonitoringMode =
            MonitoringMode.entries.firstOrNull { it.name == raw } ?: MonitoringMode.MANUAL

        internal fun parseBatterySaverPolicy(raw: String?): BatterySaverPolicy =
            BatterySaverPolicy.entries.firstOrNull { it.name == raw }
                ?: BatterySaverPolicy.STOP_DURING_BATTERY_SAVER
    }
}
