package com.example.browser

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.data.prefs.SecurityLevel
import com.example.data.prefs.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequest
import java.io.File
import java.io.FileOutputStream

data class DownloadRecord(
    val id: Long = System.currentTimeMillis(),
    val fileName: String,
    val url: String,
    val bytesDownloaded: Long = 0L,
    val isComplete: Boolean = false,
    val errorMessage: String? = null
)

class GeckoEngineManager(private val appContext: Context) {

    companion object {
        private const val TAG = "AnomahGeckoEngine"
        private const val EXTENSION_URI = "resource://android/assets/anomah_shield/"
        private const val EXTENSION_ID = "anomah-shield@anomahtor.app"
        private const val NATIVE_APP = "anomahShield"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var runtime: GeckoRuntime? = null
    private var shieldPort: WebExtension.Port? = null

    private val _totalTrackersBlocked = MutableStateFlow(0)
    val totalTrackersBlocked: StateFlow<Int> = _totalTrackersBlocked.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val downloads: StateFlow<List<DownloadRecord>> = _downloads.asStateFlow()

    private var currentSocksHost: String = "127.0.0.1"
    private var currentSocksPort: Int = 9050
    private var currentPrefs: UserPreferences = UserPreferences()

    @Synchronized
    fun getOrCreateRuntime(
        prefs: UserPreferences = currentPrefs,
        socksHost: String = currentSocksHost,
        socksPort: Int = currentSocksPort
    ): GeckoRuntime {
        currentPrefs = prefs
        currentSocksHost = socksHost
        currentSocksPort = socksPort

        runtime?.let { return it }

        val configFile = writeGeckoProxyConfig(prefs, socksHost, socksPort)
        val contentBlocking = buildContentBlockingSettings(prefs)
        val httpsMode = if (prefs.httpsOnlyMode || prefs.securityLevel != SecurityLevel.STANDARD) {
            GeckoRuntimeSettings.HTTPS_ONLY
        } else {
            GeckoRuntimeSettings.ALLOW_ALL
        }

        val created = try {
            val settings = GeckoRuntimeSettings.Builder()
                .configFilePath(configFile.absolutePath)
                .contentBlocking(contentBlocking)
                .consoleOutput(false)
                .aboutConfigEnabled(false)
                .allowInsecureConnections(httpsMode)
                .build()
            GeckoRuntime.create(appContext, settings)
        } catch (e: Exception) {
            Log.w(TAG, "GeckoRuntime creation with configFilePath failed; retrying with default settings + WebExtension proxy", e)
            val fallbackSettings = GeckoRuntimeSettings.Builder()
                .contentBlocking(contentBlocking)
                .consoleOutput(false)
                .aboutConfigEnabled(false)
                .allowInsecureConnections(httpsMode)
                .build()
            GeckoRuntime.create(appContext, fallbackSettings)
        }

        runtime = created
        installAnomahShieldExtension(created)
        return created
    }

    fun applyRuntimePreferences(prefs: UserPreferences, socksHost: String, socksPort: Int) {
        currentPrefs = prefs
        currentSocksHost = socksHost
        currentSocksPort = socksPort
        writeGeckoProxyConfig(prefs, socksHost, socksPort)

        val rt = runtime ?: return
        rt.settings.contentBlocking.apply {
            val cb = buildContentBlockingSettings(prefs)
            setAntiTracking(cb.antiTrackingCategories)
            setCookieBehavior(cb.cookieBehavior)
            setEnhancedTrackingProtectionLevel(cb.enhancedTrackingProtectionLevel)
            setStrictSocialTrackingProtection(cb.strictSocialTrackingProtection)
        }
        rt.settings.allowInsecureConnections =
            if (prefs.httpsOnlyMode || prefs.securityLevel != SecurityLevel.STANDARD) {
                GeckoRuntimeSettings.HTTPS_ONLY
            } else {
                GeckoRuntimeSettings.ALLOW_ALL
            }

        sendStateToShieldExtension()
    }

    private fun sendStateToShieldExtension() {
        try {
            val payload = JSONObject()
                .put("shieldEnabled", currentPrefs.shieldEnabled)
                .put("socksHost", currentSocksHost)
                .put("socksPort", currentSocksPort)
            shieldPort?.postMessage(payload)
        } catch (_: Exception) {
        }
    }

    fun clearAllBrowsingData(onComplete: (() -> Unit)? = null) {
        val rt = runtime
        if (rt == null) {
            onComplete?.invoke()
            return
        }
        rt.storageController.clearData(StorageController.ClearFlags.ALL).accept(
            {
                _totalTrackersBlocked.value = 0
                onComplete?.invoke()
            },
            {
                onComplete?.invoke()
            }
        )
    }

    fun downloadViaTor(url: String, suggestedFileName: String) {
        val rt = getOrCreateRuntime()
        val cleanName = suggestedFileName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "anomah_download_${System.currentTimeMillis()}" }

        val recordId = System.currentTimeMillis()
        _downloads.update {
            listOf(DownloadRecord(id = recordId, fileName = cleanName, url = url)) + it
        }

        val executor = GeckoWebExecutor(rt)
        val request = WebRequest.Builder(url).method("GET").build()
        executor.fetch(request, GeckoWebExecutor.FETCH_FLAGS_PRIVATE).accept(
            { response ->
                if (response == null || response.body == null) {
                    markDownloadFailed(recordId, "Empty Tor response")
                } else {
                    scope.launch {
                        try {
                            val bytesCount = saveStreamToDownloads(cleanName, response.body!!)
                            _downloads.update { list ->
                                list.map { item ->
                                    if (item.id == recordId) {
                                        item.copy(bytesDownloaded = bytesCount, isComplete = true)
                                    } else item
                                }
                            }
                        } catch (e: Exception) {
                            markDownloadFailed(recordId, e.localizedMessage ?: "Write error")
                        }
                    }
                }
            },
            { err ->
                markDownloadFailed(recordId, err?.localizedMessage ?: "Tor download failed")
            }
        )
    }

