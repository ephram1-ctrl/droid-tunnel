package com.example.diagnostics

import android.util.Base64
import com.example.config.ConfigCodec
import com.example.config.ImportPreview
import com.example.logging.TunnelLogBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class SubscriptionSyncResult(
    val validNodes: List<ImportPreview>,
    val invalidCount: Int,
    val error: String? = null,
    val statusSummary: String,
)

/**
 * Fetches real authorized subscription URLs (HTTPS enforced by default) and parses
 * Base64-encoded or plaintext node lists without inventing or stubbing servers.
 */
object SubscriptionFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(url: String): SubscriptionSyncResult = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext SubscriptionSyncResult(
                validNodes = emptyList(),
                invalidCount = 0,
                error = "Subscription URL must use HTTPS for transport security.",
                statusSummary = "Rejected non-HTTPS URL",
            )
        }
        runCatching {
            val req = Request.Builder().url(cleanUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SubscriptionSyncResult(
                        emptyList(),
                        0,
                        "HTTP ${resp.code} ${resp.message}",
                        "HTTP ${resp.code}",
                    )
                }
                val raw = resp.body?.string().orEmpty().trim()
                if (raw.isEmpty()) {
                    return@withContext SubscriptionSyncResult(
                        emptyList(),
                        0,
                        "Subscription returned empty body",
                        "Empty response",
                    )
                }
                val decoded = if (raw.contains("://") || raw.startsWith("{") || raw.contains("[Interface]")) {
                    raw
                } else {
                    runCatching {
                        String(Base64.decode(raw, Base64.DEFAULT), StandardCharsets.UTF_8)
                    }.getOrDefault(raw)
                }

                val lines = if (decoded.startsWith("{")) {
                    listOf(decoded)
                } else {
                    decoded.lines().map { it.trim() }.filter { it.isNotEmpty() }
                }

                val valid = mutableListOf<ImportPreview>()
                var invalid = 0
                for (line in lines) {
                    val preview = ConfigCodec.parseAndPreview(line)
                    if (preview.isValid) valid.add(preview) else invalid++
                }
                TunnelLogBus.i("SUB", "Synced subscription: ${valid.size} valid, $invalid invalid")
                SubscriptionSyncResult(
                    validNodes = valid,
                    invalidCount = invalid,
                    statusSummary = "${valid.size} nodes (${invalid} invalid)",
                )
            }
        }.getOrElse { err ->
            TunnelLogBus.e("SUB", "Subscription fetch failed: ${err.message}")
            SubscriptionSyncResult(
                validNodes = emptyList(),
                invalidCount = 0,
                error = err.message ?: "Network error",
                statusSummary = "Sync failed",
            )
        }
    }
}
