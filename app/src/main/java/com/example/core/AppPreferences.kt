package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.aSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "asettings_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserPrefs(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val notificationPanelEnabled: Boolean = false,
    val floatingPanelEnabled: Boolean = false,
    val hotspotClientLimit: Int = 8,
    val hotspotAutoOffMinutes: Int = 10,
    val hotspotHidden: Boolean = false,
    val blockedHotspotMacs: Set<String> = emptySet(),
    val lastHotspotSsid: String = "GalaxyA14-AP",
    val lastHotspotBand: String = "2",
    val lastHotspotSecurity: String = "wpa2"
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val NOTIFICATION_PANEL = booleanPreferencesKey("notification_panel")
        val FLOATING_PANEL = booleanPreferencesKey("floating_panel")
        val HOTSPOT_CLIENT_LIMIT = intPreferencesKey("hotspot_client_limit")
        val HOTSPOT_AUTO_OFF_MIN = intPreferencesKey("hotspot_auto_off_min")
        val HOTSPOT_HIDDEN = booleanPreferencesKey("hotspot_hidden")
        val BLOCKED_MACS = stringSetPreferencesKey("blocked_macs")
        val HOTSPOT_SSID = stringPreferencesKey("hotspot_ssid")
        val HOTSPOT_BAND = stringPreferencesKey("hotspot_band")
        val HOTSPOT_SECURITY = stringPreferencesKey("hotspot_security")
    }

    val prefsFlow: Flow<UserPrefs> = context.aSettingsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        UserPrefs(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            themeMode = theme,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            notificationPanelEnabled = prefs[Keys.NOTIFICATION_PANEL] ?: false,
            floatingPanelEnabled = prefs[Keys.FLOATING_PANEL] ?: false,
            hotspotClientLimit = prefs[Keys.HOTSPOT_CLIENT_LIMIT] ?: 8,
            hotspotAutoOffMinutes = prefs[Keys.HOTSPOT_AUTO_OFF_MIN] ?: 10,
            hotspotHidden = prefs[Keys.HOTSPOT_HIDDEN] ?: false,
            blockedHotspotMacs = prefs[Keys.BLOCKED_MACS] ?: emptySet(),
            lastHotspotSsid = prefs[Keys.HOTSPOT_SSID] ?: "GalaxyA14-AP",
            lastHotspotBand = prefs[Keys.HOTSPOT_BAND] ?: "2",
            lastHotspotSecurity = prefs[Keys.HOTSPOT_SECURITY] ?: "wpa2"
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.aSettingsDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.aSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.aSettingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setNotificationPanelEnabled(enabled: Boolean) {
        context.aSettingsDataStore.edit { it[Keys.NOTIFICATION_PANEL] = enabled }
    }

    suspend fun setFloatingPanelEnabled(enabled: Boolean) {
        context.aSettingsDataStore.edit { it[Keys.FLOATING_PANEL] = enabled }
    }

    suspend fun updateHotspotConfig(
        ssid: String,
        band: String,
        security: String,
        hidden: Boolean,
        clientLimit: Int,
        autoOffMinutes: Int
    ) {
        context.aSettingsDataStore.edit {
            it[Keys.HOTSPOT_SSID] = ssid
            it[Keys.HOTSPOT_BAND] = band
            it[Keys.HOTSPOT_SECURITY] = security
            it[Keys.HOTSPOT_HIDDEN] = hidden
            it[Keys.HOTSPOT_CLIENT_LIMIT] = clientLimit.coerceIn(1, 16)
            it[Keys.HOTSPOT_AUTO_OFF_MIN] = autoOffMinutes.coerceIn(0, 120)
        }
    }

    suspend fun setBlockedHotspotMac(mac: String, blocked: Boolean) {
        context.aSettingsDataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED_MACS]?.toMutableSet() ?: mutableSetOf()
            if (blocked) current.add(mac) else current.remove(mac)
            prefs[Keys.BLOCKED_MACS] = current
        }
    }
}
