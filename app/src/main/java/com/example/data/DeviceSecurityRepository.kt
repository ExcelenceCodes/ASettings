package com.example.data

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.example.core.RootCommand
import com.example.core.RootCommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class DeviceSecurityRepository(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val devicePolicyManager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    // ---- Security ----
    suspend fun getSecurityStatus(): SecurityStatus = withContext(Dispatchers.IO) {
        val timeout = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_OFF_TIMEOUT,
            60_000
        )
        val showNotif = Settings.Secure.getInt(context.contentResolver, "lock_screen_show_notifications", 1)
        val allowPrivate = Settings.Secure.getInt(context.contentResolver, "lock_screen_allow_private_notifications", 1)
        val lockNotifMode = when {
            showNotif == 0 -> "Hide all"
            allowPrivate == 0 -> "Hide sensitive content"
            else -> "Show all content"
        }

        val encryptionStatus = when (devicePolicyManager.storageEncryptionStatus) {
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> "File-based encrypted"
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE -> "Encrypted"
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY -> "Encrypted (default key)"
            DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> "Not encrypted"
            else -> "Unknown"
        }

        val admins = runCatching {
            devicePolicyManager.activeAdmins.orEmpty().map { cn ->
                val pkg = cn.packageName
                runCatching {
                    context.packageManager.getApplicationLabel(
                        context.packageManager.getApplicationInfo(pkg, 0)
                    ).toString() + " ($pkg)"
                }.getOrDefault(pkg)
            }
        }.getOrDefault(emptyList())

        val unknownSources = runCatching {
            context.packageManager.getInstalledPackages(android.content.pm.PackageManager.GET_PERMISSIONS)
                .count { pi ->
                    pi.requestedPermissions?.contains(android.Manifest.permission.REQUEST_INSTALL_PACKAGES) == true
                }
        }.getOrDefault(0)

        SecurityStatus(
            screenTimeoutMs = timeout,
            lockScreenNotifMode = lockNotifMode,
            isDeviceSecure = keyguardManager.isDeviceSecure,
            isKeyguardLocked = keyguardManager.isKeyguardLocked,
            biometricsSummary = if (keyguardManager.isDeviceSecure) "Screen lock active (manage biometrics in system)" else "No screen lock set",
            encryptionStatus = encryptionStatus,
            securityPatch = Build.VERSION.SECURITY_PATCH,
            deviceAdmins = admins,
            unknownInstallSourcesCount = unknownSources
        )
    }

    suspend fun setScreenTimeout(timeoutMs: Int): ActionFeedback = withContext(Dispatchers.IO) {
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, timeoutMs)
            }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, "Screen timeout updated.")
        }
        val rootRes = RootCommandExecutor.execute(RootCommand.PutSetting("system", "screen_off_timeout", timeoutMs.toString()))
        if (rootRes.isSuccess) ActionFeedback(true, "Screen timeout updated via root.")
        else ActionFeedback(false, "Grant Modify System Settings or root.", Settings.ACTION_DISPLAY_SETTINGS)
    }

    suspend fun setLockScreenNotifications(mode: String): ActionFeedback = withContext(Dispatchers.IO) {
        val (show, allowPrivate) = when (mode) {
            "Hide all" -> "0" to "0"
            "Hide sensitive content" -> "1" to "0"
            else -> "1" to "1"
        }
        val r1 = RootCommandExecutor.execute(RootCommand.PutSetting("secure", "lock_screen_show_notifications", show))
        val r2 = RootCommandExecutor.execute(RootCommand.PutSetting("secure", "lock_screen_allow_private_notifications", allowPrivate))
        if (r1.isSuccess && r2.isSuccess) ActionFeedback(true, "Lock-screen notifications set to: $mode")
        else ActionFeedback(false, "Requires Magisk root or system notification settings.", Settings.ACTION_SETTINGS)
    }

    // ---- Device Status ----
    suspend fun getDeviceStatus(): DeviceStatus = withContext(Dispatchers.IO) {
        val brightness = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val autoBrightness = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        val autoRotate = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
        val fontScale = Settings.System.getFloat(context.contentResolver, Settings.System.FONT_SCALE, 1.0f)
        val darkMode = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        val ringtoneTitle = runCatching {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
            uri?.let { RingtoneManager.getRingtone(context, it)?.getTitle(context) }
        }.getOrNull().orEmpty().ifBlank { "Default" }

        val dndEnabled = notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

        val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val battLevel = battIntent?.let {
            val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0 && s > 0) (l * 100) / s else 0
        } ?: 0
        val battStatus = battIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = battStatus == BatteryManager.BATTERY_STATUS_CHARGING || battStatus == BatteryManager.BATTERY_STATUS_FULL
        val healthInt = battIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val healthLabel = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        val tempC = (battIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val voltageMv = battIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalStorage = statFs.totalBytes
        val usedStorage = totalStorage - statFs.availableBytes

        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalRam = memInfo.totalMem
        val usedRam = totalRam - memInfo.availMem

        val cores = Runtime.getRuntime().availableProcessors()
        val freqs = readCpuFrequencies(cores)
        val cpuModel = readCpuHardware()

        val autoTime = Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1) == 1
        val dateStr = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date()) +
            " (${TimeZone.getDefault().id})"

        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val currentIme = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringAfterLast('/')?.trimStart('.').orEmpty()
            .ifBlank { imm?.enabledInputMethodList?.firstOrNull()?.loadLabel(context.packageManager)?.toString() ?: "Default" }

        DeviceStatus(
            brightness = brightness,
            autoBrightness = autoBrightness,
            autoRotate = autoRotate,
            fontScale = fontScale,
            darkMode = darkMode,
            mediaVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
            mediaMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            ringVolume = audioManager.getStreamVolume(AudioManager.STREAM_RING),
            ringMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_RING),
            alarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM),
            alarmMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM),
            notifVolume = audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION),
            notifMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION),
            ringtoneTitle = ringtoneTitle,
            dndEnabled = dndEnabled,
            batteryLevel = battLevel,
            batteryCharging = charging,
            batteryHealth = healthLabel,
            batteryTempC = tempC,
            batteryVoltageMv = voltageMv,
            batterySaver = powerManager.isPowerSaveMode,
            storageUsedBytes = usedStorage,
            storageTotalBytes = totalStorage,
            ramUsedBytes = usedRam,
            ramTotalBytes = totalRam,
            cpuCores = cores,
            cpuModel = cpuModel,
            cpuFreqMhz = freqs,
            dateTimeSummary = dateStr,
            autoTime = autoTime,
            languageSummary = Locale.getDefault().displayName,
            keyboardSummary = currentIme,
            deviceModel = Build.MODEL,
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            buildNumber = Build.DISPLAY,
            kernelVersion = System.getProperty("os.version") ?: "Unknown"
        )
    }

    private fun readCpuFrequencies(cores: Int): List<Int> {
        val list = mutableListOf<Int>()
        for (i in 0 until cores.coerceAtMost(12)) {
            val khz = runCatching {
                File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq").readText().trim().toIntOrNull()
            }.getOrNull()
            if (khz != null && khz > 0) list += (khz / 1000)
        }
        return list
    }

    private fun readCpuHardware(): String {
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else ""
        if (soc.isNotBlank() && soc != Build.UNKNOWN) return soc
        return runCatching {
            File("/proc/cpuinfo").readLines()
                .firstOrNull { it.startsWith("Hardware", ignoreCase = true) || it.startsWith("model name", ignoreCase = true) }
                ?.substringAfter(':')?.trim()
        }.getOrNull().orEmpty().ifBlank { Build.HARDWARE }
    }

    suspend fun setBrightness(value: Int): ActionFeedback = withContext(Dispatchers.IO) {
        val clamped = value.coerceIn(1, 255)
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, clamped)
            }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, "Brightness updated")
        }
        val res = RootCommandExecutor.execute(RootCommand.PutSetting("system", "screen_brightness", clamped.toString()))
        if (res.isSuccess) ActionFeedback(true, "Brightness updated via root")
        else ActionFeedback(false, "Grant Modify System Settings permission.", Settings.ACTION_MANAGE_WRITE_SETTINGS)
    }

    suspend fun setAutoBrightness(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val mode = if (enabled) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
            }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, if (enabled) "Auto-brightness on" else "Auto-brightness off")
        }
        val res = RootCommandExecutor.execute(RootCommand.PutSetting("system", "screen_brightness_mode", mode.toString()))
        if (res.isSuccess) ActionFeedback(true, "Auto-brightness updated")
        else ActionFeedback(false, "Grant Modify System Settings permission.", Settings.ACTION_MANAGE_WRITE_SETTINGS)
    }

    suspend fun setAutoRotate(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val v = if (enabled) 1 else 0
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, v)
            }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, if (enabled) "Auto-rotate on" else "Auto-rotate off")
        }
        val res = RootCommandExecutor.execute(RootCommand.PutSetting("system", "accelerometer_rotation", v.toString()))
        if (res.isSuccess) ActionFeedback(true, "Auto-rotate updated")
        else ActionFeedback(false, "Grant Modify System Settings permission.", Settings.ACTION_MANAGE_WRITE_SETTINGS)
    }

    suspend fun setFontScale(scale: Float): ActionFeedback = withContext(Dispatchers.IO) {
        val clamped = scale.coerceIn(0.85f, 1.35f)
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                Settings.System.putFloat(context.contentResolver, Settings.System.FONT_SCALE, clamped)
            }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, "Font size updated (${(clamped * 100).toInt()}%)")
        }
        val res = RootCommandExecutor.execute(RootCommand.PutSetting("system", "font_scale", clamped.toString()))
        if (res.isSuccess) ActionFeedback(true, "Font size updated via root")
        else ActionFeedback(false, "Grant Modify System Settings permission.", Settings.ACTION_DISPLAY_SETTINGS)
    }

    suspend fun setSystemDarkMode(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.SetNightMode(if (enabled) "yes" else "no"))
        if (res.isSuccess) ActionFeedback(true, if (enabled) "System Dark Mode on" else "System Dark Mode off")
        else ActionFeedback(false, "System-wide Dark Mode toggle requires root.", Settings.ACTION_DISPLAY_SETTINGS)
    }

    fun setStreamVolume(streamType: Int, value: Int) {
        runCatching {
            audioManager.setStreamVolume(streamType, value, 0)
        }
    }

    fun setDndEnabled(enabled: Boolean): ActionFeedback {
        if (!notificationManager.isNotificationPolicyAccessGranted) {
            return ActionFeedback(
                false,
                "Grant Do Not Disturb access to toggle DND.",
                Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            )
        }
        return try {
            notificationManager.setInterruptionFilter(
                if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            ActionFeedback(true, if (enabled) "Do Not Disturb on" else "Do Not Disturb off")
        } catch (e: Exception) {
            ActionFeedback(false, e.message ?: "Could not toggle DND.")
        }
    }

    suspend fun setBatterySaver(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        val res = RootCommandExecutor.execute(RootCommand.SetBatterySaver(enabled))
        if (res.isSuccess) ActionFeedback(true, if (enabled) "Battery Saver enabled" else "Battery Saver disabled")
        else ActionFeedback(false, "Toggling Battery Saver requires Magisk root.", Settings.ACTION_BATTERY_SAVER_SETTINGS)
    }

    suspend fun getRunningProcesses(): List<RunningProcessItem> = withContext(Dispatchers.IO) {
        if (RootCommandExecutor.isRootKnownAvailable()) {
            val res = RootCommandExecutor.execute(RootCommand.ListRunningProcesses)
            if (res.isSuccess) {
                return@withContext res.stdout.lines().mapNotNull { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    val pid = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                    val rss = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                    val name = parts.getOrNull(2) ?: return@mapNotNull null
                    RunningProcessItem(pid, rss, name)
                }
            }
        }
        // Fallback: own running app processes via ActivityManager
        activityManager.runningAppProcesses.orEmpty().map { proc ->
            RunningProcessItem(proc.pid, 0L, proc.processName)
        }
    }
}
