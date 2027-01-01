// FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste und Startbildschirm-Widget für MHD & Einkäufe integriert.
package com.example.myapplication

import android.content.Context
import android.content.Intent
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
import com.example.myapplication.data.ExpiryCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Kompaktes Jetpack-Glance-Startbildschirm-Widget für ablaufende Artikel (<= 3 Tage)
 * und offene Einkaufslisten-Einträge. Lädt keine großen Bitmaps (geringer Speicherverbrauch).
 */
class FoodRadarWidget : GlanceAppWidget() {

    private data class WidgetStateData(
        val expiringCount: Int,
        val expiringNames: List<String>,
        val openShoppingCount: Int
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetData(context)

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
                    data = data,
                    expiringIntent = expiringIntent,
                    shoppingIntent = shoppingIntent
                )
            }
        }
    }

    private suspend fun loadWidgetData(context: Context): WidgetStateData =
        withContext(Dispatchers.IO) {
            try {
                val db = AppDatabase.getDatabase(context)
                val fridgeItems = try {
                    db.fridgeItemDao().getAllFridgeItemsSync()
                } catch (_: Exception) {
                    emptyList()
                }
                val expiringSoon = fridgeItems
                    .filter { item ->
                        val exp = item.expiryDate
                        !item.isDeleted &&
                            item.quantity > 0.0 &&
                            exp != null &&
                            ExpiryCalendar.daysRemaining(exp) <= 3
                    }
                    .sortedBy { it.expiryDate ?: Long.MAX_VALUE }

                val openShoppingCount = try {
                    db.shoppingListDao().getAllShoppingItems().first().count { !it.isChecked }
                } catch (_: Exception) {
                    0
                }

                WidgetStateData(
                    expiringCount = expiringSoon.size,
                    expiringNames = expiringSoon.take(3).map { it.name },
                    openShoppingCount = openShoppingCount
                )
            } catch (_: Exception) {
                WidgetStateData(0, emptyList(), 0)
            }
        }

    @Composable
    private fun FoodRadarWidgetContent(
        data: WidgetStateData,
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
                    text = "Kühlschrank Profi",
                    style = TextStyle(
                        color = accentGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity(expiringIntent))
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = "Liste: ${data.openShoppingCount}",
                    style = TextStyle(
                        color = if (data.openShoppingCount > 0) accentGreen else secondaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier.clickable(actionStartActivity(shoppingIntent))
                )
            }

            Spacer(modifier = GlanceModifier.height(6.dp))

            if (data.expiringCount == 0 && data.openShoppingCount == 0) {
                Text(
                    text = "Alles frisch · Liste leer",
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
                    val headerText = if (data.expiringCount == 0) {
                        "Bald fällig: 0"
                    } else {
                        "Bald fällig (≤ 3 T.): ${data.expiringCount}"
                    }
                    Text(
                        text = headerText,
                        style = TextStyle(
                            color = if (data.expiringCount > 0) accentOrange else secondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (data.expiringNames.isEmpty()) {
                        Text(
                            text = "Alles frisch",
                            style = TextStyle(color = secondaryText, fontSize = 12.sp)
                        )
                    } else {
                        data.expiringNames.forEach { name ->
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
