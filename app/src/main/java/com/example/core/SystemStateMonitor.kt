package com.example.core

import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import com.example.data.DashboardSummary
import com.example.data.NetworkRepository
import com.example.data.BluetoothRepository
import com.example.data.formatBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Event-driven, battery-optimized telemetry monitor.
 * Uses BroadcastReceivers + NetworkCallback and only samples TrafficStats while
 * an active UI collector is subscribed (WhileSubscribed(5_000)), consuming zero CPU in background.
 */
class SystemStateMonitor(
    private val context: Context,
    private val networkRepository: NetworkRepository,
    private val bluetoothRepository: BluetoothRepository,
    scope: CoroutineScope
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    val dashboardSummary: StateFlow<DashboardSummary> = observeSummary()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = readSnapshot(0L, 0L)
        )

    private fun observeSummary(): Flow<DashboardSummary> = callbackFlow {
        var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        var lastTime = System.currentTimeMillis()
        var currentDown = 0L
        var currentUp = 0L

        fun emitNow() {
            trySend(readSnapshot(currentDown, currentUp))
        }

        emitNow()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                emitNow()
            }
        }
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        }
        context.registerReceiver(receiver, filter)

        val netCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = emitNow()
            override fun onLost(network: Network) = emitNow()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = emitNow()
        }
        runCatching { connectivityManager.registerDefaultNetworkCallback(netCallback) }

        // Lightweight 2.5s speed ticker ONLY while Dashboard is visible
        val speedJob = launch(Dispatchers.Default) {
            while (isActive) {
                delay(2_500L)
                val now = System.currentTimeMillis()
                val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val dt = (now - lastTime).coerceAtLeast(1L)
                currentDown = ((rx - lastRx).coerceAtLeast(0L) * 1000L) / dt
                currentUp = ((tx - lastTx).coerceAtLeast(0L) * 1000L) / dt
                lastRx = rx
                lastTx = tx
                lastTime = now
                emitNow()
            }
        }

        awaitClose {
            speedJob.cancel()
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { connectivityManager.unregisterNetworkCallback(netCallback) }
        }
    }

    fun readSnapshot(downloadBps: Long, uploadBps: Long): DashboardSummary {
        val wifiOn = networkRepository.isWifiEnabled()
        val ssid = if (wifiOn) networkRepository.getConnectedWifiSsid() else ""
        val wifiText = when {
            !wifiOn -> "Off"
            ssid.isNotBlank() -> ssid
            else -> "On • Not connected"
        }

        val btOn = bluetoothRepository.isEnabled()
        val bondedCount = if (btOn && bluetoothRepository.hasConnectPermission()) {
            bluetoothRepository.getBondedDevices().count { it.connected }
        } else 0
        val btText = when {
            !btOn -> "Off"
            bondedCount > 0 -> "$bondedCount connected"
            else -> "On"
        }

        val hotspotOn = networkRepository.isHotspotEnabled()
        val hotspotText = if (hotspotOn) "Active" else "Off"

        val activeNet = connectivityManager.activeNetwork
        val caps = activeNet?.let { connectivityManager.getNetworkCapabilities(it) }
        val vpnActive = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val mobileOn = runCatching {
            android.provider.Settings.Global.getInt(context.contentResolver, "mobile_data", 0) == 1
        }.getOrDefault(false)

        val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battIntent?.let {
            val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0 && s > 0) (l * 100) / s else 0
        } ?: 0
        val st = battIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalStorage = statFs.totalBytes
        val usedStorage = totalStorage - statFs.availableBytes
        val storagePct = if (totalStorage > 0) ((usedStorage * 100) / totalStorage).toInt() else 0

        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val usedRam = memInfo.totalMem - memInfo.availMem

        return DashboardSummary(
            wifiEnabled = wifiOn,
            wifiStatusText = wifiText,
            bluetoothEnabled = btOn,
            bluetoothStatusText = btText,
            hotspotEnabled = hotspotOn,
            hotspotStatusText = hotspotText,
            mobileDataEnabled = mobileOn,
            mobileDataStatusText = if (mobileOn) "On" else "Off",
            vpnActive = vpnActive,
            vpnStatusText = if (vpnActive) "Connected" else "Disconnected",
            batteryLevel = level,
            batteryCharging = charging,
            storageSummary = "$storagePct% • ${formatBytes(usedStorage)} / ${formatBytes(totalStorage)}",
            ramSummary = "${formatBytes(usedRam)} / ${formatBytes(memInfo.totalMem)}",
            downloadBps = downloadBps,
            uploadBps = uploadBps
        )
    }
}
