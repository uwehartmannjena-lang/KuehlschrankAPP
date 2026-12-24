// FIX: E-Mail & Worker gehärtet (Foreground-Services/Manifest/WifiLock Low-Latency, TLS-Zertifikats-/Hostname-Prüfung & getForegroundInfo in EmailFetchWorker, abbrechbares Sync-Overlay, sichere Share-Intents auf Dispatchers.IO und .tmp-Cleanup/AppLogger in AutoBackupWorker).
// FIX: P0 OOM-Crash, Bitmap-Recycle, Locale.ROOT, Widget-Timeout/RemoteViews, Atomares Auto-Backup und CurrencyFormatter behoben.
package com.example.myapplication

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.myapplication.data.AppDatabase
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val db = AppDatabase.getDatabase(context)
            val items = db.fridgeItemDao().getAllFridgeItems().first()
            val shopping = db.fridgeItemDao().getAllShoppingItems().first()
            val corrections = db.fridgeItemDao().getAllUserLearnedCorrectionsSync()

            val backupPayload = mapOf(
                "schemaVersion" to 2,
                "timestamp" to System.currentTimeMillis(),
                "fridgeItems" to items,
                "shoppingItems" to shopping,
                "learnedCorrections" to corrections
            )

            val backupDir = File(context.filesDir, "autobackups").apply { mkdirs() }
            val dateStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.GERMANY).format(Date())
            val tmp = File(backupDir, "foodradar_backup_$dateStr.json.tmp")
            tempFile = tmp
            val targetFile = File(backupDir, "foodradar_backup_$dateStr.json")

            BufferedWriter(OutputStreamWriter(FileOutputStream(tmp), Charsets.UTF_8)).use { writer ->
                Gson().toJson(backupPayload, writer)
            }
            if (tmp.exists()) {
                val success = tmp.renameTo(targetFile)
                if (!success) {
                    tmp.delete()
                    AppLogger.log(
                        AppLogger.Level.ERROR,
                        AppLogger.Category.DB,
                        "Auto-Backup fehlgeschlagen: Temporäre Datei konnte nicht umbenannt werden."
                    )
                    Log.e(TAG, "Auto-Backup: Umbenennen der temporären Backup-Datei fehlgeschlagen")
                    return@withContext Result.failure()
                }
            }

            val existingFiles = backupDir.listFiles()?.filter { it.isFile && it.name.startsWith("foodradar_backup_") && it.name.endsWith(".json") }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
            if (existingFiles.size > 3) {
                for (i in 3 until existingFiles.size) {
                    try {
                        existingFiles[i].delete()
                    } catch (deleteErr: Exception) {
                        AppLogger.log(
                            AppLogger.Level.WARN,
                            AppLogger.Category.DB,
                            "Altes Auto-Backup konnte nicht entfernt werden (${deleteErr.javaClass.simpleName})"
                        )
                        Log.e(TAG, "Altes Backup konnte nicht gelöscht werden", deleteErr)
                    }
                }
            }

            val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            prefs.edit().putString("last_auto_backup", SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())).apply()

            Result.success()
        } catch (e: Exception) {
            tempFile?.let { file ->
                try {
                    if (file.exists()) {
                        file.delete()
                    }
                } catch (deleteErr: Exception) {
                    AppLogger.log(
                        AppLogger.Level.WARN,
                        AppLogger.Category.DB,
                        "Temporäre Backup-Datei konnte im Fehlerfall nicht gelöscht werden (${deleteErr.javaClass.simpleName})"
                    )
                    Log.e(TAG, "Temporäre Backup-Datei konnte nicht gelöscht werden", deleteErr)
                }
            }
            AppLogger.log(
                AppLogger.Level.ERROR,
                AppLogger.Category.DB,
                "Auto-Backup fehlgeschlagen (${e.javaClass.simpleName})"
            )
            Log.e(TAG, "Auto-Backup fehlgeschlagen", e)
            Result.failure()
        } finally {
            tempFile?.let { file ->
                if (file.exists()) {
                    try {
                        file.delete()
                    } catch (deleteErr: Exception) {
                        AppLogger.log(
                            AppLogger.Level.WARN,
                            AppLogger.Category.DB,
                            "Temporäre Backup-Datei konnte im finally-Block nicht entfernt werden (${deleteErr.javaClass.simpleName})"
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "AutoBackupWorker"
        private const val WORK_NAME = "AutoBackupWeeklyWork"

        fun schedule(context: Context, enabled: Boolean) {
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS).build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            } else {
                WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
