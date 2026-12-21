package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.core.PermissionInspector
import com.example.core.RootCommand
import com.example.core.RootCommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class BluetoothRepository(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionInspector.hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
        } else true
    }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionInspector.hasPermission(context, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            PermissionInspector.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun isEnabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun getLocalName(): String {
        if (!hasConnectPermission()) return "Permission needed"
        return runCatching { adapter?.name.orEmpty().ifBlank { Build.MODEL } }.getOrDefault(Build.MODEL)
    }

    @SuppressLint("MissingPermission")
    suspend fun setEnabled(enabled: Boolean): ActionFeedback = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && hasConnectPermission()) {
            @Suppress("DEPRECATION")
            val ok = runCatching {
                if (enabled) adapter?.enable() == true else adapter?.disable() == true
            }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, if (enabled) "Bluetooth turning on…" else "Bluetooth turning off…")
        }
        val rootRes = RootCommandExecutor.execute(RootCommand.SetBluetoothEnabled(enabled))
        if (rootRes.isSuccess) {
            delay(400)
            return@withContext ActionFeedback(true, if (enabled) "Bluetooth enabled" else "Bluetooth disabled")
        }
        ActionFeedback(
            false,
            "Android 13 restricts direct Bluetooth toggle without root.",
            Settings.ACTION_BLUETOOTH_SETTINGS
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun renameLocalDevice(newName: String): ActionFeedback = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext ActionFeedback(false, "Name cannot be empty.")
        if (hasConnectPermission()) {
            val ok = runCatching { adapter?.setName(trimmed) == true }.getOrDefault(false)
            if (ok) return@withContext ActionFeedback(true, "Phone renamed to $trimmed")
        }
        val rootRes = RootCommandExecutor.execute(RootCommand.SetBluetoothName(trimmed))
        if (rootRes.isSuccess) ActionFeedback(true, "Phone Bluetooth name updated to $trimmed")
        else ActionFeedback(false, rootRes.readableError ?: "Could not rename device.", Settings.ACTION_BLUETOOTH_SETTINGS)
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(): ActionFeedback {
        if (!hasScanPermission()) return ActionFeedback(false, "Bluetooth scan permission required.")
        val bt = adapter ?: return ActionFeedback(false, "Bluetooth hardware unavailable.")
        if (!bt.isEnabled) return ActionFeedback(false, "Turn on Bluetooth first.")
        runCatching {
            if (bt.isDiscovering) bt.cancelDiscovery()
            bt.startDiscovery()
        }
        return ActionFeedback(true, "Scanning for nearby Bluetooth devices…")
    }

    @SuppressLint("MissingPermission")
    fun cancelDiscovery() {
        if (hasScanPermission()) {
            runCatching { adapter?.cancelDiscovery() }
        }
    }

    @SuppressLint("MissingPermission")
    fun getBondedDevices(): List<BluetoothDeviceItem> {
        if (!hasConnectPermission()) return emptyList()
        val bonded = runCatching { adapter?.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        return bonded.map { device -> toDeviceItem(device, bonded = true, rssi = null) }
            .sortedWith(compareByDescending<BluetoothDeviceItem> { it.connected }.thenBy { it.name.lowercase() })
    }

    @SuppressLint("MissingPermission")
    fun toDeviceItem(device: BluetoothDevice, bonded: Boolean, rssi: Int?): BluetoothDeviceItem {
        val name = runCatching {
            val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) device.alias else null
            alias?.takeIf { it.isNotBlank() } ?: device.name?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: device.address

        val isConnected = runCatching {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        }.getOrDefault(false)

        val typeLabel = when (runCatching { device.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)) {
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
            BluetoothDevice.DEVICE_TYPE_LE -> "Low Energy (BLE)"
            BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual Mode"
            else -> "Unknown"
        }

        val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
        val classLabel = when (majorClass) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio / Headphones"
            BluetoothClass.Device.Major.PHONE -> "Phone"
            BluetoothClass.Device.Major.COMPUTER -> "Computer"
            BluetoothClass.Device.Major.PERIPHERAL -> "Keyboard / Mouse"
            BluetoothClass.Device.Major.WEARABLE -> "Wearable"
            BluetoothClass.Device.Major.HEALTH -> "Health"
            else -> "Device"
        }

        val profiles = runCatching {
            device.uuids?.mapNotNull { parcelUuid ->
                val uuid = parcelUuid.uuid.toString().uppercase()
                when {
                    uuid.startsWith("0000110B") || uuid.startsWith("0000110A") -> "A2DP Audio"
                    uuid.startsWith("0000111E") || uuid.startsWith("00001108") -> "Hands-Free"
                    uuid.startsWith("00001124") || uuid.startsWith("00001812") -> "HID Input"
                    uuid.startsWith("0000110E") || uuid.startsWith("0000110C") -> "Media Control"
                    uuid.startsWith("00001115") || uuid.startsWith("00001116") -> "PAN Tether"
                    uuid.startsWith("00001105") -> "File Transfer"
                    uuid.startsWith("0000112F") -> "Phonebook"
                    else -> null
                }
            }?.distinct().orEmpty()
        }.getOrDefault(emptyList())

        return BluetoothDeviceItem(
            name = name,
            address = device.address,
            bonded = bonded || runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
            connected = isConnected,
            deviceTypeLabel = typeLabel,
            majorClassLabel = classLabel,
            rssi = rssi,
            profiles = profiles
        )
    }

    @SuppressLint("MissingPermission")
    fun pairDevice(address: String, pin: String?): ActionFeedback {
        if (!hasConnectPermission()) return ActionFeedback(false, "Bluetooth connect permission required.")
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
            ?: return ActionFeedback(false, "Device not found.")
        return try {
            if (!pin.isNullOrBlank()) {
                runCatching { device.setPin(pin.toByteArray(Charsets.UTF_8)) }
            }
            val started = device.createBond()
            if (started) ActionFeedback(true, "Pairing initiated with ${device.name ?: address}…")
            else ActionFeedback(false, "Could not start pairing.", Settings.ACTION_BLUETOOTH_SETTINGS)
        } catch (e: Exception) {
            ActionFeedback(false, e.message ?: "Pairing failed.", Settings.ACTION_BLUETOOTH_SETTINGS)
        }
    }

    @SuppressLint("MissingPermission")
    fun forgetDevice(address: String): ActionFeedback {
        if (!hasConnectPermission()) return ActionFeedback(false, "Bluetooth connect permission required.")
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
            ?: return ActionFeedback(false, "Device not found.")
        return try {
            val method = device.javaClass.getMethod("removeBond")
            val ok = (method.invoke(device) as? Boolean) == true
            if (ok) ActionFeedback(true, "Device forgotten.")
            else ActionFeedback(false, "Could not unpair device.", Settings.ACTION_BLUETOOTH_SETTINGS)
        } catch (_: Exception) {
            ActionFeedback(false, "Unpairing blocked by firmware.", Settings.ACTION_BLUETOOTH_SETTINGS)
        }
    }

    @SuppressLint("MissingPermission")
    fun renamePairedDevice(address: String, newAlias: String): ActionFeedback {
        if (!hasConnectPermission()) return ActionFeedback(false, "Bluetooth connect permission required.")
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
            ?: return ActionFeedback(false, "Device not found.")
        val trimmed = newAlias.trim()
        if (trimmed.isEmpty()) return ActionFeedback(false, "Name cannot be empty.")
        return try {
            val method = device.javaClass.getMethod("setAlias", String::class.java)
            method.invoke(device, trimmed)
            ActionFeedback(true, "Renamed device to $trimmed.")
        } catch (_: Exception) {
            ActionFeedback(false, "Device renaming blocked by Android 13 for non-CDM apps.", Settings.ACTION_BLUETOOTH_SETTINGS)
        }
    }

    @SuppressLint("MissingPermission")
    fun toggleDeviceConnection(address: String, connect: Boolean): ActionFeedback {
        if (!hasConnectPermission()) return ActionFeedback(false, "Bluetooth connect permission required.")
        val bt = adapter ?: return ActionFeedback(false, "Bluetooth unavailable.")
        val device = runCatching { bt.getRemoteDevice(address) }.getOrNull()
            ?: return ActionFeedback(false, "Device not found.")

        val profilesToTry = listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)
        val methodName = if (connect) "connect" else "disconnect"
        var invoked = false
        for (profileId in profilesToTry) {
            bt.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    try {
                        val m = proxy.javaClass.getMethod(methodName, BluetoothDevice::class.java)
                        m.invoke(proxy, device)
                        invoked = true
                    } catch (_: Exception) {
                    } finally {
                        bt.closeProfileProxy(profile, proxy)
                    }
                }
                override fun onServiceDisconnected(profile: Int) = Unit
            }, profileId)
        }
        return ActionFeedback(
            true,
            if (connect) "Requested connection to ${device.name ?: address}. If unsupported, use System Bluetooth."
            else "Requested disconnect from ${device.name ?: address}.",
            if (!invoked) Settings.ACTION_BLUETOOTH_SETTINGS else null
        )
    }
}
