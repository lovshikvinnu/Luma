package com.lovshikvinnu.luma

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lovshikvinnu.luma.ui.LumaScreen
import com.lovshikvinnu.luma.ui.LumaViewModel
import com.lovshikvinnu.luma.ui.theme.LumaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LumaViewModel by viewModels {
        val app = application as LumaApplication
        LumaViewModel.Factory(
            settingsRepository = app.settingsRepository,
            monitoringController = app.monitoringController,
            powerStateController = app.powerStateController,
            screenStateController = app.screenStateController,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LumaTheme {
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val state by viewModel.monitoringState.collectAsStateWithLifecycle()
                LumaScreen(
                    settings = settings,
                    state = state,
                    onSelectMode = viewModel::setMonitoringMode,
                    onSelectBatterySaverPolicy = viewModel::setBatterySaverPolicy,
                    onStart = viewModel::onStartClicked,
                    onStop = viewModel::onStopClicked,
                )
            }
        }
    }
}
