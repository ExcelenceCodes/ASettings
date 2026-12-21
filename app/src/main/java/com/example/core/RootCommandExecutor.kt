package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Structured result from a fixed root command execution.
 * Passwords are never included in command descriptions or logs.
 */
data class CommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean = false,
    val rootAvailable: Boolean = true,
    val readableError: String? = null
) {
    val isSuccess: Boolean get() = rootAvailable && !timedOut && exitCode == 0
}

/**
 * Protects Magisk and critical Android/Samsung system packages from accidental
 * disable, uninstall, force-stop, or data wipe.
 */
object ProtectedPackages {
    private val exactProtected = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.providers.settings",
        "com.android.providers.telephony",
        "com.android.settings",
        "com.android.shell",
        "com.android.bluetooth",
        "com.android.networkstack",
        "com.android.networkstack.tethering",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.sec.android.app.launcher",
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.topjohnwu.magisk",
        "io.github.vvb2060.magisk",
        "io.github.huskydg.magisk",
        "me.weishu.kernelsu",
        "com.aistudio.asettings.k7m2px",
        "com.example"
    )

    private val protectedPrefixes = listOf(
        "com.topjohnwu.magisk",
        "com.android.providers.media",
        "com.android.internal"
    )

    fun isProtected(packageName: String): Boolean {
        val normalized = packageName.trim()
        if (normalized in exactProtected) return true
        if (normalized.contains("magisk", ignoreCase = true)) return true
        return protectedPrefixes.any { normalized.startsWith(it) }
    }
}

/**
 * Strict, validated fixed-command catalog.
 * Arbitrary free-form shell execution is impossible by design.
 */
sealed class RootCommand(val timeoutMs: Long = 4500L) {
    data object CheckRoot : RootCommand(3000L)

    // Wi-Fi
    data class SetWifiEnabled(val enabled: Boolean) : RootCommand()
    data object WifiScan : RootCommand()
    data object WifiStatus : RootCommand()
    data object WifiListNetworks : RootCommand()
    data class WifiConnect(
        val ssid: String,
        val securityType: String, // "open", "owe", "wpa2", "wpa3"
        val password: String? = null,
        val hidden: Boolean = false
    ) : RootCommand(7000L)
    data class WifiConnectNetworkId(val networkId: Int) : RootCommand(6000L)
    data class WifiForgetNetwork(val networkId: Int) : RootCommand()
    data class WifiSetAutoJoin(val networkId: Int, val enabled: Boolean) : RootCommand()
    data class WifiSetStaticIp(
        val interfaceName: String,
        val ipCidr: String,
        val gateway: String,
        val dns: String
    ) : RootCommand()
    data class SetHttpProxy(val hostPort: String?) : RootCommand()
    data object DumpWifiIpDetails : RootCommand()

    // Bluetooth
    data class SetBluetoothEnabled(val enabled: Boolean) : RootCommand()
    data class SetBluetoothName(val name: String) : RootCommand()

    // Hotspot & Tethering
    data class SetHotspotEnabled(
        val enabled: Boolean,
        val ssid: String? = null,
        val password: String? = null,
        val band: String = "2", // "2" or "5"
        val security: String = "wpa2" // "open", "wpa2", "wpa3"
    ) : RootCommand(6000L)
    data object GetHotspotClients : RootCommand()
    data class BlockHotspotClient(val mac: String, val block: Boolean) : RootCommand()
    data object CheckHotspotForwarding : RootCommand()

    // Mobile Network & VPN
    data class SetMobileDataEnabled(val enabled: Boolean) : RootCommand()
    data class SetAirplaneMode(val enabled: Boolean) : RootCommand()
    data object QueryApns : RootCommand()
    data object ReadVpnStatus : RootCommand()
    data object ListVpnProfiles : RootCommand()
    data class SetAlwaysOnVpn(val packageName: String?) : RootCommand()
    data class RemoveAllVpnProfiles(val vpnAppPackages: List<String>) : RootCommand(8000L)

