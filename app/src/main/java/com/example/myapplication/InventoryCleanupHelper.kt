// FIX: Vorrats-Scan auf Dispatchers.IO/Default mit Prefix-Caching und Fortschritts-Callback beschleunigt sowie deutsche Adjektive/Zusätze (gebrüht, vorwiegend, festkochend, mild, classic) in Kleinschreibung belassen.
// FIX: Vorschaugestützte Vorrats-Bereinigung (Tippfehler/Title-Case inkl. Feinwaschmittel, Eisbergsalat, Grauburgunder, strenger Fuzzy-Abgleich, verlustfreier Duplikat-Merge und UserLearnedCorrection-Speicherung) sowie Eingabe-Normalisierung ergänzt.
package com.example.myapplication

import android.content.Context
import androidx.room.withTransaction
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.UserLearnedCorrection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class CleanupSuggestionConfidence {
    HIGH,
    FUZZY
}

data class NameCleanupSuggestion(
    val itemId: String,
    val originalName: String,
    val suggestedName: String,
    val storageLocation: String,
    val confidence: CleanupSuggestionConfidence,
    val isExactOrKnownTypo: Boolean
)

data class DuplicateMergeGroup(
    val groupKey: String,
    val targetName: String,
    val storageLocation: String,
    val unit: String,
    val itemIds: List<String>,
    val mergedQuantity: Int,
    val earliestExpiryDate: Long?,
    val bestPrice: Double,
    val mergedItem: FridgeItem
)

data class CleanupScanResult(
    val renameSuggestions: List<NameCleanupSuggestion>,
    val duplicateGroups: List<DuplicateMergeGroup>
)

data class CleanupApplySummary(
    val renamedCount: Int,
    val mergedDuplicatesCount: Int
)

object InventoryCleanupHelper {

    private val LOWERCASE_CONNECTORS = setOf(
        "und", "mit", "in", "im", "von", "vom", "der", "die", "das",
        "aus", "für", "ohne", "nach", "am", "an", "auf", "bei", "zu", "zum", "zur", "à"
    )

    private val LOWERCASE_DESCRIPTORS = setOf(
        "gebrüht", "geräuchert", "gekocht", "gegart", "gebraten", "gebacken", "getrocknet", "gefroren", "tiefgefroren",
        "geschnitten", "gerieben", "gewürfelt", "geschält", "entsteint", "entkernt", "gemahlen", "gehackt", "ganz", "halbiert",
        "vorwiegend", "festkochend", "mehligkochend", "mehlig", "kochend",
        "mild", "scharf", "pikant", "würzig", "herzhaft", "süß", "sauer", "herb", "fein", "grob", "zart", "knusprig", "cremig",
        "natur", "frisch", "jung", "alt", "reif", "roh", "pur", "klar", "trüb", "hell", "dunkel",
        "classic", "klassik", "light", "zero", "extra", "fettarm", "vollfett", "halbfett",
        "ungesüßt", "gezuckert", "ungesalzen", "gesalzen",
        "laktosefrei", "glutenfrei", "vegan", "vegetarisch", "alkoholfrei", "koffeinfrei", "entkoffeiniert",
        "spritzig", "still", "medium", "feinherb", "trocken", "halbtrocken", "lieblich", "kaltgepresst", "nativ"
    )

    private val LOWERCASE_UNITS = setOf(
        "g", "kg", "mg", "ml", "l", "cl", "dl", "stk", "stk.", "pkg", "pkg."
    )

    private val PRESERVED_TOKENS = mapOf(
        "xxl" to "XXL",
        "xl" to "XL",
        "h-milch" to "H-Milch",
        "bbq" to "BBQ",
        "uht" to "UHT",
        "rewe" to "REWE",
        "aldi" to "ALDI",
        "lidl" to "LIDL",
        "edeka" to "EDEKA",
        "penny" to "PENNY",
        "netto" to "Netto",
        "dm" to "dm",
        "dr." to "Dr."
    )

    private val KNOWN_PHRASE_TYPOS = mapOf(
        "ialienische gebacke" to "Italienische Gebäcke",
        "talienische gebacke" to "Italienische Gebäcke",
        "italienische gebacke" to "Italienische Gebäcke"
    )

