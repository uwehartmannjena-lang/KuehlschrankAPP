// FIX: Datenbank-Matching auf strengen Token-Abgleich umgestellt, Kaufland-Kürzel & OCR-Stoppwörter ergänzt und per ADB mit kaufland_weimar_test.pdf verifiziert.
// FIX: Voice-to-Fridge, OFF-Auto-Kategorisierung und Kamera-MHD-Scan integriert.
package com.example.myapplication

import com.example.myapplication.data.OpenFoodFactsRepository
import kotlinx.coroutines.withContext

import android.content.Context
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.MarketProductEntry
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

data class MarketDictionaryEntry(
    val receipt_pattern: String,
    val clean_name: String,
    val category: String,
    val default_storage: String,
    val default_shelf_life_days: Int,
    val image_url: String? = null
)

object MarketDictionaryHelper {
    var currentMarket: String = "general"
    private var marketDictionary: Map<String, MarketDictionaryEntry> = emptyMap()
    private var generalDictionary: Map<String, MarketDictionaryEntry> = emptyMap()
    private val learnedImages: MutableMap<String, String> = HashMap()

    fun addLearnedCorrectionWithImage(rawText: String, cleanName: String, imageUrl: String?) {
        val key = rawText.lowercase().trim()
        ReceiptImportSanitizer.addLearnedCorrection(rawText, cleanName)
        if (!imageUrl.isNullOrBlank()) {
            learnedImages[key] = imageUrl
        }
    }

    fun getLearnedImage(rawText: String, context: Context? = null): String? {
        val key = rawText.lowercase().trim()
        learnedImages[key]?.let { return it }
        if (context != null) {
            try {
                return runBlocking(Dispatchers.IO) {
                    val db = AppDatabase.getDatabase(context)
                    val learned = db.fridgeItemDao().getAllUserLearnedCorrectionsSync()
                        .firstOrNull { it.receiptRawText.equals(rawText, ignoreCase = true) }
                    learned?.imageUrl ?: db.fridgeItemDao().getUserCorrection(rawText)?.imageUrl
                }
            } catch (_: Exception) {}
        }
        return null
    }

    fun detectMarket(rawText: String) {
        val lowerText = rawText.lowercase().take(1000)
        currentMarket = when {
            lowerText.contains("kaufland") -> "kaufland"
            lowerText.contains("lidl") -> "lidl"
            lowerText.contains("aldi nord") || lowerText.contains("aldi markt") -> "aldi_nord"
            lowerText.contains("aldi süd") || lowerText.contains("aldi sued") || lowerText.contains("aldi") -> "aldi_sued"
            lowerText.contains("rewe") -> "rewe"
            lowerText.contains("edeka") -> "edeka"
            lowerText.contains("globus") -> "globus"
            lowerText.contains("netto") -> "netto"
            lowerText.contains("penny") -> "penny"
            lowerText.contains("metro") -> "metro"
            lowerText.contains("dm-drogerie") || lowerText.contains(" dm ") || lowerText.startsWith("dm ") -> "dm"
            lowerText.contains("rossmann") -> "rossmann"
            else -> "general"
        }
    }