    // Apps
    data class ForceStopApp(val packageName: String) : RootCommand()
    data class DisableApp(val packageName: String, val disable: Boolean) : RootCommand()
    data class UninstallApp(val packageName: String, val isSystem: Boolean) : RootCommand(8000L)
    data class ClearAppCache(val packageName: String) : RootCommand()
    data class ClearAppData(val packageName: String) : RootCommand()

    // Permissions & AppOps
    data class SetRuntimePermission(
        val packageName: String,
        val permission: String,
        val grant: Boolean
    ) : RootCommand()
    data class GetAppOps(val packageName: String) : RootCommand()
    data class SetAppOp(
        val packageName: String,
        val op: String,
        val mode: String // "allow", "ignore", "deny", "foreground", "default"
    ) : RootCommand()

    // Settings (system / secure / global)
    data class GetSetting(val namespace: String, val key: String) : RootCommand()
    data class PutSetting(val namespace: String, val key: String, val value: String) : RootCommand()

    // Device & Diagnostics
    data class SetNightMode(val mode: String) : RootCommand() // "yes", "no", "auto"
    data class SetBatterySaver(val enabled: Boolean) : RootCommand()
    data object ListRunningProcesses : RootCommand()
}

/**
 * Single validated shell layer for Magisk root commands.
 * Never logs passwords, never accepts free-form strings, always enforces timeouts.
 */
object RootCommandExecutor {

    @Volatile
    private var cachedRootAvailable: Boolean? = null

    private val packageRegex = Regex("^[a-zA-Z0-9._]{2,128}$")
    private val permissionRegex = Regex("^[a-zA-Z0-9._]{4,128}$")
    private val settingKeyRegex = Regex("^[a-zA-Z0-9_.-]{1,80}$")
    private val macRegex = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
    private val ipCidrRegex = Regex("^[0-9]{1,3}(\\.[0-9]{1,3}){3}(/[0-9]{1,2})?$")
    private val hostPortRegex = Regex("^[a-zA-Z0-9.-]{1,120}:[0-9]{1,5}$")
    private val opRegex = Regex("^[A-Z0-9_]{3,64}$")
    private val ifaceRegex = Regex("^[a-zA-Z0-9_-]{2,20}$")

    fun isRootKnownAvailable(): Boolean = cachedRootAvailable == true

    fun shellQuote(input: String): String {
        return "'" + input.replace("'", "'\\''") + "'"
    }

    suspend fun checkRoot(forceRefresh: Boolean = false): Boolean {
        if (!forceRefresh && cachedRootAvailable != null) {
            return cachedRootAvailable == true
        }
        val result = execute(RootCommand.CheckRoot, bypassCache = true)
        val granted = result.exitCode == 0 && result.stdout.contains("uid=0")
        cachedRootAvailable = granted
        return granted
    }

