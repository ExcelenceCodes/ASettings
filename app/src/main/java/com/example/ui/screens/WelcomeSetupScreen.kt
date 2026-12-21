package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.ui.ASettingsViewModel
import com.example.ui.components.PixelSettingsScaffold
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsGroupCard
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.StatusBannerCard
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconIndigo
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconPurple
import com.example.ui.theme.IconTeal

@Composable
fun WelcomeSetupScreen(
    viewModel: ASettingsViewModel,
    isFirstRun: Boolean,
    onBack: (() -> Unit)?,
    onContinueToDashboard: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val status by viewModel.setupStatus.collectAsStateWithLifecycle()
    val rootChecking by viewModel.rootChecking.collectAsStateWithLifecycle()

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndRoot()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndRoot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PixelSettingsScaffold(
        title = if (isFirstRun) "Welcome to ASettings" else "Setup & Permissions",
        onBack = onBack
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                                        )
                                    )
                                )
                                .padding(22.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = "Fast System Settings",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "Official Android APIs first • Magisk root when needed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Grant only what you want. Denied items disable only the features that depend on them and can be fixed anytime.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            if (status.rootGranted == false) {
                item {
                    StatusBannerCard(
                        title = "Root unavailable",
                        message = "Magisk su was not detected or was denied. Standard Android controls remain active; privileged shell controls are disabled.",
                        isWarning = true,
                        actionLabel = "Retry",
                        onAction = { viewModel.requestMagiskRoot() }
                    )
                }
            }

            item { SettingsSectionHeader("1. Magisk Root Access") }
            item {
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(IconPurple.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = IconPurple,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Magisk Superuser (su)", style = MaterialTheme.typography.titleMedium)
                            val rootText = when (status.rootGranted) {
                                true -> "Granted (uid=0) • Full control enabled"
                                false -> "Denied / Unavailable (Emulator or no su)"
                                null -> "Not checked yet"
                            }
                            Text(
                                text = rootText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (status.rootGranted == true) IconGreen
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (rootChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        } else if (status.rootGranted == true) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Root granted",
                                tint = IconGreen,
                                modifier = Modifier.size(26.dp)
                            )
                        } else {
                            FilledTonalButton(
                                onClick = { viewModel.requestMagiskRoot() },
                                modifier = Modifier.testTag("request_root_button")
                            ) {
                                Text("Request")
                            }
                        }
                    }
                }
            }

            item { SettingsSectionHeader("2. Runtime Permissions") }
            item {
                SettingsGroupCard {
                    val launchAll = { runtimeLauncher.launch(PermissionInspector.runtimePermissionsToRequest()) }
                    PermissionCheckRow(
                        title = "Location & Wi-Fi Scan",
                        subtitle = "Required by Android 13 to scan Wi-Fi SSIDs & BSSIDs",
                        icon = Icons.Rounded.LocationOn,
                        tint = IconBlue,
                        granted = status.locationGranted,
                        onFix = launchAll
                    )
                    SettingsDivider()
                    PermissionCheckRow(
                        title = "Nearby Wi-Fi Devices",
                        subtitle = "Scan and inspect local Wi-Fi networks",
                        icon = Icons.Rounded.Wifi,
                        tint = IconTeal,
                        granted = status.nearbyWifiGranted,
                        onFix = launchAll
                    )
                    SettingsDivider()
                    PermissionCheckRow(
                        title = "Bluetooth Scan & Connect",
                        subtitle = "Discover, pair, rename, and inspect BT profiles",
                        icon = Icons.Rounded.Bluetooth,
                        tint = IconIndigo,
                        granted = status.bluetoothGranted,
                        onFix = launchAll
                    )
                    SettingsDivider()
                    PermissionCheckRow(
                        title = "Phone State",
                        subtitle = "Read SIM status, carrier, and 4G/5G network type",
                        icon = Icons.Rounded.PhoneAndroid,
                        tint = IconGreen,
                        granted = status.phoneGranted,
                        onFix = launchAll
                    )
                    SettingsDivider()
                    PermissionCheckRow(
                        title = "Notifications",
                        subtitle = "Required for optional Notification Control Panel",
                        icon = Icons.Rounded.Notifications,
                        tint = IconOrange,
                        granted = status.notificationsGranted,
                        onFix = launchAll
                    )
                }
            }

            item { SettingsSectionHeader("3. Special System Access") }
            item {
                SettingsGroupCard {
                    PermissionCheckRow(
                        title = "Usage Access",
                        subtitle = "Per-app data usage and app storage breakdown",
                        icon = Icons.Rounded.DataUsage,
                        tint = IconBlue,
                        granted = status.usageAccessGranted,
                        onFix = { PermissionInspector.openUsageAccessSettings(context) }
                    )
                    SettingsDivider()
                    PermissionCheckRow(
                        title = "Modify System Settings",
                        subtitle = "Brightness, auto-rotate, font scale, screen timeout",
                        icon = Icons.Rounded.Tune,
                        tint = IconTeal,
                        granted = status.writeSettingsGranted,
                        onFix = { PermissionInspector.openWriteSettings(context) }
                    )
                    SettingsDivider()
                    PermissionCheckRow(
                        title = "Display Over Other Apps",
                        subtitle = "Required only for optional Floating Quick Panel",
                        icon = Icons.Rounded.Layers,
                        tint = IconPurple,
                        granted = status.overlayGranted,
                        onFix = { PermissionInspector.openOverlaySettings(context) }
                    )
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { runtimeLauncher.launch(PermissionInspector.runtimePermissionsToRequest()) },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("grant_all_runtime_button")
                        ) {
                            Text("Grant Permissions")
                        }
                        Button(
                            onClick = {
                                viewModel.completeOnboarding()
                                onContinueToDashboard()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("continue_dashboard_button")
                        ) {
                            Text(if (isFirstRun) "Open Dashboard" else "Done")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCheckRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    granted: Boolean,
    onFix: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (granted) "Granted" else subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) IconGreen else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Granted",
                tint = IconGreen,
                modifier = Modifier.size(24.dp)
            )
        } else {
            FilledTonalButton(
                onClick = onFix,
                modifier = Modifier.testTag("fix_${title.lowercase().replace(" ", "_")}")
            ) {
                Text("Fix")
            }
        }
    }
}
