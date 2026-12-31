package com.example.engine

import android.util.Base64
import com.example.logging.TunnelLogBus
import com.example.model.ConnectionState
import com.example.model.ProtocolType
import com.example.model.TunnelStats
import com.example.payload.PayloadEngine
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
 * TLS-wrapped HTTP CONNECT proxy engine with strict certificate verification
 * enabled by default and configurable SNI hostname routing.
 */
class HttpsProxyEngine : TunnelProtocolEngine {
    override val protocol: ProtocolType = ProtocolType.HTTPS_PROXY
    override val capabilities = EngineCapabilities(
        protocol = protocol,
        supportsDirectTunneling = true,
        supportsPayloadInjection = true,
        supportsTlsSni = true,
        supportsUdp = false,
        engineLabel = "DroidTunnel HTTPS/TLS CONNECT",
    )

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val stateFlow: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(TunnelStats())
    override val statsFlow: StateFlow<TunnelStats> = _stats.asStateFlow()

    private var ctx: EngineContext? = null
    private var sslSocket: SSLSocket? = null

    override suspend fun initialize(context: EngineContext) {
        this.ctx = context
    }

    override suspend fun connect(): Result<String> = withContext(Dispatchers.IO) {
        val c = ctx ?: return@withContext Result.failure(IllegalStateException("Engine not initialized"))
        _state.value = ConnectionState.CONNECTING
        val startMs = System.currentTimeMillis()
        runCatching {
            val timeoutMs = c.settings.connectTimeoutSec * 1000
            val raw = Socket()
            c.protectSocket(raw)
            raw.connect(InetSocketAddress(c.server.host, c.server.port), timeoutMs)
            raw.soTimeout = timeoutMs

            val sni = c.server.sniHost.trim().ifEmpty { c.server.host }
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val tls = factory.createSocket(raw, sni, c.server.port, true) as SSLSocket

            // Set SNI explicitly for TLS routing
            val sslParams = tls.sslParameters
            sslParams.serverNames = listOf(SNIHostName(sni))
            // Enforce endpoint identification (hostname verification) by default
            sslParams.endpointIdentificationAlgorithm = "HTTPS"
            tls.sslParameters = sslParams
            tls.startHandshake()

            val tlsInfo = "${tls.session.protocol} / ${tls.session.cipherSuite}"
            TunnelLogBus.i("HTTPS_PROXY", "TLS handshake OK ($sni): $tlsInfo")

            val template = c.server.payloadRaw.ifBlank { PayloadEngine.presetPayloads.first().third }
            var req = PayloadEngine.render(template, c.testTargetHost, c.testTargetPort, sni = sni)
            if (c.server.username.isNotBlank() && c.decryptedSecret.isNotEmpty() &&
                !req.contains("Proxy-Authorization:", ignoreCase = true)
            ) {
                val creds = Base64.encodeToString(
                    "${c.server.username}:${c.decryptedSecret}".toByteArray(StandardCharsets.UTF_8),
                    Base64.NO_WRAP,
                )
                req = req.replaceFirst("\r\n\r\n", "\r\nProxy-Authorization: Basic $creds\r\n\r\n")
            }

            val bytes = req.toByteArray(StandardCharsets.ISO_8859_1)
            tls.outputStream.write(bytes)
            tls.outputStream.flush()

            val reader = BufferedReader(InputStreamReader(tls.inputStream, StandardCharsets.ISO_8859_1))
            val statusLine = reader.readLine() ?: throw IllegalStateException("TLS proxy closed without response")
            var recvBytes = statusLine.length.toLong() + 2
            while (true) {
                val line = reader.readLine() ?: break
                recvBytes += line.length + 2
                if (line.isEmpty()) break
            }
            if (!statusLine.contains(" 200")) {
                tls.close()
                throw IllegalStateException("HTTPS proxy rejected CONNECT: $statusLine")
            }

            val latency = System.currentTimeMillis() - startMs
            sslSocket = tls
            _stats.value = TunnelStats(
                totalUploadedBytes = bytes.size.toLong(),
                totalDownloadedBytes = recvBytes,
                latencyMs = latency,
            )
            _state.value = ConnectionState.CONNECTED
            "HTTPS tunnel established ($tlsInfo, $statusLine) in ${latency}ms"
        }.onFailure { err ->
            sslSocket?.runCatching { close() }
            sslSocket = null
            _state.value = ConnectionState.ERROR
            TunnelLogBus.e("HTTPS_PROXY", "TLS tunnel failed: ${err.message}")
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        _state.value = ConnectionState.DISCONNECTING
        sslSocket?.runCatching { close() }
        sslSocket = null
        _state.value = ConnectionState.DISCONNECTED
    }

    override suspend fun testConnection(): EngineTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val res = connect()
        val latency = System.currentTimeMillis() - start
        disconnect()
        EngineTestResult(
            success = res.isSuccess,
            latencyMs = latency,
            summary = res.getOrElse { it.message ?: "TLS proxy failed" },
        )
    }

    override fun activeSocket(): Socket? = sslSocket
}
