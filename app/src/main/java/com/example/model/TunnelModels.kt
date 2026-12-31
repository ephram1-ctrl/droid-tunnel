package com.example.model

import com.example.logging.LogLevel

enum class ProtocolType(
    val displayName: String,
    val shortName: String,
    val defaultPort: Int,
    val isBuiltInEngine: Boolean,
    val engineSummary: String,
    val requiresNativeCoreNote: String? = null,
) {
    HTTP_PROXY(
        displayName = "HTTP Proxy (CONNECT)",
        shortName = "HTTP",
        defaultPort = 8080,
        isBuiltInEngine = true,
        engineSummary = "Native TCP HTTP CONNECT tunnel with custom headers & payload templates",
    ),
    HTTPS_PROXY(
        displayName = "HTTPS Proxy (TLS)",
        shortName = "HTTPS",
        defaultPort = 443,
        isBuiltInEngine = true,
        engineSummary = "TLS 1.2/1.3 wrapped HTTP CONNECT tunnel with strict certificate validation & SNI",
    ),
    SOCKS4(
        displayName = "SOCKS4 / 4a",
        shortName = "SOCKS4",
        defaultPort = 1080,
        isBuiltInEngine = true,
        engineSummary = "Direct SOCKS4/4a TCP proxy handshake engine",
    ),
    SOCKS5(
        displayName = "SOCKS5",
        shortName = "SOCKS5",
        defaultPort = 1080,
        isBuiltInEngine = true,
        engineSummary = "RFC 1928 / RFC 1929 authenticated SOCKS5 proxy handshake engine",
    ),
    WEBSOCKET(
        displayName = "WebSocket (WS)",
        shortName = "WS",
        defaultPort = 80,
        isBuiltInEngine = true,
        engineSummary = "OkHttp WebSocket upgrade tunnel with ping/pong RTT monitoring",
    ),
    WEBSOCKET_TLS(
        displayName = "WebSocket Secure (WSS)",
        shortName = "WSS",
        defaultPort = 443,
        isBuiltInEngine = true,
        engineSummary = "TLS-verified WebSocket over HTTPS with custom SNI & headers",
    ),
    SSH(
        displayName = "SSH Tunnel",
        shortName = "SSH",
        defaultPort = 22,
        isBuiltInEngine = true,
        engineSummary = "SSH-2 direct/proxy/TLS transport negotiation & host-key verification",
        requiresNativeCoreNote = "Full encrypted SSH dynamic port forwarding requires bundling SSHJ or libssh2 native binary.",
    ),
    SHADOWSOCKS(
        displayName = "Shadowsocks (AEAD)",
        shortName = "SS",
        defaultPort = 8388,
        isBuiltInEngine = false,
        engineSummary = "ss:// parser, cipher validation & TCP reachability probe",
        requiresNativeCoreNote = "Requires bundling shadowsocks-rust native core (.so) for packet encapsulation.",
    ),
    WIREGUARD(
        displayName = "WireGuard",
        shortName = "WG",
        defaultPort = 51820,
        isBuiltInEngine = false,
        engineSummary = "INI .conf parser, key validator & endpoint probe",
        requiresNativeCoreNote = "Requires bundling wireguard-android (libwg-go.so) for UDP Noise_IK tunneling.",
    ),
    VMESS(
        displayName = "Xray VMess",
        shortName = "VMess",
        defaultPort = 443,
        isBuiltInEngine = false,
        engineSummary = "vmess:// Base64 JSON parser, TLS/SNI validation & endpoint probe",
        requiresNativeCoreNote = "Requires bundling libv2ray/Xray-core Go mobile AAR for data plane forwarding.",
    ),
    VLESS(
        displayName = "Xray VLESS",
        shortName = "VLESS",
        defaultPort = 443,
        isBuiltInEngine = false,
        engineSummary = "vless:// URI parser, flow/reality metadata & endpoint probe",
        requiresNativeCoreNote = "Requires bundling libv2ray/Xray-core Go mobile AAR for data plane forwarding.",
    ),
    TROJAN(
        displayName = "Trojan",
        shortName = "Trojan",
        defaultPort = 443,
        isBuiltInEngine = false,
        engineSummary = "trojan:// URI parser, TLS verification & endpoint probe",
        requiresNativeCoreNote = "Requires bundling Xray-core / Trojan-go native AAR for data plane forwarding.",
    ),
    HYSTERIA(
        displayName = "Hysteria 2 (QUIC)",
        shortName = "HY2",
        defaultPort = 443,
        isBuiltInEngine = false,
        engineSummary = "hy2:// URI parser, SNI/obfs validation & reachability probe",
        requiresNativeCoreNote = "Requires bundling Hysteria QUIC Go mobile library for UDP encapsulation.",
    ),
    DNS_TUNNEL(
        displayName = "DNS Tunnel / DoH / DoT",
        shortName = "DNS",
        defaultPort = 443,
        isBuiltInEngine = true,
        engineSummary = "Live RFC 8484 DNS-over-HTTPS, DNS-over-TLS & DNS tunnel diagnostics",
        requiresNativeCoreNote = "Raw DNSTT payload tunneling over UDP/53 requires bundling dnstt-client native binary.",
    ),
}

