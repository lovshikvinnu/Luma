package com.lovshikvinnu.luma.platform.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lovshikvinnu.luma.MainActivity
import com.lovshikvinnu.luma.R
import com.lovshikvinnu.luma.domain.reminder.ReminderEvent
import com.lovshikvinnu.luma.domain.reminder.ReminderNotifier
import com.lovshikvinnu.luma.domain.reminder.ScreenBreakEvent
import com.lovshikvinnu.luma.platform.service.MonitoringForegroundService

interface ResumeFallbackNotifier {
    fun showTapToResume()
    fun cancelTapToResume()
}

class LumaNotificationHelper(context: Context) : ResumeFallbackNotifier, ReminderNotifier {

    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val statusChannel = NotificationChannel(
            CHANNEL_MONITORING_STATUS,
            "Monitoring status",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Ongoing status while Luma monitors blinking locally."
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_MONITORING_ALERTS,
            "Monitoring alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Prompts when Luma needs to be reopened to resume monitoring."
            setSound(null, null)
            enableVibration(false)
        }

        val blinkChannel = NotificationChannel(
            CHANNEL_BLINK_REMINDERS,
            "Blink reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Gentle reminders when no blink has been detected."
            setSound(null, null)
            enableVibration(false)
        }

        val breakChannel = NotificationChannel(
            CHANNEL_SCREEN_BREAK_REMINDERS,
            "Screen-break reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "20-minute active screen-time break reminders."
            setSound(null, null)
            enableVibration(false)
        }

        notificationManager.createNotificationChannels(
            listOf(statusChannel, alertsChannel, blinkChannel, breakChannel),
        )
    }

    fun buildOngoingMonitoringNotification(): Notification {
        ensureChannels()

        val openAppIntent = createOpenAppPendingIntent(REQUEST_OPEN_APP)

        val stopIntent = PendingIntent.getService(
            appContext,
            REQUEST_STOP_MONITORING,
            Intent(appContext, MonitoringForegroundService::class.java).apply {
                action = MonitoringForegroundService.ACTION_STOP_MONITORING
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(appContext, CHANNEL_MONITORING_STATUS)
            .setSmallIcon(R.drawable.ic_notification_eye)
            .setContentTitle("Luma monitoring active")
            .setContentText("Detecting blinks locally with the front camera.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Monitoring", stopIntent)
            .build()
    }

    override fun showTapToResume() {
        if (!canPostNotifications()) return
        ensureChannels()

        val openAppIntent = createOpenAppPendingIntent(REQUEST_TAP_TO_RESUME)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_MONITORING_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_eye)
            .setContentTitle("Luma monitoring paused")
            .setContentText("Open Luma to resume blink monitoring.")
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .build()

        notifySafely(NOTIFICATION_ID_RESUME_FALLBACK, notification)
    }

    override fun cancelTapToResume() {
        notificationManager.cancel(NOTIFICATION_ID_RESUME_FALLBACK)
    }

    override fun showBlinkReminder(event: ReminderEvent): Boolean {
        if (!canPostNotifications()) return false
        ensureChannels()

        val dismissIntent = createDismissPendingIntent(
            requestCode = REQUEST_DISMISS_BLINK,
            action = NotificationActionReceiver.ACTION_DISMISS_BLINK_REMINDER,
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_BLINK_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification_eye)
            .setContentTitle("Time to blink")
            .setContentText(event.message)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(createOpenAppPendingIntent(REQUEST_OPEN_FROM_BLINK))
            .setDeleteIntent(dismissIntent)
            .addAction(0, "Dismiss", dismissIntent)
            .build()

        return notifySafely(NOTIFICATION_ID_BLINK_REMINDER, notification)
    }

    override fun cancelBlinkReminder() {
        notificationManager.cancel(NOTIFICATION_ID_BLINK_REMINDER)
    }

    override fun showScreenBreakReminder(event: ScreenBreakEvent): Boolean {
        if (!canPostNotifications()) return false
        ensureChannels()

        val dismissIntent = createDismissPendingIntent(
            requestCode = REQUEST_DISMISS_SCREEN_BREAK,
            action = NotificationActionReceiver.ACTION_DISMISS_SCREEN_BREAK_REMINDER,
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_SCREEN_BREAK_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification_eye)
            .setContentTitle(event.title)
            .setContentText(event.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(event.message))
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(createOpenAppPendingIntent(REQUEST_OPEN_FROM_BREAK))
            .setDeleteIntent(dismissIntent)
            .addAction(0, "Dismiss", dismissIntent)
            .build()

        return notifySafely(NOTIFICATION_ID_SCREEN_BREAK_REMINDER, notification)
    }

    override fun cancelScreenBreakReminder() {
        notificationManager.cancel(NOTIFICATION_ID_SCREEN_BREAK_REMINDER)
    }

    override fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    private fun createOpenAppPendingIntent(requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            appContext,
            requestCode,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun createDismissPendingIntent(requestCode: Int, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            requestCode,
            Intent(appContext, NotificationActionReceiver::class.java).apply {
                this.action = action
                setPackage(appContext.packageName)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notifySafely(id: Int, notification: Notification): Boolean =
        try {
            notificationManager.notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        }

    companion object {
        const val CHANNEL_MONITORING_STATUS = "luma_monitoring_status"
        const val CHANNEL_MONITORING_ALERTS = "luma_monitoring_alerts"
        const val CHANNEL_BLINK_REMINDERS = "luma_blink_reminders"
        const val CHANNEL_SCREEN_BREAK_REMINDERS = "luma_screen_break_reminders"

        const val NOTIFICATION_ID_ONGOING = 1001
        const val NOTIFICATION_ID_BLINK_REMINDER = 1002
        const val NOTIFICATION_ID_SCREEN_BREAK_REMINDER = 1003
        const val NOTIFICATION_ID_RESUME_FALLBACK = 1004

        private const val REQUEST_OPEN_APP = 101
        private const val REQUEST_STOP_MONITORING = 102
        private const val REQUEST_TAP_TO_RESUME = 103
        private const val REQUEST_OPEN_FROM_BLINK = 104
        private const val REQUEST_OPEN_FROM_BREAK = 105
        private const val REQUEST_DISMISS_BLINK = 106
        private const val REQUEST_DISMISS_SCREEN_BREAK = 107
    }
}