    private fun markDownloadFailed(recordId: Long, message: String) {
        _downloads.update { list ->
            list.map { item ->
                if (item.id == recordId) item.copy(errorMessage = message) else item
            }
        }
    }

    private fun saveStreamToDownloads(fileName: String, input: java.io.InputStream): Long {
        var total = 0L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AnomahTor")
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Cannot create download entry")
            resolver.openOutputStream(uri)?.use { out ->
                input.use { src ->
                    total = src.copyTo(out)
                }
            }
        } else {
            val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { out ->
                input.use { src ->
                    total = src.copyTo(out)
                }
            }
        }
        return total
    }

    private fun installAnomahShieldExtension(rt: GeckoRuntime) {
        rt.webExtensionController
            .ensureBuiltIn(EXTENSION_URI, EXTENSION_ID)
            .accept(
                { ext ->
                    if (ext != null) {
                        ext.setMessageDelegate(object : WebExtension.MessageDelegate {
                            override fun onConnect(port: WebExtension.Port) {
                                shieldPort = port
                                sendStateToShieldExtension()
                                port.setDelegate(object : WebExtension.PortDelegate {
                                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                                        val json = message as? JSONObject ?: return
                                        if (json.optString("type") == "blocked") {
                                            _totalTrackersBlocked.update { it + 1 }
                                        }
                                    }

                                    override fun onDisconnect(port: WebExtension.Port) {
                                        if (shieldPort === port) shieldPort = null
                                    }
                                })
                            }

                            override fun onMessage(
                                nativeApp: String,
                                message: Any,
                                sender: WebExtension.MessageSender
                            ): GeckoResult<Any>? = null
                        }, NATIVE_APP)
                    }
                },
                { err ->
                    Log.w(TAG, "Built-in Anomah Shield extension install warning", err)
                }
            )
    }

    private fun buildContentBlockingSettings(prefs: UserPreferences): ContentBlocking.Settings {
        val builder = ContentBlocking.Settings.Builder()
        if (prefs.shieldEnabled) {
            builder
                .antiTracking(ContentBlocking.AntiTracking.STRICT)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
                .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
                .strictSocialTrackingProtection(true)
        } else {
            builder
                .antiTracking(ContentBlocking.AntiTracking.NONE)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                .strictSocialTrackingProtection(false)
        }
        return builder.build()
    }

    private fun writeGeckoProxyConfig(
        prefs: UserPreferences,
        socksHost: String,
        socksPort: Int
    ): File {
        val configFile = File(appContext.filesDir, "anomah-geckoview-config.yaml")
        val yaml = """
            prefs:
              network.proxy.type: 1
              network.proxy.socks: "$socksHost"
              network.proxy.socks_port: $socksPort
              network.proxy.socks_version: 5
              network.proxy.socks_remote_dns: true
              network.proxy.no_proxies_on: ""
              network.dns.blockDotOnion: false
              media.peerconnection.enabled: ${!prefs.webRtcDisabled}
              privacy.resistFingerprinting: ${prefs.antiFingerprinting}
              network.http.referer.XOriginPolicy: 2
              beacon.enabled: false
              dom.battery.enabled: false
              webgl.disabled: ${prefs.securityLevel == SecurityLevel.SAFEST}
        """.trimIndent()
        runCatching { configFile.writeText(yaml) }
        return configFile
    }
}
