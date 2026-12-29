// FIX: Ambient Awareness Auto-Sync und dataSync Foreground Service integriert
package com.example.myapplication.data

import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi

class CompanionSyncCoordinator(
    context: Context
) {
    private val appContext = context.applicationContext

    fun startObservingKnownDevices() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return
        startObservingKnownDevicesApi36()
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    fun startObservingAssociation(associationId: Int) {
        if (!isSupported()) return

        runCatching {
            appContext.getSystemService(CompanionDeviceManager::class.java)
                .startObservingDevicePresence(
                    ObservingDevicePresenceRequest.Builder()
                        .setAssociationId(associationId)
                        .build()
                )
        }.onFailure { error ->
            Log.w(TAG, "Präsenzbeobachtung für " + associationId + " konnte nicht gestartet werden.", error)
        }
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun startObservingKnownDevicesApi36() {
        if (!isSupported()) return

        val manager = appContext.getSystemService(CompanionDeviceManager::class.java)
        manager.myAssociations.forEach { association ->
            startObservingAssociation(association.id)
        }
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun isSupported(): Boolean =
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

    private companion object {
        private const val TAG = "CompanionSyncCoordinator"
    }
}
