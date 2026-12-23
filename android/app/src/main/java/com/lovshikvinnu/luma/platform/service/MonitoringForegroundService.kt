package com.lovshikvinnu.luma.platform.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lovshikvinnu.luma.LumaApplication
import com.lovshikvinnu.luma.domain.model.StopReason
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.platform.camera.CameraMonitorController
import com.lovshikvinnu.luma.platform.notifications.LumaNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Sole owner of CameraX, MediaPipe FaceLandmarker, BlinkFrameAnalyzer, and active reminder
 * session evaluation while monitoring is running.
 */
class MonitoringForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var cameraMonitorController: CameraMonitorController? = null
    private var screenBreakJob: Job? = null
    private lateinit var notificationHelper: LumaNotificationHelper
    private lateinit var app: LumaApplication
    private var terminatingWithError = false

    override fun onCreate() {
        super.onCreate()
        app = application as LumaApplication
        notificationHelper = app.notificationHelper
        cameraMonitorController = CameraMonitorController(this)

        serviceScope.launch {
            cameraMonitorController?.snapshot?.collect { snapshot ->
                if (terminatingWithError) return@collect

                app.visionStateStore.update(snapshot)
                val nowS = monotonicSeconds()
                app.reminderCoordinator.onVisionSnapshot(snapshot, nowS)

                if (snapshot.cameraStatus == CameraStatus.ACTIVE) {
                    ensureScreenBreakTimerRunning()
                } else {
                    cancelScreenBreakTimer()
                }

                if (snapshot.cameraStatus == CameraStatus.ERROR ||
                    snapshot.cameraStatus == CameraStatus.UNAVAILABLE
                ) {
                    terminatingWithError = true
                    app.monitoringController.onCameraError()
                    stopCameraAndSelf(preserveError = true)
                }
            }
        }

        serviceScope.launch {
            app.monitoringController.state.collect { state ->
                if (!terminatingWithError && !state.isMonitoring && state.inputs.serviceRunning) {
                    stopCameraAndSelf(preserveError = false)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_MONITORING -> {
                terminatingWithError = false
                cameraMonitorController?.stop()
                app.onUserStoppedFromNotification()
                stopCameraAndSelf(preserveError = false)
            }

            ACTION_START_MONITORING -> {
                if (!promoteToForeground()) {
                    app.monitoringController.onServiceStartBlocked()
                    stopCameraAndSelf(
                        preserveError = app.monitoringController.state.value.stopReason == StopReason.CAMERA_ERROR,
                    )
                    return START_NOT_STICKY
                }

                val currentState = app.monitoringController.state.value
                if (!currentState.isMonitoring) {
                    stopCameraAndSelf(
                        preserveError = currentState.stopReason == StopReason.CAMERA_ERROR,
                    )
                    return START_NOT_STICKY
                }

                terminatingWithError = false
                app.visionStateStore.resetToStopped()
                app.reminderCoordinator.startSession(
                    restoredAccumulatedS = app.currentScreenBreakAccumulatedS,
                    nowS = monotonicSeconds(),
                )
                app.monitoringController.onServiceRunningChanged(true)
                cameraMonitorController?.start()
            }

            else -> {
                stopCameraAndSelf(
                    preserveError = app.monitoringController.state.value.stopReason == StopReason.CAMERA_ERROR,
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cancelScreenBreakTimer()
        serviceScope.cancel()
        cameraMonitorController?.stop()
        cameraMonitorController = null
        app.reminderCoordinator.stopSession(monotonicSeconds())
        app.monitoringController.onServiceRunningChanged(false)
        app.visionStateStore.resetPreservingError()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureScreenBreakTimerRunning() {
        if (screenBreakJob?.isActive == true) return
        screenBreakJob = serviceScope.launch {
            while (isActive) {
                val delayMs = app.reminderCoordinator.remainingScreenBreakDelayMs(monotonicSeconds())
                    ?: break
                delay(delayMs)
                app.reminderCoordinator.evaluateScreenBreak(monotonicSeconds())
            }
        }
    }

    private fun cancelScreenBreakTimer() {
        screenBreakJob?.cancel()
        screenBreakJob = null
    }

    private fun promoteToForeground(): Boolean {
        val notification = notificationHelper.buildOngoingMonitoringNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        } else {
            0
        }
        return try {
            ServiceCompat.startForeground(
                this,
                LumaNotificationHelper.NOTIFICATION_ID_ONGOING,
                notification,
                fgsType,
            )
            true
        } catch (_: SecurityException) {
            false
        } catch (e: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                false
            } else {
                throw e
            }
        }
    }

    private fun stopCameraAndSelf(preserveError: Boolean) {
        cancelScreenBreakTimer()
        cameraMonitorController?.stop()
        app.reminderCoordinator.stopSession(monotonicSeconds())
        app.monitoringController.onServiceRunningChanged(false)
        if (preserveError) {
            app.visionStateStore.resetPreservingError()
        } else {
            app.visionStateStore.resetToStopped()
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun monotonicSeconds(): Double = SystemClock.elapsedRealtime() / 1000.0

    companion object {
        const val ACTION_START_MONITORING = "com.lovshikvinnu.luma.action.START_MONITORING"
        const val ACTION_STOP_MONITORING = "com.lovshikvinnu.luma.action.STOP_MONITORING"

        fun createLauncher(context: Context): MonitoringServiceLauncher {
            val appContext = context.applicationContext
            return object : MonitoringServiceLauncher {
                override fun startMonitoringService(): Boolean {
                    val intent = Intent(appContext, MonitoringForegroundService::class.java).apply {
                        action = ACTION_START_MONITORING
                    }
                    return try {
                        ContextCompat.startForegroundService(appContext, intent)
                        true
                    } catch (_: SecurityException) {
                        false
                    } catch (e: Throwable) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            e is ForegroundServiceStartNotAllowedException
                        ) {
                            false
                        } else {
                            throw e
                        }
                    }
                }

                override fun stopMonitoringService() {
                    appContext.stopService(Intent(appContext, MonitoringForegroundService::class.java))
                }
            }
        }
    }
}
