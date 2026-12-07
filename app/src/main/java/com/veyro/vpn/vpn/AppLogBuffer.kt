package com.veyro.vpn.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Thread-safe in-memory ring buffer of recent VPN/Xray log lines for the Settings log viewer. */
object AppLogBuffer {
    private const val MAX_LINES = 300
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val lock = Any()
    private val buffer = ArrayDeque<String>(MAX_LINES)
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val proxyLink = Regex("(?i)(?:vless|vmess|trojan|ss|ssconf|hysteria2?|hy2|wireguard|wg)://[^\\s]+")
    private val authorization = Regex("(?i)\\b(?:proxy-)?authorization[\\\"']?\\s*[:=]\\s*[^\\r\\n]+")
    private val uuid = Regex("(?i)\\b[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\\b")
    private val credential = Regex("(?i)([\\\"']?(?:uuid|password|private[_-]?key|token|authorization|hwid)[\\\"']?\\s*[:=]\\s*)(?:\\\"[^\\\"]*\\\"|'[^']*'|[^\\s,}]+)")
    private val url = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

    internal fun redact(value: String): String {
        var clean = value.take(8192).replace(authorization, "[authorization redacted]")
        clean = clean.replace(proxyLink, "[proxy redacted]")
        clean = clean.replace(uuid, "[uuid redacted]")
        clean = credential.replace(clean) { it.groupValues[1] + "[redacted]" }
        clean = clean.replace(url, "[url redacted]")
        return clean.filter { !it.isISOControl() }.take(2048)
    }

    fun log(tag: String, message: String) {
        synchronized(lock) {
            val line = "${timeFormat.format(Date())} [${redact(tag)}] ${redact(message)}"
            if (buffer.size >= MAX_LINES) buffer.removeFirst()
            buffer.addLast(line)
            _logs.value = buffer.toList()
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _logs.value = emptyList()
        }
    }
}
