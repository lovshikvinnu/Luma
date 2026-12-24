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
import com.lovshikvinnu.luma.domain.model.ReminderSettingsConfig
import com.lovshikvinnu.luma.domain.reminder.ReminderUiState
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LumaViewModel(
    private val settingsRepository: SettingsRepository,
    private val monitoringController: MonitoringController,
    val visionSnapshot: StateFlow<VisionSnapshot>,
    val reminderState: StateFlow<ReminderUiState>,
) : ViewModel() {

    val settings: StateFlow<LumaSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LumaSettings(),
    )

    val monitoringState: StateFlow<MonitoringState> = monitoringController.state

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

    fun setBlinkThresholdSeconds(seconds: Int): Boolean {
        if (!ReminderSettingsConfig.isValidBlinkThreshold(seconds)) return false
        viewModelScope.launch {
            settingsRepository.setBlinkThresholdSeconds(seconds)
        }
        return true
    }

    fun setBlinkCooldownSeconds(seconds: Int): Boolean {
        if (!ReminderSettingsConfig.isValidBlinkCooldown(seconds)) return false
        viewModelScope.launch {
            settingsRepository.setBlinkCooldownSeconds(seconds)
        }
        return true
    }

    fun setScreenBreakEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setScreenBreakEnabled(enabled)
        }
    }

    fun onCameraPermissionChanged(granted: Boolean) {
        monitoringController.onCameraPermissionChanged(granted)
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

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val monitoringController: MonitoringController,
        private val visionSnapshot: StateFlow<VisionSnapshot>,
        private val reminderState: StateFlow<ReminderUiState>,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LumaViewModel(
                settingsRepository = settingsRepository,
                monitoringController = monitoringController,
                visionSnapshot = visionSnapshot,
                reminderState = reminderState,
            ) as T
        }
    }
}
