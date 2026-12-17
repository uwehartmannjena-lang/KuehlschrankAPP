// FIX: In-App Protokollführer (AppLogger) inkl. Copy-Button und IMAP-Timeouts integriert.
package com.example.myapplication

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
    private const val TAG = "AppLogger"
    private const val MAX_LOGS = 500

    val logs = MutableStateFlow<List<String>>(emptyList())

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.GERMAN)

    fun log(message: String) {
        val timestamp = synchronized(timeFormat) {
            timeFormat.format(Date())
        }
        val entry = "[$timestamp] $message"
        Log.d(TAG, entry)

        logs.update { current ->
            if (current.size >= MAX_LOGS) {
                current.drop(1) + entry
            } else {
                current + entry
            }
        }
    }

    fun clear() {
        logs.value = emptyList()
    }
}
