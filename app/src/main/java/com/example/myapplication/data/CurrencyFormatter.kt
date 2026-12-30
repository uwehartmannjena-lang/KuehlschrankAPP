// FIX: P0 OOM-Crash, Bitmap-Recycle, Locale.ROOT, Widget-Timeout/RemoteViews, Atomares Auto-Backup und CurrencyFormatter behoben.
package com.example.myapplication.data

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object CurrencyFormatter {

    fun formatPrice(amount: Double, locale: Locale = Locale.getDefault()): String {
        return try {
            val formatter = NumberFormat.getCurrencyInstance(locale)
            formatter.format(amount)
        } catch (_: Exception) {
            val symbol = try { Currency.getInstance(locale).symbol } catch (_: Exception) { "€" }
            String.format(locale, "%.2f %s", amount, symbol)
        }
    }

    fun formatPriceWithSymbol(amount: Double, currencySymbolOverride: String? = null, locale: Locale = Locale.getDefault()): String {
        if (!currencySymbolOverride.isNullOrBlank() && currencySymbolOverride != "AUTO") {
            val numberStr = String.format(locale, "%.2f", amount)
            return "$numberStr $currencySymbolOverride"
        }
        return formatPrice(amount, locale)
    }

    fun formatQuantity(quantity: Double): String {
        val rounded = kotlin.math.round(quantity * 100.0) / 100.0
        return if (kotlin.math.abs(rounded - rounded.toLong()) < 0.0001) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.GERMANY, "%.2f", rounded)
                .trimEnd('0')
                .trimEnd(',')
                .trimEnd('.')
        }
    }
}
