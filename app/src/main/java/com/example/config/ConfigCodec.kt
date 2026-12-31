package com.example.config

import android.util.Base64
import com.example.data.local.ConfigEntity
import com.example.data.local.ServerEntity
import com.example.model.ProtocolType
import com.example.security.PasswordCrypto
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class ImportPreview(
    val detectedFormat: String,
    val protocol: ProtocolType,
    val name: String,
    val host: String,
    val port: Int,
    val sni: String = "",
    val wsPath: String = "/",
    val username: String = "",
    val secretPresent: Boolean = false,
    val rawSecretTransient: String = "",
    val payloadText: String = "",
    val headersJson: String = "[]",
    val httpMethod: String = "CONNECT",
    val httpVersion: String = "HTTP/1.1",
    val useTls: Boolean = true,
    val isEncrypted: Boolean = false,
    val missingFields: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val rawSanitized: String = "",
) {
    val isValid: Boolean get() = errors.isEmpty() && missingFields.isEmpty()
}

/**
 * Smart configuration codec supporting the documented .drcfg JSON format,
 * encrypted .drcfg envelopes, WireGuard INI (.conf), Shadowsocks (ss://),
 * Xray VMess/VLESS/Trojan URIs, Hysteria2 (hy2://), and SSH JSON profiles.
 * Never executes imported scripts or untrusted code, and strips secrets from ordinary exports.
 */
object ConfigCodec {
    const val DRCFG_SCHEMA_VERSION = 1
    const val FILE_EXTENSION = "drcfg"

    fun exportToDrCfg(
        config: ConfigEntity,
        linkedServer: ServerEntity? = null,
        includeSecrets: Boolean = false,
        decryptedSecret: String = "",
    ): String {
        val root = JSONObject().apply {
            put("format", "droid-tunnel-drcfg")
            put("version", DRCFG_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("name", config.name)
            put("description", config.description)
            put("protocol", config.protocol)
            put("server", JSONObject().apply {
                put("host", config.serverHost.ifBlank { linkedServer?.host ?: "" })
                put("port", if (config.serverPort > 0) config.serverPort else linkedServer?.port ?: 443)
                put("sni", config.sniHost.ifBlank { linkedServer?.sniHost ?: "" })
                put("useTls", linkedServer?.useTls ?: true)
                put("verifyCertificate", true)
                put("wsPath", config.wsPath.ifBlank { linkedServer?.wsPath ?: "/" })
                if (includeSecrets && linkedServer != null) {
                    put("username", linkedServer.username)
                    if (decryptedSecret.isNotEmpty()) put("secret", decryptedSecret)
                } else {
                    put("secretsStripped", true)
                }
            })
            put("http", JSONObject().apply {
                put("method", config.httpMethod)
                put("version", config.httpVersion)
                put("payload", config.payloadText)
                put("headersJson", config.headersJson)
            })
        }
        return root.toString(2)
    }

    fun exportEncryptedDrCfg(
        config: ConfigEntity,
        passphrase: String,
        linkedServer: ServerEntity? = null,
        decryptedSecret: String = "",
    ): String {
        val innerJson = exportToDrCfg(
            config = config,
            linkedServer = linkedServer,
            includeSecrets = true,
            decryptedSecret = decryptedSecret,
        )
        return PasswordCrypto.encryptToEnvelope(innerJson, passphrase)
    }

    fun parseAndPreview(rawInput: String, passphrase: String? = null): ImportPreview {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ImportPreview(
                detectedFormat = "Empty",
                protocol = ProtocolType.HTTP_PROXY,
                name = "",
                host = "",
                port = 0,
                errors = listOf("Input configuration is empty."),
            )
        }

        // 1. Encrypted .drcfg envelope
        if (PasswordCrypto.isEncryptedEnvelope(trimmed)) {
            if (passphrase.isNullOrEmpty()) {
                return ImportPreview(
                    detectedFormat = "Encrypted .drcfg (AES-256-GCM)",
                    protocol = ProtocolType.HTTP_PROXY,
                    name = "Encrypted Config",
                    host = "—",
                    port = 0,
                    isEncrypted = true,
                    errors = listOf("Passphrase required to unlock encrypted .drcfg envelope."),
                )
            }
            val decrypted = PasswordCrypto.decryptEnvelope(trimmed, passphrase)
            if (decrypted.isFailure) {
                return ImportPreview(
                    detectedFormat = "Encrypted .drcfg (AES-256-GCM)",
                    protocol = ProtocolType.HTTP_PROXY,
                    name = "Encrypted Config",
                    host = "—",
                    port = 0,
                    isEncrypted = true,
                    errors = listOf("Decryption failed: incorrect passphrase or corrupted file."),
                )
            }
            return parseAndPreview(decrypted.getOrThrow()).copy(isEncrypted = true)
        }

        // 2. Standard .drcfg JSON or SSH JSON
        if (trimmed.startsWith("{")) {
            return parseJsonConfig(trimmed)
        }

        // 3. Share URIs
        return when {
            trimmed.startsWith("vmess://", ignoreCase = true) -> parseVmessUri(trimmed)
            trimmed.startsWith("vless://", ignoreCase = true) -> parseStandardUri(trimmed, ProtocolType.VLESS, "Xray VLESS URI")
            trimmed.startsWith("trojan://", ignoreCase = true) -> parseStandardUri(trimmed, ProtocolType.TROJAN, "Trojan URI")
            trimmed.startsWith("ss://", ignoreCase = true) -> parseShadowsocksUri(trimmed)
            trimmed.startsWith("hysteria2://", ignoreCase = true) || trimmed.startsWith("hy2://", ignoreCase = true) ->
                parseStandardUri(trimmed, ProtocolType.HYSTERIA, "Hysteria2 URI")
            trimmed.contains("[Interface]") && trimmed.contains("[Peer]") -> parseWireGuardConf(trimmed)
            else -> ImportPreview(
                detectedFormat = "Unknown Format",
                protocol = ProtocolType.HTTP_PROXY,
                name = "",
                host = "",
                port = 0,
                errors = listOf("Unrecognized format. Supported: .drcfg JSON, WireGuard .conf, vmess://, vless://, trojan://, ss://, hy2://"),
            )
        }
    }

