// FIX: E-Mail & Worker gehärtet (Foreground-Services/Manifest/WifiLock Low-Latency, TLS-Zertifikats-/Hostname-Prüfung & getForegroundInfo in EmailFetchWorker, abbrechbares Sync-Overlay, sichere Share-Intents auf Dispatchers.IO und .tmp-Cleanup/AppLogger in AutoBackupWorker).
package com.example.myapplication.web

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.myapplication.AppLogger

class WebServerService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val lockTimeoutHandler = Handler(Looper.getMainLooper())
    private val releaseLocksRunnable = Runnable {
        AppLogger.log(AppLogger.Level.INFO, AppLogger.Category.UI, "WebServerService: Zeitlimit für Wake-/WiFi-Lock erreicht – gebe Locks frei.")
        releaseLocks()
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            WebCompanionServer.stopServer()
            releaseLocks()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        try {
            createNotificationChannel()
            val notification = createNotification()
            val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE // FIX: LAN-Verbindung zum Browser.
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType)
        } catch (e: SecurityException) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.UI, "WebServerService: Foreground-Berechtigung fehlt (${e.javaClass.simpleName})")
            Log.e(TAG, "SecurityException beim Starten von WebServerService im Vordergrund", e)
            stopSelf(startId)
            return START_NOT_STICKY
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.UI, "WebServerService: Foreground-Start fehlgeschlagen (${e.javaClass.simpleName}: ${e.message?.take(120)})")
            Log.e(TAG, "Fehler beim Starten von WebServerService im Vordergrund", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        acquireLocks()
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.UI, "WebServerService: System-Foreground-Timeout erreicht (type=$fgsType) – stoppe Server.")
        try {
            WebCompanionServer.stopServer()
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.UI, "WebServerService: Fehler beim Stoppen des Servers im Timeout (${e.javaClass.simpleName})")
        } finally {
            releaseLocks()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
    }

    override fun onDestroy() {
        try {
            WebCompanionServer.stopServer()
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.UI, "WebServerService: Fehler beim Server-Stopp in onDestroy (${e.javaClass.simpleName})")
        } finally {
            releaseLocks()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireLocks() {
        // FIX: Wiederholte Starts verlängern das laufende Zeitlimit nicht.
        if (wakeLock?.isHeld == true || wifiLock?.isHeld == true) return
        try {
            if (wakeLock?.isHeld != true) {
                val powerManager = getSystemService(POWER_SERVICE) as PowerManager
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "KuehlschrankApp::WebCompanionWakeLock"
                ).apply {
                    setReferenceCounted(false)
                    acquire(LOCK_TIMEOUT_MS)
                }
            }
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.UI, "WebServerService: WakeLock fehlgeschlagen (${e.javaClass.simpleName})")
            Log.e(TAG, "Fehler beim Anfordern des WakeLock", e)
        }

        try {
            if (wifiLock?.isHeld != true) {
                val wifiManager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
                val wifiMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL
                }
                wifiLock = wifiManager.createWifiLock(wifiMode, "KuehlschrankApp::WebCompanionWifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.UI, "WebServerService: WifiLock fehlgeschlagen (${e.javaClass.simpleName})")
            Log.e(TAG, "Fehler beim Anfordern des WifiLock", e)
        } finally {
            lockTimeoutHandler.removeCallbacks(releaseLocksRunnable)
            lockTimeoutHandler.postDelayed(releaseLocksRunnable, LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseLocks() {
        lockTimeoutHandler.removeCallbacks(releaseLocksRunnable)
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.UI, "WebServerService: WakeLock-Freigabe fehlgeschlagen (${e.javaClass.simpleName})")
            Log.e(TAG, "Fehler beim Freigeben des WakeLock", e)
        } finally {
            wakeLock = null
        }

        try {
            wifiLock?.let { if (it.isHeld) it.release() }
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.UI, "WebServerService: WifiLock-Freigabe fehlgeschlagen (${e.javaClass.simpleName})")
            Log.e(TAG, "Fehler beim Freigeben des WifiLock", e)
        } finally {
            wifiLock = null
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Web Server Service",
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kühlschrank PC-Begleiter")
            .setContentText("Webserver läuft im Hintergrund")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val TAG = "WebServerService"
        private const val CHANNEL_ID = "web_server_channel"
        private const val NOTIFICATION_ID = 7105
        private const val LOCK_TIMEOUT_MS = 30 * 60 * 1000L
    }
}
