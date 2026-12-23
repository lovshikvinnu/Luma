package com.lovshikvinnu.luma

import android.app.Application
import com.lovshikvinnu.luma.data.settings.DataStoreSettingsRepository
import com.lovshikvinnu.luma.data.settings.SettingsRepository
import com.lovshikvinnu.luma.domain.lifecycle.MonitoringController
import com.lovshikvinnu.luma.platform.power.PowerStateController
import com.lovshikvinnu.luma.platform.screen.ScreenStateController

class LumaApplication : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var monitoringController: MonitoringController
        private set
    lateinit var powerStateController: PowerStateController
        private set
    lateinit var screenStateController: ScreenStateController
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = DataStoreSettingsRepository(this)
        monitoringController = MonitoringController()
        powerStateController = PowerStateController(this)
        screenStateController = ScreenStateController(this)
    }
}
