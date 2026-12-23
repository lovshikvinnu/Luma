package com.lovshikvinnu.luma

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.lovshikvinnu.luma.data.settings.DataStoreSettingsRepository
import com.lovshikvinnu.luma.data.settings.SettingsRepository
import com.lovshikvinnu.luma.domain.lifecycle.MonitoringController
import com.lovshikvinnu.luma.platform.camera.CameraMonitorController
import com.lovshikvinnu.luma.platform.power.PowerStateController
import com.lovshikvinnu.luma.platform.screen.ScreenStateController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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
    lateinit var cameraMonitorController: CameraMonitorController
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = DataStoreSettingsRepository(this)
        monitoringController = MonitoringController()
        powerStateController = PowerStateController(this)
        screenStateController = ScreenStateController(this)
        cameraMonitorController = CameraMonitorController(this)

        powerStateController.start()
        screenStateController.start()

        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    monitoringController.onAppForegroundChanged(true)
                }

                override fun onStop(owner: LifecycleOwner) {
                    monitoringController.onAppForegroundChanged(false)
                }
            },
        )

        appScope.launch {
            val initialSettings = settingsRepository.settings.first()
            monitoringController.restoreSettings(initialSettings)
            monitoringController.onAppLaunched()
            settingsRepository.settings.drop(1).collect { updated ->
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
            monitoringController.state
                .map { it.isMonitoring }
                .distinctUntilChanged()
                .collect { shouldMonitor ->
                    if (shouldMonitor) {
                        cameraMonitorController.start()
                    } else {
                        cameraMonitorController.stop()
                    }
                }
        }
    }
}
