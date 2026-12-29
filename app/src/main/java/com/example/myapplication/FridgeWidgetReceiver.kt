// FIX: Modernes, akkuschonendes Glance-Widget (Remote Compose Architektur) für ablaufende Artikel hinzugefügt.
package com.example.myapplication

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class FridgeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FridgeWidget()
}
