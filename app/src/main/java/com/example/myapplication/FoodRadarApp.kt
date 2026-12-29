// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication

import android.app.Application

class FoodRadarApp : Application() {

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannels(this)
        ExpirationNotificationWorker.scheduleDaily(this)
    }
}
