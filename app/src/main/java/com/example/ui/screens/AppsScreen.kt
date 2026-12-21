package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.InstalledAppItem
import com.example.data.formatBytes
import com.example.ui.ASettingsViewModel
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PixelSettingsScaffold
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsGroupCard
import com.example.ui.components.SettingsRow
import com.example.ui.components.SkeletonLoadingGroup
import com.example.ui.theme.IconBlue
import com.example.ui.theme.IconGreen
import com.example.ui.theme.IconOrange
import com.example.ui.theme.IconPurple
import com.example.ui.theme.IconRed

private enum class AppDestructiveAction { FORCE_STOP, DISABLE, UNINSTALL, CLEAR_CACHE, CLEAR_DATA }

@Composable
fun AppsScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.appsState.collectAsStateWithLifecycle()
    var selectedApp by remember { mutableStateOf<InstalledAppItem?>(null) }
    var pendingConfirm by remember { mutableStateOf<Pair<InstalledAppItem, AppDestructiveAction>?>(null) }

    LaunchedEffect(Unit) {
        if (state.apps.isEmpty()) viewModel.refreshApps()
    }

    val filtered = remember(state.apps, state.searchQuery, state.sortBySize) {
        val q = state.searchQuery.trim().lowercase()
        val base = if (q.isEmpty()) state.apps else state.apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        if (state.sortBySize) base.sortedByDescending { it.totalSizeBytes }
        else base.sortedBy { it.label.lowercase() }
    }

    PixelSettingsScaffold(
        title = "Apps",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = { viewModel.refreshApps() },
                modifier = Modifier.testTag("apps_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh apps")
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
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = { viewModel.setAppsFilter(query = it) },
                            placeholder = { Text("Search apps or package name") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            shape = RoundedCornerShape(28.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("apps_search_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !state.includeSystem,
                                onClick = { viewModel.setAppsFilter(includeSystem = false) },
                                label = { Text("User") }
                            )
                            FilterChip(
                                selected = state.includeSystem,
                                onClick = { viewModel.setAppsFilter(includeSystem = true) },
                                label = { Text("All + System") }
                            )
                            FilterChip(
                                selected = !state.sortBySize,
                                onClick = { viewModel.setAppsFilter(sortBySize = false) },
                                label = { Text("A–Z") }
                            )
                            FilterChip(
                                selected = state.sortBySize,
                                onClick = { viewModel.setAppsFilter(sortBySize = true) },
                                label = { Text("By Size") }
                            )
                        }
                    }
                }
            }

            if (state.isLoading) {
                item { SkeletonLoadingGroup(rows = 6) }
            } else if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Apps,
                        title = "No matching apps",
                        subtitle = "Try clearing your search filter or enabling System apps."
                    )
                }
            } else {
                item {
                    SettingsGroupCard {
                        filtered.forEachIndexed { idx, app ->
                            SettingsRow(
                                title = app.label,
                                subtitle = buildString {
                                    append("v${app.versionName} • ${formatBytes(app.totalSizeBytes)}")
                                    if (!app.isEnabled) append(" • Disabled")
                                    if (app.isProtected) append(" • Protected")
                                },
                                icon = if (app.isProtected) Icons.Rounded.Shield else Icons.Rounded.Android,
                                iconTint = when {
                                    app.isProtected -> IconPurple
                                    !app.isEnabled -> IconRed
                                    app.isSystem -> IconOrange
                                    else -> IconGreen
                                },
                                showChevron = true,
                                onClick = { selectedApp = app }
                            )
                            if (idx < filtered.lastIndex) SettingsDivider()
                        }
                    }
                }
            }
        }
    }

    // App Details & Controls Dialog
    selectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            title = { Text(app.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailMonoLine("Package", app.packageName)
                    DetailMonoLine("Version", "${app.versionName} (${app.versionCode})")
                    DetailMonoLine("Type", if (app.isSystem) "System App" else "User App")
                    DetailMonoLine("App Size", formatBytes(app.appSizeBytes))
                    DetailMonoLine("Data Size", formatBytes(app.dataSizeBytes))
                    DetailMonoLine("Cache Size", formatBytes(app.cacheSizeBytes))

                    if (app.isProtected) {
                        Text(
                            text = "Protected critical system / Magisk package: disable, uninstall, force-stop, and data wipe are locked for safety.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = { viewModel.launchApp(app.packageName) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Open")
                        }
                        OutlinedButton(
                            onClick = { PermissionInspector.openAppDetails(context, app.packageName) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("System Info")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { pendingConfirm = app to AppDestructiveAction.FORCE_STOP },
                            enabled = !app.isProtected,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Force Stop")
                        }
                        OutlinedButton(
                            onClick = {
                                if (app.isEnabled) {
                                    pendingConfirm = app to AppDestructiveAction.DISABLE
                                } else {
                                    viewModel.toggleDisableApp(app.packageName, disable = false)
                                    selectedApp = null
                                }
                            },
                            enabled = !app.isProtected,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (app.isEnabled) "Disable" else "Enable")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { pendingConfirm = app to AppDestructiveAction.CLEAR_CACHE },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Cache")
                        }
                        OutlinedButton(
                            onClick = { pendingConfirm = app to AppDestructiveAction.CLEAR_DATA },
                            enabled = !app.isProtected,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Data")
                        }
                    }

                    if (!app.isProtected) {
                        Button(
                            onClick = { pendingConfirm = app to AppDestructiveAction.UNINSTALL },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Uninstall")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedApp = null }) { Text("Close") }
            }
        )
    }

    pendingConfirm?.let { (app, action) ->
        val (title, msg, confirmLabel) = when (action) {
            AppDestructiveAction.FORCE_STOP -> Triple("Force stop ${app.label}?", "Stopping an app abruptly may cause it to misbehave until restarted.", "Force Stop")
            AppDestructiveAction.DISABLE -> Triple("Disable ${app.label}?", "Disabling hides the app and stops background services. You can re-enable it anytime.", "Disable")
            AppDestructiveAction.UNINSTALL -> Triple("Uninstall ${app.label}?", "Removes ${app.packageName} and its local app data.", "Uninstall")
            AppDestructiveAction.CLEAR_CACHE -> Triple("Clear cache for ${app.label}?", "Removes temporary cached files only. Login and settings are preserved.", "Clear Cache")
            AppDestructiveAction.CLEAR_DATA -> Triple("Clear all data for ${app.label}?", "Permanently deletes accounts, settings, and databases for this app.", "Clear Data")
        }
        ConfirmActionDialog(
            title = title,
            message = msg,
            confirmLabel = confirmLabel,
            onConfirm = {
                when (action) {
                    AppDestructiveAction.FORCE_STOP -> viewModel.forceStopApp(app.packageName)
                    AppDestructiveAction.DISABLE -> viewModel.toggleDisableApp(app.packageName, disable = true)
                    AppDestructiveAction.UNINSTALL -> viewModel.uninstallApp(app.packageName, app.isSystem)
                    AppDestructiveAction.CLEAR_CACHE -> viewModel.clearAppCache(app.packageName)
                    AppDestructiveAction.CLEAR_DATA -> viewModel.clearAppData(app.packageName)
                }
                pendingConfirm = null
                selectedApp = null
            },
            onDismiss = { pendingConfirm = null }
        )
    }
}
