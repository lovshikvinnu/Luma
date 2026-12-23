package com.lovshikvinnu.luma

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.lovshikvinnu.luma.data.settings.DataStoreSettingsRepository
import com.lovshikvinnu.luma.data.settings.SettingsRepository
import com.lovshikvinnu.luma.domain.lifecycle.MonitoringController
import com.lovshikvinnu.luma.domain.reminder.ReminderEngine
import com.lovshikvinnu.luma.domain.reminder.ReminderNotificationCoordinator
import com.lovshikvinnu.luma.domain.reminder.ScreenBreakTracker
import com.lovshikvinnu.luma.domain.vision.VisionStateStore
import com.lovshikvinnu.luma.platform.diagnostics.LumaDiagnostics
import com.lovshikvinnu.luma.platform.notifications.LumaNotificationHelper
import com.lovshikvinnu.luma.platform.power.PowerStateController
import com.lovshikvinnu.luma.platform.screen.ScreenStateController
import com.lovshikvinnu.luma.platform.service.MonitoringForegroundService
import com.lovshikvinnu.luma.platform.service.MonitoringServiceCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LumaApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var monitoringController: MonitoringController
        private set
    lateinit var powerStateController: PowerStateController
        private set
    lateinit var screenStateController: ScreenStateController
        private set
    lateinit var visionStateStore: VisionStateStore
        private set
    lateinit var notificationHelper: LumaNotificationHelper
        private set
    lateinit var serviceCoordinator: MonitoringServiceCoordinator
        private set
    lateinit var reminderCoordinator: ReminderNotificationCoordinator
        private set

    @Volatile
    var currentScreenBreakAccumulatedS: Double = 0.0
        private set

    override fun onCreate() {
        super.onCreate()
        LumaDiagnostics.init(this)
        LumaDiagnostics.i("LumaApp", "onCreate")
        settingsRepository = DataStoreSettingsRepository(this)
        monitoringController = MonitoringController()
        powerStateController = PowerStateController(this)
        screenStateController = ScreenStateController(this)
        visionStateStore = VisionStateStore()
        notificationHelper = LumaNotificationHelper(this)
        notificationHelper.ensureChannels()

        reminderCoordinator = ReminderNotificationCoordinator(
            reminderEngine = ReminderEngine(),
            screenBreakTracker = ScreenBreakTracker(),
            notifier = notificationHelper,
            onPersistScreenBreakAccumulated = { seconds ->
                currentScreenBreakAccumulatedS = seconds
                appScope.launch {
                    withContext(NonCancellable) {
                        settingsRepository.setScreenBreakAccumulatedS(seconds)
                    }
                }
            },
            debugLog = { message -> LumaDiagnostics.d("LumaReminder", message) },
        )

        serviceCoordinator = MonitoringServiceCoordinator(
            monitoringController = monitoringController,
            serviceLauncher = MonitoringForegroundService.createLauncher(this),
            resumeNotifier = notificationHelper,
        )

        powerStateController.start()
        screenStateController.start()

        val processLifecycle = ProcessLifecycleOwner.get().lifecycle
        monitoringController.onAppForegroundChanged(
            processLifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
        )
        processLifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    LumaDiagnostics.d("LumaApp", "ProcessLifecycle ON_START")
                    monitoringController.onAppForegroundChanged(true)
                }

                override fun onStop(owner: LifecycleOwner) {
                    LumaDiagnostics.d("LumaApp", "ProcessLifecycle ON_STOP")
                    monitoringController.onAppForegroundChanged(false)
                }
            },
        )

        appScope.launch {
            val initialSettings = settingsRepository.settings.first()
            val nowS = android.os.SystemClock.elapsedRealtime() / 1000.0
            currentScreenBreakAccumulatedS = if (initialSettings.screenBreakEnabled) {
                initialSettings.screenBreakAccumulatedS
            } else {
                0.0
            }
            reminderCoordinator.applySettings(
                blinkThresholdSeconds = initialSettings.blinkThresholdSeconds,
                blinkCooldownSeconds = initialSettings.blinkCooldownSeconds,
                screenBreakEnabled = initialSettings.screenBreakEnabled,
                nowS = nowS,
            )
            reminderCoordinator.startSession(
                restoredAccumulatedS = currentScreenBreakAccumulatedS,
                nowS = nowS,
            )
            monitoringController.restoreSettings(initialSettings)
            monitoringController.onAppLaunched()
            settingsRepository.settings.drop(1).collect { updated ->
                reminderCoordinator.applySettings(
                    blinkThresholdSeconds = updated.blinkThresholdSeconds,
                    blinkCooldownSeconds = updated.blinkCooldownSeconds,
                    screenBreakEnabled = updated.screenBreakEnabled,
                    nowS = android.os.SystemClock.elapsedRealtime() / 1000.0,
                )
                monitoringController.onSettingsChanged(updated)
            }
        }

        appScope.launch {
            powerStateController.isBatterySaverActive.collect { isActive ->
                monitoringController.onBatterySaverChanged(isActive)
            }
        }

        appScope.launch {
            screenStateController.isScreenActiveAndUnlocked.collect { isActive ->
                monitoringController.onScreenStateChanged(isActive)
            }
        }

        appScope.launch {
            monitoringController.state.collect { state ->
                serviceCoordinator.onStateChanged(state)
            }
        }
    }

    fun onUserStoppedFromNotification() {
        LumaDiagnostics.i("LumaApp", "User stopped monitoring from notification")
        monitoringController.onStopRequested()
        appScope.launch {
            withContext(NonCancellable) {
                settingsRepository.setUserExplicitlyStopped(true)
            }
        }
    }
}
