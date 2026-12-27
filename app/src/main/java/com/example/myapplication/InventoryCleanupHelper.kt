// FIX: Vorrats-Scan auf Dispatchers.IO/Default mit Prefix-Caching und Fortschritts-Callback beschleunigt sowie deutsche Adjektive/Zusätze (gebrüht, vorwiegend, festkochend, mild, classic) in Kleinschreibung belassen.
// FIX: Vorschaugestützte Vorrats-Bereinigung (Tippfehler/Title-Case inkl. Feinwaschmittel, Eisbergsalat, Grauburgunder, strenger Fuzzy-Abgleich, verlustfreier Duplikat-Merge und UserLearnedCorrection-Speicherung) sowie Eingabe-Normalisierung ergänzt.
package com.example.myapplication

import android.content.Context
import androidx.room.withTransaction
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.UserLearnedCorrection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    val isExactOrKnownTypo: Boolean,
    val snapshot: FridgeItem? = null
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
    val mergedItem: FridgeItem,
    // Unveränderte Momentaufnahme der tatsächlich vorgeschlagenen Einträge.
    val sourceItems: List<FridgeItem> = emptyList()
)

data class CleanupScanResult(
    val renameSuggestions: List<NameCleanupSuggestion>,
    val duplicateGroups: List<DuplicateMergeGroup>
)

data class CleanupApplySummary(
    val renamedCount: Int,
    val mergedDuplicatesCount: Int
)

