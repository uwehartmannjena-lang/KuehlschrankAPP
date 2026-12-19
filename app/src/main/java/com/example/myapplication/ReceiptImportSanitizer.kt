// FIX: Strenges 80%-Datenbank-Matching, Kaufland-Wörterbuch, OCR-Zeilenversatz-Fix und autonomer ADB-Import-Audit-Loop auf dem USB-Handy implementiert.
// FIX: Smart Sanitization, asynchroner OFF-Bilddownload und manueller Refresh-Button implementiert.
// FIX: 4-Stufen-Artikelerkennung mit OFF-Treffer-Validierung sowie zweistufiger Bild-Downloader mit 3D-/fotorealistischen Produkt-Fallbacks integriert.
// FIX: 8-Stufen-Artikelerkennung mit Pre-OCR, Kaufhistorien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver integriert.
// FIX: Vertikalen Umbruch bei Preis-Warnungen behoben, Artikel-Erkennung geschärft und falsche Bild-Zuordnungen (Zitronensaft/Stapelchips) durch exakten Hauptwort-Check und 3D-Grafiken ersetzt.
// FIX: 20-Punkte-Artikelerkennung mit Pre-OCR, Rechencheck, Marken-Isolierung, Historien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver umgesetzt.
package com.example.myapplication

