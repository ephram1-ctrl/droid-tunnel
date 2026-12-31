package com.example.vpn

import com.example.model.ConnectionState
import com.example.model.TunnelStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide reactive bridge between DroidTunnelVpnService and the Compose UI/ViewModel.
 */
object VpnStateHolder {
    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _stats = MutableStateFlow(TunnelStats())
    val stats: StateFlow<TunnelStats> = _stats.asStateFlow()

    private val _activeServerName = MutableStateFlow<String?>(null)
    val activeServerName: StateFlow<String?> = _activeServerName.asStateFlow()

    private val _activeProtocolName = MutableStateFlow<String?>(null)
    val activeProtocolName: StateFlow<String?> = _activeProtocolName.asStateFlow()

    private val _statusDetail = MutableStateFlow("Ready to connect")
    val statusDetail: StateFlow<String> = _statusDetail.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun updateState(state: ConnectionState, detail: String = state.label) {
        _connectionState.value = state
        _statusDetail.value = detail
        if (state == ConnectionState.CONNECTED || state == ConnectionState.DISCONNECTED) {
            if (state == ConnectionState.CONNECTED) _lastError.value = null
        }
    }

    fun setError(message: String) {
        _lastError.value = message
        _connectionState.value = ConnectionState.ERROR
        _statusDetail.value = message
    }

    fun clearError() {
        _lastError.value = null
    }

    fun setActiveTarget(serverName: String?, protocolName: String?) {
        _activeServerName.value = serverName
        _activeProtocolName.value = protocolName
    }

    fun updateStats(stats: TunnelStats) {
        _stats.value = stats
    }

    fun resetStats() {
        _stats.value = TunnelStats()
    }
}
