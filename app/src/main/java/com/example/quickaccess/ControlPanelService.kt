package com.example.quickaccess

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.BluetoothRepository
import com.example.data.NetworkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class QuickActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val netRepo = NetworkRepository(context)
                val btRepo = BluetoothRepository(context)
                when (action) {
                    ACTION_TOGGLE_WIFI -> netRepo.setWifiEnabled(!netRepo.isWifiEnabled())
                    ACTION_TOGGLE_BT -> btRepo.setEnabled(!btRepo.isEnabled())
                    ACTION_TOGGLE_DATA -> {
                        val cur = runCatching {
                            Settings.Global.getInt(context.contentResolver, "mobile_data", 0) == 1
                        }.getOrDefault(false)
                        netRepo.setMobileDataEnabled(!cur)
                    }
                    ACTION_STOP_PANEL -> {
                        context.stopService(Intent(context, ControlPanelService::class.java))
                    }
                }
                updateAllASettingsWidgets(context)
                if (action != ACTION_STOP_PANEL) {
                    ControlPanelService.refreshIfRunning(context)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_WIFI = "com.example.action.TOGGLE_WIFI"
        const val ACTION_TOGGLE_BT = "com.example.action.TOGGLE_BT"
        const val ACTION_TOGGLE_DATA = "com.example.action.TOGGLE_DATA"
        const val ACTION_STOP_PANEL = "com.example.action.STOP_PANEL"
    }
}

/**
 * Low-battery event-driven persistent notification control panel.
 * Zero background polling: updates strictly on Wi-Fi / Bluetooth state broadcasts or action taps.
 */
class ControlPanelService : Service() {

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateNotification()
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        ensureChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        runCatching { registerReceiver(stateReceiver, filter) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        updateNotification()
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        runCatching { unregisterReceiver(stateReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "ASettings Control Panel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent quick toggles for Wi-Fi, Bluetooth, and Mobile Data"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val netRepo = NetworkRepository(this)
        val btRepo = BluetoothRepository(this)
        val wifiOn = netRepo.isWifiEnabled()
        val btOn = btRepo.isEnabled()
        val dataOn = runCatching {
            Settings.Global.getInt(contentResolver, "mobile_data", 0) == 1
        }.getOrDefault(false)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun actionPending(action: String, code: Int): PendingIntent {
            val i = Intent(this, QuickActionReceiver::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                this,
                code,
                i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        val summary = "Wi-Fi: ${if (wifiOn) "On" else "Off"} • BT: ${if (btOn) "On" else "Off"} • Data: ${if (dataOn) "On" else "Off"}"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_wifi)
            .setContentTitle("ASettings Quick Controls")
            .setContentText(summary)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, if (wifiOn) "Wi-Fi Off" else "Wi-Fi On", actionPending(QuickActionReceiver.ACTION_TOGGLE_WIFI, 1))
            .addAction(0, if (btOn) "BT Off" else "BT On", actionPending(QuickActionReceiver.ACTION_TOGGLE_BT, 2))
            .addAction(0, if (dataOn) "Data Off" else "Data On", actionPending(QuickActionReceiver.ACTION_TOGGLE_DATA, 3))
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "asettings_control_panel"
        private const val NOTIFICATION_ID = 4101

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ControlPanelService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ControlPanelService::class.java))
        }

        fun refreshIfRunning(context: Context) {
            if (isRunning) {
                context.startService(Intent(context, ControlPanelService::class.java))
            }
        }
    }
}
