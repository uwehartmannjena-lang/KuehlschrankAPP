package com.example.myapplication.data

// FIX: Fehlende 9-Sprachen-Übersetzungen (Ansichten, Filter, Menü, Plan, Statistik, Hilfe-FAQs, Onboarding, Einstellungen), sprachabhängige Währungsformatierung und Layout-Fixes umgesetzt.

import java.text.NumberFormat
import java.util.Locale

object CurrencyFormatter {

    fun formatPrice(amount: Double, locale: Locale = Locale.getDefault()): String {
        return try {
            val formatter = NumberFormat.getCurrencyInstance(locale)
            formatter.format(amount)
        } catch (_: Exception) {
            String.format(locale, "%.2f €", amount)
        }
    }

    fun formatPriceWithSymbol(amount: Double, currencySymbolOverride: String? = null, locale: Locale = Locale.getDefault()): String {
        if (!currencySymbolOverride.isNullOrBlank() && currencySymbolOverride != "AUTO") {
            val numberStr = String.format(locale, "%.2f", amount)
            return "$numberStr $currencySymbolOverride"
        }
        return formatPrice(amount, locale)
    }
}