    suspend fun execute(command: RootCommand, bypassCache: Boolean = false): CommandResult =
        withContext(Dispatchers.IO) {
            if (!bypassCache && cachedRootAvailable == false) {
                return@withContext CommandResult(
                    exitCode = -1,
                    stdout = "",
                    stderr = "Root unavailable",
                    rootAvailable = false,
                    readableError = "Root access is unavailable on this device."
                )
            }

            val built = buildSafeCommand(command)
            if (built.error != null) {
                return@withContext CommandResult(
                    exitCode = -2,
                    stdout = "",
                    stderr = built.error,
                    rootAvailable = cachedRootAvailable ?: true,
                    readableError = built.error
                )
            }

            val script = built.script ?: return@withContext CommandResult(
                exitCode = -2,
                stdout = "",
                stderr = "Unsupported command",
                readableError = "Unsupported system command."
            )

            var process: Process? = null
            try {
                process = ProcessBuilder("su", "-c", script).start()
                val stdoutBuilder = StringBuilder()
                val stderrBuilder = StringBuilder()

                val outThread = Thread {
                    try {
                        BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                stdoutBuilder.appendLine(line)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                val errThread = Thread {
                    try {
                        BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                stderrBuilder.appendLine(line)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                outThread.start()
                errThread.start()

                val finished = process.waitFor(command.timeoutMs, TimeUnit.MILLISECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    return@withContext CommandResult(
                        exitCode = -3,
                        stdout = stdoutBuilder.toString().trim(),
                        stderr = "Command timed out after ${command.timeoutMs}ms",
                        timedOut = true,
                        rootAvailable = true,
                        readableError = "System command timed out."
                    )
                }

                outThread.join(500)
                errThread.join(500)

                val exitCode = process.exitValue()
                val stdout = stdoutBuilder.toString().trim()
                val stderr = stderrBuilder.toString().trim()

                if (command is RootCommand.CheckRoot) {
                    cachedRootAvailable = (exitCode == 0 && stdout.contains("uid=0"))
                }

                val readable = when {
                    exitCode == 0 -> null
                    stderr.contains("Permission denied", ignoreCase = true) ||
                        stderr.contains("not allowed", ignoreCase = true) ->
                        "Magisk root permission was denied."
                    stderr.contains("Unknown command", ignoreCase = true) ->
                        "Android/Samsung firmware does not expose this shell command."
                    stderr.isNotBlank() -> stderr.lines().first().take(140)
                    else -> "Command exited with code $exitCode."
                }

                CommandResult(
                    exitCode = exitCode,
                    stdout = stdout,
                    stderr = stderr,
                    timedOut = false,
                    rootAvailable = cachedRootAvailable ?: true,
                    readableError = readable
                )
            } catch (e: Exception) {
                if (command is RootCommand.CheckRoot || e.message?.contains("su") == true) {
                    cachedRootAvailable = false
                }
                CommandResult(
                    exitCode = -1,
                    stdout = "",
                    stderr = e.message ?: "su binary not found",
                    rootAvailable = false,
                    readableError = "Root unavailable (Magisk su not found)."
                )
            } finally {
                process?.destroy()
            }
        }

    private data class BuiltCommand(val script: String? = null, val error: String? = null)

    private fun buildSafeCommand(cmd: RootCommand): BuiltCommand {
        return when (cmd) {
            is RootCommand.CheckRoot -> BuiltCommand("id")

            is RootCommand.SetWifiEnabled -> BuiltCommand(
                if (cmd.enabled) "cmd wifi set-wifi-enabled enabled || svc wifi enable"
                else "cmd wifi set-wifi-enabled disabled || svc wifi disable"
            )

            is RootCommand.WifiScan -> BuiltCommand("cmd wifi start-scan")
            is RootCommand.WifiStatus -> BuiltCommand("cmd wifi status")
            is RootCommand.WifiListNetworks -> BuiltCommand("cmd wifi list-networks")

            is RootCommand.WifiConnect -> {
                if (cmd.ssid.isBlank() || cmd.ssid.length > 64) {
                    return BuiltCommand(error = "Invalid SSID length.")
                }
                val sec = cmd.securityType.lowercase()
                if (sec !in setOf("open", "owe", "wpa2", "wpa3")) {
                    return BuiltCommand(error = "Unsupported Wi-Fi security type.")
                }
                val hiddenFlag = if (cmd.hidden) " -h" else ""
                val quotedSsid = shellQuote(cmd.ssid)
                val script = when (sec) {
                    "open", "owe" -> "cmd wifi connect-network $quotedSsid $sec$hiddenFlag"
                    else -> {
                        val pass = cmd.password ?: ""
                        if (pass.length < 8 || pass.length > 63) {
                            return BuiltCommand(error = "WPA2/WPA3 passphrase must be 8–63 characters.")
                        }
                        "cmd wifi connect-network $quotedSsid $sec ${shellQuote(pass)}$hiddenFlag"
                    }
                }
                BuiltCommand(script)
            }

            is RootCommand.WifiConnectNetworkId -> {
                if (cmd.networkId < 0) return BuiltCommand(error = "Invalid network ID.")
                BuiltCommand("cmd wifi connect-network-id ${cmd.networkId}")
            }

            is RootCommand.WifiForgetNetwork -> {
                if (cmd.networkId < 0) return BuiltCommand(error = "Invalid network ID.")
                BuiltCommand("cmd wifi forget-network ${cmd.networkId}")
            }

            is RootCommand.WifiSetAutoJoin -> {
                if (cmd.networkId < 0) return BuiltCommand(error = "Invalid network ID.")
                val state = if (cmd.enabled) "enabled" else "disabled"
                BuiltCommand("cmd wifi set-auto-join ${cmd.networkId} $state")
            }

            is RootCommand.WifiSetStaticIp -> {
                if (!ifaceRegex.matches(cmd.interfaceName) ||
                    !ipCidrRegex.matches(cmd.ipCidr) ||
                    !ipCidrRegex.matches(cmd.gateway) ||
                    !ipCidrRegex.matches(cmd.dns)
                ) {
                    return BuiltCommand(error = "Invalid static IP configuration format.")
                }
                BuiltCommand(
                    "ip addr replace ${shellQuote(cmd.ipCidr)} dev ${shellQuote(cmd.interfaceName)} && " +
                        "ip route replace default via ${shellQuote(cmd.gateway)} dev ${shellQuote(cmd.interfaceName)} && " +
                        "ndc resolver setnetdns ${shellQuote(cmd.interfaceName)} '' ${shellQuote(cmd.dns)}"
                )
            }

            is RootCommand.SetHttpProxy -> {
                if (cmd.hostPort.isNullOrBlank()) {
                    BuiltCommand("settings put global http_proxy :0")
                } else {
                    if (!hostPortRegex.matches(cmd.hostPort.trim())) {
                        return BuiltCommand(error = "Proxy must be formatted as host:port.")
                    }
                    BuiltCommand("settings put global http_proxy ${shellQuote(cmd.hostPort.trim())}")
                }
            }

            is RootCommand.DumpWifiIpDetails -> BuiltCommand("ip addr show wlan0; ip route show dev wlan0; getprop net.dns1; getprop net.dns2")

            is RootCommand.SetBluetoothEnabled -> BuiltCommand(
                if (cmd.enabled) "svc bluetooth enable" else "svc bluetooth disable"
            )

            is RootCommand.SetBluetoothName -> {
                val trimmed = cmd.name.trim()
                if (trimmed.isEmpty() || trimmed.length > 48) {
                    return BuiltCommand(error = "Device name must be 1–48 characters.")
                }
                BuiltCommand("settings put secure bluetooth_name ${shellQuote(trimmed)}")
            }

            is RootCommand.SetHotspotEnabled -> {
                if (!cmd.enabled) {
                    BuiltCommand("cmd wifi stop-softap || cmd tethering stop-tethering wifi")
                } else {
                    val ssid = cmd.ssid?.trim().orEmpty()
                    if (ssid.isNotEmpty() && ssid.length <= 32) {
                        val bandFlag = if (cmd.band == "5") "5" else "2"
                        val sec = cmd.security.lowercase()
                        val pass = cmd.password.orEmpty()
                        val passArg = if (sec == "open") "" else {
                            if (pass.length < 8 || pass.length > 63) {
                                return BuiltCommand(error = "Hotspot password must be 8–63 characters.")
                            }
                            " -p ${shellQuote(pass)}"
                        }
                        val secArg = when (sec) {
                            "open" -> "open"
                            "wpa3" -> "wpa3"
                            else -> "wpa2"
                        }
                        BuiltCommand("cmd wifi start-softap ${shellQuote(ssid)} $secArg$passArg -b $bandFlag")
                    } else {
                        BuiltCommand("cmd tethering start-tethering wifi")
                    }
                }
            }

            is RootCommand.GetHotspotClients -> BuiltCommand("ip neigh show")

            is RootCommand.BlockHotspotClient -> {
                if (!macRegex.matches(cmd.mac)) {
                    return BuiltCommand(error = "Invalid MAC address.")
                }
                val op = if (cmd.block) "-I" else "-D"
                BuiltCommand("iptables $op FORWARD -m mac --mac-source ${shellQuote(cmd.mac)} -j DROP")
            }

            is RootCommand.CheckHotspotForwarding -> BuiltCommand("cat /proc/sys/net/ipv4/ip_forward; ip rule list | head -n 10")

            is RootCommand.SetMobileDataEnabled -> BuiltCommand(
                if (cmd.enabled) "svc data enable" else "svc data disable"
            )

            is RootCommand.SetAirplaneMode -> {
                val value = if (cmd.enabled) "1" else "0"
                val boolVal = if (cmd.enabled) "true" else "false"
                BuiltCommand(
                    "settings put global airplane_mode_on $value && " +
                        "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state $boolVal"
                )
            }

            is RootCommand.QueryApns -> BuiltCommand(
                "content query --uri content://telephony/carriers/preferapn --projection name:apn:type:protocol:current"
            )

            is RootCommand.ReadVpnStatus -> BuiltCommand("settings get secure always_on_vpn_app; ip addr show tun0 2>/dev/null || true")

            is RootCommand.ListVpnProfiles -> BuiltCommand(
                "for d in /data/misc/vpn/user_0 /data/misc/vpn /data/misc/vpn/profiles /data/misc/keystore/user_0; do " +
                    "[ -d \"\$d\" ] && ls -1 \"\$d\" 2>/dev/null | grep -E 'VPN_|LOCKDOWN_VPN' || true; " +
                    "done"
            )

            is RootCommand.SetAlwaysOnVpn -> {
                if (cmd.packageName.isNullOrBlank()) {
                    BuiltCommand("settings delete secure always_on_vpn_app; settings put secure always_on_vpn_lockdown 0")
                } else {
                    if (!packageRegex.matches(cmd.packageName)) {
                        return BuiltCommand(error = "Invalid VPN package name.")
                    }
                    BuiltCommand("settings put secure always_on_vpn_app ${shellQuote(cmd.packageName)}")
                }
            }

            is RootCommand.RemoveAllVpnProfiles -> {
                val safePkgs = cmd.vpnAppPackages.filter { packageRegex.matches(it) && !ProtectedPackages.isProtected(it) }
                val sb = StringBuilder()
                // Clear always-on and lockdown VPN settings
                sb.append("settings delete secure always_on_vpn_app; ")
                sb.append("settings put secure always_on_vpn_lockdown 0; ")
                sb.append("settings delete secure always_on_vpn_lockdown_whitelist; ")
                // Remove built-in/legacy VPN profile files (strictly VPN_* / LOCKDOWN_VPN entries only)
                sb.append("rm -f /data/misc/vpn/user_0/VPN_* /data/misc/vpn/user_0/LOCKDOWN_VPN ")
                sb.append("/data/misc/vpn/VPN_* /data/misc/vpn/LOCKDOWN_VPN ")
                sb.append("/data/misc/vpn/profiles/VPN_* /data/misc/keystore/user_0/*_VPN_* /data/misc/keystore/user_0/*_LOCKDOWN_VPN 2>/dev/null || true; ")
                // Stop active tun/ppp VPN interfaces if present
                sb.append("ip link set dev tun0 down 2>/dev/null || true; ")
                sb.append("ip link set dev ppp0 down 2>/dev/null || true; ")
                // Revoke VPN activation AppOps for installed VPN client apps
                for (pkg in safePkgs) {
                    val qPkg = shellQuote(pkg)
                    sb.append("appops set $qPkg ACTIVATE_VPN default 2>/dev/null || true; ")
                    sb.append("appops set $qPkg ACTIVATE_PLATFORM_VPN default 2>/dev/null || true; ")
                    sb.append("am force-stop $qPkg 2>/dev/null || true; ")
                }
                sb.append("echo VPN_PROFILES_CLEARED")
                BuiltCommand(sb.toString())
            }

            is RootCommand.ForceStopApp -> {
                if (!packageRegex.matches(cmd.packageName)) return BuiltCommand(error = "Invalid package name.")
                if (ProtectedPackages.isProtected(cmd.packageName)) {
                    return BuiltCommand(error = "Protected critical system or Magisk package cannot be force-stopped.")
                }
                BuiltCommand("am force-stop ${shellQuote(cmd.packageName)}")
            }

            is RootCommand.DisableApp -> {
                if (!packageRegex.matches(cmd.packageName)) return BuiltCommand(error = "Invalid package name.")
                if (cmd.disable && ProtectedPackages.isProtected(cmd.packageName)) {
                    return BuiltCommand(error = "Protected critical system or Magisk package cannot be disabled.")
                }
                val action = if (cmd.disable) "disable-user --user 0" else "enable"
                BuiltCommand("pm $action ${shellQuote(cmd.packageName)}")
            }

            is RootCommand.UninstallApp -> {
                if (!packageRegex.matches(cmd.packageName)) return BuiltCommand(error = "Invalid package name.")
                if (ProtectedPackages.isProtected(cmd.packageName)) {
                    return BuiltCommand(error = "Protected critical system or Magisk package cannot be uninstalled.")
                }
                val script = if (cmd.isSystem) {
                    "pm uninstall --user 0 ${shellQuote(cmd.packageName)}"
                } else {
                    "pm uninstall ${shellQuote(cmd.packageName)}"
                }
                BuiltCommand(script)
            }

            is RootCommand.ClearAppCache -> {
                if (!packageRegex.matches(cmd.packageName)) return BuiltCommand(error = "Invalid package name.")
                BuiltCommand("rm -rf /data/user/0/${cmd.packageName}/cache/* /data/user/0/${cmd.packageName}/code_cache/*")
            }

            is RootCommand.ClearAppData -> {
                if (!packageRegex.matches(cmd.packageName)) return BuiltCommand(error = "Invalid package name.")
                if (ProtectedPackages.isProtected(cmd.packageName)) {
                    return BuiltCommand(error = "Protected critical system or Magisk package data cannot be cleared.")
                }
                BuiltCommand("pm clear ${shellQuote(cmd.packageName)}")
            }

            is RootCommand.SetRuntimePermission -> {
                if (!packageRegex.matches(cmd.packageName) || !permissionRegex.matches(cmd.permission)) {
                    return BuiltCommand(error = "Invalid package or permission name.")
                }
                val verb = if (cmd.grant) "grant" else "revoke"
                BuiltCommand("pm $verb ${shellQuote(cmd.packageName)} ${shellQuote(cmd.permission)}")
            }

            is RootCommand.GetAppOps -> {
                if (!packageRegex.matches(cmd.packageName)) return BuiltCommand(error = "Invalid package name.")
                BuiltCommand("appops get ${shellQuote(cmd.packageName)}")
            }

            is RootCommand.SetAppOp -> {
                if (!packageRegex.matches(cmd.packageName) || !opRegex.matches(cmd.op)) {
                    return BuiltCommand(error = "Invalid AppOp target.")
                }
                if (cmd.mode !in setOf("allow", "ignore", "deny", "foreground", "default")) {
                    return BuiltCommand(error = "Invalid AppOp mode.")
                }
                BuiltCommand("appops set ${shellQuote(cmd.packageName)} ${cmd.op} ${cmd.mode}")
            }

            is RootCommand.GetSetting -> {
                if (cmd.namespace !in setOf("system", "secure", "global") || !settingKeyRegex.matches(cmd.key)) {
                    return BuiltCommand(error = "Invalid setting key.")
                }
                BuiltCommand("settings get ${cmd.namespace} ${cmd.key}")
            }

            is RootCommand.PutSetting -> {
                if (cmd.namespace !in setOf("system", "secure", "global") || !settingKeyRegex.matches(cmd.key)) {
                    return BuiltCommand(error = "Invalid setting key.")
                }
                if (cmd.value.length > 120) return BuiltCommand(error = "Setting value too long.")
                BuiltCommand("settings put ${cmd.namespace} ${cmd.key} ${shellQuote(cmd.value)}")
            }

            is RootCommand.SetNightMode -> {
                if (cmd.mode !in setOf("yes", "no", "auto")) return BuiltCommand(error = "Invalid night mode.")
                BuiltCommand("cmd uimode night ${cmd.mode}")
            }

            is RootCommand.SetBatterySaver -> {
                val v = if (cmd.enabled) "1" else "0"
                BuiltCommand("settings put global low_power $v")
            }

            is RootCommand.ListRunningProcesses -> BuiltCommand("ps -A -o PID,RSS,NAME | sort -k2 -nr | head -n 30")
        }
    }
}
