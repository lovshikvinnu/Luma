package com.lovshikvinnu.luma.platform.screen

import android.app.KeyguardManager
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
 * Event-driven screen and lock-state observer.
 *
 * Treats the screen as active for monitoring only when interactive AND unlocked so camera
 * access is never attempted while the screen is off or locked.
 */
class ScreenStateController(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    private val _isScreenActiveAndUnlocked = MutableStateFlow(readCurrentState())
    val isScreenActiveAndUnlocked: StateFlow<Boolean> = _isScreenActiveAndUnlocked.asStateFlow()

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    _isScreenActiveAndUnlocked.value = false
                    LumaDiagnostics.i("LumaScreen", "Broadcast ACTION_SCREEN_OFF -> active=false")
                }

                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT,
                -> {
                    val active = readCurrentState()
                    _isScreenActiveAndUnlocked.value = active
                    LumaDiagnostics.i(
                        "LumaScreen",
                        "Broadcast ${intent.action} -> active=$active",
                    )
                }
            }
        }
    }

    fun start() {
        if (registered) return
        _isScreenActiveAndUnlocked.value = readCurrentState()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // SystemUI dispatches ACTION_USER_PRESENT from UID 10039, so Android 13+ requires
        // RECEIVER_EXPORTED even though the filter is restricted to system-originated screen actions.
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        registered = true
        LumaDiagnostics.d("LumaScreen", "Receiver registered active=${_isScreenActiveAndUnlocked.value}")
    }

    fun stop() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }

    private fun readCurrentState(): Boolean =
        powerManager.isInteractive && !keyguardManager.isKeyguardLocked
}