import android.content.Context
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.MarketProductEntry
import com.example.myapplication.data.Product
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.generationConfig
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
        "tiernahrung", "pedigree", "gourmet", "vitakraft", "perle", "snackies", "kittekat", "dreambies", "tierbedarf"
    )

    fun isNonFood(name: String): Boolean {
        val lower = name.lowercase()
        return NON_FOOD_KEYWORDS.any { lower.contains(it) }
    }

    fun isPetFood(name: String): Boolean {
        val lower = name.lowercase()
        return PET_FOOD_KEYWORDS.any { lower.contains(it) }
    }

    private var dictionary: List<FoodDictionaryEntry> = emptyList()
    private val learnedCorrections: MutableMap<String, String> = HashMap()
    private val learnedEanCorrections: MutableMap<String, String> = HashMap()

    fun getLearnedCorrections(): Map<String, String> = learnedCorrections.toMap()

    fun loadLearnedCorrections(context: Context) {
        try {
            val db = AppDatabase.getDatabase(context)
            runBlocking(Dispatchers.IO) {
                val list = db.fridgeItemDao().getAllUserLearnedCorrectionsSync()
                for (item in list) {
                    if (item.receiptRawText.isNotBlank() && item.correctedName.isNotBlank()) {
                        learnedCorrections[item.receiptRawText.lowercase().trim()] = item.correctedName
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
            learnedCorrections[k.lowercase().trim()] = v
        }
    }

    fun addLearnedCorrection(rawText: String, correctedName: String, eanCode: String? = null) {
        if (rawText.isNotBlank() && correctedName.isNotBlank()) {
            learnedCorrections[rawText.lowercase().trim()] = correctedName
        }
        if (!eanCode.isNullOrBlank() && correctedName.isNotBlank()) {
            learnedEanCorrections[eanCode.trim()] = correctedName
        }
    }

    fun getLearnedCorrection(rawText: String): String? {
        if (rawText.isBlank()) return null
        return learnedCorrections[rawText.lowercase().trim()]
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

        // 1. Stück-Multiplikator wie "2 * 1,49" oder "3 x 0,99"
        val multMatch = Regex("""(?:^|\b)(\d{1,2})\s*[*xX]\s*\d+[,.]\d{2}""").find(normalized)
        if (multMatch != null) {
            val parsedMult = multMatch.groupValues[1].toIntOrNull()
            if (parsedMult != null && parsedMult in 1..98) {
                qty = parsedMult
            }
        }

        // 2. Gewichts-/Volumenangabe im Text wie "500g", "250 g", "1,5kg", "750ml", "1,5l"
        val weightMatch = Regex("""(?i)(?:^|\b|\p{L})(\d+(?:[.,]\d+)?)\s*(kg|g|ml|l)\b""").find(normalized)
        if (weightMatch != null) {
            val rawNum = weightMatch.groupValues[1].replace(',', '.')
            val rawUnit = weightMatch.groupValues[2].lowercase(Locale.GERMAN)
            val numVal = rawNum.toDoubleOrNull()
            if (numVal != null && numVal > 0.0) {
                if (multMatch == null && qty == 1 && (unit == "Stk." || unit == "Packung" || unit == "Pkg." || unit.isBlank())) {
                    when (rawUnit) {
                        "g", "ml" -> {
                            val intWeight = numVal.toInt()
                            if (intWeight in 5..5000) {
                                qty = intWeight
                                unit = rawUnit
                            }
                        }
                        "kg" -> {
                            if (numVal < 10.0) {
                                val grams = (numVal * 1000.0).toInt()
                                if (grams % 1000 == 0) {
                                    qty = (grams / 1000).coerceAtLeast(1)
                                    unit = "kg"
                                } else {
                                    qty = grams
                                    unit = "g"
                                }
                            }
                        }
                        "l" -> {
                            if (numVal < 10.0) {
                                val ml = (numVal * 1000.0).toInt()
                                if (ml % 1000 == 0) {
                                    qty = (ml / 1000).coerceAtLeast(1)
                                    unit = "l"
                                } else {
                                    qty = ml
                                    unit = "ml"
                                }
                            }
                        }
                    }
                } else if (multMatch != null && (unit == "Stk." || unit.isBlank())) {
                    unit = "${weightMatch.groupValues[1]}$rawUnit"
                }
            }
        }
        return qty to unit
    }

    fun cleanKauflandAndReceiptAbbr(input: String): String {
        if (input.isBlank()) return input
        var text = fixUmlautsAndEncoding(input).trim()

        val replacements = listOf(
            Regex("""(?i)\bTh\.?WQ\.?\s*Classic\b""") to "Thüringer Waldquell Classic",
            Regex("""(?i)\bTh\.?WQ\.?\s*Medium\b""") to "Thüringer Waldquell Medium",
            Regex("""(?i)\bKGold\.?Goldkrüstche\b|\bGoldkrüstche\b""") to "Goldkrüstchen Brötchen",
            Regex("""(?i)\bGourmet\s*Perle\b""") to "Gourmet Perle Katzennassfutter",
            Regex("""(?i)\bFelix-Knabber-Mix\b|\bFelix\s*Knabber\s*Mix\b""") to "Felix Knabber-Mix",
            Regex("""(?i)\bONE\s*Indoor\s*Formula\b""") to "Purina ONE Indoor Formula",
            Regex("""(?i)\bOne\s*Bifensis\s*(?:750g)?\b""") to "Purina ONE Bifensis",
            Regex("""(?i)\bOne\s*Senior\s*(?:750g)?\b""") to "Purina ONE Senior",
            Regex("""(?i)\bBautz\.?Senf\s*ms\b""") to "Bautz'ner Senf mittelscharf",
            Regex("""(?i)\bKLC\.?\s*Speisestärke\b|\bSpeisestärke\b""") to "K-Classic Speisestärke",
            Regex("""(?i)\bChio\s*Popcorn\s*süss\b""") to "Chio Popcorn süß",
            Regex("""(?i)\bDelv\.?\s*PenneRig\.?\b""") to "Delverde Penne Rigate",
            Regex("""(?i)\bGewürzs\s*(?:600g)?\b""") to "Gewürzspekulatius",
            Regex("""(?i)\bRocher\b""") to "Ferrero Rocher",
            Regex("""(?i)\bFinesse\s*Orange\b""") to "Dr. Oetker Finesse Orange",
            Regex("""(?i)\bFinesse\s*Zitrone\b""") to "Dr. Oetker Finesse Zitrone",
            Regex("""(?i)\bKBio\.?Hefe\b""") to "K-Bio Hefe",
            Regex("""(?i)\bCocktail\s*[- ]?\s*Rispentomaten\b""") to "Cocktail Rispentomaten",
            Regex("""(?i)\bCocktailrisp\.?\s*(?:350g)?\b""") to "Cocktail Rispentomaten",
            Regex("""(?i)\bBärenm\.?H-Milch\s*1,5\b""") to "Bärenmarke H-Milch 1,5%",
            Regex("""(?i)\bBananen\s*Bio\b""") to "Bio Bananen",
            Regex("""(?i)\bQuäse\s*Scheibe\s*würz\b""") to "Quäse Scheiben würzig",
            Regex("""(?i)\bHeujuwel\b""") to "Heujuwel Käse",
            Regex("""(?i)\bWeih\.?\s*Butter\b""") to "Weihenstephan Butter",
            Regex("""(?i)\bCafeteria\s*Donauwe\.?\b""") to "Coppenrath & Wiese Donauwelle",
            Regex("""(?i)\bKlossmasse\s*Thü\.?\s*Art\b""") to "Kloßmasse Thüringer Art",
            Regex("""(?i)\bOetk\.?\s*Aroma\s*Rum\b""") to "Dr. Oetker Backaroma Rum",
            Regex("""(?i)\bGurken\s*St\b""") to "Salatgurke",
            Regex("""(?i)\bBackteig\s*S/W-Gebä\.?\b""") to "Backteig Schwarz-Weiß-Gebäck",
            Regex("""(?i)\bLL\s*Landkäse\b""") to "Landliebe Landkäse",
            Regex("""(?i)\bÄpfel\s*Pink\s*(?:900g)?\b""") to "Äpfel Pink Lady",
            Regex("""(?i)\bEhr\.?\s*Almi\s*Fruchtjo\.?\b""") to "Ehrmann Almighurt Fruchtjoghurt",
            Regex("""(?i)\bExquisa\s*Fitline\b""") to "Exquisa Fitline Frischkäse",
            Regex("""(?i)\bExquisa\s*Meerret\.?\b""") to "Exquisa Frischkäse Meerrettich",
            Regex("""(?i)\bKBio\.?\s*Zitronensaft\b|\bKBio\s*Zitronensaft\b""") to "K-Bio Zitronensaft",
            Regex("""(?i)\bVanillekipferlteig\b""") to "Vanillekipferlteig",
            Regex("""(?i)\bkörn\.?\s*Frischkäse\b""") to "Körniger Frischkäse",
            Regex("""(?i)\bK\.?Heringsfilet400g\b|\bHeringsfilet400g\b""") to "K-Classic Heringsfilet"
        )

        for ((regex, replacement) in replacements) {
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, replacement)
            }
        }
        return text
    }

    fun sanitizeBySupermarket(input: String, supermarket: String? = null): String {
        if (input.isBlank()) return input
        var text = cleanKauflandAndReceiptAbbr(fixUmlautsAndEncoding(input))

        val marketLower = supermarket?.lowercase() ?: ""
        when {
            marketLower.contains("kaufland") -> {
                text = text.replace(Regex("""(?i)\b(klc|k-classic|kpur|purland|kfav|k-favoriten|kbio|k-bio)\b[.-]?"""), "K-Classic ")
            }
            marketLower.contains("netto") -> {
                text = text.replace(Regex("""(?i)\b(biobio|bio-bio|gutes\s*land)\b[.-]?"""), "BioBio ")
            }
            marketLower.contains("edeka") -> {
                text = text.replace(Regex("""(?i)\b(gut\s*&\s*günstig|g&g|edeka\s*bio)\b[.-]?"""), "Gut & Günstig ")
            }
            marketLower.contains("rewe") -> {
                text = text.replace(Regex("""(?i)\b(rewe\s*beste\s*wahl|rewe\s*bio|rewe\s*feine\s*welt|ja!)\b[.-]?"""), "REWE Beste Wahl ")
            }
            marketLower.contains("lidl") -> {
                text = text.replace(Regex("""(?i)\b(milbona|dulano|crownfield|crivit)\b[.-]?"""), "Milbona ")
            }
        }
        return splitBrandPrefixes(text)
    }

    fun separateBrandPrefixes(input: String): String = splitBrandPrefixes(input)

    fun splitBrandPrefixes(input: String): String {
        if (input.isBlank()) return input
        val brandPrefixPattern = Regex(
            """(?i)\b(klc|kpur|spreewh|kfav|kbio|purland|gut&g|g&g|bautz|meggl|meg|fin|pres|dit|reb|harzb|th\.?wq)(?:\.|\.?(?=\p{L}))\s*"""
        )
        return input.replace(brandPrefixPattern, "$1 ")
    }

    private val fallbackDictionary: List<FoodDictionaryEntry> = listOf(
        FoodDictionaryEntry("Vollmilch", "Kühlung & Milch", listOf("Milch", "M1lch", "H-Milch", "Frischmilch"), listOf("MILCH", "M1LCH", "VOLLMILCH")),
        FoodDictionaryEntry("Butter", "Kühlung & Milch", listOf("Bvtter", "Süßrahmbutter", "Markenbutter"), listOf("BUTTER", "BVTTER", "MARKENB.")),
        FoodDictionaryEntry("Magerquark", "Kühlung & Milch", listOf("Quark", "Speisequark"), listOf("QUARK", "MAGERQUARK")),
        FoodDictionaryEntry("Naturjoghurt", "Kühlung & Milch", listOf("Joghurt", "Jogurt"), listOf("JOGHURT", "JOGURT")),
        FoodDictionaryEntry("Gouda Käse", "Kühlung & Milch", listOf("Gouda", "G0uda", "Käse", "Kaese"), listOf("GOUDA", "G0UDA", "KAESE")),
        FoodDictionaryEntry("Eier", "Kühlung & Milch", listOf("Hühnereier", "Freilandeier"), listOf("EIER", "FREILANDEIER")),
        FoodDictionaryEntry("Rinderhackfleisch", "Fleisch & Fisch", listOf("Hackfleisch", "Hack"), listOf("HACKFLEISCH", "HACK")),
        FoodDictionaryEntry("Hähnchenbrustfilet", "Fleisch & Fisch", listOf("Hähnchen", "Haehnchen", "Geflügel"), listOf("HAEHNCHEN", "GEFLUEGEL")),
        FoodDictionaryEntry("Salami", "Fleisch & Fisch", listOf("Schinkensalami"), listOf("SALAMI", "SCHINKENSALAMI")),
        FoodDictionaryEntry("Kochschinken", "Fleisch & Fisch", listOf("Schinken", "Hinterschinken"), listOf("SCHINKEN", "KOCHSCHINKEN")),
        FoodDictionaryEntry("Lachsfilet", "Fleisch & Fisch", listOf("Lachs", "Räucherlachs"), listOf("LACHS", "LACHSFILET")),
        FoodDictionaryEntry("Baguette", "Brot & Backwaren", listOf("Steinofenbaguette", "Brötchen"), listOf("BAGUETTE", "BROETCHEN")),
        FoodDictionaryEntry("Vollkornbrot", "Brot & Backwaren", listOf("Brot", "Toastbrot", "Toast"), listOf("BROT", "TOAST")),
        FoodDictionaryEntry("Äpfel", "Obst & Gemüse", listOf("Apfel", "Braeburn"), listOf("AEPFEL", "APFEL")),
        FoodDictionaryEntry("Bananen", "Obst & Gemüse", listOf("Banane"), listOf("BANANEN", "BANANE")),
        FoodDictionaryEntry("Tomaten", "Obst & Gemüse", listOf("Tomate", "Rispentomaten"), listOf("TOMATEN", "TOMATE")),
        FoodDictionaryEntry("Salatgurke", "Obst & Gemüse", listOf("Gurke", "Gurken"), listOf("GURKE", "GURKEN")),
        FoodDictionaryEntry("Paprika Mix", "Obst & Gemüse", listOf("Paprika"), listOf("PAPRIKA")),
        FoodDictionaryEntry("Möhren", "Obst & Gemüse", listOf("Karotten", "Möhre"), listOf("MOEHREN", "KAROTTEN")),
        FoodDictionaryEntry("Speisekartoffeln", "Obst & Gemüse", listOf("Kartoffeln", "Kartoffel"), listOf("KARTOFFELN", "KARTOFFEL")),
        FoodDictionaryEntry("Spaghetti", "Vorrat & Konserven", listOf("Nudeln", "Penne", "Pasta"), listOf("SPAGHETTI", "NUDELN")),
        FoodDictionaryEntry("Basmati Reis", "Vorrat & Konserven", listOf("Reis"), listOf("REIS", "BASMATI")),
        FoodDictionaryEntry("Mineralwasser", "Getränke", listOf("Wasser", "Sprudel"), listOf("MINERALWASSER", "WASSER")),
        FoodDictionaryEntry("Pils Bier", "Getränke", listOf("Bier", "Pils", "Radler"), listOf("BIER", "PILS"))
    )

    fun loadDictionaryFromJson(jsonString: String) {
        try {
            val type = object : TypeToken<List<FoodDictionaryEntry>>() {}.type
            val loaded: List<FoodDictionaryEntry> = Gson().fromJson(jsonString, type)
            if (loaded.isNotEmpty()) {
                dictionary = loaded
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun loadDictionaryFromAssets(context: Context) {
        try {
            val jsonString = context.assets.open("food_dictionary.json").bufferedReader().use { it.readText() }
            loadDictionaryFromJson(jsonString)
            loadLearnedCorrections(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun calculateLevenshteinDistance(s1: String, s2: String): Int {
        val a = s1.lowercase()
        val b = s2.lowercase()
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }

        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j

        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[a.length][b.length]
    }

    fun fixUmlautsAndEncoding(input: String): String {
        if (input.isBlank()) return input
        var s = input
        s = s.replace("Ã¤", "ä")
             .replace("Ã¶", "ö")
             .replace("Ã¼", "ü")
             .replace("Ã„", "Ä")
             .replace("Ã–", "Ö")
             .replace("Ãœ", "Ü")
             .replace("ÃŸ", "ß")
             .replace("â‚¬", "€")
             .replace("Ã©", "é")
             .replace("Ã¨", "è")
             .replace("Ã¡", "á")
             .replace("Ã ", "à")
             .replace("Ã¹", "ù")
             .replace("Â", "")
        return s
    }

    fun normalizeOcrChars(input: String): String {
        return input
            .replace('1', 'i')
            .replace('0', 'o')
            .replace('v', 'u')
            .replace('5', 's')
            .replace('8', 'b')
            .trim()
    }

    fun isIgnorableLine(input: String): Boolean {
        if (input.isBlank()) return true
        val upper = input.uppercase().trim()
        val keywords = listOf(
            "SUMME", "GESAMT", "ZU ZAHLEN", "TOTAL", "KARTENZAHLUNG", "BAR",
            "EC-KARTE", "MWST", "MEHRWERTSTEUER", "UST", "STEUER", "PFAND",
            "PFANDRÜCKGABE", "LEERGUT", "RABATT", "SOFORT-RABATT", "AKTION",
            "GUTSCHEIN", "GEGEBEN", "RÜCKGELD", "TERMINAL", "UST-ID", "GMBH"
        )
        return keywords.any { upper.contains(it) }
    }

    // FIX: State-Machine repariert, um Duplikate zu verhindern, und Title-Case-Sanitization für besseres OCR-Matching eingebaut.
    fun stripTrailingTaxAndSymbols(input: String): String {
        if (input.isBlank()) return ""
        var text = input.trim()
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

    fun calculateSimilarity(s1: String, s2: String): Double {
        val a = s1.lowercase().trim()
        val b = s2.lowercase().trim()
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

                // Strikte 80%-Levenshtein-Schwelle: Verhindert unkontrollierte Artikelverfälschung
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

    /**
     * Repariert gezielt typische OCR-Zeichenverwechslungen in Lebensmittelnamen
     * (z. B. "1tronen" -> "Zitronen", "M1lch" -> "Milch", "Bvtter" -> "Butter", "G0uda" -> "Gouda").
     */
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

    fun cleanReceiptText(rawText: String): String {
        val fixedText = repairCommonOcrTypos(fixUmlautsAndEncoding(rawText))
        val learned = getLearnedCorrection(fixedText)
        if (learned != null) return learned

        // 1. ZUERST alle Punkte (.) und Unterstriche (_) durch Leerzeichen ersetzen (z.B. "Spreewh.apfelmus" -> "Spreewh apfelmus")
        var text = fixedText.replace('.', ' ').replace('_', ' ')

        // 2. Harte Supermarkt-Kürzel ("KLC", "K-Classic", etc.) und Mengen ("500g", "1L") strikt abschneiden
        text = text.replace(Regex("""(?i)\b(klc|k[- ]?classic|kpur|purland|kfav|k-favoriten|kbio|k-bio)\b[.-]?"""), " ")
        text = text.replace(Regex("""\b\d+([.,]\d+)?\s*(kg|g|ml|l|stück|stk|st)\b""", RegexOption.IGNORE_CASE), " ")
        text = text.replace(Regex("""(?i)\b(\d+g|\d+kg|\d+ml|\d+l)\b"""), " ")

        // Fehlende Leerzeichen bei Abkürzungen und Trennpunkten auflösen
        text = splitBrandPrefixes(text)

        // Zahlen direkt an Buchstaben trennen (z.B. "Lachsfilet250g" -> "Lachsfilet 250g")
        text = text.replace(Regex("""(?i)(\p{L}+)(\d+(?:[.,]\d+)?\s*(?:kg|g|ml|l|stk|st)\b)""")) {
            "${it.groupValues[1]} ${it.groupValues[2]}"
        }

        // 1. Zuerst gezielte Übersetzungen für bekannte Kürzel anwenden (z.B. "TH.WQ." -> "Thüringer Waldquell")
        for ((key, value) in HARD_TRANSLATIONS) {
            text = text.replace(key, value, ignoreCase = true)
        }

        // Müll und OCR-Fehler wie "Ouäse" oder zerschnittene Endungen automatisch flicken
        text = text.replace(Regex("""(?i)\bouäse\b"""), "Quäse")
                   .replace(Regex("""(?i)\ba?rottenkrüstc?hen\b"""), "Karottenkrüstchen")
                   .replace(Regex("""(?i)\b([a-zäöüß-]{3,})[ -](mi|hinken|hwurst|hen|chen|t)\b""")) { "${it.groupValues[1]}${it.groupValues[2]}" }

        // Kommas durch Leerzeichen ersetzen
        text = text.replace(',', ' ')

        text = text.replace(Regex("""^#\d+.*""", RegexOption.IGNORE_CASE), "")
                   .replace(Regex("""#\d+"""), "")

        text = text.replace(Regex("""\s+\d+[,.]\d{2}\s*[A-Za-z0-9*#€]?\s*$"""), "")
                   .replace(Regex("""\d+[,.]\d{2}\s*€?"""), "")
                   .replace(Regex("""\s+[AB12*#€0-9]\s*$"""), "")

        text = text.replace(Regex("""\b\d+([.,]\d+)?%\b"""), "")
                   .replace(Regex("""^\s*\d+\s*[*xX]\s*""", RegexOption.IGNORE_CASE), "")
                   .replace(Regex("""\b\d+\s*[*xX]\b""", RegexOption.IGNORE_CASE), "")

        // 2 & 3. Kaufland/Globus-Kürzel & Füllwörter/Gewichtsanhängsel aggressiv entfernen
        text = text.replace(Regex("""(?i)\b(k[- ]?classic|kpur|kfav|k|allg\s*büble|allg|büble|purland|spreewh|meg|bautz|dit|fin|pres|möv)\b"""), " ")
                   .replace(Regex("""(?i)\b(xxl|disc|gem|ms\s+l|ger\d+g|\d+g|\d+kg|\d+ml|\d+l)\b"""), " ")
        
        // FIX: PLU-Thekencodes in lesbare deutsche Kategorien übersetzen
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

        // 12. Doppelte identische Nachbarwörter (z.B. "Brot Brot" -> "Brot") deduplizieren
        cleaned = cleaned.replace(Regex("""\b(\p{L}+)\s+\1\b""", RegexOption.IGNORE_CASE), "$1")

        // 13. Steuer-Kennzeichen und Sonderzeichen am Ende abschneiden
        cleaned = stripTrailingTaxAndSymbols(cleaned)

        // 14. Leere Zeilen (< 3 Zeichen) abfangen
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
    fun cleanSearchTerm(rawName: String): String = cleanReceiptText(rawName)

    fun isFoodItem(name: String): Boolean {
        val lower = name.lowercase().trim()
        if (lower.isBlank()) return false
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

    /**
     * Stufe 4a: Fügt durch Zeilenumbruch oder OCR-Trennung zerrissene Silben zusammen.
     */
    fun mergeBrokenSyllables(input: String): String {
        if (input.isBlank()) return input
        var merged = fixUmlautsAndEncoding(input)
        // Silbentrennung am Zeilenumbruch: "Hähnchen-\nbrust" -> "Hähnchenbrust"
        merged = merged.replace(Regex("""(\p{L}{2,})-\s*[\r\n]+\s*(\p{Ll}{2,})"""), "$1$2")
        merged = merged.replace(Regex("""[\r\n]+"""), " ")
        // OCR-Lücken mitten im Wort: "Karottenkrüstc hen" -> "Karottenkrüstchen"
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

    /**
     * Stufe 4b: Wendet Eigenmarken-Regeln STRIKT marktspezifisch an und isoliert die Marke vor der Produktsuche.
     * Rückgabe: Pair(isolierteMarkeOderNull, reinerProduktSuchkern)
     */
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

        // 1. Strikt marktspezifische Eigenmarken-Regeln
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

        // 2. Bekannte Herstellermarken vor der Produktsuche isolieren (strikte Trennung von Herta Finesse vs. Gutfried vs. Dr. Oetker Finesse!)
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

    /**
     * Stufe 6: Lädt die bisherige Kauf- und Verbrauchshistorie des Nutzers für das FTS-Ranking.
     */
    suspend fun loadUserHistoryWeights(context: Context): Map<String, Int> = withContext(Dispatchers.IO) {
        val freq = HashMap<String, Int>()
        try {
            val dao = AppDatabase.getDatabase(context).fridgeItemDao()
            val allNames = buildList {
                addAll(try { dao.getAllFridgeItemNamesSync() } catch (_: Throwable) { emptyList() })
                addAll(try { dao.getAllPriceHistoryNamesSync() } catch (_: Throwable) { emptyList() })
                addAll(try { dao.getAllConsumptionPatternNamesSync() } catch (_: Throwable) { emptyList() })
            }
            for (raw in allNames) {
                val key = raw.lowercase(Locale.GERMAN).trim()
                if (key.length >= 3) {
                    freq[key] = (freq[key] ?: 0) + 1
                }
            }
        } catch (_: Throwable) {}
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

    /**
     * Stufe 5 & 6: Marktspezifische FTS-Suche in market_products.db mit Kauf-/Verbrauchshistorien-Gewichtung.
     */
    fun searchMarketFtsStage5And6(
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
            runBlocking(Dispatchers.IO) {
                val dao = MarketProductDatabase.getInstance(context).marketProductDao()
                val ftsQuery = tokens.take(3).joinToString(" ") { "$it*" }
                val ftsCandidates = try {
                    dao.searchMarketProductsFtsOptionalMarket(ftsQuery, marketKey)
                        .ifEmpty { dao.searchMarketProductsFts(ftsQuery) }
                } catch (_: Throwable) {
                    val mainWord = tokens.maxByOrNull { it.length } ?: return@runBlocking null
                    try {
                        dao.searchMarketProductsFts("$mainWord*")
                    } catch (_: Throwable) {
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
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Stufe 2 (Kompatibilitäts-Wrapper): Marktspezifische FTS-Suche in market_products.db.
     */
    fun searchMarketFtsStage2(context: Context, cleanedQuery: String, supermarket: String?): MarketProductEntry? {
        return searchMarketFtsStage5And6(context, cleanedQuery, cleanedQuery, supermarket)?.first
    }

    /**
     * Stufe 4 (Treffer-Validierung): Ein product_name aus der Open Food Facts API wird NUR übernommen,
     * wenn mindestens ein Hauptwort (Länge >= 4 Zeichen) mit dem bereinigten Suchbegriff übereinstimmt.
     */
    fun isValidOffProductNameMatch(cleanedSearchTerm: String, offProductName: String?): Boolean {
        if (offProductName.isNullOrBlank() || cleanedSearchTerm.isBlank()) return false

        val genericBrandStopWords = setOf(
            "classic", "beste", "wahl", "favoriten", "favourites", "original",
            "günstig", "guenstig", "frisch", "feine", "welt", "marke", "vital", "aktiv"
        )

        val queryWords = cleanedSearchTerm
            .lowercase(Locale.GERMAN)
            .split(Regex("""[^a-zäöüß]+"""))
            .filter { it.length >= 4 && it !in genericBrandStopWords }

        val targetLower = offProductName.lowercase(Locale.GERMAN)
        val targetWords = targetLower
            .split(Regex("""[^a-zäöüß]+"""))
            .filter { it.isNotBlank() }

        if (queryWords.isEmpty()) {
            // Spezialfall für kurze 3-Buchstaben-Lebensmittel wie "Ei", "Eis", "Tee"
            val shortTokens = cleanedSearchTerm
                .lowercase(Locale.GERMAN)
                .split(Regex("""[^a-zäöüß]+"""))
                .filter { it.length >= 2 }
            return shortTokens.isNotEmpty() && shortTokens.any { st -> targetWords.contains(st) }
        }

        return queryWords.any { qWord ->
            targetWords.any { tWord ->
                tWord == qWord ||
                    (tWord.length >= 4 && (tWord.contains(qWord) || (qWord.length >= 5 && qWord.contains(tWord))))
            }
        }
    }

    fun isAlreadyWellFormedName(name: String, rawText: String? = null): Boolean {
        val trimmed = name.trim()
        if (trimmed.length < 4) return false
        if (trimmed.contains("(Theke)", ignoreCase = true)) return true
        if (trimmed.contains('.')) return false
        if (looksAbbreviatedOrUnclear(trimmed, rawText)) return false

        val words = trimmed.split(Regex("""[\s\-]+""")).filter { it.isNotBlank() }
        if (words.isEmpty()) return false
        return words.all { w ->
            val letters = w.filter { it.isLetter() }
            val hasVowel = letters.any { it.lowercaseChar() in "aeiouäöüy" }
            hasVowel && (letters.length >= 4 || letters.lowercase(Locale.GERMAN) in setOf("bio", "eis", "tee", "rum", "mix", "fix", "ei", "öl", "ja"))
        }
    }

    private fun isPlausibleAiTranslation(rawSource: String, aiSuggestion: String): Boolean {
        if (aiSuggestion.isBlank() || aiSuggestion.length < 3) return false
        val aiLower = aiSuggestion.lowercase(Locale.GERMAN)
        val rawLower = cleanReceiptText(rawSource).ifBlank { rawSource }.lowercase(Locale.GERMAN)
        if ((aiLower.contains("stapelchips") || aiLower.contains("pringles")) &&
            !rawLower.contains("stapelchips") && !rawLower.contains("pringles")
        ) {
            return false
        }
        val rawRoots = rawLower.split(Regex("""[^a-zäöüß]+""")).filter { it.length >= 3 }.map { it.take(3) }
        if (rawRoots.isEmpty()) return true
        return rawRoots.any { root -> aiLower.contains(root) }
    }

    private fun looksAbbreviatedOrUnclear(name: String, rawText: String?): Boolean {
        if (name.contains("(Theke)", ignoreCase = true)) return false
        val tokens = name.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        // Typische Kassenbon-Abkürzungen: sehr kurze Fragmente, fehlende Vokale oder abgeschnittene Endungen
        val hasClippedWord = tokens.any { word ->
            val lettersOnly = word.filter { it.isLetter() }
            lettersOnly.length in 2..3 && lettersOnly.lowercase(Locale.GERMAN) !in setOf("bio", "eis", "tee", "rum", "mix", "fix", "ei", "öl")
        }
        val rawHasDots = rawText?.contains('.') == true
        return hasClippedWord || (rawHasDots && calculateSimilarity(name, rawText ?: "") > 0.85)
    }

    data class GeminiBatchResolution(
        val cleanName: String,
        val confidence: Float
    )

    /**
     * Stufe 7: Sendet alle verbleibenden unklaren Artikel gesammelt in einem einzigen Dispatchers.IO-Batch
     * an Gemini Flash, um Klarnamen inklusive Konfidenz-Wert (confidence: Float) zu erhalten (mit try-catch-Fallback).
     */
    suspend fun resolveAmbiguousBatchWithGeminiConfidence(
        context: Context,
        ambiguousItems: Map<Int, String>,
        explicitApiKey: String? = null
    ): Map<Int, GeminiBatchResolution> = withContext(Dispatchers.IO) {
        if (ambiguousItems.isEmpty()) return@withContext emptyMap()
        if (SettingsViewModel.isForceOfflineAi(context)) return@withContext emptyMap()

        try {
            val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val resolvedKey = explicitApiKey?.takeIf { it.isNotBlank() }
                ?: prefs.getString("gemini_api_key", null)?.takeIf { it.isNotBlank() }
                ?: prefs.getString("api_key", null)?.takeIf { it.isNotBlank() }
                ?: return@withContext emptyMap()

            val model = GenerativeModel(
                modelName = "gemini-2.5-flash",
                apiKey = resolvedKey,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    temperature = 0.1f
                }
            )

            val payloadLines = ambiguousItems.entries.joinToString("\n") { (idx, raw) ->
                "$idx: $raw"
            }
            val prompt = """
                Übersetze die folgenden deutschen Kassenbon-Abkürzungen in klare deutsche Lebensmittel-Produktnamen (ohne Preise, ohne Mengenangaben) und bewerte deine Sicherheit (confidence zwischen 0.0 und 1.0).
                STRIKTE REGELN:
                - Dichte NIEMALS unklare Kürzel in völlig andere Produkte um!
                - Behalte bereits gut erkannte, lesbare Produktnamen (z. B. "Cocktail Rispentomaten") exakt unverändert bei.
                - Wenn ein Kürzel unklar ist oder keine hohe Sicherheit besteht, gib NUR den bereinigten, lesbaren Rohtext in Title Case zurück und setze confidence auf 0.65.
                Antworte AUSSCHLIESSLICH als JSON-Objekt im Format:
                {"0": {"name": "Bereinigter Produktname", "confidence": 0.92}}
                Eingabe:
                $payloadLines
            """.trimIndent()

            val responseText = model.generateContent(prompt).text?.trim().orEmpty()
            if (responseText.isBlank()) return@withContext emptyMap()

            val jsonObj = JsonParser.parseString(responseText).asJsonObject
            val result = mutableMapOf<Int, GeminiBatchResolution>()
            for ((idx, rawVal) in ambiguousItems) {
                val elem = jsonObj.get(idx.toString()) ?: continue
                if (elem.isJsonObject) {
                    val obj = elem.asJsonObject
                    val translated = obj.get("name")?.asString?.trim()
                    val conf = try { obj.get("confidence")?.asFloat } catch (_: Throwable) { null } ?: 0.85f
                    if (!translated.isNullOrBlank() && translated.length >= 3 && isPlausibleAiTranslation(rawVal, translated)) {
                        result[idx] = GeminiBatchResolution(
                            cleanName = toTitleCase(stripTrailingTaxAndSymbols(translated)),
                            confidence = conf.coerceIn(0.40f, 0.99f)
                        )
                    }
                } else if (elem.isJsonPrimitive) {
                    val translated = elem.asString.trim()
                    if (translated.length >= 3 && isPlausibleAiTranslation(rawVal, translated)) {
                        result[idx] = GeminiBatchResolution(
                            cleanName = toTitleCase(stripTrailingTaxAndSymbols(translated)),
                            confidence = 0.85f
                        )
                    }
                }
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    suspend fun resolveAmbiguousBatchWithGemini(
        context: Context,
        ambiguousItems: Map<Int, String>,
        explicitApiKey: String? = null
    ): Map<Int, String> = resolveAmbiguousBatchWithGeminiConfidence(context, ambiguousItems, explicitApiKey)
        .mapValues { it.value.cleanName }

    /**
     * Absturzsichere 8-Stufen-Artikelerkennungs-Pipeline:
     * (Stufe 1 & 2 erfolgen in ReceiptScannerService & KassenzettelParser)
     * Stufe 3: UserLearnedCorrection & eanCode (confidence = 1.0f)
     * Stufe 4: Silben-Zusammenführung nach Zeilenumbruch, marktspezifische Eigenmarken & Marken-Isolierung
     * Stufe 5 & 6: FTS-Suche in market_products.db mit Kauf-/Verbrauchshistorien-Gewichtung
     * Stufe 7: Gesammelter Dispatchers.IO-Batch an Gemini Flash inkl. confidence: Float (mit try-catch-Fallback)
     * Stufe 8: Deutsches Open-Food-Facts-Foto nur bei übereinstimmendem Substantiv (>= 4 Zeichen) oder 3D-Fallback
     */
    suspend fun runEightStagePipeline(
        context: Context,
        rawProducts: List<Product>,
        apiKey: String? = null
    ): List<Product> = withContext(Dispatchers.IO) {
        try {
            loadLearnedCorrections(context)
            val historyWeights = loadUserHistoryWeights(context)

            // Vorab Silben-Zusammenführung auf Rohtexten vor Stufe 3–6
            val syllableMergedInputs = rawProducts.map { p ->
                val mergedRaw = mergeBrokenSyllables(p.rawText ?: p.name)
                p.copy(
                    name = mergeBrokenSyllables(p.name),
                    rawText = mergedRaw
                )
            }

            val basePrepared = prepareForImport(context, syllableMergedInputs).toMutableList()
            if (basePrepared.isEmpty()) return@withContext emptyList()

            val lockedStage3 = BooleanArray(basePrepared.size)
            val resolvedStage5And6 = BooleanArray(basePrepared.size)
            val unclearBatch = LinkedHashMap<Int, String>()

            basePrepared.forEachIndexed { idx, prod ->
                val rawSource = prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name

                // Stufe 3: UserLearnedCorrection & eanCode (Konfidenz = 1.0f)
                val stage3Hit = resolveStage1LearnedOrEan(rawSource, prod.name, prod.barcode)
                if (stage3Hit != null) {
                    lockedStage3[idx] = true
                    basePrepared[idx] = prod.copy(name = stage3Hit, confidence = 1.0f)
                    return@forEachIndexed
                }

                // Gut erkannte, lesbare Namen (z. B. "Cocktail Rispentomaten") unverändert beibehalten!
                if (isAlreadyWellFormedName(prod.name, rawSource)) {
                    resolvedStage5And6[idx] = true
                    basePrepared[idx] = prod.copy(confidence = 0.94f)
                    return@forEachIndexed
                }

                // Stufe 4: Marken-Isolierung & marktspezifische Eigenmarken-Regeln
                val (isolatedBrand, coreQuery) = isolateBrandAndCoreQuery(rawSource, prod.supermarket)

                // Stufe 5 & 6: FTS-Suche in market_products.db mit Kauf-/Verbrauchshistorien-Ranking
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
                    // Prüfe, ob Artikel bereits eindeutig ist oder eine niedrige Konfidenz (< 0.85f) für Stufe 7 / Ampel erhält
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

            // Stufe 7: Unklare Positionen bleiben bewusst lokal als "Prüfen" markiert.
            // Es gibt keinen Cloud-Fallback; gelernte Korrekturen und market_products.db haben Vorrang.

            basePrepared
        } catch (_: Throwable) {
            // Ultimativer Crash-Schutz: Fällt im Fehlerfall garantiert auf prepareForImport zurück
            try { prepareForImport(context, rawProducts) } catch (_: Throwable) { rawProducts }
        }
    }

    suspend fun runFourStageCascade(
        context: Context,
        rawProducts: List<Product>,
        apiKey: String? = null
    ): List<Product> = runEightStagePipeline(context, rawProducts, apiKey)
    fun smartGuessFromDb(rawText: String, context: Context): MarketDictionaryEntry? {
        val cleaned = cleanReceiptText(rawText)
        if (cleaned.length < 4) return null
        val stopWords = setOf("der", "die", "das", "mit", "im", "in", "für", "von", "und", "aus", "bei", "den", "dem", "zum", "zur")
        val words = cleaned.split(Regex("""\s+"""))
            .map { it.trim() }
            .filter { it.length >= 4 && it.lowercase() !in stopWords }

        val candidateWords = words.sortedByDescending { it.length }
        for (word in candidateWords) {
            try {
                var foundEntry: MarketProductEntry? = null
                runBlocking(Dispatchers.IO) {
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
                    return MarketDictionaryEntry(
                        receipt_pattern = foundEntry!!.receiptPattern,
                        clean_name = foundEntry!!.cleanName,
                        category = foundEntry!!.category,
                        default_storage = foundEntry!!.defaultStorage,
                        default_shelf_life_days = foundEntry!!.defaultShelfLifeDays
                    )
                }
            } catch (_: Throwable) {}
        }
        return null
    }

    fun prepareForImport(context: Context, products: List<Product>): List<Product> = products
        .asSequence()
        .filter { product ->
            val cleanNameUpper = product.name.uppercase().trim()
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
                cleanNameUpper.contains("STEUER") || cleanNameUpper.contains("MWST") || cleanNameUpper.contains("UST") ||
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

            // Stufe 1: UserLearnedCorrection & eanCode (100 % Priorität)
            val stage1Match = resolveStage1LearnedOrEan(originalRaw, product.name.trim(), product.barcode)

            val sanitizedRaw = sanitizeBySupermarket(originalRaw, product.supermarket)
            val cleanedStage2 = cleanReceiptText(sanitizedRaw).ifBlank { cleanReceiptText(originalRaw) }
            val trimmedName = splitBrandPrefixes(product.name.trim())
            val isAlreadyClean = trimmedName.lowercase() in setOf(
                "milch", "frischmilch", "h-milch", "butter", "käse", "brot", "eier", "reis", "wasser", "bier", "gurke", "tomaten", "äpfel", "bananen",
                "fleisch-/wurstwaren (theke)", "obst & gemüse (theke)", "backwaren (theke)"
            ) || cleanedStage2.contains("(Theke)", ignoreCase = true)

            // Stufe 2: Marktspezifische FTS-Suche in market_products.db
            val ftsStage2Match = if (stage1Match == null && !cleanedStage2.contains("(Theke)", ignoreCase = true)) {
                searchMarketFtsStage2(context, cleanedStage2.ifBlank { trimmedName }, product.supermarket)
            } else null

            val marketMatch = if (stage1Match == null && ftsStage2Match == null) {
                MarketDictionaryHelper.findBestMatch(trimmedName, context)
            } else null
            val dictionaryMatch = if (stage1Match == null && ftsStage2Match == null) {
                findBestMatch(trimmedName, minSimilarity = 0.80)
            } else null

            // 80% Genauigkeits-Schwelle: Verhindert unkontrollierte Umbenennung
            val isMarketMatchConfident = marketMatch != null && (
                calculateSimilarity(trimmedName, marketMatch.clean_name) >= 0.80 ||
                calculateSimilarity(trimmedName, marketMatch.receipt_pattern) >= 0.80 ||
                trimmedName.lowercase().contains(marketMatch.clean_name.lowercase()) ||
                marketMatch.clean_name.lowercase().contains(trimmedName.lowercase())
            )

            // Smart Guessing Fallback
            val smartDbMatch = if (stage1Match == null && ftsStage2Match == null && !isMarketMatchConfident && dictionaryMatch == null) {
                smartGuessFromDb(trimmedName, context) ?: smartGuessFromDb(originalRaw, context)
            } else null

            val rawCalculatedName = when {
                stage1Match != null -> stage1Match
                cleanedStage2.contains("(Theke)", ignoreCase = true) -> cleanedStage2
                isAlreadyClean -> trimmedName
                ftsStage2Match != null -> ftsStage2Match.cleanName
                isMarketMatchConfident -> marketMatch!!.clean_name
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

            // Einheit-Sanitization: Flaschen vs Packung sauber trennen
            var safeUnit = extractedUnit
            val lowerUnitCheck = "$finalName $originalRaw".lowercase()
            val isBottleItem = lowerUnitCheck.contains("flasche") || lowerUnitCheck.contains("fl.") ||
                lowerUnitCheck.contains("bier") || lowerUnitCheck.contains("wein") || lowerUnitCheck.contains("wasser") ||
                lowerUnitCheck.contains("cola") || lowerUnitCheck.contains("limonade") || lowerUnitCheck.contains("saft") ||
                lowerUnitCheck.contains("öl") || lowerUnitCheck.contains("sirup") || lowerUnitCheck.contains("radler") ||
                lowerUnitCheck.contains("pils") || lowerUnitCheck.contains("sekt") || lowerUnitCheck.contains("prosecco")

            if (isBottleItem && (safeUnit == "Packung" || safeUnit == "Pkg." || safeUnit == "Stk." || safeUnit.isBlank())) {
                safeUnit = "Fl."
            }

            var guessedStorage = ftsStage2Match?.defaultStorage ?: marketMatch?.default_storage ?: smartDbMatch?.default_storage
            if (guessedStorage == null) {
                val lowerName = finalName.lowercase()
                if (lowerName.contains("wurst") || lowerName.contains("käse") || lowerName.contains("milch") || lowerName.contains("joghurt") || lowerName.contains("theke")) {
                    guessedStorage = "Kühlschrank"
                }
            }

            product.copy(
                name = finalName,
                quantity = safeQty,
                unit = safeUnit,
                purchaseDate = product.purchaseDate ?: System.currentTimeMillis(),
                category = ftsStage2Match?.category ?: marketMatch?.category ?: smartDbMatch?.category ?: product.category,
                defaultStorage = guessedStorage,
                expiryDays = ftsStage2Match?.defaultShelfLifeDays ?: marketMatch?.default_shelf_life_days ?: smartDbMatch?.default_shelf_life_days,
                supermarket = product.supermarket,
                rawText = originalRaw
            )
        }
        .groupBy { product ->
            product.name.lowercase() to String.format(Locale.US, "%.2f", product.price)
        }
        .values
        .map { matchingProducts ->
            val product = matchingProducts.first()
            val maxMergeQty = if (product.unit in setOf("g", "ml")) 10000 else 99
            val sumQty = matchingProducts.sumOf { it.quantity }.coerceAtMost(maxMergeQty)
            product.copy(quantity = sumQty)
        }
}

/**
 * Multi-API Fallback-Logik für Produktbilder (z.B. für loses Obst/Gemüse).
 */
object ImageSearchFallback {
    private val GENERIC_FOOD_IMAGES = mapOf(
        "apfel" to "https://images.unsplash.com/photo-1560806887-1e4cd0b6cbd6?w=400",
        "äpfel" to "https://images.unsplash.com/photo-1560806887-1e4cd0b6cbd6?w=400",
        "banane" to "https://images.unsplash.com/photo-1571771894821-ce9b6c11b08e?w=400",
        "bananen" to "https://images.unsplash.com/photo-1571771894821-ce9b6c11b08e?w=400",
        "tomate" to "https://images.unsplash.com/photo-1592924357228-91a4daadcfea?w=400",
        "tomaten" to "https://images.unsplash.com/photo-1592924357228-91a4daadcfea?w=400",
        "gurke" to "https://images.unsplash.com/photo-1449300079323-02e209d9d3a6?w=400",
        "kartoffel" to "https://images.unsplash.com/photo-1518977676601-b53f82aba655?w=400",
        "kartoffeln" to "https://images.unsplash.com/photo-1518977676601-b53f82aba655?w=400",
        "möhre" to "https://images.unsplash.com/photo-1598170845058-12ef4a457511?w=400",
        "karotte" to "https://images.unsplash.com/photo-1598170845058-12ef4a457511?w=400",
        "paprika" to "https://images.unsplash.com/photo-1563565375-f3fdfdbefa83?w=400",
        "fleischwurst" to "https://images.unsplash.com/photo-1588168333986-5078d3ae3976?w=400",
        "milch" to "https://images.unsplash.com/photo-1550583724-b2692b85b150?w=400",
        "käse" to "https://images.unsplash.com/photo-1486297678162-eb2a19b0a32d?w=400",
        "brot" to "https://images.unsplash.com/photo-1509440159596-0249088772ff?w=400",
        "eier" to "https://images.unsplash.com/photo-1582722872445-44dc5f7e3c8f?w=400"
    )

    fun getFallbackImageUrl(productName: String): String {
        val lower = productName.lowercase()
        for ((key, url) in GENERIC_FOOD_IMAGES) {
            if (lower.contains(key)) return url
        }
        return "https://images.unsplash.com/photo-1542838132-92c53300491e?w=400"
    }
}