    private val KNOWN_WORD_TYPOS = mapOf(
        "feinwaschmitel" to "Feinwaschmittel",
        "eisbersalat" to "Eisbergsalat",
        "hirtenkae" to "Hirtenkäse",
        "blatterkrokant" to "Blätterkrokant",
        "alpenpot" to "Alpenbrot",
        "soriment" to "Sortiment",
        "1tronen" to "Zitronen",
        "ctudentenfutter" to "Studentenfutter",
        "ouäse" to "Quäse",
        "ouaese" to "Quäse"
    )

    private val PROTECTED_BRANDS = setOf(
        "herta", "gutfried", "finesse", "milka", "haribo", "barilla", "knorr", "maggi",
        "danone", "müller", "weihenstephan", "landliebe", "kerrygold", "alpro", "oatly",
        "coca", "pepsi", "fanta", "sprite", "lindt", "ritter", "ferrero", "nutella",
        "oetker", "iglo", "frosta", "wagner", "coppenrath", "rügenwalder", "wiesenhof"
    )

    private val PROTECTED_BRAND_REGEXES: Map<String, Regex> = PROTECTED_BRANDS.associateWith { brand ->
        Regex("\\b${Regex.escape(brand)}\\b")
    }

    private data class CachedMarketCandidate(
        val candClean: String,
        val lowerCand: String,
        val wordCount: Int,
        val candBrands: Set<String>
    )

    private val CONFLICTING_FOOD_GROUPS = listOf(
        setOf("orange", "zitrone", "apfel", "kirsche", "erdbeere", "vanille", "schoko") to
            setOf("wurst", "schinken", "salami", "geflügel", "hähnchen", "pute", "fleisch", "speck")
    )

    fun normalizeInventoryName(
        rawName: String,
        learnedMap: Map<String, String> = emptyMap()
    ): String {
        val cleanedEdges = stripEdgeNoise(rawName)
        if (cleanedEdges.isBlank()) return rawName.trim()

        // 1. Zuerst gelernte Nutzer-Korrekturen (case-insensitive) anwenden
        val learnedHit = learnedMap.entries.firstOrNull { (k, _) ->
            stripEdgeNoise(k).equals(cleanedEdges, ignoreCase = true)
        }?.value?.takeIf { it.isNotBlank() && it != "___IGNORE___" }

        var working = stripEdgeNoise(learnedHit ?: cleanedEdges)

        // 2. Bekannte Phrasen-Tippfehler korrigieren
        KNOWN_PHRASE_TYPOS.forEach { (typo, fix) ->
            val regex = Regex("(?i)\\b${Regex.escape(typo)}\\b")
            working = regex.replace(working, fix)
        }

        // 3. Wortweise Tippfehler korrigieren + deutsches Title-Case
        val tokens = working.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val normalizedTokens = tokens.mapIndexed { index, rawToken ->
            val tokenLower = rawToken.lowercase(Locale.GERMAN)
            val typoFixed = KNOWN_WORD_TYPOS[tokenLower] ?: rawToken
            formatGermanToken(typoFixed, isFirstWord = index == 0)
        }

        return normalizedTokens.joinToString(" ").trim()
    }

