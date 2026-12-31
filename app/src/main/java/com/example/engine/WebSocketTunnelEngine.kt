package com.example.engine

import com.example.logging.TunnelLogBus
import com.example.model.ConnectionState
import com.example.model.ProtocolType
import com.example.model.TunnelStats
import com.example.payload.PayloadEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * Real OkHttp WebSocket (ws:// and wss://) tunnel engine with custom path,
 * custom headers, strict TLS verification for WSS, and ping/pong monitoring.
 */
class WebSocketTunnelEngine(override val protocol: ProtocolType) : TunnelProtocolEngine {
    override val capabilities = EngineCapabilities(
        protocol = protocol,
        supportsDirectTunneling = true,
        supportsPayloadInjection = true,
        supportsTlsSni = protocol == ProtocolType.WEBSOCKET_TLS,
        supportsUdp = false,
        engineLabel = if (protocol == ProtocolType.WEBSOCKET_TLS) "OkHttp WSS (TLS)" else "OkHttp WS",
    )

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val stateFlow: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(TunnelStats())
    override val statsFlow: StateFlow<TunnelStats> = _stats.asStateFlow()

    private var ctx: EngineContext? = null
    private var webSocket: WebSocket? = null

    override suspend fun initialize(context: EngineContext) {
        this.ctx = context
    }

    override suspend fun connect(): Result<String> = withContext(Dispatchers.IO) {
        val c = ctx ?: return@withContext Result.failure(IllegalStateException("Engine not initialized"))
        _state.value = ConnectionState.CONNECTING
        val start = System.currentTimeMillis()
        val deferred = CompletableDeferred<Result<String>>()

        val scheme = if (protocol == ProtocolType.WEBSOCKET_TLS || c.server.useTls) "wss" else "ws"
        val path = c.server.wsPath.trim().let { if (it.startsWith("/")) it else "/$it" }
        val url = "$scheme://${c.server.host}:${c.server.port}$path"

        val client = OkHttpClient.Builder()
            .connectTimeout(c.settings.connectTimeoutSec.toLong(), TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(c.settings.keepaliveSec.toLong(), TimeUnit.SECONDS)
            .build()

        val reqBuilder = Request.Builder().url(url)
        val headers = PayloadEngine.headersFromJson(c.server.customHeadersJson)
        var hasHost = false
        headers.filter { it.enabled && it.name.isNotBlank() }.forEach { h ->
            if (h.name.equals("Host", ignoreCase = true)) hasHost = true
            val resolved = PayloadEngine.render(
                h.value,
                c.server.host,
                c.server.port,
                sni = c.server.sniHost.ifBlank { c.server.host },
            )
            reqBuilder.header(h.name, resolved)
        }
        if (!hasHost && c.server.sniHost.isNotBlank()) {
            reqBuilder.header("Host", c.server.sniHost)
        }

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val latency = System.currentTimeMillis() - start
                _stats.value = TunnelStats(latencyMs = latency)
                _state.value = ConnectionState.CONNECTED
                TunnelLogBus.i(protocol.shortName, "WebSocket opened: HTTP ${response.code} (${latency}ms)")
                deferred.complete(Result.success("WebSocket ${response.code} ${response.message} in ${latency}ms"))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                _stats.value = _stats.value.copy(
                    totalDownloadedBytes = _stats.value.totalDownloadedBytes + text.toByteArray().size,
                    packetsIn = _stats.value.packetsIn + 1,
                )
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val codeInfo = response?.let { " (HTTP ${it.code})" } ?: ""
                val msg = "${t.message ?: "WebSocket failure"}$codeInfo"
                _state.value = ConnectionState.ERROR
                TunnelLogBus.e(protocol.shortName, msg)
                if (!deferred.isCompleted) deferred.complete(Result.failure(IllegalStateException(msg, t)))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _state.value = ConnectionState.DISCONNECTED
                TunnelLogBus.i(protocol.shortName, "WebSocket closed: $code $reason")
            }
        }

        webSocket = client.newWebSocket(reqBuilder.build(), listener)
        runCatching {
            withTimeout((c.settings.connectTimeoutSec + 2) * 1000L) {
                deferred.await()
            }
        }.getOrElse { err ->
            webSocket?.cancel()
            _state.value = ConnectionState.ERROR
            Result.failure(err)
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        _state.value = ConnectionState.DISCONNECTING
        webSocket?.close(1000, "User disconnected")
        webSocket = null
        _state.value = ConnectionState.DISCONNECTED
    }

    override suspend fun testConnection(): EngineTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val res = connect()
        val latency = System.currentTimeMillis() - start
        disconnect()
        EngineTestResult(res.isSuccess, latency, res.getOrElse { it.message ?: "WebSocket test failed" })
    }
}
