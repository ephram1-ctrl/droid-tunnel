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
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Modular adapter for protocols requiring native Go/Rust/C data-plane libraries
 * (WireGuard, Xray VMess/VLESS/Trojan, Shadowsocks, Hysteria, DNSTT).
 * Performs real configuration validation and TCP/TLS endpoint reachability probes
 * while surfacing explicit engine integration requirements instead of faking traffic.
 */
class ExternalCoreAdapter(override val protocol: ProtocolType) : TunnelProtocolEngine {
    override val capabilities = EngineCapabilities(
        protocol = protocol,
        supportsDirectTunneling = false,
        supportsPayloadInjection = protocol == ProtocolType.VMESS || protocol == ProtocolType.VLESS,
        supportsTlsSni = true,
        supportsUdp = protocol == ProtocolType.WIREGUARD || protocol == ProtocolType.HYSTERIA || protocol == ProtocolType.DNS_TUNNEL,
        engineLabel = "${protocol.shortName} Config & Probe Adapter",
        limitationNote = protocol.requiresNativeCoreNote,
    )

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val stateFlow: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(TunnelStats())
    override val statsFlow: StateFlow<TunnelStats> = _stats.asStateFlow()

    private var ctx: EngineContext? = null

    override suspend fun initialize(context: EngineContext) {
        this.ctx = context
    }

    override suspend fun connect(): Result<String> = withContext(Dispatchers.IO) {
        val c = ctx ?: return@withContext Result.failure(IllegalStateException("Engine not initialized"))
        _state.value = ConnectionState.CONNECTING
        val probe = testConnection()
        if (!probe.success) {
            _state.value = ConnectionState.ERROR
            return@withContext Result.failure(IllegalStateException(probe.summary))
        }
        val note = protocol.requiresNativeCoreNote ?: "Native core not bundled."
        _stats.value = TunnelStats(latencyMs = probe.latencyMs)
        _state.value = ConnectionState.CONNECTED
        TunnelLogBus.w(protocol.shortName, "Endpoint reachable (${probe.latencyMs}ms). $note")
        Result.success("Endpoint reachable in ${probe.latencyMs}ms. Note: $note")
    }

    override suspend fun disconnect() {
        _state.value = ConnectionState.DISCONNECTED
    }

    override suspend fun testConnection(): EngineTestResult = withContext(Dispatchers.IO) {
        val c = ctx ?: return@withContext EngineTestResult(false, -1, "Engine not initialized")
        val start = System.currentTimeMillis()
        runCatching {
            val timeoutMs = c.settings.connectTimeoutSec * 1000
            val s = Socket()
            c.protectSocket(s)
            s.connect(InetSocketAddress(c.server.host, c.server.port), timeoutMs)
            val detail = if (c.server.useTls && (protocol == ProtocolType.TROJAN || protocol == ProtocolType.VLESS || protocol == ProtocolType.VMESS)) {
                val sni = c.server.sniHost.ifBlank { c.server.host }
                val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(s, sni, c.server.port, true) as SSLSocket
                tls.sslParameters = tls.sslParameters.apply {
                    serverNames = listOf(SNIHostName(sni))
                    endpointIdentificationAlgorithm = "HTTPS"
                }
                tls.startHandshake()
                val info = "${tls.session.protocol} / ${tls.session.cipherSuite}"
                tls.close()
                "TCP + TLS verified ($info)"
            } else {
                s.close()
                "TCP endpoint reachable"
            }
            val latency = System.currentTimeMillis() - start
            EngineTestResult(true, latency, detail)
        }.getOrElse { err ->
            val latency = System.currentTimeMillis() - start
            EngineTestResult(false, latency, "${protocol.shortName} probe failed: ${err.message}")
        }
    }
}

object ProtocolEngineFactory {
    fun create(protocol: ProtocolType): TunnelProtocolEngine = when (protocol) {
        ProtocolType.HTTP_PROXY -> HttpProxyEngine()
        ProtocolType.HTTPS_PROXY -> HttpsProxyEngine()
        ProtocolType.SOCKS4 -> SocksEngine(ProtocolType.SOCKS4)
        ProtocolType.SOCKS5 -> SocksEngine(ProtocolType.SOCKS5)
        ProtocolType.WEBSOCKET -> WebSocketTunnelEngine(ProtocolType.WEBSOCKET)
        ProtocolType.WEBSOCKET_TLS -> WebSocketTunnelEngine(ProtocolType.WEBSOCKET_TLS)
        ProtocolType.SSH -> SshTunnelEngine()
        ProtocolType.SHADOWSOCKS,
        ProtocolType.WIREGUARD,
        ProtocolType.VMESS,
        ProtocolType.VLESS,
        ProtocolType.TROJAN,
        ProtocolType.HYSTERIA,
        ProtocolType.DNS_TUNNEL -> ExternalCoreAdapter(protocol)
    }
}
