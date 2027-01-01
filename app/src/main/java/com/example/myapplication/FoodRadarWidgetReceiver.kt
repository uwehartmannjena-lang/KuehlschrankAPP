// FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste und Startbildschirm-Widget für MHD & Einkäufe integriert.
package com.example.myapplication

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class FoodRadarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FoodRadarWidget()
}
