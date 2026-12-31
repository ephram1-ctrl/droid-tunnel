package com.example.logging

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel(val priority: Int, val label: String) {
    VERBOSE(0, "VRB"),
    DEBUG(1, "DBG"),
    INFO(2, "INF"),
    WARN(3, "WRN"),
    ERROR(4, "ERR"),
}

data class LogEntry(
    val id: Long,
    val timestamp: String,
    val level: LogLevel,
    val tag: String,
    val message: String,
)

/**
 * Thread-safe in-memory reactive log bus with automatic secret redaction.
 * Passwords, private keys, bearer tokens, and authorization headers are never logged in plaintext.
 */
object TunnelLogBus {
    private const val MAX_ENTRIES = 400
    private val idGen = AtomicLong(1L)
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    @Volatile
    var minLevel: LogLevel = LogLevel.INFO

    private val secretPatterns = listOf(
        Regex("(?i)(password|passwd|pwd|secret|token|uuid|private[_-]?key|passphrase)\\s*[:=]\\s*([^\\s,;\"'&]+)"),
        Regex("(?i)(Authorization|Proxy-Authorization)\\s*:\\s*[^\\r\\n]+"),
        Regex("(?i)(Basic|Bearer)\\s+[A-Za-z0-9+/=._-]{8,}"),
        Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z ]*PRIVATE KEY-----"),
    )

    private fun timeString(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

    fun redact(input: String): String {
        var sanitized = input
        sanitized = secretPatterns[3].replace(sanitized, "[REDACTED_PRIVATE_KEY]")
        sanitized = secretPatterns[1].replace(sanitized) { "${it.groupValues[1]}: [REDACTED]" }
        sanitized = secretPatterns[0].replace(sanitized) { "${it.groupValues[1]}=[REDACTED]" }
        sanitized = secretPatterns[2].replace(sanitized) { "${it.groupValues[1]} [REDACTED]" }
        return sanitized
    }

    fun log(level: LogLevel, tag: String, message: String) {
        if (level.priority < minLevel.priority) return
        val entry = LogEntry(
            id = idGen.getAndIncrement(),
            timestamp = timeString(),
            level = level,
            tag = tag,
            message = redact(message),
        )
        _logs.update { current ->
            val updated = current + entry
            if (updated.size > MAX_ENTRIES) updated.takeLast(MAX_ENTRIES) else updated
        }
    }

    fun v(tag: String, msg: String) = log(LogLevel.VERBOSE, tag, msg)
    fun d(tag: String, msg: String) = log(LogLevel.DEBUG, tag, msg)
    fun i(tag: String, msg: String) = log(LogLevel.INFO, tag, msg)
    fun w(tag: String, msg: String) = log(LogLevel.WARN, tag, msg)
    fun e(tag: String, msg: String) = log(LogLevel.ERROR, tag, msg)

    fun clear() {
        _logs.value = emptyList()
    }
}
