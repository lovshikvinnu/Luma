package com.lovshikvinnu.luma

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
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

    private var cameraPermissionDenied by mutableStateOf(false)
    private var notificationPermissionDenied by mutableStateOf(false)

    private val app: LumaApplication
        get() = application as LumaApplication

    private val viewModel: LumaViewModel by viewModels {
        LumaViewModel.Factory(
            settingsRepository = app.settingsRepository,
            monitoringController = app.monitoringController,
            visionSnapshot = app.visionStateStore.snapshot,
            reminderState = app.reminderCoordinator.uiState,
        )
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        if (Manifest.permission.CAMERA in results) {
            val cameraGranted = results[Manifest.permission.CAMERA] == true
            cameraPermissionDenied = !cameraGranted
            viewModel.onCameraPermissionChanged(cameraGranted)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            Manifest.permission.POST_NOTIFICATIONS in results
        ) {
            notificationPermissionDenied = results[Manifest.permission.POST_NOTIFICATIONS] != true
        }
        app.reminderCoordinator.refreshNotificationPermissionState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        syncPermissions()

        setContent {
            LumaTheme {
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val state by viewModel.monitoringState.collectAsStateWithLifecycle()
                val vision by viewModel.visionSnapshot.collectAsStateWithLifecycle()
                val reminderState by viewModel.reminderState.collectAsStateWithLifecycle()
                LumaScreen(
                    settings = settings,
                    state = state,
                    vision = vision,
                    reminderState = reminderState,
                    cameraPermissionDenied = cameraPermissionDenied,
                    notificationPermissionDenied = notificationPermissionDenied,
                    onSelectMode = viewModel::setMonitoringMode,
                    onSelectBatterySaverPolicy = viewModel::setBatterySaverPolicy,
                    onSelectBlinkThresholdSeconds = viewModel::setBlinkThresholdSeconds,
                    onSelectBlinkCooldownSeconds = viewModel::setBlinkCooldownSeconds,
                    onToggleScreenBreakEnabled = viewModel::setScreenBreakEnabled,
                    onStart = ::handleStartRequested,
                    onStop = viewModel::onStopClicked,
                    onGrantCameraPermission = ::requestCameraPermission,
                    onGrantNotificationPermission = ::requestNotificationPermission,
                    onOpenAppSettings = ::openAppSettings,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncPermissions()
    }

    private fun syncPermissions() {
        val cameraGranted = hasCameraPermission()
        if (cameraGranted) {
            cameraPermissionDenied = false
        }
        viewModel.onCameraPermissionChanged(cameraGranted)

        if (hasPostNotificationsPermission()) {
            notificationPermissionDenied = false
        }
        app.reminderCoordinator.refreshUiState(SystemClock.elapsedRealtime() / 1000.0)
    }

    private fun handleStartRequested() {
        viewModel.onStartClicked()
        val missing = buildList {
            if (!hasCameraPermission() && !cameraPermissionDenied) {
                add(Manifest.permission.CAMERA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasPostNotificationsPermission() &&
                !notificationPermissionDenied
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty()) {
            permissionsLauncher.launch(missing.toTypedArray())
        }
    }

    private fun requestCameraPermission() {
        permissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            openAppSettings()
        }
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

    private fun hasPostNotificationsPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
