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
import java.nio.charset.StandardCharsets

/**
 * Real SOCKS4/4a and SOCKS5 (RFC 1928 / RFC 1929) handshake & tunnel engine.
 */
class SocksEngine(override val protocol: ProtocolType) : TunnelProtocolEngine {
    override val capabilities = EngineCapabilities(
        protocol = protocol,
        supportsDirectTunneling = true,
        supportsPayloadInjection = false,
        supportsTlsSni = false,
        supportsUdp = protocol == ProtocolType.SOCKS5,
        engineLabel = if (protocol == ProtocolType.SOCKS5) "RFC 1928/1929 SOCKS5" else "SOCKS4/4a",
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
            val s = Socket()
            c.protectSocket(s)
            val timeoutMs = c.settings.connectTimeoutSec * 1000
            s.connect(InetSocketAddress(c.server.host, c.server.port), timeoutMs)
            s.soTimeout = timeoutMs

            val msg = if (protocol == ProtocolType.SOCKS5) {
                performSocks5Handshake(s, c)
            } else {
                performSocks4aHandshake(s, c)
            }

            val latency = System.currentTimeMillis() - start
            socket = s
            _stats.value = TunnelStats(latencyMs = latency)
            _state.value = ConnectionState.CONNECTED
            TunnelLogBus.i(protocol.shortName, "$msg (${latency}ms)")
            "$msg in ${latency}ms"
        }.onFailure { err ->
            socket?.runCatching { close() }
            socket = null
            _state.value = ConnectionState.ERROR
            TunnelLogBus.e(protocol.shortName, "Handshake failed: ${err.message}")
        }
    }

    private fun performSocks5Handshake(s: Socket, c: EngineContext): String {
        val out = s.getOutputStream()
        val inp = s.getInputStream()
        val hasAuth = c.server.username.isNotBlank() && c.decryptedSecret.isNotEmpty()

        // Greeting
        val greeting = if (hasAuth) byteArrayOf(0x05, 0x02, 0x00, 0x02) else byteArrayOf(0x05, 0x01, 0x00)
        out.write(greeting)
        out.flush()

        val choice = ByteArray(2)
        if (inp.read(choice) != 2 || choice[0] != 0x05.toByte()) {
            throw IllegalStateException("Invalid SOCKS5 server greeting")
        }
        val method = choice[1].toInt() and 0xFF
        if (method == 0xFF) throw IllegalStateException("SOCKS5 server rejected authentication methods")

        if (method == 0x02) {
            val userBytes = c.server.username.toByteArray(StandardCharsets.UTF_8)
            val passBytes = c.decryptedSecret.toByteArray(StandardCharsets.UTF_8)
            require(userBytes.size <= 255 && passBytes.size <= 255) { "Credentials exceed SOCKS5 limit" }
            val authReq = ByteArray(3 + userBytes.size + passBytes.size)
            authReq[0] = 0x01
            authReq[1] = userBytes.size.toByte()
            System.arraycopy(userBytes, 0, authReq, 2, userBytes.size)
            authReq[2 + userBytes.size] = passBytes.size.toByte()
            System.arraycopy(passBytes, 0, authReq, 3 + userBytes.size, passBytes.size)
            out.write(authReq)
            out.flush()

            val authResp = ByteArray(2)
            if (inp.read(authResp) != 2 || authResp[1] != 0x00.toByte()) {
                throw IllegalStateException("SOCKS5 username/password authentication failed")
            }
        }

        // CONNECT request (domain name ATYP=0x03)
        val hostBytes = c.testTargetHost.toByteArray(StandardCharsets.UTF_8)
        val req = ByteArray(7 + hostBytes.size)
        req[0] = 0x05 // VER
        req[1] = 0x01 // CONNECT
        req[2] = 0x00 // RSV
        req[3] = 0x03 // DOMAINNAME
        req[4] = hostBytes.size.toByte()
        System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
        req[5 + hostBytes.size] = ((c.testTargetPort shr 8) and 0xFF).toByte()
        req[6 + hostBytes.size] = (c.testTargetPort and 0xFF).toByte()
        out.write(req)
        out.flush()

        val respHead = ByteArray(4)
        if (inp.read(respHead) != 4 || respHead[0] != 0x05.toByte()) {
            throw IllegalStateException("Invalid SOCKS5 CONNECT response")
        }
        if (respHead[1] != 0x00.toByte()) {
            throw IllegalStateException("SOCKS5 CONNECT rejected (reply code 0x${respHead[1].toUByte().toString(16)})")
        }
        // Drain bound address
        when (respHead[3].toInt() and 0xFF) {
            0x01 -> inp.read(ByteArray(6))
            0x03 -> {
                val len = inp.read()
                if (len > 0) inp.read(ByteArray(len + 2))
            }
            0x04 -> inp.read(ByteArray(18))
        }
        return "SOCKS5 CONNECT OK to ${c.testTargetHost}:${c.testTargetPort}"
    }

    private fun performSocks4aHandshake(s: Socket, c: EngineContext): String {
        val out = s.getOutputStream()
        val inp = s.getInputStream()
        val userBytes = c.server.username.toByteArray(StandardCharsets.UTF_8)
        val hostBytes = c.testTargetHost.toByteArray(StandardCharsets.UTF_8)
        val req = ByteArray(8 + userBytes.size + 1 + hostBytes.size + 1)
        req[0] = 0x04 // VER
        req[1] = 0x01 // CONNECT
        req[2] = ((c.testTargetPort shr 8) and 0xFF).toByte()
        req[3] = (c.testTargetPort and 0xFF).toByte()
        // 0.0.0.1 signals SOCKS4a domain resolution
        req[4] = 0x00; req[5] = 0x00; req[6] = 0x00; req[7] = 0x01
        System.arraycopy(userBytes, 0, req, 8, userBytes.size)
        req[8 + userBytes.size] = 0x00
        System.arraycopy(hostBytes, 0, req, 9 + userBytes.size, hostBytes.size)
        req[req.size - 1] = 0x00
        out.write(req)
        out.flush()

        val resp = ByteArray(8)
        if (inp.read(resp) < 2 || resp[1] != 0x5A.toByte()) {
            throw IllegalStateException("SOCKS4a CONNECT rejected (code 0x${resp[1].toUByte().toString(16)})")
        }
        return "SOCKS4a CONNECT OK to ${c.testTargetHost}:${c.testTargetPort}"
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
        EngineTestResult(res.isSuccess, latency, res.getOrElse { it.message ?: "SOCKS test failed" })
    }

    override fun activeSocket(): Socket? = socket
}
