package com.example.tor

import com.example.data.prefs.BridgeMode

enum class TorConnectionState {
    DISCONNECTED,
    BOOTSTRAPPING,
    CONNECTED,
    ERROR
}

data class TorCircuitNode(
    val role: String,
    val nickname: String,
    val fingerprint: String,
    val ipHint: String? = null
)

data class TorState(
    val connectionState: TorConnectionState = TorConnectionState.DISCONNECTED,
    val bootstrapProgress: Int = 0,
    val bootstrapSummary: String = "Idle — ready to establish Tor circuit",
    val socksHost: String = "127.0.0.1",
    val socksPort: Int = 9050,
    val controlPort: Int = 9051,
    val circuitPath: List<TorCircuitNode> = emptyList(),
    val torVersion: String? = null,
    val bytesRead: Long = 0L,
    val bytesWritten: Long = 0L,
    val bridgeMode: BridgeMode = BridgeMode.NONE,
    val lastNewIdentityTimestamp: Long? = null,
    val errorMessage: String? = null
) {
    val isConnected: Boolean get() = connectionState == TorConnectionState.CONNECTED
    val isConnecting: Boolean get() = connectionState == TorConnectionState.BOOTSTRAPPING
}
