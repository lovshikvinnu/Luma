package com.lovshikvinnu.luma.platform.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.lovshikvinnu.luma.platform.diagnostics.LumaDiagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Event-driven Battery Saver observer using PowerManager and ACTION_POWER_SAVE_MODE_CHANGED.
 * Avoids polling loops and wake locks.
 */
class PowerStateController(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val _isBatterySaverActive = MutableStateFlow(powerManager.isPowerSaveMode)
    val isBatterySaverActive: StateFlow<Boolean> = _isBatterySaverActive.asStateFlow()

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                val active = powerManager.isPowerSaveMode
                _isBatterySaverActive.value = active
                LumaDiagnostics.i("LumaPower", "Broadcast ACTION_POWER_SAVE_MODE_CHANGED -> active=$active")
            }
        }
    }

    fun start() {
        if (registered) return
        _isBatterySaverActive.value = powerManager.isPowerSaveMode
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registered = true
    }

    fun stop() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }
}
