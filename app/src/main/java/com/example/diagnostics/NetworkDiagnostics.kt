package com.example.diagnostics

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.logging.TunnelLogBus
import com.example.model.DiagnosticsCheckResult
import com.example.model.DnsLookupResult
import com.example.model.HttpResponseResult
import com.example.model.NetworkSnapshot
import com.example.model.TlsInspectionResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Real network diagnostics and HTTP toolkit powered by OkHttp,
 * Java Sockets, strict SSLSocket handshake inspection, and RFC 8484 DoH.
 */
object NetworkDiagnostics {
    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getLocalNetworkSnapshot(context: Context): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(active)
        val type = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Other"
        }
        val hasVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val isMetered = cm.isActiveNetworkMetered

        var localV4 = "—"
        var localV6 = "—"
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && localV4 == "—") localV4 = addr.hostAddress ?: "—"
                    if (addr is Inet6Address && !addr.isLinkLocalAddress && localV6 == "—") {
                        localV6 = addr.hostAddress?.substringBefore("%") ?: "—"
                    }
                }
            }
        }
        return NetworkSnapshot(
            networkType = type,
            isMetered = isMetered,
            localIpv4 = localV4,
            localIpv6 = localV6,
            hasActiveVpn = hasVpn,
        )
    }

    suspend fun fetchPublicIp(preferIpv6: Boolean = false): Pair<String, String> = withContext(Dispatchers.IO) {
        val endpoint = if (preferIpv6) "https://api64.ipify.org?format=json" else "https://api.ipify.org?format=json"
        runCatching {
            val req = Request.Builder().url(endpoint).get().build()
            baseClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val ip = JSONObject(body).optString("ip", "Unavailable")
                val ver = if (ip.contains(":")) "IPv6" else "IPv4"
                ip to ver
            }
        }.getOrElse {
            "Unavailable" to "Offline"
        }
    }

    suspend fun executeHttpRequest(
        method: String,
        url: String,
        headers: List<Pair<String, String>>,
        body: String = "",
    ): HttpResponseResult = withContext(Dispatchers.IO) {
        val normalizedUrl = url.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val redirects = mutableListOf<String>()
        val client = baseClient.newBuilder()
            .addNetworkInterceptor { chain ->
                val resp = chain.proceed(chain.request())
                if (resp.isRedirect) {
                    val loc = resp.header("Location").orEmpty()
                    redirects.add("${resp.code} → $loc")
                }
                resp
            }
            .build()

        val start = System.currentTimeMillis()
        runCatching {
            val builder = Request.Builder().url(normalizedUrl)
            headers.filter { it.first.isNotBlank() }.forEach { (k, v) ->
                runCatching { builder.header(k.trim(), v.trim()) }
            }
            val safeMethod = method.uppercase().ifBlank { "GET" }
            val reqBody = if (safeMethod in listOf("POST", "PUT", "PATCH")) {
                body.toRequestBody("application/json; charset=utf-8".toMediaType())
            } else null
            builder.method(safeMethod, reqBody)

            client.newCall(builder.build()).execute().use { resp ->
                val duration = System.currentTimeMillis() - start
                val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                val preview = String(rawBytes, Charsets.UTF_8).take(4096)
                val respHeaders = resp.headers.map { it.first to it.second }
                TunnelLogBus.i("HTTP_TOOL", "$safeMethod $normalizedUrl -> ${resp.code} (${duration}ms)")
                HttpResponseResult(
                    url = resp.request.url.toString(),
                    method = safeMethod,
                    statusCode = resp.code,
                    statusMessage = resp.message,
                    protocol = resp.protocol.toString(),
                    durationMs = duration,
                    headers = respHeaders,
                    redirects = redirects,
                    bodyPreview = preview,
                    bodySizeBytes = rawBytes.size,
                )
            }
        }.getOrElse { err ->
            val duration = System.currentTimeMillis() - start
            HttpResponseResult(
                url = normalizedUrl,
                method = method,
                statusCode = 0,
                statusMessage = "Failed",
                protocol = "—",
                durationMs = duration,
                headers = emptyList(),
                redirects = redirects,
                bodyPreview = "",
                bodySizeBytes = 0,
                error = err.message ?: "Request failed",
            )
        }
    }

    suspend fun inspectTlsCertificate(host: String, port: Int = 443, sni: String = ""): TlsInspectionResult =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            val cleanSni = sni.trim().ifEmpty { cleanHost }
            val start = System.currentTimeMillis()
            val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            runCatching {
                Socket().use { raw ->
                    raw.connect(InetSocketAddress(cleanHost, port), 8000)
                    raw.soTimeout = 8000
                    val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(raw, cleanSni, port, true) as SSLSocket
                    tls.sslParameters = tls.sslParameters.apply {
                        serverNames = listOf(SNIHostName(cleanSni))
                        endpointIdentificationAlgorithm = "HTTPS"
                    }
                    tls.startHandshake()
                    val latency = System.currentTimeMillis() - start
                    val session = tls.session
                    val certs = session.peerCertificates.filterIsInstance<X509Certificate>()
                    val leaf = certs.firstOrNull()
                    val sha256 = leaf?.let { cert ->
                        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                        digest.joinToString(":") { "%02X".format(it) }
                    } ?: "—"
                    val sans = leaf?.subjectAlternativeNames?.mapNotNull { entry ->
                        entry.getOrNull(1)?.toString()
                    } ?: emptyList()
                    val result = TlsInspectionResult(
                        host = cleanHost,
                        port = port,
                        sniUsed = cleanSni,
                        tlsVersion = session.protocol,
                        cipherSuite = session.cipherSuite,
                        subject = leaf?.subjectX500Principal?.name ?: "—",
                        issuer = leaf?.issuerX500Principal?.name ?: "—",
                        validFrom = leaf?.notBefore?.let { df.format(it) } ?: "—",
                        validUntil = leaf?.notAfter?.let { df.format(it) } ?: "—",
                        sha256Fingerprint = sha256,
                        sanEntries = sans.take(12),
                        chainLength = certs.size,
                        handshakeMs = latency,
                        trusted = true,
                    )
                    tls.close()
                    TunnelLogBus.i("TLS", "Inspected $cleanHost:$port (SNI=$cleanSni): ${result.tlsVersion} (${latency}ms)")
                    result
                }
            }.getOrElse { err ->
                TlsInspectionResult(
                    host = cleanHost,
                    port = port,
                    sniUsed = cleanSni,
                    tlsVersion = "—",
                    cipherSuite = "—",
                    subject = "—",
                    issuer = "—",
                    validFrom = "—",
                    validUntil = "—",
                    sha256Fingerprint = "—",
                    sanEntries = emptyList(),
                    chainLength = 0,
                    handshakeMs = System.currentTimeMillis() - start,
                    trusted = false,
                    error = err.message ?: "TLS handshake failed",
                )
            }
        }

    suspend fun lookupDns(domain: String, recordType: String = "A", dohEndpoint: String = "https://cloudflare-dns.com/dns-query"): DnsLookupResult =
        withContext(Dispatchers.IO) {
            val cleanDomain = domain.trim()
            val start = System.currentTimeMillis()
            val sysAddrs = runCatching {
                InetAddress.getAllByName(cleanDomain).mapNotNull { it.hostAddress }
            }.getOrDefault(emptyList())

            runCatching {
                val url = "$dohEndpoint?name=$cleanDomain&type=$recordType"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .get()
                    .build()
                baseClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val obj = JSONObject(body)
                    val arr = obj.optJSONArray("Answer")
                    val answers = mutableListOf<String>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.getJSONObject(i)
                            answers.add("${item.optString("data")} (TTL ${item.optInt("TTL")}s)")
                        }
                    }
                    val duration = System.currentTimeMillis() - start
                    val leakWarn = if (recordType == "A" && sysAddrs.isNotEmpty() && answers.isNotEmpty() &&
                        sysAddrs.none { addr -> answers.any { it.startsWith(addr) } }
                    ) {
                        "System resolver returned different records than DoH ($dohEndpoint). Check VPN DNS routing."
                    } else null
                    DnsLookupResult(
                        domain = cleanDomain,
                        recordType = recordType,
                        resolver = dohEndpoint,
                        answers = answers.ifEmpty { listOf("No records returned") },
                        systemAddresses = sysAddrs,
                        durationMs = duration,
                        potentialLeakWarning = leakWarn,
                    )
                }
            }.getOrElse { err ->
                DnsLookupResult(
                    domain = cleanDomain,
                    recordType = recordType,
                    resolver = dohEndpoint,
                    answers = emptyList(),
                    systemAddresses = sysAddrs,
                    durationMs = System.currentTimeMillis() - start,
                    error = err.message ?: "DoH query failed",
                )
            }
        }

    suspend fun testTcpPing(host: String, port: Int, timeoutMs: Int = 5000): DiagnosticsCheckResult =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            val start = System.currentTimeMillis()
            runCatching {
                val resolved = InetAddress.getByName(cleanHost)
                Socket().use { s ->
                    s.connect(InetSocketAddress(resolved, port), timeoutMs)
                }
                val rtt = System.currentTimeMillis() - start
                DiagnosticsCheckResult(
                    title = "TCP Connect",
                    target = "$cleanHost:$port",
                    success = true,
                    latencyMs = rtt,
                    details = "Resolved to ${resolved.hostAddress} • Handshake succeeded",
                )
            }.getOrElse { err ->
                DiagnosticsCheckResult(
                    title = "TCP Connect",
                    target = "$cleanHost:$port",
                    success = false,
                    latencyMs = System.currentTimeMillis() - start,
                    details = err.message ?: "Connection failed",
                )
            }
        }

    suspend fun testWebSocket(url: String, customMessage: String = "ping"): DiagnosticsCheckResult =
        withContext(Dispatchers.IO) {
            val cleanUrl = url.trim().let {
                if (it.startsWith("ws://") || it.startsWith("wss://")) it else "wss://$it"
            }
            val start = System.currentTimeMillis()
            val deferred = CompletableDeferred<DiagnosticsCheckResult>()
            val wsClient = baseClient.newBuilder()
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url(cleanUrl).build()
            val ws: WebSocket = wsClient.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val latency = System.currentTimeMillis() - start
                    if (customMessage.isNotBlank()) webSocket.send(customMessage)
                    webSocket.close(1000, "Diagnostic complete")
                    if (!deferred.isCompleted) {
                        deferred.complete(
                            DiagnosticsCheckResult(
                                title = "WebSocket Test",
                                target = cleanUrl,
                                success = true,
                                latencyMs = latency,
                                details = "HTTP ${response.code} ${response.message} • Sent '$customMessage'",
                            )
                        )
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val latency = System.currentTimeMillis() - start
                    if (!deferred.isCompleted) {
                        deferred.complete(
                            DiagnosticsCheckResult(
                                title = "WebSocket Test",
                                target = cleanUrl,
                                success = false,
                                latencyMs = latency,
                                details = "${t.message ?: "Failed"}${response?.let { " (HTTP ${it.code})" } ?: ""}",
                            )
                        )
                    }
                }
            })
            runCatching {
                withTimeout(10_000L) { deferred.await() }
            }.getOrElse { err ->
                ws.cancel()
                DiagnosticsCheckResult(
                    title = "WebSocket Test",
                    target = cleanUrl,
                    success = false,
                    latencyMs = System.currentTimeMillis() - start,
                    details = err.message ?: "Timed out",
                )
            }
        }
}
