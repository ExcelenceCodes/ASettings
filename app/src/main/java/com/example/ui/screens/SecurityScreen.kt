package com.example.ui.screens

import android.app.admin.DevicePolicyManager
import android.os.Build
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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.ui.ASettingsViewModel
import com.example.ui.components.PixelSettingsScaffold
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsGroupCard
import com.example.ui.components.SettingsRow
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.SkeletonLoadingGroup
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconIndigo
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconPurple
import com.example.ui.theme.IconTeal

@Composable
fun SecurityScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.securityState.collectAsStateWithLifecycle()
    var showTimeoutDialog by remember { mutableStateOf(false) }
    var showLockNotifDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshSecurity() }

    val timeoutOptions = listOf(
        15_000 to "15 seconds",
        30_000 to "30 seconds",
        60_000 to "1 minute",
        120_000 to "2 minutes",
        300_000 to "5 minutes",
        600_000 to "10 minutes",
        1_800_000 to "30 minutes"
    )

    PixelSettingsScaffold(
        title = "Security & Screen",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = { viewModel.refreshSecurity() },
                modifier = Modifier.testTag("security_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh security")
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
                val s = state.status
                val timeoutLabel = timeoutOptions.firstOrNull { it.first == s.screenTimeoutMs }?.second
                    ?: "${s.screenTimeoutMs / 1000} seconds"

                item { SettingsSectionHeader("Lock Screen & Biometrics") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = "Screen timeout",
                            subtitle = "After $timeoutLabel of inactivity",
                            icon = Icons.Rounded.Timer,
                            iconTint = IconBlue,
                            showChevron = true,
                            testTag = "security_timeout_row",
                            onClick = { showTimeoutDialog = true }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Lock-screen notifications",
                            subtitle = s.lockScreenNotifMode,
                            icon = Icons.Rounded.NotificationsActive,
                            iconTint = IconTeal,
                            showChevron = true,
                            testTag = "security_lock_notif_row",
                            onClick = { showLockNotifDialog = true }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Screen lock (PIN / Pattern / Password)",
                            subtitle = if (s.isDeviceSecure) "Secured • Open system screen to change" else "None • Tap to set up",
                            icon = Icons.Rounded.ScreenLockPortrait,
                            iconTint = IconIndigo,
                            showChevron = true,
                            testTag = "security_pin_row",
                            onClick = {
                                PermissionInspector.openSystemAction(context, DevicePolicyManager.ACTION_SET_NEW_PASSWORD)
                            }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Biometrics & Fingerprint",
                            subtitle = s.biometricsSummary,
                            icon = Icons.Rounded.Fingerprint,
                            iconTint = IconPurple,
                            showChevron = true,
                            testTag = "security_biometrics_row",
                            onClick = {
                                val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    Settings.ACTION_BIOMETRIC_ENROLL
                                } else {
                                    Settings.ACTION_SECURITY_SETTINGS
                                }
                                PermissionInspector.openSystemAction(context, action)
                            }
                        )
                    }
                }

                item { SettingsSectionHeader("Device Protection & Patch") }
                item {
                    SettingsGroupCard {
                        SettingsRow(
                            title = "Encryption status",
                            subtitle = s.encryptionStatus,
                            icon = Icons.Rounded.EnhancedEncryption,
                            iconTint = IconGreen
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Android security patch",
                            subtitle = s.securityPatch.ifBlank { "Unknown" },
                            icon = Icons.Rounded.Security,
                            iconTint = IconBlue
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Device admin apps",
                            subtitle = if (s.deviceAdmins.isEmpty()) "No active device administrators"
                            else s.deviceAdmins.joinToString("\n"),
                            icon = Icons.Rounded.AdminPanelSettings,
                            iconTint = IconOrange,
                            showChevron = true,
                            onClick = { PermissionInspector.openSystemAction(context, Settings.ACTION_SECURITY_SETTINGS) }
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "Install unknown apps",
                            subtitle = "${s.unknownInstallSourcesCount} apps declare install capability • Tap to manage",
                            icon = Icons.Rounded.InstallMobile,
                            iconTint = IconTeal,
                            showChevron = true,
                            onClick = {
                                val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
                                } else {
                                    Settings.ACTION_SECURITY_SETTINGS
                                }
                                PermissionInspector.openSystemAction(context, action)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            title = { Text("Screen timeout") },
            text = {
                Column {
                    timeoutOptions.forEach { (ms, label) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.status.screenTimeoutMs == ms,
                                onClick = {
                                    viewModel.setScreenTimeout(ms)
                                    showTimeoutDialog = false
                                }
                            )
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeoutDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLockNotifDialog) {
        val modes = listOf("Show all content", "Hide sensitive content", "Hide all")
        AlertDialog(
            onDismissRequest = { showLockNotifDialog = false },
            title = { Text("Lock-screen notifications") },
            text = {
                Column {
                    modes.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.status.lockScreenNotifMode == mode,
                                onClick = {
                                    viewModel.setLockScreenNotifications(mode)
                                    showLockNotifDialog = false
                                }
                            )
                            Text(mode)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLockNotifDialog = false }) { Text("Cancel") }
            }
        )
    }
}
