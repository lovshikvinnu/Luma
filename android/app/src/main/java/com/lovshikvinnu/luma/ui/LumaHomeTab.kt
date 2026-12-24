package com.lovshikvinnu.luma.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.domain.reminder.ReminderUiState
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import java.util.Locale

@Composable
internal fun LumaHomeTab(
    settings: LumaSettings,
    state: MonitoringState,
    vision: VisionSnapshot,
    reminderState: ReminderUiState,
    cameraPermissionDenied: Boolean,
    notificationPermissionDenied: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onGrantCameraPermission: () -> Unit,
    onGrantNotificationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AnimatedVisibility(
            visible = !state.inputs.cameraPermissionGranted,
            enter = fadeIn(tween(220)) + expandVertically(),
            exit = fadeOut(tween(180)) + shrinkVertically(),
        ) {
            PermissionNoticeCard(
                title = "Camera access required",
                body = if (cameraPermissionDenied) {
                    "Camera access was denied. Luma processes front-camera frames strictly in memory to detect blinks and never saves or shares video."
                } else {
                    "Luma uses the front camera locally in memory to track blinks. No images or recordings are saved."
                },
                primaryActionLabel = "Allow camera",
                onPrimaryAction = onGrantCameraPermission,
                secondaryActionLabel = if (cameraPermissionDenied) "Open settings" else null,
                onSecondaryAction = onOpenAppSettings,
                isErrorTone = cameraPermissionDenied,
            )
        }

        AnimatedVisibility(
            visible = !reminderState.notificationsEnabled,
            enter = fadeIn(tween(220)) + expandVertically(),
            exit = fadeOut(tween(180)) + shrinkVertically(),
        ) {
            PermissionNoticeCard(
                title = "Notifications turned off",
                body = "Blink and 20-minute screen-break reminders won't appear until notifications are allowed. Monitoring still runs locally.",
                primaryActionLabel = if (!notificationPermissionDenied) "Allow notifications" else "Open settings",
                onPrimaryAction = if (!notificationPermissionDenied) {
                    onGrantNotificationPermission
                } else {
                    onOpenAppSettings
                },
                secondaryActionLabel = if (!notificationPermissionDenied) "Open settings" else null,
                onSecondaryAction = onOpenAppSettings,
                isErrorTone = false,
            )
        }

        HeroMonitoringCard(
            settings = settings,
            state = state,
            vision = vision,
            onStart = onStart,
            onStop = onStop,
        )

        BlinkMonitoringCard(
            state = state,
            vision = vision,
            reminderState = reminderState,
        )

        ScreenBreakProgressCard(
            reminderState = reminderState,
        )
    }
}

