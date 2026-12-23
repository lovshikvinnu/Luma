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
import com.lovshikvinnu.luma.platform.service.MonitoringForegroundService

interface ResumeFallbackNotifier {
    fun showTapToResume()
    fun cancelTapToResume()
}

class LumaNotificationHelper(context: Context) : ResumeFallbackNotifier {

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

        notificationManager.createNotificationChannel(statusChannel)
        notificationManager.createNotificationChannel(alertsChannel)
    }

    fun buildOngoingMonitoringNotification(): Notification {
        ensureChannels()

        val openAppIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_OPEN_APP,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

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

        val openAppIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_TAP_TO_RESUME,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_MONITORING_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_eye)
            .setContentTitle("Luma monitoring paused")
            .setContentText("Open Luma to resume blink monitoring.")
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .build()

        try {
            notificationManager.notify(NOTIFICATION_ID_RESUME_FALLBACK, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently; degrade safely.
        }
    }

    override fun cancelTapToResume() {
        notificationManager.cancel(NOTIFICATION_ID_RESUME_FALLBACK)
    }

    private fun canPostNotifications(): Boolean {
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

    companion object {
        const val CHANNEL_MONITORING_STATUS = "luma_monitoring_status"
        const val CHANNEL_MONITORING_ALERTS = "luma_monitoring_alerts"

        const val NOTIFICATION_ID_ONGOING = 1001
        const val NOTIFICATION_ID_RESUME_FALLBACK = 1004

        private const val REQUEST_OPEN_APP = 101
        private const val REQUEST_STOP_MONITORING = 102
        private const val REQUEST_TAP_TO_RESUME = 103
    }
}
