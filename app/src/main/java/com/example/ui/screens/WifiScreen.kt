package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.core.QrCodeGenerator
import com.example.data.SavedWifiNetwork
import com.example.data.WifiNetworkItem
import com.example.data.WifiSecurity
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
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconTeal

@Composable
fun WifiScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.wifiState.collectAsStateWithLifecycle()
    val setup by viewModel.setupStatus.collectAsStateWithLifecycle()

    var connectTarget by remember { mutableStateOf<WifiNetworkItem?>(null) }
    var showAddManual by remember { mutableStateOf(false) }
    var showStaticIpDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var forgetTarget by remember { mutableStateOf<SavedWifiNetwork?>(null) }
    var editSavedTarget by remember { mutableStateOf<SavedWifiNetwork?>(null) }

    LaunchedEffect(Unit) { viewModel.refreshWifi() }

    PixelSettingsScaffold(
        title = "Wi-Fi",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (state.scanning) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                IconButton(
                    onClick = { viewModel.scanWifi() },
                    modifier = Modifier.testTag("wifi_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan Wi-Fi")
                }
            }
            IconButton(
                onClick = { showAddManual = true },
                modifier = Modifier.testTag("wifi_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Wi-Fi network")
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
                    title = "Use Wi-Fi",
                    checked = state.enabled,
                    testTag = "wifi_master_switch",
                    onCheckedChange = { viewModel.toggleWifi(it) }
                )
            }

            if (!setup.locationGranted && !setup.nearbyWifiGranted) {
                item {
                    StatusBannerCard(
                        title = "Location / Nearby Wi-Fi permission needed",
                        message = "Grant Location or Nearby Wi-Fi Devices to see nearby scan results and SSID.",
                        actionLabel = "System",
                        onAction = { PermissionInspector.openSystemAction(context, Settings.ACTION_WIFI_SETTINGS) }
                    )
                }
            }

            if (state.isLoading) {
                item { SkeletonLoadingGroup(rows = 4) }
            } else if (!state.enabled) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.WifiOff,
                        title = "Wi-Fi is turned off",
                        subtitle = "Turn on Wi-Fi above to scan and connect to nearby networks.",
                        actionLabel = "System Wi-Fi",
                        onAction = { PermissionInspector.openSystemAction(context, Settings.ACTION_WIFI_SETTINGS) }
                    )
                }
            } else {
                // Active connection details card
                if (state.details.ssid.isNotBlank() || state.details.ipAddress.isNotBlank()) {
                    item { SettingsSectionHeader("Connected Network") }
                    item {
                        SettingsGroupCard {
                            val d = state.details
                            SettingsRow(
                                title = d.ssid.ifBlank { "Connected Wi-Fi" },
                                subtitle = buildString {
                                    append(if (d.hasInternet) "Connected • Internet OK" else "Connected • No internet")
                                    if (d.linkSpeedMbps > 0) append(" • ${d.linkSpeedMbps} Mbps")
                                    if (d.frequencyMhz > 0) append(" • ${d.frequencyMhz} MHz")
                                },
                                icon = Icons.Rounded.Wifi,
                                iconTint = if (d.hasInternet) IconGreen else IconOrange,
                                trailing = {
                                    IconButton(
                                        onClick = { showQrDialog = true },
                                        modifier = Modifier.testTag("wifi_qr_share_button")
                                    ) {
                                        Icon(Icons.Rounded.QrCode2, contentDescription = "Share Wi-Fi QR")
                                    }
                                }
                            )
                            SettingsDivider()
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DetailMonoLine("IP Address", d.ipAddress.ifBlank { "—" })
                                DetailMonoLine("Gateway", d.gateway.ifBlank { "—" })
                                DetailMonoLine("DNS", d.dnsServers.joinToString(", ").ifBlank { "—" })
                                DetailMonoLine("MAC", d.macAddress.ifBlank { "—" })
                                DetailMonoLine("Signal", "${d.rssi} dBm")
                                DetailMonoLine("HTTP Proxy", d.httpProxy.ifBlank { "None" })
                            }
                            SettingsDivider()
                            SettingsRow(
                                title = "Static IP & HTTP Proxy",
                                subtitle = "Configure static IPv4, gateway, DNS, or global proxy",
                                icon = Icons.Rounded.SettingsEthernet,
                                iconTint = IconCyan,
                                showChevron = true,
                                testTag = "wifi_static_ip_row",
                                onClick = { showStaticIpDialog = true }
                            )
                        }
                    }
                }

                // Nearby networks
                item { SettingsSectionHeader("Available Networks (${state.scanResults.size})") }
                if (state.scanResults.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Wifi,
                            title = "No networks found yet",
                            subtitle = "Tap Scan to search nearby 2.4 GHz and 5 GHz access points.",
                            actionLabel = "Scan Now",
                            onAction = { viewModel.scanWifi() }
                        )
                    }
                } else {
                    item {
                        SettingsGroupCard {
                            state.scanResults.forEachIndexed { idx, net ->
                                SettingsRow(
                                    title = net.ssid,
                                    subtitle = "${net.security.label} • ${net.bandLabel} • ${net.rssi} dBm" +
                                        if (net.isConnected) " • Connected" else "",
                                    icon = if (net.security == WifiSecurity.OPEN) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                    iconTint = if (net.isConnected) IconGreen else IconBlue,
                                    testTag = "wifi_net_${net.ssid}",
                                    onClick = { connectTarget = net }
                                )
                                if (idx < state.scanResults.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }

                // Saved networks (Root)
                item { SettingsSectionHeader("Saved Networks (${state.savedNetworks.size})") }
                if (state.savedNetworks.isEmpty()) {
                    item {
                        SettingsGroupCard {
                            SettingsRow(
                                title = if (setup.rootGranted == true) "No saved networks reported" else "Requires Magisk root",
                                subtitle = "Open system Wi-Fi saved networks if root is unavailable.",
                                icon = Icons.Rounded.Wifi,
                                iconTint = IconTeal,
                                showChevron = true,
                                onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_WIFI_SETTINGS) }
                            )
                        }
                    }
                } else {
                    item {
                        SettingsGroupCard {
                            state.savedNetworks.forEachIndexed { idx, saved ->
                                SettingsRow(
                                    title = saved.ssid,
                                    subtitle = "ID #${saved.networkId} • ${saved.security}",
                                    icon = Icons.Rounded.Wifi,
                                    iconTint = IconTeal,
                                    trailing = {
                                        Row {
                                            IconButton(onClick = { editSavedTarget = saved }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit saved network")
                                            }
                                            IconButton(onClick = { forgetTarget = saved }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Forget network")
                                            }
                                        }
                                    },
                                    onClick = { viewModel.connectSavedWifi(saved.networkId) }
                                )
                                if (idx < state.savedNetworks.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    // Connect to scanned network dialog
    connectTarget?.let { target ->
        WifiConnectDialog(
            initialSsid = target.ssid,
            initialSecurity = target.security,
            allowEditSsid = false,
            onDismiss = { connectTarget = null },
            onConnect = { ssid, sec, pass, hidden ->
                connectTarget = null
                viewModel.connectWifi(ssid, sec, pass, hidden)
            }
        )
    }

    // Add network manually dialog
    if (showAddManual) {
        WifiConnectDialog(
            initialSsid = "",
            initialSecurity = WifiSecurity.WPA2,
            allowEditSsid = true,
            onDismiss = { showAddManual = false },
            onConnect = { ssid, sec, pass, hidden ->
                showAddManual = false
                viewModel.connectWifi(ssid, sec, pass, hidden)
            }
        )
    }

    // Edit saved network (auto-connect toggle & reconnect)
    editSavedTarget?.let { saved ->
        var autoJoin by remember(saved) { mutableStateOf(saved.autoJoin) }
        AlertDialog(
            onDismissRequest = { editSavedTarget = null },
            title = { Text(saved.ssid) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Network ID #${saved.networkId} (${saved.security})", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Auto-connect", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = autoJoin, onCheckedChange = { autoJoin = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setWifiAutoJoin(saved.networkId, autoJoin)
                    editSavedTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editSavedTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Forget saved network confirm dialog
    forgetTarget?.let { saved ->
        ConfirmActionDialog(
            title = "Forget ${saved.ssid}?",
            message = "This removes the saved credentials for ${saved.ssid} from the device.",
            confirmLabel = "Forget",
            onConfirm = {
                viewModel.forgetSavedWifi(saved.networkId)
                forgetTarget = null
            },
            onDismiss = { forgetTarget = null }
        )
    }

    // Static IP & Proxy dialog
    if (showStaticIpDialog) {
        var ipCidr by remember { mutableStateOf(state.details.ipAddress.ifBlank { "192.168.1.50/24" }) }
        var gateway by remember { mutableStateOf(state.details.gateway.ifBlank { "192.168.1.1" }) }
        var dns by remember { mutableStateOf(state.details.dnsServers.firstOrNull() ?: "1.1.1.1") }
        var proxy by remember { mutableStateOf(state.details.httpProxy) }
        AlertDialog(
            onDismissRequest = { showStaticIpDialog = false },
            title = { Text("Static IP & Proxy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ipCidr, onValueChange = { ipCidr = it }, label = { Text("IPv4 / Prefix (e.g. 192.168.1.50/24)") }, singleLine = true)
                    OutlinedTextField(value = gateway, onValueChange = { gateway = it }, label = { Text("Gateway") }, singleLine = true)
                    OutlinedTextField(value = dns, onValueChange = { dns = it }, label = { Text("DNS Server") }, singleLine = true)
                    OutlinedTextField(value = proxy, onValueChange = { proxy = it }, label = { Text("HTTP Proxy (host:port, blank = none)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.applyStaticIpAndProxy(ipCidr, gateway, dns, proxy)
                    showStaticIpDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showStaticIpDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Wi-Fi QR share dialog (local only; never logs or uploads password)
    if (showQrDialog) {
        var qrPass by remember { mutableStateOf("") }
        var qrSec by remember { mutableStateOf(WifiSecurity.WPA2) }
        val ssid = state.details.ssid.ifBlank { "MyWiFi" }
        val payload = remember(ssid, qrSec, qrPass) {
            QrCodeGenerator.buildWifiPayload(ssid, qrSec.cmdArg, qrPass, hidden = false)
        }
        val bitmap = remember(payload) { QrCodeGenerator.generateQrBitmap(payload, 420) }

        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = { Text("Share $ssid") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (bitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(210.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Wi-Fi QR code",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = qrPass,
                        onValueChange = { qrPass = it },
                        label = { Text("Passphrase (local only, never logged)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(WifiSecurity.OPEN, WifiSecurity.WPA2, WifiSecurity.WPA3).forEach { s ->
                            FilterChip(
                                selected = qrSec == s,
                                onClick = { qrSec = s },
                                label = { Text(s.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showQrDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun WifiConnectDialog(
    initialSsid: String,
    initialSecurity: WifiSecurity,
    allowEditSsid: Boolean,
    onDismiss: () -> Unit,
    onConnect: (String, WifiSecurity, String?, Boolean) -> Unit
) {
    var ssid by remember { mutableStateOf(initialSsid) }
    var security by remember { mutableStateOf(initialSecurity) }
    var password by remember { mutableStateOf("") }
    var hidden by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (allowEditSsid) "Add Wi-Fi network" else "Connect to $initialSsid") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (allowEditSsid) {
                    OutlinedTextField(
                        value = ssid,
                        onValueChange = { ssid = it },
                        label = { Text("Network SSID") },
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WifiSecurity.entries.forEach { sec ->
                        FilterChip(
                            selected = security == sec,
                            onClick = { security = sec },
                            label = { Text(sec.label) }
                        )
                    }
                }
                if (security == WifiSecurity.WPA2 || security == WifiSecurity.WPA3) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
                if (allowEditSsid) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = hidden, onCheckedChange = { hidden = it })
                        Text("Hidden network")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConnect(ssid.trim(), security, password.takeIf { it.isNotEmpty() }, hidden) },
                enabled = ssid.isNotBlank() && (security == WifiSecurity.OPEN || security == WifiSecurity.OWE || password.length >= 8)
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DetailMonoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
