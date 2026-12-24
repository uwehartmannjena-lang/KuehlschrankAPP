// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.FridgeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.TimeUnit

class ExpirationNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val dao = AppDatabase.getDatabase(applicationContext).fridgeItemDao()
            val now = System.currentTimeMillis()
            val thresholdMillis = now + TimeUnit.DAYS.toMillis(EXPIRY_WARNING_DAYS)

            val activeExpiringItems = filterActiveExpiringItems(
                items = dao.getActiveExpiringItemsSync(thresholdMillis),
                nowMillis = now
            )

            updateAppIconBadge(activeExpiringItems, now)

            if (activeExpiringItems.isNotEmpty()) {
                NotificationHelper.showBundledExpiryNotification(
                    context = applicationContext,
                    expiringItems = activeExpiringItems,
                    nowMillis = now
                )
            }
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Fehler bei der täglichen Ablauf-Prüfung", e)
            Result.retry()
        }
    }

    private fun updateAppIconBadge(items: List<FridgeItem>, nowMillis: Long) {
        try {
            val todayStart = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val tomorrowStart = todayStart + TimeUnit.DAYS.toMillis(1)
            val expiringTodayCount = items.count { item ->
                val exp = item.expiryDate
                exp != null && exp in todayStart..tomorrowStart
            }
            if (expiringTodayCount > 0) {
                me.leolin.shortcutbadger.ShortcutBadger.applyCount(applicationContext, expiringTodayCount)
            } else {
                me.leolin.shortcutbadger.ShortcutBadger.removeCount(applicationContext)
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "ExpirationNotificationWorker"
        const val UNIQUE_WORK_NAME = "ExpirationNotificationDailyWork"
        const val EXPIRY_WARNING_DAYS = 3L

        fun scheduleDaily(context: Context) {
            val workRequest = PeriodicWorkRequestBuilder<ExpirationNotificationWorker>(
                1,
                TimeUnit.DAYS
            )
                .setInitialDelay(calculateDelayToNineAM(), TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        }

        internal fun filterActiveExpiringItems(
            items: List<FridgeItem>,
            nowMillis: Long = System.currentTimeMillis(),
            warningDays: Long = EXPIRY_WARNING_DAYS
        ): List<FridgeItem> {
            val thresholdMillis = nowMillis + TimeUnit.DAYS.toMillis(warningDays)
            return items
                .filter { !it.isDeleted && it.expiryDate != null && it.expiryDate!! <= thresholdMillis }
                .sortedBy { it.expiryDate }
        }

        internal fun calculateDelayToNineAM(nowMillis: Long = System.currentTimeMillis()): Long {
            val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val nextNineAM = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (!nextNineAM.after(now)) {
                nextNineAM.add(Calendar.DAY_OF_MONTH, 1)
            }
            return (nextNineAM.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
        }
    }
}
