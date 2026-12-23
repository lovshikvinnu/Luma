package com.lovshikvinnu.luma.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lovshikvinnu.luma.data.settings.SettingsRepository
import com.lovshikvinnu.luma.domain.lifecycle.MonitoringController
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.platform.power.PowerStateController
import com.lovshikvinnu.luma.platform.screen.ScreenStateController
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LumaViewModel(
    private val settingsRepository: SettingsRepository,
    private val monitoringController: MonitoringController,
    private val powerStateController: PowerStateController,
    private val screenStateController: ScreenStateController,
) : ViewModel() {

    val settings: StateFlow<LumaSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LumaSettings(),
    )

    val monitoringState: StateFlow<MonitoringState> = monitoringController.state

    init {
        powerStateController.start()
        screenStateController.start()

        viewModelScope.launch {
            val initialSettings = settingsRepository.settings.first()
            monitoringController.restoreSettings(initialSettings)
            monitoringController.onAppLaunched()
            settingsRepository.settings.drop(1).collect { currentSettings ->
                monitoringController.onSettingsChanged(currentSettings)
            }
        }
        viewModelScope.launch {
            powerStateController.isBatterySaverActive.collect { isActive ->
                monitoringController.onBatterySaverChanged(isActive)
            }
        }
        viewModelScope.launch {
            screenStateController.isScreenActiveAndUnlocked.collect { isActive ->
                monitoringController.onScreenStateChanged(isActive)
            }
        }
    }

    fun setMonitoringMode(mode: MonitoringMode) {
        viewModelScope.launch {
            settingsRepository.setMonitoringMode(mode)
        }
    }

    fun setBatterySaverPolicy(policy: BatterySaverPolicy) {
        viewModelScope.launch {
            settingsRepository.setBatterySaverPolicy(policy)
        }
    }

    fun onStartClicked() {
        monitoringController.onStartRequested()
        viewModelScope.launch {
            withContext(NonCancellable) {
                settingsRepository.setUserExplicitlyStopped(false)
            }
        }
    }

    fun onStopClicked() {
        monitoringController.onStopRequested()
        viewModelScope.launch {
            withContext(NonCancellable) {
                settingsRepository.setUserExplicitlyStopped(true)
            }
        }
    }

    override fun onCleared() {
        powerStateController.stop()
        screenStateController.stop()
        super.onCleared()
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val monitoringController: MonitoringController,
        private val powerStateController: PowerStateController,
        private val screenStateController: ScreenStateController,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LumaViewModel(
                settingsRepository = settingsRepository,
                monitoringController = monitoringController,
                powerStateController = powerStateController,
                screenStateController = screenStateController,
            ) as T
        }
    }
}