enum class ConnectionState(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting"),
    DISCONNECTING("Disconnecting"),
    ERROR("Error"),
}

data class TunnelStats(
    val uploadSpeedBps: Long = 0L,
    val downloadSpeedBps: Long = 0L,
    val totalUploadedBytes: Long = 0L,
    val totalDownloadedBytes: Long = 0L,
    val durationSeconds: Long = 0L,
    val latencyMs: Long = -1L,
    val packetsIn: Long = 0L,
    val packetsOut: Long = 0L,
)

enum class SplitTunnelMode(val label: String) {
    OFF("All Apps (Off)"),
    INCLUDE("Include Selected"),
    EXCLUDE("Exclude Selected"),
}

enum class DnsPreset(val label: String, val primary: String, val secondary: String, val dohUrl: String, val dotHost: String) {
    AUTO("Automatic (System)", "", "", "", ""),
    CLOUDFLARE("Cloudflare", "1.1.1.1", "1.0.0.1", "https://cloudflare-dns.com/dns-query", "1dot1dot1dot1.cloudflare-dns.com"),
    GOOGLE("Google Public DNS", "8.8.8.8", "8.8.4.4", "https://dns.google/dns-query", "dns.google"),
    QUAD9("Quad9", "9.9.9.9", "149.112.112.112", "https://dns.quad9.net/dns-query", "dns.quad9.net"),
    CUSTOM("Custom DNS", "", "", "", ""),
}

enum class DnsTransportMode(val label: String) {
    STANDARD("Standard UDP/53"),
    DOH("DNS-over-HTTPS (DoH)"),
    DOT("DNS-over-TLS (DoT)"),
}

data class AppSettings(
    val mtu: Int = 1400,
    val connectTimeoutSec: Int = 15,
    val keepaliveSec: Int = 30,
    val autoReconnect: Boolean = true,
    val udpEnabled: Boolean = true,
    val ipv6Enabled: Boolean = true,
    val compressionEnabled: Boolean = false,
    val switchOnNetworkChange: Boolean = true,
    val showNotifications: Boolean = true,
    val autoConnectOnLaunch: Boolean = false,
    val dnsPreset: DnsPreset = DnsPreset.CLOUDFLARE,
    val dnsTransport: DnsTransportMode = DnsTransportMode.DOH,
    val customDnsPrimary: String = "1.1.1.1",
    val customDnsSecondary: String = "1.0.0.1",
    val customDohUrl: String = "https://cloudflare-dns.com/dns-query",
    val customDotHost: String = "1dot1dot1dot1.cloudflare-dns.com",
    val splitTunnelMode: SplitTunnelMode = SplitTunnelMode.OFF,
    val logLevel: LogLevel = LogLevel.INFO,
    val proxyChainEnabled: Boolean = false,
    val proxyChainHost: String = "",
    val proxyChainPort: Int = 8080,
)

data class HttpHeaderEntry(
    val name: String,
    val value: String,
    val enabled: Boolean = true,
)

data class NetworkSnapshot(
    val networkType: String = "Unknown",
    val isMetered: Boolean = false,
    val localIpv4: String = "—",
    val localIpv6: String = "—",
    val publicIp: String = "—",
    val publicIpVersion: String = "—",
    val hasActiveVpn: Boolean = false,
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSelected: Boolean = false,
)

data class TlsInspectionResult(
    val host: String,
    val port: Int,
    val sniUsed: String,
    val tlsVersion: String,
    val cipherSuite: String,
    val subject: String,
    val issuer: String,
    val validFrom: String,
    val validUntil: String,
    val sha256Fingerprint: String,
    val sanEntries: List<String>,
    val chainLength: Int,
    val handshakeMs: Long,
    val trusted: Boolean,
    val error: String? = null,
)

data class HttpResponseResult(
    val url: String,
    val method: String,
    val statusCode: Int,
    val statusMessage: String,
    val protocol: String,
    val durationMs: Long,
    val headers: List<Pair<String, String>>,
    val redirects: List<String>,
    val bodyPreview: String,
    val bodySizeBytes: Int,
    val error: String? = null,
)

data class DnsLookupResult(
    val domain: String,
    val recordType: String,
    val resolver: String,
    val answers: List<String>,
    val systemAddresses: List<String>,
    val durationMs: Long,
    val potentialLeakWarning: String? = null,
    val error: String? = null,
)

data class DiagnosticsCheckResult(
    val title: String,
    val target: String,
    val success: Boolean,
    val latencyMs: Long,
    val details: String,
)
