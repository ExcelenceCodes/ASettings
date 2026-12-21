package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.VpnService
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import com.example.core.PermissionInspector
import com.example.core.RootCommand
import com.example.core.RootCommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class ActionFeedback(
    val success: Boolean,
    val message: String,
    val fallbackSettingsAction: String? = null
)

class NetworkRepository(private val context: Context) {

    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    private var hotspotSessionBaselineBytes: Long = 0L

    fun isWifiEnabled(): Boolean = runCatching { wifiManager.isWifiEnabled }.getOrDefault(false)

    suspend fun setWifiEnabled(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val ok = runCatching { wifiManager.setWifiEnabled(enabled) }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, if (enabled) "Wi-Fi enabled" else "Wi-Fi disabled")
        }
        val rootRes = RootCommandExecutor.execute(RootCommand.SetWifiEnabled(enabled))
        if (rootRes.isSuccess) {
            delay(350)
            return@withContext ActionFeedback(true, if (enabled) "Wi-Fi turned on" else "Wi-Fi turned off")
        }
        ActionFeedback(
            success = false,
            message = "Android 13 restricts apps from toggling Wi-Fi without root.",
            fallbackSettingsAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_WIFI
            } else {
                Settings.ACTION_WIFI_SETTINGS
            }
        )
    }

    suspend fun triggerWifiScan(): ActionFeedback = withContext(Dispatchers.IO) {
        val started = runCatching {
            @Suppress("DEPRECATION")
            wifiManager.startScan()
        }.getOrDefault(false)
        if (!started && RootCommandExecutor.isRootKnownAvailable()) {
            RootCommandExecutor.execute(RootCommand.WifiScan)
        }
        ActionFeedback(true, "Scanning for Wi-Fi networks…")
    }

    @SuppressLint("MissingPermission")
    suspend fun getWifiScanResults(): List<WifiNetworkItem> = withContext(Dispatchers.IO) {
        if (!PermissionInspector.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                PermissionInspector.hasPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES))
        ) {
            return@withContext emptyList()
        }
        val activeSsid = getConnectedWifiSsid()
        val raw = runCatching { wifiManager.scanResults }.getOrDefault(emptyList())
        val deduped = LinkedHashMap<String, WifiNetworkItem>()
        for (sr in raw.sortedByDescending { it.level }) {
            val ssid = extractSsid(sr)
            if (ssid.isBlank()) continue
            if (!deduped.containsKey(ssid)) {
                deduped[ssid] = WifiNetworkItem(
                    ssid = ssid,
                    bssid = sr.BSSID ?: "",
                    rssi = sr.level,
                    frequencyMhz = sr.frequency,
                    security = parseSecurity(sr.capabilities ?: ""),
                    isConnected = ssid == activeSsid
                )
            }
        }
        deduped.values.sortedWith(
            compareByDescending<WifiNetworkItem> { it.isConnected }.thenByDescending { it.rssi }
        )
    }

    private fun extractSsid(sr: ScanResult): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sr.wifiSsid?.toString()?.trim('"').orEmpty()
        } else {
            @Suppress("DEPRECATION")
            sr.SSID.orEmpty()
        }
    }

    private fun parseSecurity(capabilities: String): WifiSecurity {
        val caps = capabilities.uppercase()
        return when {
            caps.contains("SAE") || caps.contains("WPA3") -> WifiSecurity.WPA3
            caps.contains("WPA2") || caps.contains("RSN") || caps.contains("PSK") || caps.contains("WPA") -> WifiSecurity.WPA2
            caps.contains("OWE") -> WifiSecurity.OWE
            else -> WifiSecurity.OPEN
        }
    }

    @SuppressLint("MissingPermission")
    fun getConnectedWifiSsid(): String {
        val info = runCatching {
            @Suppress("DEPRECATION")
            wifiManager.connectionInfo
        }.getOrNull()
        val raw = info?.ssid?.trim('"').orEmpty()
        if (raw.isNotBlank() && raw != "<unknown ssid>") return raw
        return ""
    }

    @SuppressLint("MissingPermission")
    suspend fun getWifiConnectionDetails(): WifiConnectionDetails = withContext(Dispatchers.IO) {
        val activeNet = connectivityManager.activeNetwork
        val caps = activeNet?.let { connectivityManager.getNetworkCapabilities(it) }
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val linkProps: LinkProperties? = if (isWifi) connectivityManager.getLinkProperties(activeNet) else null

        @Suppress("DEPRECATION")
        val info = runCatching { wifiManager.connectionInfo }.getOrNull()
        var ssid = info?.ssid?.trim('"').orEmpty().takeIf { it != "<unknown ssid>" } ?: ""
        var ip = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }
            ?.address?.hostAddress.orEmpty()
        var gateway = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress.orEmpty()
        val dns = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        var mac = readWlanMac()
        val proxy = runCatching {
            Settings.Global.getString(context.contentResolver, Settings.Global.HTTP_PROXY).orEmpty()
        }.getOrDefault("").let { if (it == ":0") "" else it }

        if (ssid.isBlank() && RootCommandExecutor.isRootKnownAvailable()) {
            val statusOut = RootCommandExecutor.execute(RootCommand.WifiStatus).stdout
            Regex("SSID:\\s*\"?([^\",\\n]+)\"?").find(statusOut)?.groupValues?.getOrNull(1)?.let {
                if (it != "<unknown ssid>") ssid = it.trim()
            }
        }
        if ((ip.isBlank() || gateway.isBlank()) && RootCommandExecutor.isRootKnownAvailable()) {
            val dump = RootCommandExecutor.execute(RootCommand.DumpWifiIpDetails).stdout
            if (ip.isBlank()) {
                Regex("inet\\s+([0-9.]+/[0-9]+)").find(dump)?.groupValues?.getOrNull(1)?.let { ip = it }
            }
            if (gateway.isBlank()) {
                Regex("default via\\s+([0-9.]+)").find(dump)?.groupValues?.getOrNull(1)?.let { gateway = it }
            }
        }

        WifiConnectionDetails(
            ssid = ssid,
            bssid = info?.bssid.orEmpty(),
            ipAddress = ip,
            gateway = gateway,
            dnsServers = dns,
            frequencyMhz = info?.frequency ?: 0,
            linkSpeedMbps = info?.linkSpeed ?: 0,
            macAddress = mac,
            rssi = info?.rssi ?: -127,
            hasInternet = hasInternet,
            httpProxy = proxy
        )
    }

    private fun readWlanMac(): String {
        return try {
            val iface = NetworkInterface.getByName("wlan0")
            val bytes = iface?.hardwareAddress ?: return "Randomized / Private"
            bytes.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            "Randomized / Private"
        }
    }

    suspend fun getSavedWifiNetworks(): List<SavedWifiNetwork> = withContext(Dispatchers.IO) {
        if (!RootCommandExecutor.isRootKnownAvailable()) return@withContext emptyList()
        val res = RootCommandExecutor.execute(RootCommand.WifiListNetworks)
        if (!res.isSuccess) return@withContext emptyList()
        val list = mutableListOf<SavedWifiNetwork>()
        res.stdout.lines().drop(1).forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@forEach
            val parts = trimmed.split(Regex("\\s{2,}|\\t+"))
            val id = parts.getOrNull(0)?.toIntOrNull() ?: return@forEach
            val ssid = parts.getOrNull(1)?.trim('"').orEmpty()
            val sec = parts.getOrNull(2).orEmpty().ifBlank { "Saved" }
            if (ssid.isNotBlank()) {
                list += SavedWifiNetwork(networkId = id, ssid = ssid, security = sec)
            }
        }
        list
    }

    suspend fun connectWifi(
        ssid: String,
        security: WifiSecurity,
        password: String?,
        hidden: Boolean
    ): ActionFeedback = withContext(Dispatchers.IO) {
        if (RootCommandExecutor.isRootKnownAvailable()) {
            val res = RootCommandExecutor.execute(
                RootCommand.WifiConnect(
                    ssid = ssid,
                    securityType = security.cmdArg,
                    password = password,
                    hidden = hidden
                )
            )
            val combined = "${res.stdout}\n${res.stderr}".lowercase()
            return@withContext when {
                combined.contains("wrong") || combined.contains("auth") ->
                    ActionFeedback(false, "Wrong password or authentication rejected.")
                combined.contains("not found") || combined.contains("range") ->
                    ActionFeedback(false, "Network out of range or hidden SSID mismatch.")
                res.isSuccess -> {
                    delay(1200)
                    val details = getWifiConnectionDetails()
                    if (details.ssid.isNotBlank() && !details.hasInternet) {
                        ActionFeedback(true, "Connected to $ssid (no internet detected).")
                    } else {
                        ActionFeedback(true, "Connection request sent for $ssid.")
                    }
                }
                else -> ActionFeedback(
                    false,
                    res.readableError ?: "Failed to connect via cmd wifi.",
                    Settings.ACTION_WIFI_SETTINGS
                )
            }
        }

        // Official Android 10+ WifiNetworkSuggestion fallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val builder = WifiNetworkSuggestion.Builder()
                .setSsid(ssid)
                .setIsHiddenSsid(hidden)
            when (security) {
                WifiSecurity.WPA2 -> if (!password.isNullOrEmpty()) builder.setWpa2Passphrase(password)
                WifiSecurity.WPA3 -> if (!password.isNullOrEmpty()) builder.setWpa3Passphrase(password)
                WifiSecurity.OWE -> builder.setIsEnhancedOpen(true)
                WifiSecurity.OPEN -> Unit
            }
            val status = wifiManager.addNetworkSuggestions(listOf(builder.build()))
            return@withContext if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                ActionFeedback(
                    true,
                    "Network suggestion added for $ssid. Android will connect automatically when in range."
                )
            } else {
                ActionFeedback(
                    false,
                    "Could not add Wi-Fi suggestion (code $status). Open system Wi-Fi settings.",
                    Settings.ACTION_WIFI_SETTINGS
                )
            }
        }

        ActionFeedback(false, "Root required to connect programmatically.", Settings.ACTION_WIFI_SETTINGS)
    }

    suspend fun connectSavedWifi(networkId: Int): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.WifiConnectNetworkId(networkId))
        if (res.isSuccess) ActionFeedback(true, "Connecting to saved network #$networkId…")
        else ActionFeedback(false, res.readableError ?: "Could not connect saved network.", Settings.ACTION_WIFI_SETTINGS)
    }

    suspend fun forgetSavedWifi(networkId: Int): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.WifiForgetNetwork(networkId))
        if (res.isSuccess) ActionFeedback(true, "Network forgotten.")
        else ActionFeedback(false, res.readableError ?: "Root required to forget network.", Settings.ACTION_WIFI_SETTINGS)
    }

    suspend fun setWifiAutoJoin(networkId: Int, enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.WifiSetAutoJoin(networkId, enabled))
        if (res.isSuccess) ActionFeedback(true, if (enabled) "Auto-connect enabled" else "Auto-connect disabled")
        else ActionFeedback(false, res.readableError ?: "Failed to update auto-connect.")
    }

    suspend fun applyStaticIpAndProxy(
        ipCidr: String?,
        gateway: String?,
        dns: String?,
        proxyHostPort: String?
    ): ActionFeedback = withContext(Dispatchers.IO) {
        if (!ipCidr.isNullOrBlank() && !gateway.isNullOrBlank() && !dns.isNullOrBlank()) {
            val ipRes = RootCommandExecutor.execute(
                RootCommand.WifiSetStaticIp("wlan0", ipCidr.trim(), gateway.trim(), dns.trim())
            )
            if (!ipRes.isSuccess) {
                return@withContext ActionFeedback(
                    false,
                    ipRes.readableError ?: "Static IP requires Magisk root.",
                    Settings.ACTION_WIFI_SETTINGS
                )
            }
        }
        val proxyRes = RootCommandExecutor.execute(RootCommand.SetHttpProxy(proxyHostPort?.trim()?.ifBlank { null }))
        if (!proxyRes.isSuccess && !proxyHostPort.isNullOrBlank()) {
            return@withContext ActionFeedback(
                false,
                proxyRes.readableError ?: "Proxy update requires Magisk root.",
                Settings.ACTION_WIFI_SETTINGS
            )
        }
        ActionFeedback(true, "Network IP / proxy configuration updated.")
    }

    // ---- Hotspot ----
    fun isHotspotEnabled(): Boolean {
        return try {
            val method = wifiManager.javaClass.getDeclaredMethod("isWifiApEnabled")
            method.isAccessible = true
            (method.invoke(wifiManager) as? Boolean) == true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun setHotspotEnabled(
        enabled: Boolean,
        ssid: String,
        password: String?,
        band: String,
        security: String
    ): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(
            RootCommand.SetHotspotEnabled(
                enabled = enabled,
                ssid = ssid,
                password = password,
                band = band,
                security = security
            )
        )
        if (res.isSuccess) {
            if (enabled) {
                hotspotSessionBaselineBytes = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
            }
            delay(500)
            ActionFeedback(true, if (enabled) "Hotspot started ($ssid)" else "Hotspot stopped")
        } else {
            ActionFeedback(
                false,
                res.readableError ?: "Samsung/Android requires root or system panel for hotspot.",
                Settings.ACTION_WIRELESS_SETTINGS
            )
        }
    }

    suspend fun getHotspotClients(blockedMacs: Set<String>): List<HotspotClient> = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.GetHotspotClients)
        val output = if (res.isSuccess) res.stdout else return@withContext emptyList()
        val clients = mutableListOf<HotspotClient>()
        output.lines().forEach { line ->
            // Example: 192.168.43.120 dev ap0 lladdr aa:bb:cc:dd:ee:ff REACHABLE
            val match = Regex("^([0-9.]+)\\s+dev\\s+(\\S+)\\s+lladdr\\s+([0-9a-fA-F:]{17})\\s+(\\S+)").find(line.trim())
            if (match != null) {
                val ip = match.groupValues[1]
                val iface = match.groupValues[2]
                val mac = match.groupValues[3].uppercase()
                val state = match.groupValues[4]
                if (iface.contains("ap", ignoreCase = true) ||
                    iface.contains("swlan", ignoreCase = true) ||
                    iface.contains("tether", ignoreCase = true) ||
                    ip.startsWith("192.168.43.") ||
                    ip.startsWith("192.168.137.")
                ) {
                    clients += HotspotClient(
                        ipAddress = ip,
                        macAddress = mac,
                        iface = iface,
                        state = state,
                        isBlocked = blockedMacs.contains(mac)
                    )
                }
            }
        }
        clients
    }

    suspend fun setHotspotClientBlocked(mac: String, block: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.BlockHotspotClient(mac, block))
        if (res.isSuccess) {
            ActionFeedback(true, if (block) "Blocked $mac via iptables" else "Unblocked $mac")
        } else {
            ActionFeedback(false, res.readableError ?: "Blocking hotspot clients requires Magisk root.")
        }
    }

    fun getHotspotSessionBytes(): Long {
        if (!isHotspotEnabled() || hotspotSessionBaselineBytes <= 0L) return 0L
        val current = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
        return (current - hotspotSessionBaselineBytes).coerceAtLeast(0L)
    }

    suspend fun verifyHotspotInternet(): Pair<Boolean, Boolean> = withContext(Dispatchers.IO) {
        val forwarding = if (RootCommandExecutor.isRootKnownAvailable()) {
            val res = RootCommandExecutor.execute(RootCommand.CheckHotspotForwarding)
            res.stdout.lines().firstOrNull()?.trim() == "1"
        } else {
            false
        }
        val reachable = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(InetAddress.getByName("1.1.1.1"), 53), 2500)
                true
            }
        } catch (_: Exception) {
            false
        }
        reachable to forwarding
    }

    // ---- Mobile Network & VPN ----
    @SuppressLint("MissingPermission")
    suspend fun getMobileNetworkInfo(): MobileNetworkInfo = withContext(Dispatchers.IO) {
        val airplane = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        val dataEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            PermissionInspector.hasPermission(context, Manifest.permission.READ_PHONE_STATE)
        ) {
            runCatching { telephonyManager.isDataEnabled }.getOrDefault(false)
        } else {
            Settings.Global.getInt(context.contentResolver, "mobile_data", 0) == 1
        }

        val simState = when (telephonyManager.simState) {
            TelephonyManager.SIM_STATE_READY -> "Ready"
            TelephonyManager.SIM_STATE_ABSENT -> "No SIM"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN Locked"
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> "PUK Locked"
            else -> "Not Ready"
        }
        val operator = telephonyManager.networkOperatorName.orEmpty().ifBlank { simState }
        val roaming = runCatching { telephonyManager.isNetworkRoaming }.getOrDefault(false)

        val netType = if (PermissionInspector.hasPermission(context, Manifest.permission.READ_PHONE_STATE)) {
            when (runCatching { telephonyManager.dataNetworkType }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
                TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP,
                TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G HSPA"
                TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_GPRS -> "2G EDGE"
                else -> if (simState == "Ready") "Mobile" else "None"
            }
        } else {
            "Phone permission needed"
        }

        var signalLevel = 0
        var signalDbm: Int? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val ss = telephonyManager.signalStrength
                if (ss != null) {
                    signalLevel = ss.level
                    signalDbm = ss.cellSignalStrengths.firstOrNull()?.dbm
                }
            }
        }

        var apnName = ""
        var apnSummary = ""
        if (RootCommandExecutor.isRootKnownAvailable()) {
            val apnOut = RootCommandExecutor.execute(RootCommand.QueryApns).stdout
            val nameMatch = Regex("name=([^,\\n]+)").find(apnOut)?.groupValues?.getOrNull(1)?.trim()
            val apnMatch = Regex("apn=([^,\\n]+)").find(apnOut)?.groupValues?.getOrNull(1)?.trim()
            val protoMatch = Regex("protocol=([^,\\n]+)").find(apnOut)?.groupValues?.getOrNull(1)?.trim()
            if (!nameMatch.isNullOrBlank()) apnName = nameMatch
            if (!apnMatch.isNullOrBlank()) {
                apnSummary = listOfNotNull(apnMatch, protoMatch).joinToString(" • ")
            }
        }

        MobileNetworkInfo(
            dataEnabled = dataEnabled,
            airplaneMode = airplane,
            operatorName = operator,
            simState = simState,
            networkType = netType,
            signalStrengthDbm = signalDbm,
            signalLevel = signalLevel,
            isRoaming = roaming,
            activeApn = apnName,
            apnSummary = apnSummary
        )
    }

    suspend fun setMobileDataEnabled(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.SetMobileDataEnabled(enabled))
        if (res.isSuccess) {
            delay(400)
            ActionFeedback(true, if (enabled) "Mobile data enabled" else "Mobile data disabled")
        } else {
            ActionFeedback(
                false,
                res.readableError ?: "Toggling mobile data requires Magisk root.",
                Settings.ACTION_DATA_ROAMING_SETTINGS
            )
        }
    }

    suspend fun setAirplaneMode(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.SetAirplaneMode(enabled))
        if (res.isSuccess) {
            delay(400)
            ActionFeedback(true, if (enabled) "Airplane mode enabled" else "Airplane mode disabled")
        } else {
            ActionFeedback(
                false,
                res.readableError ?: "Toggling airplane mode requires Magisk root.",
                Settings.ACTION_AIRPLANE_MODE_SETTINGS
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getPerAppDataUsage(days: Int = 30): List<AppDataUsage> = withContext(Dispatchers.IO) {
        if (!PermissionInspector.hasUsageStatsPermission(context)) return@withContext emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return@withContext emptyList()
        val end = System.currentTimeMillis()
        val start = end - days * 24L * 60L * 60L * 1000L
        val pm = context.packageManager
        val uidTotals = HashMap<Int, Pair<Long, Long>>()

        fun accumulate(networkType: Int) {
            try {
                @Suppress("DEPRECATION")
                val stats = nsm.querySummary(networkType, null, start, end)
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val prev = uidTotals[bucket.uid] ?: (0L to 0L)
                    uidTotals[bucket.uid] = (prev.first + bucket.rxBytes) to (prev.second + bucket.txBytes)
                }
                stats.close()
            } catch (_: Exception) {
            }
        }

        accumulate(ConnectivityManager.TYPE_MOBILE)
        accumulate(ConnectivityManager.TYPE_WIFI)

        val result = mutableListOf<AppDataUsage>()
        for ((uid, pair) in uidTotals) {
            if (pair.first + pair.second <= 0L) continue
            val pkgs = pm.getPackagesForUid(uid) ?: continue
            val pkg = pkgs.firstOrNull() ?: continue
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            result += AppDataUsage(pkg, label, pair.first, pair.second)
        }
        result.sortedByDescending { it.totalBytes }.take(40)
    }

    suspend fun getVpnStatus(): VpnStatusInfo = withContext(Dispatchers.IO) {
        val activeNet = connectivityManager.activeNetwork
        val caps = activeNet?.let { connectivityManager.getNetworkCapabilities(it) }
        var isActive = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        var iface = if (isActive) {
            connectivityManager.getLinkProperties(activeNet)?.interfaceName.orEmpty()
        } else {
            ""
        }
        var alwaysOn = ""

        var savedProfiles = emptyList<String>()

        if (RootCommandExecutor.isRootKnownAvailable()) {
            val out = RootCommandExecutor.execute(RootCommand.ReadVpnStatus).stdout
            val firstLine = out.lines().firstOrNull()?.trim().orEmpty()
            if (firstLine.isNotBlank() && firstLine != "null") {
                alwaysOn = firstLine
            }
            if (!isActive && out.contains("tun0")) {
                isActive = true
                iface = "tun0"
            }
            val profOut = RootCommandExecutor.execute(RootCommand.ListVpnProfiles).stdout
            savedProfiles = profOut.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { raw -> raw.substringAfter("VPN_").ifBlank { raw } }
                .distinct()
        }

        val vpnIntent = Intent(VpnService.SERVICE_INTERFACE)
        val vpnApps = context.packageManager.queryIntentServices(vpnIntent, PackageManager.MATCH_ALL)
            .mapNotNull { ri ->
                val pkg = ri.serviceInfo?.packageName ?: return@mapNotNull null
                val label = runCatching {
                    context.packageManager.getApplicationLabel(
                        context.packageManager.getApplicationInfo(pkg, 0)
                    ).toString()
                }.getOrDefault(pkg)
                VpnAppItem(pkg, label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        VpnStatusInfo(
            isActive = isActive,
            interfaceName = iface,
            alwaysOnPackage = alwaysOn,
            savedProfiles = savedProfiles,
            vpnApps = vpnApps
        )
    }

    suspend fun setAlwaysOnVpn(packageName: String?): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.SetAlwaysOnVpn(packageName))
        if (res.isSuccess) {
            ActionFeedback(
                true,
                if (packageName.isNullOrBlank()) "Always-on VPN cleared" else "Always-on VPN set to $packageName"
            )
        } else {
            ActionFeedback(
                false,
                res.readableError ?: "Changing Always-on VPN requires root or system VPN screen.",
                Settings.ACTION_VPN_SETTINGS
            )
        }
    }

    suspend fun removeAllVpnProfiles(vpnAppPackages: List<String>): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.RemoveAllVpnProfiles(vpnAppPackages))
        if (res.isSuccess) {
            delay(350)
            ActionFeedback(
                true,
                "Removed all built-in VPN profiles, cleared Always-on VPN, and reset VPN app authorizations."
            )
        } else {
            ActionFeedback(
                false,
                res.readableError ?: "Removing VPN profiles requires Magisk root. Delete profiles manually in System VPN settings.",
                Settings.ACTION_VPN_SETTINGS
            )
        }
    }
}
