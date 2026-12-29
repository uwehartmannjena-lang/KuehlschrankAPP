// FIX: Automatische Anonymisierung sensibler Bon-Daten beim Protokoll-Export sowie aktiver "An Entwickler senden"-Button (ACTION_SENDTO mit Fallback) ergänzt.
package com.example.myapplication

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
    private const val TAG = "AppLogger"
    private const val MAX_LOGS = 500

    enum class Level { INFO, WARN, ERROR }
    enum class Category { IMPORT, PREPROCESS, OCR, PARSER, SANITIZER, DB, UI }

    data class LogEntry(
        val timestamp: String,
        val level: Level,
        val category: Category,
        val message: String
    ) {
        override fun toString(): String = "[$timestamp] [${level.name}] [${category.name}] $message"
    }

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.GERMAN)

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    // Backward compatibility with List<String>
    val logs = MutableStateFlow<List<String>>(emptyList())

    fun log(message: String) {
        log(Level.INFO, Category.IMPORT, message)
    }

    fun log(level: Level, category: Category, message: String) {
        val timestamp = synchronized(timeFormat) {
            timeFormat.format(Date())
        }
        val entry = LogEntry(timestamp, level, category, message)
        val textEntry = entry.toString()

        Log.d(TAG, textEntry)

        _entries.update { current ->
            if (current.size >= MAX_LOGS) {
                current.drop(1) + entry
            } else {
                current + entry
            }
        }

        logs.update { current ->
            if (current.size >= MAX_LOGS) {
                current.drop(1) + textEntry
            } else {
                current + textEntry
            }
        }
    }

    fun startNewScanSession(source: String) {
        log(Level.INFO, Category.IMPORT, "=== NEUE SCAN-SESSION STARTET (Quelle: $source) ===")
    }

    // FIX: Nur bekannte Fehlertypen ausgeben. Auch freie Namen, Pfade, IPs,
    // Mailadressen und mehrzeilige Boninhalte dürfen den Export nie erreichen.
    private val privateToken = Regex("""(?<!\S)\S*[@/\\.:\d]\S*""")
    private val diagnostic = Regex("""\b(?:IOException|SocketTimeoutException|SecurityException|IllegalArgumentException|SQLiteException|UnknownHostException|FileNotFoundException|TimeoutCancellationException|OutOfMemoryError|SSLHandshakeException)\b""")

    fun exportAnonymizedErrorLogs(): String = _entries.value.asSequence()
        .filter { it.level == Level.WARN || it.level == Level.ERROR }
        .map { entry ->
            val masked = privateToken.replace(entry.message, "…")
            val reason = diagnostic.find(masked)?.value ?: "[maskiert]"
            "[${entry.level}] [${entry.category}] $reason"
        }.groupingBy { it }.eachCount().entries.joinToString("\n") { "${it.value} × ${it.key}" }

    fun exportAsText(): String {
        return _entries.value.joinToString("\n") { it.toString() }
    }

    fun exportSanitizedText(): String {
        val raw = exportAsText()
        val lines = raw.lines()
        val sanitizedLines = lines.map { line ->
            var l = line
            l = l.replace(Regex("""\b[\w.+-]+@[\w-]+\.[\w.-]+\b"""), "[GESCHWÄRZT-EMAIL]")
            l = l.replace(Regex("""(?:\+49|0\d{2,4})[\s/-]?\d{5,}"""), "[GESCHWÄRZT-TEL]")
            l = l.replace(Regex("""\b\d{5}\b"""), "[PLZ-GESCHWÄRZT]")
            l = l.replace(Regex("""(?i)\b(?:straße|str\.?|weg|allee|platz|gasse|sibelius|jean)\b.*"""), "[STRASSE-GESCHWÄRZT]")
            l = l.replace(Regex("""(?i)\b(?:ust[-.\s]*id|st[-.\s]*nr|de\d{9})\b.*"""), "[STEUER-GESCHWÄRZT]")
            if (Regex("""(?i)\b(pan|iban|bic|emv[- ]?aid|terminal[- ]?id|ta[- ]?nr|vu[- ]?nr|genehmigungs[- ]?nr|karten[- ]?nr|girocard|mastercard|visa|####\d+)\b""").containsMatchIn(l)) {
                "[ZAHLDATEN-GESCHWÄRZT]"
            } else {
                l
            }
        }
        return sanitizedLines.joinToString("\n")
    }

    fun clear() {
        _entries.value = emptyList()
        logs.value = emptyList()
    }
}
