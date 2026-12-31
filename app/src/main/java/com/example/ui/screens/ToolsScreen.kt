package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.RequestHistoryEntity
import com.example.ui.ToolsUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeepest

private enum class ToolMode(val label: String) {
    HTTP("HTTP Builder"),
    TLS("TLS / SNI"),
    DNS("DNS & Leak"),
    NET("TCP / WS"),
    HISTORY("History"),
}

@Composable
fun ToolsScreen(
    state: ToolsUiState,
    history: List<RequestHistoryEntity>,
    onRunHttp: (method: String, url: String, headers: List<Pair<String, String>>, body: String) -> Unit,
    onRunHostCheck: (host: String) -> Unit,
    onRunTls: (host: String, port: Int, sni: String) -> Unit,
    onRunDns: (domain: String, recordType: String) -> Unit,
    onRunTcpPing: (host: String, port: Int) -> Unit,
    onRunWebSocket: (url: String, message: String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by remember { mutableStateOf(ToolMode.HTTP) }

    // HTTP Builder state
    var httpMethod by remember { mutableStateOf("GET") }
    var httpUrl by remember { mutableStateOf("https://httpbin.org/get") }
    var httpHeadersText by remember { mutableStateOf("User-Agent: DroidTunnel/1.0\nAccept: application/json") }
    var httpBody by remember { mutableStateOf("") }

    // TLS state
    var tlsHost by remember { mutableStateOf("cloudflare.com") }
    var tlsPort by remember { mutableStateOf("443") }
    var tlsSni by remember { mutableStateOf("") }

    // DNS state
    var dnsDomain by remember { mutableStateOf("example.com") }
    var dnsType by remember { mutableStateOf("A") }

    // TCP & WS state
    var pingHost by remember { mutableStateOf("1.1.1.1") }
    var pingPort by remember { mutableStateOf("443") }
    var wsUrl by remember { mutableStateOf("wss://echo.websocket.events") }
    var wsMessage by remember { mutableStateOf("droid-tunnel-ping") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(
                title = "HTTP Tools & Diagnostics",
                subtitle = "Live tests against authorized destinations",
                trailing = {
                    IconButton(onClick = onOpenLogs, modifier = Modifier.testTag("tools_open_logs_button")) {
                        Icon(Icons.Rounded.Terminal, contentDescription = "Open full logs", tint = CyanGlow)
                    }
                },
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ToolMode.entries) { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.label) },
                        modifier = Modifier.testTag("tool_tab_${m.name.lowercase()}"),
                    )
                }
            }
        }

        if (state.isRunning) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = CyanGlow)
                        Spacer(Modifier.width(12.dp))
                        Text(state.statusMessage ?: "Running diagnostic…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        when (mode) {
            ToolMode.HTTP -> {
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Http, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("HTTP Request & Host Checker", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("GET", "HEAD", "POST", "PUT", "OPTIONS")) { m ->
                                FilterChip(
                                    selected = httpMethod == m,
                                    onClick = { httpMethod = m },
                                    label = { Text(m) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = httpUrl,
                            onValueChange = { httpUrl = it },
                            label = { Text("URL / Host") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("http_url_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = httpHeadersText,
                            onValueChange = { httpHeadersText = it },
                            label = { Text("Headers (Name: Value per line)") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp),
                            textStyle = MonoTextStyle.copy(fontSize = 11.sp),
                        )
                        if (httpMethod in listOf("POST", "PUT")) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = httpBody,
                                onValueChange = { httpBody = it },
                                label = { Text("Request Body (JSON)") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(80.dp),
                                textStyle = MonoTextStyle.copy(fontSize = 11.sp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val parsedHeaders = httpHeadersText.lines().mapNotNull { line ->
                                        if (!line.contains(":")) null
                                        else line.substringBefore(":").trim() to line.substringAfter(":").trim()
                                    }
                                    onRunHttp(httpMethod, httpUrl, parsedHeaders, httpBody)
                                },
                                enabled = !state.isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("send_http_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                            ) {
                                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send")
                            }
                            OutlinedButton(
                                onClick = { onRunHostCheck(httpUrl) },
                                enabled = !state.isRunning,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Host Check")
                            }
                        }
                    }
                }

                state.httpResponse?.let { resp ->
                    item {
                        GlassCard(
                            borderColor = when {
                                resp.error != null -> CoralError.copy(0.55f)
                                resp.statusCode in 200..299 -> EmeraldActive.copy(0.5f)
                                else -> AmberWarn.copy(0.5f)
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (resp.error != null) "Request Failed" else "HTTP ${resp.statusCode} ${resp.statusMessage}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (resp.error != null) CoralError else if (resp.statusCode in 200..299) EmeraldActive else AmberWarn,
                                )
                                Text("${resp.durationMs} ms", style = MonoTextStyle, color = CyanGlow)
                            }
                            if (resp.error != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(resp.error, style = MaterialTheme.typography.bodySmall, color = CoralError)
                            } else {
                                KeyValueRow("Protocol", resp.protocol)
                                KeyValueRow("Size", "${resp.bodySizeBytes} bytes")
                                if (resp.redirects.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Redirects (${resp.redirects.size})", style = MaterialTheme.typography.labelLarge, color = AmberWarn)
                                    resp.redirects.forEach { r ->
                                        Text(r, style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (resp.headers.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text("Response Headers", style = MaterialTheme.typography.labelLarge, color = CyanGlow)
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = NavyDeepest,
                                        border = BorderStroke(1.dp, NavyBorder),
                                    ) {
                                        Text(
                                            text = resp.headers.take(16).joinToString("\n") { "${it.first}: ${it.second}" },
                                            style = MonoTextStyle.copy(fontSize = 10.sp),
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                                if (resp.bodyPreview.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text("Body Preview", style = MaterialTheme.typography.labelLarge, color = CyanGlow)
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = NavyDeepest,
                                        border = BorderStroke(1.dp, NavyBorder),
                                    ) {
                                        Text(
                                            text = resp.bodyPreview,
                                            style = MonoTextStyle.copy(fontSize = 10.sp),
                                            maxLines = 24,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ToolMode.TLS -> {
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = EmeraldActive, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("TLS / SSL & SNI Inspector", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = tlsHost,
                                onValueChange = { tlsHost = it },
                                label = { Text("Hostname / IP") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.6f)
                                    .testTag("tls_host_input"),
                            )
                            OutlinedTextField(
                                value = tlsPort,
                                onValueChange = { tlsPort = it.filter { c -> c.isDigit() } },
                                label = { Text("Port") },
                                singleLine = true,
                                modifier = Modifier.weight(0.7f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = tlsSni,
                            onValueChange = { tlsSni = it },
                            label = { Text("SNI Hostname (optional, defaults to host)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onRunTls(tlsHost, tlsPort.toIntOrNull() ?: 443, tlsSni) },
                            enabled = !state.isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("inspect_tls_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                        ) { Text("Inspect Certificate & Handshake") }
                    }
                }
                state.tlsResult?.let { tls ->
                    item {
                        GlassCard(
                            borderColor = if (tls.trusted) EmeraldActive.copy(0.5f) else CoralError.copy(0.55f),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (tls.trusted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (tls.trusted) EmeraldActive else CoralError,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (tls.trusted) "Certificate Trusted (${tls.handshakeMs} ms)" else "TLS Verification Failed",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            if (tls.error != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(tls.error, style = MaterialTheme.typography.bodySmall, color = CoralError)
                            } else {
                                Spacer(Modifier.height(6.dp))
                                KeyValueRow("SNI Sent", tls.sniUsed)
                                KeyValueRow("TLS Version", tls.tlsVersion, EmeraldActive)
                                KeyValueRow("Cipher Suite", tls.cipherSuite)
                                KeyValueRow("Chain Length", "${tls.chainLength} cert(s)")
                                KeyValueRow("Valid From", tls.validFrom)
                                KeyValueRow("Valid Until", tls.validUntil)
                                Spacer(Modifier.height(6.dp))
                                Text("Subject", style = MaterialTheme.typography.labelMedium, color = CyanGlow)
                                Text(tls.subject, style = MonoTextStyle.copy(fontSize = 10.sp))
                                Spacer(Modifier.height(4.dp))
                                Text("Issuer", style = MaterialTheme.typography.labelMedium, color = CyanGlow)
                                Text(tls.issuer, style = MonoTextStyle.copy(fontSize = 10.sp))
                                Spacer(Modifier.height(4.dp))
                                Text("SHA-256 Fingerprint", style = MaterialTheme.typography.labelMedium, color = CyanGlow)
                                Text(tls.sha256Fingerprint, style = MonoTextStyle.copy(fontSize = 10.sp))
                                if (tls.sanEntries.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("SANs", style = MaterialTheme.typography.labelMedium, color = CyanGlow)
                                    Text(tls.sanEntries.joinToString(", "), style = MonoTextStyle.copy(fontSize = 10.sp))
                                }
                            }
                        }
                    }
                }
            }

            ToolMode.DNS -> {
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Dns, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("DoH Lookup & DNS Leak Check", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = dnsDomain,
                            onValueChange = { dnsDomain = it },
                            label = { Text("Domain") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dns_domain_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("A", "AAAA", "CNAME", "TXT", "MX", "NS")) { rt ->
                                FilterChip(
                                    selected = dnsType == rt,
                                    onClick = { dnsType = rt },
                                    label = { Text(rt) },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onRunDns(dnsDomain, dnsType) },
                            enabled = !state.isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_dns_lookup_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                        ) { Text("Query DNS-over-HTTPS") }
                    }
                }
                state.dnsResult?.let { dns ->
                    item {
                        GlassCard {
                            KeyValueRow("Domain", "${dns.domain} (${dns.recordType})")
                            KeyValueRow("Duration", "${dns.durationMs} ms", CyanGlow)
                            KeyValueRow("Resolver", dns.resolver.removePrefix("https://").substringBefore("/"))
                            if (dns.error != null) {
                                Text(dns.error, color = CoralError, style = MaterialTheme.typography.bodySmall)
                            } else {
                                Spacer(Modifier.height(6.dp))
                                Text("DoH Answers", style = MaterialTheme.typography.labelLarge, color = EmeraldActive)
                                dns.answers.forEach { a -> Text("• $a", style = MonoTextStyle.copy(fontSize = 11.sp)) }
                                if (dns.systemAddresses.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("System Resolver", style = MaterialTheme.typography.labelLarge, color = CyanGlow)
                                    Text(dns.systemAddresses.joinToString(", "), style = MonoTextStyle.copy(fontSize = 11.sp))
                                }
                                dns.potentialLeakWarning?.let { warn ->
                                    Spacer(Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(warn, style = MaterialTheme.typography.bodySmall, color = AmberWarn)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ToolMode.NET -> {
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("TCP Port Reachability Test", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pingHost,
                                onValueChange = { pingHost = it },
                                label = { Text("Host / IP") },
                                singleLine = true,
                                modifier = Modifier.weight(1.5f),
                            )
                            OutlinedTextField(
                                value = pingPort,
                                onValueChange = { pingPort = it.filter { c -> c.isDigit() } },
                                label = { Text("Port") },
                                singleLine = true,
                                modifier = Modifier.weight(0.7f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onRunTcpPing(pingHost, pingPort.toIntOrNull() ?: 443) },
                            enabled = !state.isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_tcp_ping_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                        ) { Text("Run TCP Connect") }
                    }
                }
                item {
                    GlassCard {
                        Text("WebSocket Handshake Tester", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = wsUrl,
                            onValueChange = { wsUrl = it },
                            label = { Text("ws:// or wss:// URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = wsMessage,
                            onValueChange = { wsMessage = it },
                            label = { Text("Test Frame Payload") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onRunWebSocket(wsUrl, wsMessage) },
                            enabled = !state.isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_ws_test_button"),
                        ) { Text("Test WebSocket Upgrade") }
                    }
                }
                state.diagnosticCheck?.let { chk ->
                    item {
                        GlassCard(
                            borderColor = if (chk.success) EmeraldActive.copy(0.5f) else CoralError.copy(0.5f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${chk.title}: ${if (chk.success) "OK" else "FAILED"}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (chk.success) EmeraldActive else CoralError,
                                )
                                Text("${chk.latencyMs} ms", style = MonoTextStyle, color = CyanGlow)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(chk.target, style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(chk.details, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            ToolMode.HISTORY -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Request History (${history.size})", style = MaterialTheme.typography.titleMedium)
                        if (history.isNotEmpty()) {
                            OutlinedButton(onClick = onClearHistory) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }
                }
                if (history.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                "No HTTP requests recorded yet. Send a request from the HTTP Builder tab.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(history, key = { it.id }) { h ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${h.method} • HTTP ${h.statusCode}",
                                    style = MonoTextStyle.copy(fontWeight = FontWeight.Bold),
                                    color = if (h.statusCode in 200..299) EmeraldActive else AmberWarn,
                                )
                                Text("${h.durationMs} ms", style = MonoTextStyle, color = CyanGlow)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(h.url, style = MonoTextStyle.copy(fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (h.headersSummary.isNotBlank()) {
                                Text(h.headersSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
