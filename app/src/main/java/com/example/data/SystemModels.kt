package com.example.data

enum class WifiSecurity(val label: String, val cmdArg: String) {
    OPEN("Open", "open"),
    OWE("OWE", "owe"),
    WPA2("WPA2", "wpa2"),
    WPA3("WPA3", "wpa3")
}

data class WifiNetworkItem(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val security: WifiSecurity,
    val isConnected: Boolean = false
) {
    val signalLevel: Int
        get() = when {
            rssi >= -55 -> 4
            rssi >= -67 -> 3
            rssi >= -77 -> 2
            rssi >= -88 -> 1
            else -> 0
        }

    val bandLabel: String
        get() = when {
            frequencyMhz >= 5925 -> "6 GHz"
            frequencyMhz >= 4900 -> "5 GHz"
            frequencyMhz > 0 -> "2.4 GHz"
            else -> ""
        }
}

data class SavedWifiNetwork(
    val networkId: Int,
    val ssid: String,
    val security: String,
    val autoJoin: Boolean = true
)

data class WifiConnectionDetails(
    val ssid: String = "",
    val bssid: String = "",
    val ipAddress: String = "",
    val gateway: String = "",
    val dnsServers: List<String> = emptyList(),
    val frequencyMhz: Int = 0,
    val linkSpeedMbps: Int = 0,
    val macAddress: String = "",
    val rssi: Int = -127,
    val hasInternet: Boolean = false,
    val httpProxy: String = ""
)

data class BluetoothDeviceItem(
    val name: String,
    val address: String,
    val bonded: Boolean,
    val connected: Boolean,
    val deviceTypeLabel: String,
    val majorClassLabel: String,
    val rssi: Int? = null,
    val profiles: List<String> = emptyList()
)

data class HotspotClient(
    val ipAddress: String,
    val macAddress: String,
    val iface: String,
    val state: String,
    val isBlocked: Boolean = false
)

data class HotspotStatus(
    val enabled: Boolean = false,
    val ssid: String = "GalaxyA14-AP",
    val security: String = "wpa2",
    val band: String = "2",
    val hidden: Boolean = false,
    val clientLimit: Int = 8,
    val autoOffMinutes: Int = 10,
    val clients: List<HotspotClient> = emptyList(),
    val sessionBytesUsed: Long = 0L,
    val internetVerified: Boolean? = null,
    val forwardingEnabled: Boolean? = null
)

data class MobileNetworkInfo(
    val dataEnabled: Boolean = false,
    val airplaneMode: Boolean = false,
    val operatorName: String = "No SIM",
    val simState: String = "Unknown",
    val networkType: String = "Unknown",
    val signalStrengthDbm: Int? = null,
    val signalLevel: Int = 0,
    val isRoaming: Boolean = false,
    val activeApn: String = "",
    val apnSummary: String = ""
)

data class AppDataUsage(
    val packageName: String,
    val appName: String,
    val rxBytes: Long,
    val txBytes: Long
) {
    val totalBytes: Long get() = rxBytes + txBytes
}

data class VpnAppItem(
    val packageName: String,
    val label: String
)

data class VpnStatusInfo(
    val isActive: Boolean = false,
    val interfaceName: String = "",
    val alwaysOnPackage: String = "",
    val savedProfiles: List<String> = emptyList(),
    val vpnApps: List<VpnAppItem> = emptyList()
)

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val isSystem: Boolean,
    val isEnabled: Boolean,
    val isProtected: Boolean,
    val appSizeBytes: Long,
    val dataSizeBytes: Long,
    val cacheSizeBytes: Long
) {
    val totalSizeBytes: Long get() = appSizeBytes + dataSizeBytes + cacheSizeBytes
}

data class AppPermissionEntry(
    val permission: String,
    val shortLabel: String,
    val granted: Boolean
)

data class AppOpEntry(
    val opName: String,
    val mode: String
)

data class SecurityStatus(
    val screenTimeoutMs: Int = 60_000,
    val lockScreenNotifMode: String = "Show all",
    val isDeviceSecure: Boolean = false,
    val isKeyguardLocked: Boolean = false,
    val biometricsSummary: String = "Check in system settings",
    val encryptionStatus: String = "Encrypted",
    val securityPatch: String = "",
    val deviceAdmins: List<String> = emptyList(),
    val unknownInstallSourcesCount: Int = 0
)

data class RunningProcessItem(
    val pid: Int,
    val rssKb: Long,
    val name: String
)

data class DeviceStatus(
    val brightness: Int = 128, // 0..255
    val autoBrightness: Boolean = false,
    val autoRotate: Boolean = true,
    val fontScale: Float = 1.0f,
    val darkMode: Boolean = false,
    val mediaVolume: Int = 5,
    val mediaMax: Int = 15,
    val ringVolume: Int = 5,
    val ringMax: Int = 7,
    val alarmVolume: Int = 5,
    val alarmMax: Int = 7,
    val notifVolume: Int = 5,
    val notifMax: Int = 7,
    val ringtoneTitle: String = "Default",
    val dndEnabled: Boolean = false,
    val batteryLevel: Int = 0,
    val batteryCharging: Boolean = false,
    val batteryHealth: String = "Good",
    val batteryTempC: Float = 0f,
    val batteryVoltageMv: Int = 0,
    val batterySaver: Boolean = false,
    val storageUsedBytes: Long = 0L,
    val storageTotalBytes: Long = 0L,
    val ramUsedBytes: Long = 0L,
    val ramTotalBytes: Long = 0L,
    val cpuCores: Int = 0,
    val cpuModel: String = "",
    val cpuFreqMhz: List<Int> = emptyList(),
    val dateTimeSummary: String = "",
    val autoTime: Boolean = true,
    val languageSummary: String = "",
    val keyboardSummary: String = "",
    val deviceModel: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val apiLevel: Int = 0,
    val buildNumber: String = "",
    val kernelVersion: String = ""
)

data class DashboardSummary(
    val wifiEnabled: Boolean = false,
    val wifiStatusText: String = "Off",
    val bluetoothEnabled: Boolean = false,
    val bluetoothStatusText: String = "Off",
    val hotspotEnabled: Boolean = false,
    val hotspotStatusText: String = "Off",
    val mobileDataEnabled: Boolean = false,
    val mobileDataStatusText: String = "Off",
    val vpnActive: Boolean = false,
    val vpnStatusText: String = "Disconnected",
    val batteryLevel: Int = 0,
    val batteryCharging: Boolean = false,
    val storageSummary: String = "",
    val ramSummary: String = "",
    val downloadBps: Long = 0L,
    val uploadBps: Long = 0L
)

data class SearchableSetting(
    val id: String,
    val title: String,
    val category: String,
    val keywords: String,
    val route: String
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}

fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0 KB/s"
    val kb = bytesPerSec / 1024.0
    if (kb < 1024) return String.format("%.0f KB/s", kb)
    val mb = kb / 1024.0
    return String.format("%.1f MB/s", mb)
}
