// FIX: E-Mail & Worker gehärtet (Foreground-Services/Manifest/WifiLock Low-Latency, TLS-Zertifikats-/Hostname-Prüfung & getForegroundInfo in EmailFetchWorker, abbrechbares Sync-Overlay, sichere Share-Intents auf Dispatchers.IO und .tmp-Cleanup/AppLogger in AutoBackupWorker).
package com.example.myapplication.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.myapplication.AppLogger

class QuickShareSyncService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private lateinit var syncManager: QuickShareSyncManager

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        syncManager = QuickShareSyncManager(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            createNotificationChannel()
            val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(), foregroundType)
        } catch (e: SecurityException) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB, "QuickShareSyncService: Foreground-Berechtigung fehlt (${e.javaClass.simpleName})")
            Log.e(TAG, "SecurityException beim Starten von QuickShareSyncService im Vordergrund", e)
            stopSelf(startId)
            return START_NOT_STICKY
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB, "QuickShareSyncService: Foreground-Start fehlgeschlagen (${e.javaClass.simpleName})")
            Log.e(TAG, "Fehler beim Starten von QuickShareSyncService im Vordergrund", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        syncManager.startAdvertising()
        syncManager.startDiscovery()

        handler.removeCallbacks(stopRunnable)
        handler.postDelayed(stopRunnable, SYNC_WINDOW_MS)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.DB, "QuickShareSyncService: System-Foreground-Timeout erreicht (type=$fgsType).")
        handler.removeCallbacks(stopRunnable)
        try {
            syncManager.stopAll()
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.DB, "QuickShareSyncService: Fehler beim Stoppen im Timeout (${e.javaClass.simpleName})")
        } finally {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(stopRunnable)
        try {
            syncManager.stopAll()
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.DB, "QuickShareSyncService: Fehler beim Stoppen in onDestroy (${e.javaClass.simpleName})")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kühlschrank-Synchronisierung",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kühlschrank-Sync aktiv")
            .setContentText("Synchronisiere Vorrat mit gekoppeltem Gerät…")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private companion object {
        private const val TAG = "QuickShareSyncService"
        private const val CHANNEL_ID = "quick_share_sync"
        private const val NOTIFICATION_ID = 7104
        private const val SYNC_WINDOW_MS = 60_000L
    }
}
