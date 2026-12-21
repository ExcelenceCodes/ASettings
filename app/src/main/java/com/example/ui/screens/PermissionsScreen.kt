package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.data.AppsPermissionsRepository
import com.example.ui.ASettingsViewModel
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PixelSettingsScaffold
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsGroupCard
import com.example.ui.components.SettingsRow
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.SkeletonLoadingGroup
import com.example.ui.components.StatusBannerCard
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconPurple
import com.example.ui.theme.IconTeal

@Composable
fun PermissionsScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.permsState.collectAsStateWithLifecycle()
    val setup by viewModel.setupStatus.collectAsStateWithLifecycle()
    var revokeConfirm by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissionsByGroup()
    }

    PixelSettingsScaffold(
        title = "Permissions & AppOps",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = {
                    if (state.byAppMode) viewModel.switchPermissionsMode(true)
                    else viewModel.refreshPermissionsByGroup()
                },
                modifier = Modifier.testTag("perms_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh permissions")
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
            if (setup.rootGranted == false) {
                item {
                    StatusBannerCard(
                        title = "Read-only without Root",
                        message = "You can inspect every app's permissions. Toggling another app's permissions or AppOps requires Magisk root.",
                        isWarning = false
                    )
                }
            }

            item {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = !state.byAppMode,
                            onClick = { viewModel.switchPermissionsMode(false) },
                            label = { Text("By Permission") },
                            modifier = Modifier.testTag("perms_mode_group")
                        )
                        FilterChip(
                            selected = state.byAppMode,
                            onClick = { viewModel.switchPermissionsMode(true) },
                            label = { Text("By App + AppOps") },
                            modifier = Modifier.testTag("perms_mode_app")
                        )
                    }
                }
            }

            if (!state.byAppMode) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppsPermissionsRepository.MANAGED_PERMISSION_GROUPS.forEach { (group, _) ->
                            FilterChip(
                                selected = state.selectedGroup == group,
                                onClick = { viewModel.refreshPermissionsByGroup(group) },
                                label = { Text(group) }
                            )
                        }
                    }
                }

                if (state.isLoading) {
                    item { SkeletonLoadingGroup(rows = 5) }
                } else if (state.groupApps.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.PrivacyTip,
                            title = "No apps request ${state.selectedGroup}",
                            subtitle = "Installed apps that declare this permission will appear here."
                        )
                    }
                } else {
                    item { SettingsSectionHeader("${state.selectedGroup} (${state.groupApps.size} apps)") }
                    item {
                        SettingsGroupCard {
                            state.groupApps.forEachIndexed { idx, (app, entries) ->
                                val primaryEntry = entries.first()
                                val anyGranted = entries.any { it.granted }
                                SettingsRow(
                                    title = app.label,
                                    subtitle = entries.joinToString(", ") { "${it.shortLabel}: ${if (it.granted) "Allowed" else "Denied"}" },
                                    icon = Icons.Rounded.PrivacyTip,
                                    iconTint = if (anyGranted) IconGreen else IconOrange,
                                    trailing = {
                                        Switch(
                                            checked = anyGranted,
                                            enabled = setup.rootGranted == true,
                                            onCheckedChange = { grant ->
                                                if (!grant) {
                                                    revokeConfirm = Triple(app.packageName, primaryEntry.permission, app.label)
                                                } else {
                                                    viewModel.toggleRuntimePermission(app.packageName, primaryEntry.permission, true)
                                                }
                                            }
                                        )
                                    },
                                    onClick = { viewModel.inspectAppPermissions(app) }
                                )
                                if (idx < state.groupApps.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }
            } else {
                // By App mode
                if (state.isLoading) {
                    item { SkeletonLoadingGroup(rows = 5) }
                } else {
                    item { SettingsSectionHeader("Select App to Manage Permissions & AppOps") }
                    item {
                        SettingsGroupCard {
                            state.allApps.forEachIndexed { idx, app ->
                                SettingsRow(
                                    title = app.label,
                                    subtitle = app.packageName,
                                    icon = Icons.Rounded.Android,
                                    iconTint = IconBlue,
                                    showChevron = true,
                                    onClick = { viewModel.inspectAppPermissions(app) }
                                )
                                if (idx < state.allApps.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    // Selected App Permissions & AppOps inspector dialog
    state.selectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { viewModel.clearSelectedPermissionApp() },
            title = { Text(app.label) },
            text = {
                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            "Runtime Permissions",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(state.selectedAppPerms.size) { i ->
                        val p = state.selectedAppPerms[i]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.shortLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (p.granted) "Granted" else "Denied",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = p.granted,
                                enabled = setup.rootGranted == true,
                                onCheckedChange = { grant ->
                                    viewModel.toggleRuntimePermission(app.packageName, p.permission, grant)
                                }
                            )
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "AppOps & Background Activity",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (state.selectedAppOps.isEmpty()) {
                        item {
                            Text(
                                "AppOps inspection requires Magisk root.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(state.selectedAppOps.size) { i ->
                            val op = state.selectedAppOps[i]
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(op.opName, style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("allow", "ignore", "deny").forEach { mode ->
                                        FilterChip(
                                            selected = op.mode == mode,
                                            onClick = { viewModel.setAppOpMode(app.packageName, op.opName, mode) },
                                            label = { Text(mode) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { PermissionInspector.openAppDetails(context, app.packageName) }) {
                    Text("System Info")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearSelectedPermissionApp() }) {
                    Text("Close")
                }
            }
        )
    }

    revokeConfirm?.let { (pkg, perm, label) ->
        ConfirmActionDialog(
            title = "Revoke permission from $label?",
            message = "Revoking ${perm.substringAfterLast('.')} may limit features in $label until re-granted.",
            confirmLabel = "Revoke",
            onConfirm = {
                viewModel.toggleRuntimePermission(pkg, perm, false)
                revokeConfirm = null
            },
            onDismiss = { revokeConfirm = null }
        )
    }
}
