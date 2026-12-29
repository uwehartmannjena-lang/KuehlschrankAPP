package com.example.myapplication.data

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class SyncWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            // Asynchroner API Abruf
            val db = AppDatabase.getDatabase(context)
            val dao = db.fridgeItemDao()

            // Simulate API Request
            delay(2000)

            // Sync-Logik hier
            Log.d("SyncWorker", "Auto-Kassen-Sync erfolgreich")

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Log.e("SyncWorker", "Auto-Kassen-Sync fehlgeschlagen", e)
            Result.retry()
        }
    }
}
