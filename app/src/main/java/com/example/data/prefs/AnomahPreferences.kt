package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.anomahDataStore: DataStore<Preferences> by preferencesDataStore(name = "anomah_tor_prefs")

enum class AnomahTheme(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED"),
    CYBERPUNK("Cyberpunk"),
    FOREST("Forest"),
    SUNSET("Sunset")
}

enum class NewTabWallpaper(val label: String) {
    OBSIDIAN_MESH("Obsidian Mesh"),
    AMETHYST_AURORA("Amethyst Aurora"),
    CYBER_GRID("Cyber Grid"),
    EMERALD_MIST("Emerald Mist"),
    SOLAR_FLARE("Solar Flare"),
    PURE_VOID("Pure Void")
}

enum class SearchEngine(val label: String, val searchUrlTemplate: String, val hostBadge: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s", "Private"),
    STARTPAGE("Startpage", "https://www.startpage.com/do/search?q=%s", "No Logs"),
    SEARXNG("SearXNG", "https://searx.be/search?q=%s", "Meta"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s", "Independent"),
    GOOGLE("Google", "https://www.google.com/search?q=%s", "Standard")
}

enum class SecurityLevel(val label: String, val summary: String) {
    STANDARD("Standard", "ETP Strict, WebRTC disabled, Anti-Fingerprinting"),
    SAFER("Safer", "HTTPS-Only enforced, strict tracker blocking"),
    SAFEST("Safest", "Disables JavaScript & non-essential active web features")
}

enum class BridgeMode(val label: String, val summary: String) {
    NONE("Direct Tor", "Connect directly to public Tor Guard relays"),
    OBFS4("obfs4 Bridges", "Disguise Tor traffic using obfuscated bridges"),
    SNOWFLAKE("Snowflake", "Route via ephemeral WebRTC peer proxies"),
    CUSTOM("Custom Bridges", "Use user-provided bridge lines")
}

data class UserPreferences(
    val theme: AnomahTheme = AnomahTheme.DARK,
    val wallpaper: NewTabWallpaper = NewTabWallpaper.AMETHYST_AURORA,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val securityLevel: SecurityLevel = SecurityLevel.STANDARD,
    val bridgeMode: BridgeMode = BridgeMode.NONE,
    val customBridgeLines: String = "",
    val shieldEnabled: Boolean = true,
    val httpsOnlyMode: Boolean = false,
    val antiFingerprinting: Boolean = true,
    val webRtcDisabled: Boolean = true,
    val desktopSiteDefault: Boolean = false,
    val backgroundMediaControls: Boolean = true,
    val autoConnectTor: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val WALLPAPER = stringPreferencesKey("wallpaper")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val SECURITY_LEVEL = stringPreferencesKey("security_level")
        val BRIDGE_MODE = stringPreferencesKey("bridge_mode")
        val CUSTOM_BRIDGES = stringPreferencesKey("custom_bridges")
        val SHIELD_ENABLED = booleanPreferencesKey("shield_enabled")
        val HTTPS_ONLY = booleanPreferencesKey("https_only")
        val ANTI_FINGERPRINTING = booleanPreferencesKey("anti_fingerprinting")
        val WEBRTC_DISABLED = booleanPreferencesKey("webrtc_disabled")
        val DESKTOP_DEFAULT = booleanPreferencesKey("desktop_default")
        val MEDIA_CONTROLS = booleanPreferencesKey("media_controls")
        val AUTO_CONNECT_TOR = booleanPreferencesKey("auto_connect_tor")
    }

    val preferencesFlow: Flow<UserPreferences> = context.anomahDataStore.data.map { prefs ->
        UserPreferences(
            theme = enumValueOrDefault(prefs[Keys.THEME], AnomahTheme.DARK),
            wallpaper = enumValueOrDefault(prefs[Keys.WALLPAPER], NewTabWallpaper.AMETHYST_AURORA),
            searchEngine = enumValueOrDefault(prefs[Keys.SEARCH_ENGINE], SearchEngine.DUCKDUCKGO),
            securityLevel = enumValueOrDefault(prefs[Keys.SECURITY_LEVEL], SecurityLevel.STANDARD),
            bridgeMode = enumValueOrDefault(prefs[Keys.BRIDGE_MODE], BridgeMode.NONE),
            customBridgeLines = prefs[Keys.CUSTOM_BRIDGES] ?: "",
            shieldEnabled = prefs[Keys.SHIELD_ENABLED] ?: true,
            httpsOnlyMode = prefs[Keys.HTTPS_ONLY] ?: false,
            antiFingerprinting = prefs[Keys.ANTI_FINGERPRINTING] ?: true,
            webRtcDisabled = prefs[Keys.WEBRTC_DISABLED] ?: true,
            desktopSiteDefault = prefs[Keys.DESKTOP_DEFAULT] ?: false,
            backgroundMediaControls = prefs[Keys.MEDIA_CONTROLS] ?: true,
            autoConnectTor = prefs[Keys.AUTO_CONNECT_TOR] ?: true
        )
    }

    suspend fun setTheme(theme: AnomahTheme) {
        context.anomahDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setWallpaper(wallpaper: NewTabWallpaper) {
        context.anomahDataStore.edit { it[Keys.WALLPAPER] = wallpaper.name }
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.anomahDataStore.edit { it[Keys.SEARCH_ENGINE] = engine.name }
    }

    suspend fun setSecurityLevel(level: SecurityLevel) {
        context.anomahDataStore.edit { it[Keys.SECURITY_LEVEL] = level.name }
    }

    suspend fun setBridgeConfig(mode: BridgeMode, customLines: String) {
        context.anomahDataStore.edit {
            it[Keys.BRIDGE_MODE] = mode.name
            it[Keys.CUSTOM_BRIDGES] = customLines
        }
    }

    suspend fun setShieldEnabled(enabled: Boolean) {
        context.anomahDataStore.edit { it[Keys.SHIELD_ENABLED] = enabled }
    }

    suspend fun setHttpsOnlyMode(enabled: Boolean) {
        context.anomahDataStore.edit { it[Keys.HTTPS_ONLY] = enabled }
    }

    suspend fun setAntiFingerprinting(enabled: Boolean) {
        context.anomahDataStore.edit { it[Keys.ANTI_FINGERPRINTING] = enabled }
    }

    suspend fun setWebRtcDisabled(disabled: Boolean) {
        context.anomahDataStore.edit { it[Keys.WEBRTC_DISABLED] = disabled }
    }

    suspend fun setDesktopSiteDefault(enabled: Boolean) {
        context.anomahDataStore.edit { it[Keys.DESKTOP_DEFAULT] = enabled }
    }

    suspend fun setBackgroundMediaControls(enabled: Boolean) {
        context.anomahDataStore.edit { it[Keys.MEDIA_CONTROLS] = enabled }
    }

    suspend fun setAutoConnectTor(enabled: Boolean) {
        context.anomahDataStore.edit { it[Keys.AUTO_CONNECT_TOR] = enabled }
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String?, default: T): T {
        if (value == null) return default
        return runCatching { enumValueOf<T>(value) }.getOrDefault(default)
    }
}
