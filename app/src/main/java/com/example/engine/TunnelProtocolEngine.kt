package com.example.engine

import com.example.data.local.ServerEntity
import com.example.model.AppSettings
import com.example.model.ConnectionState
import com.example.model.ProtocolType
import com.example.model.TunnelStats
import kotlinx.coroutines.flow.StateFlow
import java.net.Socket

data class EngineContext(
    val server: ServerEntity,
    val decryptedSecret: String,
    val settings: AppSettings,
    val protectSocket: (Socket) -> Boolean = { true },
    val testTargetHost: String = "cloudflare-dns.com",
    val testTargetPort: Int = 443,
)

data class EngineCapabilities(
    val protocol: ProtocolType,
    val supportsDirectTunneling: Boolean,
    val supportsPayloadInjection: Boolean,
    val supportsTlsSni: Boolean,
    val supportsUdp: Boolean,
    val engineLabel: String,
    val limitationNote: String? = null,
)

data class EngineTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val summary: String,
    val handshakeDetails: String = "",
)

/**
 * Common lifecycle interface implemented by every protocol integration module.
 * Decouples the VPN engine and UI from individual transport implementations.
 */
interface TunnelProtocolEngine {
    val protocol: ProtocolType
    val capabilities: EngineCapabilities
    val stateFlow: StateFlow<ConnectionState>
    val statsFlow: StateFlow<TunnelStats>

    suspend fun initialize(context: EngineContext)
    suspend fun connect(): Result<String>
    suspend fun disconnect()
    suspend fun testConnection(): EngineTestResult
    fun activeSocket(): Socket? = null
}
