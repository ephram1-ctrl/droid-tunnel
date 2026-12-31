package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.example.config.ConfigCodec
import com.example.config.ImportPreview
import com.example.data.local.ConfigEntity
import com.example.data.local.DroidTunnelDatabase
import com.example.data.local.PayloadTemplateEntity
import com.example.data.local.RequestHistoryEntity
import com.example.data.local.ServerEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.SplitTunnelAppEntity
import com.example.data.local.SubscriptionEntity
import com.example.diagnostics.NetworkDiagnostics
import com.example.diagnostics.SubscriptionFetcher
import com.example.diagnostics.SubscriptionSyncResult
import com.example.model.AppSettings
import com.example.model.InstalledAppInfo
import com.example.payload.PayloadEngine
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.net.URI

class DroidTunnelRepository(
    private val context: Context,
    private val db: DroidTunnelDatabase,
    private val settingsStore: SettingsDataStore,
) {
    val servers: Flow<List<ServerEntity>> = db.serverDao().observeAll()
    val configs: Flow<List<ConfigEntity>> = db.configDao().observeAll()
    val payloadTemplates: Flow<List<PayloadTemplateEntity>> = db.payloadTemplateDao().observeAll()
    val subscriptions: Flow<List<SubscriptionEntity>> = db.subscriptionDao().observeAll()
    val requestHistory: Flow<List<RequestHistoryEntity>> = db.requestHistoryDao().observeRecent()
    val splitTunnelApps: Flow<List<SplitTunnelAppEntity>> = db.splitTunnelAppDao().observeAll()
    val settings: Flow<AppSettings> = settingsStore.settingsFlow
    val selectedServerId: Flow<Long?> = settingsStore.selectedServerIdFlow
    val activeConfigId: Flow<Long?> = settingsStore.activeConfigIdFlow

    suspend fun ensurePresetPayloads() {
        if (db.payloadTemplateDao().countPresets() == 0) {
            PayloadEngine.presetPayloads.forEach { (name, cat, raw) ->
                db.payloadTemplateDao().insert(
                    PayloadTemplateEntity(
                        name = name,
                        category = cat,
                        method = if (raw.startsWith("GET")) "GET" else "CONNECT",
                        target = if (raw.startsWith("GET")) "[path]" else "[host_port]",
                        rawPayload = raw,
                        isPreset = true,
                    )
                )
            }
        }
    }

    suspend fun saveServer(server: ServerEntity, rawSecret: String?): Long {
        val encrypted = if (rawSecret != null) {
            if (rawSecret.isEmpty()) "" else KeystoreCryptoManager.encrypt(rawSecret)
        } else {
            server.encryptedSecret
        }
        val toSave = server.copy(encryptedSecret = encrypted)
        return if (toSave.id == 0L) db.serverDao().insert(toSave) else {
            db.serverDao().update(toSave)
            toSave.id
        }
    }

    suspend fun deleteServer(server: ServerEntity) {
        db.serverDao().delete(server)
    }

    suspend fun toggleFavoriteServer(server: ServerEntity) {
        db.serverDao().update(server.copy(isFavorite = !server.isFavorite))
    }

    suspend fun testServerLatency(server: ServerEntity): Long {
        val res = NetworkDiagnostics.testTcpPing(server.host, server.port)
        val latency = if (res.success) res.latencyMs else -1L
        db.serverDao().updateLatency(server.id, latency)
        return latency
    }

    suspend fun selectServer(id: Long?) = settingsStore.setSelectedServerId(id)
    suspend fun selectConfig(id: Long?) = settingsStore.setActiveConfigId(id)

    suspend fun saveConfig(config: ConfigEntity): Long {
        return if (config.id == 0L) db.configDao().insert(config) else {
            val updated = config.copy(updatedAt = System.currentTimeMillis())
            db.configDao().update(updated)
            updated.id
        }
    }

    suspend fun deleteConfig(config: ConfigEntity) = db.configDao().delete(config)

    suspend fun savePayloadTemplate(template: PayloadTemplateEntity): Long {
        return if (template.id == 0L) db.payloadTemplateDao().insert(template) else {
            db.payloadTemplateDao().update(template.copy(updatedAt = System.currentTimeMillis()))
            template.id
        }
    }

    suspend fun deletePayloadTemplate(template: PayloadTemplateEntity) = db.payloadTemplateDao().delete(template)

    suspend fun importPreview(preview: ImportPreview): Pair<Long, Long> {
        val encSecret = if (preview.rawSecretTransient.isNotEmpty()) {
            KeystoreCryptoManager.encrypt(preview.rawSecretTransient)
        } else ""
        val serverId = db.serverDao().insert(
            ServerEntity(
                name = preview.name.ifBlank { "${preview.host}:${preview.port}" },
                host = preview.host,
                port = preview.port,
                protocol = preview.protocol.name,
                sniHost = preview.sni,
                wsPath = preview.wsPath,
                useTls = preview.useTls,
                verifyCertificate = true,
                customHeadersJson = preview.headersJson,
                payloadRaw = preview.payloadText,
                username = preview.username,
                encryptedSecret = encSecret,
                groupName = "Imported",
            )
        )
        val configId = db.configDao().insert(
            ConfigEntity(
                name = preview.name.ifBlank { "${preview.host}:${preview.port}" },
                description = "Imported (${preview.detectedFormat})",
                protocol = preview.protocol.name,
                serverHost = preview.host,
                serverPort = preview.port,
                sniHost = preview.sni,
                wsPath = preview.wsPath,
                payloadText = preview.payloadText,
                httpMethod = preview.httpMethod,
                httpVersion = preview.httpVersion,
                headersJson = preview.headersJson,
                rawContent = preview.rawSanitized,
                isEncryptedExport = preview.isEncrypted,
                isValid = preview.isValid,
                validationNotes = preview.warnings.joinToString(" • "),
                linkedServerId = serverId,
            )
        )
        return serverId to configId
    }

    suspend fun exportConfig(config: ConfigEntity, passphrase: String? = null): String {
        val linkedServer = config.linkedServerId?.let { db.serverDao().getById(it) }
        val decryptedSecret = linkedServer?.let {
            runCatching { KeystoreCryptoManager.decrypt(it.encryptedSecret) }.getOrDefault("")
        } ?: ""
        return if (!passphrase.isNullOrBlank()) {
            ConfigCodec.exportEncryptedDrCfg(config, passphrase, linkedServer, decryptedSecret)
        } else {
            ConfigCodec.exportToDrCfg(config, linkedServer, includeSecrets = false)
        }
    }

    suspend fun addSubscription(name: String, rawUrl: String, autoRefresh: Boolean): Long {
        val host = runCatching { URI(rawUrl.trim()).host ?: "subscription" }.getOrDefault("subscription")
        val encUrl = KeystoreCryptoManager.encrypt(rawUrl.trim())
        return db.subscriptionDao().insert(
            SubscriptionEntity(
                name = name.trim().ifBlank { host },
                encryptedUrl = encUrl,
                displayHost = host,
                autoRefresh = autoRefresh,
            )
        )
    }

    suspend fun syncSubscription(sub: SubscriptionEntity): SubscriptionSyncResult {
        val url = KeystoreCryptoManager.decrypt(sub.encryptedUrl)
        val result = SubscriptionFetcher.fetch(url)
        if (result.error == null) {
            db.serverDao().deleteBySubscription(sub.id)
            result.validNodes.forEach { preview ->
                val encSecret = if (preview.rawSecretTransient.isNotEmpty()) {
                    KeystoreCryptoManager.encrypt(preview.rawSecretTransient)
                } else ""
                db.serverDao().insert(
                    ServerEntity(
                        name = preview.name,
                        host = preview.host,
                        port = preview.port,
                        protocol = preview.protocol.name,
                        sniHost = preview.sni,
                        wsPath = preview.wsPath,
                        useTls = preview.useTls,
                        username = preview.username,
                        encryptedSecret = encSecret,
                        groupName = sub.name,
                        subscriptionId = sub.id,
                    )
                )
            }
        }
        db.subscriptionDao().update(
            sub.copy(
                lastUpdatedAt = System.currentTimeMillis(),
                nodeCount = result.validNodes.size,
                invalidCount = result.invalidCount,
                lastStatus = result.error ?: result.statusSummary,
            )
        )
        return result
    }

    suspend fun deleteSubscription(sub: SubscriptionEntity) {
        db.serverDao().deleteBySubscription(sub.id)
        db.subscriptionDao().delete(sub)
    }

    suspend fun logHttpHistory(method: String, url: String, statusCode: Int, durationMs: Long, headersSummary: String) {
        db.requestHistoryDao().insert(
            RequestHistoryEntity(
                method = method,
                url = url,
                statusCode = statusCode,
                durationMs = durationMs,
                headersSummary = headersSummary,
            )
        )
    }

    suspend fun clearHttpHistory() = db.requestHistoryDao().clearAll()

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val selected = db.splitTunnelAppDao().getSelectedPackages().toSet()
        val resolveInfos = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        resolveInfos
            .map { info ->
                val pkg = info.activityInfo.packageName
                val label = info.loadLabel(pm).toString()
                InstalledAppInfo(pkg, label, isSelected = selected.contains(pkg))
            }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .sortedBy { it.appName.lowercase() }
    }

    suspend fun saveSplitTunnelSelection(apps: List<InstalledAppInfo>) {
        db.splitTunnelAppDao().clearAll()
        val selected = apps.filter { it.isSelected }.map {
            SplitTunnelAppEntity(it.packageName, it.appName, enabled = true)
        }
        if (selected.isNotEmpty()) db.splitTunnelAppDao().upsertAll(selected)
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsStore.updateSettings(transform)
    }
}
