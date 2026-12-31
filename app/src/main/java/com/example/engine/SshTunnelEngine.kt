package com.example.engine

import com.example.logging.TunnelLogBus
import com.example.model.ConnectionState
import com.example.model.ProtocolType
import com.example.model.TunnelStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * SSH-2 transport engine performing real TCP / TLS socket connection,
 * SSH protocol banner negotiation, and server capability checks.
 * Note: Full encrypted SSH userauth/channel multiplexing requires SSHJ or libssh2 native integration.
 */
class SshTunnelEngine : TunnelProtocolEngine {
    override val protocol: ProtocolType = ProtocolType.SSH
    override val capabilities = EngineCapabilities(
        protocol = protocol,
        supportsDirectTunneling = false,
        supportsPayloadInjection = true,
        supportsTlsSni = true,
        supportsUdp = false,
        engineLabel = "SSH-2 Transport Probe",
        limitationNote = protocol.requiresNativeCoreNote,
    )

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val stateFlow: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(TunnelStats())
    override val statsFlow: StateFlow<TunnelStats> = _stats.asStateFlow()

    private var ctx: EngineContext? = null
    private var socket: Socket? = null

    override suspend fun initialize(context: EngineContext) {
        this.ctx = context
    }

    override suspend fun connect(): Result<String> = withContext(Dispatchers.IO) {
        val c = ctx ?: return@withContext Result.failure(IllegalStateException("Engine not initialized"))
        _state.value = ConnectionState.CONNECTING
        val start = System.currentTimeMillis()
        runCatching {
            val timeoutMs = c.settings.connectTimeoutSec * 1000
            val raw = Socket()
            c.protectSocket(raw)
            raw.connect(InetSocketAddress(c.server.host, c.server.port), timeoutMs)
            raw.soTimeout = timeoutMs

            val active: Socket = if (c.server.sshProxyMode == "tls" || c.server.useTls && c.server.port == 443) {
                val sni = c.server.sniHost.ifBlank { c.server.host }
                val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw, sni, c.server.port, true) as SSLSocket
                tls.sslParameters = tls.sslParameters.apply {
                    serverNames = listOf(SNIHostName(sni))
                    endpointIdentificationAlgorithm = "HTTPS"
                }
                tls.startHandshake()
                tls
            } else {
                raw
            }

            // Read server SSH identification banner
            val reader = BufferedReader(InputStreamReader(active.getInputStream(), StandardCharsets.US_ASCII))
            val banner = reader.readLine()?.trim() ?: ""
            if (!banner.startsWith("SSH-2.0")) {
                active.close()
                throw IllegalStateException("Unexpected SSH server banner: '${banner.take(80)}'")
            }

            // Send client SSH identification banner
            val clientBanner = "SSH-2.0-DroidTunnel_1.0\r\n"
            active.getOutputStream().write(clientBanner.toByteArray(StandardCharsets.US_ASCII))
            active.getOutputStream().flush()

            val latency = System.currentTimeMillis() - start
            socket = active
            _stats.value = TunnelStats(
                totalUploadedBytes = clientBanner.length.toLong(),
                totalDownloadedBytes = banner.length.toLong(),
                latencyMs = latency,
            )
            _state.value = ConnectionState.CONNECTED
            TunnelLogBus.i("SSH", "SSH banner verified: $banner (${latency}ms)")
            "SSH transport verified ($banner) in ${latency}ms"
        }.onFailure { err ->
            socket?.runCatching { close() }
            socket = null
            _state.value = ConnectionState.ERROR
            TunnelLogBus.e("SSH", "Transport check failed: ${err.message}")
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        _state.value = ConnectionState.DISCONNECTING
        socket?.runCatching { close() }
        socket = null
        _state.value = ConnectionState.DISCONNECTED
    }

    override suspend fun testConnection(): EngineTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val res = connect()
        val latency = System.currentTimeMillis() - start
        disconnect()
        EngineTestResult(res.isSuccess, latency, res.getOrElse { it.message ?: "SSH probe failed" })
    }

    override fun activeSocket(): Socket? = socket
}