class CleanupConflictException(message: String) : IllegalStateException(message)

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
        return listOf(cleanNameKey, cleanUnitKey, locPart, expPart)
            .joinToString("|") { "${it.length}:$it" }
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
                // Ein Lesefehler darf nicht wie ein leerer Vorrat aussehen.
                val loadedItems = dao.getAllFridgeItemsSync()
                val loadedLearned = try {
                    dao.getAllUserLearnedCorrectionsSync()
                        .associate { stripEdgeNoise(it.receiptRawText).lowercase(Locale.GERMAN) to it.correctedName }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyMap()
                }
                val mDao = try {
                    MarketProductDatabase.getInstance(context).marketProductDao()
                } catch (cancelled: CancellationException) {
                    throw cancelled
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
                        currentCoroutineContext().ensureActive()
                        val rawCandidates = try {
                            marketDao.getMarketProductsByPrefix(prefix)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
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
                    currentCoroutineContext().ensureActive()
                    val original = item.name
                    if (normalized != original && normalized.isNotBlank()) {
                        renameSuggestions.add(
                            NameCleanupSuggestion(
                                itemId = item.id,
                                originalName = original,
                                suggestedName = normalized,
                                storageLocation = item.storageLocation,
                                confidence = CleanupSuggestionConfidence.HIGH,
                                isExactOrKnownTypo = true, snapshot = item.copy()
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
                                    isExactOrKnownTypo = false, snapshot = item.copy()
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
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB, "Fehler beim Vorrats-Scan: ${e.message}")
            throw e
        }
    }

    /**
     * Nur Felder ausblenden, die ausdrücklich im Merge behandelt werden.
     * Alle übrigen gespeicherten Eigenschaften müssen übereinstimmen:
     * z. B. Haushalt, EAN, Marke, Beleg/Import-Hash, NFC, geöffneter Zustand,
     * Gefrierfach, Nährwerte und Rückrufstatus. Sonst bleiben die Einträge getrennt.
     */
    private fun protectedMergeIdentity(item: FridgeItem): FridgeItem = item.copy(
        id = "",
        name = "",
        quantity = 0,
        lastModified = 0L,
        notes = "",
        minStock = 0,
        isFavorite = false
    )

    private fun mergeQuantity(items: List<FridgeItem>): Int? {
        if (items.any { it.quantity < 0 }) return null
        val total = items.sumOf { it.quantity.toLong() }
        return total.takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()
    }

    fun buildDuplicateGroups(
        items: List<FridgeItem>,
        effectiveNames: Map<String, String>,
        sameLocationOnly: Boolean = true,
        separateDifferentExpiry: Boolean = true
    ): List<DuplicateMergeGroup> {
        val grouped = items.filterNot { it.isDeleted }.groupBy { item ->
            val name = effectiveNames[item.id] ?: item.name
            buildComparisonKey(
                normalizedName = name,
                unit = item.unit,
                storageLocation = item.storageLocation,
                expiryDate = item.expiryDate,
                sameLocationOnly = sameLocationOnly,
                separateDifferentExpiry = separateDifferentExpiry
            ) to protectedMergeIdentity(item)
        }

        return grouped.entries
            .filter { (_, groupItems) -> groupItems.size > 1 && mergeQuantity(groupItems) != null }
            .map { (key, groupItems) ->
                val targetName = effectiveNames[groupItems.first().id] ?: groupItems.first().name
                val merged = mergeItemsLossless(groupItems, targetName)
                DuplicateMergeGroup(
                    // Verschiedene sichere Teilgruppen brauchen eigene Auswahl-IDs.
                    groupKey = key.first + "|" + groupItems.map { it.id }.sorted()
                        .joinToString("|") { "${it.length}:$it" },
                    targetName = merged.name,
                    storageLocation = merged.storageLocation,
                    unit = merged.unit,
                    itemIds = groupItems.map { it.id },
                    mergedQuantity = merged.quantity,
                    earliestExpiryDate = merged.expiryDate,
                    bestPrice = merged.price,
                    mergedItem = merged,
                    sourceItems = groupItems.map { it.copy() }
                )
            }
            .sortedBy { it.targetName.lowercase(Locale.GERMAN) }
    }

    fun mergeItemsLossless(groupItems: List<FridgeItem>, targetName: String): FridgeItem {
        require(groupItems.isNotEmpty()) { "Keine Artikel zum Zusammenführen." }
        require(groupItems.none { it.isDeleted }) { "Gelöschte Artikel dürfen nicht zusammengeführt werden." }
        require(groupItems.map(::protectedMergeIdentity).distinct().size == 1) {
            "Unterschiedliche Artikeldaten dürfen nicht zusammengeführt werden."
        }
        val sortedByNewest = groupItems.sortedByDescending { it.purchaseDate }
        val base = sortedByNewest.first()

        val totalQty = requireNotNull(mergeQuantity(groupItems)) { "Ungültige Gesamtmenge." }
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

                // Vor dem ersten Schreibzugriff die gesamte ausgewählte Vorschau prüfen.
                // Room rollt bei Konflikten die komplette Transaktion zurück.
                validatePreview(currentById, selectedRenames, selectedMerges)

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
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            }
                        }
                    }
                }

                // 2. Ausgewählte Duplikat-Gruppen verlustfrei zusammenführen
                for (group in selectedMerges) {
                    val groupItems = group.itemIds.map { id ->
                        currentById[id] ?: throw CleanupConflictException("Vorrat hat sich seit der Vorschau geändert.")
                    }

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

    internal fun validatePreview(
        currentById: Map<String, FridgeItem>,
        selectedRenames: List<NameCleanupSuggestion>,
        selectedMerges: List<DuplicateMergeGroup>
    ) {
        val renames = selectedRenames.associateBy { it.itemId }
        for (rename in selectedRenames) {
            val current = currentById[rename.itemId]
            if (current == null || current.isDeleted ||
                current != rename.snapshot || current.name.trim() != rename.originalName.trim() ||
                rename.suggestedName.isBlank()
            ) {
                throw CleanupConflictException("Vorrat hat sich seit der Vorschau geändert.")
            }
        }

        val seen = mutableSetOf<String>()
        for (group in selectedMerges) {
            val snapshots = group.sourceItems.associateBy { it.id }
            if (group.itemIds.size < 2 ||
                snapshots.size != group.itemIds.size ||
                snapshots.keys != group.itemIds.toSet()
            ) {
                throw CleanupConflictException("Vorschau ist unvollständig.")
            }
            val currentItems = group.itemIds.map { id ->
                val current = currentById[id]
                if (!seen.add(id) || current == null || current.isDeleted || current != snapshots[id]) {
                    throw CleanupConflictException("Vorrat hat sich seit der Vorschau geändert.")
                }
                current
            }
            if (currentItems.map(::protectedMergeIdentity).distinct().size != 1 ||
                mergeQuantity(currentItems) != group.mergedQuantity
            ) {
                throw CleanupConflictException("Artikeldaten oder Mengen unterscheiden sich.")
            }
            // Eine individuell gewählte Fuzzy-Korrektur darf nicht unbemerkt
            // die Produktidentität einer anderen ausgewählten Gruppe ändern.
            if (group.itemIds.any { id ->
                    renames[id]?.suggestedName?.let { !it.equals(group.targetName, ignoreCase = true) } == true
                }
            ) {
                throw CleanupConflictException("Namenskorrektur und Zusammenführung widersprechen sich.")
            }
        }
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
