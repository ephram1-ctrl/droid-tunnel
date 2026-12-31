package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int,
    val protocol: String, // ProtocolType.name
    val countryCode: String = "UN",
    val groupName: String = "Manual",
    val isFavorite: Boolean = false,
    val lastLatencyMs: Long = -1L,
    val lastTestedAt: Long = 0L,
    // Transport & TLS options
    val sniHost: String = "",
    val wsPath: String = "/",
    val useTls: Boolean = true,
    val verifyCertificate: Boolean = true,
    val customHeadersJson: String = "[]",
    val payloadRaw: String = "",
    // Auth / protocol specifics (secret fields stored encrypted via KeystoreCryptoManager)
    val username: String = "",
    val encryptedSecret: String = "", // password, UUID, PSK, private key
    val authMethod: String = "password", // password | private_key | token | none
    val sshProxyMode: String = "direct", // direct | http_proxy | socks5 | tls
    val sshHostKeyFingerprint: String = "",
    val extraParamsJson: String = "{}", // cipher, alterId, flow, publicKey, obfs, dnsDomain, etc.
    val subscriptionId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "configs")
data class ConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val protocol: String,
    val serverHost: String = "",
    val serverPort: Int = 443,
    val sniHost: String = "",
    val wsPath: String = "/",
    val payloadText: String = "",
    val httpMethod: String = "CONNECT",
    val httpVersion: String = "HTTP/1.1",
    val headersJson: String = "[]",
    val rawContent: String = "", // original .drcfg / wg .conf / URI metadata (no plaintext secrets)
    val isEncryptedExport: Boolean = false,
    val isValid: Boolean = true,
    val validationNotes: String = "",
    val linkedServerId: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "payload_templates")
data class PayloadTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val method: String = "CONNECT",
    val target: String = "[host_port]",
    val httpVersion: String = "HTTP/1.1",
    val headersJson: String = "[]",
    val rawPayload: String,
    val isPreset: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val encryptedUrl: String, // stored encrypted via KeystoreCryptoManager
    val displayHost: String,
    val autoRefresh: Boolean = false,
    val refreshIntervalHours: Int = 24,
    val expiryTimestamp: Long? = null,
    val lastUpdatedAt: Long = 0L,
    val nodeCount: Int = 0,
    val invalidCount: Int = 0,
    val lastStatus: String = "Never synced",
)

@Entity(tableName = "request_history")
data class RequestHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val method: String,
    val url: String,
    val statusCode: Int,
    val durationMs: Long,
    val headersSummary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "split_tunnel_apps")
data class SplitTunnelAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val enabled: Boolean = true,
)
