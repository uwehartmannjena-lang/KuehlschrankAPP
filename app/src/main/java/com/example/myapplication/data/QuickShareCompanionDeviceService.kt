// FIX: E-Mail & Worker gehärtet (Foreground-Services/Manifest/WifiLock Low-Latency, TLS-Zertifikats-/Hostname-Prüfung & getForegroundInfo in EmailFetchWorker, abbrechbares Sync-Overlay, sichere Share-Intents auf Dispatchers.IO und .tmp-Cleanup/AppLogger in AutoBackupWorker).
package com.example.myapplication.data

import android.app.ForegroundServiceStartNotAllowedException
import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.myapplication.AppLogger

@RequiresApi(Build.VERSION_CODES.S)
class QuickShareCompanionDeviceService : CompanionDeviceService() {

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        startTrustedSync()
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        super.onDevicePresenceEvent(event)
        if (
            event.event == DevicePresenceEvent.EVENT_BLE_APPEARED ||
            event.event == DevicePresenceEvent.EVENT_BT_CONNECTED
        ) {
            startTrustedSync()
        }
    }

    private fun startTrustedSync() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, QuickShareSyncService::class.java))
        } catch (e: ForegroundServiceStartNotAllowedException) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.DB, "QuickShare-Sync im Hintergrund nicht erlaubt: ${e.message?.take(100)}")
        } catch (e: SecurityException) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB, "QuickShare-Sync Sicherheitsfehler: ${e.message?.take(100)}")
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.DB, "QuickShare-Sync Start fehlgeschlagen (${e.javaClass.simpleName})")
        }
    }
}
