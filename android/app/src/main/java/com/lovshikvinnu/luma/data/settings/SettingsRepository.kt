package com.lovshikvinnu.luma.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.lumaDataStore)

    override val settings: Flow<LumaSettings> = dataStore.data.map { prefs ->
        LumaSettings(
            monitoringMode = parseMonitoringMode(prefs[KEY_MONITORING_MODE]),
            batterySaverPolicy = parseBatterySaverPolicy(prefs[KEY_BATTERY_SAVER_POLICY]),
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

    companion object {
        private val KEY_MONITORING_MODE = stringPreferencesKey("monitoring_mode")
        private val KEY_BATTERY_SAVER_POLICY = stringPreferencesKey("battery_saver_policy")

        internal fun parseMonitoringMode(raw: String?): MonitoringMode =
            MonitoringMode.entries.firstOrNull { it.name == raw } ?: MonitoringMode.MANUAL

        internal fun parseBatterySaverPolicy(raw: String?): BatterySaverPolicy =
            BatterySaverPolicy.entries.firstOrNull { it.name == raw }
                ?: BatterySaverPolicy.STOP_DURING_BATTERY_SAVER
    }
}
