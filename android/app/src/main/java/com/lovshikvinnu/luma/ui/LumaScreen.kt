package com.lovshikvinnu.luma.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.domain.model.StopReason
import com.lovshikvinnu.luma.domain.reminder.ReminderUiState
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import java.util.Locale

@Composable
fun LumaScreen(
    settings: LumaSettings,
    state: MonitoringState,
    vision: VisionSnapshot,
    reminderState: ReminderUiState,
    cameraPermissionDenied: Boolean,
    notificationPermissionDenied: Boolean,
    onSelectMode: (MonitoringMode) -> Unit,
    onSelectBatterySaverPolicy: (BatterySaverPolicy) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onGrantCameraPermission: () -> Unit,
    onGrantNotificationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .safeDrawingPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Luma",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Privacy-first blink and screen-break companion.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!state.inputs.cameraPermissionGranted) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Camera permission needed",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (cameraPermissionDenied) {
                                "Camera access was denied. Luma processes front-camera frames strictly in memory to detect blinks and never saves footage. Allow camera access to monitor."
                            } else {
                                "Luma uses the front camera locally in memory to measure blinks. No frames are recorded or uploaded."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = onGrantCameraPermission) {
                                Text("Allow Camera")
                            }
                            if (cameraPermissionDenied) {
                                OutlinedButton(onClick = onOpenAppSettings) {
                                    Text("App Settings")
                                }
                            }
                        }
                    }
                }
            }

            if (!reminderState.notificationsEnabled) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Notifications disabled",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Blink and 20-minute screen-break reminders cannot be displayed while Android notifications are blocked. Monitoring can still run, or you can enable notifications.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (!notificationPermissionDenied) {
                                Button(onClick = onGrantNotificationPermission) {
                                    Text("Allow Notifications")
                                }
                            }
                            OutlinedButton(onClick = onOpenAppSettings) {
                                Text("App Settings")
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (state.isMonitoring) "Status: Monitoring" else "Status: Stopped",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = formatStopReason(state.stopReason),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Battery Saver: ${if (state.inputs.batterySaverActive) "On" else "Off"} · " +
                            "Screen: ${if (state.inputs.screenOn) "Active" else "Off / Locked"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onStart,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Start Monitoring")
                        }
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Stop")
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Live Blink & Reminder Status",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "Camera: ${formatCameraStatus(vision.cameraStatus)} · " +
                            "Face: ${if (vision.faceDetected) "Tracked" else "Not detected"}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Blinks: ${vision.totalBlinks} · " +
                            "No-blink timer: ${String.format(Locale.US, "%.1fs", vision.timeSinceLastBlinkS)}" +
                            if (vision.timerPaused && state.isMonitoring) " (paused)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "EAR: ${vision.currentEar?.let { String.format(Locale.US, "%.3f", it) } ?: "—"} · " +
                            "Screen break: ${formatBreakTime(reminderState.accumulatedScreenBreakS)} / 20:00",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatReminderStatus(reminderState, state.isMonitoring),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!vision.errorMessage.isNullOrBlank()) {
                        Text(
                            text = vision.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Monitoring mode",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    ModeOptionRow(
                        label = "Continuous mode",
                        description = "Starts on launch; stops on screen-off and may resume when permitted.",
                        selected = settings.monitoringMode == MonitoringMode.CONTINUOUS,
                        onClick = { onSelectMode(MonitoringMode.CONTINUOUS) },
                    )
                    ModeOptionRow(
                        label = "Manual mode",
                        description = "Starts only when you press Start; stays stopped after screen-off.",
                        selected = settings.monitoringMode == MonitoringMode.MANUAL,
                        onClick = { onSelectMode(MonitoringMode.MANUAL) },
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Battery Saver behaviour",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    ModeOptionRow(
                        label = "Stop monitoring during Battery Saver",
                        description = "Releases the camera while Battery Saver is enabled.",
                        selected = settings.batterySaverPolicy == BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
                        onClick = { onSelectBatterySaverPolicy(BatterySaverPolicy.STOP_DURING_BATTERY_SAVER) },
                    )
                    ModeOptionRow(
                        label = "Allow monitoring during Battery Saver",
                        description = "Continues subject to Android restrictions. Screen-off still stops monitoring.",
                        selected = settings.batterySaverPolicy == BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
                        onClick = { onSelectBatterySaverPolicy(BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER) },
                    )
                }
            }

            Text(
                text = "Local processing only: no accounts, no cloud uploads, no analytics, and no recordings. " +
                    "Camera monitoring runs in a foreground service while active and stops immediately on screen off. Not a medical device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ModeOptionRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatStopReason(reason: StopReason): String = when (reason) {
    StopReason.NONE -> "Active background blink monitoring."
    StopReason.NOT_STARTED -> "Monitoring has not been started."
    StopReason.USER_STOPPED -> "Stopped by user. Press Start Monitoring to resume."
    StopReason.SCREEN_OFF -> "Stopped while screen is off or locked."
    StopReason.BATTERY_SAVER -> "Stopped because Battery Saver is enabled."
    StopReason.CAMERA_PERMISSION_MISSING -> "Camera permission is required for blink monitoring."
    StopReason.MANUAL_MODE_REQUIRES_START -> "Manual mode active. Press Start Monitoring to begin."
    StopReason.REQUIRES_APP_TO_RESUME -> "Paused after stopping in background. Open Luma to resume."
    StopReason.CAMERA_ERROR -> "Stopped due to a camera error. Press Start Monitoring to retry."
}

private fun formatCameraStatus(status: CameraStatus): String = when (status) {
    CameraStatus.STOPPED -> "Stopped"
    CameraStatus.STARTING -> "Starting"
    CameraStatus.ACTIVE -> "Active"
    CameraStatus.UNAVAILABLE -> "Unavailable"
    CameraStatus.ERROR -> "Error"
}

private fun formatBreakTime(accumulatedSeconds: Double): String {
    val totalSeconds = accumulatedSeconds.toInt().coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

private fun formatReminderStatus(reminderState: ReminderUiState, isMonitoring: Boolean): String {
    if (!reminderState.notificationsEnabled) {
        return "Reminders: Disabled (notifications blocked)"
    }
    if (reminderState.blinkReminderActive && reminderState.screenBreakReminderActive) {
        return "Reminders: Blink & screen-break notifications active"
    }
    if (reminderState.blinkReminderActive) {
        return "Reminders: Blink reminder active (blink to dismiss)"
    }
    if (reminderState.screenBreakReminderActive) {
        return "Reminders: 20-minute screen-break notification active"
    }
    return if (isMonitoring) {
        "Reminders: Armed (15s blink · 20m break)"
    } else {
        "Reminders: Idle"
    }
}
