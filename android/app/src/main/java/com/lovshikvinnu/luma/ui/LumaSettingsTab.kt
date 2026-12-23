package com.lovshikvinnu.luma.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lovshikvinnu.luma.domain.model.BatterySaverPolicy
import com.lovshikvinnu.luma.domain.model.LumaSettings
import com.lovshikvinnu.luma.domain.model.MonitoringMode
import com.lovshikvinnu.luma.domain.model.ReminderSettingsConfig

@Composable
internal fun LumaSettingsTab(
    settings: LumaSettings,
    onSelectMode: (MonitoringMode) -> Unit,
    onSelectBatterySaverPolicy: (BatterySaverPolicy) -> Unit,
    onSelectBlinkThresholdSeconds: (Int) -> Boolean,
    onSelectBlinkCooldownSeconds: (Int) -> Boolean,
    onToggleScreenBreakEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BlinkReminderSection(
            thresholdSeconds = settings.blinkThresholdSeconds,
            cooldownSeconds = settings.blinkCooldownSeconds,
            onApplyThresholdSeconds = onSelectBlinkThresholdSeconds,
            onApplyCooldownSeconds = onSelectBlinkCooldownSeconds,
        )

        ScreenBreakSection(
            enabled = settings.screenBreakEnabled,
            onToggleEnabled = onToggleScreenBreakEnabled,
        )

        MonitoringBehaviorSection(
            monitoringMode = settings.monitoringMode,
            batterySaverPolicy = settings.batterySaverPolicy,
            onSelectMode = onSelectMode,
            onSelectBatterySaverPolicy = onSelectBatterySaverPolicy,
        )

        Text(
            text = "Privacy-first · Processing stays strictly local in memory with no accounts, analytics, or video storage. Camera capture stops immediately when the screen turns off.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun BlinkReminderSection(
    thresholdSeconds: Int,
    cooldownSeconds: Int,
    onApplyThresholdSeconds: (Int) -> Boolean,
    onApplyCooldownSeconds: (Int) -> Boolean,
) {
    val focusManager = LocalFocusManager.current
    var thresholdText by remember { mutableStateOf(thresholdSeconds.toString()) }
    var thresholdError by remember { mutableStateOf<String?>(null) }
    var cooldownText by remember { mutableStateOf(cooldownSeconds.toString()) }
    var cooldownError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(thresholdSeconds) {
        thresholdText = thresholdSeconds.toString()
        thresholdError = null
    }
    LaunchedEffect(cooldownSeconds) {
        cooldownText = cooldownSeconds.toString()
        cooldownError = null
    }

    fun submitThreshold() {
        val parsed = ReminderSettingsConfig.parseBlinkThresholdInput(thresholdText)
        if (parsed != null && onApplyThresholdSeconds(parsed)) {
            thresholdError = null
            focusManager.clearFocus()
        } else {
            thresholdError = "Enter ${ReminderSettingsConfig.MIN_BLINK_THRESHOLD_S}–" +
                "${ReminderSettingsConfig.MAX_BLINK_THRESHOLD_S} seconds"
        }
    }

    fun submitCooldown() {
        val parsed = ReminderSettingsConfig.parseBlinkCooldownInput(cooldownText)
        if (parsed != null && onApplyCooldownSeconds(parsed)) {
            cooldownError = null
            focusManager.clearFocus()
        } else {
            cooldownError = "Enter ${ReminderSettingsConfig.MIN_BLINK_COOLDOWN_S}–" +
                "${ReminderSettingsConfig.MAX_BLINK_COOLDOWN_S} seconds"
        }
    }

    SettingsSectionCard(title = "Blink reminders") {
        SettingHeaderWithBadge(
            label = "Blink inactivity threshold",
            badgeText = "${thresholdSeconds}s",
            description = "Remind after this long without blinking (${ReminderSettingsConfig.MIN_BLINK_THRESHOLD_S}–${ReminderSettingsConfig.MAX_BLINK_THRESHOLD_S}s, default ${ReminderSettingsConfig.DEFAULT_BLINK_THRESHOLD_S}s).",
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReminderSettingsConfig.BLINK_THRESHOLD_PRESETS_S.chunked(3).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        val selected = thresholdSeconds == preset
                        if (selected) {
                            FilledTonalButton(
                                onClick = { onApplyThresholdSeconds(preset) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                Text("${preset}s", maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onApplyThresholdSeconds(preset) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                Text("${preset}s", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        NumberApplyRow(
            value = thresholdText,
            label = "Custom threshold (s)",
            isError = thresholdError != null,
            errorText = thresholdError,
            onValueChange = { input ->
                thresholdText = input.filter { it.isDigit() }
                thresholdError = null
            },
            onApply = ::submitThreshold,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        SettingHeaderWithBadge(
            label = "Reminder cooldown",
            badgeText = "${cooldownSeconds}s",
            description = "Minimum pause before repeating an undismissed blink alert (${ReminderSettingsConfig.MIN_BLINK_COOLDOWN_S}–${ReminderSettingsConfig.MAX_BLINK_COOLDOWN_S}s, default ${ReminderSettingsConfig.DEFAULT_BLINK_COOLDOWN_S}s).",
        )

        NumberApplyRow(
            value = cooldownText,
            label = "Cooldown (s)",
            isError = cooldownError != null,
            errorText = cooldownError,
            onValueChange = { input ->
                cooldownText = input.filter { it.isDigit() }
                cooldownError = null
            },
            onApply = ::submitCooldown,
        )
    }
}

@Composable
private fun ScreenBreakSection(
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
) {
    SettingsSectionCard(title = "Screen break") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(
                    value = enabled,
                    onValueChange = onToggleEnabled,
                    role = Role.Checkbox,
                )
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(
                checked = enabled,
                onCheckedChange = null,
            )
            Column(
                modifier = Modifier.padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "${ReminderSettingsConfig.FIXED_SCREEN_BREAK_INTERVAL_MINUTES}-minute screen-break reminder",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = if (enabled) {
                        "Enabled on a fixed ${ReminderSettingsConfig.FIXED_SCREEN_BREAK_INTERVAL_MINUTES}-minute interval of active monitoring, independent of blink reminders."
                    } else {
                        "Disabled. Re-enabling begins a fresh ${ReminderSettingsConfig.FIXED_SCREEN_BREAK_INTERVAL_MINUTES}-minute interval."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MonitoringBehaviorSection(
    monitoringMode: MonitoringMode,
    batterySaverPolicy: BatterySaverPolicy,
    onSelectMode: (MonitoringMode) -> Unit,
    onSelectBatterySaverPolicy: (BatterySaverPolicy) -> Unit,
) {
    SettingsSectionCard(title = "Monitoring & battery") {
        Text(
            text = "Monitoring mode",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        SettingRadioRow(
            label = "Continuous mode",
            description = "Starts when Luma opens, stops when the screen turns off, and resumes when permitted.",
            selected = monitoringMode == MonitoringMode.CONTINUOUS,
            onClick = { onSelectMode(MonitoringMode.CONTINUOUS) },
        )
        SettingRadioRow(
            label = "Manual mode",
            description = "Starts only when you tap Start monitoring, and stays stopped after screen-off.",
            selected = monitoringMode == MonitoringMode.MANUAL,
            onClick = { onSelectMode(MonitoringMode.MANUAL) },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = "Battery Saver behaviour",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        SettingRadioRow(
            label = "Stop monitoring during Battery Saver",
            description = "Stops monitoring and releases the camera whenever Battery Saver turns on.",
            selected = batterySaverPolicy == BatterySaverPolicy.STOP_DURING_BATTERY_SAVER,
            onClick = { onSelectBatterySaverPolicy(BatterySaverPolicy.STOP_DURING_BATTERY_SAVER) },
        )
        SettingRadioRow(
            label = "Allow monitoring during Battery Saver",
            description = "Continues subject to Android system limits. Screen-off still stops monitoring.",
            selected = batterySaverPolicy == BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER,
            onClick = { onSelectBatterySaverPolicy(BatterySaverPolicy.ALLOW_DURING_BATTERY_SAVER) },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            content()
        }
    }
}

@Composable
private fun SettingHeaderWithBadge(
    label: String,
    badgeText: String,
    description: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NumberApplyRow(
    value: String,
    label: String,
    isError: Boolean,
    errorText: String?,
    onValueChange: (String) -> Unit,
    onApply: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                isError = isError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onApply() }),
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = onApply,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Apply", maxLines = 1)
            }
        }
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SettingRadioRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
        )
        Column(
            modifier = Modifier.padding(start = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
