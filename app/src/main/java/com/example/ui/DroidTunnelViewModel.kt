package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.DroidTunnelApp
import com.example.config.ConfigCodec
import com.example.config.ImportPreview
import com.example.data.local.ConfigEntity
import com.example.data.local.PayloadTemplateEntity
import com.example.data.local.RequestHistoryEntity
import com.example.data.local.ServerEntity
import com.example.data.local.SplitTunnelAppEntity
import com.example.data.local.SubscriptionEntity
import com.example.diagnostics.NetworkDiagnostics
import com.example.logging.LogEntry
import com.example.logging.TunnelLogBus
import com.example.model.AppSettings
import com.example.model.ConnectionState
import com.example.model.DiagnosticsCheckResult
import com.example.model.DnsLookupResult
import com.example.model.DnsPreset
import com.example.model.HttpHeaderEntry
import com.example.model.HttpResponseResult
import com.example.model.InstalledAppInfo
import com.example.model.NetworkSnapshot
import com.example.model.ProtocolType
import com.example.model.TlsInspectionResult
import com.example.model.TunnelStats
import com.example.payload.PayloadEngine
import com.example.payload.PayloadValidationResult
import com.example.vpn.DroidTunnelVpnService
import com.example.vpn.VpnStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class AppDestination(val label: String) {
    HOME("Home"),
    CONFIGS("Configs"),
    SERVERS("Servers"),
    PAYLOAD("Payload"),
    TOOLS("Tools"),
    SETTINGS("Settings"),
}

data class PayloadEditorState(
    val name: String = "Custom CONNECT",
    val category: String = "Proxy",
    val easyMode: Boolean = true,
    val method: String = "CONNECT",
    val target: String = "[host_port]",
    val httpVersion: String = "HTTP/1.1",
    val headers: List<HttpHeaderEntry> = PayloadEngine.defaultHeaders(),
    val rawPayload: String = PayloadEngine.presetPayloads.first().third,
    val previewHost: String = "proxy.example.com",
    val previewPort: String = "443",
    val previewSni: String = "proxy.example.com",
    val validation: PayloadValidationResult = PayloadEngine.validate(PayloadEngine.presetPayloads.first().third),
)

data class ToolsUiState(
    val isRunning: Boolean = false,
    val httpResponse: HttpResponseResult? = null,
    val tlsResult: TlsInspectionResult? = null,
    val dnsResult: DnsLookupResult? = null,
    val diagnosticCheck: DiagnosticsCheckResult? = null,
    val statusMessage: String? = null,
)

class DroidTunnelViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DroidTunnelApp
    private val repo = app.repository

    val servers: StateFlow<List<ServerEntity>> = repo.servers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val configs: StateFlow<List<ConfigEntity>> = repo.configs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val payloadTemplates: StateFlow<List<PayloadTemplateEntity>> = repo.payloadTemplates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val subscriptions: StateFlow<List<SubscriptionEntity>> = repo.subscriptions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val requestHistory: StateFlow<List<RequestHistoryEntity>> = repo.requestHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val splitTunnelApps: StateFlow<List<SplitTunnelAppEntity>> = repo.splitTunnelApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings: StateFlow<AppSettings> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val selectedServerId: StateFlow<Long?> = repo.selectedServerId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val activeConfigId: StateFlow<Long?> = repo.activeConfigId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedServer: StateFlow<ServerEntity?> = combine(servers, selectedServerId) { list, id ->
        list.find { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeConfig: StateFlow<ConfigEntity?> = combine(configs, activeConfigId) { list, id ->
        list.find { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Real VPN service telemetry
    val connectionState: StateFlow<ConnectionState> = VpnStateHolder.connectionState
    val tunnelStats: StateFlow<TunnelStats> = VpnStateHolder.stats
    val statusDetail: StateFlow<String> = VpnStateHolder.statusDetail
    val lastVpnError: StateFlow<String?> = VpnStateHolder.lastError
    val logs: StateFlow<List<LogEntry>> = TunnelLogBus.logs

    private val _networkSnapshot = MutableStateFlow(NetworkDiagnostics.getLocalNetworkSnapshot(application))
    val networkSnapshot: StateFlow<NetworkSnapshot> = _networkSnapshot.asStateFlow()

    private val _payloadEditor = MutableStateFlow(PayloadEditorState())
    val payloadEditor: StateFlow<PayloadEditorState> = _payloadEditor.asStateFlow()

    private val _toolsState = MutableStateFlow(ToolsUiState())
    val toolsState: StateFlow<ToolsUiState> = _toolsState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _testingServerIds = MutableStateFlow<Set<Long>>(emptySet())
    val testingServerIds: StateFlow<Set<Long>> = _testingServerIds.asStateFlow()

    private val _syncingSubIds = MutableStateFlow<Set<Long>>(emptySet())
    val syncingSubIds: StateFlow<Set<Long>> = _syncingSubIds.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _importPreview.asStateFlow()

    private val _exportedPreview = MutableStateFlow<Pair<String, String>?>(null)
    val exportedPreview: StateFlow<Pair<String, String>?> = _exportedPreview.asStateFlow()

    init {
        viewModelScope.launch {
            repo.ensurePresetPayloads()
            refreshNetworkSnapshot(fetchPublic = true)
        }
        viewModelScope.launch {
            settings.collect { s -> TunnelLogBus.minLevel = s.logLevel }
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun postToast(msg: String) {
        _toastMessage.value = msg
    }

    fun refreshNetworkSnapshot(fetchPublic: Boolean = true) {
        val local = NetworkDiagnostics.getLocalNetworkSnapshot(app)
        _networkSnapshot.value = local.copy(
            publicIp = _networkSnapshot.value.publicIp,
            publicIpVersion = _networkSnapshot.value.publicIpVersion,
        )
        if (fetchPublic) {
            viewModelScope.launch {
                val (ip, ver) = NetworkDiagnostics.fetchPublicIp(preferIpv6 = settings.value.ipv6Enabled)
                _networkSnapshot.value = NetworkDiagnostics.getLocalNetworkSnapshot(app).copy(
                    publicIp = ip,
                    publicIpVersion = ver,
                )
            }
        }
    }

    // --- VPN control ---
    fun startVpnConnection(context: Context, server: ServerEntity) {
        VpnStateHolder.clearError()
        DroidTunnelVpnService.startConnect(context, server.id)
    }

    fun stopVpnConnection(context: Context) {
        DroidTunnelVpnService.stopDisconnect(context)
    }

    // --- Servers ---
    fun selectServer(id: Long) {
        viewModelScope.launch { repo.selectServer(id) }
    }

    fun saveServer(server: ServerEntity, rawSecret: String?) {
        viewModelScope.launch {
            runCatching {
                val id = repo.saveServer(server, rawSecret)
                if (selectedServerId.value == null) repo.selectServer(id)
                _toastMessage.value = "Server saved securely"
            }.onFailure { err ->
                _toastMessage.value = "Save failed: ${err.message}"
            }
        }
    }

    fun deleteServer(server: ServerEntity) {
        viewModelScope.launch {
            repo.deleteServer(server)
            _toastMessage.value = "Server removed"
        }
    }

    fun toggleFavorite(server: ServerEntity) {
        viewModelScope.launch { repo.toggleFavoriteServer(server) }
    }

    fun testServer(server: ServerEntity) {
        viewModelScope.launch {
            _testingServerIds.value = _testingServerIds.value + server.id
            val latency = repo.testServerLatency(server)
            _testingServerIds.value = _testingServerIds.value - server.id
            _toastMessage.value = if (latency >= 0) "${server.name}: ${latency}ms" else "${server.name}: unreachable"
        }
    }

    fun testAllServers() {
        val current = servers.value
        if (current.isEmpty()) return
        current.forEach { testServer(it) }
    }

    fun autoSelectBestServer() {
        val best = servers.value.filter { it.lastLatencyMs >= 0 }.minByOrNull { it.lastLatencyMs }
        if (best != null) {
            selectServer(best.id)
            _toastMessage.value = "Selected ${best.name} (${best.lastLatencyMs}ms)"
        } else {
            _toastMessage.value = "Test servers first to select the lowest latency node"
        }
    }

    // --- Configs (.drcfg) ---
    fun selectConfig(id: Long) {
        viewModelScope.launch { repo.selectConfig(id) }
    }

    fun saveConfig(config: ConfigEntity) {
        viewModelScope.launch {
            val id = repo.saveConfig(config)
            if (activeConfigId.value == null) repo.selectConfig(id)
            _toastMessage.value = "Config saved"
        }
    }

    fun duplicateConfig(config: ConfigEntity) {
        viewModelScope.launch {
            repo.saveConfig(
                config.copy(
                    id = 0,
                    name = "${config.name} (Copy)",
                    updatedAt = System.currentTimeMillis(),
                )
            )
            _toastMessage.value = "Config duplicated"
        }
    }

    fun deleteConfig(config: ConfigEntity) {
        viewModelScope.launch {
            repo.deleteConfig(config)
            _toastMessage.value = "Config deleted"
        }
    }

    private var pendingEncryptedRaw: String? = null

    fun previewImport(raw: String, passphrase: String? = null) {
        val preview = ConfigCodec.parseAndPreview(raw, passphrase)
        if (preview.isEncrypted && !preview.isValid) {
            pendingEncryptedRaw = raw
        } else {
            pendingEncryptedRaw = null
        }
        _importPreview.value = preview
    }

    fun unlockEncryptedImport(passphrase: String) {
        val raw = pendingEncryptedRaw ?: return
        val preview = ConfigCodec.parseAndPreview(raw, passphrase)
        if (preview.isValid) {
            pendingEncryptedRaw = null
        }
        _importPreview.value = preview
    }

    fun dismissImportPreview() {
        pendingEncryptedRaw = null
        _importPreview.value = null
    }

    fun confirmImport(preview: ImportPreview) {
        viewModelScope.launch {
            runCatching {
                val (serverId, configId) = repo.importPreview(preview)
                repo.selectServer(serverId)
                repo.selectConfig(configId)
                pendingEncryptedRaw = null
                _importPreview.value = null
                _toastMessage.value = "Imported ${preview.name} (${preview.protocol.shortName})"
            }.onFailure { err ->
                _toastMessage.value = "Import failed: ${err.message}"
            }
        }
    }

    fun exportConfigToFile(config: ConfigEntity, passphrase: String? = null) {
        viewModelScope.launch {
            runCatching {
                val isEncrypted = !passphrase.isNullOrBlank()
                val content = repo.exportConfig(config, passphrase)
                val suffix = if (isEncrypted) "_encrypted" else ""
                val safeName = config.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "config" }
                val fileName = "${safeName}${suffix}.${ConfigCodec.FILE_EXTENSION}"
                if (isEncrypted && !config.isEncryptedExport) {
                    repo.saveConfig(config.copy(isEncryptedExport = true))
                }
                _exportedPreview.value = fileName to content
            }.onFailure { err ->
                _toastMessage.value = "Export failed: ${err.message}"
            }
        }
    }

    fun shareExportedFile(context: Context, fileName: String, content: String) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, fileName)
            file.writeText(content)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share .drcfg"))
        }.onFailure { err ->
            _toastMessage.value = "Share failed: ${err.message}"
        }
    }

    fun dismissExportPreview() {
        _exportedPreview.value = null
    }

    // --- Subscriptions ---
    fun addSubscription(name: String, url: String, autoRefresh: Boolean) {
        viewModelScope.launch {
            if (!url.trim().startsWith("https://", true)) {
                _toastMessage.value = "Subscription URL must start with https://"
                return@launch
            }
            repo.addSubscription(name, url, autoRefresh)
            _toastMessage.value = "Subscription added"
        }
    }

    fun syncSubscription(sub: SubscriptionEntity) {
        viewModelScope.launch {
            _syncingSubIds.value = _syncingSubIds.value + sub.id
            val res = repo.syncSubscription(sub)
            _syncingSubIds.value = _syncingSubIds.value - sub.id
            _toastMessage.value = res.error ?: "Synced: ${res.statusSummary}"
        }
    }

    fun deleteSubscription(sub: SubscriptionEntity) {
        viewModelScope.launch {
            repo.deleteSubscription(sub)
            _toastMessage.value = "Subscription removed"
        }
    }

    // --- Payload Editor ---
    fun updatePayloadEditor(transform: (PayloadEditorState) -> PayloadEditorState) {
        val updated = transform(_payloadEditor.value)
        val builtRaw = if (updated.easyMode) {
            PayloadEngine.buildFromStructured(
                method = updated.method,
                target = updated.target,
                httpVersion = updated.httpVersion,
                headers = updated.headers,
            )
        } else {
            updated.rawPayload
        }
        val portNum = updated.previewPort.toIntOrNull() ?: 443
        val validation = PayloadEngine.validate(
            template = builtRaw,
            sampleHost = updated.previewHost.ifBlank { "proxy.example.com" },
            samplePort = portNum,
            sampleSni = updated.previewSni.ifBlank { updated.previewHost },
        )
        _payloadEditor.value = updated.copy(rawPayload = builtRaw, validation = validation)
    }

    fun applyPayloadTemplate(template: PayloadTemplateEntity) {
        val headers = PayloadEngine.headersFromJson(template.headersJson)
        _payloadEditor.value = _payloadEditor.value.copy(
            name = template.name,
            category = template.category,
            easyMode = false,
            method = template.method,
            target = template.target,
            httpVersion = template.httpVersion,
            headers = headers,
            rawPayload = template.rawPayload,
            validation = PayloadEngine.validate(template.rawPayload),
        )
        _toastMessage.value = "Loaded '${template.name}'"
    }

    fun saveCurrentPayloadTemplate() {
        val st = _payloadEditor.value
        viewModelScope.launch {
            repo.savePayloadTemplate(
                PayloadTemplateEntity(
                    name = st.name.trim().ifBlank { "Custom Payload" },
                    category = st.category.trim().ifBlank { "Custom" },
                    method = st.method,
                    target = st.target,
                    httpVersion = st.httpVersion,
                    headersJson = PayloadEngine.headersToJson(st.headers),
                    rawPayload = st.rawPayload,
                    isPreset = false,
                )
            )
            _toastMessage.value = "Payload saved to library"
        }
    }

    fun applyPayloadToSelectedServer() {
        val srv = selectedServer.value
        if (srv == null) {
            _toastMessage.value = "Select a server first"
            return
        }
        viewModelScope.launch {
            val st = _payloadEditor.value
            repo.saveServer(
                srv.copy(
                    payloadRaw = st.rawPayload,
                    customHeadersJson = PayloadEngine.headersToJson(st.headers),
                ),
                rawSecret = null,
            )
            _toastMessage.value = "Applied payload to ${srv.name}"
        }
    }

    fun deletePayloadTemplate(template: PayloadTemplateEntity) {
        viewModelScope.launch {
            repo.deletePayloadTemplate(template)
            _toastMessage.value = "Template removed"
        }
    }

    // --- HTTP Tools & Network Diagnostics ---
    fun runHttpRequest(method: String, url: String, headers: List<Pair<String, String>>, body: String) {
        viewModelScope.launch {
            _toolsState.value = _toolsState.value.copy(isRunning = true, statusMessage = "Sending $method request…")
            val result = NetworkDiagnostics.executeHttpRequest(method, url, headers, body)
            if (result.error == null) {
                repo.logHttpHistory(
                    method = result.method,
                    url = result.url,
                    statusCode = result.statusCode,
                    durationMs = result.durationMs,
                    headersSummary = result.headers.take(3).joinToString("; ") { "${it.first}: ${it.second}" },
                )
            }
            _toolsState.value = _toolsState.value.copy(
                isRunning = false,
                httpResponse = result,
                statusMessage = result.error ?: "HTTP ${result.statusCode} in ${result.durationMs}ms",
            )
        }
    }

    fun runTlsInspection(host: String, port: Int, sni: String) {
        viewModelScope.launch {
            _toolsState.value = _toolsState.value.copy(isRunning = true, statusMessage = "Inspecting TLS handshake…")
            val result = NetworkDiagnostics.inspectTlsCertificate(host, port, sni)
            _toolsState.value = _toolsState.value.copy(
                isRunning = false,
                tlsResult = result,
                statusMessage = result.error ?: "${result.tlsVersion} verified in ${result.handshakeMs}ms",
            )
        }
    }

    fun runDnsLookup(domain: String, recordType: String) {
        viewModelScope.launch {
            _toolsState.value = _toolsState.value.copy(isRunning = true, statusMessage = "Querying DoH resolver…")
            val doh = when (settings.value.dnsPreset) {
                DnsPreset.CUSTOM -> settings.value.customDohUrl.ifBlank { DnsPreset.CLOUDFLARE.dohUrl }
                DnsPreset.AUTO -> DnsPreset.CLOUDFLARE.dohUrl
                else -> settings.value.dnsPreset.dohUrl
            }
            val result = NetworkDiagnostics.lookupDns(domain, recordType, doh)
            _toolsState.value = _toolsState.value.copy(
                isRunning = false,
                dnsResult = result,
                statusMessage = result.error ?: "${result.answers.size} record(s) in ${result.durationMs}ms",
            )
        }
    }

    fun runTcpPing(host: String, port: Int) {
        viewModelScope.launch {
            _toolsState.value = _toolsState.value.copy(isRunning = true, statusMessage = "Testing TCP port…")
            val result = NetworkDiagnostics.testTcpPing(host, port)
            _toolsState.value = _toolsState.value.copy(
                isRunning = false,
                diagnosticCheck = result,
                statusMessage = result.details,
            )
        }
    }

    fun runWebSocketTest(url: String, message: String) {
        viewModelScope.launch {
            _toolsState.value = _toolsState.value.copy(isRunning = true, statusMessage = "Opening WebSocket…")
            val result = NetworkDiagnostics.testWebSocket(url, message)
            _toolsState.value = _toolsState.value.copy(
                isRunning = false,
                diagnosticCheck = result,
                statusMessage = result.details,
            )
        }
    }

    fun runHostCheck(host: String) {
        viewModelScope.launch {
            _toolsState.value = _toolsState.value.copy(isRunning = true, statusMessage = "Checking host $host…")
            val cleanUrl = if (host.startsWith("http")) host else "https://$host"
            val result = NetworkDiagnostics.executeHttpRequest("HEAD", cleanUrl, emptyList())
            _toolsState.value = _toolsState.value.copy(
                isRunning = false,
                httpResponse = result,
                statusMessage = result.error ?: "Host reachable • HTTP ${result.statusCode} (${result.durationMs}ms)",
            )
        }
    }

    fun clearHttpHistory() {
        viewModelScope.launch { repo.clearHttpHistory() }
    }

    fun clearLogs() = TunnelLogBus.clear()

    // --- Split Tunneling & Settings ---
    fun loadInstalledAppsForSplitTunnel() {
        viewModelScope.launch {
            _installedApps.value = repo.loadLaunchableApps()
        }
    }

    fun saveSplitTunnelApps(apps: List<InstalledAppInfo>) {
        viewModelScope.launch {
            repo.saveSplitTunnelSelection(apps)
            _installedApps.value = apps
            _toastMessage.value = "Saved ${apps.count { it.isSelected }} app rule(s)"
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repo.updateSettings(transform) }
    }

    fun createQuickConfigFromEditor() {
        val st = _payloadEditor.value
        val srv = selectedServer.value
        viewModelScope.launch {
            val id = repo.saveConfig(
                ConfigEntity(
                    name = st.name.ifBlank { "HTTP Custom Profile" },
                    description = "Created from Payload Studio",
                    protocol = srv?.protocol ?: ProtocolType.HTTP_PROXY.name,
                    serverHost = srv?.host ?: st.previewHost,
                    serverPort = srv?.port ?: (st.previewPort.toIntOrNull() ?: 443),
                    sniHost = srv?.sniHost ?: st.previewSni,
                    payloadText = st.rawPayload,
                    httpMethod = st.method,
                    httpVersion = st.httpVersion,
                    headersJson = PayloadEngine.headersToJson(st.headers),
                    isValid = st.validation.isValid,
                    validationNotes = st.validation.warnings.joinToString(" • "),
                    linkedServerId = srv?.id,
                )
            )
            repo.selectConfig(id)
            _toastMessage.value = "Saved configuration profile"
        }
    }
}
