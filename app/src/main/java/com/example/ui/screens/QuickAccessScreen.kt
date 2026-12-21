package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionInspector
import com.example.data.ActionFeedback
import com.example.quickaccess.*
import com.example.ui.ASettingsViewModel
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
import com.example.ui.theme.IconTeal
import kotlinx.coroutines.launch

private data class WidgetEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val receiverClass: Class<*>
)

@Composable
fun QuickAccessScreen(
    viewModel: ASettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val setup by viewModel.setupStatus.collectAsStateWithLifecycle()

    var notifPanelOn by remember { mutableStateOf(ControlPanelService.isRunning) }
    var floatingPanelOn by remember { mutableStateOf(FloatingPanelService.isRunning) }

    val widgets = remember {
        listOf(
            WidgetEntry("Combined Dashboard Widget", "4×2 tile: Wi-Fi, BT, Hotspot, Data & Battery", Icons.Rounded.Dashboard, IconBlue, CombinedDashboardGlanceWidgetReceiver::class.java),
            WidgetEntry("Wi-Fi Widget", "2×1 live SSID & tap to toggle", Icons.Rounded.Wifi, IconBlue, WifiGlanceWidgetReceiver::class.java),
            WidgetEntry("Bluetooth Widget", "2×1 status & tap to toggle", Icons.Rounded.Bluetooth, IconIndigo, BluetoothGlanceWidgetReceiver::class.java),
            WidgetEntry("Hotspot Widget", "2×1 status & tap to toggle", Icons.Rounded.WifiTethering, IconTeal, HotspotGlanceWidgetReceiver::class.java),
            WidgetEntry("Mobile Data Widget", "2×1 status & tap to toggle", Icons.Rounded.CellTower, IconOrange, MobileDataGlanceWidgetReceiver::class.java),
            WidgetEntry("Battery Widget", "2×1 live charge level & charging state", Icons.Rounded.BatteryStd, IconGreen, BatteryGlanceWidgetReceiver::class.java),
            WidgetEntry("Network Usage Widget", "2×1 live total Rx / Tx counters", Icons.Rounded.NetworkCheck, IconCyan, NetworkSpeedGlanceWidgetReceiver::class.java)
        )
    }

    fun requestPinWidget(receiverClass: Class<*>, label: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val awm = AppWidgetManager.getInstance(context)
            if (awm.isRequestPinAppWidgetSupported) {
                val ok = awm.requestPinAppWidget(ComponentName(context, receiverClass), null, null)
                viewModel.emitFeedback(
                    if (ok) ActionFeedback(true, "Confirm adding $label on your launcher.")
                    else ActionFeedback(false, "Long-press your home screen > Widgets > ASettings to add $label.")
                )
                return
            }
        }
        viewModel.emitFeedback(
            ActionFeedback(true, "Long-press your home screen > Widgets > ASettings to add $label.")
        )
    }

    PixelSettingsScaffold(
        title = "Widgets & Quick Access",
        onBack = onBack,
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
            item { SettingsSectionHeader("Control Panels") }
            item {
                SettingsGroupCard {
                    SettingsRow(
                        title = "Notification Control Panel",
                        subtitle = "Persistent low-battery notification with Wi-Fi, BT & Data buttons",
                        icon = Icons.Rounded.NotificationsActive,
                        iconTint = IconBlue,
                        testTag = "toggle_notif_panel",
                        trailing = {
                            Switch(
                                checked = notifPanelOn,
                                onCheckedChange = { enable ->
                                    if (enable && !setup.notificationsGranted) {
                                        viewModel.emitFeedback(
                                            ActionFeedback(false, "Grant Notifications permission in Setup first.")
                                        )
                                    } else {
                                        notifPanelOn = enable
                                        scope.launch { viewModel.prefs.setNotificationPanelEnabled(enable) }
                                        if (enable) ControlPanelService.start(context)
                                        else ControlPanelService.stop(context)
                                        viewModel.emitFeedback(
                                            ActionFeedback(true, if (enable) "Notification control panel started." else "Notification control panel stopped.")
                                        )
                                    }
                                }
                            )
                        }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Floating Quick Panel",
                        subtitle = if (setup.overlayGranted) "Draggable quick-toggle bubble over apps"
                        else "Requires Display Over Other Apps permission",
                        icon = Icons.Rounded.Layers,
                        iconTint = IconPurple,
                        testTag = "toggle_floating_panel",
                        trailing = {
                            if (!setup.overlayGranted) {
                                FilledTonalButton(onClick = { PermissionInspector.openOverlaySettings(context) }) {
                                    Text("Fix")
                                }
                            } else {
                                Switch(
                                    checked = floatingPanelOn,
                                    onCheckedChange = { enable ->
                                        floatingPanelOn = enable
                                        scope.launch { viewModel.prefs.setFloatingPanelEnabled(enable) }
                                        if (enable) FloatingPanelService.start(context)
                                        else FloatingPanelService.stop(context)
                                        viewModel.emitFeedback(
                                            ActionFeedback(true, if (enable) "Floating panel enabled." else "Floating panel closed.")
                                        )
                                    }
                                )
                            }
                        }
                    )
                }
            }

            item { SettingsSectionHeader("Quick Settings Shade Tiles") }
            item {
                StatusBannerCard(
                    title = "4 Quick Settings Tiles Registered",
                    message = "Swipe down twice from the status bar, tap Edit (pencil), and drag ASettings Wi-Fi, ASettings BT, ASettings Hotspot, or ASettings Data into your shade.",
                    isWarning = false
                )
            }

            item { SettingsSectionHeader("Home-Screen Widgets (Jetpack Glance)") }
            item {
                SettingsGroupCard {
                    widgets.forEachIndexed { idx, w ->
                        SettingsRow(
                            title = w.title,
                            subtitle = w.subtitle,
                            icon = w.icon,
                            iconTint = w.tint,
                            trailing = {
                                FilledTonalButton(
                                    onClick = { requestPinWidget(w.receiverClass, w.title) },
                                    modifier = Modifier.testTag("pin_widget_$idx")
                                ) {
                                    Text("Add")
                                }
                            },
                            onClick = { requestPinWidget(w.receiverClass, w.title) }
                        )
                        if (idx < widgets.lastIndex) SettingsDivider()
                    }
                }
            }
        }
    }
}
