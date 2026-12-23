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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
            settingsRepository.settings.collect { currentSettings ->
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
        monitoringController.onAppLaunched()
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
    }

    fun onStopClicked() {
        monitoringController.onStopRequested()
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
