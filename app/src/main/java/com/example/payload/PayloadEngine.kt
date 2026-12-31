package com.example.payload

import com.example.model.HttpHeaderEntry
import org.json.JSONArray
import org.json.JSONObject

data class PayloadValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>,
    val renderedPreview: String,
)

/**
 * HTTP Custom / HTTP Injector-style request payload engine for legitimate
 * HTTP CONNECT, WebSocket Upgrade, and authorized proxy request configurations.
 */
object PayloadEngine {
    val supportedVariables: List<Pair<String, String>> = listOf(
        "[host]" to "Target server hostname or IP",
        "[port]" to "Target server port",
        "[host_port]" to "Target host:port pair",
        "[protocol]" to "HTTP version (e.g. HTTP/1.1)",
        "[method]" to "HTTP request method",
        "[path]" to "Request target path",
        "[sni]" to "TLS SNI hostname",
        "[ua]" to "User-Agent header value",
        "[crlf]" to "CRLF line break (\\r\\n)",
        "[lf]" to "LF line break (\\n)",
        "[cr]" to "CR character (\\r)",
        "[split]" to "Request framing split marker",
    )

    val defaultUserAgent = "DroidTunnel/1.0 (Android)"

    val presetPayloads: List<Triple<String, String, String>> = listOf(
        Triple(
            "Standard HTTP CONNECT",
            "Proxy",
            "CONNECT [host_port] [protocol][crlf]Host: [host_port][crlf]Proxy-Connection: Keep-Alive[crlf]User-Agent: [ua][crlf][crlf]",
        ),
        Triple(
            "HTTP CONNECT + Keep-Alive",
            "Proxy",
            "CONNECT [host_port] HTTP/1.1[crlf]Host: [host][crlf]Connection: Keep-Alive[crlf]Keep-Alive: timeout=60, max=100[crlf]User-Agent: [ua][crlf][crlf]",
        ),
        Triple(
            "WebSocket Upgrade (Standard)",
            "WebSocket",
            "GET [path] [protocol][crlf]Host: [host][crlf]Upgrade: websocket[crlf]Connection: Upgrade[crlf]User-Agent: [ua][crlf][crlf]",
        ),
        Triple(
            "TLS SNI Reverse Proxy",
            "TLS",
            "CONNECT [host_port] HTTP/1.1[crlf]Host: [sni][crlf]Connection: Keep-Alive[crlf]User-Agent: [ua][crlf][crlf]",
        ),
    )

    fun buildFromStructured(
        method: String,
        target: String,
        httpVersion: String,
        headers: List<HttpHeaderEntry>,
    ): String {
        val sb = StringBuilder()
        val safeMethod = method.trim().uppercase().ifEmpty { "CONNECT" }
        val safeTarget = target.trim().ifEmpty { "[host_port]" }
        val safeVersion = httpVersion.trim().ifEmpty { "HTTP/1.1" }
        sb.append("$safeMethod $safeTarget $safeVersion[crlf]")
        headers.filter { it.enabled && it.name.isNotBlank() }.forEach { h ->
            val sanitizedName = h.name.replace(Regex("[\\r\\n:]"), "").trim()
            val sanitizedValue = h.value.replace(Regex("[\\r\\n]"), "").trim()
            sb.append("$sanitizedName: $sanitizedValue[crlf]")
        }
        sb.append("[crlf]")
        return sb.toString()
    }

    fun render(
        template: String,
        host: String,
        port: Int,
        method: String = "CONNECT",
        path: String = "/",
        httpVersion: String = "HTTP/1.1",
        sni: String = host,
        userAgent: String = defaultUserAgent,
    ): String {
        val effectiveHost = host.trim()
        val effectiveSni = sni.trim().ifEmpty { effectiveHost }
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        return template
            .replace("[host_port]", "$effectiveHost:$port")
            .replace("[host]", effectiveHost)
            .replace("[port]", port.toString())
            .replace("[method]", method.trim().uppercase())
            .replace("[path]", normalizedPath)
            .replace("[protocol]", httpVersion.trim().ifEmpty { "HTTP/1.1" })
            .replace("[sni]", effectiveSni)
            .replace("[ua]", userAgent.trim().ifEmpty { defaultUserAgent })
            .replace("[crlf]", "\r\n")
            .replace("[lf]", "\n")
            .replace("[cr]", "\r")
    }

