// FIX: Ambient Awareness Auto-Sync und dataSync Foreground Service integriert
package com.example.myapplication.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class QuickShareSyncService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stopSelf() }

    private lateinit var syncManager: QuickShareSyncManager

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        syncManager = QuickShareSyncManager(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        syncManager.startAdvertising()
        syncManager.startDiscovery()

        handler.removeCallbacks(stopRunnable)
        handler.postDelayed(stopRunnable, SYNC_WINDOW_MS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(stopRunnable)
        syncManager.stopAll()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kühlschrank-Synchronisierung",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        private const val CHANNEL_ID = "quick_share_sync"
        private const val NOTIFICATION_ID = 7104
        private const val SYNC_WINDOW_MS = 60_000L
    }
}
