// FIX: Strenges 80%-Datenbank-Matching, Kaufland-Wörterbuch, OCR-Zeilenversatz-Fix und autonomer ADB-Import-Audit-Loop auf dem USB-Handy implementiert.
// FIX: Smart Sanitization, asynchroner OFF-Bilddownload und manueller Refresh-Button implementiert.
// FIX: 4-Stufen-Artikelerkennung mit OFF-Treffer-Validierung sowie zweistufiger Bild-Downloader mit 3D-/fotorealistischen Produkt-Fallbacks integriert.
// FIX: 8-Stufen-Artikelerkennung mit Pre-OCR, Kaufhistorien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver integriert.
// FIX: Vertikalen Umbruch bei Preis-Warnungen behoben, Artikel-Erkennung geschärft und falsche Bild-Zuordnungen (Zitronensaft/Stapelchips) durch exakten Hauptwort-Check und 3D-Grafiken ersetzt.
// FIX: 20-Punkte-Artikelerkennung mit Pre-OCR, Rechencheck, Marken-Isolierung, Historien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver umgesetzt.
// FIX: Unqualifizierte lowercase()/uppercase()-Aufrufe auf Locale.ROOT umgestellt, runBlocking-Import entfernt und stille catch-Blöcke anonymisiert protokolliert.
// FIX: Gewichtsangaben (z. B. 750g) bleiben in unit statt Stückzahl quantity; Tierfutter-Erkennung um One Adult/One Bifensis/Purina ergänzt.
package com.example.myapplication

import android.content.Context
import android.util.Log
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.MarketProductEntry
import com.example.myapplication.data.Product
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class FoodDictionaryEntry(
    val name: String,
    val category: String = "Sonstiges",
    val synonyms: List<String> = emptyList(),
    val abbreviations: List<String> = emptyList(),
    val defaultStorageLocation: String = "Kühlschrank",
    val defaultExpiryDays: Int = 7
)

/**
 * Bereitet OCR-Ergebnisse für die Importvorschau vor und führt Fuzzy Matching mit dem Lebensmittel-Wörterbuch durch.
 */
object ReceiptImportSanitizer {

    // FIX: Keyword-Filterung für Haushalt und Tiernahrung integriert.
    val NON_FOOD_KEYWORDS = listOf(
        "zahnpasta", "shampoo", "duschgel", "seife", "klopapier", "waschmittel", "weichspüler",
        "batterie", "müllbeutel", "alufolie", "zahncreme", "deo", "haarspray", "spülmittel",
        "reiniger", "taschentücher", "küchenrolle", "allzweckreiniger", "wc-reiniger", "schwamm", "haushalt"
    )

    val PET_FOOD_KEYWORDS = listOf(
        "katzenfutter", "hundefutter", "whiskas", "purina", "felix", "sheba", "katzenstreu",
        "tiernahrung", "pedigree", "gourmet", "vitakraft", "perle", "snackies", "kittekat", "kitekat",
        "dreambies", "dreamies", "tierbedarf", "one adult", "one bifensis", "bifensis",
        "one sterilcat", "one junior", "one indoor", "one sensitive", "purina one",
        "frolic", "cesar", "chappi", "royal canin", "animonda", "miamor", "catessy", "cosma",
        "dein bestes", "cachet", "katzensnack", "hundesnack", "leckerli", "kauknochen",
        "nassfutter", "trockenfutter"
    )

    fun isNonFood(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return NON_FOOD_KEYWORDS.any { lower.contains(it) }
    }

    fun isPetFood(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return PET_FOOD_KEYWORDS.any { lower.contains(it) }
    }

    private var dictionary: List<FoodDictionaryEntry> = emptyList()
    private val learnedCorrections: MutableMap<String, String> = HashMap()
    private val learnedEanCorrections: MutableMap<String, String> = HashMap()

    fun getLearnedCorrections(): Map<String, String> = learnedCorrections.toMap()

