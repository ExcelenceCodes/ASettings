package com.example.quickaccess

import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.data.BluetoothRepository
import com.example.data.NetworkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

abstract class BaseQuickTileService : TileService() {
    protected val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    protected abstract fun refreshTile()

    protected fun applyTileState(active: Boolean, label: String, subtitle: String) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle
        }
        tile.updateTile()
    }
}

class WifiQuickTileService : BaseQuickTileService() {
    override fun refreshTile() {
        val repo = NetworkRepository(applicationContext)
        val on = repo.isWifiEnabled()
        val sub = if (on) repo.getConnectedWifiSsid().ifBlank { "On" } else "Off"
        applyTileState(on, "Wi-Fi", sub)
    }

    override fun onClick() {
        val repo = NetworkRepository(applicationContext)
        val target = !repo.isWifiEnabled()
        tileScope.launch {
            repo.setWifiEnabled(target)
            refreshTile()
            updateAllASettingsWidgets(applicationContext)
        }
    }
}

class BluetoothQuickTileService : BaseQuickTileService() {
    override fun refreshTile() {
        val repo = BluetoothRepository(applicationContext)
        val on = repo.isEnabled()
        applyTileState(on, "Bluetooth", if (on) "On" else "Off")
    }

    override fun onClick() {
        val repo = BluetoothRepository(applicationContext)
        val target = !repo.isEnabled()
        tileScope.launch {
            repo.setEnabled(target)
            refreshTile()
            updateAllASettingsWidgets(applicationContext)
        }
    }
}

class HotspotQuickTileService : BaseQuickTileService() {
    override fun refreshTile() {
        val repo = NetworkRepository(applicationContext)
        val on = repo.isHotspotEnabled()
        applyTileState(on, "Hotspot", if (on) "Active" else "Off")
    }

    override fun onClick() {
        val repo = NetworkRepository(applicationContext)
        val target = !repo.isHotspotEnabled()
        tileScope.launch {
            repo.setHotspotEnabled(target, "GalaxyA14-AP", null, "2", "wpa2")
            refreshTile()
            updateAllASettingsWidgets(applicationContext)
        }
    }
}

class MobileDataQuickTileService : BaseQuickTileService() {
    private fun isDataOn(): Boolean = runCatching {
        Settings.Global.getInt(contentResolver, "mobile_data", 0) == 1
    }.getOrDefault(false)

    override fun refreshTile() {
        val on = isDataOn()
        applyTileState(on, "Mobile Data", if (on) "On" else "Off")
    }

    override fun onClick() {
        val repo = NetworkRepository(applicationContext)
        val target = !isDataOn()
        tileScope.launch {
            repo.setMobileDataEnabled(target)
            refreshTile()
            updateAllASettingsWidgets(applicationContext)
        }
    }
}
