package com.example.data

import android.Manifest
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import com.example.core.PermissionInspector
import com.example.core.ProtectedPackages
import com.example.core.RootCommand
import com.example.core.RootCommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AppsPermissionsRepository(private val context: Context) {

    private val pm = context.packageManager

    companion object {
        val MANAGED_PERMISSION_GROUPS: List<Pair<String, List<String>>> = listOf(
            "Camera" to listOf(Manifest.permission.CAMERA),
            "Microphone" to listOf(Manifest.permission.RECORD_AUDIO),
            "Location" to listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ),
            "Contacts" to listOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.WRITE_CONTACTS
            ),
            "Phone & Calls" to listOf(
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CALL_LOG
            ),
            "Notifications" to listOf("android.permission.POST_NOTIFICATIONS"),
            "Nearby Devices" to listOf(
                "android.permission.BLUETOOTH_CONNECT",
                "android.permission.BLUETOOTH_SCAN",
                "android.permission.NEARBY_WIFI_DEVICES"
            ),
            "SMS" to listOf(
                Manifest.permission.READ_SMS,
                Manifest.permission.SEND_SMS
            )
        )
    }

    suspend fun getInstalledApps(includeSystem: Boolean): List<InstalledAppItem> = withContext(Dispatchers.IO) {
        val packages = runCatching {
            pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES)
        }.getOrDefault(emptyList())

        val canQueryStorage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            PermissionInspector.hasUsageStatsPermission(context)
        val storageStatsManager = if (canQueryStorage) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else null

        packages.mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!includeSystem && isSystem) return@mapNotNull null

            val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pi.packageName)
            var appSize = 0L
            var dataSize = 0L
            var cacheSize = 0L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && storageStatsManager != null) {
                runCatching {
                    val stats = storageStatsManager.queryStatsForPackage(
                        StorageManager.UUID_DEFAULT,
                        pi.packageName,
                        Process.myUserHandle()
                    )
                    appSize = stats.appBytes
                    dataSize = stats.dataBytes
                    cacheSize = stats.cacheBytes
                }
            }
            if (appSize == 0L) {
                appSize = runCatching { File(ai.sourceDir).length() }.getOrDefault(0L)
            }

            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else {
                @Suppress("DEPRECATION")
                pi.versionCode.toLong()
            }

            InstalledAppItem(
                packageName = pi.packageName,
                label = label,
                versionName = pi.versionName ?: "—",
                versionCode = vCode,
                isSystem = isSystem,
                isEnabled = ai.enabled,
                isProtected = ProtectedPackages.isProtected(pi.packageName),
                appSizeBytes = appSize,
                dataSizeBytes = dataSize,
                cacheSizeBytes = cacheSize
            )
        }.sortedBy { it.label.lowercase() }
    }

    fun launchApp(packageName: String): ActionFeedback {
        val intent = pm.getLaunchIntentForPackage(packageName)
            ?: return ActionFeedback(false, "This package has no launcher activity.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            ActionFeedback(true, "Opened $packageName")
        } catch (e: Exception) {
            ActionFeedback(false, e.message ?: "Could not open app.")
        }
    }

    suspend fun forceStopApp(packageName: String): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.ForceStopApp(packageName))
        if (res.isSuccess) ActionFeedback(true, "Force-stopped $packageName")
        else ActionFeedback(false, res.readableError ?: "Force stop requires Magisk root.", Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    suspend fun setAppDisabled(packageName: String, disable: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.DisableApp(packageName, disable))
        if (res.isSuccess) ActionFeedback(true, if (disable) "Disabled $packageName" else "Enabled $packageName")
        else ActionFeedback(false, res.readableError ?: "Disabling apps requires Magisk root.")
    }

    suspend fun uninstallApp(packageName: String, isSystem: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        if (ProtectedPackages.isProtected(packageName)) {
            return@withContext ActionFeedback(false, "Protected critical system or Magisk package cannot be uninstalled.")
        }
        if (RootCommandExecutor.isRootKnownAvailable()) {
            val res = RootCommandExecutor.execute(RootCommand.UninstallApp(packageName, isSystem))
            if (res.isSuccess) return@withContext ActionFeedback(true, "Uninstalled $packageName")
        }
        if (!isSystem) {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return@withContext ActionFeedback(true, "Opened system uninstaller for $packageName")
        }
        ActionFeedback(false, "Uninstalling system packages requires Magisk root.")
    }

    suspend fun clearCache(packageName: String): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.ClearAppCache(packageName))
        if (res.isSuccess) ActionFeedback(true, "Cleared cache for $packageName")
        else ActionFeedback(false, res.readableError ?: "Clearing another app's cache requires Magisk root.")
    }

    suspend fun clearData(packageName: String): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.ClearAppData(packageName))
        if (res.isSuccess) ActionFeedback(true, "Cleared all data for $packageName")
        else ActionFeedback(false, res.readableError ?: "Clearing app data requires Magisk root.")
    }

    suspend fun getPermissionsForApp(packageName: String): List<AppPermissionEntry> = withContext(Dispatchers.IO) {
        val pi = runCatching {
            pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        }.getOrNull() ?: return@withContext emptyList()
        val requested = pi.requestedPermissions ?: return@withContext emptyList()
        val flags = pi.requestedPermissionsFlags ?: IntArray(requested.size)
        requested.indices.mapNotNull { i ->
            val perm = requested[i]
            val isInteresting = MANAGED_PERMISSION_GROUPS.any { (_, perms) -> perm in perms } ||
                perm.startsWith("android.permission.")
            if (!isInteresting) return@mapNotNull null
            val granted = (flags.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            val shortName = perm.substringAfterLast('.').replace('_', ' ').lowercase()
                .replaceFirstChar { it.uppercase() }
            AppPermissionEntry(permission = perm, shortLabel = shortName, granted = granted)
        }.distinctBy { it.permission }.sortedBy { it.shortLabel }
    }

    suspend fun getAppsForPermissionGroup(groupName: String): List<Pair<InstalledAppItem, List<AppPermissionEntry>>> =
        withContext(Dispatchers.IO) {
            val targetPerms = MANAGED_PERMISSION_GROUPS.firstOrNull { it.first == groupName }?.second
                ?: return@withContext emptyList()
            val packages = runCatching {
                pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            }.getOrDefault(emptyList())

            packages.mapNotNull { pi ->
                val ai = pi.applicationInfo ?: return@mapNotNull null
                val requested = pi.requestedPermissions ?: return@mapNotNull null
                val flags = pi.requestedPermissionsFlags ?: IntArray(requested.size)
                val matching = mutableListOf<AppPermissionEntry>()
                for (i in requested.indices) {
                    val p = requested[i]
                    if (p in targetPerms) {
                        val granted = (flags.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
                        matching += AppPermissionEntry(
                            permission = p,
                            shortLabel = p.substringAfterLast('.').replace('_', ' ').lowercase()
                                .replaceFirstChar { it.uppercase() },
                            granted = granted
                        )
                    }
                }
                if (matching.isEmpty()) return@mapNotNull null
                val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pi.packageName)
                val appItem = InstalledAppItem(
                    packageName = pi.packageName,
                    label = label,
                    versionName = pi.versionName ?: "—",
                    versionCode = 0L,
                    isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    isEnabled = ai.enabled,
                    isProtected = ProtectedPackages.isProtected(pi.packageName),
                    appSizeBytes = 0L,
                    dataSizeBytes = 0L,
                    cacheSizeBytes = 0L
                )
                appItem to matching
            }.sortedWith(
                compareByDescending<Pair<InstalledAppItem, List<AppPermissionEntry>>> { pair ->
                    pair.second.any { it.granted }
                }.thenBy { it.first.label.lowercase() }
            )
        }

    suspend fun setRuntimePermission(packageName: String, permission: String, grant: Boolean): ActionFeedback =
        withContext(Dispatchers.IO) {
            val res = RootCommandExecutor.execute(RootCommand.SetRuntimePermission(packageName, permission, grant))
            if (res.isSuccess) {
                ActionFeedback(true, if (grant) "Granted ${permission.substringAfterLast('.')}" else "Revoked ${permission.substringAfterLast('.')}")
            } else {
                ActionFeedback(false, res.readableError ?: "Changing another app's permissions requires Magisk root.")
            }
        }

    suspend fun getAppOps(packageName: String): List<AppOpEntry> = withContext(Dispatchers.IO) {
        if (!RootCommandExecutor.isRootKnownAvailable()) return@withContext emptyList()
        val res = RootCommandExecutor.execute(RootCommand.GetAppOps(packageName))
        if (!res.isSuccess) return@withContext emptyList()
        val importantOps = setOf(
            "RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND", "CAMERA", "RECORD_AUDIO",
            "FINE_LOCATION", "COARSE_LOCATION", "POST_NOTIFICATION", "SYSTEM_ALERT_WINDOW",
            "WRITE_SETTINGS", "READ_CLIPBOARD", "WAKE_LOCK", "START_FOREGROUND"
        )
        val parsed = mutableListOf<AppOpEntry>()
        res.stdout.lines().forEach { line ->
            val match = Regex("^([A-Z0-9_]+):\\s+([a-z]+)").find(line.trim())
            if (match != null) {
                val op = match.groupValues[1]
                val mode = match.groupValues[2]
                if (op in importantOps) {
                    parsed += AppOpEntry(op, mode)
                }
            }
        }
        // Always ensure key controllable ops are present
        val existing = parsed.map { it.opName }.toSet()
        for (op in listOf("RUN_ANY_IN_BACKGROUND", "CAMERA", "RECORD_AUDIO", "FINE_LOCATION", "WAKE_LOCK")) {
            if (op !in existing) parsed += AppOpEntry(op, "default")
        }
        parsed.sortedBy { it.opName }
    }

    suspend fun setAppOp(packageName: String, opName: String, mode: String): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.SetAppOp(packageName, opName, mode))
        if (res.isSuccess) ActionFeedback(true, "Set $opName to $mode")
        else ActionFeedback(false, res.readableError ?: "AppOps modification requires Magisk root.")
    }
}
