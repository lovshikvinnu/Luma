package com.lovshikvinnu.luma.platform.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lovshikvinnu.luma.LumaApplication

/**
 * Handles user Dismiss actions and swipe dismissals on blink and screen-break reminders.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val app = context?.applicationContext as? LumaApplication ?: return
        when (intent?.action) {
            ACTION_DISMISS_BLINK_REMINDER -> app.reminderCoordinator.onBlinkReminderDismissed()
            ACTION_DISMISS_SCREEN_BREAK_REMINDER -> app.reminderCoordinator.onScreenBreakReminderDismissed()
        }
    }

    companion object {
        const val ACTION_DISMISS_BLINK_REMINDER =
            "com.lovshikvinnu.luma.action.DISMISS_BLINK_REMINDER"
        const val ACTION_DISMISS_SCREEN_BREAK_REMINDER =
            "com.lovshikvinnu.luma.action.DISMISS_SCREEN_BREAK_REMINDER"
    }
}
