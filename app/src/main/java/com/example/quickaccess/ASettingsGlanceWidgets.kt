package com.example.quickaccess

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.data.BluetoothRepository
import com.example.data.NetworkRepository
import com.example.data.formatBytes
import com.example.ui.Routes

val ToggleTargetKey = ActionParameters.Key<String>("toggle_target")

class WidgetToggleActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val target = parameters[ToggleTargetKey] ?: return
        val netRepo = NetworkRepository(context)
        val btRepo = BluetoothRepository(context)
        when (target) {
            "wifi" -> netRepo.setWifiEnabled(!netRepo.isWifiEnabled())
            "bluetooth" -> btRepo.setEnabled(!btRepo.isEnabled())
            "hotspot" -> netRepo.setHotspotEnabled(!netRepo.isHotspotEnabled(), "GalaxyA14-AP", null, "2", "wpa2")
            "data" -> {
                val cur = runCatching {
                    Settings.Global.getInt(context.contentResolver, "mobile_data", 0) == 1
                }.getOrDefault(false)
                netRepo.setMobileDataEnabled(!cur)
            }
        }
        updateAllASettingsWidgets(context)
    }
}

suspend fun updateAllASettingsWidgets(context: Context) {
    runCatching { WifiGlanceWidget().updateAll(context) }
    runCatching { BluetoothGlanceWidget().updateAll(context) }
    runCatching { HotspotGlanceWidget().updateAll(context) }
    runCatching { MobileDataGlanceWidget().updateAll(context) }
    runCatching { BatteryGlanceWidget().updateAll(context) }
    runCatching { NetworkSpeedGlanceWidget().updateAll(context) }
    runCatching { CombinedDashboardGlanceWidget().updateAll(context) }
}

@Composable
private fun CompactGlanceTile(
    title: String,
    status: String,
    active: Boolean,
    toggleTarget: String? = null
) {
    val bgColor = if (active) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant
    val fgColor = if (active) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant

    val clickAction = if (toggleTarget != null) {
        actionRunCallback<WidgetToggleActionCallback>(actionParametersOf(ToggleTargetKey to toggleTarget))
    } else {
        actionStartActivity<MainActivity>()
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(bgColor)
            .clickable(clickAction)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = TextStyle(color = fgColor, fontWeight = FontWeight.Bold, fontSize = 15.sp),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = status,
            style = TextStyle(color = fgColor, fontSize = 12.sp),
            maxLines = 1
        )
    }
}

class WifiGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = NetworkRepository(context)
        val on = repo.isWifiEnabled()
        val ssid = if (on) repo.getConnectedWifiSsid().ifBlank { "On" } else "Off"
        provideContent {
            GlanceTheme {
                CompactGlanceTile("Wi-Fi", ssid, on, "wifi")
            }
        }
    }
}

class BluetoothGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = BluetoothRepository(context)
        val on = repo.isEnabled()
        provideContent {
            GlanceTheme {
                CompactGlanceTile("Bluetooth", if (on) "On" else "Off", on, "bluetooth")
            }
        }
    }
}

class HotspotGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = NetworkRepository(context)
        val on = repo.isHotspotEnabled()
        provideContent {
            GlanceTheme {
                CompactGlanceTile("Hotspot", if (on) "Active" else "Off", on, "hotspot")
            }
        }
    }
}

class MobileDataGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val on = runCatching {
            Settings.Global.getInt(context.contentResolver, "mobile_data", 0) == 1
        }.getOrDefault(false)
        provideContent {
            GlanceTheme {
                CompactGlanceTile("Mobile Data", if (on) "On" else "Off", on, "data")
            }
        }
    }
}

class BatteryGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.let {
            val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0 && s > 0) (l * 100) / s else 0
        } ?: 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        provideContent {
            GlanceTheme {
                CompactGlanceTile(
                    title = "Battery",
                    status = "$level%" + if (charging) " • Charging" else "",
                    active = level > 20 || charging
                )
            }
        }
    }
}

class NetworkSpeedGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        provideContent {
            GlanceTheme {
                CompactGlanceTile(
                    title = "Network",
                    status = "↓ ${formatBytes(rx)}  ↑ ${formatBytes(tx)}",
                    active = true
                )
            }
        }
    }
}

class CombinedDashboardGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val netRepo = NetworkRepository(context)
        val btRepo = BluetoothRepository(context)
        val wifiOn = netRepo.isWifiEnabled()
        val btOn = btRepo.isEnabled()
        val hsOn = netRepo.isHotspotEnabled()
        val dataOn = runCatching {
            Settings.Global.getInt(context.contentResolver, "mobile_data", 0) == 1
        }.getOrDefault(false)
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batt = intent?.let {
            val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0 && s > 0) (l * 100) / s else 0
        } ?: 0

        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(GlanceTheme.colors.surface)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ASettings",
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            ),
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Text(
                            text = "Battery $batt%",
                            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp)
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        DashboardMiniPill("Wi-Fi", if (wifiOn) "On" else "Off", wifiOn, "wifi", GlanceModifier.defaultWeight())
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        DashboardMiniPill("BT", if (btOn) "On" else "Off", btOn, "bluetooth", GlanceModifier.defaultWeight())
                    }
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        DashboardMiniPill("Hotspot", if (hsOn) "On" else "Off", hsOn, "hotspot", GlanceModifier.defaultWeight())
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        DashboardMiniPill("Data", if (dataOn) "On" else "Off", dataOn, "data", GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardMiniPill(
    label: String,
    state: String,
    active: Boolean,
    target: String,
    modifier: GlanceModifier
) {
    val bg = if (active) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant
    val fg = if (active) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant
    Column(
        modifier = modifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(bg)
            .clickable(actionRunCallback<WidgetToggleActionCallback>(actionParametersOf(ToggleTargetKey to target)))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = TextStyle(color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp))
        Text(text = state, style = TextStyle(color = fg, fontSize = 11.sp))
    }
}

class WifiGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WifiGlanceWidget()
}

class BluetoothGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BluetoothGlanceWidget()
}

class HotspotGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HotspotGlanceWidget()
}

class MobileDataGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MobileDataGlanceWidget()
}

class BatteryGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryGlanceWidget()
}

class NetworkSpeedGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NetworkSpeedGlanceWidget()
}

class CombinedDashboardGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CombinedDashboardGlanceWidget()
}
