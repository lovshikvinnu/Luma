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
import com.lovshikvinnu.luma.platform.diagnostics.LumaDiagnostics
import com.lovshikvinnu.luma.platform.notifications.LumaNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coarse service-owned monotonic checkpoint & trigger loop for ScreenBreakTracker.
 * Keeps screen-break progression decoupled from camera snapshot delivery while avoiding polling.
 */
internal class ScreenBreakScheduler(
    private val scope: CoroutineScope,
    private val coordinator: com.lovshikvinnu.luma.domain.reminder.ReminderNotificationCoordinator,
    private val monotonicSeconds: () -> Double,
    private val onCycleTick: (com.lovshikvinnu.luma.domain.reminder.ScreenBreakEvent?) -> Unit = {},
) {
    private var timerJob: Job? = null

    val isRunning: Boolean
        get() = timerJob?.isActive == true

    fun ensureRunning() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive) {
                val delayMs = coordinator.nextCheckpointOrTriggerDelayMs(monotonicSeconds())
                    ?: break
                delay(delayMs)
                val event = coordinator.checkpointScreenBreak(monotonicSeconds())
                onCycleTick(event)
            }
        }
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
    }
}

internal object TaskRemovalContinuity {
    fun handleTaskRemoved(
        isMonitoring: Boolean,
        terminatingWithError: Boolean,
        cameraStatus: CameraStatus?,
        nowS: Double,
        coordinator: com.lovshikvinnu.luma.domain.reminder.ReminderNotificationCoordinator,
        scheduler: ScreenBreakScheduler,
    ) {
        if (!terminatingWithError && isMonitoring) {
            coordinator.checkpointScreenBreak(nowS = nowS, forcePersist = true)
            if (cameraStatus == CameraStatus.ACTIVE && coordinator.uiState.value.screenBreakEnabled) {
                scheduler.ensureRunning()
            }
        }
    }
}

/**
 * Sole owner of CameraX, MediaPipe FaceLandmarker, BlinkFrameAnalyzer, and active reminder
 * session evaluation while monitoring is running.
 */
class MonitoringForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var cameraMonitorController: CameraMonitorController? = null
    private lateinit var screenBreakScheduler: ScreenBreakScheduler
    private lateinit var notificationHelper: LumaNotificationHelper
    private lateinit var app: LumaApplication
    private var terminatingWithError = false
    private var lastLoggedCameraStatus: CameraStatus? = null
    private var lastLoggedFaceDetected: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        app = application as LumaApplication
        notificationHelper = app.notificationHelper
        cameraMonitorController = CameraMonitorController(this)
        screenBreakScheduler = ScreenBreakScheduler(
            scope = serviceScope,
            coordinator = app.reminderCoordinator,
            monotonicSeconds = ::monotonicSeconds,
            onCycleTick = { event ->
                if (event != null) {
                    LumaDiagnostics.i(
                        TAG,
                        "ScreenBreak triggered accS=${event.accumulatedActiveS.toInt()}",
                    )
                } else {
                    LumaDiagnostics.d(
                        TAG,
                        "ScreenBreak checkpoint accS=${app.reminderCoordinator.uiState.value.accumulatedScreenBreakS.toInt()}",
                    )
                }
            },
        )
        LumaDiagnostics.i(TAG, "onCreate")

        serviceScope.launch {
            cameraMonitorController?.snapshot?.collect { snapshot ->
                if (terminatingWithError) return@collect

                if (snapshot.cameraStatus != lastLoggedCameraStatus ||
                    snapshot.faceDetected != lastLoggedFaceDetected
                ) {
                    lastLoggedCameraStatus = snapshot.cameraStatus
                    lastLoggedFaceDetected = snapshot.faceDetected
                    LumaDiagnostics.d(
                        TAG,
                        "Camera transition status=${snapshot.cameraStatus} faceDetected=${snapshot.faceDetected}",
                    )
                }

                app.visionStateStore.update(snapshot)
                val nowS = monotonicSeconds()
                app.reminderCoordinator.onVisionSnapshot(snapshot, nowS)

                if (snapshot.cameraStatus == CameraStatus.ACTIVE &&
                    app.reminderCoordinator.uiState.value.screenBreakEnabled
                ) {
                    screenBreakScheduler.ensureRunning()
                } else {
                    screenBreakScheduler.cancel()
                }

                if (snapshot.cameraStatus == CameraStatus.ERROR ||
                    snapshot.cameraStatus == CameraStatus.UNAVAILABLE
                ) {
                    LumaDiagnostics.w(TAG, "Fatal camera status=${snapshot.cameraStatus} error=${snapshot.errorMessage}")
                    terminatingWithError = true
                    app.monitoringController.onCameraError()
                    stopCameraAndSelf(preserveError = true)
                }
            }
        }

        serviceScope.launch {
            app.monitoringController.state.collect { state ->
                if (!terminatingWithError && !state.isMonitoring && state.inputs.serviceRunning) {
                    LumaDiagnostics.i(TAG, "Policy stopped monitoring reason=${state.stopReason}")
                    stopCameraAndSelf(preserveError = false)
                }
            }
        }

        serviceScope.launch {
            app.reminderCoordinator.uiState
                .map { it.screenBreakEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (!enabled) {
                        LumaDiagnostics.i(TAG, "Screen-break disabled: cancelling scheduler")
                        screenBreakScheduler.cancel()
                    } else if (!terminatingWithError &&
                        cameraMonitorController?.snapshot?.value?.cameraStatus == CameraStatus.ACTIVE
                    ) {
                        LumaDiagnostics.i(TAG, "Screen-break enabled while active: starting fresh schedule")
                        screenBreakScheduler.ensureRunning()
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        LumaDiagnostics.i(TAG, "onStartCommand action=${intent?.action} startId=$startId")
        when (intent?.action) {
            ACTION_STOP_MONITORING -> {
                terminatingWithError = false
                cameraMonitorController?.stop()
                app.onUserStoppedFromNotification()
                stopCameraAndSelf(preserveError = false)
            }

            ACTION_START_MONITORING -> {
                if (!promoteToForeground()) {
                    LumaDiagnostics.w(TAG, "promoteToForeground blocked")
                    app.monitoringController.onServiceStartBlocked()
                    stopCameraAndSelf(
                        preserveError = app.monitoringController.state.value.stopReason == StopReason.CAMERA_ERROR,
                    )
                    return START_NOT_STICKY
                }

                val currentState = app.monitoringController.state.value
                if (!currentState.isMonitoring) {
                    LumaDiagnostics.i(TAG, "Aborting start: state=${currentState.stopReason}")
                    stopCameraAndSelf(
                        preserveError = currentState.stopReason == StopReason.CAMERA_ERROR,
                    )
                    return START_NOT_STICKY
                }

                terminatingWithError = false
                app.visionStateStore.resetToStopped()
                val restored = if (app.reminderCoordinator.uiState.value.screenBreakEnabled) {
                    app.currentScreenBreakAccumulatedS
                } else {
                    0.0
                }
                app.reminderCoordinator.startSession(
                    restoredAccumulatedS = restored,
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

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val state = app.monitoringController.state.value
        val cameraStatus = cameraMonitorController?.snapshot?.value?.cameraStatus
        LumaDiagnostics.i(
            TAG,
            "onTaskRemoved hasIntent=${rootIntent != null} isMonitoring=${state.isMonitoring} " +
                "serviceRunning=${state.inputs.serviceRunning} cameraStatus=$cameraStatus",
        )
        TaskRemovalContinuity.handleTaskRemoved(
            isMonitoring = state.isMonitoring,
            terminatingWithError = terminatingWithError,
            cameraStatus = cameraStatus,
            nowS = monotonicSeconds(),
            coordinator = app.reminderCoordinator,
            scheduler = screenBreakScheduler,
        )
    }

    override fun onDestroy() {
        LumaDiagnostics.i(TAG, "onDestroy terminatingWithError=$terminatingWithError")
        screenBreakScheduler.cancel()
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
        LumaDiagnostics.i(TAG, "stopCameraAndSelf preserveError=$preserveError")
        screenBreakScheduler.cancel()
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
        private const val TAG = "LumaService"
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