    private fun parseJsonConfig(raw: String): ImportPreview = runCatching {
        val obj = JSONObject(raw)
        val format = obj.optString("format", "json")
        val protocolName = obj.optString("protocol", "HTTP_PROXY")
        val protocol = ProtocolType.entries.find {
            it.name.equals(protocolName, ignoreCase = true) || it.shortName.equals(protocolName, ignoreCase = true)
        } ?: ProtocolType.HTTP_PROXY

        val serverObj = obj.optJSONObject("server") ?: obj
        val httpObj = obj.optJSONObject("http")
        val host = serverObj.optString("host", serverObj.optString("address", "")).trim()
        val port = serverObj.optInt("port", protocol.defaultPort)
        val sni = serverObj.optString("sni", serverObj.optString("serverName", ""))
        val wsPath = serverObj.optString("wsPath", serverObj.optString("path", "/"))
        val user = serverObj.optString("username", "")
        val secret = serverObj.optString("secret", serverObj.optString("password", ""))
        val verifyCert = serverObj.optBoolean("verifyCertificate", true)

        val missing = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        if (host.isEmpty()) missing.add("server.host")
        if (port !in 1..65535) missing.add("server.port (1..65535)")
        if (!verifyCert) warnings.add("Config requested disabling TLS verification; Droid Tunnel enforces certificate validation by default.")
        if (serverObj.optBoolean("secretsStripped", false)) {
            warnings.add("Standard export: credentials were stripped; enter username/secret before connecting if required.")
        }
        protocol.requiresNativeCoreNote?.let { warnings.add(it) }

        val sanitizedJson = JSONObject(raw).apply {
            optJSONObject("server")?.remove("secret")
            optJSONObject("server")?.remove("password")
            remove("secret")
            remove("password")
        }.toString(2)

        ImportPreview(
            detectedFormat = if (format == "droid-tunnel-drcfg") "Droid Tunnel .drcfg" else "JSON Config",
            protocol = protocol,
            name = obj.optString("name", "$host:$port"),
            host = host,
            port = port,
            sni = sni,
            wsPath = wsPath,
            username = user,
            secretPresent = secret.isNotEmpty(),
            rawSecretTransient = secret,
            payloadText = httpObj?.optString("payload", "") ?: obj.optString("payload", ""),
            headersJson = httpObj?.optString("headersJson", "[]") ?: "[]",
            httpMethod = httpObj?.optString("method", "CONNECT") ?: "CONNECT",
            httpVersion = httpObj?.optString("version", "HTTP/1.1") ?: "HTTP/1.1",
            useTls = serverObj.optBoolean("useTls", true),
            missingFields = missing,
            warnings = warnings,
            rawSanitized = sanitizedJson,
        )
    }.getOrElse { err ->
        ImportPreview(
            detectedFormat = "JSON Config",
            protocol = ProtocolType.HTTP_PROXY,
            name = "",
            host = "",
            port = 0,
            errors = listOf("Malformed JSON: ${err.message}"),
        )
    }

