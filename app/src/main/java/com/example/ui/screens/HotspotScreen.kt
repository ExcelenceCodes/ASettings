package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.data.HotspotClient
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
import com.example.ui.components.StatusBannerCard
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconRed
import com.example.ui.theme.IconTeal

@Composable
fun HotspotScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.hotspotState.collectAsStateWithLifecycle()
    val setup by viewModel.setupStatus.collectAsStateWithLifecycle()

    var ssid by remember(state.status.ssid) { mutableStateOf(state.status.ssid) }
    var password by remember { mutableStateOf("") }
    var security by remember(state.status.security) { mutableStateOf(state.status.security) }
    var band by remember(state.status.band) { mutableStateOf(state.status.band) }
    var hidden by remember(state.status.hidden) { mutableStateOf(state.status.hidden) }
    var clientLimit by remember(state.status.clientLimit) { mutableFloatStateOf(state.status.clientLimit.toFloat()) }
    var autoOffMin by remember(state.status.autoOffMinutes) { mutableFloatStateOf(state.status.autoOffMinutes.toFloat()) }
    var blockConfirmClient by remember { mutableStateOf<HotspotClient?>(null) }

    LaunchedEffect(Unit) { viewModel.refreshHotspot() }

    PixelSettingsScaffold(
        title = "Hotspot",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = { viewModel.refreshHotspot() },
                modifier = Modifier.testTag("hotspot_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh hotspot")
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
            item {
                MasterSwitchCard(
                    title = "Wi-Fi Hotspot",
                    checked = state.status.enabled,
                    testTag = "hotspot_master_switch",
                    onCheckedChange = { enable ->
                        viewModel.saveAndToggleHotspot(
                            enabled = enable,
                            ssid = ssid,
                            password = password.takeIf { it.isNotEmpty() },
                            security = security,
                            band = band,
                            hidden = hidden,
                            clientLimit = clientLimit.toInt(),
                            autoOffMinutes = autoOffMin.toInt()
                        )
                    }
                )
            }

            if (setup.rootGranted == false) {
                item {
                    StatusBannerCard(
                        title = "Root needed for direct Hotspot control",
                        message = "Without Magisk root, Android/Samsung restricts programmatic hotspot start and iptables client blocking.",
                        actionLabel = "System",
                        onAction = { PermissionInspector.openSystemAction(context, Settings.ACTION_WIRELESS_SETTINGS) }
                    )
                }
            }

            item { SettingsSectionHeader("Configuration") }
            item {
                SettingsGroupCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = ssid,
                            onValueChange = { ssid = it },
                            label = { Text("Hotspot Name (SSID)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        if (security != "open") {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Hotspot Password (8–63 chars, kept in RAM only)") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                        Text("Security", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("wpa2" to "WPA2", "wpa3" to "WPA3", "open" to "Open").forEach { (key, label) ->
                                FilterChip(
                                    selected = security == key,
                                    onClick = { security = key },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text("AP Band", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = band == "2", onClick = { band = "2" }, label = { Text("2.4 GHz") })
                            FilterChip(selected = band == "5", onClick = { band = "5" }, label = { Text("5 GHz") })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Hidden network", style = MaterialTheme.typography.titleMedium)
                            Switch(checked = hidden, onCheckedChange = { hidden = it })
                        }

                        Column {
                            Text("Max connected clients: ${clientLimit.toInt()}", style = MaterialTheme.typography.bodyMedium)
                            Slider(value = clientLimit, onValueChange = { clientLimit = it }, valueRange = 1f..12f, steps = 10)
                        }

                        Column {
                            val label = if (autoOffMin.toInt() == 0) "Never" else "${autoOffMin.toInt()} min"
                            Text("Auto-off timer (when idle): $label", style = MaterialTheme.typography.bodyMedium)
                            Slider(value = autoOffMin, onValueChange = { autoOffMin = it }, valueRange = 0f..60f, steps = 11)
                        }

                        Button(
                            onClick = {
                                viewModel.saveAndToggleHotspot(
                                    enabled = state.status.enabled,
                                    ssid = ssid,
                                    password = password.takeIf { it.isNotEmpty() },
                                    security = security,
                                    band = band,
                                    hidden = hidden,
                                    clientLimit = clientLimit.toInt(),
                                    autoOffMinutes = autoOffMin.toInt()
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("hotspot_apply_button")
                        ) {
                            Text(if (state.status.enabled) "Apply & Restart Hotspot" else "Save Configuration")
                        }
                    }
                }
            }

            item { SettingsSectionHeader("Session & Internet Verification") }
            item {
                SettingsGroupCard {
                    SettingsRow(
                        title = "Session Data Used",
                        subtitle = formatBytes(state.status.sessionBytesUsed),
                        icon = Icons.Rounded.WifiTethering,
                        iconTint = IconTeal
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Verify Clients Get Internet",
                        subtitle = when {
                            state.verifyingInternet -> "Checking upstream connectivity & IPv4 forwarding…"
                            state.status.internetVerified == true && state.status.forwardingEnabled == true ->
                                "Verified: Upstream OK & kernel IPv4 forwarding enabled"
                            state.status.internetVerified == true ->
                                "Upstream OK • IPv4 forwarding inactive or requires root"
                            state.status.internetVerified == false ->
                                "No upstream internet detected"
                            else -> "Tap to verify upstream route and NAT forwarding"
                        },
                        icon = Icons.Rounded.NetworkCheck,
                        iconTint = if (state.status.internetVerified == true) IconGreen else IconBlue,
                        trailing = {
                            if (state.verifyingInternet) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        },
                        testTag = "hotspot_verify_internet_row",
                        onClick = { viewModel.verifyHotspotInternet() }
                    )
                }
            }

            item { SettingsSectionHeader("Connected Clients (${state.status.clients.size})") }
            if (state.status.clients.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Devices,
                        title = "No hotspot clients detected",
                        subtitle = "Connected devices appear here from the kernel ARP/neighbor table when hotspot is active."
                    )
                }
            } else {
                item {
                    SettingsGroupCard {
                        state.status.clients.forEachIndexed { idx, client ->
                            SettingsRow(
                                title = client.ipAddress,
                                subtitle = "${client.macAddress} • ${client.iface} • ${client.state}" +
                                    if (client.isBlocked) " • BLOCKED" else "",
                                icon = if (client.isBlocked) Icons.Rounded.Block else Icons.Rounded.Devices,
                                iconTint = if (client.isBlocked) IconRed else IconOrange,
                                trailing = {
                                    IconButton(onClick = { blockConfirmClient = client }) {
                                        Icon(
                                            imageVector = if (client.isBlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                            contentDescription = if (client.isBlocked) "Unblock client" else "Block client"
                                        )
                                    }
                                }
                            )
                            if (idx < state.status.clients.lastIndex) SettingsDivider()
                        }
                    }
                }
            }
        }
    }

    blockConfirmClient?.let { client ->
        ConfirmActionDialog(
            title = if (client.isBlocked) "Unblock ${client.ipAddress}?" else "Block ${client.ipAddress}?",
            message = if (client.isBlocked) {
                "Allow traffic again for MAC ${client.macAddress}."
            } else {
                "Drop forwarded packets from MAC ${client.macAddress} via iptables?"
            },
            confirmLabel = if (client.isBlocked) "Unblock" else "Block",
            isDestructive = !client.isBlocked,
            onConfirm = {
                viewModel.toggleHotspotClientBlock(client.macAddress, !client.isBlocked)
                blockConfirmClient = null
            },
            onDismiss = { blockConfirmClient = null }
        )
    }
}
