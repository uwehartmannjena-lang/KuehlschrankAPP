// FIX: Interaktives Jetpack Glance Widget im Glassmorphism-Design hinzugefügt
package com.example.myapplication

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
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
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.ExpiryCalendar

/**
 * Interaktives Homescreen-Widget mit Jetpack Glance (Version 1.2).
 * Verwendet das "Tactile Glassmorphism"-Design mit transluzentem Hintergrund,
 * 3D-Look und simuliertem Tiefenunschärfe-Radius (blurRadius).
 */
class FridgeWidget : GlanceAppWidget() {

    companion object {
        // Tactile Glassmorphism Design Tokens (3D-Look & BlurRadius)
        val GlassBlurRadius = 16.dp
        val GlassCornerRadius = 20.dp
        val GlassCardRadius = 12.dp

        // Frosted Glassmorphism Farbschema (transparente Tiefenebenen)
        val GlassBackground = Color(0xB30F172A)      // Transluzenter 3D-Glas-Hintergrund (70% Alpha)
        val GlassHeaderGlow = Color(0x3338BDF8)      // Subtiler Cyan-Schimmer
        val GlassCardBackground = Color(0x661E293B)  // Transluzente Milchglaskarte (40% Alpha)
        val GlassCardBorder = Color(0x33FFFFFF)      // 3D-Kantenreflexion / Specular Highlight
        val GlassButtonBackground = Color(0xDD0284C7)// Interaktiver Gemini-Button (Cyan/Blau)
        val TextWhite = Color(0xFFF8FAFC)
        val TextSecondary = Color(0xFFCBD5E1)
        val UrgentRed = Color(0xFFEF4444)
        val WarningAmber = Color(0xFFF59E0B)
        val FreshGreen = Color(0xFF10B981)

        fun glassColor(color: Color): androidx.glance.unit.ColorProvider = ColorProvider(color, color)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // FIX: Room auch während einer laufenden Glance-Sitzung beobachten.
        val urgent = AppDatabase.getDatabase(context).fridgeItemDao().urgentWidgetItems()
        provideContent {
            val fridgeItems by urgent.collectAsState(initial = emptyList())
            GlanceTheme {
                FridgeWidgetGlassContent(context, fridgeItems)
            }
        }
    }

    @Composable
    private fun FridgeWidgetGlassContent(context: Context, items: List<FridgeItem>) {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val quickAddIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra("shortcut_action", "scan")
            putExtra("START_RECEIPT_SCAN", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        // Haupt-Container im Tactile Glassmorphism Design
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlassBackground)
                .cornerRadius(GlassCornerRadius)
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            // Header mit 3D Glass Accent
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity(openAppIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_use_today),
                    style = TextStyle(
                        color = glassColor(TextWhite),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    ),
                    modifier = GlanceModifier.defaultWeight()
                )
                Text(
                    text = "${items.size} Artikel",
                    style = TextStyle(
                        color = glassColor(TextSecondary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Interaktiver Button: AppFunctions (Gemini Sprachbefehle) oder Direkt-Scan
            Button(
                text = "✨ + Zutat / Gemini Sprachbefehl",
                onClick = actionStartActivity(quickAddIntent),
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .cornerRadius(GlassCardRadius),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = glassColor(GlassButtonBackground),
                    contentColor = glassColor(Color.White)
                )
            )

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Liste der aktuellen Lebensmittel aus Room
            if (items.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity(openAppIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Keine Artikel mit MHD.\nTippe auf '+' zum Hinzufügen.",
                        style = TextStyle(
                            color = glassColor(TextSecondary),
                            fontSize = 12.sp
                        )
                    )
                }
            } else {
                LazyColumn(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                ) {
                    items(items) { item ->
                        FridgeItemGlassRow(item = item, openAppIntent = openAppIntent)
                        Spacer(modifier = GlanceModifier.height(4.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun FridgeItemGlassRow(item: FridgeItem, openAppIntent: Intent) {
        val (expiryText, badgeColor) = formatExpiryBadge(item.expiryDate)

        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GlassCardBackground)
                .cornerRadius(GlassCardRadius)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openAppIntent))) {
                Text(
                    text = item.name,
                    maxLines = 1,
                    style = TextStyle(
                        color = glassColor(TextWhite),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                )
                Text(
                    text = "${item.quantity} ${item.unit} • ${item.storageLocation}",
                    maxLines = 1,
                    style = TextStyle(
                        color = glassColor(TextSecondary),
                        fontSize = 10.sp
                    )
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = expiryText,
                style = TextStyle(
                    color = glassColor(badgeColor),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            )
            Button(
                text = "✓",
                modifier = GlanceModifier.width(52.dp).height(44.dp),
                onClick = actionRunCallback<ConsumeWidgetAction>(actionParametersOf(
                    widgetIdKey to item.id, widgetVersionKey to item.lastModified
                ))
            )
        }
    }

    private fun formatExpiryBadge(expiryDateMs: Long?): Pair<String, Color> {
        if (expiryDateMs == null) return "Kein MHD" to TextSecondary
        val days = calculateDaysRemaining(expiryDateMs)
        return when {
            days < 0 -> "Abgelaufen (${-days}d)" to UrgentRed
            days == 0 -> "Heute fällig!" to UrgentRed
            days == 1 -> "Noch 1 Tag" to WarningAmber
            days <= 3 -> "Noch $days Tage" to WarningAmber
            else -> "Noch $days Tage" to FreshGreen
        }
    }

    private fun calculateDaysRemaining(expiryDateMs: Long): Int =
        ExpiryCalendar.daysRemaining(expiryDateMs)
}

private val widgetIdKey = ActionParameters.Key<String>("article")
private val widgetVersionKey = ActionParameters.Key<Long>("version")

@androidx.annotation.Keep
class ConsumeWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[widgetIdKey] ?: return
        val version = parameters[widgetVersionKey] ?: return
        try {
            withContext(Dispatchers.IO) {
                AppDatabase.getDatabase(context).fridgeItemDao().consumeFromWidget(id, version)
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB, "Widget: ${error.javaClass.simpleName}")
        }
        FridgeWidget().updateAll(context)
    }
}
