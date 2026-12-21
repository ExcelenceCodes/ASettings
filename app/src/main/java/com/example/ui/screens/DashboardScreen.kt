package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.formatSpeed
import com.example.ui.ASettingsViewModel
import com.example.ui.Routes
import com.example.ui.components.PixelSettingsScaffold
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsGroupCard
import com.example.ui.components.SettingsRow
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.StatusBannerCard
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconCyan
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconIndigo
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconPurple
import com.example.ui.theme.IconSlate
import com.example.ui.theme.IconTeal

@Composable
fun DashboardScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigate: (String) -> Unit
) {
    val summary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val setupStatus by viewModel.setupStatus.collectAsStateWithLifecycle()

    PixelSettingsScaffold(
        title = "Settings",
        snackbarHostState = snackbarHostState
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Classic Pixel pill search bar
            item {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .clickable { onNavigate(Routes.SEARCH) }
                            .testTag("dashboard_search_bar"),
                        shape = RoundedCornerShape(32.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Search settings",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Root status banner if unavailable
            if (setupStatus.rootGranted == false) {
                item {
                    StatusBannerCard(
                        title = "Root unavailable",
                        message = "Running without Magisk root. Standard controls work normally; privileged toggles will offer system screens.",
                        isWarning = false,
                        actionLabel = "Setup",
                        onAction = { onNavigate(Routes.SETUP) }
                    )
                }
            }

            // Quick toggles grid (2x2 tiles)
            item {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QuickToggleTile(
                                title = "Wi-Fi",
                                status = summary.wifiStatusText,
                                icon = Icons.Rounded.Wifi,
                                active = summary.wifiEnabled,
                                testTag = "quick_toggle_wifi",
                                modifier = Modifier.weight(1f),
                                onToggle = { viewModel.toggleWifi(!summary.wifiEnabled) },
                                onOpenDetail = { onNavigate(Routes.WIFI) }
                            )
                            QuickToggleTile(
                                title = "Bluetooth",
                                status = summary.bluetoothStatusText,
                                icon = Icons.Rounded.Bluetooth,
                                active = summary.bluetoothEnabled,
                                testTag = "quick_toggle_bluetooth",
                                modifier = Modifier.weight(1f),
                                onToggle = { viewModel.toggleBluetooth(!summary.bluetoothEnabled) },
                                onOpenDetail = { onNavigate(Routes.BLUETOOTH) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QuickToggleTile(
                                title = "Mobile data",
                                status = summary.mobileDataStatusText,
                                icon = Icons.Rounded.CellTower,
                                active = summary.mobileDataEnabled,
                                testTag = "quick_toggle_mobile",
                                modifier = Modifier.weight(1f),
                                onToggle = { viewModel.toggleMobileData(!summary.mobileDataEnabled) },
                                onOpenDetail = { onNavigate(Routes.MOBILE_VPN) }
                            )
                            QuickToggleTile(
                                title = "Hotspot",
                                status = summary.hotspotStatusText,
                                icon = Icons.Rounded.WifiTethering,
                                active = summary.hotspotEnabled,
                                testTag = "quick_toggle_hotspot",
                                modifier = Modifier.weight(1f),
                                onToggle = { viewModel.toggleHotspotQuick(!summary.hotspotEnabled) },
                                onOpenDetail = { onNavigate(Routes.HOTSPOT) }
                            )
                        }
                    }
                }
            }

            // Live Telemetry Strip: Battery, Storage, Memory, Speed
            item {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { onNavigate(Routes.DEVICE) }
                            .testTag("dashboard_telemetry_card"),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TelemetryChip(
                                    icon = if (summary.batteryCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                    tint = IconGreen,
                                    label = "Battery",
                                    value = "${summary.batteryLevel}%" + if (summary.batteryCharging) " • Charging" else "",
                                    modifier = Modifier.weight(1f)
                                )
                                TelemetryChip(
                                    icon = Icons.Rounded.NetworkCheck,
                                    tint = IconCyan,
                                    label = "Net Speed",
                                    value = "↓ ${formatSpeed(summary.downloadBps)}  ↑ ${formatSpeed(summary.uploadBps)}",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TelemetryChip(
                                    icon = Icons.Rounded.Storage,
                                    tint = IconOrange,
                                    label = "Storage",
                                    value = summary.storageSummary,
                                    modifier = Modifier.weight(1f)
                                )
                                TelemetryChip(
                                    icon = Icons.Rounded.Memory,
                                    tint = IconPurple,
                                    label = "Memory",
                                    value = summary.ramSummary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Category Group 1: Network & Connections
            item { SettingsSectionHeader("Network & Connections") }
            item {
                SettingsGroupCard {
                    SettingsRow(
                        title = "Wi-Fi",
                        subtitle = summary.wifiStatusText,
                        icon = Icons.Rounded.Wifi,
                        iconTint = IconBlue,
                        testTag = "row_wifi",
                        trailing = {
                            Switch(
                                checked = summary.wifiEnabled,
                                onCheckedChange = { viewModel.toggleWifi(it) }
                            )
                        },
                        onClick = { onNavigate(Routes.WIFI) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Bluetooth",
                        subtitle = summary.bluetoothStatusText,
                        icon = Icons.Rounded.Bluetooth,
                        iconTint = IconIndigo,
                        testTag = "row_bluetooth",
                        trailing = {
                            Switch(
                                checked = summary.bluetoothEnabled,
                                onCheckedChange = { viewModel.toggleBluetooth(it) }
                            )
                        },
                        onClick = { onNavigate(Routes.BLUETOOTH) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Hotspot & tethering",
                        subtitle = summary.hotspotStatusText,
                        icon = Icons.Rounded.WifiTethering,
                        iconTint = IconTeal,
                        showChevron = true,
                        testTag = "row_hotspot",
                        onClick = { onNavigate(Routes.HOTSPOT) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Mobile network & VPN",
                        subtitle = "Data: ${summary.mobileDataStatusText} • VPN: ${summary.vpnStatusText}",
                        icon = Icons.Rounded.VpnKey,
                        iconTint = IconCyan,
                        showChevron = true,
                        testTag = "row_mobile_vpn",
                        onClick = { onNavigate(Routes.MOBILE_VPN) }
                    )
                }
            }

            // Category Group 2: Apps & Privacy
            item { SettingsSectionHeader("Apps & Privacy") }
            item {
                SettingsGroupCard {
                    SettingsRow(
                        title = "Apps",
                        subtitle = "User & system apps, storage, force stop, disable",
                        icon = Icons.Rounded.Apps,
                        iconTint = IconOrange,
                        showChevron = true,
                        testTag = "row_apps",
                        onClick = { onNavigate(Routes.APPS) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Permissions & AppOps",
                        subtitle = "Camera, mic, location, background activity",
                        icon = Icons.Rounded.PrivacyTip,
                        iconTint = IconGreen,
                        showChevron = true,
                        testTag = "row_permissions",
                        onClick = { onNavigate(Routes.PERMISSIONS) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Security & screen",
                        subtitle = "Timeout, lock screen, biometrics, patch, admins",
                        icon = Icons.Rounded.Security,
                        iconTint = IconPurple,
                        showChevron = true,
                        testTag = "row_security",
                        onClick = { onNavigate(Routes.SECURITY) }
                    )
                }
            }

            // Category Group 3: Device & Quick Access
            item { SettingsSectionHeader("Device & Quick Access") }
            item {
                SettingsGroupCard {
                    SettingsRow(
                        title = "Device & system",
                        subtitle = "Display, sound, battery ${summary.batteryLevel}%, CPU, processes, about",
                        icon = Icons.Rounded.PhonelinkSetup,
                        iconTint = IconBlue,
                        showChevron = true,
                        testTag = "row_device",
                        onClick = { onNavigate(Routes.DEVICE) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Widgets & quick access",
                        subtitle = "Glance widgets, Quick Settings tiles, panels",
                        icon = Icons.Rounded.Widgets,
                        iconTint = IconTeal,
                        showChevron = true,
                        testTag = "row_quick_access",
                        onClick = { onNavigate(Routes.QUICK_ACCESS) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Setup, permissions & Magisk root",
                        subtitle = when (setupStatus.rootGranted) {
                            true -> "Root granted • Check permissions"
                            false -> "Root unavailable • Tap to inspect"
                            null -> "Checking root…"
                        },
                        icon = Icons.Rounded.AdminPanelSettings,
                        iconTint = IconSlate,
                        showChevron = true,
                        testTag = "row_setup",
                        onClick = { onNavigate(Routes.SETUP) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickToggleTile(
    title: String,
    status: String,
    icon: ImageVector,
    active: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val bg = if (active) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerLow
    val fg = if (active) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenDetail)
            .testTag(testTag),
        shape = RoundedCornerShape(24.dp),
        color = bg,
        tonalElevation = if (active) 0.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = "Toggle $title",
                    tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