    private fun parseVmessUri(uri: String): ImportPreview = runCatching {
        val b64 = uri.removePrefix("vmess://").trim()
        val decoded = String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8)
        val obj = JSONObject(decoded)
        val host = obj.optString("add", "").trim()
        val port = obj.optString("port", "443").toIntOrNull() ?: 443
        val sni = obj.optString("sni", obj.optString("host", ""))
        val path = obj.optString("path", "/")
        val id = obj.optString("id", "")
        val name = obj.optString("ps", host)
        val missing = mutableListOf<String>()
        if (host.isEmpty()) missing.add("add (host)")
        if (id.isEmpty()) missing.add("id (UUID)")
        val warnings = listOfNotNull(ProtocolType.VMESS.requiresNativeCoreNote)
        ImportPreview(
            detectedFormat = "Xray VMess URI",
            protocol = ProtocolType.VMESS,
            name = name.ifBlank { "$host:$port" },
            host = host,
            port = port,
            sni = sni,
            wsPath = path.ifBlank { "/" },
            secretPresent = id.isNotEmpty(),
            rawSecretTransient = id,
            useTls = obj.optString("tls", "").equals("tls", ignoreCase = true),
            missingFields = missing,
            warnings = warnings,
            rawSanitized = "vmess://[REDACTED_UUID]@$host:$port",
        )
    }.getOrElse { err ->
        ImportPreview(
            detectedFormat = "Xray VMess URI",
            protocol = ProtocolType.VMESS,
            name = "",
            host = "",
            port = 0,
            errors = listOf("Invalid vmess:// payload: ${err.message}"),
        )
    }

    private fun parseStandardUri(raw: String, protocol: ProtocolType, formatLabel: String): ImportPreview = runCatching {
        val normalized = if (raw.startsWith("hy2://", true)) "hysteria2://" + raw.substring(6) else raw
        val uri = URI(normalized)
        val host = uri.host ?: ""
        val port = if (uri.port > 0) uri.port else protocol.defaultPort
        val params = parseQueryParams(uri.rawQuery ?: "")
        val name = uri.fragment?.let { URLDecoder.decode(it, "UTF-8") }?.ifBlank { "$host:$port" } ?: "$host:$port"
        val secret = uri.userInfo ?: ""
        val missing = mutableListOf<String>()
        if (host.isEmpty()) missing.add("host")
        if (secret.isEmpty()) missing.add("credentials / UUID")
        val warnings = listOfNotNull(protocol.requiresNativeCoreNote)
        ImportPreview(
            detectedFormat = formatLabel,
            protocol = protocol,
            name = name,
            host = host,
            port = port,
            sni = params["sni"] ?: params["peer"] ?: "",
            wsPath = params["path"] ?: "/",
            secretPresent = secret.isNotEmpty(),
            rawSecretTransient = secret,
            useTls = params["security"] != "none",
            missingFields = missing,
            warnings = warnings,
            rawSanitized = "${uri.scheme}://[REDACTED]@$host:$port#${name}",
        )
    }.getOrElse { err ->
        ImportPreview(
            detectedFormat = formatLabel,
            protocol = protocol,
            name = "",
            host = "",
            port = 0,
            errors = listOf("Malformed URI: ${err.message}"),
        )
    }

    private fun parseShadowsocksUri(raw: String): ImportPreview = runCatching {
        val withoutScheme = raw.removePrefix("ss://").trim()
        val fragment = if (withoutScheme.contains("#")) URLDecoder.decode(withoutScheme.substringAfter("#"), "UTF-8") else ""
        val body = withoutScheme.substringBefore("#")
        val (userPart, hostPart) = if (body.contains("@")) {
            val encodedInfo = body.substringBefore("@")
            val decodedInfo = runCatching {
                String(Base64.decode(encodedInfo, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP), StandardCharsets.UTF_8)
            }.getOrDefault(encodedInfo)
            decodedInfo to body.substringAfter("@")
        } else {
            val fullDecoded = String(Base64.decode(body, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP), StandardCharsets.UTF_8)
            fullDecoded.substringBefore("@") to fullDecoded.substringAfter("@")
        }
        val host = hostPart.substringBefore(":").substringBefore("/").trim()
        val port = hostPart.substringAfter(":", "8388").substringBefore("/").toIntOrNull() ?: 8388
        val secret = userPart.substringAfter(":", "")
        val method = userPart.substringBefore(":")
        val missing = mutableListOf<String>()
        if (host.isEmpty()) missing.add("host")
        if (method.isEmpty() || secret.isEmpty()) missing.add("cipher:password")
        ImportPreview(
            detectedFormat = "Shadowsocks (ss://)",
            protocol = ProtocolType.SHADOWSOCKS,
            name = fragment.ifBlank { "$host:$port" },
            host = host,
            port = port,
            username = method,
            secretPresent = secret.isNotEmpty(),
            rawSecretTransient = secret,
            missingFields = missing,
            warnings = listOfNotNull(ProtocolType.SHADOWSOCKS.requiresNativeCoreNote),
            rawSanitized = "ss://$method:[REDACTED]@$host:$port",
        )
    }.getOrElse { err ->
        ImportPreview(
            detectedFormat = "Shadowsocks (ss://)",
            protocol = ProtocolType.SHADOWSOCKS,
            name = "",
            host = "",
            port = 0,
            errors = listOf("Invalid ss:// URI: ${err.message}"),
        )
    }

    private fun parseWireGuardConf(raw: String): ImportPreview {
        var endpoint = ""
        var hasPrivateKey = false
        var hasPublicKey = false
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("#") || !trimmed.contains("=")) return@forEach
            val k = trimmed.substringBefore("=").trim().lowercase()
            val v = trimmed.substringAfter("=").trim()
            when (k) {
                "endpoint" -> endpoint = v
                "privatekey" -> hasPrivateKey = v.isNotEmpty()
                "publickey" -> hasPublicKey = v.isNotEmpty()
            }
        }
        val host = endpoint.substringBeforeLast(":").trim('[', ']', ' ')
        val port = endpoint.substringAfterLast(":", "51820").toIntOrNull() ?: 51820
        val missing = mutableListOf<String>()
        if (host.isEmpty()) missing.add("Peer.Endpoint")
        if (!hasPrivateKey) missing.add("Interface.PrivateKey")
        if (!hasPublicKey) missing.add("Peer.PublicKey")
        val sanitized = raw.lines().joinToString("\n") { line ->
            if (line.trim().startsWith("PrivateKey", true) || line.trim().startsWith("PresharedKey", true)) {
                line.substringBefore("=") + "= [REDACTED]"
            } else line
        }
        return ImportPreview(
            detectedFormat = "WireGuard (.conf)",
            protocol = ProtocolType.WIREGUARD,
            name = "WG • ${host.ifEmpty { "Config" }}",
            host = host,
            port = port,
            secretPresent = hasPrivateKey,
            missingFields = missing,
            warnings = listOfNotNull(ProtocolType.WIREGUARD.requiresNativeCoreNote),
            rawSanitized = sanitized,
        )
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { part ->
            if (!part.contains("=")) return@mapNotNull null
            val k = part.substringBefore("=")
            val v = URLDecoder.decode(part.substringAfter("="), "UTF-8")
            k to v
        }.toMap()
    }
}
