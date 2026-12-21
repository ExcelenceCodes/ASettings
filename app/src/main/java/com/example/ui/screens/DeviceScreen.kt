package com.example.ui.screens

import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.core.ThemeMode
import com.example.data.formatBytes
import com.example.ui.ASettingsViewModel
import com.example.ui.components.PixelSettingsScaffold
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsGroupCard
import com.example.ui.components.SettingsRow
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.SkeletonLoadingGroup
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconCyan
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconIndigo
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconPurple
import com.example.ui.theme.IconSlate
import com.example.ui.theme.IconTeal

@Composable
fun DeviceScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.deviceState.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshDevice() }

    PixelSettingsScaffold(
        title = "Device & System",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = { viewModel.refreshDevice() },
                modifier = Modifier.testTag("device_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh device telemetry")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.isLoading) {
                item { SkeletonLoadingGroup(rows = 6) }
            } else {
                val d = state.status

                // DISPLAY
                item { SettingsSectionHeader("Display") }
                item {
                    var brightnessSlider by remember(d.brightness) { mutableFloatStateOf(d.brightness.toFloat()) }
                    var fontSlider by remember(d.fontScale) { mutableFloatStateOf(d.fontScale) }

                    SettingsGroupCard {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Brightness", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${(brightnessSlider / 255f * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = brightnessSlider,
                                onValueChange = { brightnessSlider = it },
                                onValueChangeFinished = { viewModel.setBrightness(brightnessSlider.toInt()) },
                                valueRange = 1f..255f
                            )
                        }
                        SettingsDivider()
                        SettingsRow(
                            title = "Adaptive brightness",
                            subtitle = if (d.autoBrightness) "Automatic" else "Manual",
                            icon = Icons.Rounded.Brightness6,
                            iconTint = IconOrange,
                            trailing = {
                                Switch(
                                    checked = d.autoBrightness,
                                    onCheckedChange = { viewModel.setAutoBrightness(it) }
                                )
                            }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Auto-rotate screen",
                            subtitle = if (d.autoRotate) "On" else "Locked",
                            icon = Icons.Rounded.ScreenRotation,
                            iconTint = IconBlue,
                            trailing = {
                                Switch(
                                    checked = d.autoRotate,
                                    onCheckedChange = { viewModel.setAutoRotate(it) }
                                )
                            }
                        )
                        SettingsDivider()
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("System Font Size", style = MaterialTheme.typography.titleMedium)
                                Text("${(fontSlider * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                            }
                            Slider(
                                value = fontSlider,
                                onValueChange = { fontSlider = it },
                                onValueChangeFinished = { viewModel.setFontScale(fontSlider) },
                                valueRange = 0.85f..1.35f,
                                steps = 4
                            )
                        }
                        SettingsDivider()
                        SettingsRow(
                            title = "System Dark Mode",
                            subtitle = if (d.darkMode) "Dark" else "Light",
                            icon = Icons.Rounded.DarkMode,
                            iconTint = IconIndigo,
                            trailing = {
                                Switch(
                                    checked = d.darkMode,
                                    onCheckedChange = { viewModel.setSystemDarkMode(it) }
                                )
                            }
                        )
                        SettingsDivider()
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("ASettings App Theme", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = userPrefs.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                    )
                                }
                            }
                        }
                        SettingsDivider()
                        SettingsRow(
                            title = "Material You Dynamic Color",
                            subtitle = "Adapt palette from wallpaper (Android 12+)",
                            icon = Icons.Rounded.Palette,
                            iconTint = IconTeal,
                            trailing = {
                                Switch(
                                    checked = userPrefs.dynamicColor,
                                    onCheckedChange = { viewModel.setDynamicColor(it) }
                                )
                            }
                        )
                    }
                }

                // SOUND
                item { SettingsSectionHeader("Sound & Do Not Disturb") }
                item {
                    SettingsGroupCard {
                        VolumeSliderRow("Media volume", d.mediaVolume, d.mediaMax) {
                            viewModel.setStreamVolume(AudioManager.STREAM_MUSIC, it)
                        }
                        SettingsDivider()
                        VolumeSliderRow("Ring volume", d.ringVolume, d.ringMax) {
                            viewModel.setStreamVolume(AudioManager.STREAM_RING, it)
                        }
                        SettingsDivider()
                        VolumeSliderRow("Notification volume", d.notifVolume, d.notifMax) {
                            viewModel.setStreamVolume(AudioManager.STREAM_NOTIFICATION, it)
                        }
                        SettingsDivider()
                        VolumeSliderRow("Alarm volume", d.alarmVolume, d.alarmMax) {
                            viewModel.setStreamVolume(AudioManager.STREAM_ALARM, it)
                        }
                        SettingsDivider()
                        SettingsRow(
                            title = "Phone ringtone",
                            subtitle = d.ringtoneTitle,
                            icon = Icons.Rounded.MusicNote,
                            iconTint = IconPurple,
                            showChevron = true,
                            onClick = {
                                PermissionInspector.safeStartActivity(
                                    context,
                                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                )
                            }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Do Not Disturb",
                            subtitle = if (d.dndEnabled) "Priority only" else "Off",
                            icon = Icons.Rounded.DoNotDisturbOn,
                            iconTint = IconIndigo,
                            trailing = {
                                Switch(
                                    checked = d.dndEnabled,
                                    onCheckedChange = { viewModel.setDndEnabled(it) }
                                )
                            }
                        )
                    }
                }

                // BATTERY
                item { SettingsSectionHeader("Battery") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = "${d.batteryLevel}% • ${if (d.batteryCharging) "Charging" else "Discharging"}",
                            subtitle = "Health: ${d.batteryHealth} • ${String.format("%.1f", d.batteryTempC)}°C • ${d.batteryVoltageMv} mV",
                            icon = Icons.Rounded.BatteryChargingFull,
                            iconTint = IconGreen
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Battery Saver",
                            subtitle = if (d.batterySaver) "Enabled" else "Off",
                            icon = Icons.Rounded.BatterySaver,
                            iconTint = IconOrange,
                            trailing = {
                                Switch(
                                    checked = d.batterySaver,
                                    onCheckedChange = { viewModel.setBatterySaver(it) }
                                )
                            }
                        )
                    }
                }

                // STORAGE, RAM & CPU
                item { SettingsSectionHeader("Storage, Memory & CPU") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = "Internal Storage",
                            subtitle = "${formatBytes(d.storageUsedBytes)} used of ${formatBytes(d.storageTotalBytes)}",
                            icon = Icons.Rounded.Storage,
                            iconTint = IconOrange,
                            showChevron = true,
                            onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Memory (RAM)",
                            subtitle = "${formatBytes(d.ramUsedBytes)} used of ${formatBytes(d.ramTotalBytes)}",
                            icon = Icons.Rounded.Memory,
                            iconTint = IconPurple
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "CPU (${d.cpuCores} cores)",
                            subtitle = buildString {
                                append(d.cpuModel.ifBlank { "ARM Processor" })
                                if (d.cpuFreqMhz.isNotEmpty()) {
                                    append("\nClocks: ")
                                    append(d.cpuFreqMhz.joinToString(" / ") { "${it}MHz" })
                                }
                            },
                            icon = Icons.Rounded.Speed,
                            iconTint = IconCyan
                        )
                    }
                }

                // RUNNING PROCESSES
                item { SettingsSectionHeader("Top Running Processes (${state.processes.size})") }
                item {
                    SettingsGroupCard {
                        if (state.processes.isEmpty()) {
                            SettingsRow(
                                title = "No process metrics available",
                                subtitle = "Grant Magisk root for full process list",
                                icon = Icons.Rounded.Memory,
                                iconTint = IconSlate
                            )
                        } else {
                            state.processes.take(10).forEachIndexed { idx, proc ->
                                SettingsRow(
                                    title = proc.name,
                                    subtitle = "PID ${proc.pid}" + if (proc.rssKb > 0) " • ${formatBytes(proc.rssKb * 1024L)} RSS" else "",
                                    icon = Icons.Rounded.Memory,
                                    iconTint = IconTeal
                                )
                                if (idx < minOf(9, state.processes.lastIndex)) SettingsDivider()
                            }
                        }
                    }
                }

                // SYSTEM & ABOUT PHONE
                item { SettingsSectionHeader("System & About Phone") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = "Date & time",
                            subtitle = d.dateTimeSummary + if (d.autoTime) " • Auto" else "",
                            icon = Icons.Rounded.Schedule,
                            iconTint = IconBlue,
                            showChevron = true,
                            onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_DATE_SETTINGS) }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Language",
                            subtitle = d.languageSummary,
                            icon = Icons.Rounded.Language,
                            iconTint = IconGreen,
                            showChevron = true,
                            onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_LOCALE_SETTINGS) }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Keyboard & input",
                            subtitle = d.keyboardSummary,
                            icon = Icons.Rounded.Keyboard,
                            iconTint = IconIndigo,
                            showChevron = true,
                            onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_INPUT_METHOD_SETTINGS) }
                        )
                        SettingsDivider()
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("About Phone", style = MaterialTheme.typography.titleMedium)
                            DetailMonoLine("Device", "${d.manufacturer} ${d.deviceModel}")
                            DetailMonoLine("Android", "${d.androidVersion} (API ${d.apiLevel})")
                            DetailMonoLine("Build", d.buildNumber)
                            DetailMonoLine("Kernel", d.kernelVersion)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeSliderRow(
    title: String,
    current: Int,
    max: Int,
    onChange: (Int) -> Unit
) {
    var pos by remember(current) { mutableFloatStateOf(current.toFloat()) }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text("${pos.toInt()} / $max", style = MaterialTheme.typography.labelSmall)
        }
        Slider(
            value = pos,
            onValueChange = { pos = it },
            onValueChangeFinished = { onChange(pos.toInt()) },
            valueRange = 0f..max.coerceAtLeast(1).toFloat()
        )
    }
}
