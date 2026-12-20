// FIX: JSON-Export/Import (Vorrat, Einkaufsliste, gelernte Korrekturen) und wöchentliches WorkManager-Auto-Backup in SettingsScreen ergänzt.
package com.example.myapplication

import android.content.Context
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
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
            val file = File(backupDir, "foodradar_backup_$dateStr.json")
            file.writeText(Gson().toJson(backupPayload))

            val existingFiles = backupDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
            if (existingFiles.size > 3) {
                for (i in 3 until existingFiles.size) {
                    try { existingFiles[i].delete() } catch (_: Exception) {}
                }
            }

            val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            prefs.edit().putString("last_auto_backup", SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())).apply()

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure()
        }
    }

    companion object {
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