    private fun stripEdgeNoise(input: String): String {
        return input
            .trim()
            .replace(Regex("""\s+"""), " ")
            .trim('.', ',', '*', '+', ';', ':', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun formatGermanToken(token: String, isFirstWord: Boolean): String {
        if (token.isBlank()) return token
        val lower = token.lowercase(Locale.GERMAN)

        PRESERVED_TOKENS[lower]?.let { return it }

        if (!isFirstWord && (lower in LOWERCASE_CONNECTORS || lower in LOWERCASE_DESCRIPTORS || lower in LOWERCASE_UNITS)) {
            return lower
        }

        // Einheiten mit Zahl davor (z. B. 500g, 1l, 250ml)
        if (Regex("""^\d+[,.]?\d*(g|kg|mg|ml|l|cl|dl)$""", RegexOption.IGNORE_CASE).matches(token)) {
            return lower
        }

        // Bindestrich-Komposita (z. B. H-Milch, Bio-Apfel, Marken-Butter)
        if (token.contains('-') && token.length > 2) {
            return token.split('-').mapIndexed { idx, part ->
                if (part.isBlank()) part else formatSingleWord(part, isFirstWord && idx == 0)
            }.joinToString("-")
        }

        return formatSingleWord(token, isFirstWord)
    }

    private fun formatSingleWord(word: String, isFirstWord: Boolean): String {
        val lower = word.lowercase(Locale.GERMAN)
        PRESERVED_TOKENS[lower]?.let { return it }
        if (!isFirstWord && (lower in LOWERCASE_CONNECTORS || lower in LOWERCASE_DESCRIPTORS || lower in LOWERCASE_UNITS)) {
            return lower
        }
        // Bewusst gemischte Schreibweise (z. B. McCain, iPhone) nicht zerstören, aber reines lowercase/UPPERCASE sauber normalisieren
        val hasInternalUpper = word.drop(1).any { it.isUpperCase() }
        val isAllUpper = word.length > 1 && word.all { !it.isLetter() || it.isUpperCase() }
        val base = if (hasInternalUpper && !isAllUpper) word else lower
        return base.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.GERMAN) else ch.toString()
        }
    }