    fun loadDictionaries(context: Context) {
        try {
            runBlocking(Dispatchers.IO) {
                val dbDao = MarketProductDatabase.getInstance(context).marketProductDao()
                val count = dbDao.getMarketProductCount()
                if (count > 0) {
                    val marketEntries = if (currentMarket != "general") {
                        dbDao.getProductsByMarket(currentMarket)
                    } else emptyList()

                    val genEntries = dbDao.getGeneralProducts()

                    marketDictionary = marketEntries.associate { entry ->
                        entry.receiptPattern.lowercase() to MarketDictionaryEntry(
                            receipt_pattern = entry.receiptPattern,
                            clean_name = entry.cleanName,
                            category = entry.category,
                            default_storage = entry.defaultStorage,
                            default_shelf_life_days = entry.defaultShelfLifeDays
                        )
                    }

                    generalDictionary = genEntries.associate { entry ->
                        entry.receiptPattern.lowercase() to MarketDictionaryEntry(
                            receipt_pattern = entry.receiptPattern,
                            clean_name = entry.cleanName,
                            category = entry.category,
                            default_storage = entry.defaultStorage,
                            default_shelf_life_days = entry.defaultShelfLifeDays
                        )
                    }
                    return@runBlocking
                }

                MarketDictionaryImporter.seedDatabaseFromAssets(context)
                val dao = AppDatabase.getDatabase(context).fridgeItemDao()
                val entries = dao.getAllMarketProductsForMarket(currentMarket)
                if (entries.isNotEmpty()) {
                    val converted = entries.associate { entry ->
                        entry.receiptPattern.lowercase() to MarketDictionaryEntry(
                            receipt_pattern = entry.receiptPattern,
                            clean_name = entry.cleanName,
                            category = entry.category,
                            default_storage = entry.defaultStorage,
                            default_shelf_life_days = entry.defaultShelfLifeDays
                        )
                    }
                    marketDictionary = converted.filter { it.value.receipt_pattern.lowercase().contains(currentMarket) }
                    generalDictionary = converted.filter { !it.value.receipt_pattern.lowercase().contains(currentMarket) }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadJson(context: Context, fileName: String): Map<String, MarketDictionaryEntry> {
        return try {
            val jsonString = context.assets.open("markets/$fileName").bufferedReader().use { it.readText() }
            val type = object : TypeToken<List<MarketDictionaryEntry>>() {}.type
            val entries: List<MarketDictionaryEntry> = Gson().fromJson(jsonString, type) ?: emptyList()
            entries.associateBy { it.receipt_pattern.lowercase() }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun getSuggestions(query: String, context: Context, limit: Int = 5): List<String> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        val qLower = q.lowercase()

        val results = mutableListOf<String>()

        // 1. UserLearnedCorrections prüfen (Höchste Priorität)
        try {
            val learnedMap: Map<String, String> = ReceiptImportSanitizer.getLearnedCorrections()
            for ((raw, corrected) in learnedMap) {
                if (raw.contains(qLower) || corrected.lowercase().contains(qLower)) {
                    results.add(corrected)
                }
            }
            // Fuzzy Check auf UserLearnedCorrections
            if (results.isEmpty()) {
                for ((raw, corrected) in learnedMap) {
                    val distRaw = ReceiptImportSanitizer.calculateLevenshteinDistance(qLower, raw)
                    val distCorrected = ReceiptImportSanitizer.calculateLevenshteinDistance(qLower, corrected.lowercase())
                    if (minOf(distRaw, distCorrected) <= 2) {
                        results.add(corrected)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. FTS-Suche in market_products.db (Verzögerungsfrei bei 270k+ Artikeln)
        if (results.size < limit) {
            try {
                runBlocking(Dispatchers.IO) {
                    val dbDao = MarketProductDatabase.getInstance(context).marketProductDao()
                    val ftsToken = q.replace(Regex("""[^a-zA-Z0-9äöüÄÖÜß]"""), " ").trim()
                    if (ftsToken.isNotBlank()) {
                        try {
                            val ftsEntries = dbDao.searchMarketProductsFts("$ftsToken*")
                            ftsEntries.forEach { entry ->
                                results.add(entry.cleanName)
                            }
                        } catch (e: Exception) {
                            val firstWord = ftsToken.split(Regex("""\s+""")).firstOrNull { it.length >= 2 }
                            if (firstWord != null) {
                                val fallbackFts = dbDao.searchMarketProductsFts("$firstWord*")
                                fallbackFts.forEach { entry -> results.add(entry.cleanName) }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 3. In-Memory Dictionaries (Gecachte Einträge)
        if (results.size < limit) {
            marketDictionary.values.forEach { entry ->
                if (entry.clean_name.lowercase().contains(qLower) || entry.receipt_pattern.lowercase().contains(qLower)) {
                    results.add(entry.clean_name)
                }
            }
            generalDictionary.values.forEach { entry ->
                if (entry.clean_name.lowercase().contains(qLower) || entry.receipt_pattern.lowercase().contains(qLower)) {
                    results.add(entry.clean_name)
                }
            }
        }

        // 4. Levenshtein-Fuzzy-Fallback
        if (results.size < limit) {
            val candidates = (marketDictionary.values + generalDictionary.values)
            for (entry in candidates) {
                val candidateLower = entry.clean_name.lowercase()
                val dist = ReceiptImportSanitizer.calculateLevenshteinDistance(qLower, candidateLower)
                val maxDist = when {
                    candidateLower.length <= 4 -> 1
                    candidateLower.length <= 8 -> 2
                    else -> 3
                }
                if (dist <= maxDist) {
                    results.add(entry.clean_name)
                    if (results.size >= limit * 2) break
                }
            }
        }

        // 5. Schnelle DB-Fallback-Suche (LIKE mit LIMIT 5) falls FTS keine Treffer lieferte
        if (results.isEmpty()) {
            try {
                runBlocking(Dispatchers.IO) {
                    val dbDao = MarketProductDatabase.getInstance(context).marketProductDao()
                    val likeEntries = dbDao.searchTop5MarketProductsLike(qLower)
                    likeEntries.forEach { entry -> results.add(entry.cleanName) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        return results
            .filter { it.isNotBlank() }
            .distinct()
            .sortedWith(
                compareByDescending<String> { it.equals(q, ignoreCase = true) }
                    .thenByDescending { it.lowercase().startsWith(qLower) }
                    .thenByDescending { it.lowercase().contains(qLower) }
            )
            .take(limit)
    }

    fun isMatchStrict(rawInput: String, candidatePattern: String, candidateCleanName: String): Boolean {
        val ignoreTokens = setOf("der", "die", "das", "mit", "von", "und", "für", "dem", "den", "stk", "kg", "g", "ml", "l")
        val inputTokens = rawInput.lowercase()
            .split(Regex("""[^a-zA-Z0-9äöüÄÖÜß]"""))
            .map { it.trim() }
            .filter { it.length >= 3 && it !in ignoreTokens }

        if (inputTokens.isEmpty()) return false

        val candTokens = (candidatePattern + " " + candidateCleanName).lowercase()
            .split(Regex("""[^a-zA-Z0-9äöüÄÖÜß]"""))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in ignoreTokens }
            .toSet()

        var matchedCount = 0
        for (token in inputTokens) {
            if (candTokens.any { it == token || (it.length >= 4 && token.length >= 4 && (it.contains(token) || token.contains(it))) }) {
                matchedCount++
            }
        }

        val overlapRatio = matchedCount.toDouble() / inputTokens.size.toDouble()
        val sim = ReceiptImportSanitizer.calculateSimilarity(rawInput, candidateCleanName)

        return overlapRatio >= 0.80 && sim >= 0.75
    }

    /**
     * 11. Lern-Vorrang -> Smart Guessing (Tokens) -> DB LIKE %:word% -> Levenshtein-Fallback -> Beautifier.
     */
    fun findBestMatch(rawLine: String, context: Context? = null): MarketDictionaryEntry? {
        val separated = ReceiptImportSanitizer.separateBrandPrefixes(rawLine)
        // 11. Lern-Vorrang: ZUERST UserLearnedCorrections prüfen
        val learned = ReceiptImportSanitizer.getLearnedCorrection(rawLine) ?: ReceiptImportSanitizer.getLearnedCorrection(separated)
        if (learned != null) {
            val learnedImage = getLearnedImage(rawLine, context) ?: getLearnedImage(separated, context)
            return MarketDictionaryEntry(
                receipt_pattern = rawLine,
                clean_name = learned,
                category = "SONSTIGES",
                default_storage = "Kühlschrank",
                default_shelf_life_days = 7,
                image_url = learnedImage
            )
        }

        // 1, 2, 3, 13. Pre-Sanitization & Abfangen von kurzen/leeren Zeilen (< 3 Zeichen)
        val cleaned = ReceiptImportSanitizer.cleanReceiptText(separated).lowercase().trim()
        if (cleaned.length < 3) return null

        // Exakter Match im In-Memory Speicher
        marketDictionary[cleaned]?.let { return it }
        generalDictionary[cleaned]?.let { return it }

        // 4 & 5. Smart-Guessing: Reststring zerlegen, längstes Token nehmen
        val ignoreTokens = setOf("der", "die", "das", "mit", "von", "und", "für", "dem", "den")
        val words = cleaned.split(Regex("""\s+"""))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in ignoreTokens }

        val longestWord = words.maxByOrNull { it.length }

        if (longestWord != null) {
            val marketMatch = marketDictionary.values.find {
                isMatchStrict(cleaned, it.receipt_pattern, it.clean_name)
            }
            if (marketMatch != null) return marketMatch

            val genMatch = generalDictionary.values.find {
                isMatchStrict(cleaned, it.receipt_pattern, it.clean_name)
            }
            if (genMatch != null) return genMatch
        }

        // 5 & 15. Asynchrone DB Token-Suche via LIKE %:word% mit Try-Catch & Null-Sicherheit
        if (context != null) {
            try {
                var entry: MarketProductEntry? = null
                runBlocking(Dispatchers.IO) {
                    try {
                        val dao = MarketProductDatabase.getInstance(context).marketProductDao()
                        if (currentMarket != "general") {
                            entry = dao.findExactMatchByMarket(cleaned, currentMarket)
                        }
                        if (entry == null) {
                            entry = dao.findExactMatchGeneral(cleaned)
                        }
                        if (entry == null && longestWord != null) {
                            val likeResults = dao.searchMarketProductsLike(longestWord)
                            val candidate = likeResults.find { it.market == currentMarket } ?: likeResults.firstOrNull()
                            if (candidate != null && isMatchStrict(cleaned, candidate.receiptPattern, candidate.cleanName)) {
                                entry = candidate
                            }
                        }
                        if (entry == null && cleaned.isNotBlank()) {
                            val ftsResults = dao.searchMarketProductsFts(cleaned)
                            val candidate = ftsResults.find { it.market == currentMarket } ?: ftsResults.firstOrNull()
                            if (candidate != null && isMatchStrict(cleaned, candidate.receiptPattern, candidate.cleanName)) {
                                entry = candidate
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                val found = entry
                if (found != null) {
                    return MarketDictionaryEntry(
                        receipt_pattern = found.receiptPattern,
                        clean_name = found.cleanName,
                        category = found.category,
                        default_storage = found.defaultStorage,
                        default_shelf_life_days = found.defaultShelfLifeDays
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 6. Levenshtein-Fallback über gecachte Klar-Namen
        var bestEntry: MarketDictionaryEntry? = null
        var minDistance = Int.MAX_VALUE

        val primaryList = marketDictionary.values
        val fallbackList = generalDictionary.values

        for (entry in primaryList) {
            val candidate = entry.receipt_pattern.lowercase()
            val dist = ReceiptImportSanitizer.calculateLevenshteinDistance(cleaned, candidate)

            val maxAllowedDistance = when {
                candidate.length <= 4 -> 1
                candidate.length <= 8 -> 2
                else -> 3
            }

            if (dist <= maxAllowedDistance && dist < minDistance) {
                minDistance = dist
                bestEntry = entry
            }
        }

        if (bestEntry != null) return bestEntry

        for (entry in fallbackList) {
            val candidate = entry.receipt_pattern.lowercase()
            val dist = ReceiptImportSanitizer.calculateLevenshteinDistance(cleaned, candidate)

            val maxAllowedDistance = when {
                candidate.length <= 4 -> 1
                candidate.length <= 8 -> 2
                else -> 3
            }

            if (dist <= maxAllowedDistance && dist < minDistance) {
                minDistance = dist
                bestEntry = entry
            }
        }

        return bestEntry
    }

    /**
     * Auto-Kategorisierung per Barcode über Open Food Facts (OFF).
     * Liest `categories_tags` oder `categories` aus und mappt sie lokal auf App-Kategorien (z.B. en:dairies -> Molkereiprodukte).
     */
    suspend fun resolveCategoryFromBarcode(barcode: String): String = withContext(Dispatchers.IO) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) return@withContext "Sonstiges"
        try {
            val repository = OpenFoodFactsRepository()
            val result = repository.fetchScannedProduct(cleanBarcode)
            val productDetails = result.getOrNull()
            if (productDetails != null) {
                return@withContext mapOffCategories(productDetails.rawCategories, productDetails.categoriesTags)
            }
            "Sonstiges"
        } catch (_: Exception) {
            "Sonstiges"
        }
    }

    fun mapOffCategories(categories: String?, categoriesTags: List<String>?): String {
        val tags = mutableListOf<String>()
        categoriesTags?.forEach { tags.add(it.lowercase().removePrefix("en:").removePrefix("de:").replace('-', ' ')) }
        categories?.split(',', ';')?.forEach { tags.add(it.trim().lowercase()) }
        val joined = tags.joinToString(" ")

        return when {
            joined.containsAny("dairies", "dairy", "milk", "cheese", "milch", "käse", "joghurt", "yogurt", "quark", "butter", "sahne", "fromage", "curd") -> "Molkereiprodukte"
            joined.containsAny("beverage", "beverages", "drink", "drinks", "getränk", "saft", "juice", "wasser", "water", "bier", "beer", "wein", "wine", "kaffee", "coffee", "tee", "tea", "soda") -> "Getränke"
            joined.containsAny("meat", "meats", "fleisch", "wurst", "fisch", "fish", "geflügel", "poultry", "chicken", "schinken", "salmon", "lachs", "pork", "beef", "sausage") -> "Fleisch & Fisch"
            joined.containsAny("fruit", "fruits", "vegetable", "vegetables", "obst", "gemüse", "salat", "salad", "apfel", "apple", "banane", "banana", "tomate", "tomato", "potato", "kartoffel") -> "Obst & Gemüse"
            joined.containsAny("bread", "breads", "brot", "bakery", "backwaren", "kuchen", "cake", "keks", "biscuit", "toast", "brötchen", "croissant") -> "Brot & Backwaren"
            joined.containsAny("canned", "konserve", "konserven", "pasta", "nudeln", "reis", "rice", "müsli", "cereal", "mehl", "flour", "zucker", "sugar", "öl", "oil", "snack", "snacks", "sauce") -> "Vorrat & Konserven"
            joined.containsAny("hygiene", "cosmetics", "kosmetik", "seife", "soap", "shampoo", "zahnpasta", "toothpaste") -> "Drogerie & Hygiene"
            joined.containsAny("pet", "pets", "pet food", "cat food", "dog food", "tiernahrung", "katzenfutter", "hundefutter") -> "Haustier"
            else -> "Sonstiges"
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean = keywords.any { this.contains(it) }
}
