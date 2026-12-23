package com.lovshikvinnu.luma

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lovshikvinnu.luma.ui.LumaScreen
import com.lovshikvinnu.luma.ui.LumaViewModel
import com.lovshikvinnu.luma.ui.theme.LumaTheme

class MainActivity : ComponentActivity() {

    private var permissionDenied by mutableStateOf(false)

    private val viewModel: LumaViewModel by viewModels {
        val app = application as LumaApplication
        LumaViewModel.Factory(
            settingsRepository = app.settingsRepository,
            monitoringController = app.monitoringController,
            visionSnapshot = app.cameraMonitorController.snapshot,
        )
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionDenied = !granted
        viewModel.onCameraPermissionChanged(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        syncCameraPermission()

        setContent {
            LumaTheme {
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val state by viewModel.monitoringState.collectAsStateWithLifecycle()
                val vision by viewModel.visionSnapshot.collectAsStateWithLifecycle()
                LumaScreen(
                    settings = settings,
                    state = state,
                    vision = vision,
                    permissionDenied = permissionDenied,
                    onSelectMode = viewModel::setMonitoringMode,
                    onSelectBatterySaverPolicy = viewModel::setBatterySaverPolicy,
                    onStart = ::handleStartRequested,
                    onStop = viewModel::onStopClicked,
                    onGrantCameraPermission = ::requestCameraPermission,
                    onOpenAppSettings = ::openAppSettings,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncCameraPermission()
    }

    private fun syncCameraPermission() {
        val granted = hasCameraPermission()
        if (granted) {
            permissionDenied = false
        }
        viewModel.onCameraPermissionChanged(granted)
    }

    private fun handleStartRequested() {
        viewModel.onStartClicked()
        if (!hasCameraPermission() && !permissionDenied) {
            requestCameraPermission()
        }
    }

    private fun requestCameraPermission() {
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
        startActivity(intent)
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
}