    // FIX: Replace runBlocking with suspend fun and withContext(Dispatchers.IO) to prevent thread blocking / ANR
    suspend fun loadLearnedCorrections(context: Context) {
        try {
            val db = AppDatabase.getDatabase(context)
            withContext(Dispatchers.IO) {
                val list = db.fridgeItemDao().getAllUserLearnedCorrectionsSync()
                for (item in list) {
                    if (item.receiptRawText.isNotBlank() && item.correctedName.isNotBlank()) {
                        learnedCorrections[item.receiptRawText.lowercase(Locale.ROOT).trim()] = item.correctedName
                    }
                    val ean = item.eanCode?.trim()
                    if (!ean.isNullOrBlank() && item.correctedName.isNotBlank()) {
                        learnedEanCorrections[ean] = item.correctedName
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setLearnedCorrections(map: Map<String, String>) {
        learnedCorrections.clear()
        for ((k, v) in map) {
            learnedCorrections[k.lowercase(Locale.ROOT).trim()] = v
        }
    }

    fun addLearnedCorrection(rawText: String, correctedName: String, eanCode: String? = null) {
        if (rawText.isNotBlank() && correctedName.isNotBlank()) {
            learnedCorrections[rawText.lowercase(Locale.ROOT).trim()] = correctedName
        }
        if (!eanCode.isNullOrBlank() && correctedName.isNotBlank()) {
            learnedEanCorrections[eanCode.trim()] = correctedName
        }
    }

    fun getLearnedCorrection(rawText: String): String? {
        if (rawText.isBlank()) return null
        return learnedCorrections[rawText.lowercase(Locale.ROOT).trim()]
    }

    fun getLearnedCorrectionByEan(eanCode: String?): String? {
        if (eanCode.isNullOrBlank()) return null
        return learnedEanCorrections[eanCode.trim()]
    }

    /**
     * Stufe 1 (100 % Priorität): Prüft zuerst eanCode und UserLearnedCorrection.
     */
    fun resolveStage1LearnedOrEan(rawText: String?, currentName: String, eanCode: String?): String? {
        getLearnedCorrectionByEan(eanCode)?.let { return it }
        if (!rawText.isNullOrBlank()) {
            getLearnedCorrection(rawText)?.let { return it }
            getLearnedCorrection(fixUmlautsAndEncoding(rawText))?.let { return it }
        }
        getLearnedCorrection(currentName)?.let { return it }
        return null
    }

    /**
     * Extrahiert Mengen und Gewichte (z. B. "2 * 1,49" oder "500g", "1,5L", "250 ml") sauber in quantity und unit.
     */
    fun extractQuantityAndUnit(rawText: String, currentQty: Int = 1, currentUnit: String = "Stk."): Pair<Int, String> {
        var qty = currentQty
        var unit = currentUnit
        val normalized = fixUmlautsAndEncoding(rawText)

        val multMatch = Regex("""(?:^|\b)(\d{1,2})\s*[*xX]\s*\d+[,.]\d{2}""").find(normalized)
        if (multMatch != null) {
            val parsedMult = multMatch.groupValues[1].toIntOrNull()
            if (parsedMult != null && parsedMult in 1..98) {
                qty = parsedMult
            }
        }

        val weightMatch = Regex("""(?i)(?:^|\b|\p{L})(\d+(?:[.,]\d+)?)\s*(kg|g|ml|l)\b""").find(normalized)
        if (weightMatch != null) {
            val rawNumOrig = weightMatch.groupValues[1]
            val rawNum = rawNumOrig.replace(',', '.')
            val rawUnit = weightMatch.groupValues[2].lowercase(Locale.ROOT)
            val numVal = rawNum.toDoubleOrNull()
            if (numVal != null && numVal > 0.0) {
                if (multMatch == null && qty == 1 && (unit == "Stk." || unit == "Packung" || unit == "Pkg." || unit.isBlank())) {
                    val isFractionalWeighingKg = rawUnit == "kg" && Regex("""^\d+[.,]\d{2,3}$""").matches(rawNumOrig)
                    if (isFractionalWeighingKg) {
                        unit = "g"
                        qty = (numVal * 1000).toInt().coerceAtLeast(1)
                    } else {
                        val formattedNum = if (numVal % 1.0 == 0.0) numVal.toInt().toString() else rawNumOrig
                        unit = "$formattedNum$rawUnit"
                    }
                }
            }
        }
        return Pair(qty.coerceAtLeast(1), unit)
    }

    fun fixUmlautsAndEncoding(input: String): String {
        if (input.isBlank()) return input
        return input
            .replace("Ã¤", "ä").replace("Ã¶", "ö").replace("Ã¼", "ü")
            .replace("Ã„", "Ä").replace("Ã–", "Ö").replace("Ãœ", "Ü")
            .replace("ÃŸ", "ß")
            .replace("ä„", "Ä").replace("ä–", "Ö").replace("ä¼", "Ü")
            .replace("ä¤", "ä").replace("ä¶", "ö").replace("ä¼", "ü")
            .replace("Â", "")
    }

    fun normalizeOcrChars(input: String): String {
        if (input.isBlank()) return input
        return fixUmlautsAndEncoding(input)
            .replace('0', 'o', ignoreCase = true)
            .replace('1', 'i')
            .replace('3', 'e')
            .replace('5', 's')
            .replace('|', 'i')
            .replace('!', 'i')
    }

    fun splitBrandPrefixes(input: String): String {
        if (input.isBlank()) return input
        var text = fixUmlautsAndEncoding(input)
        text = text.replace(Regex("""(?i)\b(k[- ]?classic|kpur|purland|kfav|kbio|gut\s*&\s*günstig|ja!|milbona|dulano|milsani|gutes\s*land)\b""")) {
            "${it.value} "
        }
        return text.replace(Regex("""\s+"""), " ").trim()
    }

    private val fallbackDictionary = listOf(
        FoodDictionaryEntry("Milch", "Milchprodukte", listOf("frischmilch", "h-milch", "vollmilch"), listOf("milch")),
        FoodDictionaryEntry("Butter", "Milchprodukte", listOf("süßrahmbutter"), listOf("butter")),
        FoodDictionaryEntry("Käse", "Milchprodukte", listOf("gouda", "emmentaler", "edamer"), listOf("kaese")),
        FoodDictionaryEntry("Brot", "Backwaren", listOf("toastbrot", "vollkornbrot"), listOf("brot")),
        FoodDictionaryEntry("Eier", "Frischwaren", listOf("hühnereier"), listOf("eier")),
        FoodDictionaryEntry("Äpfel", "Obst", listOf("braeburn", "elstar", "gala"), listOf("aepfel")),
        FoodDictionaryEntry("Bananen", "Obst", listOf("banane"), listOf("bananen")),
        FoodDictionaryEntry("Gurke", "Gemüse", listOf("salatgurke"), listOf("gurke")),
        FoodDictionaryEntry("Tomaten", "Gemüse", listOf("rispentomaten", "cherrytomaten"), listOf("tomaten"))
    )

    fun loadDictionaryFromAssets(context: Context) {
        try {
            val json = context.assets.open("database/food_dictionary.json").bufferedReader().use { it.readText() }
            val type = object : TypeToken<List<FoodDictionaryEntry>>() {}.type
            val list = Gson().fromJson<List<FoodDictionaryEntry>>(json, type)
            if (!list.isNullOrEmpty()) {
                dictionary = list
            }
            // FIX: Load learned corrections asynchronously in background to prevent blocking
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                loadLearnedCorrections(context)
            }
        } catch (e: Exception) {
            Log.w("ReceiptImportSanitizer", "loadFoodDictionary fehlgeschlagen, verwende Fallback", e)
            dictionary = fallbackDictionary
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                loadLearnedCorrections(context)
            }
        }
    }

    fun stripTrailingTaxAndSymbols(input: String): String {
        if (input.isBlank()) return input
        var text = input
        var changed = true
        while (changed) {
            val prev = text
            text = text.replace(Regex("""[\s*#%.,\-_:;!?/\\()=<>+]+$"""), "").trim()
            text = text.replace(Regex("""(?i)\s+[AB]\s+\d+\s*$"""), "").trim()
            text = text.replace(Regex("""(?i)\s+[AB12*#€]\s*$"""), "").trim()
            text = text.replace(Regex("""\s+\d{1,2}\s*$"""), "").trim()
            text = text.replace(Regex("""[\s*#%.,\-_:;!?/\\()=<>+]+$"""), "").trim()
            changed = (text != prev)
        }
        return text
    }

    private var abbreviationsCache: Map<String, String>? = null

    fun loadAbbreviations(context: Context?): Map<String, String> {
        abbreviationsCache?.let { return it }
        val map = mutableMapOf<String, String>()
        if (context != null) {
            try {
                val jsonString = context.assets.open("abbreviations.json").bufferedReader().use { it.readText() }
                val type = object : TypeToken<Map<String, String>>() {}.type
                val parsed: Map<String, String> = Gson().fromJson(jsonString, type)
                if (parsed != null) {
                    map.putAll(parsed)
                }
            } catch (e: Exception) {
                Log.w("ReceiptImportSanitizer", "Laden der Abkürzungen (abbreviations.json) fehlgeschlagen", e)
                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.SANITIZER, e.javaClass.simpleName)
            }
        }
        if (map.isEmpty()) {
            map.putAll(
                mapOf(
                    "span" to "spanische", "oli" to "Oliven", "geschn" to "geschnitten", "ger" to "gerieben",
                    "gew" to "gewürzt", "fr" to "frisch", "kl" to "klein", "gr" to "groß", "pk" to "Packung",
                    "fl" to "Flasche", "bch" to "Becher", "tom" to "Tomaten", "zwieb" to "Zwiebeln",
                    "kart" to "Kartoffeln", "papr" to "Paprika", "häh" to "Hähnchen", "hä" to "Hähnchen",
                    "rind" to "Rinder", "schw" to "Schweine", "gefl" to "Geflügel", "mil" to "Milch",
                    "jogh" to "Joghurt", "nat" to "Natur", "vollm" to "Vollmilch", "h-mil" to "H-Milch", "ms" to "mittelscharf"
                )
            )
        }
        abbreviationsCache = map
        return map
    }

    fun applyAbbreviations(text: String, context: Context? = null): String {
        val map = loadAbbreviations(context)
        var result = text
        for ((abbr, full) in map) {
            val regex = Regex("""(?i)\b${Regex.escape(abbr)}\.?\b""")
            result = result.replace(regex, full)
        }
        return result
    }

    fun smartSanitize(input: String, context: Context? = null): String {
        var text = cleanReceiptText(input, context)
        text = applyAbbreviations(text, context)
        return text
    }

    fun toTitleCase(input: String): String {
        if (input.isBlank()) return ""
        return input.trim()
            .lowercase(Locale.GERMAN)
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.split("-").joinToString("-") { part ->
                    part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.GERMAN) else it.toString() }
                }
            }
    }

    fun calculateLevenshteinDistance(lhs: CharSequence, rhs: CharSequence): Int {
        val lhsLength = lhs.length
        val rhsLength = rhs.length
        var cost = IntArray(lhsLength + 1) { it }
        var newCost = IntArray(lhsLength + 1) { 0 }
        for (i in 1..rhsLength) {
            newCost[0] = i
            for (j in 1..lhsLength) {
                val match = if (lhs[j - 1] == rhs[i - 1]) 0 else 1
                newCost[j] = minOf(
                    cost[j] + 1,
                    newCost[j - 1] + 1,
                    cost[j - 1] + match
                )
            }
            val swap = cost
            cost = newCost
            newCost = swap
        }
        return cost[lhsLength]
    }

    fun calculateSimilarity(s1: String, s2: String): Double {
        val a = s1.lowercase(Locale.ROOT).trim()
        val b = s2.lowercase(Locale.ROOT).trim()
        if (a == b) return 1.0
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = calculateLevenshteinDistance(a, b)
        return (1.0 - (dist.toDouble() / maxLen.toDouble())).coerceIn(0.0, 1.0)
    }

    fun findBestMatch(rawText: String, minSimilarity: Double = 0.80): FoodDictionaryEntry? {
        val learned = getLearnedCorrection(rawText)
        if (learned != null) {
            return FoodDictionaryEntry(learned)
        }

        val cleaned = cleanSearchTerm(rawText)
        if (cleaned.length < 3) return null

        val normalized = normalizeOcrChars(cleaned)

        var bestEntry: FoodDictionaryEntry? = null
        var maxSim = 0.0

        val currentDict = if (dictionary.isNotEmpty()) dictionary else fallbackDictionary

        for (entry in currentDict) {
            val candidates = mutableListOf(entry.name)
            candidates.addAll(entry.synonyms)
            candidates.addAll(entry.abbreviations)

            for (candidate in candidates) {
                if (cleaned.equals(candidate, ignoreCase = true) || normalized.equals(normalizeOcrChars(candidate), ignoreCase = true)) {
                    return entry
                }

                val simExact = calculateSimilarity(cleaned, candidate)
                val simNorm = calculateSimilarity(normalized, normalizeOcrChars(candidate))
                val bestSim = maxOf(simExact, simNorm)

                if (bestSim >= minSimilarity && bestSim > maxSim) {
                    maxSim = bestSim
                    bestEntry = entry
                }
            }
        }

        return bestEntry
    }

    fun correctNameWithFuzzyMatching(rawName: String): String {
        val learned = getLearnedCorrection(rawName)
        if (learned != null) return learned

        val match = findBestMatch(rawName, minSimilarity = 0.80)
        if (match != null) return match.name
        val cleaned = cleanReceiptText(rawName)
        val beautified = toTitleCase(cleaned)
        return if (beautified.isNotBlank()) beautified else rawName
    }

    private val HARD_TRANSLATIONS = mapOf(
        "schww schinken" to "Schwarzwälder Schinken",
        "knorr fix chili c car" to "Knorr Fix Chili con Carne",
        "klc.cash.cranb.mix" to "K-Classic Cashew-Cranberry-Mix",
        "klc cash cranb mix" to "K-Classic Cashew-Cranberry-Mix",
        "cash cranb mix" to "Cashew-Cranberry-Mix",
        "cash.cranb.mix" to "Cashew-Cranberry-Mix",
        "klc. royal nuts" to "K-Classic Royal Nuts",
        "klc royal nuts" to "K-Classic Royal Nuts",
        "klc.royal nuts" to "K-Classic Royal Nuts",
        "klc lachsfilet" to "K-Classic Lachsfilet",
        "kbb lachsfil" to "Lachsfilet",
        "kbb lachsfil." to "Lachsfilet",
        "kbio.bandn.500g" to "K-Bio Bandnudeln 500g",
        "kbio.bandn" to "K-Bio Bandnudeln",
        "kbio bandn" to "K-Bio Bandnudeln",
        "tradizion.speciale" to "Tradizionale Pizza Speciale",
        "tradizion speciale" to "Tradizionale Pizza Speciale",
        "kart.vfk 2,5kg" to "Speisekartoffeln vorwiegend festkochend (2,5 kg)",
        "kart.vfk" to "Speisekartoffeln vorwiegend festkochend",
        "fin.sweet chili 100g" to "Herta Finesse Sweet Chili 100g",
        "fin.sweet chili" to "Herta Finesse Sweet Chili",
        "finesse hähnchen bbq" to "Herta Finesse Hähnchenbrust BBQ",
        "finesse hähnchen bbq" to "Herta Finesse Hähnchenbrust BBQ",
        "finesse hähnbbq" to "Herta Finesse Hähnchenbrust BBQ",
        "metzgerei sb plu 602" to "Fleisch-/Wurstwaren (Theke)",
        "metzgerei sb plu" to "Fleisch-/Wurstwaren (Theke)",
        "metzgerei sb" to "Fleisch-/Wurstwaren (Theke)",
        "ma.fix bandn.lachs" to "Maggi Fix Bandnudeln mit Lachs",
        "ma fix bandn lachs" to "Maggi Fix Bandnudeln mit Lachs",
        "maggi fix carbo" to "Maggi Fix Carbonara",
        "erben grauburg." to "Erben Grauburgunder Weißwein",
        "erben grauburg" to "Erben Grauburgunder Weißwein",
        "reb.müller-thurgau" to "Rebenschoppen Müller-Thurgau",
        "reb. müller-thurgau" to "Rebenschoppen Müller-Thurgau",
        "reb müller thurgau" to "Rebenschoppen Müller-Thurgau",
        "reb. reinhessen" to "Rebenschoppen Rheinhessen",
        "reb.reinhessen" to "Rebenschoppen Rheinhessen",
        "reb reinhessen" to "Rebenschoppen Rheinhessen",
        "hähn.mini-schnitte" to "Hähnchen Mini-Schnitzel",
        "hähn.mini-schnitt" to "Hähnchen Mini-Schnitzel",
        "hähn mini schnitte" to "Hähnchen Mini-Schnitzel",
        "brotauf.tom./mozz." to "Brotaufstrich Tomate-Mozzarella",
        "brotauf.tom/mozz" to "Brotaufstrich Tomate-Mozzarella",
        "brotauf tom mozz" to "Brotaufstrich Tomate-Mozzarella",
        "knoten vanille" to "Vanille-Knoten",
        "chio popcorn süss" to "Chio Popcorn süß",
        "chio popcorn suess" to "Chio Popcorn süß",
        "ja! schlagsahne" to "ja! Schlagsahne",
        "ja schlagsahne" to "ja! Schlagsahne",
        "k.schlagsahne" to "K-Classic Schlagsahne",
        "moench.landbier" to "Mönchshof Landbier",
        "moenchshof zwick" to "Mönchshof Zwickl",
        "kochschinken o." to "Kochschinken ohne Fettrand",
        "rosenbroe. dkl" to "Rosenbrötchen dunkel",
        "rosenbroe. dkl." to "Rosenbrötchen dunkel",
        "rosenbroe dkl" to "Rosenbrötchen dunkel",
        "rosenbroe.mohn" to "Rosenbrötchen Mohn",
        "rosenbroe. mohn" to "Rosenbrötchen Mohn",
        "rosenbroe mohn" to "Rosenbrötchen Mohn",
        "rosenbroe." to "Rosenbrötchen",
        "rosenbroe" to "Rosenbrötchen",
        "karottenkruest." to "Karottenkrüstchen",
        "karottenkruest" to "Karottenkrüstchen",
        "dinkelbroetchen" to "Dinkelbrötchen",
        "kfav.v-f.brötchen" to "K-Favourites Vollkorn-Fit-Brötchen",
        "kfav.v-f.broetchen" to "K-Favourites Vollkorn-Fit-Brötchen",
        "v f brötchen" to "Vollkorn-Fit-Brötchen",
        "vollkorn kumpel" to "Vollkorn-Kumpel",
        "roggen x" to "Roggen-Ecke",
        "erdn gerös ges" to "Erdnüsse geröstet gesalzen",
        "erdn geros ges" to "Erdnüsse geröstet gesalzen",
        "h brustfilet" to "Hähnchen-Brustfilet",
        "wagner st pizza" to "Wagner Steinofen Pizza",
        "ouäse" to "Quäse",
        "gourmet perle lac" to "Gourmet Perle Lachs",
        "hähnchen-sala mi" to "Hähnchen-Salami",
        "puten-lachssc hinken" to "Puten-Lachsschinken",
        "geflügel-fleisc hwurst" to "Geflügel-Fleischwurst",
        "karottenkrüstc hen" to "Karottenkrüstchen",
        "chia-skyr-bröt chen" to "Chia-Skyr-Brötchen",
        "hähnchenbrus t" to "Hähnchenbrust",
        "exsreis" to "Expressreis",
        "gewürzs" to "Gewürzgurken",
        "BAUTZ." to "",
        "BAUTZ" to "",
        "PRES." to "",
        "PRES" to "",
        "ES." to "",
        "Fin. Hähnchenbrust C" to "Hähnchenbrust",
        "Fin. Hähnchenbrust" to "Hähnchenbrust",
        "Fin. Hähnchenbr" to "Hähnchenbrust",
        "Fin.hähnchenbr" to "Hähnchenbrust",
        "KLOSSTEIG 750 G" to "Kloßteig",
        "KLOSSTEIG" to "Kloßteig",
        "KLOßTEIG" to "Kloßteig",
        "K.Blattspinat" to "Blattspinat",
        "Hä-Geschnetzeltes" to "Hähnchen-Geschnetzeltes",
        "Harzbube Edelschi." to "Harzer Käse",
        "Gefl." to "Geflügel",
        "Edelschi." to "Edelschimmel",
        "Kn. Fixe" to "Knorr Fix",
        "TH.WQ." to "Thüringer Waldquell",
        "TH.WQ" to "Thüringer Waldquell",
        "TH WQ" to "Thüringer Waldquell",
        "Gut&G." to "Gut & Günstig",
        "Meg.feinesüssrahm" to "Meggler Feine Süßrahmbutter",
        "Wm-chia-krüstchen" to "Weltmeister Chia Krüstchen",
        "Wm-chia-kruestchen" to "Weltmeister Chia Krüstchen",
        "Alnighurt 5000 Glas" to "Almjoghurt 500g Glas",
        "Alnighurt" to "Almjoghurt",
        "Tschinken" to "Saftschinken 100g",
        "Meggl E Scheiben" to "Meggle Schmelzkäsescheiben",
        "Gp Poch Kalo" to "Gourmet Perle Katzenfutter",
        "Golr Net A L8 Carte" to "Gourmet Perle Katzenfutter",
        "Gor Net A La Carte" to "Gourmet Perle Katzenfutter",
        "Gp Poch" to "Gourmet Perle Katzenfutter"
    )

    fun repairCommonOcrTypos(input: String): String {
        if (input.isBlank()) return input
        var s = fixUmlautsAndEncoding(input)
        s = Regex("""(\p{L})3(\p{L})""").replace(s, "$1b$2")
        s = s.replace(Regex("""(?i)\bmiitel\b"""), "mittel")
            .replace(Regex("""(?i)\bkäje\b"""), "käse")
            .replace(Regex("""(?i)\bgrati\s*nkase\b"""), "Gratinkäse")
            .replace(Regex("""(?i)\bgeschh\b"""), "Geschw.")

        val ocrPatterns = listOf(
            Regex("""(?i)\b[127]itronen(saft)?\b""") to "Zitronen$1",
            Regex("""(?i)\b1tronen(saft)?\b""") to "Zitronen$1",
            Regex("""(?i)\bm[1l]lch\b|\bmi1ch\b""") to "Milch",
            Regex("""(?i)\bh[- ]?m[1l]lch\b""") to "H-Milch",
            Regex("""(?i)\bvollm[1l]lch\b""") to "Vollmilch",
            Regex("""(?i)\bbvtter\b""") to "Butter",
            Regex("""(?i)\bg0uda\b""") to "Gouda",
            Regex("""(?i)\b[0o]uäse\b""") to "Quäse",
            Regex("""(?i)\bt0maten\b""") to "Tomaten",
            Regex("""(?i)\bb4nanen\b""") to "Bananen",
            Regex("""(?i)\bj0ghurt\b""") to "Joghurt",
            Regex("""(?i)\bbr0t\b""") to "Brot",
            Regex("""(?i)\bbr0etchen\b|\bbr0tchen\b""") to "Brötchen",
            Regex("""(?i)\be1er\b""") to "Eier",
            Regex("""(?i)\b5alami\b""") to "Salami",
            Regex("""(?i)\b5chinken\b""") to "Schinken",
            Regex("""(?i)\b5ahne\b""") to "Sahne",
            Regex("""(?i)\b5enf\b""") to "Senf"
        )
        for ((rx, repl) in ocrPatterns) {
            if (rx.containsMatchIn(s)) {
                s = rx.replace(s, repl)
            }
        }
        return s
    }

    fun cleanReceiptText(rawText: String, context: Context? = null): String {
        val fixedText = repairCommonOcrTypos(fixUmlautsAndEncoding(rawText))
        val learned = getLearnedCorrection(fixedText)
        if (learned != null) return learned

        // Vollständige Wörterbuchtreffer vor der Kürzelauflösung schützen.
        HARD_TRANSLATIONS.entries.firstOrNull { it.key.equals(fixedText.trim(), true) }?.let {
            return it.value
        }
        var text = fixedText.replace('.', ' ').replace('_', ' ')
        text = applyAbbreviations(text, context)

        text = text.replace(Regex("""(?i)\b(klc|k[- ]?classic|kpur|purland|kfav|kbio|gut\s*&\s*günstig|ja!|milbona|dulano|milsani|gutes\s*land)\b""")) {
            "${it.value} "
        }
        text = text.replace(Regex("""\b\d+([.,]\d+)?\s*(kg|g|ml|l|stück|stk|st)\b""", RegexOption.IGNORE_CASE), " ")
        text = text.replace(Regex("""(?i)\b(\d+g|\d+kg|\d+ml|\d+l)\b"""), " ")

        text = splitBrandPrefixes(text)

        text = text.replace(Regex("""(?i)(\p{L}+)(\d+(?:[.,]\d+)?\s*(?:kg|g|ml|l|stk|st)\b)""")) {
            "${it.groupValues[1]} ${it.groupValues[2]}"
        }

        for ((key, value) in HARD_TRANSLATIONS) {
            text = text.replace(key, value, ignoreCase = true)
        }

        text = text.replace(Regex("""(?i)\bouäse\b"""), "Quäse")
                   .replace(Regex("""(?i)\ba?rottenkrüstc?hen\b"""), "Karottenkrüstchen")
                   .replace(Regex("""(?i)\b([a-zäöüß-]{3,})[ -](mi|hinken|hwurst|hen|chen|t)\b""")) { "${it.groupValues[1]}${it.groupValues[2]}" }

        text = text.replace(',', ' ')

        text = text.replace(Regex("""^#\d+.*""", RegexOption.IGNORE_CASE), "")
                   .replace(Regex("""#\d+"""), "")

        text = text.replace(Regex("""\s+\d+[,.]\d{2}\s*[A-Za-z0-9*#€]?\s*$"""), "")
                   .replace(Regex("""\d+[,.]\d{2}\s*€?"""), "")
                   .replace(Regex("""\s+[AB12*#€0-9]\s*$"""), "")

        text = text.replace(Regex("""\b\d+([.,]\d+)?%\b"""), "")
                   .replace(Regex("""^\s*\d+\s*[*xX]\s*""", RegexOption.IGNORE_CASE), "")
                   .replace(Regex("""\b\d+\s*[*xX]\b""", RegexOption.IGNORE_CASE), "")

        text = text.replace(Regex("""(?i)\b(k[- ]?classic|kpur|kfav|k|allg\s*büble|allg|büble|purland|spreewh|meg|bautz|dit|fin|pres|möv)\b"""), " ")
                   .replace(Regex("""(?i)\b(xxl|disc|gem|ms\s+l|ger\d+g|\d+g|\d+kg|\d+ml|\d+l)\b"""), " ")
        
        if (Regex("""(?i)\b(?:metzgerei|fleischtheke|fleisch|wurst)\b.*\bplu\b|\bmetzgerei.*plu.*""").containsMatchIn(fixedText) ||
            Regex("""(?i)\bmetzgerei.*plu.*""").containsMatchIn(text)
        ) {
            return "Fleisch-/Wurstwaren (Theke)"
        }
        if (Regex("""(?i)\bkäse.*\bplu\b""").containsMatchIn(fixedText)) {
            return "Käsewaren (Theke)"
        }
        if (Regex("""(?i)\bfisch.*\bplu\b""").containsMatchIn(fixedText)) {
            return "Fischwaren (Theke)"
        }
        if (Regex("""(?i)\b(?:obst|gemüse)\b.*\bplu\b""").containsMatchIn(fixedText)) {
            return "Obst & Gemüse (Theke)"
        }
        if (Regex("""(?i)\b(?:bäckerei|backshop|backwaren)\b.*\bplu\b""").containsMatchIn(fixedText)) {
            return "Backwaren (Theke)"
        }
        text = text.replace(Regex("""(?i)\b(plu\s*\d+|metzgerei\s*sb|obst\s*plu|gemüse\s*plu)\b"""), " ")

        var cleaned = text.replace(Regex("""[-*+_/\\():;!?#,="'<>]"""), " ")
                          .replace(Regex("""\s+"""), " ")
                          .trim()

        cleaned = cleaned.replace(Regex("""(?i)h\s+milch"""), "H-Milch")
                         .replace(Regex("""(?i)hähnchen\s+brustfilet"""), "Hähnchen-Brustfilet")
                         .replace(Regex("""(?i)puten\s+lachsschinken"""), "Puten-Lachsschinken")
                         .replace(Regex("""(?i)hähnchen\s+salami"""), "Hähnchen-Salami")
                         .replace(Regex("""(?i)geflügel\s+fleischwurst"""), "Geflügel-Fleischwurst")
                         .replace(Regex("""(?i)chia\s+skyr\s+brötchen"""), "Chia-Skyr-Brötchen")
                         .replace(Regex("""(?i)cashew\s+cranberry\s+mix"""), "Cashew-Cranberry-Mix")
                         .replace(Regex("""(?i)vollkorn\s+kumpel"""), "Vollkorn-Kumpel")
                         .replace(Regex("""(?i)roggen\s+ecke"""), "Roggen-Ecke")

        cleaned = cleaned.replace(Regex("""\b(\p{L}+)\s+\1\b""", RegexOption.IGNORE_CASE), "$1")
        cleaned = stripTrailingTaxAndSymbols(cleaned)

        if (cleaned.length < 3) return ""

        return cleaned
    }

    fun intelligentSanitize(input: String): String {
        var text = fixUmlautsAndEncoding(input).lowercase(Locale.GERMAN)
        
        text = text.replace(Regex("""\b(klc|ja!|ja)\b"""), " ")
        text = text.replace(Regex("""\b\d+([.,]\d+)?\s*(g|kg|ml|l)\b"""), " ")
        text = text.replace(Regex("""[.,*\-]"""), " ")
        
        val stopWords = setOf("der", "die", "das", "mit", "im", "in", "für", "von", "und", "aus", "bei", "den", "dem")
        val words = text.split(Regex("""\s+""")).filter { it.isNotBlank() && it !in stopWords }
        
        return words.joinToString(" ")
    }

    @Deprecated("Use cleanReceiptText instead", ReplaceWith("cleanReceiptText(rawName)"))
    fun cleanSearchTerm(rawName: String): String {
        val result = cleanReceiptText(rawName)
        return if (Regex("""\bMS\b""").containsMatchIn(rawName))
            result.replace(Regex("""\bmittelscharf\b"""), "MS") else result
    }

    fun isFoodItem(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT).trim()
        if (lower.isBlank()) return false
        if (lower.contains("sie sparen") || lower.contains("oder eur") || lower.contains("gespart")) return false
        if (learnedCorrections.containsKey(lower)) return true

        val nonFoodTerms = setOf(
            "papiertragetasche", "tragetasche", "knotenbeutel", "permanenttasche", "einkaufstasche", "einkaufstüte", "einkaufstuete",
            "müllbeutel", "muellbeutel", "müllsack", "gefrierbeutel", "alufolie", "frischhaltefolie", "backpapier",
            "küchenrolle", "kuechenrolle", "toilettenpapier", "klopapier", "taschentücher", "taschentuecher", "feuchttücher", "kosmetiktücher", "wattepads",
            "zahnpasta", "zahnbürste", "shampoo", "duschgel", "haarspray", "haargel", "deodorant",
            "spülmittel", "spuelmittel", "waschmittel", "weichspüler", "weichspueler", "geschirrspültabs", "allzweckreiniger", "scheibenklar", "glasreiniger", "wc-reiniger",
            "batterie", "batterien", "glühbirne", "gluehbirne", "zigaretten", "tabak", "feuerzeug", "zeitung", "zeitschrift",
            "blumenstrauss", "topfpflanze", "schnittblumen", "blumenerde", "gutschein", "geschenkkarte"
        )
        if (nonFoodTerms.any { lower.contains(it) }) return false
        return true
    }

    fun mergeBrokenSyllables(input: String): String {
        if (input.isBlank()) return input
        var merged = fixUmlautsAndEncoding(input)
        merged = merged.replace(Regex("""(\p{L}{2,})-\s*[\r\n]+\s*(\p{Ll}{2,})"""), "$1$2")
        merged = merged.replace(Regex("""[\r\n]+"""), " ")
        merged = merged.replace(
            Regex("""(?i)\b([a-zäöüß]{3,})\s+(chen|lein|würstchen|wurst|schinken|filet|käse|kaese|brot|brötchen|milch|saft|quark)\b""")
        ) { m ->
            val left = m.groupValues[1]
            val right = m.groupValues[2].lowercase(Locale.GERMAN)
            if (left.lowercase(Locale.GERMAN) in setOf("bio", "frisch", "voll", "fein", "gut")) {
                "${m.groupValues[1]} ${m.groupValues[2]}"
            } else {
                "$left$right"
            }
        }
        return merged.replace(Regex("""\s+"""), " ").trim()
    }

    fun isolateBrandAndCoreQuery(input: String, supermarket: String?): Pair<String?, String> {
        var working = mergeBrokenSyllables(input)
        val marketLower = supermarket?.lowercase(Locale.GERMAN).orEmpty()
        var isolatedBrand: String? = null

        fun stripAndCapture(regex: Regex, canonicalBrand: String) {
            if (isolatedBrand == null && regex.containsMatchIn(working)) {
                isolatedBrand = canonicalBrand
                working = working.replace(regex, " ")
            }
        }

        when {
            marketLower.contains("kaufland") -> {
                stripAndCapture(Regex("""(?i)\b(?:kbio|k-bio)\b[.\-_]?"""), "K-Bio")
                stripAndCapture(Regex("""(?i)\b(?:kfav|k-favourites|k-favoriten)\b[.\-_]?"""), "K-Favourites")
                stripAndCapture(Regex("""(?i)\b(?:kpur|k-purland|purland)\b[.\-_]?"""), "K-Purland")
                stripAndCapture(Regex("""(?i)\b(?:klc|k-classic|k\.classic)\b[.\-_]?"""), "K-Classic")
            }
            marketLower.contains("edeka") -> {
                stripAndCapture(Regex("""(?i)\b(?:gut\s*&\s*günstig|gut&g|g&g)\b[.\-_]?"""), "Gut & Günstig")
                stripAndCapture(Regex("""(?i)\bedeka\s*bio\b[.\-_]?"""), "EDEKA Bio")
            }
            marketLower.contains("rewe") -> {
                stripAndCapture(Regex("""(?i)\bja!\s*|\bja\b(?=\s+\p{L})"""), "ja!")
                stripAndCapture(Regex("""(?i)\brewe\s*beste\s*wahl\b[.\-_]?"""), "REWE Beste Wahl")
                stripAndCapture(Regex("""(?i)\brewe\s*bio\b[.\-_]?"""), "REWE Bio")
                stripAndCapture(Regex("""(?i)\brewe\s*feine\s*welt\b[.\-_]?"""), "REWE Feine Welt")
            }
            marketLower.contains("lidl") -> {
                stripAndCapture(Regex("""(?i)\bmilbona\b[.\-_]?"""), "Milbona")
                stripAndCapture(Regex("""(?i)\bdulano\b[.\-_]?"""), "Dulano")
                stripAndCapture(Regex("""(?i)\bcrownfield\b[.\-_]?"""), "Crownfield")
            }
            marketLower.contains("netto") -> {
                stripAndCapture(Regex("""(?i)\b(?:biobio|bio-bio)\b[.\-_]?"""), "BioBio")
                stripAndCapture(Regex("""(?i)\bgutes\s*land\b[.\-_]?"""), "Gutes Land")
            }
            marketLower.contains("aldi") -> {
                stripAndCapture(Regex("""(?i)\bmilsani\b[.\-_]?"""), "Milsani")
                stripAndCapture(Regex("""(?i)\bmilsa\b[.\-_]?"""), "Milsa")
                stripAndCapture(Regex("""(?i)\bgut\s*bio\b[.\-_]?"""), "GUT bio")
                stripAndCapture(Regex("""(?i)\btandil\b[.\-_]?"""), "Tandil")
                stripAndCapture(Regex("""(?i)\bcucina\b[.\-_]?"""), "Cucina")
                stripAndCapture(Regex("""(?i)\bgoldähren\b|\bgoldaehren\b[.\-_]?"""), "Goldähren")
                stripAndCapture(Regex("""(?i)\bwiesenhof\b[.\-_]?"""), "Wiesenhof")
                stripAndCapture(Regex("""(?i)\brio\s*d['’]?oro\b[.\-_]?"""), "Rio D'Oro")
            }
        }

        val isBakingFinesse = Regex("""(?i)\b(?:orange|zitrone|vanille|bourbon|aroma|back|oetk)""").containsMatchIn(working)
        val knownBrands = buildList {
            add(Regex("""(?i)\bgutfried\b|\bgutfr\.?\b""") to "Gutfried")
            if (!isBakingFinesse) {
                add(Regex("""(?i)\bherta\s+finesse\b|\bherta\b|\bfinesse\b(?=\s+(?:hähnchen|pute|schinken|sweet|bbq|kräuter|paprika|geflügel))|\bfin\.(?=\s*(?:hähn|pute|schink|sweet))""") to "Herta Finesse")
            }
            add(Regex("""(?i)\bweihenstephan\b|\bweih\.?\b""") to "Weihenstephan")
            add(Regex("""(?i)\bbärenmarke\b|\bbärenm\.?\b""") to "Bärenmarke")
            add(Regex("""(?i)\behrmann\b|\behr\.?\b""") to "Ehrmann")
            add(Regex("""(?i)\bexquisa\b""") to "Exquisa")
            add(Regex("""(?i)\bmeggle\b|\bmeggl?\.?\b""") to "Meggle")
            add(Regex("""(?i)\blandliebe\b|\bll\b(?=\s+land)""") to "Landliebe")
            add(Regex("""(?i)\bmilram\b|\bmilr\.?\b""") to "Milram")
            add(Regex("""(?i)\bdr\.?\s*oetker\b|\boetk\.?\b""") to "Dr. Oetker")
            add(Regex("""(?i)\bdelverde\b|\bdelv\.?\b""") to "Delverde")
            add(Regex("""(?i)\bbautz'?ner\b|\bbautz\.?\b""") to "Bautz'ner")
            add(Regex("""(?i)\bmaggi\b|\bma\.?(?=\s*fix)""") to "Maggi")
            add(Regex("""(?i)\bknorr\b|\bkn\.?(?=\s*fix)""") to "Knorr")
            add(Regex("""(?i)\bwagner\b""") to "Wagner")
        }
        working = repairCommonOcrTypos(working)
        for ((rx, brandName) in knownBrands) {
            stripAndCapture(rx, brandName)
        }

        val coreCleaned = cleanReceiptText(working).ifBlank { cleanReceiptText(input) }
        return isolatedBrand to coreCleaned
    }

    suspend fun loadUserHistoryWeights(context: Context): Map<String, Int> = withContext(Dispatchers.IO) {
        val freq = HashMap<String, Int>()
        try {
            val dao = AppDatabase.getDatabase(context).fridgeItemDao()
            val allNames = buildList {
                addAll(try { dao.getAllFridgeItemNamesSync() } catch (e: Throwable) { Log.w("ReceiptImportSanitizer", "getAllFridgeItemNamesSync fehlgeschlagen", e); emptyList() })
                addAll(try { dao.getAllPriceHistoryNamesSync() } catch (e: Throwable) { Log.w("ReceiptImportSanitizer", "getAllPriceHistoryNamesSync fehlgeschlagen", e); emptyList() })
                addAll(try { dao.getAllConsumptionPatternNamesSync() } catch (e: Throwable) { Log.w("ReceiptImportSanitizer", "getAllConsumptionPatternNamesSync fehlgeschlagen", e); emptyList() })
            }
            for (raw in allNames) {
                val key = raw.lowercase(Locale.GERMAN).trim()
                if (key.length >= 3) {
                    freq[key] = (freq[key] ?: 0) + 1
                }
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.SANITIZER, e.javaClass.simpleName)
        }
        freq
    }

    private fun computeHistoryBoost(candidateName: String, historyWeights: Map<String, Int>): Double {
        if (historyWeights.isEmpty()) return 0.0
        val lower = candidateName.lowercase(Locale.GERMAN).trim()
        val exactHits = historyWeights[lower] ?: 0
        if (exactHits > 0) {
            return (0.18 + minOf(exactHits, 5) * 0.02)
        }
        val partialHit = historyWeights.entries.firstOrNull { (histName, count) ->
            count > 0 && histName.length >= 4 && (lower.contains(histName) || histName.contains(lower))
        }
        return if (partialHit != null) 0.12 else 0.0
    }

    // FIX: Replace runBlocking with suspend fun and withContext(Dispatchers.IO)
    suspend fun searchMarketFtsStage5And6(
        context: Context,
        coreQuery: String,
        fullQuery: String,
        supermarket: String?,
        historyWeights: Map<String, Int> = emptyMap()
    ): Pair<MarketProductEntry, Float>? {
        val effectiveQuery = coreQuery.ifBlank { fullQuery }
        if (effectiveQuery.length < 3 || effectiveQuery.contains("(Theke)", ignoreCase = true)) return null

        val tokens = effectiveQuery
            .replace(Regex("""[^a-zA-Z0-9äöüÄÖÜß\s]"""), " ")
            .split(Regex("""\s+"""))
            .map { it.trim() }
            .filter { it.length >= 3 }
        if (tokens.isEmpty()) return null

        val marketKey = supermarket?.lowercase(Locale.GERMAN)?.let { m ->
            when {
                m.contains("kaufland") -> "kaufland"
                m.contains("rewe") -> "rewe"
                m.contains("lidl") -> "lidl"
                m.contains("edeka") -> "edeka"
                m.contains("aldi") -> "aldi"
                m.contains("netto") -> "netto"
                m.contains("penny") -> "penny"
                m.contains("globus") -> "globus"
                else -> null
            }
        }

        return try {
            withContext(Dispatchers.IO) {
                val dao = MarketProductDatabase.getInstance(context).marketProductDao()
                val ftsQuery = tokens.take(3).joinToString(" ") { "$it*" }
                val ftsCandidates = try {
                    dao.searchMarketProductsFtsOptionalMarket(ftsQuery, marketKey)
                        .ifEmpty { dao.searchMarketProductsFts(ftsQuery) }
                } catch (e: Throwable) {
                    Log.w("ReceiptImportSanitizer", "FTS search optional market fehlgeschlagen", e)
                    val mainWord = tokens.maxByOrNull { it.length } ?: return@withContext null
                    try {
                        dao.searchMarketProductsFts("$mainWord*")
                    } catch (e2: Throwable) {
                        Log.w("ReceiptImportSanitizer", "FTS mainWord search fehlgeschlagen", e2)
                        dao.searchMarketProductsLike(mainWord)
                    }
                }

                var bestEntry: MarketProductEntry? = null
                var bestScore = 0.0
                for (entry in ftsCandidates) {
                    if ((entry.cleanName.contains("stapelchips", ignoreCase = true) || entry.cleanName.contains("pringles", ignoreCase = true)) &&
                        !fullQuery.contains("stapelchips", ignoreCase = true) && !fullQuery.contains("pringles", ignoreCase = true)
                    ) {
                        continue
                    }

                    val baseSim = maxOf(
                        calculateSimilarity(effectiveQuery, entry.cleanName),
                        calculateSimilarity(fullQuery, entry.cleanName),
                        calculateSimilarity(fullQuery, entry.receiptPattern)
                    )
                    val exactNounMatch = ProductImageResolver.isStrictOffImageMatch(effectiveQuery, entry.cleanName, entry.category)
                    if (baseSim < 0.85 && !(baseSim >= 0.80 && exactNounMatch)) continue
                    if (!exactNounMatch && baseSim < 0.92) continue

                    val sameMarketBonus = if (marketKey != null && entry.market.equals(marketKey, ignoreCase = true)) 0.12 else 0.0
                    val historyBonus = computeHistoryBoost(entry.cleanName, historyWeights)
                    val totalScore = baseSim + sameMarketBonus + historyBonus
                    if (totalScore > bestScore) {
                        bestScore = totalScore
                        bestEntry = entry
                    }
                }

                bestEntry?.let { hit ->
                    val conf = (bestScore.coerceIn(0.86, 0.98)).toFloat()
                    hit to conf
                }
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Log.w("ReceiptImportSanitizer", "searchMarketFtsStage5And6 fehlgeschlagen", e)
            null
        }
    }

    // FIX: Make searchMarketFtsStage2 suspend
    suspend fun searchMarketFtsStage2(context: Context, cleanedQuery: String, supermarket: String?): MarketProductEntry? {
        return searchMarketFtsStage5And6(context, cleanedQuery, cleanedQuery, supermarket)?.first
    }

    fun isValidOffProductNameMatch(cleanedSearchTerm: String, offProductName: String?): Boolean {
        if (offProductName.isNullOrBlank() || cleanedSearchTerm.isBlank()) return false

        val genericBrandStopWords = setOf(
            "classic", "beste", "wahl", "favoriten", "favourites", "original",
            "günstig", "guenstig", "frisch", "feine", "welt", "marke", "vital", "aktiv"
        )

        val termLower = cleanedSearchTerm.lowercase(Locale.ROOT)
        val offLower = offProductName.lowercase(Locale.ROOT)

        val termWords = termLower.split(Regex("""\s+""")).filter { it.length >= 4 && it !in genericBrandStopWords }
        val offWords = offLower.split(Regex("""\s+""")).filter { it.length >= 4 && it !in genericBrandStopWords }

        if (termWords.isEmpty() || offWords.isEmpty()) return true

        return termWords.any { tw -> offWords.any { ow -> tw == ow || calculateSimilarity(tw, ow) >= 0.85 } }
    }

    suspend fun runEightStagePipeline(
        context: Context,
        rawProducts: List<Product>,
        apiKey: String? = null,
        onProgressUpdate: ((String) -> Unit)? = null
    ): List<Product> = withContext(Dispatchers.IO) {
        try {
            loadLearnedCorrections(context)
            val historyWeights = loadUserHistoryWeights(context)

            val syllableMergedInputs = rawProducts.map { p ->
                val mergedRaw = mergeBrokenSyllables(p.rawText ?: p.name)
                p.copy(
                    name = mergeBrokenSyllables(p.name),
                    rawText = mergedRaw
                )
            }

            val basePrepared = prepareForImport(context, syllableMergedInputs, onProgressUpdate).toMutableList()
            if (basePrepared.isEmpty()) return@withContext emptyList()

            val lockedStage3 = BooleanArray(basePrepared.size)
            val resolvedStage5And6 = BooleanArray(basePrepared.size)
            val unclearBatch = LinkedHashMap<Int, String>()

            basePrepared.forEachIndexed { idx, prod ->
                onProgressUpdate?.invoke("Katalogabgleich: Artikel ${idx + 1} von ${basePrepared.size}")
                val rawSource = prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name

                val stage3Hit = resolveStage1LearnedOrEan(rawSource, prod.name, prod.barcode)
                if (stage3Hit != null) {
                    lockedStage3[idx] = true
                    basePrepared[idx] = prod.copy(name = stage3Hit, confidence = 1.0f)
                    return@forEachIndexed
                }

                if (isAlreadyWellFormedName(prod.name, rawSource)) {
                    resolvedStage5And6[idx] = true
                    basePrepared[idx] = prod.copy(confidence = 0.94f)
                    return@forEachIndexed
                }

                val (isolatedBrand, coreQuery) = isolateBrandAndCoreQuery(rawSource, prod.supermarket)

                val ftsHit = searchMarketFtsStage5And6(
                    context = context,
                    coreQuery = coreQuery,
                    fullQuery = cleanReceiptText(rawSource),
                    supermarket = prod.supermarket,
                    historyWeights = historyWeights
                )

                if (ftsHit != null) {
                    resolvedStage5And6[idx] = true
                    val (entry, conf) = ftsHit
                    val enrichedName = if (!isolatedBrand.isNullOrBlank() && !entry.cleanName.contains(isolatedBrand, ignoreCase = true)) {
                        "$isolatedBrand ${entry.cleanName}".trim()
                    } else {
                        entry.cleanName
                    }
                    basePrepared[idx] = prod.copy(
                        name = enrichedName,
                        category = entry.category.ifBlank { prod.category },
                        defaultStorage = entry.defaultStorage.ifBlank { prod.defaultStorage ?: "Kühlschrank" },
                        expiryDays = entry.defaultShelfLifeDays.takeIf { it > 0 } ?: prod.expiryDays,
                        confidence = conf
                    )
                } else {
                    val isAbbrev = looksAbbreviatedOrUnclear(prod.name, rawSource)
                    val historyBoost = computeHistoryBoost(prod.name, historyWeights)
                    val fallbackConf = when {
                        prod.name.contains("(Theke)", ignoreCase = true) -> 0.92f
                        !isAbbrev && historyBoost > 0.0 -> 0.91f
                        !isAbbrev && findBestMatch(prod.name, minSimilarity = 0.85) != null -> 0.90f
                        isAbbrev -> 0.68f
                        else -> 0.78f
                    }
                    val displayWithBrand = if (!isolatedBrand.isNullOrBlank() && !prod.name.contains(isolatedBrand, ignoreCase = true)) {
                        "$isolatedBrand ${prod.name}".trim()
                    } else {
                        prod.name
                    }
                    basePrepared[idx] = prod.copy(name = displayWithBrand, confidence = fallbackConf)
                    if (fallbackConf < 0.85f) {
                        unclearBatch[idx] = rawSource
                    }
                }
            }

            basePrepared
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Log.w("ReceiptImportSanitizer", "runFourStageCascade stage4 fehlgeschlagen", e)
            try { prepareForImport(context, rawProducts) } catch (e2: Throwable) { if (e2 is CancellationException) throw e2; Log.w("ReceiptImportSanitizer", "prepareForImport fallback fehlgeschlagen", e2); rawProducts }
        }
    }

    suspend fun runFourStageCascade(
        context: Context,
        rawProducts: List<Product>,
        apiKey: String? = null,
        onProgressUpdate: ((String) -> Unit)? = null
    ): List<Product> = runEightStagePipeline(context, rawProducts, apiKey, onProgressUpdate)

    // FIX: Replace runBlocking with suspend fun and withContext(Dispatchers.IO)
    suspend fun smartGuessFromDb(rawText: String, context: Context): MarketDictionaryEntry? {
        val cleaned = cleanReceiptText(rawText)
        if (cleaned.length < 4) return null
        val stopWords = setOf("der", "die", "das", "mit", "im", "in", "für", "von", "und", "aus", "bei", "den", "dem", "zum", "zur")
        val words = cleaned.split(Regex("""\s+"""))
            .map { it.trim() }
            .filter { it.length >= 4 && it.lowercase(Locale.ROOT) !in stopWords }

        val candidateWords = words.sortedByDescending { it.length }
        for (word in candidateWords) {
            try {
                var foundEntry: MarketProductEntry? = null
                // FIX: Replace runBlocking with withContext(Dispatchers.IO)
                withContext(Dispatchers.IO) {
                    val dao = MarketProductDatabase.getInstance(context).marketProductDao()
                    val likeResults = dao.searchTop5MarketProductsLike(word)
                    foundEntry = likeResults.firstOrNull { candidate ->
                        val notFalseStapelchips = !(
                            (candidate.cleanName.contains("stapelchips", ignoreCase = true) || candidate.cleanName.contains("pringles", ignoreCase = true)) &&
                                !cleaned.contains("stapelchips", ignoreCase = true) && !cleaned.contains("pringles", ignoreCase = true)
                            )
                        notFalseStapelchips &&
                            calculateSimilarity(cleaned, candidate.cleanName) >= 0.85 &&
                            ProductImageResolver.isStrictOffImageMatch(cleaned, candidate.cleanName, candidate.category)
                    }
                }
                if (foundEntry != null) {
                    // FIX: Remove non-null assertion (!!) and replace with safe null check (let)
                    return foundEntry?.let { entry ->
                        MarketDictionaryEntry(
                            receipt_pattern = entry.receiptPattern,
                            clean_name = entry.cleanName,
                            category = entry.category,
                            default_storage = entry.defaultStorage,
                            default_shelf_life_days = entry.defaultShelfLifeDays
                        )
                    }
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                Log.w("ReceiptImportSanitizer", "smartGuessFromDb Suchwort '$word' fehlgeschlagen", e)
                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.SANITIZER, e.javaClass.simpleName)
            }
        }
        return null
    }

    fun prepareForImport(products: List<Product>): List<Product> = products
        .asSequence()
        .filter { product ->
            val cleanNameUpper = product.name.uppercase(Locale.ROOT).trim()
            val isGarbage = cleanNameUpper.matches(Regex("""^DE\d+.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^UST[-.\s]*ID.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^ST[-.\s]*NR.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^TSE.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^BELEG.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^KASSE.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^BON\d+.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^NR\.?\s*\d+.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^PREIS.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^\d{5}\s+[A-ZÄÖÜß-]+$""")) ||
                cleanNameUpper.matches(Regex("""^\d+\s*(KG|G|ML|L|STÜCK|STK|ST)$""")) ||
                cleanNameUpper.contains("PFANDARTIKEL") ||
                cleanNameUpper.contains("PFAND") || cleanNameUpper.contains("LEERGUT") ||
                cleanNameUpper.contains("MEHRWEG") || cleanNameUpper.contains("EINWEG") || cleanNameUpper.contains("DPG") ||
                cleanNameUpper.contains("MW-PFAND") || cleanNameUpper.contains("EINWEGPFAND") ||
                cleanNameUpper.contains("ERREICHTE ERSPARNIS") || cleanNameUpper.contains("AKTIONSERSPARNIS") ||
                cleanNameUpper.contains("PAYBACK") || cleanNameUpper.matches(Regex("""^\*+\s*$""")) ||
                cleanNameUpper.matches(Regex("""^\*+\s*PFAND.*""")) ||
                cleanNameUpper.contains("TEL.") || cleanNameUpper.contains("TEL:") || cleanNameUpper.contains("TEL ") ||
                cleanNameUpper.startsWith("TEL") || cleanNameUpper.matches(Regex("""^0\d{3,5}[/-]?\d+.*""")) ||
                cleanNameUpper.contains("GMBH") || cleanNameUpper.contains("FILIALE") ||
                cleanNameUpper.contains("STRASSE") || cleanNameUpper.contains("STR.") ||
                cleanNameUpper.contains("FAX") || cleanNameUpper.contains("K CARD") ||
                cleanNameUpper.contains("RABATT") || cleanNameUpper.contains("KARTENZAHLUNG") ||
                cleanNameUpper.contains("EC-KARTE") || cleanNameUpper.contains("GIROCARD") ||
                cleanNameUpper.contains("VISA") || cleanNameUpper.contains("MASTERCARD") ||
                cleanNameUpper.contains("GUTSCHRIFT") || cleanNameUpper.contains("GUTSCHEIN") || cleanNameUpper.contains("COUPON") ||
                cleanNameUpper.contains("STEUER") || cleanNameUpper.contains("MWST") || cleanNameUpper.contains(Regex("""\bUST\b""")) || // FIX: Use word boundary regex for UST
                cleanNameUpper.contains("BRUTTO") || cleanNameUpper.contains("NETTO") ||
                cleanNameUpper.contains("PAPIERTRAGETASCHE") || cleanNameUpper.contains("KNOTENBEUTEL") ||
                cleanNameUpper.contains("TRAGETASCHE") || cleanNameUpper.contains("EINKAUFSTÜTE") || cleanNameUpper.contains("EINKAUFSTUETE") ||
                cleanNameUpper.contains("DATUM") || cleanNameUpper.contains("UHRZEIT") ||
                cleanNameUpper.matches(Regex("""\d{2}[./]\d{2}[./]\d{2,4}.*""")) ||
                cleanNameUpper == "EUR" || cleanNameUpper == "BAR" ||
                cleanNameUpper == "SUMME" || cleanNameUpper.startsWith("SUMME ") ||
                cleanNameUpper == "GESAMT" || cleanNameUpper.startsWith("GESAMT ") ||
                cleanNameUpper == "WEIMAR" || cleanNameUpper == "ISSERSTEDT"

            product.name.length >= 3 &&
                product.name != "___IGNORE___" &&
                product.price in 0.01..399.99 &&
                !isGarbage &&
                isFoodItem(product.name)
        }
        .map { product ->
            val originalRaw = product.rawText?.trim()?.takeIf { it.isNotBlank() } ?: product.name.trim()
            val (extractedQty, extractedUnit) = extractQuantityAndUnit(originalRaw, product.quantity, product.unit)

            var safeQty = extractedQty
            val maxAllowedQty = if (extractedUnit in setOf("g", "ml")) 10000 else 98
            if (safeQty > maxAllowedQty || safeQty <= 0) safeQty = 1

            val stage1Match = resolveStage1LearnedOrEan(originalRaw, product.name.trim(), product.barcode)

            val sanitizedRaw = sanitizeBySupermarket(originalRaw, product.supermarket)
            val cleanedStage2 = cleanReceiptText(sanitizedRaw).ifBlank { cleanReceiptText(originalRaw) }
            val trimmedName = splitBrandPrefixes(product.name.trim())
            val isAlreadyClean = trimmedName.lowercase(Locale.ROOT) in setOf(
                "milch", "frischmilch", "h-milch", "butter", "käse", "brot", "eier", "reis", "wasser", "bier", "gurke", "tomaten", "äpfel", "bananen",
                "fleisch-/wurstwaren (theke)", "obst & gemüse (theke)", "backwaren (theke)"
            ) || cleanedStage2.contains("(Theke)", ignoreCase = true)

            val rawCalculatedName = when {
                stage1Match != null -> stage1Match
                cleanedStage2.contains("(Theke)", ignoreCase = true) -> cleanedStage2
                isAlreadyClean -> trimmedName
                else -> {
                    val beautified = toTitleCase(stripTrailingTaxAndSymbols(cleanedStage2))
                    if (beautified.isNotBlank()) beautified else originalRaw
                }
            }
            val finalName = if (stage1Match != null || rawCalculatedName.contains("(Theke)")) {
                rawCalculatedName
            } else {
                toTitleCase(stripTrailingTaxAndSymbols(rawCalculatedName)).ifBlank { rawCalculatedName }
            }

            product.copy(name = finalName, quantity = safeQty, unit = extractedUnit)
        }
        .groupBy { it.copy(id = "", name = it.name.lowercase(Locale.GERMAN), quantity = 0, updatedAt = 0L) }
        .values.flatMap { lines ->
            val quantity = lines.sumOf { it.quantity.toLong() }
            if (lines.size == 1 || quantity > Int.MAX_VALUE) lines
            else listOf(lines.first().copy(quantity = quantity.toInt(), price = lines.sumOf { it.price }))
        }

    // FIX: Suspend version of prepareForImport using withContext(Dispatchers.IO)
    suspend fun prepareForImport(
        context: Context,
        products: List<Product>,
        onProgressUpdate: ((String) -> Unit)? = null
    ): List<Product> = withContext(Dispatchers.IO) {
        val filtered = mutableListOf<Product>()
        for ((index, product) in products.withIndex()) {
            onProgressUpdate?.invoke("Artikelnamen prüfen: ${index + 1} von ${products.size}")
            val cleanNameUpper = product.name.uppercase(Locale.ROOT).trim()
            val isGarbage = cleanNameUpper.matches(Regex("""^DE\d+.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^UST[-.\s]*ID.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^ST[-.\s]*NR.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^TSE.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^BELEG.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^KASSE.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^BON\d+.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^NR\.?\s*\d+.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^PREIS.*""", RegexOption.IGNORE_CASE)) ||
                cleanNameUpper.matches(Regex("""^\d{5}\s+[A-ZÄÖÜß-]+$""")) ||
                cleanNameUpper.matches(Regex("""^\d+\s*(KG|G|ML|L|STÜCK|STK|ST)$""")) ||
                cleanNameUpper.contains("PFANDARTIKEL") ||
                cleanNameUpper.contains("PFAND") || cleanNameUpper.contains("LEERGUT") ||
                cleanNameUpper.contains("MEHRWEG") || cleanNameUpper.contains("EINWEG") || cleanNameUpper.contains("DPG") ||
                cleanNameUpper.contains("MW-PFAND") || cleanNameUpper.contains("EINWEGPFAND") ||
                cleanNameUpper.contains("ERREICHTE ERSPARNIS") || cleanNameUpper.contains("AKTIONSERSPARNIS") ||
                cleanNameUpper.contains("PAYBACK") || cleanNameUpper.matches(Regex("""^\*+\s*$""")) ||
                cleanNameUpper.matches(Regex("""^\*+\s*PFAND.*""")) ||
                cleanNameUpper.contains("TEL.") || cleanNameUpper.contains("TEL:") || cleanNameUpper.contains("TEL ") ||
                cleanNameUpper.startsWith("TEL") || cleanNameUpper.matches(Regex("""^0\d{3,5}[/-]?\d+.*""")) ||
                cleanNameUpper.contains("GMBH") || cleanNameUpper.contains("FILIALE") ||
                cleanNameUpper.contains("STRASSE") || cleanNameUpper.contains("STR.") ||
                cleanNameUpper.contains("FAX") || cleanNameUpper.contains("K CARD") ||
                cleanNameUpper.contains("RABATT") || cleanNameUpper.contains("KARTENZAHLUNG") ||
                cleanNameUpper.contains("EC-KARTE") || cleanNameUpper.contains("GIROCARD") ||
                cleanNameUpper.contains("VISA") || cleanNameUpper.contains("MASTERCARD") ||
                cleanNameUpper.contains("GUTSCHRIFT") || cleanNameUpper.contains("GUTSCHEIN") || cleanNameUpper.contains("COUPON") ||
                cleanNameUpper.contains("STEUER") || cleanNameUpper.contains("MWST") || cleanNameUpper.contains(Regex("""\bUST\b""")) || // FIX: Use word boundary regex for UST
                cleanNameUpper.contains("BRUTTO") || cleanNameUpper.contains("NETTO") ||
                cleanNameUpper.contains("PAPIERTRAGETASCHE") || cleanNameUpper.contains("KNOTENBEUTEL") ||
                cleanNameUpper.contains("TRAGETASCHE") || cleanNameUpper.contains("EINKAUFSTÜTE") || cleanNameUpper.contains("EINKAUFSTUETE") ||
                cleanNameUpper.contains("DATUM") || cleanNameUpper.contains("UHRZEIT") ||
                cleanNameUpper.matches(Regex("""\d{2}[./]\d{2}[./]\d{2,4}.*""")) ||
                cleanNameUpper == "EUR" || cleanNameUpper == "BAR" ||
                cleanNameUpper == "SUMME" || cleanNameUpper.startsWith("SUMME ") ||
                cleanNameUpper == "GESAMT" || cleanNameUpper.startsWith("GESAMT ") ||
                cleanNameUpper == "WEIMAR" || cleanNameUpper == "ISSERSTEDT"

            val isValid = product.name.length >= 3 &&
                product.name != "___IGNORE___" &&
                product.price in 0.01..399.99 &&
                !isGarbage &&
                isFoodItem(product.name)

            if (!isValid) continue

            val originalRaw = product.rawText?.trim()?.takeIf { it.isNotBlank() } ?: product.name.trim()
            val (extractedQty, extractedUnit) = extractQuantityAndUnit(originalRaw, product.quantity, product.unit)

            var safeQty = extractedQty
            val maxAllowedQty = if (extractedUnit in setOf("g", "ml")) 10000 else 98
            if (safeQty > maxAllowedQty || safeQty <= 0) safeQty = 1

            // Stufe 1: UserLearnedCorrection & eanCode (100 % Priorität)
            val stage1Match = resolveStage1LearnedOrEan(originalRaw, product.name.trim(), product.barcode)

            val sanitizedRaw = sanitizeBySupermarket(originalRaw, product.supermarket)
            val cleanedStage2 = cleanReceiptText(sanitizedRaw).ifBlank { cleanReceiptText(originalRaw) }
            val trimmedName = splitBrandPrefixes(product.name.trim())
            val isAlreadyClean = trimmedName.lowercase(Locale.ROOT) in setOf(
                "milch", "frischmilch", "h-milch", "butter", "käse", "brot", "eier", "reis", "wasser", "bier", "gurke", "tomaten", "äpfel", "bananen",
                "fleisch-/wurstwaren (theke)", "obst & gemüse (theke)", "backwaren (theke)"
            ) || cleanedStage2.contains("(Theke)", ignoreCase = true)

            // Stufe 2: Marktspezifische FTS-Suche in market_products.db
            val ftsStage2Match = if (stage1Match == null && !isAlreadyClean && !cleanedStage2.contains("(Theke)", ignoreCase = true)) {
                searchMarketFtsStage2(context, cleanedStage2.ifBlank { trimmedName }, product.supermarket)
            } else null

            val marketMatch = if (stage1Match == null && !isAlreadyClean && ftsStage2Match == null) {
                MarketDictionaryHelper.findBestMatch(trimmedName, context)
            } else null
            val dictionaryMatch = if (stage1Match == null && !isAlreadyClean && ftsStage2Match == null) {
                findBestMatch(trimmedName, minSimilarity = 0.80)
            } else null

            // 80% Genauigkeits-Schwelle: Verhindert unkontrollierte Umbenennung
            val isMarketMatchConfident = marketMatch != null && (
                calculateSimilarity(trimmedName, marketMatch.clean_name) >= 0.80 ||
                calculateSimilarity(trimmedName, marketMatch.receipt_pattern) >= 0.80 ||
                trimmedName.lowercase(Locale.ROOT).contains(marketMatch.clean_name.lowercase(Locale.ROOT)) ||
                marketMatch.clean_name.lowercase(Locale.ROOT).contains(trimmedName.lowercase(Locale.ROOT))
            )

            // Smart Guessing Fallback
            val smartDbMatch = if (stage1Match == null && !isAlreadyClean && ftsStage2Match == null && !isMarketMatchConfident && dictionaryMatch == null) {
                smartGuessFromDb(trimmedName, context) ?: smartGuessFromDb(originalRaw, context)
            } else null

            // FIX: Remove non-null assertion (!!) and replace with safe null check (Elvis / let)
            val rawCalculatedName = when {
                stage1Match != null -> stage1Match
                cleanedStage2.contains("(Theke)", ignoreCase = true) -> cleanedStage2
                isAlreadyClean -> trimmedName
                ftsStage2Match != null -> ftsStage2Match.cleanName
                isMarketMatchConfident -> marketMatch?.clean_name ?: trimmedName
                dictionaryMatch != null -> dictionaryMatch.name
                smartDbMatch != null -> smartDbMatch.clean_name
                else -> {
                    val beautified = toTitleCase(stripTrailingTaxAndSymbols(cleanedStage2))
                    if (beautified.isNotBlank()) beautified else originalRaw
                }
            }
            val finalName = if (stage1Match != null || rawCalculatedName.contains("(Theke)")) {
                rawCalculatedName
            } else {
                toTitleCase(stripTrailingTaxAndSymbols(rawCalculatedName)).ifBlank { rawCalculatedName }
            }

            filtered.add(product.copy(name = finalName, quantity = safeQty, unit = extractedUnit))
        }
        filtered
    }

    fun separateBrandPrefixes(input: String): String = splitBrandPrefixes(input)

    fun isIgnorableLine(text: String): Boolean {
        val upper = text.uppercase(Locale.ROOT).trim()
        return upper.isBlank() ||
            upper.contains("SUMME") ||
            upper.contains("GESAMT") ||
            upper.contains("BAR") ||
            upper.contains("EC-") ||
            upper.contains("GUTSCHRIFT") ||
            upper.contains("MWST") ||
            upper.contains("STEUER") ||
            upper.contains("EUR")
    }

    fun sanitizeBySupermarket(rawText: String, supermarket: String?): String {
        return rawText
    }

    fun isAlreadyWellFormedName(name: String, rawText: String?): Boolean {
        return name.length >= 4 && !name.contains(Regex("""\d""")) && !name.contains(Regex("""[#*+_/\\()]"""))
    }

    fun looksAbbreviatedOrUnclear(name: String, rawText: String?): Boolean {
        return name.length <= 4 || name.contains(".") || name.contains("  ")
    }
}
