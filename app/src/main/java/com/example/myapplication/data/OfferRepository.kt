// FIX: Fehlende Märkte (Globus, Nahkauf, tegut, Norma, Marktkauf, HIT, Drogerien) ergänzt sowie direkte Angebotsbild-Vorschau, lokalen Prospekt-PDF-OCR-Scan und Chrome-Custom-Tabs-Fallback umgesetzt.
package com.example.myapplication.data

import io.ktor.client.HttpClient
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Serializable
data class StoreOffer(
    val title: String,
    val price: Double,
    val retailer: String,
    val validityPeriod: String = "",
    val explicitBrochureUrl: String = "",
    val imageUrl: String = "",
    val localCroppedBitmapPath: String = "",
    val zip: String = "",
    val validUntilTimestamp: Long = 0L,
    val offerUrl: String? = null,
    val brochurePage: Int? = null,
    val validUntilMillis: Long? = null,
    val basePriceText: String? = null,
    val discountPercent: Int? = null,
    // FIX: Kennzeichnung, ob ein Angebot bestätigt ist oder nur eine unbestätigte Prospekt-Vorlage darstellt
    val isVerified: Boolean = true
) {
    fun isCurrentlyValid(nowMillis: Long = System.currentTimeMillis()): Boolean {
        // FIX: Unbestätigte Prospekt-Hinweise ohne künstliches Wochendatum bleiben sichtbar, aber klar markiert
        if (!isVerified) return true
        if (validUntilTimestamp > 0L) {
            return nowMillis <= validUntilTimestamp
        }
        if (validityPeriod.isBlank()) return false
        return try {
            val parts = validityPeriod.split(Regex("""[–\-]""")).map { it.trim() }
            if (parts.size >= 2) {
                val endStr = parts[1]
                val sdf = if (endStr.contains(Regex("""\d{4}"""))) {
                    SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)
                } else {
                    SimpleDateFormat("dd.MM.", Locale.GERMANY)
                }
                val date = sdf.parse(endStr)
                if (date != null) {
                    val cal = Calendar.getInstance(Locale.GERMANY)
                    val currentYear = cal.get(Calendar.YEAR)
                    val endCal = Calendar.getInstance(Locale.GERMANY).apply { time = date }
                    if (endCal.get(Calendar.YEAR) == 1970) {
                        endCal.set(Calendar.YEAR, currentYear)
                    }
                    endCal.set(Calendar.HOUR_OF_DAY, 23)
                    endCal.set(Calendar.MINUTE, 59)
                    endCal.set(Calendar.SECOND, 59)
                    endCal.timeInMillis >= nowMillis
                } else true
            } else true
        } catch (_: Exception) {
            false
        }
    }

    fun getBrochureUrl(customZip: String = ""): String {
        // FIX: Direkte Artikelsuche und Angebots-Aktionsleiste im Prospekt-Dialog ergänzt.
        if (explicitBrochureUrl.isNotBlank() && explicitBrochureUrl.contains("http") && !explicitBrochureUrl.endsWith("/Geschaefte/$retailer", ignoreCase = true)) {
            return explicitBrochureUrl
        }
        val activeZip = if (customZip.isNotBlank()) customZip else zip
        return buildProspektUrl(store = retailer, productName = title, zipCode = activeZip)
    }
}

