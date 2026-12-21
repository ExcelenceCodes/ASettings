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
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.data.BluetoothDeviceItem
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
import com.example.ui.theme.IconIndigo
import com.example.ui.theme.IconTeal

@Composable
fun BluetoothScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.btState.collectAsStateWithLifecycle()
    val setup by viewModel.setupStatus.collectAsStateWithLifecycle()

    var showRenamePhone by remember { mutableStateOf(false) }
    var selectedDevice by remember { mutableStateOf<BluetoothDeviceItem?>(null) }
    var pairTarget by remember { mutableStateOf<BluetoothDeviceItem?>(null) }
    var forgetTarget by remember { mutableStateOf<BluetoothDeviceItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.registerBluetoothReceiver()
        viewModel.refreshBluetooth()
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.unregisterBluetoothReceiver() }
    }

    PixelSettingsScaffold(
        title = "Bluetooth",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (state.scanning) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(end = 12.dp).size(20.dp),
                    strokeWidth = 2.dp
                )
            } else if (state.enabled) {
                IconButton(
                    onClick = { viewModel.startBluetoothScan() },
                    modifier = Modifier.testTag("bt_scan_button")
                ) {
                    Icon(Icons.Rounded.BluetoothSearching, contentDescription = "Scan Bluetooth")
                }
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
                    title = "Use Bluetooth",
                    checked = state.enabled,
                    testTag = "bt_master_switch",
                    onCheckedChange = { viewModel.toggleBluetooth(it) }
                )
            }

            if (!setup.bluetoothGranted) {
                item {
                    StatusBannerCard(
                        title = "Bluetooth permission required",
                        message = "Grant Nearby Devices (Bluetooth Scan & Connect) to view paired devices and discover nearby hardware.",
                        actionLabel = "System BT",
                        onAction = { PermissionInspector.openSystemAction(context, Settings.ACTION_BLUETOOTH_SETTINGS) }
                    )
                }
            }

            if (!state.enabled) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.BluetoothDisabled,
                        title = "Bluetooth is off",
                        subtitle = "Turn on Bluetooth to connect headphones, speakers, wearables, or keyboards.",
                        actionLabel = "System Bluetooth",
                        onAction = { PermissionInspector.openSystemAction(context, Settings.ACTION_BLUETOOTH_SETTINGS) }
                    )
                }
            } else {
                item { SettingsSectionHeader("This Device") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = "Device name",
                            subtitle = state.localName.ifBlank { "Unnamed phone" },
                            icon = Icons.Rounded.Smartphone,
                            iconTint = IconIndigo,
                            trailing = {
                                IconButton(onClick = { showRenamePhone = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename phone")
                                }
                            },
                            onClick = { showRenamePhone = true }
                        )
                    }
                }

                item { SettingsSectionHeader("Paired Devices (${state.bondedDevices.size})") }
                if (state.bondedDevices.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Headphones,
                            title = "No paired devices",
                            subtitle = "Tap the scan icon above to find and pair nearby devices.",
                            actionLabel = "Scan",
                            onAction = { viewModel.startBluetoothScan() }
                        )
                    }
                } else {
                    item {
                        SettingsGroupCard {
                            state.bondedDevices.forEachIndexed { idx, dev ->
                                SettingsRow(
                                    title = dev.name,
                                    subtitle = buildString {
                                        append(if (dev.connected) "Connected" else "Paired")
                                        append(" • ${dev.majorClassLabel} • ${dev.deviceTypeLabel}")
                                    },
                                    icon = Icons.Rounded.Bluetooth,
                                    iconTint = if (dev.connected) IconGreen else IconBlue,
                                    trailing = {
                                        Row {
                                            IconButton(
                                                onClick = {
                                                    viewModel.toggleBluetoothConnection(dev.address, !dev.connected)
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (dev.connected) Icons.Rounded.LinkOff else Icons.Rounded.Link,
                                                    contentDescription = if (dev.connected) "Disconnect" else "Connect"
                                                )
                                            }
                                            IconButton(onClick = { forgetTarget = dev }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Forget device")
                                            }
                                        }
                                    },
                                    onClick = { selectedDevice = dev }
                                )
                                if (idx < state.bondedDevices.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }

                item { SettingsSectionHeader("Available Nearby (${state.discoveredDevices.size})") }
                if (state.discoveredDevices.isEmpty()) {
                    item {
                        SettingsGroupCard {
                            SettingsRow(
                                title = if (state.scanning) "Searching for nearby devices…" else "Tap to scan for nearby devices",
                                subtitle = "Make sure the target accessory is in pairing mode.",
                                icon = Icons.Rounded.BluetoothSearching,
                                iconTint = IconTeal,
                                onClick = { viewModel.startBluetoothScan() }
                            )
                        }
                    }
                } else {
                    item {
                        SettingsGroupCard {
                            state.discoveredDevices.forEachIndexed { idx, dev ->
                                SettingsRow(
                                    title = dev.name,
                                    subtitle = "${dev.address} • ${dev.deviceTypeLabel}" +
                                        (dev.rssi?.let { " • $it dBm" } ?: ""),
                                    icon = Icons.Rounded.BluetoothSearching,
                                    iconTint = IconTeal,
                                    onClick = { pairTarget = dev }
                                )
                                if (idx < state.discoveredDevices.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenamePhone) {
        var name by remember { mutableStateOf(state.localName) }
        AlertDialog(
            onDismissRequest = { showRenamePhone = false },
            title = { Text("Rename phone Bluetooth") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Bluetooth name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renamePhoneBluetooth(name)
                    showRenamePhone = false
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { showRenamePhone = false }) { Text("Cancel") }
            }
        )
    }

    selectedDevice?.let { dev ->
        var alias by remember(dev) { mutableStateOf(dev.name) }
        AlertDialog(
            onDismissRequest = { selectedDevice = null },
            title = { Text(dev.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailMonoLine("Address", dev.address)
                    DetailMonoLine("Type", dev.deviceTypeLabel)
                    DetailMonoLine("Class", dev.majorClassLabel)
                    DetailMonoLine("Profiles", dev.profiles.joinToString(", ").ifBlank { "Standard / Unknown" })
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = alias,
                        onValueChange = { alias = it },
                        label = { Text("Rename paired device") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (alias.trim() != dev.name) {
                        viewModel.renamePairedBluetooth(dev.address, alias)
                    }
                    selectedDevice = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { selectedDevice = null }) { Text("Close") }
            }
        )
    }

    pairTarget?.let { dev ->
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pairTarget = null },
            title = { Text("Pair with ${dev.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Address: ${dev.address}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it },
                        label = { Text("Optional PIN (e.g. 0000 or 1234)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.pairBluetoothDevice(dev.address, pin.takeIf { it.isNotBlank() })
                    pairTarget = null
                }) { Text("Pair") }
            },
            dismissButton = {
                TextButton(onClick = { pairTarget = null }) { Text("Cancel") }
            }
        )
    }

    forgetTarget?.let { dev ->
        ConfirmActionDialog(
            title = "Forget ${dev.name}?",
            message = "This will unpair ${dev.name} (${dev.address}). You will need to pair again to reconnect.",
            confirmLabel = "Forget",
            onConfirm = {
                viewModel.forgetBluetoothDevice(dev.address)
                forgetTarget = null
            },
            onDismiss = { forgetTarget = null }
        )
    }
}
