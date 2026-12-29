// FIX: kaufDA-Suchbegriff nutzt nun cleanProspektProductName statt ReceiptImportSanitizer, damit "(20x0,5L Kasten)" und "g.g.A." sauber entfernt werden.
// FIX: OfferLinkResolver mit 3-stufiger Direktlink-Kette, UTF-8-Suchbereinigung, Gültigkeits-Check, Cooldown/Try-Catch, Zuletzt-angesehen-Leiste und optimierten Angebotskarten in OffersScreen.kt eingebaut.
package com.example.myapplication.ui.offers

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.myapplication.data.StoreOffer
import com.example.myapplication.data.cleanProspektProductName
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object OfferLinkResolver {
    private var lastClickTimestamp = 0L
    private const val COOLDOWN_MS = 700L

    private const val RECENT_OFFERS_PREFS = "recent_offers_prefs"
    private const val KEY_RECENT_OFFERS = "key_recent_offers"

    fun resolveOfferUrl(context: Context, offer: StoreOffer, customZip: String = ""): String {
        // 1) Gültige direkte offerUrl (ausschließlich https://)
        val directUrl = offer.offerUrl ?: offer.explicitBrochureUrl
        if (!directUrl.isNullOrBlank() && directUrl.startsWith("https://", ignoreCase = true) && !directUrl.contains("placeholder", ignoreCase = true) && !directUrl.contains("dummy", ignoreCase = true)) {
            return directUrl
        }

        // 2) Automatische, bereinigte Produktsuche via kaufda.de
        val cleanName = cleanProspektProductName(offer.title)
        val encodedQuery = try {
            URLEncoder.encode(cleanName.ifBlank { offer.title }, StandardCharsets.UTF_8.toString()).replace("+", "%20")
        } catch (_: Exception) {
            offer.title
        }
        val zipParam = if (customZip.isNotBlank()) "?zip=$customZip" else ""
        if (encodedQuery.isNotBlank()) {
            return "https://www.kaufda.de/Angebote/$encodedQuery$zipParam"
        }

        // 3) Markt-Prospekt-Fallback
        val retailerLower = offer.retailer.lowercase()
        return when {
            retailerLower.contains("kaufland") -> "https://filiale.kaufland.de/angebote/uebersicht.html"
            retailerLower.contains("rewe") -> "https://www.rewe.de/angebote/"
            retailerLower.contains("lidl") -> "https://www.lidl.de/l/angebote"
            retailerLower.contains("netto") -> "https://www.netto-online.de/themen/angebote"
            retailerLower.contains("edeka") -> "https://www.edeka.de/angebote.jsp"
            retailerLower.contains("penny") -> "https://www.penny.de/angebote"
            else -> "https://www.marktguru.de/ip/supermaerkte-prospekte"
        }
    }

    fun openOffer(context: Context, offer: StoreOffer, customZip: String = "") {
        val now = System.currentTimeMillis()
        if (now - lastClickTimestamp < COOLDOWN_MS) return
        lastClickTimestamp = now

        val isValid = offer.validUntilMillis?.let { it >= now } ?: offer.isCurrentlyValid(now)
        if (!isValid) {
            Toast.makeText(context, "Dieser Deal ist abgelaufen. Suche aktuelle Alternative...", Toast.LENGTH_SHORT).show()
        }

        val url = resolveOfferUrl(context, offer, customZip)
        saveRecentOffer(context, offer)

        try {
            val uri = Uri.parse(url)
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "Keine geeignete App zum Öffnen des Links gefunden.", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(context, "Sicherheitsfehler beim Öffnen des Links.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Fehler beim Öffnen: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun saveRecentOffer(context: Context, offer: StoreOffer) {
        try {
            val prefs = context.getSharedPreferences(RECENT_OFFERS_PREFS, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_RECENT_OFFERS, "[]") ?: "[]"
            val type = object : com.google.gson.reflect.TypeToken<List<StoreOffer>>() {}.type
            val list: MutableList<StoreOffer> = com.google.gson.Gson().fromJson(json, type) ?: mutableListOf()
            list.removeAll { it.title.equals(offer.title, true) && it.retailer.equals(offer.retailer, true) }
            list.add(0, offer)
            val trimmed = list.take(10)
            prefs.edit().putString(KEY_RECENT_OFFERS, com.google.gson.Gson().toJson(trimmed)).apply()
        } catch (_: Exception) {}
    }

    fun getRecentOffers(context: Context): List<StoreOffer> {
        return try {
            val prefs = context.getSharedPreferences(RECENT_OFFERS_PREFS, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_RECENT_OFFERS, "[]") ?: "[]"
            val type = object : com.google.gson.reflect.TypeToken<List<StoreOffer>>() {}.type
            com.google.gson.Gson().fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