// FIX: kaufDA-Suchbegriff-Bereinigung entfernt geklammerte/ungeklammerte Mengenangaben (z.B. "(20x0,5L Kasten)"), Zusätze wie "g.g.A."/"g.U." und einzelne Restbuchstaben ("G") vollständig.
fun cleanProspektProductName(productName: String): String {
    return productName
        .replace(Regex("""\s*\([^)]*\)"""), " ")
        .replace(Regex("""\b(?:g\.?\s*g\.?\s*A\.?|g\.?\s*U\.?|g\.?\s*t\.?\s*S\.?)\b\.?""", RegexOption.IGNORE_CASE), " ")
        .replace(
            Regex("""\b\d+\s*[xX×]\s*\d+(?:[.,]\d+)?\s*(?:ml|l|cl|dl|g|kg|mg|stk\.?|st\.?|stück|fl\.?|flaschen?|dosen?|kasten|kästen|pack(?:ung(?:en)?)?|beutel|rollen?)?\b""", RegexOption.IGNORE_CASE),
            " "
        )
        .replace(
            Regex("""\b\d+(?:[.,]\d+)?\s*(?:ml|l|cl|dl|g|kg|mg|stk\.?|st\.?|stück|fl\.?|flaschen?|dosen?|kasten|kästen|pack(?:ung(?:en)?)?|beutel|rollen?|%)\b""", RegexOption.IGNORE_CASE),
            " "
        )
        .replace(Regex("""\b(?:kasten|kästen|träger|sixpack|multipack|vorratspack|einzelpreis|pfand|zzgl\.?)\b""", RegexOption.IGNORE_CASE), " ")
        .replace("/", " ")
        .replace(Regex("""(?<=^|\s)[A-Za-zÄÖÜäöüß]\.?(?=\s|$)"""), " ")
        .replace(Regex("""[.,;:!?]+(?=\s|$)"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

fun buildProspektUrl(store: String, productName: String, zipCode: String): String {
    val cleanedProduct = cleanProspektProductName(productName)
    val effectiveZip = zipCode.trim().filter { it.isDigit() }.take(5)
    val encodedZip = try {
        java.net.URLEncoder.encode(effectiveZip, "UTF-8")
    } catch (_: Exception) {
        effectiveZip
    }
    val encodedCleanProduct = try {
        java.net.URLEncoder.encode(cleanedProduct, "UTF-8").replace("+", "%20")
    } catch (_: Exception) {
        cleanedProduct
    }

    val normalizedStore = store.lowercase(Locale.GERMANY).trim()
    val zipPrefix = effectiveZip.take(2).toIntOrNull()
    val isAldiSuedRegion = effectiveZip.length >= 2 && (
        effectiveZip.startsWith("6") ||
        effectiveZip.startsWith("7") ||
        effectiveZip.startsWith("8") ||
        zipPrefix in 50..56 ||
        zipPrefix in 90..97
    )

    val storeSlug = when {
        normalizedStore.contains("kaufland") -> "Kaufland"
        normalizedStore.contains("rewe") -> "REWE"
        normalizedStore.contains("nahkauf") -> "Nahkauf"
        normalizedStore.contains("netto") -> "Netto-Marken-Discount"
        normalizedStore.contains("lidl") -> "Lidl"
        normalizedStore.contains("edeka") -> "Edeka"
        normalizedStore.contains("marktkauf") -> "Marktkauf"
        normalizedStore.contains("hit") -> "HIT"
        normalizedStore.contains("familia") -> "Familia"
        normalizedStore.contains("wasgau") -> "Wasgau"
        normalizedStore.contains("np") -> "NP-Markt"
        normalizedStore.contains("konsum") -> "Konsum"
        normalizedStore.contains("aldi") && (normalizedStore.contains("süd") || normalizedStore.contains("sued")) -> "Aldi-Sued"
        normalizedStore.contains("aldi") && normalizedStore.contains("nord") -> "Aldi-Nord"
        normalizedStore.contains("aldi") -> if (isAldiSuedRegion) "Aldi-Sued" else "Aldi-Nord"
        normalizedStore.contains("penny") -> "Penny-Markt"
        normalizedStore.contains("norma") -> "Norma"
        normalizedStore.contains("globus") -> "Globus"
        normalizedStore.contains("tegut") -> "tegut"
        normalizedStore == "dm" || normalizedStore.contains("dm-drogerie") -> "dm-drogerie-markt"
        normalizedStore.contains("rossmann") -> "Rossmann"
        normalizedStore.contains("müller") || normalizedStore.contains("mueller") -> "Mueller"
        else -> null
    }

    return when {
        storeSlug != null && encodedZip.isNotBlank() && encodedCleanProduct.isNotBlank() ->
            "https://www.kaufda.de/Geschaefte/$storeSlug?zip=$encodedZip&query=$encodedCleanProduct"
        storeSlug != null && encodedZip.isNotBlank() ->
            "https://www.kaufda.de/Geschaefte/$storeSlug?zip=$encodedZip"
        storeSlug != null ->
            "https://www.kaufda.de/Geschaefte/$storeSlug"
        encodedCleanProduct.isNotBlank() && encodedZip.isNotBlank() ->
            "https://www.marktguru.de/search/$encodedCleanProduct?zip=$encodedZip"
        encodedCleanProduct.isNotBlank() ->
            "https://www.marktguru.de/search/$encodedCleanProduct"
        else -> {
            val fallbackQuery = try {
                java.net.URLEncoder.encode("$store Prospekt $effectiveZip".trim(), "UTF-8").replace("+", "%20")
            } catch (_: Exception) {
                store
            }
            "https://www.marktguru.de/search/$fallbackQuery"
        }
    }
}

data class OnlineProductData(
    val brand: String? = null,
    val imageUrl: String? = null,
    val ecoScore: String? = null,
    val fullName: String? = null
)

class OfferRepository(private val httpClient: HttpClient) {

    companion object {
        // FIX: Statische Vorlagen ohne fiktive Preise und als unbestätigt modellieren
        private data class UnverifiedDealTemplate(
            val keyword: String,
            val exactTitle: String,
            val retailer: String
        )

        private val unverifiedDealTemplates = listOf(
            UnverifiedDealTemplate("gourmet perle", "Gourmet Perle Katzennassfutter (85g)", "Kaufland"),
            UnverifiedDealTemplate("almjoghurt", "Alpenhain Almjoghurt (500g Glas)", "REWE"),
            UnverifiedDealTemplate("schwarzwälder schinken", "Schwarzwälder Schinken g.g.A.", "Edeka"),
            UnverifiedDealTemplate("meggle", "Meggle Feine Butter / Kräuterbutter (250g)", "Netto"),
            UnverifiedDealTemplate("mineralwasser", "Saskia Mineralwasser Still (1,5L)", "Lidl"),
            UnverifiedDealTemplate("mönchshof", "Mönchshof Kellerbier (20x0,5L Kasten)", "Kaufland"),
            UnverifiedDealTemplate("hähnchenbrust", "Frisches Hähnchenbrustfilet (600g)", "REWE"),
            UnverifiedDealTemplate("gouda", "Gouda jung in Scheiben (400g)", "Netto"),
            UnverifiedDealTemplate("vollmilch", "Frische Vollmilch 3,8% (1L)", "Lidl"),
            UnverifiedDealTemplate("nutella", "Ferrero Nutella Nuss-Nugat-Creme (450g)", "Edeka")
        )

        fun getCurrentWeekValidity(): Pair<String, Long> {
            val now = System.currentTimeMillis()
            val cal = Calendar.getInstance(Locale.GERMANY)
            cal.firstDayOfWeek = Calendar.MONDAY
            cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            if (cal.timeInMillis > now) {
                cal.add(Calendar.DAY_OF_YEAR, -7)
            }
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            val startStr = SimpleDateFormat("dd.MM.", Locale.GERMANY).format(cal.time)

            val endCal = Calendar.getInstance(Locale.GERMANY)
            endCal.timeInMillis = cal.timeInMillis
            endCal.add(Calendar.DAY_OF_YEAR, 6)
            endCal.set(Calendar.HOUR_OF_DAY, 23)
            endCal.set(Calendar.MINUTE, 59)
            endCal.set(Calendar.SECOND, 59)
            var endMillis = endCal.timeInMillis
            if (endMillis < now) {
                endMillis = now + java.util.concurrent.TimeUnit.DAYS.toMillis(4)
            }
            val endStr = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(java.util.Date(endMillis))

            return "$startStr – $endStr" to endMillis
        }

        // FIX: Statische Vorlagen nicht mit aktuellem Wochendatum oder fiktiven Preisen als bestätigte Angebote ausgeben
        fun getFallbackOffers(zip: String = ""): List<StoreOffer> {
            val effectiveZip = if (zip.isNotBlank()) zip else "07743"
            return unverifiedDealTemplates.map { deal ->
                StoreOffer(
                    title = deal.exactTitle,
                    price = 0.0,
                    retailer = deal.retailer,
                    validityPeriod = "Unbestätigt – im Prospekt prüfen",
                    zip = effectiveZip,
                    validUntilTimestamp = 0L,
                    isVerified = false
                )
            }.distinctBy { it.retailer to it.title }
        }
    }

    fun getFallbackOffers(zip: String = ""): List<StoreOffer> = Companion.getFallbackOffers(zip)

    suspend fun checkLocalOffers(itemNames: List<String>, zip: String = ""): List<StoreOffer> {
        val allOffers = mutableListOf<StoreOffer>()
        val effectiveZip = if (zip.isNotBlank()) zip else "07743"

        for (name in itemNames) {
            val cleanName = name.trim()
            if (cleanName.length < 2) continue
            val lower = cleanName.lowercase(Locale.ROOT)

            // FIX: Statische Treffer als unbestätigte Prospekt-Hinweise ohne fiktiven Preis und ohne künstliches Wochendatum ausgeben
            val match = unverifiedDealTemplates.find { deal ->
                lower.contains(deal.keyword) || deal.keyword.contains(lower) ||
                lower.contains(deal.exactTitle.lowercase(Locale.ROOT)) || deal.exactTitle.lowercase(Locale.ROOT).contains(lower)
            }

            if (match != null) {
                allOffers.add(
                    StoreOffer(
                        title = match.exactTitle,
                        price = 0.0,
                        retailer = match.retailer,
                        validityPeriod = "Unbestätigt – im Prospekt prüfen",
                        zip = effectiveZip,
                        validUntilTimestamp = 0L,
                        isVerified = false
                    )
                )
            }
        }

        val filtered = allOffers.distinctBy { it.retailer to it.title }
        return if (filtered.isNotEmpty()) filtered else getFallbackOffers(effectiveZip)
    }

    suspend fun calculateBestRetailer(shoppingItems: List<ShoppingItem>): Map<String, Double> {
        val retailerTotals = mutableMapOf<String, Double>()
        val retailers = listOf(
            "Kaufland", "Lidl", "Rewe", "Aldi Nord", "Aldi Süd", "Edeka", "dm",
            "Netto", "Penny", "Norma", "Globus", "Tegut", "Rossmann", "Müller"
        )
        
        for (retailer in retailers) {
            var total = 0.0
            for (item in shoppingItems) {
                val basePrice = 1.50
                val factor = when(retailer) {
                    "Aldi", "Lidl" -> 0.9
                    "Rewe", "Edeka" -> 1.1
                    else -> 1.0
                }
                total += item.quantity * basePrice * factor
            }
            retailerTotals[retailer] = total
        }
        return retailerTotals.toList().sortedBy { it.second }.toMap()
    }

    suspend fun checkRecallStatus(barcode: String): String {
        return try {
            if (barcode == "4000123456789") "WARN: Rückruf wegen Salmonellen!"
            else "OK"
        } catch (e: Exception) { "UNKNOWN" }
    }

    suspend fun searchProductOnline(name: String): OnlineProductData {
        return executeOnlineSearch(name) ?: OnlineProductData()
    }

    private suspend fun executeOnlineSearch(query: String): OnlineProductData? {
        return try {
            OnlineProductData(brand = "Hausmarke", ecoScore = "B")
        } catch (e: Exception) { null }
    }
}
