package com.lovshikvinnu.luma.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.MonitoringState
import com.lovshikvinnu.luma.domain.reminder.ReminderUiState
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot

private enum class LumaDestination(val label: String) {
    HOME("Home"),
    SETTINGS("Settings"),
}

@OptIn(ExperimentalMaterial3Api::class)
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
    onSelectBlinkThresholdSeconds: (Int) -> Boolean,
    onSelectBlinkCooldownSeconds: (Int) -> Boolean,
    onToggleScreenBreakEnabled: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onGrantCameraPermission: () -> Unit,
    onGrantNotificationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    var selectedDestination by rememberSaveable { mutableStateOf(LumaDestination.HOME) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = if (selectedDestination == LumaDestination.HOME) {
                                "Luma"
                            } else {
                                "Settings"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    NavigationBarItem(
                        selected = selectedDestination == LumaDestination.HOME,
                        onClick = { selectedDestination = LumaDestination.HOME },
                        icon = { Icon(imageVector = LumaIcons.Eye, contentDescription = null) },
                        label = { Text(LumaDestination.HOME.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    NavigationBarItem(
                        selected = selectedDestination == LumaDestination.SETTINGS,
                        onClick = { selectedDestination = LumaDestination.SETTINGS },
                        icon = { Icon(imageVector = LumaIcons.Settings, contentDescription = null) },
                        label = { Text(LumaDestination.SETTINGS.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        AnimatedContent(
            targetState = selectedDestination,
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "lumaDestination",
        ) { destination ->
            when (destination) {
                LumaDestination.HOME -> LumaHomeTab(
                    settings = settings,
                    state = state,
                    vision = vision,
                    reminderState = reminderState,
                    cameraPermissionDenied = cameraPermissionDenied,
                    notificationPermissionDenied = notificationPermissionDenied,
                    onStart = onStart,
                    onStop = onStop,
                    onGrantCameraPermission = onGrantCameraPermission,
                    onGrantNotificationPermission = onGrantNotificationPermission,
                    onOpenAppSettings = onOpenAppSettings,
                )

                LumaDestination.SETTINGS -> LumaSettingsTab(
                    settings = settings,
                    onSelectMode = onSelectMode,
                    onSelectBatterySaverPolicy = onSelectBatterySaverPolicy,
                    onSelectBlinkThresholdSeconds = onSelectBlinkThresholdSeconds,
                    onSelectBlinkCooldownSeconds = onSelectBlinkCooldownSeconds,
                    onToggleScreenBreakEnabled = onToggleScreenBreakEnabled,
                )
            }
        }
    }
}