@Composable
private fun PermissionNoticeCard(
    title: String,
    body: String,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    secondaryActionLabel: String?,
    onSecondaryAction: () -> Unit,
    isErrorTone: Boolean,
) {
    val containerColor = if (isErrorTone) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (isErrorTone) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.88f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPrimaryAction,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(primaryActionLabel, maxLines = 1)
                }
                if (secondaryActionLabel != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(secondaryActionLabel, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMonitoringCard(
    settings: LumaSettings,
    state: MonitoringState,
    vision: VisionSnapshot,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val hero = buildHeroStatus(state, vision)

    val targetCardBg = when (hero.tone) {
        HeroStatusTone.ACTIVE -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        HeroStatusTone.STARTING -> MaterialTheme.colorScheme.surface
        HeroStatusTone.ATTENTION -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        HeroStatusTone.IDLE -> MaterialTheme.colorScheme.surface
    }
    val cardBg by animateColorAsState(
        targetValue = targetCardBg,
        animationSpec = tween(250),
        label = "heroCardBg",
    )

    val badgeContainer by animateColorAsState(
        targetValue = when (hero.tone) {
            HeroStatusTone.ACTIVE -> MaterialTheme.colorScheme.primary
            HeroStatusTone.STARTING -> MaterialTheme.colorScheme.secondaryContainer
            HeroStatusTone.ATTENTION -> MaterialTheme.colorScheme.error
            HeroStatusTone.IDLE -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(250),
        label = "badgeContainer",
    )
    val badgeText by animateColorAsState(
        targetValue = when (hero.tone) {
            HeroStatusTone.ACTIVE -> MaterialTheme.colorScheme.onPrimary
            HeroStatusTone.STARTING -> MaterialTheme.colorScheme.onSecondaryContainer
            HeroStatusTone.ATTENTION -> MaterialTheme.colorScheme.onError
            HeroStatusTone.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(250),
        label = "badgeText",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = badgeContainer,
                    contentColor = badgeText,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = hero.badge,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = if (settings.monitoringMode == MonitoringMode.CONTINUOUS) {
                            "Continuous"
                        } else {
                            "Manual"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = hero.headline,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = hero.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (state.isMonitoring) {
                FilledTonalButton(
                    onClick = onStop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text(
                        text = "Stop monitoring",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        text = "Start monitoring",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun BlinkMonitoringCard(
    state: MonitoringState,
    vision: VisionSnapshot,
    reminderState: ReminderUiState,
) {
    val thresholdS = reminderState.blinkThresholdSeconds.toFloat().coerceAtLeast(1f)
    val rawBlinkFraction = if (state.isMonitoring && vision.cameraStatus == CameraStatus.ACTIVE) {
        (vision.timeSinceLastBlinkS.toFloat() / thresholdS).coerceIn(0f, 1f)
    } else {
        0f
    }
    val blinkProgress by animateFloatAsState(
        targetValue = rawBlinkFraction,
        animationSpec = tween(250),
        label = "blinkProgress",
    )

    val faceBadgeText = when {
        !state.isMonitoring -> "Camera off"
        vision.cameraStatus != CameraStatus.ACTIVE -> "Preparing"
        vision.faceDetected -> "Face tracked"
        else -> "Waiting for face"
    }
    val faceBadgeBg = if (state.isMonitoring && vision.faceDetected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val faceBadgeFg = if (state.isMonitoring && vision.faceDetected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Blink monitoring",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    color = faceBadgeBg,
                    contentColor = faceBadgeFg,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = faceBadgeText,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricTile(
                    label = "Blinks",
                    value = vision.totalBlinks.toString(),
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "No-blink",
                    value = "${String.format(Locale.US, "%.1fs", vision.timeSinceLastBlinkS)} / ${reminderState.blinkThresholdSeconds}s",
                    modifier = Modifier.weight(1.3f),
                )
                MetricTile(
                    label = "Eye openness",
                    value = vision.currentEar?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }

            LinearProgressIndicator(
                progress = { blinkProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(MaterialTheme.shapes.small),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
            )

            Text(
                text = formatBlinkSummaryLine(state, vision, reminderState),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = MaterialTheme.shapes.small,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ScreenBreakProgressCard(
    reminderState: ReminderUiState,
) {
    val intervalS = screenBreakIntervalSeconds()
    val rawProgress = if (reminderState.screenBreakEnabled) {
        (reminderState.accumulatedScreenBreakS / intervalS).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(300),
        label = "screenBreakProgress",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Screen break",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    color = if (reminderState.screenBreakEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (reminderState.screenBreakEnabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = if (reminderState.screenBreakEnabled) "20m cycle" else "Off",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (reminderState.screenBreakEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = if (reminderState.screenBreakReminderActive) {
                            "Break time reached"
                        } else {
                            formatScreenBreakRemaining(reminderState.accumulatedScreenBreakS)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${formatMinutesSeconds(reminderState.accumulatedScreenBreakS)} / 20:00",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(MaterialTheme.shapes.small),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                )

                Text(
                    text = if (reminderState.screenBreakReminderActive) {
                        "Look away from your screen and take a short walk."
                    } else {
                        "Tracks active monitoring time toward your 20-minute break reminder."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "20-minute screen-break reminders are turned off. You can turn them back on in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
