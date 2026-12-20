// FIX: P0 OOM-Crash, Bitmap-Recycle, Locale.ROOT, Widget-Timeout/RemoteViews, Atomares Auto-Backup und CurrencyFormatter behoben.
package com.example.myapplication

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.myapplication.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.Calendar
import java.util.concurrent.TimeUnit

class FoodRadarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000L) {
                    val db = AppDatabase.getDatabase(context)
                    val allItems = db.fridgeItemDao().getAllFridgeItemsSync()
                    val topUrgent = allItems
                        .filter { !it.isDeleted && it.expiryDate != null }
                        .sortedBy { it.expiryDate ?: Long.MAX_VALUE }
                        .take(3)

                    for (appWidgetId in appWidgetIds) {
                        updateAppWidget(context, appWidgetManager, appWidgetId, topUrgent)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            items: List<com.example.myapplication.data.FridgeItem>
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_foodradar)

            val titleIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val titlePendingIntent = PendingIntent.getActivity(
                context, 0, titleIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title, titlePendingIntent)

            val scanIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("shortcut_action", "scan")
                putExtra("START_RECEIPT_SCAN", true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val scanPendingIntent = PendingIntent.getActivity(
                context, 1, scanIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_scan_button, scanPendingIntent)

            val nameViews = listOf(R.id.item_name_1, R.id.item_name_2, R.id.item_name_3)
            val infoViews = listOf(R.id.item_info_1, R.id.item_info_2, R.id.item_info_3)
            val dotViews = listOf(R.id.item_dot_1, R.id.item_dot_2, R.id.item_dot_3)

            if (items.isEmpty()) {
                views.setTextViewText(R.id.widget_empty_text, context.getString(R.string.widget_empty))
                views.setViewVisibility(R.id.widget_empty_text, android.view.View.VISIBLE)
                nameViews.forEach { views.setViewVisibility(it, android.view.View.GONE) }
                infoViews.forEach { views.setViewVisibility(it, android.view.View.GONE) }
                dotViews.forEach { views.setViewVisibility(it, android.view.View.GONE) }
            } else {
                views.setTextViewText(R.id.widget_empty_text, "")
                views.setViewVisibility(R.id.widget_empty_text, android.view.View.GONE)
                for (i in 0 until 3) {
                    val nameId = nameViews[i]
                    val infoId = infoViews[i]
                    val dotId = dotViews[i]
                    if (i < items.size) {
                        val item = items[i]
                        views.setViewVisibility(nameId, android.view.View.VISIBLE)
                        views.setViewVisibility(infoId, android.view.View.VISIBLE)
                        views.setViewVisibility(dotId, android.view.View.VISIBLE)

                        views.setTextViewText(nameId, item.name)

                        val days = item.expiryDate?.let { calculateDaysRemaining(it) } ?: 0
                        val (infoStr, colorRes) = when {
                            days < 0 -> Pair(context.getString(R.string.widget_info_expired, -days), android.graphics.Color.parseColor("#E53935"))
                            days == 0 -> Pair(context.getString(R.string.widget_info_today), android.graphics.Color.parseColor("#E53935"))
                            days == 1 -> Pair(context.getString(R.string.widget_info_tomorrow), android.graphics.Color.parseColor("#FBC02D"))
                            else -> Pair(context.getString(R.string.widget_info_days, days), android.graphics.Color.parseColor("#4CAF50"))
                        }
                        views.setTextViewText(infoId, infoStr)
                        views.setInt(dotId, "setColorFilter", colorRes)
                    } else {
                        views.setViewVisibility(nameId, android.view.View.GONE)
                        views.setViewVisibility(infoId, android.view.View.GONE)
                        views.setViewVisibility(dotId, android.view.View.GONE)
                    }
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun calculateDaysRemaining(expiryDateMs: Long): Int {
            return try {
                val today = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val expiry = Calendar.getInstance().apply {
                    timeInMillis = expiryDateMs
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val diffMs = expiry.timeInMillis - today.timeInMillis
                TimeUnit.MILLISECONDS.toDays(diffMs).toInt()
            } catch (e: Exception) {
                0
            }
        }
    }
}
