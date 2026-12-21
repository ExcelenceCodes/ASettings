package com.example.ui

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppPreferences
import com.example.core.PermissionInspector
import com.example.core.RootCommandExecutor
import com.example.core.SetupPermissionStatus
import com.example.core.SystemStateMonitor
import com.example.core.ThemeMode
import com.example.core.UserPrefs
import com.example.data.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WifiUiState(
    val isLoading: Boolean = true,
    val enabled: Boolean = false,
    val scanning: Boolean = false,
    val scanResults: List<WifiNetworkItem> = emptyList(),
    val savedNetworks: List<SavedWifiNetwork> = emptyList(),
    val details: WifiConnectionDetails = WifiConnectionDetails()
)

data class BluetoothUiState(
    val isLoading: Boolean = true,
    val enabled: Boolean = false,
    val localName: String = "",
    val scanning: Boolean = false,
    val bondedDevices: List<BluetoothDeviceItem> = emptyList(),
    val discoveredDevices: List<BluetoothDeviceItem> = emptyList()
)

data class HotspotUiState(
    val isLoading: Boolean = true,
    val status: HotspotStatus = HotspotStatus(),
    val verifyingInternet: Boolean = false
)

data class MobileVpnUiState(
    val isLoading: Boolean = true,
    val mobile: MobileNetworkInfo = MobileNetworkInfo(),
    val dataUsage: List<AppDataUsage> = emptyList(),
    val vpn: VpnStatusInfo = VpnStatusInfo()
)

data class AppsUiState(
    val isLoading: Boolean = true,
    val apps: List<InstalledAppItem> = emptyList(),
    val includeSystem: Boolean = false,
    val sortBySize: Boolean = false,
    val searchQuery: String = ""
)

data class PermissionsUiState(
    val isLoading: Boolean = true,
    val byAppMode: Boolean = false,
    val selectedGroup: String = AppsPermissionsRepository.MANAGED_PERMISSION_GROUPS.first().first,
    val groupApps: List<Pair<InstalledAppItem, List<AppPermissionEntry>>> = emptyList(),
    val allApps: List<InstalledAppItem> = emptyList(),
    val selectedApp: InstalledAppItem? = null,
    val selectedAppPerms: List<AppPermissionEntry> = emptyList(),
    val selectedAppOps: List<AppOpEntry> = emptyList()
)

data class SecurityUiState(
    val isLoading: Boolean = true,
    val status: SecurityStatus = SecurityStatus()
)

data class DeviceUiState(
    val isLoading: Boolean = true,
    val status: DeviceStatus = DeviceStatus(),
    val processes: List<RunningProcessItem> = emptyList()
)

class ASettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    val prefs = AppPreferences(ctx)
    val networkRepo = NetworkRepository(ctx)
    val bluetoothRepo = BluetoothRepository(ctx)
    val appsRepo = AppsPermissionsRepository(ctx)
    val deviceRepo = DeviceSecurityRepository(ctx)
    val monitor = SystemStateMonitor(ctx, networkRepo, bluetoothRepo, viewModelScope)

    val userPrefs: StateFlow<UserPrefs> = prefs.prefsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPrefs()
    )

    val dashboardSummary: StateFlow<DashboardSummary> = monitor.dashboardSummary

    private val _setupStatus = MutableStateFlow(PermissionInspector.inspect(ctx, null))
    val setupStatus: StateFlow<SetupPermissionStatus> = _setupStatus.asStateFlow()

    private val _rootChecking = MutableStateFlow(false)
    val rootChecking: StateFlow<Boolean> = _rootChecking.asStateFlow()

    private val _feedback = MutableSharedFlow<ActionFeedback>(extraBufferCapacity = 8)
    val feedback: SharedFlow<ActionFeedback> = _feedback.asSharedFlow()

    private val _wifiState = MutableStateFlow(WifiUiState())
    val wifiState: StateFlow<WifiUiState> = _wifiState.asStateFlow()

    private val _btState = MutableStateFlow(BluetoothUiState())
    val btState: StateFlow<BluetoothUiState> = _btState.asStateFlow()

    private val _hotspotState = MutableStateFlow(HotspotUiState())
    val hotspotState: StateFlow<HotspotUiState> = _hotspotState.asStateFlow()

    private val _mobileVpnState = MutableStateFlow(MobileVpnUiState())
    val mobileVpnState: StateFlow<MobileVpnUiState> = _mobileVpnState.asStateFlow()

    private val _appsState = MutableStateFlow(AppsUiState())
    val appsState: StateFlow<AppsUiState> = _appsState.asStateFlow()

    private val _permsState = MutableStateFlow(PermissionsUiState())
    val permsState: StateFlow<PermissionsUiState> = _permsState.asStateFlow()

    private val _securityState = MutableStateFlow(SecurityUiState())
    val securityState: StateFlow<SecurityUiState> = _securityState.asStateFlow()

    private val _deviceState = MutableStateFlow(DeviceUiState())
    val deviceState: StateFlow<DeviceUiState> = _deviceState.asStateFlow()

    private var btReceiverRegistered = false
    private val btDiscoveryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    } ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    val item = bluetoothRepo.toDeviceItem(device, bonded = false, rssi = rssi)
                    if (!item.bonded) {
                        _btState.update { state ->
                            val updated = (state.discoveredDevices.filterNot { it.address == item.address } + item)
                                .sortedByDescending { it.rssi ?: -120 }
                            state.copy(discoveredDevices = updated)
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _btState.update { it.copy(scanning = false) }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED,
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    refreshBluetooth()
                }
            }
        }
    }

    init {
        refreshPermissionsAndRoot(checkRootIfUnchecked = true)
    }

    fun emitFeedback(fb: ActionFeedback) {
        _feedback.tryEmit(fb)
    }

    // ---- Setup & Theme ----
    fun refreshPermissionsAndRoot(checkRootIfUnchecked: Boolean = false) {
        val currentRoot = _setupStatus.value.rootGranted
        _setupStatus.value = PermissionInspector.inspect(ctx, currentRoot)
        if (checkRootIfUnchecked && currentRoot == null) {
            requestMagiskRoot()
        }
    }

    fun requestMagiskRoot() {
        viewModelScope.launch {
            _rootChecking.value = true
            val granted = RootCommandExecutor.checkRoot(forceRefresh = true)
            _setupStatus.value = PermissionInspector.inspect(ctx, granted)
            _rootChecking.value = false
            emitFeedback(
                if (granted) ActionFeedback(true, "Magisk root granted (uid=0).")
                else ActionFeedback(false, "Root unavailable or denied. Standard controls remain enabled.")
            )
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { prefs.setOnboardingCompleted(true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefs.setDynamicColor(enabled) }
    }

    // ---- Dashboard Quick Toggles ----
    fun toggleWifi(enabled: Boolean) {
        viewModelScope.launch {
            val res = networkRepo.setWifiEnabled(enabled)
            emitFeedback(res)
            refreshWifi()
        }
    }

    fun toggleBluetooth(enabled: Boolean) {
        viewModelScope.launch {
            val res = bluetoothRepo.setEnabled(enabled)
            emitFeedback(res)
            refreshBluetooth()
        }
    }

    fun toggleMobileData(enabled: Boolean) {
        viewModelScope.launch {
            val res = networkRepo.setMobileDataEnabled(enabled)
            emitFeedback(res)
            refreshMobileVpn()
        }
    }

    fun toggleHotspotQuick(enabled: Boolean) {
        viewModelScope.launch {
            val p = userPrefs.value
            val res = networkRepo.setHotspotEnabled(
                enabled = enabled,
                ssid = p.lastHotspotSsid,
                password = null,
                band = p.lastHotspotBand,
                security = p.lastHotspotSecurity
            )
            emitFeedback(res)
            refreshHotspot()
        }
    }

    // ---- Wi-Fi ----
    fun refreshWifi() {
        viewModelScope.launch {
            _wifiState.update { it.copy(isLoading = true) }
            val enabled = networkRepo.isWifiEnabled()
            val scans = if (enabled) networkRepo.getWifiScanResults() else emptyList()
            val saved = networkRepo.getSavedWifiNetworks()
            val details = if (enabled) networkRepo.getWifiConnectionDetails() else WifiConnectionDetails()
            _wifiState.value = WifiUiState(
                isLoading = false,
                enabled = enabled,
                scanning = false,
                scanResults = scans,
                savedNetworks = saved,
                details = details
            )
        }
    }

    fun scanWifi() {
        viewModelScope.launch {
            _wifiState.update { it.copy(scanning = true) }
            val res = networkRepo.triggerWifiScan()
            emitFeedback(res)
            kotlinx.coroutines.delay(1500)
            refreshWifi()
        }
    }

    fun connectWifi(ssid: String, security: WifiSecurity, password: String?, hidden: Boolean) {
        viewModelScope.launch {
            val res = networkRepo.connectWifi(ssid, security, password, hidden)
            emitFeedback(res)
            refreshWifi()
        }
    }

    fun connectSavedWifi(networkId: Int) {
        viewModelScope.launch {
            emitFeedback(networkRepo.connectSavedWifi(networkId))
            refreshWifi()
        }
    }

    fun forgetSavedWifi(networkId: Int) {
        viewModelScope.launch {
            emitFeedback(networkRepo.forgetSavedWifi(networkId))
            refreshWifi()
        }
    }

    fun setWifiAutoJoin(networkId: Int, enabled: Boolean) {
        viewModelScope.launch {
            emitFeedback(networkRepo.setWifiAutoJoin(networkId, enabled))
            refreshWifi()
        }
    }

    fun applyStaticIpAndProxy(ipCidr: String?, gateway: String?, dns: String?, proxy: String?) {
        viewModelScope.launch {
            emitFeedback(networkRepo.applyStaticIpAndProxy(ipCidr, gateway, dns, proxy))
            refreshWifi()
        }
    }

    // ---- Bluetooth ----
    fun registerBluetoothReceiver() {
        if (btReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(btDiscoveryReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(btDiscoveryReceiver, filter)
            }
            btReceiverRegistered = true
        }
    }

    fun unregisterBluetoothReceiver() {
        if (!btReceiverRegistered) return
        bluetoothRepo.cancelDiscovery()
        runCatching { ctx.unregisterReceiver(btDiscoveryReceiver) }
        btReceiverRegistered = false
    }

    fun refreshBluetooth() {
        viewModelScope.launch {
            _btState.update {
                it.copy(
                    isLoading = false,
                    enabled = bluetoothRepo.isEnabled(),
                    localName = bluetoothRepo.getLocalName(),
                    bondedDevices = bluetoothRepo.getBondedDevices()
                )
            }
        }
    }

    fun startBluetoothScan() {
        val res = bluetoothRepo.startDiscovery()
        emitFeedback(res)
        if (res.success) {
            _btState.update { it.copy(scanning = true, discoveredDevices = emptyList()) }
        }
    }

    fun pairBluetoothDevice(address: String, pin: String?) {
        emitFeedback(bluetoothRepo.pairDevice(address, pin))
        refreshBluetooth()
    }

    fun forgetBluetoothDevice(address: String) {
        emitFeedback(bluetoothRepo.forgetDevice(address))
        refreshBluetooth()
    }

    fun toggleBluetoothConnection(address: String, connect: Boolean) {
        emitFeedback(bluetoothRepo.toggleDeviceConnection(address, connect))
        refreshBluetooth()
    }

    fun renamePhoneBluetooth(newName: String) {
        viewModelScope.launch {
            emitFeedback(bluetoothRepo.renameLocalDevice(newName))
            refreshBluetooth()
        }
    }

    fun renamePairedBluetooth(address: String, newAlias: String) {
        emitFeedback(bluetoothRepo.renamePairedDevice(address, newAlias))
        refreshBluetooth()
    }

    // ---- Hotspot ----
    fun refreshHotspot() {
        viewModelScope.launch {
            _hotspotState.update { it.copy(isLoading = true) }
            val p = userPrefs.value
            val enabled = networkRepo.isHotspotEnabled()
            val clients = networkRepo.getHotspotClients(p.blockedHotspotMacs)
            val usedBytes = networkRepo.getHotspotSessionBytes()
            _hotspotState.update {
                it.copy(
                    isLoading = false,
                    status = it.status.copy(
                        enabled = enabled,
                        ssid = p.lastHotspotSsid,
                        security = p.lastHotspotSecurity,
                        band = p.lastHotspotBand,
                        hidden = p.hotspotHidden,
                        clientLimit = p.hotspotClientLimit,
                        autoOffMinutes = p.hotspotAutoOffMinutes,
                        clients = clients,
                        sessionBytesUsed = usedBytes
                    )
                )
            }
        }
    }

    fun saveAndToggleHotspot(
        enabled: Boolean,
        ssid: String,
        password: String?,
        security: String,
        band: String,
        hidden: Boolean,
        clientLimit: Int,
        autoOffMinutes: Int
    ) {
        viewModelScope.launch {
            prefs.updateHotspotConfig(ssid, band, security, hidden, clientLimit, autoOffMinutes)
            val res = networkRepo.setHotspotEnabled(enabled, ssid, password, band, security)
            emitFeedback(res)
            refreshHotspot()
        }
    }

    fun toggleHotspotClientBlock(mac: String, block: Boolean) {
        viewModelScope.launch {
            val res = networkRepo.setHotspotClientBlocked(mac, block)
            if (res.success) prefs.setBlockedHotspotMac(mac, block)
            emitFeedback(res)
            refreshHotspot()
        }
    }

    fun verifyHotspotInternet() {
        viewModelScope.launch {
            _hotspotState.update { it.copy(verifyingInternet = true) }
            val (reachable, forwarding) = networkRepo.verifyHotspotInternet()
            _hotspotState.update {
                it.copy(
                    verifyingInternet = false,
                    status = it.status.copy(
                        internetVerified = reachable,
                        forwardingEnabled = forwarding
                    )
                )
            }
            emitFeedback(
                ActionFeedback(
                    reachable,
                    if (reachable && forwarding) "Internet reachable & IPv4 forwarding active."
                    else if (reachable) "Device has internet (IPv4 forwarding inactive or root needed)."
                    else "Upstream internet check failed."
                )
            )
        }
    }

    // ---- Mobile Network & VPN ----
    fun refreshMobileVpn() {
        viewModelScope.launch {
            _mobileVpnState.update { it.copy(isLoading = true) }
            val mobile = networkRepo.getMobileNetworkInfo()
            val usage = networkRepo.getPerAppDataUsage()
            val vpn = networkRepo.getVpnStatus()
            _mobileVpnState.value = MobileVpnUiState(
                isLoading = false,
                mobile = mobile,
                dataUsage = usage,
                vpn = vpn
            )
        }
    }

    fun setAirplaneMode(enabled: Boolean) {
        viewModelScope.launch {
            emitFeedback(networkRepo.setAirplaneMode(enabled))
            refreshMobileVpn()
        }
    }

    fun setAlwaysOnVpn(packageName: String?) {
        viewModelScope.launch {
            emitFeedback(networkRepo.setAlwaysOnVpn(packageName))
            refreshMobileVpn()
        }
    }

    fun removeAllVpnProfiles() {
        viewModelScope.launch {
            val pkgs = _mobileVpnState.value.vpn.vpnApps.map { it.packageName }
            emitFeedback(networkRepo.removeAllVpnProfiles(pkgs))
            refreshMobileVpn()
        }
    }

    // ---- Apps ----
    fun refreshApps(includeSystem: Boolean = _appsState.value.includeSystem) {
        viewModelScope.launch {
            _appsState.update { it.copy(isLoading = true, includeSystem = includeSystem) }
            val list = appsRepo.getInstalledApps(includeSystem)
            _appsState.update { it.copy(isLoading = false, apps = list) }
        }
    }

    fun setAppsFilter(includeSystem: Boolean? = null, sortBySize: Boolean? = null, query: String? = null) {
        if (includeSystem != null && includeSystem != _appsState.value.includeSystem) {
            refreshApps(includeSystem)
        }
        _appsState.update {
            it.copy(
                sortBySize = sortBySize ?: it.sortBySize,
                searchQuery = query ?: it.searchQuery
            )
        }
    }

    fun launchApp(pkg: String) = emitFeedback(appsRepo.launchApp(pkg))

    fun forceStopApp(pkg: String) {
        viewModelScope.launch { emitFeedback(appsRepo.forceStopApp(pkg)) }
    }

    fun toggleDisableApp(pkg: String, disable: Boolean) {
        viewModelScope.launch {
            emitFeedback(appsRepo.setAppDisabled(pkg, disable))
            refreshApps()
        }
    }

    fun uninstallApp(pkg: String, isSystem: Boolean) {
        viewModelScope.launch {
            emitFeedback(appsRepo.uninstallApp(pkg, isSystem))
            refreshApps()
        }
    }

    fun clearAppCache(pkg: String) {
        viewModelScope.launch {
            emitFeedback(appsRepo.clearCache(pkg))
            refreshApps()
        }
    }

    fun clearAppData(pkg: String) {
        viewModelScope.launch {
            emitFeedback(appsRepo.clearData(pkg))
            refreshApps()
        }
    }

    // ---- Permissions & AppOps ----
    fun refreshPermissionsByGroup(group: String = _permsState.value.selectedGroup) {
        viewModelScope.launch {
            _permsState.update { it.copy(isLoading = true, byAppMode = false, selectedGroup = group) }
            val items = appsRepo.getAppsForPermissionGroup(group)
            _permsState.update { it.copy(isLoading = false, groupApps = items) }
        }
    }

    fun switchPermissionsMode(byApp: Boolean) {
        viewModelScope.launch {
            if (byApp) {
                _permsState.update { it.copy(isLoading = true, byAppMode = true) }
                val apps = appsRepo.getInstalledApps(includeSystem = false)
                _permsState.update { it.copy(isLoading = false, allApps = apps) }
            } else {
                refreshPermissionsByGroup()
            }
        }
    }

    fun inspectAppPermissions(app: InstalledAppItem) {
        viewModelScope.launch {
            _permsState.update { it.copy(selectedApp = app) }
            val perms = appsRepo.getPermissionsForApp(app.packageName)
            val ops = appsRepo.getAppOps(app.packageName)
            _permsState.update { it.copy(selectedAppPerms = perms, selectedAppOps = ops) }
        }
    }

    fun clearSelectedPermissionApp() {
        _permsState.update { it.copy(selectedApp = null, selectedAppPerms = emptyList(), selectedAppOps = emptyList()) }
    }

    fun toggleRuntimePermission(packageName: String, permission: String, grant: Boolean) {
        viewModelScope.launch {
            emitFeedback(appsRepo.setRuntimePermission(packageName, permission, grant))
            val selected = _permsState.value.selectedApp
            if (selected != null && selected.packageName == packageName) {
                inspectAppPermissions(selected)
            } else {
                refreshPermissionsByGroup()
            }
        }
    }

    fun setAppOpMode(packageName: String, opName: String, mode: String) {
        viewModelScope.launch {
            emitFeedback(appsRepo.setAppOp(packageName, opName, mode))
            _permsState.value.selectedApp?.let { inspectAppPermissions(it) }
        }
    }

    // ---- Security ----
    fun refreshSecurity() {
        viewModelScope.launch {
            _securityState.update { it.copy(isLoading = true) }
            val status = deviceRepo.getSecurityStatus()
            _securityState.value = SecurityUiState(isLoading = false, status = status)
        }
    }

    fun setScreenTimeout(ms: Int) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setScreenTimeout(ms))
            refreshSecurity()
        }
    }

    fun setLockScreenNotifications(mode: String) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setLockScreenNotifications(mode))
            refreshSecurity()
        }
    }

    // ---- Device ----
    fun refreshDevice() {
        viewModelScope.launch {
            _deviceState.update { it.copy(isLoading = true) }
            val status = deviceRepo.getDeviceStatus()
            val procs = deviceRepo.getRunningProcesses()
            _deviceState.value = DeviceUiState(isLoading = false, status = status, processes = procs)
        }
    }

    fun setBrightness(v: Int) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setBrightness(v))
            _deviceState.update { it.copy(status = it.status.copy(brightness = v, autoBrightness = false)) }
        }
    }

    fun setAutoBrightness(enabled: Boolean) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setAutoBrightness(enabled))
            refreshDevice()
        }
    }

    fun setAutoRotate(enabled: Boolean) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setAutoRotate(enabled))
            refreshDevice()
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setFontScale(scale))
            refreshDevice()
        }
    }

    fun setSystemDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setSystemDarkMode(enabled))
            refreshDevice()
        }
    }

    fun setStreamVolume(streamType: Int, volume: Int) {
        deviceRepo.setStreamVolume(streamType, volume)
        viewModelScope.launch {
            val st = deviceRepo.getDeviceStatus()
            _deviceState.update { it.copy(status = st) }
        }
    }

    fun setDndEnabled(enabled: Boolean) {
        emitFeedback(deviceRepo.setDndEnabled(enabled))
        refreshDevice()
    }

    fun setBatterySaver(enabled: Boolean) {
        viewModelScope.launch {
            emitFeedback(deviceRepo.setBatterySaver(enabled))
            refreshDevice()
        }
    }

    override fun onCleared() {
        unregisterBluetoothReceiver()
        super.onCleared()
    }
}
