package com.example.ui

import com.example.data.SearchableSetting

object Routes {
    const val SETUP = "setup"
    const val DASHBOARD = "dashboard"
    const val SEARCH = "search"
    const val WIFI = "wifi"
    const val BLUETOOTH = "bluetooth"
    const val HOTSPOT = "hotspot"
    const val MOBILE_VPN = "mobile_vpn"
    const val APPS = "apps"
    const val PERMISSIONS = "permissions"
    const val SECURITY = "security"
    const val DEVICE = "device"
    const val QUICK_ACCESS = "quick_access"
}

object SettingsSearchIndex {
    val all: List<SearchableSetting> = listOf(
        // Setup
        SearchableSetting("setup_root", "Magisk Root & Setup Checklist", "Setup & Permissions", "magisk su root permissions overlay usage access write settings fix", Routes.SETUP),
        // Wi-Fi
        SearchableSetting("wifi_toggle", "Wi-Fi", "Network & Internet", "wifi wireless wlan toggle scan connect", Routes.WIFI),
        SearchableSetting("wifi_saved", "Saved Wi-Fi Networks", "Network & Internet", "saved networks forget auto-connect edit", Routes.WIFI),
        SearchableSetting("wifi_add", "Add Wi-Fi Network Manually", "Network & Internet", "add ssid hidden wpa2 wpa3 owe open", Routes.WIFI),
        SearchableSetting("wifi_details", "Wi-Fi IP, Gateway, DNS & MAC", "Network & Internet", "ip address gateway dns frequency link speed mac static ip proxy", Routes.WIFI),
        SearchableSetting("wifi_qr", "Share Wi-Fi via QR Code", "Network & Internet", "qr code share wifi password", Routes.WIFI),
        // Bluetooth
        SearchableSetting("bt_toggle", "Bluetooth", "Connected Devices", "bluetooth pair scan pin connect disconnect forget", Routes.BLUETOOTH),
        SearchableSetting("bt_rename", "Rename Phone Bluetooth Name", "Connected Devices", "rename bluetooth device alias name", Routes.BLUETOOTH),
        SearchableSetting("bt_profiles", "Bluetooth Profiles & MAC", "Connected Devices", "a2dp hands-free hid profiles address", Routes.BLUETOOTH),
        // Hotspot
        SearchableSetting("hotspot_main", "Wi-Fi Hotspot & Tethering", "Network & Internet", "hotspot ap tethering ssid password 2.4ghz 5ghz hidden", Routes.HOTSPOT),
        SearchableSetting("hotspot_clients", "Hotspot Connected Clients & Block", "Network & Internet", "clients mac block unblock iptables limit timer data", Routes.HOTSPOT),
        SearchableSetting("hotspot_verify", "Verify Hotspot Internet Forwarding", "Network & Internet", "internet check forwarding nat", Routes.HOTSPOT),
        // Mobile & VPN
        SearchableSetting("mobile_data", "Mobile Data & SIM Info", "Network & Internet", "mobile data cellular sim carrier 4g 5g lte roaming signal", Routes.MOBILE_VPN),
        SearchableSetting("airplane_mode", "Airplane Mode", "Network & Internet", "airplane flight mode radio off", Routes.MOBILE_VPN),
        SearchableSetting("apn_view", "Access Point Names (APN)", "Network & Internet", "apn carrier internet settings", Routes.MOBILE_VPN),
        SearchableSetting("data_usage", "App Data Usage", "Network & Internet", "data usage bytes per app network stats", Routes.MOBILE_VPN),
        SearchableSetting("vpn_main", "VPN, Always-on & Remove VPN Profiles", "Network & Internet", "vpn wireguard openvpn always-on tun0 profiles remove delete clear all", Routes.MOBILE_VPN),
        // Apps
        SearchableSetting("apps_all", "All Apps (User & System)", "Apps", "apps installed user system search sort size name", Routes.APPS),
        SearchableSetting("apps_manage", "Force Stop, Disable, Uninstall & Cache", "Apps", "force stop disable enable uninstall clear cache clear data storage", Routes.APPS),
        // Permissions
        SearchableSetting("perms_by_group", "Permissions by Category", "Privacy & Permissions", "camera microphone location contacts phone sms notifications", Routes.PERMISSIONS),
        SearchableSetting("perms_appops", "AppOps & Background Activity", "Privacy & Permissions", "appops background activity wakelock grant revoke ignore", Routes.PERMISSIONS),
        // Security
        SearchableSetting("sec_timeout", "Screen Timeout", "Security & Screen", "screen timeout sleep display off", Routes.SECURITY),
        SearchableSetting("sec_locknotif", "Lock-Screen Notifications", "Security & Screen", "lock screen notifications sensitive hide", Routes.SECURITY),
        SearchableSetting("sec_biometrics", "Screen Lock, PIN & Biometrics", "Security & Screen", "pin password fingerprint biometrics lock", Routes.SECURITY),
        SearchableSetting("sec_patch", "Security Patch & Encryption", "Security & Screen", "security patch encryption status", Routes.SECURITY),
        SearchableSetting("sec_admins", "Device Admin Apps & Unknown Installs", "Security & Screen", "device admin unknown sources apk install", Routes.SECURITY),
        // Device
        SearchableSetting("dev_display", "Display: Brightness, Rotation, Font & Dark Mode", "Device", "brightness auto rotate font scale dark theme mode", Routes.DEVICE),
        SearchableSetting("dev_sound", "Sound, Volumes, Ringtone & Do Not Disturb", "Device", "volume media ring alarm notification ringtone dnd do not disturb", Routes.DEVICE),
        SearchableSetting("dev_battery", "Battery Health, Temperature & Saver", "Device", "battery health charging voltage temp power saver", Routes.DEVICE),
        SearchableSetting("dev_storage", "Storage & Memory (RAM)", "Device", "storage space disk ram memory", Routes.DEVICE),
        SearchableSetting("dev_cpu", "CPU Frequencies & Running Processes", "Device", "cpu cores frequency processes pid rss", Routes.DEVICE),
        SearchableSetting("dev_locale", "Date & Time, Language & Keyboard", "Device", "date time timezone language locale keyboard ime", Routes.DEVICE),
        SearchableSetting("dev_about", "About Phone", "Device", "about phone model android version build kernel galaxy a14", Routes.DEVICE),
        // Quick Access
        SearchableSetting("qa_widgets", "Home-Screen Widgets (Glance)", "Widgets & Quick Access", "widgets home screen glance wifi bluetooth hotspot battery network", Routes.QUICK_ACCESS),
        SearchableSetting("qa_tiles", "Quick Settings Tiles", "Widgets & Quick Access", "quick settings qs tiles shade", Routes.QUICK_ACCESS),
        SearchableSetting("qa_notif", "Notification Control Panel", "Widgets & Quick Access", "notification panel persistent toggle bar", Routes.QUICK_ACCESS),
        SearchableSetting("qa_floating", "Floating Quick Panel", "Widgets & Quick Access", "floating overlay bubble panel", Routes.QUICK_ACCESS)
    )

    fun search(query: String): List<SearchableSetting> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        return all.filter { item ->
            val haystack = "${item.title} ${item.category} ${item.keywords}".lowercase()
            tokens.all { haystack.contains(it) }
        }
    }
}