    fun buildComparisonKey(
        normalizedName: String,
        unit: String,
        storageLocation: String,
        expiryDate: Long?,
        sameLocationOnly: Boolean,
        separateDifferentExpiry: Boolean
    ): String {
        val cleanNameKey = stripEdgeNoise(normalizedName).lowercase(Locale.GERMAN)
        val cleanUnitKey = unit.trim().lowercase(Locale.GERMAN).ifBlank { "stk." }
        val locPart = if (sameLocationOnly) storageLocation.trim().lowercase(Locale.GERMAN) else "*"
        val expPart = if (separateDifferentExpiry) {
            expiryDate?.let {
                SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(it))
            } ?: "none"
        } else {
            "*"
        }
        return "$cleanNameKey|$cleanUnitKey|$locPart|$expPart"
    }

    suspend fun scanInventory(
        context: Context,
        sameLocationOnly: Boolean = true,
        separateDifferentExpiry: Boolean = true,
        onProgress: ((checked: Int, total: Int) -> Unit)? = null
    ): CleanupScanResult {
        return try {
            // 1. Datenbankabfragen gebündelt auf Dispatchers.IO laden
            val (items, learnedLookup, marketDao) = withContext(Dispatchers.IO) {
                val db = AppDatabase.getDatabase(context)
                val dao = db.fridgeItemDao()
                val loadedItems = try {
                    dao.getAllFridgeItemsSync()
                } catch (_: Exception) {
                    emptyList()
                }
                val loadedLearned = try {
                    dao.getAllUserLearnedCorrectionsSync()
                        .associate { stripEdgeNoise(it.receiptRawText).lowercase(Locale.GERMAN) to it.correctedName }
                } catch (_: Exception) {
                    emptyMap()
                }
                val mDao = try {
                    MarketProductDatabase.getInstance(context).marketProductDao()
                } catch (_: Exception) {
                    null
                }
                Triple(loadedItems, loadedLearned, mDao)
            }

            if (items.isEmpty()) {
                onProgress?.invoke(0, 0)
                return CleanupScanResult(emptyList(), emptyList())
            }

            val total = items.size
            onProgress?.invoke(0, total)

            // 2. Erste Normalisierungsphase + benötigte eindeutige 3-Zeichen-Präfixe auf Dispatchers.Default ermitteln
            val initialNormalized = withContext(Dispatchers.Default) {
                items.map { item ->
                    val cleanedEdges = stripEdgeNoise(item.name)
                    val learnedHit = learnedLookup[cleanedEdges.lowercase(Locale.GERMAN)]
                    val baseMap = if (learnedHit != null) mapOf(cleanedEdges to learnedHit) else emptyMap()
                    item to normalizeInventoryName(item.name, baseMap)
                }
            }

            // 3. MarketProductDatabase-Lookups pro eindeutigem Präfix einmalig auf Dispatchers.IO cachen
            val neededPrefixes = initialNormalized.mapNotNull { (item, normalized) ->
                if (normalized == item.name) {
                    val clean = stripEdgeNoise(normalized)
                    if (clean.length >= 6) clean.take(3).lowercase(Locale.GERMAN) else null
                } else null
            }.distinct()

            val prefixCache = withContext(Dispatchers.IO) {
                val cache = HashMap<String, List<CachedMarketCandidate>>(neededPrefixes.size)
                if (marketDao != null) {
                    for (prefix in neededPrefixes) {
                        val rawCandidates = try {
                            marketDao.getMarketProductsByPrefix(prefix)
                        } catch (_: Exception) {
                            emptyList()
                        }
                        cache[prefix] = rawCandidates.mapNotNull { entry ->
                            val candClean = stripEdgeNoise(entry.cleanName)
                            if (candClean.length < 6) return@mapNotNull null
                            val wordCount = candClean.split(Regex("""\s+""")).count { it.isNotBlank() }
                            if (wordCount == 0 || wordCount > 4) return@mapNotNull null
                            val lowerCand = candClean.lowercase(Locale.GERMAN)
                            CachedMarketCandidate(
                                candClean = candClean,
                                lowerCand = lowerCand,
                                wordCount = wordCount,
                                candBrands = extractProtectedBrands(lowerCand)
                            )
                        }
                    }
                }
                cache
            }

            // 4. CPU-Analyse (Fuzzy-Abgleich + Duplikaterkennung) auf Dispatchers.Default mit Fortschritts-Callback
            withContext(Dispatchers.Default) {
                val renameSuggestions = mutableListOf<NameCleanupSuggestion>()
                val effectiveNames = mutableMapOf<String, String>()

                initialNormalized.forEachIndexed { index, (item, normalized) ->
                    val original = item.name
                    if (normalized != original && normalized.isNotBlank()) {
                        renameSuggestions.add(
                            NameCleanupSuggestion(
                                itemId = item.id,
                                originalName = original,
                                suggestedName = normalized,
                                storageLocation = item.storageLocation,
                                confidence = CleanupSuggestionConfidence.HIGH,
                                isExactOrKnownTypo = true
                            )
                        )
                        effectiveNames[item.id] = normalized
                    } else {
                        effectiveNames[item.id] = original
                        val fuzzyCandidate = findStrictFuzzySuggestionFromCache(normalized, prefixCache)
                        if (fuzzyCandidate != null && !fuzzyCandidate.equals(original, ignoreCase = true)) {
                            renameSuggestions.add(
                                NameCleanupSuggestion(
                                    itemId = item.id,
                                    originalName = original,
                                    suggestedName = fuzzyCandidate,
                                    storageLocation = item.storageLocation,
                                    confidence = CleanupSuggestionConfidence.FUZZY,
                                    isExactOrKnownTypo = false
                                )
                            )
                        }
                    }
                    onProgress?.invoke(index + 1, total)
                }

                val duplicateGroups = buildDuplicateGroups(
                    items = items,
                    effectiveNames = effectiveNames,
                    sameLocationOnly = sameLocationOnly,
                    separateDifferentExpiry = separateDifferentExpiry
                )

                CleanupScanResult(
                    renameSuggestions = renameSuggestions,
                    duplicateGroups = duplicateGroups
                )
            }
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB, "Fehler beim Vorrats-Scan: ${e.message}")
            CleanupScanResult(emptyList(), emptyList())
        }
    }

    fun buildDuplicateGroups(
        items: List<FridgeItem>,
        effectiveNames: Map<String, String>,
        sameLocationOnly: Boolean = true,
        separateDifferentExpiry: Boolean = true
    ): List<DuplicateMergeGroup> {
        val grouped = items.groupBy { item ->
            val name = effectiveNames[item.id] ?: item.name
            buildComparisonKey(
                normalizedName = name,
                unit = item.unit,
                storageLocation = item.storageLocation,
                expiryDate = item.expiryDate,
                sameLocationOnly = sameLocationOnly,
                separateDifferentExpiry = separateDifferentExpiry
            )
        }

        return grouped.entries
            .filter { (_, groupItems) -> groupItems.size > 1 }
            .map { (key, groupItems) ->
                val targetName = effectiveNames[groupItems.first().id] ?: groupItems.first().name
                val merged = mergeItemsLossless(groupItems, targetName)
                DuplicateMergeGroup(
                    groupKey = key,
                    targetName = merged.name,
                    storageLocation = merged.storageLocation,
                    unit = merged.unit,
                    itemIds = groupItems.map { it.id },
                    mergedQuantity = merged.quantity,
                    earliestExpiryDate = merged.expiryDate,
                    bestPrice = merged.price,
                    mergedItem = merged
                )
            }
            .sortedBy { it.targetName.lowercase(Locale.GERMAN) }
    }

    fun mergeItemsLossless(groupItems: List<FridgeItem>, targetName: String): FridgeItem {
        val sortedByNewest = groupItems.sortedByDescending { it.purchaseDate }
        val base = sortedByNewest.first()

        val totalQty = groupItems.sumOf { it.quantity.coerceAtLeast(1) }
        val earliestExpiry = groupItems.mapNotNull { it.expiryDate }.minOrNull()
        val bestPrice = sortedByNewest.firstOrNull { it.price > 0.0 }?.price ?: base.price
        val bestLastPrice = sortedByNewest.firstOrNull { it.lastPrice > 0.0 }?.lastPrice ?: base.lastPrice
        val bestImage = sortedByNewest.firstOrNull { !it.imageUrl.isNullOrBlank() }?.imageUrl
        val bestBarcode = sortedByNewest.firstOrNull { !it.barcode.isNullOrBlank() }?.barcode
        val bestBrand = sortedByNewest.firstOrNull { !it.brand.isNullOrBlank() }?.brand
        val bestCategory = groupItems
            .map { it.category.trim() }
            .firstOrNull { it.isNotBlank() && !it.equals("Sonstiges", ignoreCase = true) }
            ?: base.category
        val bestNotes = groupItems
            .map { it.notes.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" | ")
        val maxMinStock = groupItems.maxOf { it.minStock }
        val anyOrganic = groupItems.any { it.isOrganic }
        val anyFavorite = groupItems.any { it.isFavorite }
        val bestKcal = groupItems.maxOf { it.kcal }
        val bestNutri = groupItems.firstOrNull { it.nutriScore.isNotBlank() }?.nutriScore ?: base.nutriScore
        val bestAllergens = groupItems.firstOrNull { it.allergens.isNotBlank() }?.allergens ?: base.allergens

        return base.copy(
            name = targetName,
            quantity = totalQty,
            expiryDate = earliestExpiry,
            price = bestPrice,
            lastPrice = bestLastPrice,
            imageUrl = bestImage,
            barcode = bestBarcode,
            brand = bestBrand,
            category = bestCategory,
            notes = bestNotes,
            minStock = maxMinStock,
            isOrganic = anyOrganic,
            isFavorite = anyFavorite,
            kcal = bestKcal,
            nutriScore = bestNutri,
            allergens = bestAllergens,
            lastModified = System.currentTimeMillis()
        )
    }

    suspend fun applyCleanup(
        context: Context,
        selectedRenames: List<NameCleanupSuggestion>,
        selectedMerges: List<DuplicateMergeGroup>,
        persistLearnedCorrections: Boolean = true
    ): CleanupApplySummary = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context)
        val dao = db.fridgeItemDao()
        var renamedCount = 0
        var mergedDuplicatesCount = 0

        try {
            db.withTransaction {
                val currentById = dao.getAllFridgeItemsSync().associateBy { it.id }.toMutableMap()
                val renameMap = selectedRenames.associateBy { it.itemId }

                // 1. Ausgewählte Umbenennungen anwenden
                for (suggestion in selectedRenames) {
                    val item = currentById[suggestion.itemId] ?: continue
                    if (item.name != suggestion.suggestedName) {
                        val updated = item.copy(
                            name = suggestion.suggestedName,
                            lastModified = System.currentTimeMillis()
                        )
                        dao.updateItem(updated)
                        currentById[updated.id] = updated
                        renamedCount++

                        if (persistLearnedCorrections) {
                            try {
                                dao.insertUserLearnedCorrection(
                                    UserLearnedCorrection(
                                        receiptRawText = suggestion.originalName,
                                        correctedName = suggestion.suggestedName,
                                        imageUrl = updated.imageUrl,
                                        eanCode = updated.barcode
                                    )
                                )
                            } catch (_: Exception) {}
                        }
                    }
                }

                // 2. Ausgewählte Duplikat-Gruppen verlustfrei zusammenführen
                for (group in selectedMerges) {
                    val groupItems = group.itemIds.mapNotNull { currentById[it] }
                    if (groupItems.size <= 1) continue

                    val preferredName = group.itemIds.firstNotNullOfOrNull { renameMap[it]?.suggestedName }
                        ?: group.targetName
                    val merged = mergeItemsLossless(groupItems, preferredName)
                    dao.updateItem(merged)
                    currentById[merged.id] = merged

                    for (other in groupItems) {
                        if (other.id != merged.id) {
                            dao.deleteItem(other)
                            currentById.remove(other.id)
                            mergedDuplicatesCount++
                        }
                    }
                }
            }
            AppLogger.log(
                AppLogger.Level.INFO,
                AppLogger.Category.DB,
                "Vorrats-Bereinigung abgeschlossen: $renamedCount Schreibweisen korrigiert, $mergedDuplicatesCount Duplikate zusammengeführt."
            )
        } catch (e: Exception) {
            AppLogger.log(
                AppLogger.Level.ERROR,
                AppLogger.Category.DB,
                "Fehler beim Anwenden der Vorrats-Bereinigung: ${e.message}"
            )
            throw e
        }

        CleanupApplySummary(renamedCount = renamedCount, mergedDuplicatesCount = mergedDuplicatesCount)
    }

    private fun findStrictFuzzySuggestionFromCache(
        name: String,
        prefixCache: Map<String, List<CachedMarketCandidate>>
    ): String? {
        val clean = stripEdgeNoise(name)
        if (clean.length < 6) return null
        val words = clean.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 4) return null

        val prefix = clean.take(3).lowercase(Locale.GERMAN)
        val candidates = prefixCache[prefix] ?: return null
        if (candidates.isEmpty()) return null

        val lowerClean = clean.lowercase(Locale.GERMAN)
        val inputBrands = extractProtectedBrands(lowerClean)

        var bestName: String? = null
        var bestScore = 0.0

        for (entry in candidates) {
            if (entry.wordCount != words.size) continue
            if (entry.lowerCand == lowerClean) return null // Bereits exakt vorhanden

            // Marken-Schutz: Eigenständige Marken niemals vermischen oder entfernen
            if (inputBrands != entry.candBrands) continue
            if (hasConflictingFoodGroups(lowerClean, entry.lowerCand)) continue

            val maxLen = max(lowerClean.length, entry.lowerCand.length)
            val dist = levenshteinDistance(lowerClean, entry.lowerCand)
            val maxAllowedDist = if (maxLen <= 8) 1 else 2
            if (dist == 0 || dist > maxAllowedDist) continue

            val similarity = 1.0 - (dist.toDouble() / maxLen.toDouble())
            if (similarity >= 0.85 && similarity > bestScore) {
                bestScore = similarity
                bestName = normalizeInventoryName(entry.candClean)
            }
        }

        return bestName
    }

    private fun extractProtectedBrands(lowerText: String): Set<String> {
        return PROTECTED_BRAND_REGEXES.entries
            .filter { (_, regex) -> regex.containsMatchIn(lowerText) }
            .map { it.key }
            .toSet()
    }

    private fun hasConflictingFoodGroups(a: String, b: String): Boolean {
        return CONFLICTING_FOOD_GROUPS.any { (groupA, groupB) ->
            val aInA = groupA.any { a.contains(it) }
            val aInB = groupB.any { a.contains(it) }
            val bInA = groupA.any { b.contains(it) }
            val bInB = groupB.any { b.contains(it) }
            (aInA && bInB) || (aInB && bInA)
        }
    }

    internal fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        if (abs(a.length - b.length) > 3) return abs(a.length - b.length)

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
