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

/**
 * Real TCP HTTP CONNECT proxy engine supporting custom request templates,
 * header ordering, payload variables, and Basic proxy authentication.
 */
class HttpProxyEngine : TunnelProtocolEngine {
    override val protocol: ProtocolType = ProtocolType.HTTP_PROXY
    override val capabilities = EngineCapabilities(
        protocol = protocol,
        supportsDirectTunneling = true,
        supportsPayloadInjection = true,
        supportsTlsSni = false,
        supportsUdp = false,
        engineLabel = "DroidTunnel HTTP/1.1 CONNECT",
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
        val startMs = System.currentTimeMillis()
        runCatching {
            val s = Socket()
            c.protectSocket(s)
            val timeoutMs = c.settings.connectTimeoutSec * 1000
            s.connect(InetSocketAddress(c.server.host, c.server.port), timeoutMs)
            s.soTimeout = timeoutMs
            s.keepAlive = true
            s.tcpNoDelay = true

            val rawTemplate = c.server.payloadRaw.ifBlank {
                PayloadEngine.presetPayloads.first().third
            }
            var requestText = PayloadEngine.render(
                template = rawTemplate,
                host = c.testTargetHost,
                port = c.testTargetPort,
                sni = c.server.sniHost.ifBlank { c.server.host },
            )
            // Attach Proxy-Authorization if credentials are provided and not already present
            if (c.server.username.isNotBlank() && c.decryptedSecret.isNotEmpty() &&
                !requestText.contains("Proxy-Authorization:", ignoreCase = true)
            ) {
                val creds = Base64.encodeToString(
                    "${c.server.username}:${c.decryptedSecret}".toByteArray(StandardCharsets.UTF_8),
                    Base64.NO_WRAP,
                )
                requestText = requestText.replaceFirst(
                    "\r\n\r\n",
                    "\r\nProxy-Authorization: Basic $creds\r\n\r\n",
                )
            }

            val out = s.getOutputStream()
            var bytesSent = 0L
            for (frame in PayloadEngine.splitFrames(requestText)) {
                val bytes = frame.toByteArray(StandardCharsets.ISO_8859_1)
                out.write(bytes)
                out.flush()
                bytesSent += bytes.size
            }

            val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1))
            val statusLine = reader.readLine() ?: throw IllegalStateException("Proxy closed connection without response")
            val responseHeaders = mutableListOf<String>()
            var bytesRecv = statusLine.length.toLong() + 2
            while (true) {
                val line = reader.readLine() ?: break
                bytesRecv += line.length + 2
                if (line.isEmpty()) break
                responseHeaders.add(line)
            }

            val latency = System.currentTimeMillis() - startMs
            TunnelLogBus.i("HTTP_PROXY", "Handshake ${c.server.host}:${c.server.port} -> $statusLine (${latency}ms)")

            if (!statusLine.contains(" 200")) {
                s.close()
                throw IllegalStateException("Proxy rejected CONNECT: $statusLine")
            }

            socket = s
            _stats.value = TunnelStats(
                totalUploadedBytes = bytesSent,
                totalDownloadedBytes = bytesRecv,
                latencyMs = latency,
            )
            _state.value = ConnectionState.CONNECTED
            "HTTP CONNECT established ($statusLine) in ${latency}ms"
        }.onFailure { err ->
            socket?.runCatching { close() }
            socket = null
            _state.value = ConnectionState.ERROR
            TunnelLogBus.e("HTTP_PROXY", "Connection failed: ${err.message}")
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        _state.value = ConnectionState.DISCONNECTING
        socket?.runCatching { close() }
        socket = null
        _state.value = ConnectionState.DISCONNECTED
    }

    override suspend fun testConnection(): EngineTestResult = withContext(Dispatchers.IO) {
        val c = ctx ?: return@withContext EngineTestResult(false, -1, "Engine not initialized")
        val start = System.currentTimeMillis()
        val res = connect()
        val latency = System.currentTimeMillis() - start
        disconnect()
        if (res.isSuccess) {
            EngineTestResult(true, latency, res.getOrDefault("OK"), "Target: ${c.testTargetHost}:${c.testTargetPort}")
        } else {
            EngineTestResult(false, latency, res.exceptionOrNull()?.message ?: "Handshake failed")
        }
    }

    override fun activeSocket(): Socket? = socket
}
