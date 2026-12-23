package com.lovshikvinnu.luma.platform.diagnostics

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log

/**
 * Lightweight debug-only lifecycle logger. Disabled in release builds and uninitialized JVM tests.
 * Never logs frames, images, biometric values, or PII.
 */
object LumaDiagnostics {

    @Volatile
    private var enabled: Boolean = false

    fun init(context: Context) {
        enabled = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    fun d(tag: String, message: String) {
        if (!enabled) return
        Log.d(tag, message)
    }

    fun i(tag: String, message: String) {
        if (!enabled) return
        Log.i(tag, message)
    }

    fun w(tag: String, message: String) {
        if (!enabled) return
        Log.w(tag, message)
    }
}
