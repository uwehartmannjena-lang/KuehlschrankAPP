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
            // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
            val tmp = File.createTempFile("fridgesave_backup_${dateStr}_", ".json.tmp", backupDir)
            tempFile = tmp
            val targetFile = File(backupDir, "fridgesave_backup_$dateStr.json")

            BufferedWriter(OutputStreamWriter(FileOutputStream(tmp), Charsets.UTF_8)).use { writer ->
                Gson().toJson(backupPayload, writer)
            }
            if (!tmp.renameTo(targetFile)) {
                AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB,
                    "Auto-Backup: Temporäre Datei konnte nicht umbenannt werden.")
                return@withContext Result.failure()
            }
            tempFile = null

            val existingFiles = backupDir.listFiles()?.filter {
                it.isFile &&
                    (it.name.startsWith("fridgesave_backup_") || it.name.startsWith("foodradar_backup_")) &&
                    it.name.endsWith(".json")
            }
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
                        Log.w(TAG, deleteErr.javaClass.simpleName)
                    }
                }
            }

            val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            prefs.edit().putString("last_auto_backup", SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())).apply()

            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB,
                "Auto-Backup fehlgeschlagen (${e.javaClass.simpleName})")
            Result.failure()
        } finally {
            tempFile?.let { file ->
                try {
                    if (!file.delete() && file.exists()) {
                        AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.DB,
                            "Temporäre Backup-Datei konnte nicht entfernt werden.")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, e.javaClass.simpleName)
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
