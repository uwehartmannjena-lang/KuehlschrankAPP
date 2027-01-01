// FIX: Getrennter Fehlerzustand mit Log.e, einheitliche Kalendertag-Logik (ExpiryDateHelper) sowie FridgeSave-Branding und Lokalisierung im Widget.
package com.example.myapplication

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.ExpiryDateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Kompaktes Jetpack-Glance-Startbildschirm-Widget für überfällige (< 0 Tage) und
 * bald fällige Artikel (0..2 Tage via ExpiryDateHelper) sowie offene Einkaufslisten-Einträge.
 * Lädt keine großen Bitmaps (geringer Speicherverbrauch).
 */
class FoodRadarWidget : GlanceAppWidget() {

    private sealed interface WidgetLoadResult {
        data class Loaded(
            val expiringCount: Int,
            val expiredCount: Int,
            val expiringNames: List<String>,
            val openShoppingCount: Int
        ) : WidgetLoadResult

        data object Error : WidgetLoadResult
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetData(context)

        val expiringIntent = try {
            Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("shortcut_action", "expiring")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        } catch (_: Exception) {
            Intent(context, MainActivity::class.java)
        }

        val shoppingIntent = try {
            Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("shortcut_action", "shopping")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        } catch (_: Exception) {
            Intent(context, MainActivity::class.java)
        }

        provideContent {
            GlanceTheme {
                FoodRadarWidgetContent(
                    context = context,
                    state = state,
                    expiringIntent = expiringIntent,
                    shoppingIntent = shoppingIntent
                )
            }
        }
    }

    private suspend fun loadWidgetData(context: Context): WidgetLoadResult =
        withContext(Dispatchers.IO) {
            try {
                val db = AppDatabase.getDatabase(context)
                val now = System.currentTimeMillis()
                val fridgeItems = db.fridgeItemDao().getAllFridgeItemsSync()

                // FIX: Einheitliche Kalendertag-Logik wie in der App – Überfällig (< 0 Tage) und Bald fällig (0..2 Tage) getrennt zählen
                val activeWithExpiry = fridgeItems.filter { item ->
                    !item.isDeleted && item.quantity > 0.0 && item.expiryDate != null
                }
                val expiredItems = activeWithExpiry
                    .filter { ExpiryDateHelper.isExpired(it.expiryDate!!, now) }
                    .sortedBy { it.expiryDate ?: Long.MAX_VALUE }
                val expiringSoon = activeWithExpiry
                    .filter { ExpiryDateHelper.isExpiringSoon(it.expiryDate!!, 3, now) }
                    .sortedBy { it.expiryDate ?: Long.MAX_VALUE }

                val openShoppingCount = db.shoppingListDao().getAllShoppingItems().first().count { !it.isChecked }
                val urgentNames = (expiredItems + expiringSoon).take(3).map { it.name }

                WidgetLoadResult.Loaded(
                    expiringCount = expiringSoon.size,
                    expiredCount = expiredItems.size,
                    expiringNames = urgentNames,
                    openShoppingCount = openShoppingCount
                )
            } catch (e: Exception) {
                Log.e("FoodRadarWidget", "Fehler beim Laden der Widget-Daten", e)
                WidgetLoadResult.Error
            }
        }

    @Composable
    private fun FoodRadarWidgetContent(
        context: Context,
        state: WidgetLoadResult,
        expiringIntent: Intent,
        shoppingIntent: Intent
    ) {
        val primaryText = GlanceTheme.colors.onSurface
        val secondaryText = GlanceTheme.colors.onSurfaceVariant
        val accentGreen = GlanceTheme.colors.primary
        val accentOrange = GlanceTheme.colors.error

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(12.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_brand_title),
                    style = TextStyle(
                        color = accentGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity(expiringIntent))
                )
                if (state is WidgetLoadResult.Loaded) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = context.getString(R.string.widget_list_count, state.openShoppingCount),
                        style = TextStyle(
                            color = if (state.openShoppingCount > 0) accentGreen else secondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = GlanceModifier.clickable(actionStartActivity(shoppingIntent))
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(6.dp))

            when (state) {
                is WidgetLoadResult.Error -> {
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(actionStartActivity(expiringIntent))
                    ) {
                        Text(
                            text = context.getString(R.string.widget_error_title),
                            style = TextStyle(
                                color = accentOrange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = context.getString(R.string.widget_error_hint),
                            style = TextStyle(
                                color = secondaryText,
                                fontSize = 11.sp
                            )
                        )
                    }
                }

                is WidgetLoadResult.Loaded -> {
                    if (state.expiredCount == 0 && state.expiringCount == 0 && state.openShoppingCount == 0) {
                        Text(
                            text = context.getString(R.string.widget_all_fresh_list_empty),
                            style = TextStyle(color = secondaryText, fontSize = 13.sp),
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .clickable(actionStartActivity(expiringIntent))
                        )
                    } else {
                        Column(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .clickable(actionStartActivity(expiringIntent))
                        ) {
                            if (state.expiredCount > 0) {
                                Text(
                                    text = context.getString(R.string.widget_expired_count, state.expiredCount),
                                    style = TextStyle(
                                        color = accentOrange,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            val headerText = if (state.expiringCount == 0) {
                                context.getString(R.string.widget_expiring_zero)
                            } else {
                                context.getString(R.string.widget_expiring_count, state.expiringCount)
                            }
                            if (state.expiredCount == 0 || state.expiringCount > 0) {
                                Text(
                                    text = headerText,
                                    style = TextStyle(
                                        color = if (state.expiringCount > 0) accentOrange else secondaryText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            if (state.expiringNames.isEmpty()) {
                                Text(
                                    text = context.getString(R.string.widget_all_fresh),
                                    style = TextStyle(color = secondaryText, fontSize = 12.sp)
                                )
                            } else {
                                state.expiringNames.forEach { name ->
                                    Text(
                                        text = "• $name",
                                        style = TextStyle(color = primaryText, fontSize = 12.sp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
