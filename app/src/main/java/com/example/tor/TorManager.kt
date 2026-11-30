package com.example.tor

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.example.data.prefs.BridgeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.freehaven.tor.control.EventHandler
import net.freehaven.tor.control.TorControlConnection
import org.torproject.jni.TorService
import java.io.File

class TorManager(private val appContext: Context) {

    companion object {
        private const val TAG = "AnomahTorManager"
        private val BOOTSTRAP_PROGRESS_REGEX = Regex("""PROGRESS=(\d+)""")
        private val BOOTSTRAP_SUMMARY_REGEX = Regex("""SUMMARY="([^"]+)"""")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _torState = MutableStateFlow(TorState())
    val torState: StateFlow<TorState> = _torState.asStateFlow()

    private var torService: TorService? = null
    private var controlConnection: TorControlConnection? = null
    private var isBound = false
    private var receiverRegistered = false
    private var monitorJob: Job? = null

    private var desiredBridgeMode: BridgeMode = BridgeMode.NONE
    private var desiredCustomBridges: String = ""

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != TorService.ACTION_STATUS) return
            val status = intent.getStringExtra(TorService.EXTRA_STATUS) ?: return
            Log.d(TAG, "TorService broadcast status: $status")
            when (status) {
                TorService.STATUS_STARTING -> {
                    _torState.update {
                        it.copy(
                            connectionState = TorConnectionState.BOOTSTRAPPING,
                            bootstrapSummary = "Starting native Tor daemon…",
                            errorMessage = null
                        )
                    }
                    attachControlEventsWithRetry()
                }
                TorService.STATUS_ON -> {
                    attachControlEventsWithRetry()
                }
                TorService.STATUS_STOPPING -> {
                    _torState.update {
                        it.copy(
                            connectionState = TorConnectionState.DISCONNECTED,
                            bootstrapProgress = 0,
                            bootstrapSummary = "Closing Tor circuits…",
                            circuitPath = emptyList()
                        )
                    }
                }
                TorService.STATUS_OFF -> {
                    _torState.update {
                        it.copy(
                            connectionState = TorConnectionState.DISCONNECTED,
                            bootstrapProgress = 0,
                            bootstrapSummary = "Disconnected from Tor network",
                            circuitPath = emptyList()
                        )
                    }
                }
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? TorService.LocalBinder
            torService = binder?.service
            isBound = torService != null
            if (isBound) {
                attachControlEventsWithRetry()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            torService = null
            controlConnection = null
            isBound = false
            _torState.update {
                it.copy(
                    connectionState = TorConnectionState.DISCONNECTED,
                    bootstrapProgress = 0,
                    bootstrapSummary = "Tor daemon disconnected",
                    circuitPath = emptyList()
                )
            }
        }
    }

    fun updateBridgePreferences(mode: BridgeMode, customBridges: String) {
        desiredBridgeMode = mode
        desiredCustomBridges = customBridges
        _torState.update { it.copy(bridgeMode = mode) }
        writeTorrcOverrides()
        if (_torState.value.isConnected || _torState.value.isConnecting) {
            scope.launch {
                applyBridgeConfLive()
            }
        }
    }

    fun startTor() {
        registerStatusReceiverIfNeeded()
        writeTorrcOverrides()

        _torState.update {
            it.copy(
                connectionState = TorConnectionState.BOOTSTRAPPING,
                bootstrapProgress = maxOf(it.bootstrapProgress, 5),
                bootstrapSummary = "Initializing Tor Onion Router…",
                errorMessage = null
            )
        }

        // Start Anomah foreground service to hold notification & lifecycle
        try {
            val fgIntent = Intent(appContext, AnomahTorService::class.java).apply {
                action = AnomahTorService.ACTION_START
            }
            ContextCompat.startForegroundService(appContext, fgIntent)
        } catch (e: Exception) {
            // Do not crash UI if OS temporarily delays foreground service promotion;
            // TorService binding below still runs inside the active app process.
            Log.w(TAG, "AnomahTorService foreground promotion deferred", e)
        }

        // Bind real guardianproject TorService (TorService.onCreate initializes the daemon thread)
        try {
            val torIntent = Intent(appContext, TorService::class.java).apply {
                action = TorService.ACTION_START
            }
            if (!isBound) {
                appContext.bindService(torIntent, serviceConnection, Context.BIND_AUTO_CREATE)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start TorService", e)
            _torState.update {
                it.copy(
                    connectionState = TorConnectionState.ERROR,
                    errorMessage = e.localizedMessage ?: "Failed to start Tor daemon"
                )
            }
        }
    }

    fun stopTor() {
        monitorJob?.cancel()
        controlConnection = null
        try {
            if (isBound) {
                appContext.unbindService(serviceConnection)
                isBound = false
            }
        } catch (_: Exception) {
        }
        try {
            appContext.stopService(Intent(appContext, TorService::class.java))
        } catch (_: Exception) {
        }
        try {
            val stopFgIntent = Intent(appContext, AnomahTorService::class.java).apply {
                action = AnomahTorService.ACTION_STOP
            }
            appContext.startService(stopFgIntent)
        } catch (_: Exception) {
        }
        _torState.update {
            TorState(
                connectionState = TorConnectionState.DISCONNECTED,
                bootstrapProgress = 0,
                bootstrapSummary = "Disconnected — fail-closed protection active",
                bridgeMode = desiredBridgeMode
            )
        }
    }

    suspend fun requestNewIdentity(): Boolean = withContext(Dispatchers.IO) {
        val conn = controlConnection ?: torService?.torControlConnection
        if (conn == null) {
            return@withContext false
        }
        return@withContext try {
            conn.signal("NEWNYM")
            _torState.update {
                it.copy(
                    lastNewIdentityTimestamp = System.currentTimeMillis(),
                    bootstrapSummary = "Identity rotated — building fresh circuit…"
                )
            }
            delay(800)
            refreshCircuitStatus(conn)
            true
        } catch (e: Exception) {
            Log.e(TAG, "SIGNAL NEWNYM failed", e)
            false
        }
    }

    suspend fun refreshCircuitInfo() = withContext(Dispatchers.IO) {
        val conn = controlConnection ?: torService?.torControlConnection ?: return@withContext
        refreshCircuitStatus(conn)
    }

    private fun registerStatusReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter(TorService.ACTION_STATUS)
        LocalBroadcastManager.getInstance(appContext).registerReceiver(statusReceiver, filter)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appContext.registerReceiver(statusReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun attachControlEventsWithRetry() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            var attempts = 0
            while (attempts < 40) {
                val conn = torService?.torControlConnection
                if (conn != null) {
                    controlConnection = conn
                    setupControlListeners(conn)
                    return@launch
                }
                attempts++
                delay(250)
            }
        }
    }

    private suspend fun setupControlListeners(conn: TorControlConnection) {
        try {
            conn.setEventHandler(object : EventHandler {
                override fun unrecognized(type: String?, msg: String?) {
                    if (type == "STATUS_CLIENT" && msg != null) {
                        parseBootstrapLine(msg)
                    }
                }

                override fun message(severity: String?, msg: String?) {
                    if (msg != null && msg.contains("Bootstrapped")) {
                        parseBootstrapNotice(msg)
                    }
                }

                override fun circuitStatus(status: String?, circID: String?, path: String?) {
                    if (status == "BUILT" && !path.isNullOrBlank()) {
                        val parsed = parseCircuitPath(path)
                        if (parsed.isNotEmpty()) {
                            _torState.update { it.copy(circuitPath = parsed) }
                        }
                    }
                }

                override fun streamStatus(status: String?, streamID: String?, target: String?) = Unit

                override fun orConnStatus(status: String?, orName: String?) = Unit

                override fun newDescriptors(orList: MutableList<String>?) = Unit

                override fun bandwidthUsed(read: Long, written: Long) {
                    _torState.update {
                        it.copy(
                            bytesRead = it.bytesRead + read,
                            bytesWritten = it.bytesWritten + written
                        )
                    }
                }
            })

            conn.setEvents(listOf("STATUS_CLIENT", "CIRC", "BW", "NOTICE", "WARN", "ERR"))

            // Query initial state immediately in case bootstrap already progressed
            applyBridgeConfLive()
            val bootstrapLine = runCatching { conn.getInfo("status/bootstrap-phase") }.getOrNull()
            if (!bootstrapLine.isNullOrBlank()) {
                parseBootstrapLine(bootstrapLine)
            }

            val version = runCatching { conn.getInfo("version") }.getOrNull()
            val socksListener = runCatching { conn.getInfo("net/listeners/socks") }.getOrNull()
            val parsedSocks = parseSocksListener(socksListener)

            _torState.update {
                it.copy(
                    torVersion = version,
                    socksHost = parsedSocks.first,
                    socksPort = parsedSocks.second
                )
            }

            refreshCircuitStatus(conn)
        } catch (e: Exception) {
            Log.e(TAG, "Error attaching Tor control listeners", e)
        }
    }

    private fun parseBootstrapLine(msg: String) {
        val progress = BOOTSTRAP_PROGRESS_REGEX.find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val summary = BOOTSTRAP_SUMMARY_REGEX.find(msg)?.groupValues?.getOrNull(1)
        if (progress != null) {
            val newState = if (progress >= 100) {
                TorConnectionState.CONNECTED
            } else {
                TorConnectionState.BOOTSTRAPPING
            }
            _torState.update {
                it.copy(
                    connectionState = newState,
                    bootstrapProgress = progress.coerceIn(0, 100),
                    bootstrapSummary = summary ?: if (progress >= 100) "Connected to Tor network" else "Bootstrapping $progress%",
                    errorMessage = null
                )
            }
        }
    }

    private fun parseBootstrapNotice(msg: String) {
        val pctRegex = Regex("""Bootstrapped (\d+)%.*?: (.+)""")
        val match = pctRegex.find(msg) ?: return
        val progress = match.groupValues[1].toIntOrNull() ?: return
        val summary = match.groupValues[2]
        _torState.update {
            it.copy(
                connectionState = if (progress >= 100) TorConnectionState.CONNECTED else TorConnectionState.BOOTSTRAPPING,
                bootstrapProgress = progress.coerceIn(0, 100),
                bootstrapSummary = summary,
                errorMessage = null
            )
        }
    }

    private fun refreshCircuitStatus(conn: TorControlConnection) {
        try {
            val statusText = conn.getInfo("circuit-status") ?: return
            val builtLine = statusText.lineSequence()
                .firstOrNull { it.contains(" BUILT ") }
                ?: return
            val parts = builtLine.trim().split(" ")
            val pathToken = parts.getOrNull(2) ?: return
            val parsed = parseCircuitPath(pathToken)
            if (parsed.isNotEmpty()) {
                _torState.update { it.copy(circuitPath = parsed) }
            }
        } catch (_: Exception) {
        }
    }

    private fun parseCircuitPath(rawPath: String): List<TorCircuitNode> {
        val hops = rawPath.split(",").filter { it.isNotBlank() }
        return hops.mapIndexed { index, hop ->
            val clean = hop.removePrefix("$")
            val split = clean.split("~", "=")
            val fp = split.getOrNull(0)?.take(10) ?: "Unknown"
            val nick = split.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Relay-$fp"
            val role = when {
                index == 0 -> "Guard Relay"
                index == hops.lastIndex && hops.size > 1 -> "Exit Relay"
                else -> "Middle Relay"
            }
            TorCircuitNode(
                role = role,
                nickname = nick,
                fingerprint = fp
            )
        }
    }

    private fun parseSocksListener(raw: String?): Pair<String, Int> {
        if (raw.isNullOrBlank()) return "127.0.0.1" to 9050
        val cleaned = raw.replace("\"", "").trim().split(" ").firstOrNull() ?: return "127.0.0.1" to 9050
        val idx = cleaned.lastIndexOf(':')
        if (idx <= 0) return "127.0.0.1" to 9050
        val host = cleaned.substring(0, idx)
        val port = cleaned.substring(idx + 1).toIntOrNull() ?: 9050
        return host to port
    }

    private fun writeTorrcOverrides() {
        try {
            val torrcFile = TorService.getTorrc(appContext)
            torrcFile.parentFile?.mkdirs()
            val lines = mutableListOf(
                "SocksPort 127.0.0.1:9050",
                "DNSPort 127.0.0.1:9053",
                "AutomapHostsOnResolve 1",
                "AvoidDiskWrites 1"
            )
            when (desiredBridgeMode) {
                BridgeMode.NONE -> lines.add("UseBridges 0")
                BridgeMode.OBFS4 -> {
                    lines.add("UseBridges 1")
                    // Standard obfs4 placeholder configuration; user custom bridges also supported
                    desiredCustomBridges.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { lines.add("Bridge $it") }
                }
                BridgeMode.SNOWFLAKE -> {
                    lines.add("UseBridges 1")
                    desiredCustomBridges.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { lines.add("Bridge $it") }
                }
                BridgeMode.CUSTOM -> {
                    lines.add("UseBridges 1")
                    desiredCustomBridges.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { line ->
                            lines.add(if (line.startsWith("Bridge ", ignoreCase = true)) line else "Bridge $line")
                        }
                }
            }
            torrcFile.writeText(lines.joinToString("\n"))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to write torrc override", e)
        }
    }

    private fun applyBridgeConfLive() {
        val conn = controlConnection ?: return
        try {
            when (desiredBridgeMode) {
                BridgeMode.NONE -> conn.setConf(listOf("UseBridges 0"))
                BridgeMode.CUSTOM, BridgeMode.OBFS4, BridgeMode.SNOWFLAKE -> {
                    val bridgeLines = desiredCustomBridges.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (bridgeLines.isNotEmpty()) {
                        val confs = mutableListOf("UseBridges 1")
                        bridgeLines.forEach { line ->
                            confs.add(if (line.startsWith("Bridge ", ignoreCase = true)) line else "Bridge $line")
                        }
                        conn.setConf(confs)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Live bridge conf update failed", e)
        }
    }
}
