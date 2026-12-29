package com.example.myapplication.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Nur in Debug-Builds vorhanden (app/src/debug/).
 * Trigger per ADB:
 *   adb shell am broadcast -n de.kuehlschrankprofi.app.fridgesavetest/com.example.myapplication.debug.DebugScreenshotReceiver -a de.kuehlschrankprofi.app.SEED_DEMO
 */
class DebugScreenshotReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val action = intent.action ?: ""
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    "de.kuehlschrankprofi.app.SEED_DEMO" -> {
                        Log.i(TAG, "Starte Demo-Seeding für Play-Store-Screenshots...")
                        val result = DebugScreenshotSeeder.seed(appContext)
                        Log.i(TAG, "Demo-Seeding abgeschlossen: $result")
                    }
                    "de.kuehlschrankprofi.app.CLEAR_DEMO" -> {
                        Log.i(TAG, "Entferne Demo-Einträge...")
                        DebugScreenshotSeeder.clear(appContext)
                        Log.i(TAG, "Demo-Einträge entfernt.")
                    }
                    else -> Log.w(TAG, "Unbekannte Aktion: $action")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Fehler im DebugScreenshotReceiver", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val TAG = "DEMO_SEEDER"
    }
}