    fun splitFrames(renderedPayload: String): List<String> {
        return if (renderedPayload.contains("[split]")) {
            renderedPayload.split("[split]").filter { it.isNotEmpty() }
        } else {
            listOf(renderedPayload)
        }
    }

    fun validate(
        template: String,
        sampleHost: String = "proxy.example.com",
        samplePort: Int = 443,
        sampleSni: String = sampleHost,
    ): PayloadValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (template.isBlank()) {
            errors.add("Payload template is empty.")
            return PayloadValidationResult(false, errors, warnings, "")
        }

        val rendered = render(
            template = template,
            host = sampleHost,
            port = samplePort,
            sni = sampleSni,
        )
        val preview = rendered.replace("[split]", "\n--- [SPLIT FRAME] ---\n")

        val firstLine = rendered.substringBefore("\r\n").substringBefore("\n").trim()
        val requestLinePattern = Regex("^(CONNECT|GET|POST|PUT|HEAD|OPTIONS|PATCH)\\s+\\S+\\s+HTTP/1\\.[01]$")
        if (!requestLinePattern.matches(firstLine)) {
            errors.add("Invalid HTTP request line: '$firstLine'. Expected e.g. 'CONNECT host:port HTTP/1.1'.")
        }

        if (!rendered.contains("\r\n\r\n") && !rendered.endsWith("\n\n")) {
            warnings.add("Missing terminating blank line ([crlf][crlf]); HTTP servers may wait for more headers.")
        }

        val hasHost = rendered.lines().any { it.startsWith("Host:", ignoreCase = true) }
        if (!hasHost) {
            warnings.add("No Host header found; recommended for HTTP/1.1 proxies and reverse proxies.")
        }

        val unknownVars = Regex("\\[([a-zA-Z0-9_]+)]").findAll(template)
            .map { "[${it.groupValues[1]}]" }
            .distinct()
            .filter { token -> supportedVariables.none { it.first == token } }
            .toList()
        if (unknownVars.isNotEmpty()) {
            warnings.add("Unrecognized placeholders: ${unknownVars.joinToString(", ")}")
        }

        if (template.contains("X-Forwarded-For", ignoreCase = true)) {
            warnings.add("Note: X-Forwarded-For is informational and ignored or overwritten by most proxies.")
        }

        return PayloadValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            renderedPreview = preview,
        )
    }

    fun headersToJson(headers: List<HttpHeaderEntry>): String {
        val arr = JSONArray()
        headers.forEach { h ->
            arr.put(JSONObject().apply {
                put("name", h.name)
                put("value", h.value)
                put("enabled", h.enabled)
            })
        }
        return arr.toString()
    }

    fun headersFromJson(json: String): List<HttpHeaderEntry> {
        if (json.isBlank()) return defaultHeaders()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                HttpHeaderEntry(
                    name = obj.optString("name", ""),
                    value = obj.optString("value", ""),
                    enabled = obj.optBoolean("enabled", true),
                )
            }
        }.getOrDefault(defaultHeaders())
    }

    fun defaultHeaders(): List<HttpHeaderEntry> = listOf(
        HttpHeaderEntry("Host", "[host_port]", true),
        HttpHeaderEntry("User-Agent", "[ua]", true),
        HttpHeaderEntry("Connection", "Keep-Alive", true),
        HttpHeaderEntry("Proxy-Connection", "Keep-Alive", true),
    )
}
