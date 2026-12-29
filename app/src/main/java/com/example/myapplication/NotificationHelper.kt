// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.ExpiryCalendar

object NotificationHelper {

    const val EXPIRY_CHANNEL_ID = "EXPIRY_ALERTS"
    const val DEAL_CHANNEL_ID = "DEAL_ALERTS"
    const val EXPIRY_SUMMARY_NOTIFICATION_ID = 202
    private const val MAX_INBOX_LINES = 7

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val expiryChannel = NotificationChannel(
                EXPIRY_CHANNEL_ID,
                "Ablauf-Warnungen (MHD)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Wichtige Warnungen für bald ablaufende Lebensmittel (auch für Smartwatch & gekoppelte Geräte)"
                enableVibration(true)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val dealChannel = NotificationChannel(
                DEAL_CHANNEL_ID,
                "Angebots Alarm",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Benachrichtigungen für reduzierte Lieblingsartikel"
            }

            notificationManager.createNotificationChannel(expiryChannel)
            notificationManager.createNotificationChannel(dealChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildBundledTitle(count: Int): String {
        return if (count == 1) {
            "1 Artikel läuft bald ab"
        } else {
            "$count Artikel laufen bald ab"
        }
    }

    fun buildBundledSummaryText(items: List<FridgeItem>): String {
        val previewNames = items.take(3).map { it.name.trim() }.filter { it.isNotBlank() }
        return when {
            previewNames.isEmpty() -> "Bitte überprüfe deinen Vorrat."
            items.size <= 3 -> previewNames.joinToString(", ")
            else -> "${previewNames.joinToString(", ")} und ${items.size - 3} weitere"
        }
    }

    fun buildInboxLines(
        items: List<FridgeItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        return items.take(MAX_INBOX_LINES).map { item ->
            val hint = formatDaysRemainingHint(item.expiryDate, nowMillis)
            if (hint != null) "${item.name} ($hint)" else item.name
        }
    }

    private fun formatDaysRemainingHint(expiryDateMillis: Long?, nowMillis: Long): String? {
        if (expiryDateMillis == null) return null
        val days = ExpiryCalendar.daysRemaining(expiryDateMillis, nowMillis)
        return when {
            days < 0 -> "abgelaufen"
            days == 0 -> "läuft heute ab"
            days == 1 -> "noch 1 Tag"
            else -> "noch $days Tage"
        }
    }

    fun showBundledExpiryNotification(
        context: Context,
        expiringItems: List<FridgeItem>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (expiringItems.isEmpty() || !hasNotificationPermission(context)) return

        createNotificationChannels(context)

        val title = buildBundledTitle(expiringItems.size)
        val summaryText = buildBundledSummaryText(expiringItems)
        val inboxLines = buildInboxLines(expiringItems, nowMillis)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val recipeIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra("OPEN_TAB", "PLAN")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val recipePendingIntent = PendingIntent.getActivity(
            context,
            1,
            recipeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
        inboxLines.forEach { line ->
            inboxStyle.addLine(line)
        }
        if (expiringItems.size > MAX_INBOX_LINES) {
            inboxStyle.setSummaryText("+ ${expiringItems.size - MAX_INBOX_LINES} weitere Artikel")
        } else {
            // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
            inboxStyle.setSummaryText("FridgeSave • Vorrat prüfen")
        }

        val notification = NotificationCompat.Builder(context, EXPIRY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setNumber(expiringItems.size)
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_menu_compass, "Reste-Rezept anzeigen", recipePendingIntent)
            .setAutoCancel(true)
            .build()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                NotificationManagerCompat.from(context).notify(EXPIRY_SUMMARY_NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
            }
        }
    }
}
