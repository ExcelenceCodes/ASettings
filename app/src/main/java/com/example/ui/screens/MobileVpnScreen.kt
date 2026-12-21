package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.data.formatBytes
import com.example.ui.ASettingsViewModel
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MasterSwitchCard
import com.example.ui.components.PixelSettingsScaffold
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsGroupCard
import com.example.ui.components.SettingsRow
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.SkeletonLoadingGroup
import com.example.ui.components.StatusBannerCard
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconCyan
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconIndigo
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconPurple
import com.example.ui.theme.IconRed
import com.example.ui.theme.IconTeal

@Composable
fun MobileVpnScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.mobileVpnState.collectAsStateWithLifecycle()
    val setup by viewModel.setupStatus.collectAsStateWithLifecycle()
    var confirmRemoveAllVpn by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshMobileVpn() }

    PixelSettingsScaffold(
        title = "Mobile & VPN",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = { viewModel.refreshMobileVpn() },
                modifier = Modifier.testTag("mobile_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh mobile and VPN")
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
                item { SkeletonLoadingGroup(rows = 5) }
            } else {
                val m = state.mobile
                item {
                    MasterSwitchCard(
                        title = "Mobile Data",
                        checked = m.dataEnabled,
                        testTag = "mobile_data_master_switch",
                        onCheckedChange = { viewModel.toggleMobileData(it) }
                    )
                }

                item { SettingsSectionHeader("Cellular & SIM") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = "Airplane mode",
                            subtitle = if (m.airplaneMode) "On — Radios disabled" else "Off",
                            icon = Icons.Rounded.AirplanemodeActive,
                            iconTint = IconOrange,
                            trailing = {
                                Switch(
                                    checked = m.airplaneMode,
                                    onCheckedChange = { viewModel.setAirplaneMode(it) }
                                )
                            }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "SIM & Carrier",
                            subtitle = "${m.operatorName} • SIM: ${m.simState}",
                            icon = Icons.Rounded.SimCard,
                            iconTint = IconBlue
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Network & Signal",
                            subtitle = buildString {
                                append(m.networkType)
                                m.signalStrengthDbm?.let { append(" • $it dBm (level ${m.signalLevel}/4)") }
                                if (m.isRoaming) append(" • Roaming")
                            },
                            icon = Icons.Rounded.CellTower,
                            iconTint = IconTeal
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Access Point Name (APN)",
                            subtitle = if (m.activeApn.isNotBlank()) "${m.activeApn} (${m.apnSummary})"
                            else "Tap to open carrier APN settings",
                            icon = Icons.Rounded.SettingsInputAntenna,
                            iconTint = IconIndigo,
                            showChevron = true,
                            onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_APN_SETTINGS) }
                        )
                    }
                }

                // VPN section
                val vpn = state.vpn
                item { SettingsSectionHeader("VPN") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = if (vpn.isActive) "VPN Active" else "VPN Disconnected",
                            subtitle = buildString {
                                if (vpn.isActive && vpn.interfaceName.isNotBlank()) append("Interface: ${vpn.interfaceName}")
                                else append("No active tunnel detected")
                                if (vpn.alwaysOnPackage.isNotBlank()) append(" • Always-on: ${vpn.alwaysOnPackage}")
                            },
                            icon = Icons.Rounded.VpnLock,
                            iconTint = if (vpn.isActive) IconGreen else IconCyan,
                            trailing = {
                                FilledTonalButton(
                                    onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_VPN_SETTINGS) },
                                    modifier = Modifier.testTag("open_system_vpn_button")
                                ) {
                                    Text("Profiles")
                                }
                            }
                        )
                        if (vpn.savedProfiles.isNotEmpty()) {
                            SettingsDivider()
                            SettingsRow(
                                title = "Saved Built-in VPN Profiles (${vpn.savedProfiles.size})",
                                subtitle = vpn.savedProfiles.joinToString(", "),
                                icon = Icons.Rounded.VpnKey,
                                iconTint = IconTeal
                            )
                        }
                        if (vpn.alwaysOnPackage.isNotBlank()) {
                            SettingsDivider()
                            SettingsRow(
                                title = "Clear Always-on VPN",
                                subtitle = "Currently locked to ${vpn.alwaysOnPackage}",
                                icon = Icons.Rounded.VpnKey,
                                iconTint = IconOrange,
                                onClick = { viewModel.setAlwaysOnVpn(null) }
                            )
                        }
                        if (vpn.vpnApps.isNotEmpty()) {
                            vpn.vpnApps.forEach { app ->
                                SettingsDivider()
                                SettingsRow(
                                    title = app.label,
                                    subtitle = app.packageName,
                                    icon = Icons.Rounded.VpnKey,
                                    iconTint = IconPurple,
                                    trailing = {
                                        Row {
                                            FilledTonalButton(
                                                onClick = { viewModel.setAlwaysOnVpn(app.packageName) }
                                            ) {
                                                Text("Always-on")
                                            }
                                            IconButton(onClick = { viewModel.launchApp(app.packageName) }) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open ${app.label}")
                                            }
                                        }
                                    },
                                    onClick = { viewModel.launchApp(app.packageName) }
                                )
                            }
                        }
                        SettingsDivider()
                        SettingsRow(
                            title = "Remove all VPN profiles",
                            subtitle = "Deletes built-in VPN profiles, clears Always-on VPN & lockdown, stops active tunnels, and resets VPN app permissions",
                            icon = Icons.Rounded.DeleteForever,
                            iconTint = IconRed,
                            testTag = "remove_all_vpn_profiles_row",
                            onClick = { confirmRemoveAllVpn = true }
                        )
                    }
                }

                // Per-app Data Usage
                item { SettingsSectionHeader("App Data Usage (Last 30 Days)") }
                if (!setup.usageAccessGranted) {
                    item {
                        StatusBannerCard(
                            title = "Usage Access needed",
                            message = "Grant Usage Access to view per-app mobile and Wi-Fi data totals.",
                            actionLabel = "Fix",
                            onAction = { PermissionInspector.openUsageAccessSettings(context) }
                        )
                    }
                } else if (state.dataUsage.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.DataUsage,
                            title = "No data usage records",
                            subtitle = "Android has not recorded per-app traffic buckets yet."
                        )
                    }
                } else {
                    item {
                        SettingsGroupCard {
                            state.dataUsage.take(15).forEachIndexed { idx, entry ->
                                SettingsRow(
                                    title = entry.appName,
                                    subtitle = "↓ ${formatBytes(entry.rxBytes)}  ↑ ${formatBytes(entry.txBytes)}",
                                    icon = Icons.Rounded.DataUsage,
                                    iconTint = IconBlue,
                                    trailing = {
                                        Text(
                                            text = formatBytes(entry.totalBytes),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                )
                                if (idx < minOf(14, state.dataUsage.lastIndex)) SettingsDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmRemoveAllVpn) {
        ConfirmActionDialog(
            title = "Remove all VPN profiles?",
            message = "This will remove all built-in system VPN profiles, clear Always-on VPN and lockdown settings, disconnect active VPN tunnels, and reset VPN authorizations for installed VPN apps.",
            confirmLabel = "Remove All",
            isDestructive = true,
            onConfirm = {
                confirmRemoveAllVpn = false
                viewModel.removeAllVpnProfiles()
            },
            onDismiss = { confirmRemoveAllVpn = false }
        )
    }
}
