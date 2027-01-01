// FIX: Persistenter Ladebalken in ReceiptPreviewScreen.kt, harte PLZ-/Straßen-Filterung (auch bei OCR-Split "St Raße") und Korrektur von fehlenden Zeilen & Zeilen-Versatz im ALDI-Bon umgesetzt.
// FIX: 4-Stufen-Artikelerkennung mit OFF-Treffer-Validierung sowie zweistufiger Bild-Downloader mit 3D-/fotorealistischen Produkt-Fallbacks integriert.
// FIX: 8-Stufen-Artikelerkennung mit Pre-OCR, Kaufhistorien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver integriert.
// FIX: 20-Punkte-Artikelerkennung mit Pre-OCR, Rechencheck, Marken-Isolierung, Historien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver umgesetzt.
// FIX: Seiten-Navigation für Bonfotos und Summenabgleich vor Vorratsimport ergänzt.
// FIX: Auto-Zoom und Zeilen-Highlight im Bonfoto-Viewer beim Antippen oder Bearbeiten eines Vorschlagsartikels eingebaut.
// FIX: Unqualifizierte lowercase()/uppercase()-Aufrufe auf Locale.ROOT umgestellt (tr-TR I/ı-Absicherung).
// FIX: Kaufdatum-Erkennung (inkl. gestörter Datumszeilen & ohne Jahr) mit dateDetected-Flag, Phantomzeilen-/K-Card-XTRA-/Beutel-Filter und Gewichts-Stückzahl-Schutz gehärtet.
// FIX: Stitch-First OCR-Seitenverschmelzung (stitchOcrPages), seitenübergreifende Datums-Extraktion und strikter Werbezeilen-Filter ("Sie sparen") ergänzt.
// FIX: stitchOcrPages auf 50-Zeilen-Suchfenster, Leerzeichen-/OCR-Dreher-Normalisierung (>= 0.72), Skip/Gap-Toleranz (>= 65%) und Cross-Page-Duplikat-Sicherung erweitert.
package com.example.myapplication

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.FoodCategory
import com.example.myapplication.data.Product
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognizer
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

object KassenzettelParser {

    data class ParseResult(
        val products: List<Product>,
        val supermarket: String?,
        val purchaseDate: Long,
        val totalAmount: Double,
        val sumItems: Double,
        val sumDeposit: Double,
        val sumDiscounts: Double,
        val calculatedTotal: Double,
        val isPlausible: Boolean,
        val difference: Double,
        val dateDetected: Boolean = false,
        val extractedReceiptTotal: Double = 0.0
    )

    private val gson = Gson()
    private var supermarketProfiles: List<SupermarketProfile> = emptyList()

    private val PRICE_REGEX = Regex("""(?<![\d.,])(-?\d+[,.]\d{2})(?!\d)\s*[AB12*#€]?""")
    private val TAX_SUFFIX_REGEX = Regex("""\s+(?:[AB12*#€]\s*|\d\s*)*$""")
    private val MULTIPLIER_REGEX = Regex("""^(\d+(?:[,.]\d+)?)\s*(?:kg|g|l|ml|stk|stück)?\s*[*xX]\s*(\d+[,.]\d{2})""", RegexOption.IGNORE_CASE)
    private val WEIGHING_REGEX = Regex("""^(\d+[,.]\d+)\s*(kg|g)\s*[*xXvV]\s*(\d+[,.]\d{2})\s*(?:€/kg|EUR/kg|€|EUR)?(?:\s+(-?\d+[,.]\d{2}))?""", RegexOption.IGNORE_CASE)

    fun cleanOcrPriceString(s: String): String {
        return s.replace('J', '5')
            .replace('I', '1')
            .replace('l', '1')
            .replace('O', '0')
            .replace('o', '0')
            .replace('S', '5')
            .replace('s', '5')
            .replace('B', '8')
            .replace('Y', '2')
            .replace('Z', '2')
    }

    fun isAddressOrHeaderLine(line: String, upper: String): Boolean {
        val hasZip = Regex("""\b\d{5}\b""").containsMatchIn(line)
        val startsWithZipCity = Regex("""^\d{5}\s+\p{L}""").containsMatchIn(line.trim()) && !PRICE_REGEX.containsMatchIn(line)
        val hasStreet = Regex("""(?i)\b(?:st\s*ra[ßs]e|straße|strasse|str\.?|weg|allee|platz|gasse|sibelius|jean)\b""").containsMatchIn(upper)
        val clean = upper.replace(Regex("""[\s.*#-]"""), "")
        val marketNames = setOf("ALDI", "ALDINORD", "ALDISUED", "REWE", "LIDL", "KAUFLAND", "EDEKA", "NETTO", "PENNY", "GLOBUS", "NAHKAUF")
        val isMarketName = clean in marketNames || marketNames.any { upper.startsWith(it) }
        return startsWithZipCity ||
               (hasZip && (hasStreet || upper.contains("WEIMAR") || upper.contains("WE IMAR") || upper.contains("JENA") || upper.contains("ERFURT") || upper.contains("BERLIN") || upper.contains("MÜNCHEN") || upper.contains("HAMBURG"))) ||
               hasStreet || isMarketName || upper.contains("GMBH") || upper.contains("UST-ID") || upper.contains("FILIALE")
    }

    // Aldi: "8 x 0,89 € ASTRA URTYP DOSE 7,12 € 2" oder "123456 2 x 0,89 1,78 B"
    private val ALDI_MULT_REGEX = Regex(
        """^(?:\d{5,6}\s+)?(\d+)\s*(?:[xX*]|Stk\.?\s*[aáà])\s*(\d+[,.]\d{2})\s*€?\s+(.*?)\s+(-?\d+[,.]\d{2})\s*(?:€\s*)?[AB12*#€]?\s*\d*$""",
        RegexOption.IGNORE_CASE
    )

    private val ALDI_LINE2_MULT_REGEX = Regex(
        """^(\d+)\s*[*xX]\s*(\d+[,.]\d{2})\s*(?:€|EUR)?\s+(-?\d+[,.]\d{2})\s*(?:€|EUR)?\s*[AB12*#€]?\s*\d*$""",
        RegexOption.IGNORE_CASE
    )

    // Lidl: "Catsan Katzenstreu 8,99 X 2 17,98 B"
    private val LIDL_MULT_REGEX = Regex(
        """^(.*?)\s+(\d+[,.]\d{2})\s*(?:[xX*]|Stk\.?\s*[aáà])\s*(\d+)\s+(-?\d+[,.]\d{2})\s*[AB12]?$""",
        RegexOption.IGNORE_CASE
    )

    // Standard: "Name 1,29 B" oder "Name 0,85 2" oder "123456 Kart.vfk 2,5kg 1,39 2"
    private val STANDARD_LINE_REGEX = Regex(
        """^(?:\d{5,6}\s+)?(.*?)\s+(-?\d+[,.]\d{2})\s*(?:€\s*)?[AB12*#€\d]?\s*$""",
        RegexOption.IGNORE_CASE
    )

    // Kaufland: "Lübzer Pils 2 * 1,09"
    private val KAUFLAND_INLINE_MULT = Regex(
        """^(.*?)\s+(\d+(?:[,.]\d+)?)\s*[*xX]\s*(\d+[,.]\d{2})\s*(?:€\s*)?$"""
    )

    private val FOOTER_STOP_WORDS = setOf(
        "SUMME", "GESAMT", "ZU ZAHLEN", "TOTAL", "KARTENZAHLUNG",
        "BARGELD", "GEG. BAR", "RÜCKGELD", "RUECKGELD", "ZAHLBETRAG", "GUTHABEN",
        "STEUER %", "KUNDENBELEG", "TERMINAL", "VISA", "GIROCARD",
        "MASTERCARD", "TSE-SIGNATUR", "PAYBACK", "LIDL PAY", "EC-CASH",
        "EMV-AID", "TERMINAL-ID", "TRACE", "BELEG-NR", "KARTEN-NR",
        "BAR", "KREDITKARTE", "EC-KARTE", "MWST", "MEHRWERTSTEUER",
        "UST", "STEUER", "ENDSUMME", "ZWISCHENSUMME", "GESAMTBETRAG",
        "UNBAR", "GUTSCHEIN", "COUPON", "APPLE PAY", "GOOGLE PAY"
    )

    private val IGNORE_KEYWORDS = setOf(
        "PFANDWERT", "PFAND", "LEERGUT", "MEHRWEG", "EINWEG", "DPG",
        "PAPIERTRAGETASCHE", "KNOTENBEUTEL", "TRAGETASCHE", "PAPIERTASCHE", "EINKAUFSTÜTE", "EINKAUFSTUETE", "PERMANENTTASCHE",
        "BELEGKOPIE", "BONKOPIE", "HERZLICH WILLKOMMEN", "VIELEN DANK", "AUF WIEDERSEHEN", "IHR EINKAUF",
        "KAUFLAND", "LIDL", "REWE", "NAHKAUF", "ALDI", "DM-DROGERIE", "GLOBUS", "NETTO", "EDEKA", "PENNY", "METRO", "ROSSMANN", "NORMA", "TEGUT",
        "STRASSE", "STR.", "WEIMAR", "JENA", "ERFURT", "ISSERSTEDT", "GMBH", "UST-ID", "DE1", "DE2",
        "EUR", "PREIS EUR", "PREIS", "SUMME", "GESAMT", "RABATT", "SOFORT-RABATT", "AKTION", "PFANDRÜCKGABE", "PFANDRUECKGABE",
        "MWST", "MEHRWERTSTEUER", "UST", "STEUER", "KARTENZAHLUNG", "EC-KARTE", "GIROCARD", "VISA", "MASTERCARD",
        "DATUM", "DATE", "UHRZEIT", "ZEIT", "TERMINAL", "KUNDE", "KASSIERER", "BEDIENER"
    )

    fun isDepositLine(upper: String): Boolean {
        return upper.contains("EINWEGPFAND") || upper.contains("MEHRWEGPFAND") ||
               upper.contains("PFAND") || upper.contains("LEERGUT") ||
               upper.contains("MEHRWEG") || upper.contains("EINWEG") ||
               upper.contains("DPG") || upper.contains("TRAEGER") ||
               upper.contains("TRÄGER") || upper.contains("KASTEN")
    }

    // FIX: Generische Rabatt-Erkennung für alle deutschen Supermärkte & Drogerien (Lidl Plus, PAYBACK, DeutschlandCard, App-Rabatt, Coupon, Aktionsrabatt, Treue, Sie sparen, K Card etc.).
    fun isExplicitDiscountLine(line: String, upper: String): Boolean {
        val isExplicitKeyword = upper.contains("RABATT") || upper.contains("PREISVORTEIL") ||
            upper.contains("COUPON") || upper.contains("AKTIONSRABATT") ||
            upper.contains("SOFORT-RABATT") || upper.contains("MENGENRABATT") ||
            upper.contains("APP-RABATT") || upper.contains("SIE SPAREN") ||
            upper.contains("TREUE") || upper.contains("PREISAENDERUNG") ||
            upper.contains("PREISÄNDERUNG") || upper.contains("DEUTSCHLANDCARD") ||
            upper.contains("K-CARD") || upper.contains("K CARD") || upper.contains("KCARD") ||
            upper.contains("LIDL PLUS") || Regex("""\bXTRA\b""").containsMatchIn(upper) ||
            (upper.contains("PAYBACK") && (PRICE_REGEX.containsMatchIn(line) || upper.contains("COUPON") || upper.contains("PUNKTE") || upper.contains("RABATT")))
        val isPureNegativePrice = line.trimStart().startsWith("-") &&
            PRICE_REGEX.containsMatchIn(line) &&
            line.replace(PRICE_REGEX, "").replace(Regex("""[AB12*#€\s.,+-]"""), "").isEmpty()
        return isExplicitKeyword || isPureNegativePrice
    }

    fun isTaxLine(upper: String): Boolean {
        return upper.contains("MWST") || upper.contains("MEHRWERTSTEUER") ||
               Regex("""\bUST\b""").containsMatchIn(upper) || upper.contains("STEUERSATZ") ||
               upper.contains("STEUERBETRAG") || upper.contains("STEUER %") ||
               upper.contains("STEUER-BETRAG") ||
               Regex("""\b(?:A|B|1|2)\s*=\s*\d+([.,]\d+)?\s*%""").containsMatchIn(upper) ||
               Regex("""\b\d+([.,]\d+)?\s*%\s*(?:MWST|UST|STEUER)\b""").containsMatchIn(upper) ||
               (upper.contains("STEUER") && !upper.contains("STEUERMARKE"))
    }

    fun isPaymentLine(upper: String): Boolean {
        return upper.contains("KARTENZAHLUNG") || upper.contains("EC-KARTE") ||
               upper.contains("EC-CASH") || upper.contains("GIROCARD") ||
               upper.contains("VISA") || upper.contains("MASTERCARD") ||
               upper.contains("MAESTRO") || upper.contains("AMEX") ||
               upper.contains("V-PAY") || upper.contains("KREDITKARTE") ||
               upper.contains("TERMINAL") || upper.contains("KUNDENBELEG") ||
               upper.contains("HÄNDLERBELEG") || upper.contains("HAENDLERBELEG") ||
               upper.contains("PAYBACK") || upper.contains("DEUTSCHLANDCARD") ||
               upper.contains("LIDL PAY") || upper.contains("APP-RABATT") ||
               upper.contains("APPLE PAY") || upper.contains("GOOGLE PAY") ||
               upper.contains("BARGELD") || upper.contains("GEG. BAR") ||
               upper.contains("GEGEBEN") || upper.contains("RÜCKGELD") ||
               upper.contains("RUECKGELD") || upper.contains("GUTSCHEIN") ||
               upper.contains("GUTSCHRIFT") || upper.contains("COUPON") ||
               upper.contains("BARAUSZAHLUNG") ||
               Regex("""\bBAR\b""").containsMatchIn(upper) ||
               Regex("""\bUNBAR\b""").containsMatchIn(upper)
    }

    fun isTotalOrSumLine(upper: String): Boolean {
        return upper.contains("SUMME") || upper.contains("GESAMT") ||
               upper.contains("ZU ZAHLEN") || upper.contains("TOTAL") ||
               upper.contains("ZAHLBETRAG") || upper.contains("GESAMTBETRAG") ||
               upper.contains("ENDSUMME") || upper.contains("ZWISCHENSUMME") || upper.contains("CWISCHENSUMME") ||
               Regex("""ZW[I1L]?\s*SCHEN\s*SUMME|ZW[I1L]SCHEN\s*SU""").containsMatchIn(upper) ||
               upper.contains("RECHNUNGSBETRAG") || upper.contains("SALDO")
    }

    fun isDateOrTimeLine(line: String, upper: String): Boolean {
        if (upper.contains("DATUM") || upper.contains("UHRZEIT") ||
            (upper.contains("ZEIT") && !upper.contains("ZEITSCHRIFT") && !upper.contains("MAHLZEIT")) ||
            upper.contains("STAND:") || upper.contains("DATE")) return true
        val dateMatch = Regex("""\b\d{1,2}\s*[.,/]\s*\d{1,2}\s*[.,/]\s*\d{2,4}\b""").find(line)
        if (dateMatch != null) {
            val withoutDate = line.replace(dateMatch.value, "").trim()
            if (withoutDate.isBlank() || withoutDate.matches(Regex("""[\d:/\s.,-]+(?:Uhr)?""", RegexOption.IGNORE_CASE))) return true
        }
        val timeMatch = Regex("""\b\d{2}:\d{2}(:\d{2})?\b""").find(line)
        if (timeMatch != null) {
            val withoutTime = line.replace(timeMatch.value, "").trim()
            if (withoutTime.isBlank() || withoutTime.matches(Regex("""[\d:/\s.-]+"""))) return true
        }
        return false
    }

    fun isNonFoodOrGarbage(upper: String): Boolean {
        val trimmed = upper.trim()
        if (trimmed == "POSITION" || trimmed == "POSITIONEN" || trimmed == "POS" || trimmed == "POS." ||
            Regex("""^POSITION(?:EN)?\s*\d*$""").matches(trimmed)) return true

        if (trimmed == "BEUTEL" || upper.contains("OBSTBEUTEL") || upper.contains("FRISCHEBEUTEL") ||
            upper.contains("TRAGEBEUTEL") || upper.contains("HEMDCHENBEUTEL") ||
            upper.contains("MEHRWEGBEUTEL") || upper.contains("PLASTIKBEUTEL") ||
            (Regex("""\bBEUTEL\b""").containsMatchIn(upper) &&
                !upper.contains("TEE") && !upper.contains("KOCH") &&
                !upper.contains("SCHMOR") && !upper.contains("SUPPE") &&
                !upper.contains("REIS"))) return true

        if (upper.contains("SIE SPAREN") || upper.contains("GESPART") ||
            Regex("""\bSPAREN\s+\d+%""").containsMatchIn(upper) ||
            upper.contains("ODER EUR")) return true

        if (upper.contains("PAPIERTRAGETASCHE") || upper.contains("TRAGETASCHE") ||
            upper.contains("KNOTENBEUTEL") || upper.contains("PAPIERTASCHE") ||
            upper.contains("PERMANENTTASCHE") || upper.contains("EINKAUFSTASCHE") ||
            upper.contains("EINKAUFSTÜTE") || upper.contains("EINKAUFSTUETE")) return true

        if (upper.contains("TSE-SIGNATUR") || upper.contains("TSE-SERIENNUMMER") ||
            upper.contains("TRANSAKTION") || upper.contains("BELEG-NR") ||
            upper.contains("BON-NR") || upper.contains("BONNR") ||
            upper.contains("TRACE-NR") || upper.contains("EMV-AID") ||
            upper.contains("TERMINAL-ID") || upper.contains("KASSEN-ID") ||
            upper.contains("KASSIERER") || upper.contains("BEDIENER") ||
            upper.contains("BELEGKOPIE") || upper.contains("BONKOPIE") ||
            upper.contains("HERZLICH WILLKOMMEN") || upper.contains("VIELEN DANK") ||
            upper.contains("AUF WIEDERSEHEN") || upper.contains("IHR EINKAUF")) return true

        if (upper.contains("WWW.") || upper.contains("HTTP:") || upper.contains("HTTPS:") ||
            upper.contains(".DE/") || upper.contains(".COM/") ||
            upper.contains("HOTLINE") || upper.contains("KUNDENSERVICE")) return true

        return false
    }

    fun isUnwantedReceiptLine(line: String, upper: String): Boolean {
        return isTotalOrSumLine(upper) || isTaxLine(upper) ||
               isPaymentLine(upper) || isDepositLine(upper) ||
               isDateOrTimeLine(line, upper) || isNonFoodOrGarbage(upper)
    }

    private val BRAND_DATABASE = mapOf(
        "MILSA" to "MILSA",
        "GUT BIO" to "GUT BIO",
        "MILSANI" to "MILSANI",
        "TANDIL" to "TANDIL",
        "CUCINA" to "CUCINA",
        "GOLDÄHREN" to "GOLDÄHREN",
        "GOLDAEHREN" to "GOLDÄHREN",
        "WIESENHOF" to "WIESENHOF",
        "RIO D'ORO" to "RIO D'ORO",
        "RIO D ORO" to "RIO D'ORO",
        "VOLLKORN KUMPEL" to "Vollkorn-Kumpel",
        "ROSENBROE.MOHN" to "Rosenbrötchen Mohn",
        "ROSENBROE. DKL." to "Rosenbrötchen dunkel",
        "ROSENBROE. DKL" to "Rosenbrötchen dunkel",
        "ROSENBROE DKL" to "Rosenbrötchen dunkel",
        "ROSENBROE." to "Rosenbrötchen",
        "ROSENBROE" to "Rosenbrötchen",
        "KAROTTENKRUEST." to "Karottenkrüstchen",
        "KAROTTENKRUEST" to "Karottenkrüstchen",
        "ROGGEN X" to "Roggen-Ecke",
        "SCHWW SCHINKEN" to "Schwarzwälder Schinken",
        "KNORR FIX CHILI C CAR" to "Knorr Fix Chili con Carne",
        "CASH CRANB MIX" to "Cashew-Cranberry-Mix",
        "ERDN GERÖS GES" to "Erdnüsse geröstet gesalzen",
        "H BRUSTFILET" to "Hähnchen-Brustfilet",
        "WAGNER ST PIZZA" to "Wagner Steinofen Pizza",
        "OUÄSE" to "Quäse",
        "EXSREIS" to "Expressreis",
        "AROTTENKRÜSTCHEN" to "Karottenkrüstchen",
        "KART.VFK 2,5KG" to "Kartoffeln",
        "KART.VFK" to "Kartoffeln",
        "FIN. HÄHNCHENBRUST C" to "Hähnchenbrust",
        "FIN. HÄHNCHENBRUST" to "Hähnchenbrust",
        "FIN. HÄHNCHENBR" to "Hähnchenbrust",
        "KLOSSTEIG 750 G" to "Kloßteig",
        "KLOSSTEIG" to "Kloßteig",
        "KLOßTEIG" to "Kloßteig",
        "K.BLATTSPINAT" to "K-Classic Blattspinat",
        "TH.WQ. MEDIUM" to "Thüringer Waldquell Medium",
        "TH.WQ. CLASSIC" to "Thüringer Waldquell Classic",
        "TH.WQ." to "Thüringer Waldquell",
        "PERF.FIT SENIOR" to "Katzenfutter Senior",
        "PERF.FIT" to "Perfect Fit Katzenfutter",
        "ES. BLUSE" to "Esmara Bluse",
        "SÖHNLEIN WHITE ICE" to "Söhnlein White Ice",
        "APEROL APERITIVO" to "Aperol Aperitivo",
        "KUSCHELWEICH" to "Kuschelweich Weichspüler",
        "PROTEIN KÄSE MILD" to "Protein Käse mild",
        "BAUTZ.SENF MS" to "Bautz'ner Senf mittelscharf",
        "PRES. LA BRIQUE" to "Président La Brique Weichkäse",
        "SCHEIBENKL. APFEL" to "Scheibenklar Apfel Scheibenreiniger",
        "GOURMET PERLE" to "Gourmet Perle Katzenfutter",
        "HÄ-GESCHNETZELTES" to "Hähnchen-Geschnetzeltes",
        "GEFL.FLEISCHWURST" to "Geflügelfleischwurst",
        "EDELSCHI." to "Edelschimmelkäse",
        "BENS EXPRESSREIS" to "Ben's Original Expressreis",
        "DELV.SPAGHETTI" to "Delverde Spaghetti",
        "KLC GEH. TOM." to "K-Classic Gehackte Tomaten",
        "KLC.AMER.COOKIES" to "K-Classic American Cookies",
        "ROTW. WEISSB." to "Rotwein Weißburgunder",
        "KN.FIX" to "Knorr Fix",
        "FOL EPI LEGERE" to "Fol Epi Légère",
        "CHURRO BITES" to "Churro Bites",
        "K.NATURJOGHURT" to "K-Classic Naturjoghurt",
        "ÜLTJE ERDNÜSSE" to "Ültje Erdnüsse",
        "WAGNER RUSTIPANI" to "Wagner Rustipani",
        "MOPRO JOGHURT" to "Molkerei Joghurt",
        "MOPRO" to "Molkerei",
        "MÖNCHOF" to "Mönchshof",
        "MÖNCH." to "Mönchshof",
        "JA! MILCH 1,5%" to "Ja Milch",
        "JA! MILCH" to "Ja Milch",
        "JA!" to "Ja",
        "DBIO" to "dmBio",
        "DABIO" to "dmBio",
        "DEBIO" to "dmBio",
        "DEIN BESTES" to "Dein Bestes",
        "HACKF. GEM." to "Hackfleisch gemischt",
        "LANDLEBERWURST" to "Landleberwurst",
        "ASTRA URTYP" to "Astra Urtyp",
        "MORTADELLA PAPRI" to "Mortadella Paprika",
        "GEWUERZSPEKULAT." to "Gewürzspekulatius",
        "HIO EIER OKT" to "Bio Eier 10er",
        "KÄSESCHEIBENBUTTERK." to "Butterkäse Scheiben",
        "LIGHT ROHSCHINKEN" to "Rohschinken Light",
        "CLC" to "K-Classic",
        "KLC." to "K-Classic",
        "KLC" to "K-Classic",
        "MEG. FEINESÜSSRAHM" to "Meggler Feine Süßrahmbutter",
        "SENS EXPRESSREIS" to "Ben's Original Expressreis",
        "CAROTTENKRÜSTCHEN" to "Karottenkrüstchen",
        "CATSAN" to "Catsan Katzenstreu",
        "ALNIGHURT 5000 GLAS" to "Almjoghurt 500g Glas",
        "ALNIGHURT" to "Almjoghurt",
        "TSCHINKEN" to "Saftschinken 100g",
        "MEGGL E SCHEIBEN" to "Meggle Schmelzkäsescheiben",
        "GP POCH KALO" to "Gourmet Perle Katzenfutter",
        "GP POCH" to "Gourmet Perle Katzenfutter",
        "GOLR NET A L8 CARTE" to "Gourmet Perle Katzenfutter",
        "GOR NET A LA CARTE" to "Gourmet Perle Katzenfutter",
        "GUT&G" to "Gut & Günstig",
        "G&G" to "Gut & Günstig",
        "CORNEDBEEF" to "Corned Beef",
        "CORNED BEEF" to "Corned Beef",
        "STREICHMETTW." to "Streichmettwurst",
        "TEEWURST" to "Teewurst",
        "WIENER" to "Wiener Würstchen",
        "KLC KIDNEYBOHNEN" to "K-Classic Kidneybohnen",
        "KLC.GEMÜSEMAIS" to "K-Classic Gemüsemais",
        "KLC.CASH.CRANB.MIX" to "K-Classic Cashew-Cranberry-Mix",
        "KLC.ERDN.GERÖS/GES" to "K-Classic Erdnüsse geröstet gesalzen",
        "K.SCHWW.SCHINKEN" to "K-Classic Schwarzwälder Schinken",
        "KPUR.H.BRUSTFILET" to "K-Purland Hähnchenbrustfilet",
        "KLC.WALNUSSKERNE" to "K-Classic Walnusskerne",
        "KLC CANTUCCINI" to "K-Classic Cantuccini",
        "BO SCHNITTBROETCHEN" to "Schnittbrötchen",
        "BO-BIO WEIZENBROETCHEN" to "Bio Weizenbrötchen",
        "BO-BIO DINKELRUSTI" to "Bio Dinkelrusti Brötchen",
        "BO-BIO BB VITALRUSTI" to "Bio Vitalrusti Brötchen",
        "TWQ MEDIUM" to "Thüringer Waldquell Medium",
        "TWQ KLASSIK" to "Thüringer Waldquell Classic",
        "GL CREME FRAICHE" to "Crème Fraîche",
        "GL JOGH." to "Joghurt",
        "BIO BB EIER" to "Bio Eier",
        "BIO BB ZITRONENSSAFT" to "Bio Zitronensaft",
        "BIO BB KRAEUT." to "Bio Kräuter",
        "MINIPFLAUMEN TOMATEN" to "Mini-Pflaumentomaten",
        "MILR.MUERITZER" to "Milram Müritzer Käse",
        "MILRAM RAHMKAESE" to "Milram Rahmkäse",
        "GW GARTENSALAT" to "Gartensalat",
        "MAGGI FIX CARBO" to "Maggi Fix Carbonara",
        "MOENCH.LANDBIER" to "Mönchshof Landbier",
        "MOENCHSHOF ZWICK" to "Mönchshof Zwickl",
        "MIREE DATTEL-CUR" to "Miree Dattel-Curry",
        "KOCHSCHINKEN O." to "Kochschinken",
        "CHERRYRISPENTOM." to "Cherry-Rispentomaten",
        "FIN.SWEET CHILI" to "Finesse Sweet Chili",
        "FINESSE HÄHNCHEN" to "Finesse Hähnchen",
        "FINESSE HAEHNCHEN" to "Finesse Hähnchen",
        "GG ENTE/SPINAT" to "Gourmet Gold Ente & Spinat",
        "GG LAMM/BOHN" to "Gourmet Gold Lamm & Bohnen",
        "GG PAST" to "Gourmet Gold Pastete",
        "GOUR.PASTETE" to "Gourmet Gold Pastete",
        "GOUR.PAST." to "Gourmet Gold Pastete",
        "BROTAUFSTR.THUNFISCH" to "Brotaufstrich Thunfisch",
        "BROT TOMA/MOZARELLA" to "Brotaufstrich Tomate-Mozzarella"
    )

    data class SupermarketProfile(
        val name: String,
        val trigger: List<String>,
        val stopWords: List<String>,
        val ignorePatterns: List<String>,
        val priceRegex: String
    )

    fun loadProfiles(context: Context) {
        try {
            val json = context.assets.open("supermarkets.json").bufferedReader().use { it.readText() }
            val type = object : TypeToken<List<SupermarketProfile>>() {}.type
            supermarketProfiles = gson.fromJson(json, type)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    data class OcrLinePosition(
        val text: String,
        val rect: Rect,
        val normalizedBox: String,
        val normalizedY: Float,
        val pageIndex: Int = 0
    )

    data class ParseVisionResult(
        val products: List<Product>,
        val unrecognizedBoxes: List<Rect>,
        val supermarket: String?,
        val purchaseDate: Long,
        val detectedTotal: Double = 0.0,
        val depositSum: Double = 0.0,
        val discountSum: Double = 0.0,
        val linePositions: List<OcrLinePosition> = emptyList(),
        val dateDetected: Boolean = false
    )

    data class TotalComparisonSummary(
        val itemsSum: Double,
        val depositSum: Double,
        val discountSum: Double,
        val calculatedReceiptTotal: Double,
        val detectedReceiptTotal: Double,
        val difference: Double,
        val hasReceiptTotal: Boolean,
        val hasSignificantMismatch: Boolean
    )

    /**
     * Vergleicht die Summe der erkannten Lebensmittel-Positionen (zuzüglich Pfand, abzüglich nicht direkt verrechneter Rabatte)
     * mit der auf dem Kassenbon ausgewiesenen Endsumme, ohne Pfand oder Rabatte als Vorratsartikel zu führen.
     */
    fun compareItemsWithReceiptTotal(
        itemsSum: Double,
        detectedReceiptTotal: Double,
        depositSum: Double = 0.0,
        discountSum: Double = 0.0,
        toleranceEur: Double = 0.05
    ): TotalComparisonSummary {
        val roundedItems = Math.round(itemsSum * 100.0) / 100.0
        val roundedDeposit = Math.round(depositSum * 100.0) / 100.0
        val roundedDiscount = Math.round(discountSum * 100.0) / 100.0
        val calculated = Math.round((roundedItems + roundedDeposit - roundedDiscount).coerceAtLeast(0.0) * 100.0) / 100.0
        val roundedDetected = Math.round(detectedReceiptTotal * 100.0) / 100.0
        val hasTotal = roundedDetected > 0.01
        val diff = if (hasTotal) Math.round((calculated - roundedDetected) * 100.0) / 100.0 else 0.0
        // Falls Pfand im Beleg schon separat oder gar nicht vorlag, prüfen wir sowohl mit als auch ohne Pfand auf Toleranz
        val rawDiffWithoutExtras = if (hasTotal) abs(roundedItems - roundedDetected) else 0.0
        val effectiveMinDiff = minOf(abs(diff), rawDiffWithoutExtras)
        val mismatch = hasTotal && effectiveMinDiff > toleranceEur

        return TotalComparisonSummary(
            itemsSum = roundedItems,
            depositSum = roundedDeposit,
            discountSum = roundedDiscount,
            calculatedReceiptTotal = calculated,
            detectedReceiptTotal = roundedDetected,
            difference = diff,
            hasReceiptTotal = hasTotal,
            hasSignificantMismatch = mismatch
        )
    }

    data class MultiplierData(
        val quantity: Double,
        val unit: String,
        val unitPrice: Double? = null,
        val remainder: String = ""
    )

    // FIX: Gewichts-OCR-Normalisierung für Muster wie "0 420 K9" / "0,420 K9" -> "0,420 kg".
    fun normalizeWeightOcr(input: String): String {
        if (input.isBlank()) return input
        return input
            .replace(Regex("""\b(\d)\s+(\d{3})\s*[kK][gG9qQ]\b"""), "$1,$2 kg")
            .replace(Regex("""\b(\d+[.,]\d{2,3})\s*[kK][9qQ]\b"""), "$1 kg")
    }

    fun parseWeightKg(rawText: String): Double? {
        val normalized = normalizeWeightOcr(rawText)
        val m = Regex("""(?i)\b(\d+[.,]\d{2,3})\s*kg\b""").find(normalized) ?: return null
        val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return if (value > 0.0) Math.round(value * 100.0) / 100.0 else null
    }

    fun extrahiereMengenangaben(aktuelleZeile: String): MultiplierData? {
        val lower = normalizeWeightOcr(aktuelleZeile).lowercase(Locale.ROOT)
        // Sucht nach Mustern wie "3 x 1,50", "3 x", "0,500 kg x 2,99", "0,500 kg"
        val mengenMuster = Regex("""(\d+(?:[.,]\d+)?)\s*(x|\*|kg)\s*(\d+[,.]\d{2})?""", RegexOption.IGNORE_CASE)
        val treffer = mengenMuster.find(lower)
        if (treffer != null) {
            val menge = treffer.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
            val einheit = if (treffer.groupValues[2].contains("kg")) "kg" else "Stk."
            val priceStr = treffer.groupValues.getOrNull(3)?.replace(',', '.')
            val price = priceStr?.toDoubleOrNull()
            val remainder = normalizeWeightOcr(aktuelleZeile).substring(treffer.range.last + 1).trim()
            return MultiplierData(quantity = menge, unit = einheit, unitPrice = price, remainder = remainder)
        }
        return null
    }

    fun analyzeHeader(headerRows: List<String>): Pair<String?, Long?> {
        val combinedHeader = headerRows.joinToString(" ")
        val upper = combinedHeader.uppercase(Locale.ROOT)

        val supermarket = when {
            upper.contains("REWE") || upper.contains("NAHKAUF") -> "Rewe"
            upper.contains("EDEKA") || upper.contains("GUT & GÜNSTIG") || upper.contains("GUT&GÜNSTIG") -> "Edeka"
            upper.contains("KAUFLAND") || upper.contains("K CARD") || upper.contains("K-CLASSIC") -> "Kaufland"
            upper.contains("LIDL") -> "Lidl"
            upper.contains("ALDI") -> "Aldi"
            upper.contains("NETTO") -> "Netto"
            upper.contains("PENNY") -> "Penny"
            upper.contains("METRO") -> "Metro"
            upper.contains("GLOBUS") -> "Globus"
            upper.contains("DM-DROGERIE") || upper.contains(" DM ") -> "dm"
            upper.contains("ROSSMANN") -> "Rossmann"
            upper.contains("NORMA") -> "Norma"
            upper.contains("TEGUT") -> "Tegut"
            else -> null
        }

        // FIX: Zweistellige Jahreszahlen (.26 -> 2026) und leichte OCR-Trennzeichen-Fehler (Komma/Leerzeichen) auch im Header erkennen.
        val dateRegex = Regex("""(?<!\d)(\d{1,2})\s*[.,/]\s*(\d{1,2})\s*[.,/]\s*(\d{2,4})(?!\d)""")
        var purchaseDate: Long? = null
        for (line in headerRows) {
            val m = dateRegex.find(line)
            if (m != null) {
                val d = m.groupValues[1].toIntOrNull() ?: continue
                val mo = (m.groupValues[2].toIntOrNull() ?: continue) - 1
                var y = m.groupValues[3].toIntOrNull() ?: continue
                if (y < 100) y += 2000
                if (d in 1..31 && mo in 0..11 && y in 2020..2035) {
                    purchaseDate = createCalendarMillis(y, mo, d)
                    break
                }
            }
        }
        return Pair(supermarket, purchaseDate)
    }

    private fun formatNormalizedBox(rect: Rect?, imgW: Int, imgH: Int): Pair<String?, Float?> {
        if (rect == null || imgW <= 0 || imgH <= 0) return null to null
        val l = (rect.left.toFloat() / imgW.toFloat()).coerceIn(0f, 1f)
        val t = (rect.top.toFloat() / imgH.toFloat()).coerceIn(0f, 1f)
        val r = (rect.right.toFloat() / imgW.toFloat()).coerceIn(0f, 1f)
        val b = (rect.bottom.toFloat() / imgH.toFloat()).coerceIn(0f, 1f)
        val cy = ((t + b) * 0.5f).coerceIn(0f, 1f)
        return String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", l, t, r, b) to cy
    }

    /**
     * Verknüpft erkannte Artikel (z. B. aus Gemini-Erkennung oder Text-Parser) per Text- und Preisabgleich
     * mit den ML-Kit Text.Line-Koordinaten der jeweiligen Bon-Seite.
     */
    fun attachCoordinatesToProducts(
        products: List<Product>,
        linePositions: List<OcrLinePosition>,
        imageWidth: Int,
        imageHeight: Int,
        pageIndex: Int = 0
    ): List<Product> {
        if (products.isEmpty()) return emptyList()
        val safeW = imageWidth.coerceAtLeast(1)
        val safeH = imageHeight.coerceAtLeast(1)
        // FIX: Bereits zugeordnete Zeilen-Indizes verfolgen, damit Duplikate auf verschiedenen Seiten ihren echten pageIndex behalten.
        val usedLineIndices = mutableSetOf<Int>()

        return products.map { prod ->
            val existingRect = prod.boundingBox?.let { parseBoxRect(it) }
            if (existingRect != null) {
                val (normBox, normY) = formatNormalizedBox(existingRect, safeW, safeH)
                prod.copy(
                    pageIndex = pageIndex,
                    normalizedBox = prod.normalizedBox ?: normBox,
                    normalizedY = prod.normalizedY ?: normY
                )
            } else if (linePositions.isNotEmpty()) {
                val rawQuery = (prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name).lowercase(Locale.GERMAN).trim()
                val cleanQuery = prod.name.lowercase(Locale.GERMAN).trim()
                val queryTokens = (rawQuery.split(Regex("""[^a-z0-9äöüß]+""")) + cleanQuery.split(Regex("""[^a-z0-9äöüß]+""")))
                    .filter { it.length >= 3 }
                    .distinct()
                val priceComma = String.format(Locale.GERMANY, "%.2f", prod.price)
                val priceDot = String.format(Locale.US, "%.2f", prod.price)

                var bestLine: OcrLinePosition? = null
                var bestScore = 0.0
                var bestIdx = -1

                for ((posIdx, pos) in linePositions.withIndex()) {
                    if (posIdx in usedLineIndices) continue
                    val lineLower = pos.text.lowercase(Locale.GERMAN)
                    val simRaw = ReceiptImportSanitizer.calculateSimilarity(rawQuery, lineLower)
                    val simClean = ReceiptImportSanitizer.calculateSimilarity(cleanQuery, lineLower)
                    val tokenHits = if (queryTokens.isNotEmpty()) {
                        queryTokens.count { tok -> lineLower.contains(tok) }.toDouble() / queryTokens.size.toDouble()
                    } else 0.0
                    val priceBonus = if (prod.price > 0.0 && (lineLower.contains(priceComma) || lineLower.contains(priceDot))) 0.25 else 0.0
                    val score = maxOf(simRaw, simClean, tokenHits * 0.85) + priceBonus
                    if (score > bestScore) {
                        bestScore = score
                        bestLine = pos
                        bestIdx = posIdx
                    }
                }

                if (bestLine != null && bestScore >= 0.35) {
                    usedLineIndices.add(bestIdx)
                    val r = bestLine.rect
                    prod.copy(
                        pageIndex = bestLine.pageIndex,
                        boundingBox = "${r.left},${r.top},${r.right},${r.bottom}",
                        normalizedBox = bestLine.normalizedBox,
                        normalizedY = bestLine.normalizedY
                    )
                } else {
                    prod.copy(pageIndex = pageIndex)
                }
            } else {
                prod.copy(pageIndex = pageIndex)
            }
        }
    }

    // FIX: Typische OCR-Zeichenverwechslungen (l/I/1/| -> l, 0 -> o, rn -> m) vor dem Duplikat- und Stitch-Abgleich normalisieren
    // (z. B. "Nikolaustopf Bepfl" == "Nikolaustopf Bepf1").
    private fun normalizeLineForStitching(line: String): String {
        return ReceiptImportSanitizer.fixUmlautsAndEncoding(line)
            .lowercase(Locale.ROOT)
            .replace("ä", "a")
            .replace("ö", "o")
            .replace("ü", "u")
            .replace("ß", "s")
            .replace(Regex("""-?\d+[,.]\d{2}\s*[ab12*#€]?"""), "")
            .replace("rn", "m")
            .replace('1', 'l')
            .replace('i', 'l')
            .replace('|', 'l')
            .replace('0', 'o')
            .replace(Regex("""\d+"""), "")
            .replace(Regex("""[\s._\-/]+"""), "")
            .replace(Regex("""[^a-z]+"""), "")
            .trim()
    }

    private fun stitchLinesMatch(normA: String, normB: String): Boolean {
        if (normA.isBlank() || normB.isBlank()) return false
        if (normA == normB) return true
        val minLen = minOf(normA.length, normB.length)
        if (minLen >= 4) {
            if (ReceiptImportSanitizer.calculateSimilarity(normA, normB) >= 0.72) return true
        }
        if (minLen >= 6) {
            if (normA.contains(normB) || normB.contains(normA)) return true
            var prefix = 0
            while (prefix < minLen && normA[prefix] == normB[prefix]) prefix++
            if (prefix >= 6 && prefix.toDouble() / minLen.toDouble() >= 0.72) return true
        }
        return false
    }

    data class PageOverlap(
        val fromPageIndex: Int,
        val toPageIndex: Int,
        val matchedAnchors: Int,
        val overlapLineNorms: Set<String> = emptySet()
    )

    data class UncertainPageTransition(
        val fromPageIndex: Int,
        val toPageIndex: Int,
        val reason: String
    )

    data class StitchResult(
        val lines: List<String>,
        val overlaps: List<PageOverlap> = emptyList(),
        val uncertainTransitions: List<UncertainPageTransition> = emptyList(),
        val removedLineCount: Int = 0
    )

    // FIX: Überlappungen nur am tatsächlichen Seitenübergang; abweichende Preise und nicht
    // zugeordnete Zeilen niemals als Duplikat verwerfen. Unklare Ein-Zeilen-Übergänge bleiben erhalten.
    fun stitchOcrPages(pageLines: List<List<String>>): List<String> =
        stitchOcrPagesDetailed(pageLines).lines

    fun stitchOcrPagesDetailed(pageLines: List<List<String>>): StitchResult {
        val indexedPages = pageLines.mapIndexedNotNull { pageIndex, lines ->
            val cleaned = lines.map { it.trim() }.filter { it.isNotBlank() }
            if (cleaned.isEmpty()) null else pageIndex to cleaned
        }
        if (indexedPages.isEmpty()) return StitchResult(emptyList())
        if (indexedPages.size == 1) return StitchResult(indexedPages.first().second)

        val rawTotalLines = indexedPages.sumOf { it.second.size }

        fun prices(line: String): List<String> = PRICE_REGEX.findAll(line)
            .map { it.groupValues[1].replace(',', '.') }.toList()

        fun isUnpricedHeader(line: String): Boolean {
            if (PRICE_REGEX.containsMatchIn(line)) return false
            val upper = line.uppercase(Locale.ROOT)
            return isAddressOrHeaderLine(line, upper) || isHeaderOrNoiseLine(line, upper)
        }

        data class Overlap(val pairs: List<Pair<Int, Int>>, val anchors: Int, val span: Int, val ratio: Double)
        var stitched = indexedPages.first().second.toMutableList()
        val confirmedOverlaps = mutableListOf<PageOverlap>()
        val uncertainTransitions = mutableListOf<UncertainPageTransition>()

        for (stepIdx in 1 until indexedPages.size) {
            val prevPageIndex = indexedPages[stepIdx - 1].first
            val (nextPageIndex, nextPage) = indexedPages[stepIdx]
            val stitchedNorm = stitched.map(::normalizeLineForStitching)
            val nextNorm = nextPage.map(::normalizeLineForStitching)
            val previousPrices = stitched.map(::prices)
            val nextPrices = nextPage.map(::prices)
            val tailSearchStart = (stitched.size - 50).coerceAtLeast(0)
            val headSearchLimit = minOf(nextPage.size, 50)

            fun linesMatchAt(idxA: Int, idxB: Int): Boolean {
                val aPrices = previousPrices[idxA]
                val bPrices = nextPrices[idxB]
                if (aPrices.isNotEmpty() && bPrices.isNotEmpty() && aPrices != bPrices) return false
                val a = stitchedNorm[idxA]
                val b = nextNorm[idxB]
                return if (a.isBlank() && b.isBlank()) {
                    stitched[idxA].replace(" ", "") == nextPage[idxB].replace(" ", "")
                } else {
                    stitchLinesMatch(a, b)
                }
            }

            // Ein späterer Start auf der neuen Seite ist nur hinter eindeutigen
            // Kopfzeilen zulässig, nicht hinter anderen (möglicherweise gekauften) Artikeln.
            val starts = (0 until headSearchLimit).takeWhile { j ->
                j == 0 || isUnpricedHeader(nextPage[j - 1])
            }
            var best: Overlap? = null
            for (i in tailSearchStart until stitched.size) {
                if (stitchedNorm[i].isBlank()) continue
                for (j in starts) {
                    if (!linesMatchAt(i, j)) continue

                    var curA = i
                    var curB = j
                    var matchedAnchors = 0
                    var totalSteps = 0
                    val pairs = mutableListOf<Pair<Int, Int>>()

                    while (curA < stitched.size && curB < nextPage.size) {
                        if (linesMatchAt(curA, curB)) {
                            pairs.add(curA to curB)
                            if (stitchedNorm[curA].isNotBlank()) matchedAnchors++
                            totalSteps++
                            curA++
                            curB++
                        } else {
                            val canSubstitute = curA + 1 < stitched.size && curB + 1 < nextPage.size &&
                                linesMatchAt(curA + 1, curB + 1)
                            val canSkipA = curA + 1 < stitched.size && linesMatchAt(curA + 1, curB)
                            val canSkipB = curB + 1 < nextPage.size && linesMatchAt(curA, curB + 1)
                            val canSkip2 = curA + 2 < stitched.size && curB + 2 < nextPage.size &&
                                linesMatchAt(curA + 2, curB + 2)
                            when {
                                canSubstitute -> {
                                    totalSteps++
                                    curA++
                                    curB++
                                }
                                canSkipA -> {
                                    totalSteps++
                                    curA++
                                }
                                canSkipB -> {
                                    totalSteps++
                                    curB++
                                }
                                canSkip2 && matchedAnchors >= 2 -> {
                                    totalSteps += 2
                                    curA += 2
                                    curB += 2
                                }
                                else -> break
                            }
                        }
                    }

                    val lastPair = pairs.lastOrNull() ?: continue
                    // Ein Treffer irgendwo in den letzten 50 Zeilen ist noch keine
                    // Seitenüberlappung. Das Ende der bisherigen Seite muss passen.
                    if (lastPair.first != stitched.lastIndex) continue
                    val ratio = if (totalSteps > 0) pairs.size.toDouble() / totalSteps else 0.0
                    val span = maxOf(lastPair.first - i + 1, lastPair.second - j + 1)
                    if (matchedAnchors < 2 || ratio < 0.65) continue
                    val previous = best
                    if (previous == null || matchedAnchors > previous.anchors ||
                        (matchedAnchors == previous.anchors && ratio > previous.ratio) ||
                        (matchedAnchors == previous.anchors && ratio == previous.ratio && span > previous.span)
                    ) {
                        best = Overlap(pairs.toList(), matchedAnchors, span, ratio)
                    }
                }
            }

            val overlap = best
            if (overlap == null) {
                // Ein einziger gleicher Artikel am Übergang kann ein echter Doppel-Kauf sein.
                // Den bestehenden Ein-Zeilen-Fallback nur für sichere, identische Kopf-/Adresszeilen nutzen.
                val lastIdx = stitched.lastIndex
                if (lastIdx >= 0 && stitchedNorm[lastIdx].length >= 10 &&
                    stitched[lastIdx] == nextPage[0] && isUnpricedHeader(stitched[lastIdx])
                ) {
                    confirmedOverlaps.add(
                        PageOverlap(
                            fromPageIndex = prevPageIndex,
                            toPageIndex = nextPageIndex,
                            matchedAnchors = 1,
                            overlapLineNorms = setOf(stitchedNorm[lastIdx]).filter { it.isNotBlank() }.toSet()
                        )
                    )
                    stitched.addAll(nextPage.drop(1))
                } else {
                    val singleBoundaryMatch = lastIdx >= 0 && nextPage.isNotEmpty() &&
                        stitchedNorm[lastIdx].isNotBlank() &&
                        linesMatchAt(lastIdx, 0)
                    val reason = if (singleBoundaryMatch) {
                        "Einzelne gleiche Zeile am Übergang – bitte prüfen"
                    } else {
                        "Kein sicherer Seitenübergang erkannt – bitte prüfen"
                    }
                    uncertainTransitions.add(
                        UncertainPageTransition(
                            fromPageIndex = prevPageIndex,
                            toPageIndex = nextPageIndex,
                            reason = reason
                        )
                    )
                    stitched.addAll(nextPage)
                }
                continue
            }

            val overlapStartPrev = overlap.pairs.first().first
            val overlapEndNext = overlap.pairs.last().second
            val overlapNorms = buildSet {
                stitchedNorm.subList(overlapStartPrev, stitchedNorm.size)
                    .filter { it.isNotBlank() }
                    .forEach(::add)
                nextNorm.subList(0, (overlapEndNext + 1).coerceAtMost(nextNorm.size))
                    .filter { it.isNotBlank() }
                    .forEach(::add)
            }
            confirmedOverlaps.add(
                PageOverlap(
                    fromPageIndex = prevPageIndex,
                    toPageIndex = nextPageIndex,
                    matchedAnchors = overlap.anchors,
                    overlapLineNorms = overlapNorms
                )
            )

            // Nur tatsächlich zugeordnete Zeilen zusammenführen. Lücken aus beiden
            // Aufnahmen in Reihenfolge behalten, auch bei abweichender OCR/Preiszeile.
            val merged = mutableListOf<String>()
            var previousCursor = 0
            var nextCursor = overlap.pairs.first().second
            for ((previousIndex, nextIndex) in overlap.pairs) {
                merged.addAll(stitched.subList(previousCursor, previousIndex))
                merged.addAll(nextPage.subList(nextCursor, nextIndex))
                // War der Preis in der ersten Aufnahme nicht lesbar, den vollständigen
                // Text aus der zweiten bevorzugen statt die Preisangabe zu verlieren.
                merged.add(
                    if (previousPrices[previousIndex].isEmpty() && nextPrices[nextIndex].isNotEmpty()) {
                        nextPage[nextIndex]
                    } else {
                        stitched[previousIndex]
                    }
                )
                previousCursor = previousIndex + 1
                nextCursor = nextIndex + 1
            }
            merged.addAll(stitched.subList(previousCursor, stitched.size))
            merged.addAll(nextPage.subList(nextCursor, nextPage.size))
            stitched = merged
        }

        val removedCount = (rawTotalLines - stitched.size).coerceAtLeast(0)
        return StitchResult(
            lines = stitched,
            overlaps = confirmedOverlaps,
            uncertainTransitions = uncertainTransitions,
            removedLineCount = removedCount
        )
    }

    // FIX: Ausreißer-Vergleichspreise (z. B. verrutschte Zwischensumme 79,18 € -> -76 €) herausfiltern.
    fun isPlausibleComparisonPrice(currentUnitPrice: Double, historicalUnitPrice: Double): Boolean {
        if (historicalUnitPrice <= 0.05 || historicalUnitPrice > 50.0) return false
        if (currentUnitPrice > 0.0 && historicalUnitPrice > currentUnitPrice * 5.0 && (historicalUnitPrice - currentUnitPrice) > 15.0) {
            return false
        }
        return true
    }

    // FIX: Zwei Artikel mit unterschiedlichen nicht-leeren EANs/Barcodes dürfen niemals als Duplikat gelten.
    private fun hasDifferentNonBlankBarcodes(a: Product, b: Product): Boolean {
        val eanA = a.barcode?.trim()?.takeIf { it.isNotBlank() }
        val eanB = b.barcode?.trim()?.takeIf { it.isNotBlank() }
        return eanA != null && eanB != null && eanA != eanB
    }

    // FIX: Seitenübergreifende Duplikate nur noch bei nachgewiesener Seitenüberlappung entfernen; echte Doppelkäufe auf getrennten Seiten behalten.
    fun deduplicateCrossPageProducts(
        products: List<Product>,
        confirmedOverlaps: List<PageOverlap> = emptyList()
    ): List<Product> {
        if (products.size <= 1) return products
        val result = mutableListOf<Product>()
        for (candidate in products) {
            val candNorm = normalizeLineForStitching(candidate.name)
            val isDup = candNorm.isNotBlank() && result.any { existing ->
                if (hasDifferentNonBlankBarcodes(existing, candidate)) {
                    return@any false
                }
                val existNorm = normalizeLineForStitching(existing.name)
                if (existNorm.isBlank()) {
                    false
                } else if (existing.pageIndex != candidate.pageIndex) {
                    val minPage = minOf(existing.pageIndex, candidate.pageIndex)
                    val maxPage = maxOf(existing.pageIndex, candidate.pageIndex)
                    val matchingOverlap = confirmedOverlaps.firstOrNull { overlap ->
                        overlap.fromPageIndex == minPage && overlap.toPageIndex == maxPage &&
                            (overlap.overlapLineNorms.isEmpty() ||
                                overlap.overlapLineNorms.any { norm ->
                                    stitchLinesMatch(candNorm, norm) || stitchLinesMatch(existNorm, norm)
                                })
                    }
                    matchingOverlap != null &&
                        existing.quantity == candidate.quantity &&
                        abs(existing.price - candidate.price) <= 0.03 &&
                        stitchLinesMatch(existNorm, candNorm)
                } else {
                    // Selbe Seite: OCR-Dreher-Duplikate (z. B. "Nikolaustopf Bepfl" vs. "Nikolaustopf Bepf1" oder "Felix Knattbermi" vs. "Felix Knaliber Mi")
                    // zusammenführen, echte identische Doppelkäufe (gleicher Roh-Name) oder Artikel mit unterschiedlichen EANs jedoch behalten.
                    val differentSpelling = existing.name.trim().lowercase(Locale.ROOT) != candidate.name.trim().lowercase(Locale.ROOT)
                    differentSpelling &&
                        minOf(existNorm.length, candNorm.length) >= 8 &&
                        existing.quantity == candidate.quantity &&
                        abs(existing.price - candidate.price) <= 0.02 &&
                        (existNorm == candNorm || ReceiptImportSanitizer.calculateSimilarity(existNorm, candNorm) >= 0.78)
                }
            }
            if (!isDup) {
                result.add(candidate)
            }
        }
        return result
    }

    // FIX: Wenn die Gesamtsumme nach dem Stitching noch deutlich über der echten Bon-Summe liegt, nur nachgewiesene Duplikate entfernen.
    fun reconcileDuplicatesAgainstTotal(
        products: List<Product>,
        extractedReceiptTotal: Double,
        depositSum: Double = 0.0,
        discountSum: Double = 0.0,
        confirmedOverlaps: List<PageOverlap> = emptyList()
    ): List<Product> {
        if (products.size <= 1 || extractedReceiptTotal <= 0.0) return products
        val currentSum = products.sumOf { it.price } + depositSum - discountSum
        val initialExcess = currentSum - extractedReceiptTotal
        if (initialExcess <= 0.10) return products

        var remainingExcess = initialExcess
        val kept = mutableListOf<Product>()
        val seenProducts = mutableListOf<Product>()

        for (prod in products) {
            val normName = normalizeLineForStitching(prod.name)
            val roundedPrice = Math.round(prod.price * 100.0)

            val matchingPrevious = seenProducts.firstOrNull { prev ->
                if (hasDifferentNonBlankBarcodes(prev, prod)) {
                    return@firstOrNull false
                }
                val prevNorm = normalizeLineForStitching(prev.name)
                val prevRoundedPrice = Math.round(prev.price * 100.0)
                prevNorm == normName && prevRoundedPrice == roundedPrice && prev.quantity == prod.quantity
            }

            if (normName.isNotBlank() && matchingPrevious != null && remainingExcess > 0.05) {
                // Nachweisen, ob eine ECHTE Duplikat-Bedingung vorliegt:
                // 1) Überlappungs-Nachweis zwischen zwei Seiten (confirmedOverlaps)
                val minPage = minOf(matchingPrevious.pageIndex, prod.pageIndex)
                val maxPage = maxOf(matchingPrevious.pageIndex, prod.pageIndex)
                val isCrossPageOverlap = matchingPrevious.pageIndex != prod.pageIndex && confirmedOverlaps.any { overlap ->
                    overlap.fromPageIndex == minPage && overlap.toPageIndex == maxPage &&
                        (overlap.overlapLineNorms.isEmpty() || overlap.overlapLineNorms.any { norm ->
                            stitchLinesMatch(normName, norm)
                        })
                }

                // 2) Identischer OCR-BoundingBox-/Positions-Artifact auf derselben Seite
                val isSameBoxArtifact = matchingPrevious.pageIndex == prod.pageIndex &&
                    matchingPrevious.boundingBox != null && matchingPrevious.boundingBox == prod.boundingBox

                // Ein reiner Summenausgleich (isExactExcessMatch) wird nicht mehr als alleiniger Beweis gewertet,
                // um berechtigte Mehrfachkäufe gleicher Artikel (z.B. 2x Milch à 2.00) bei OCR-Fehlpreisen zu schützen.
                val isProvenDuplicate = isCrossPageOverlap || isSameBoxArtifact

                if (isProvenDuplicate && prod.price <= remainingExcess + 0.10) {
                    remainingExcess -= prod.price
                    continue // Nur echte nachgewiesene Duplikate entfernen
                }
            }

            seenProducts.add(prod)
            kept.add(prod)
        }
        return kept
    }

    data class PositionedOcrLine(
        val text: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val sourceIndex: Int = -1
    ) {
        val centerY: Float get() = (top + bottom) / 2f
        val height: Int get() = (bottom - top).coerceAtLeast(1)
    }

    private fun isPurePriceToken(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return false
        if (!PRICE_REGEX.containsMatchIn(trimmed)) return false
        val stripped = trimmed
            .replace(PRICE_REGEX, "")
            .replace(Regex("""[AB12*#€EUR\s.,+-]""", RegexOption.IGNORE_CASE), "")
        return stripped.isEmpty()
    }

    // FIX: Strikte Y-Zeilen-Paarung (boundingBox.centerY()) ohne 1-Zeilen-Preisversatz bei fehlender/getrennter erster Zeile.
    fun buildStrictYAlignedRows(lines: List<PositionedOcrLine>): List<Pair<String, List<PositionedOcrLine>>> {
        if (lines.isEmpty()) return emptyList()
        val avgHeight = lines.map { it.height }.average().toFloat().coerceAtLeast(10f)
        val sameLineTextTol = avgHeight * 0.55f

        val priceTokens = mutableListOf<PositionedOcrLine>()
        val textTokens = mutableListOf<PositionedOcrLine>()
        for (l in lines) {
            if (isPurePriceToken(l.text)) priceTokens.add(l) else textTokens.add(l)
        }

        // Linke Textfragmente auf derselben Y-Linie zusammenführen
        val mergedTextGroups = mutableListOf<MutableList<PositionedOcrLine>>()
        for (tok in textTokens.sortedBy { it.centerY }) {
            val target = mergedTextGroups.minByOrNull { grp ->
                val avgY = grp.map { it.centerY }.average().toFloat()
                abs(avgY - tok.centerY)
            }?.takeIf { grp ->
                val avgY = grp.map { it.centerY }.average().toFloat()
                abs(avgY - tok.centerY) <= sameLineTextTol
            }
            if (target != null) target.add(tok) else mergedTextGroups.add(mutableListOf(tok))
        }

        mergedTextGroups.sortBy { grp -> grp.map { it.centerY }.average() }

        // Typischen Zeilenabstand (rowPitch) ermitteln, um Sprünge auf Nachbarzeilen zu verhindern
        val textCenterYs = mergedTextGroups.map { grp -> grp.map { it.centerY }.average().toFloat() }
        val rowGaps = textCenterYs.zipWithNext { y1, y2 -> y2 - y1 }.filter { it > avgHeight * 0.6f }.sorted()
        val rowPitch = if (rowGaps.isNotEmpty()) rowGaps[rowGaps.size / 2] else avgHeight * 1.4f
        val strictYTol = minOf(avgHeight * 0.75f, rowPitch * 0.45f).coerceAtLeast(avgHeight * 0.45f)

        // FIX: Lineare Perspektiv-/Neigungs-Kompensation (priceY ≈ slope * textY + intercept) gegen Rand-Versatz wie bei Dinkel Krüstchen 1,99 / Schweizer Weckli 1,67.
        data class RawDeltaSample(val textY: Float, val signedDy: Float)
        val rawSamples = mutableListOf<RawDeltaSample>()
        for (p in priceTokens) {
            var bestSignedDy: Float? = null
            var bestTextY = 0f
            var bestAbs = Float.MAX_VALUE
            for (tIdx in mergedTextGroups.indices) {
                val grp = mergedTextGroups[tIdx]
                if (p.left <= grp.minOf { it.left }) continue
                val signed = p.centerY - textCenterYs[tIdx]
                val absDy = abs(signed)
                if (absDy < bestAbs) {
                    bestAbs = absDy
                    bestSignedDy = signed
                    bestTextY = textCenterYs[tIdx]
                }
            }
            if (bestSignedDy != null && bestAbs <= rowPitch * 0.75f) {
                rawSamples.add(RawDeltaSample(bestTextY, bestSignedDy))
            }
        }
        val medianDelta = if (rawSamples.size >= 3) {
            val sortedDeltas = rawSamples.map { it.signedDy }.sorted()
            val med = sortedDeltas[sortedDeltas.size / 2]
            val inliers = sortedDeltas.count { abs(it - med) <= avgHeight * 0.4f }
            if (inliers >= 3 && abs(med) <= rowPitch * 0.65f) med else 0f
        } else 0f

        var tiltSlope = 0f
        var tiltIntercept = medianDelta
        val inlierSamples = rawSamples.filter { abs(it.signedDy - medianDelta) <= maxOf(avgHeight * 0.8f, rowPitch * 0.45f) }
        if (inlierSamples.size >= 4) {
            val meanX = inlierSamples.map { it.textY.toDouble() }.average()
            val meanY = inlierSamples.map { it.signedDy.toDouble() }.average()
            val varX = inlierSamples.sumOf { (it.textY - meanX) * (it.textY - meanX) }
            if (varX > 100.0) {
                val covXY = inlierSamples.sumOf { (it.textY - meanX) * (it.signedDy - meanY) }
                val slopeCand = (covXY / varX).toFloat()
                if (abs(slopeCand) <= 0.12f) {
                    tiltSlope = slopeCand
                    tiltIntercept = (meanY - slopeCand * meanX).toFloat()
                }
            }
        }

        // 1-zu-1 optimale Paarung nach kleinstem |(centerY_price - expectedDy(textY)) - centerY_text|
        val matchYTol = minOf(avgHeight * 0.85f, rowPitch * 0.49f).coerceAtLeast(avgHeight * 0.5f)
        data class PairCandidate(val textIdx: Int, val priceIdx: Int, val dy: Float)
        val candidates = mutableListOf<PairCandidate>()
        for (tIdx in mergedTextGroups.indices) {
            val grp = mergedTextGroups[tIdx]
            val grpText = grp.sortedBy { it.left }.joinToString(" ") { it.text }.trim()
            if (PRICE_REGEX.containsMatchIn(grpText)) continue
            val grpY = textCenterYs[tIdx]
            val expectedDy = tiltSlope * grpY + tiltIntercept
            val grpLeft = grp.minOf { it.left }
            for (pIdx in priceTokens.indices) {
                val p = priceTokens[pIdx]
                if (p.left <= grpLeft) continue
                val dy = abs((p.centerY - expectedDy) - grpY)
                if (dy <= matchYTol) {
                    candidates.add(PairCandidate(tIdx, pIdx, dy))
                }
            }
        }
        candidates.sortBy { it.dy }

        val matchedTextIndices = mutableSetOf<Int>()
        val matchedPriceIndices = mutableSetOf<Int>()
        for (cand in candidates) {
            if (cand.textIdx in matchedTextIndices || cand.priceIdx in matchedPriceIndices) continue
            matchedTextIndices.add(cand.textIdx)
            matchedPriceIndices.add(cand.priceIdx)
            mergedTextGroups[cand.textIdx].add(priceTokens[cand.priceIdx])
        }

        // Verwaiste rechte Preis-Tokens (z. B. fehlende 1. Artikelzeile) NICHT auf die nächste Artikelzeile schieben
        val finalRows = mergedTextGroups.map { grp ->
            val sorted = grp.sortedBy { it.left }
            val rowText = sorted.joinToString(" ") { it.text }.trim()
            val rowY = sorted.map { it.centerY }.average().toFloat()
            Triple(rowY, rowText, sorted)
        }.sortedBy { it.first }

        return finalRows.filter { it.second.isNotBlank() }.map { Pair(it.second, it.third) }
    }

    fun parsePositionedOcrLines(
        lines: List<PositionedOcrLine>,
        corrections: Map<String, String> = emptyMap(),
        filename: String? = null
    ): ParseResult {
        val alignedRows = buildStrictYAlignedRows(lines)
        val reconstructed = alignedRows.joinToString("\n") { it.first }
        return parseReceiptDetailed(reconstructed, corrections, filename)
    }

    fun extractOrderedVisionLinesWithPositions(
        visionText: Text,
        pageIndex: Int = 0,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): Pair<List<String>, List<OcrLinePosition>> {
        val allLines = visionText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return Pair(emptyList(), emptyList())

        val positioned = allLines.mapIndexedNotNull { idx, line ->
            val box = line.boundingBox ?: return@mapIndexedNotNull null
            PositionedOcrLine(line.text, box.left, box.top, box.right, box.bottom, idx)
        }
        val alignedRows = buildStrictYAlignedRows(positioned)

        val inferredWidth = if (imageWidth > 0) imageWidth else (allLines.mapNotNull { it.boundingBox?.right }.maxOrNull() ?: 1000).coerceAtLeast(1)
        val inferredHeight = if (imageHeight > 0) imageHeight else (allLines.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: 2000).coerceAtLeast(1)

        val texts = mutableListOf<String>()
        val positions = mutableListOf<OcrLinePosition>()
        for ((text, group) in alignedRows) {
            if (text.isBlank()) continue
            texts.add(text)
            val l = group.minOf { it.left }
            val t = group.minOf { it.top }
            val r = group.maxOf { it.right }
            val b = group.maxOf { it.bottom }
            if (l < r && t < b) {
                val rect = Rect(l, t, r, b)
                val (normBox, normY) = formatNormalizedBox(rect, inferredWidth, inferredHeight)
                if (normBox != null && normY != null) {
                    positions.add(OcrLinePosition(text, rect, normBox, normY, pageIndex))
                }
            }
        }
        return Pair(texts, positions)
    }

    fun parseReceipt(
        visionText: Text,
        corrections: Map<String, String> = emptyMap(),
        pageIndex: Int = 0,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): List<Product> {
        return parseReceiptWithBoxes(visionText, corrections, pageIndex, imageWidth, imageHeight).products
    }

    fun parseReceiptWithBoxes(
        visionText: Text,
        corrections: Map<String, String> = emptyMap(),
        pageIndex: Int = 0,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): ParseVisionResult {
        val allLines = visionText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) {
            return ParseVisionResult(emptyList(), emptyList(), null, System.currentTimeMillis())
        }

        val avgHeight = allLines.mapNotNull { it.boundingBox?.height() }.average().toFloat().coerceAtLeast(10f)
        val positioned = allLines.mapIndexedNotNull { idx, line ->
            val box = line.boundingBox ?: return@mapIndexedNotNull null
            PositionedOcrLine(line.text, box.left, box.top, box.right, box.bottom, idx)
        }
        val alignedRows = buildStrictYAlignedRows(positioned)

        // Header-Analyse: Die ersten 6 erkannten Textzeilen des ML Kit Scanners nach Marktnamen & Datum durchsuchen
        val headerRows = alignedRows.take(6).map { it.first }
        val (headerSupermarket, headerDate) = analyzeHeader(headerRows)

        data class RowInfo(
            val text: String,
            val rect: Rect?,
            val lines: List<Text.Line>
        )

        val rowInfos = alignedRows.map { (text, group) ->
            val rowLines = group.mapNotNull { allLines.getOrNull(it.sourceIndex) }
            val l = group.minOf { it.left }
            val t = group.minOf { it.top }
            val r = group.maxOf { it.right }
            val b = group.maxOf { it.bottom }
            val rect = if (l < r && t < b) Rect(l, t, r, b) else null
            RowInfo(text, rect, rowLines)
        }

        val allRowTexts = rowInfos.map { it.text }
        val reconstructedText = allRowTexts.joinToString("\n")
        val fullSupermarket = headerSupermarket ?: detectSupermarket(reconstructedText)
        val (extractedDate, extractedDateDetected) = extractDateWithFlag(reconstructedText)
        val fullDate = headerDate ?: extractedDate
        val fullDateDetected = headerDate != null || extractedDateDetected
        val detectedVisionTotal = extractBonTotal(allRowTexts)

        val items = mutableListOf<Product>()
        val consumedLines = mutableSetOf<Text.Line>()
        var visionDepositSum = 0.0
        var visionDiscountSum = 0.0

        var pendingName: String? = null
        var pendingRect: Rect? = null
        var pendingLines = mutableListOf<Text.Line>()
        var pendingQty = 1
        var pendingUnitPrice: Double? = null
        var pendingUnit: String = "Stk."
        var pendingDeposit = false
        var pendingBarcode: String? = null

        fun unionRect(r1: Rect?, r2: Rect?): Rect? {
            if (r1 == null) return r2
            if (r2 == null) return r1
            return Rect(minOf(r1.left, r2.left), minOf(r1.top, r2.top), maxOf(r1.right, r2.right), maxOf(r1.bottom, r2.bottom))
        }

        fun rectToString(r: Rect?): String? {
            return if (r != null) "${r.left},${r.top},${r.right},${r.bottom}" else null
        }

        for (row in rowInfos) {
            val line = row.text.trim()
            if (line.isBlank()) continue
            val upper = line.uppercase(Locale.ROOT)

            if (isAddressOrHeaderLine(line, upper)) {
                pendingName = null
                pendingRect = null
                pendingLines.clear()
                pendingQty = 1
                pendingUnitPrice = null
                consumedLines.addAll(row.lines)
                continue
            }

            // Stufe 2: Harter Footer-Cut ab SUMME, GESAMT oder KARTENZAHLUNG
            if (isHardFooterCutLine(upper) || (items.isNotEmpty() && isStopLine(upper))) break

            if (isDepositLine(upper)) {
                val pfandPrice = PRICE_REGEX.findAll(line).lastOrNull()
                    ?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.let { abs(it) }
                if (pfandPrice != null && pfandPrice > 0.0) {
                    // FIX: Verhindere, dass line.contains("-") Pfandzeilen fälschlich ins Negative dreht (nur echtes Vorzeichen/Minus am Betrag oder explizite Rückgabe/Leergut).
                    val hasNegativeSign = line.contains(Regex("""-\s*\d+""")) || line.startsWith("-")
                    visionDepositSum += if (upper.contains("RÜCK") || upper.contains("RUECK") || upper.contains("LEERGUT") || hasNegativeSign) {
                        -pfandPrice
                    } else {
                        pfandPrice
                    }
                    pendingDeposit = false
                } else {
                    pendingDeposit = true
                }
                pendingName = null
                pendingRect = null
                pendingLines.clear()
                continue
            }

            if (isTaxLine(upper) || isPaymentLine(upper) || isDateOrTimeLine(line, upper)) {
                pendingName = null
                pendingRect = null
                pendingLines.clear()
                continue
            }

            // Rabatte / Preiskorrekturen
            // FIX: "AKTION" entfernt, stattdessen "AKTIONSPREIS" / "AKTIONSRABATT", damit reguläre Aktionsartikel nicht fälschlich als Rabatt gebucht werden.
            if (line.startsWith("-") || upper.contains("RABATT") || upper.contains("PREISVORTEIL") ||
                upper.contains("AKTIONSPREIS") || upper.contains("AKTIONSRABATT") ||
                upper.contains("SOFORT-RABATT") ||
                upper.contains("PREISAENDERUNG") || upper.contains("PREISÄNDERUNG") ||
                upper.contains("MENGENRABATT")) {
                val discountMatch = PRICE_REGEX.find(line)
                if (discountMatch != null) {
                    val discountVal = abs(discountMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0)
                    if (items.isNotEmpty()) {
                        val last = items.last()
                        items[items.lastIndex] = last.copy(
                            price = Math.max(0.01, Math.round((last.price - discountVal) * 100.0) / 100.0)
                        )
                    } else {
                        visionDiscountSum += discountVal
                    }
                    consumedLines.addAll(row.lines)
                }
                pendingName = null
                pendingRect = null
                pendingLines.clear()
                pendingQty = 1
                pendingUnitPrice = null
                continue
            }

            // Barcode (#...)
            val eanMatch = Regex("""^#\s*(\d{8,14})""").find(line)
            if (eanMatch != null) {
                pendingBarcode = eanMatch.groupValues[1]
                consumedLines.addAll(row.lines)
                continue
            }

            // Multiplikator / Mengenerkennung (Multi-Line Logik)
            val multData = extrahiereMengenangaben(line)
            val multMatch = MULTIPLIER_REGEX.find(line)
            val weighMatch = WEIGHING_REGEX.find(line)

            if (weighMatch != null) {
                val weightVal = weighMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
                val unitPrice = weighMatch.groupValues[3].replace(',', '.').toDoubleOrNull() ?: 0.0
                val g4 = weighMatch.groupValues.getOrNull(4)
                val lineTotal = if (!g4.isNullOrBlank()) abs(g4.replace(',', '.').toDoubleOrNull() ?: (weightVal * unitPrice)) else Math.round(weightVal * unitPrice * 100.0) / 100.0

                if (pendingName != null) {
                    val combinedRect = unionRect(pendingRect, row.rect)
                    addProductSafely(pendingName, lineTotal, 1, items, corrections, fullSupermarket, pendingBarcode, rectToString(combinedRect))
                    consumedLines.addAll(pendingLines)
                    consumedLines.addAll(row.lines)
                    pendingName = null
                    pendingRect = null
                    pendingLines.clear()
                    pendingBarcode = null
                } else if (items.isNotEmpty()) {
                    val last = items.last()
                    val combinedRect = unionRect(last.boundingBox?.let { parseBoxRect(it) }, row.rect)
                    items[items.lastIndex] = last.copy(price = lineTotal, unit = "kg", boundingBox = rectToString(combinedRect))
                    consumedLines.addAll(row.lines)
                }
                continue
            }

            if (multMatch != null || multData != null) {
                // FIX: Mengenangabe vor Int-Truncating schützen (z.B. 0.5 kg -> mind. 1 Packung)
                val rawDoubleQty = multData?.quantity ?: multMatch?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: 1.0
                val parsedQty = if (rawDoubleQty > 0 && rawDoubleQty < 1.0) 1 else rawDoubleQty.toInt().coerceAtLeast(1)
                val unitPrice = multData?.unitPrice ?: multMatch?.groupValues?.get(2)?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
                val einheit = multData?.unit ?: "Stk."

                val lineNoMult = if (multMatch != null) line.substring(multMatch.range.last + 1).trim() else multData?.remainder ?: ""
                
                val allRowPrices = PRICE_REGEX.findAll(line).mapNotNull {
                    it.groupValues[1].replace(',', '.').toDoubleOrNull()?.let { p -> abs(p) }
                }.toList()

                val hasLetters = lineNoMult.count { it.isLetter() } >= 2
                if (hasLetters) {
                    val priceMatchEnd = Regex("""\s+(-?\d+[,.]\d{2})\s*(?:€\s*)?(?:[AB12*#€]\s*|\d\s*)*$""").find(lineNoMult)
                    val rawName = if (priceMatchEnd != null) lineNoMult.substring(0, priceMatchEnd.range.first).trim() else lineNoMult
                    val validatedTotal = validateMultiplierLineTotal(parsedQty, unitPrice, allRowPrices)
                    val lineTotal = priceMatchEnd?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.let { abs(it) } ?: validatedTotal

                    val combinedRect = unionRect(pendingRect, row.rect)
                    addProductSafely(rawName, lineTotal, parsedQty, items, corrections, fullSupermarket, pendingBarcode, rectToString(combinedRect))
                    consumedLines.addAll(pendingLines)
                    consumedLines.addAll(row.lines)
                    pendingQty = 1
                    pendingUnitPrice = null
                    pendingBarcode = null
                    pendingName = null
                    pendingRect = null
                    pendingLines.clear()
                    continue
                }

                val linePrice = validateMultiplierLineTotal(
                    parsedQty,
                    unitPrice,
                    PRICE_REGEX.findAll(lineNoMult).mapNotNull { it.groupValues[1].replace(',', '.').toDoubleOrNull()?.let { p -> abs(p) } }.toList()
                )

                // Fall 1: Zuordnung zur VORHERIGEN Zeile
                if (pendingName != null) {
                    val totalToUse = if (linePrice > 0.05) linePrice else Math.round(parsedQty * unitPrice * 100.0) / 100.0
                    val combinedRect = unionRect(pendingRect, row.rect)
                    addProductSafely(pendingName, totalToUse, parsedQty, items, corrections, fullSupermarket, pendingBarcode, rectToString(combinedRect))
                    consumedLines.addAll(pendingLines)
                    consumedLines.addAll(row.lines)
                    pendingName = null
                    pendingRect = null
                    pendingLines.clear()
                    pendingQty = 1
                    pendingUnitPrice = null
                    pendingBarcode = null
                } else if (items.isNotEmpty() && items.last().quantity == 1) {
                    // Vorherige bereits hinzugefügte Artikelzeile aktualisieren
                    val last = items.last()
                    val expectedTotal = Math.round(parsedQty * unitPrice * 100.0) / 100.0
                    val combinedRect = unionRect(last.boundingBox?.let { parseBoxRect(it) }, row.rect)
                    items[items.lastIndex] = last.copy(
                        quantity = parsedQty,
                        unit = einheit,
                        price = if (linePrice > 0.05) linePrice else (if (last.price < expectedTotal - 0.05) expectedTotal else last.price),
                        boundingBox = rectToString(combinedRect)
                    )
                    consumedLines.addAll(row.lines)
                    pendingQty = 1
                    pendingUnitPrice = null
                } else {
                    // Fall 2: Zuordnung zur NÄCHSTEN Zeile (pending Multiplier für nächste Zeile)
                    pendingQty = parsedQty
                    pendingUnitPrice = unitPrice
                    pendingUnit = einheit
                    pendingRect = row.rect
                    pendingLines.clear()
                    pendingLines.addAll(row.lines)
                }
                continue
            }

            // Standardzeile mit Name und Preis
            val stdMatch = STANDARD_LINE_REGEX.matchEntire(line)
            if (stdMatch != null && !MULTIPLIER_REGEX.containsMatchIn(line)) {
                val rawName = stdMatch.groupValues[1].trim()
                val price = abs(stdMatch.groupValues[2].replace(',', '.').toDoubleOrNull() ?: 0.0)

                if (rawName.count { it.isLetter() } >= 2) {
                    val totalToUse = if (pendingQty > 1 && pendingUnitPrice != null && abs(price - pendingUnitPrice) < 0.05) {
                        pendingQty * pendingUnitPrice
                    } else price
                    val combinedRect = unionRect(pendingRect, row.rect)
                    val beforeCount = items.size
                    addProductSafely(rawName, totalToUse, pendingQty, items, corrections, fullSupermarket, pendingBarcode, rectToString(combinedRect))
                    if (items.size > beforeCount) {
                        consumedLines.addAll(pendingLines)
                        consumedLines.addAll(row.lines)
                    }
                    pendingBarcode = null
                    pendingName = null
                    pendingRect = null
                    pendingLines.clear()
                    pendingQty = 1
                    pendingUnitPrice = null
                    continue
                }
            }

            // Preiszeile freistehend
            val priceMatch = PRICE_REGEX.find(line)
            if (priceMatch != null) {
                val priceVal = abs(priceMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0)
                if (pendingDeposit) {
                    visionDepositSum += priceVal
                    pendingDeposit = false
                    pendingName = null
                    pendingRect = null
                    pendingLines.clear()
                    continue
                }

                val lineWithoutPrice = line.replace(PRICE_REGEX, "")
                    .replace(Regex("""^[*#\s.-]+"""), "")
                    .replace(Regex("""[AB12*#€0-9\s]+$"""), "")
                    .trim()

                val withinSameVisualBand = pendingRect == null || row.rect == null ||
                    abs(pendingRect.centerY() - row.rect.centerY()) <= (avgHeight * 1.35f)
                if (pendingName != null && lineWithoutPrice.isEmpty() && priceVal > 0.05 && withinSameVisualBand) {
                    val totalToUse = if (pendingQty > 1 && pendingUnitPrice != null && abs(priceVal - pendingUnitPrice) < 0.05) {
                        pendingQty * pendingUnitPrice
                    } else priceVal
                    val combinedRect = unionRect(pendingRect, row.rect)
                    val beforeCount = items.size
                    addProductSafely(pendingName, totalToUse, pendingQty, items, corrections, fullSupermarket, pendingBarcode, rectToString(combinedRect))
                    if (items.size > beforeCount) {
                        consumedLines.addAll(pendingLines)
                        consumedLines.addAll(row.lines)
                    }
                    pendingBarcode = null
                    pendingName = null
                    pendingRect = null
                    pendingLines.clear()
                    pendingQty = 1
                    pendingUnitPrice = null
                } else if (lineWithoutPrice.length >= 3 && !isHeaderOrNoiseLine(lineWithoutPrice, lineWithoutPrice.uppercase(Locale.ROOT))) {
                    val totalToUse = if (pendingQty > 1 && pendingUnitPrice != null && abs(priceVal - pendingUnitPrice) < 0.05) {
                        pendingQty * pendingUnitPrice
                    } else priceVal
                    val combinedRect = unionRect(pendingRect, row.rect)
                    val beforeCount = items.size
                    addProductSafely(lineWithoutPrice, totalToUse, pendingQty, items, corrections, fullSupermarket, pendingBarcode, rectToString(combinedRect))
                    if (items.size > beforeCount) {
                        consumedLines.addAll(pendingLines)
                        consumedLines.addAll(row.lines)
                    }
                    pendingBarcode = null
                    pendingName = null
                    pendingRect = null
                    pendingLines.clear()
                    pendingQty = 1
                    pendingUnitPrice = null
                }
                continue
            }

            // Textzeile (Artikelname vor der nächsten Preiszeile)
            if (line.length >= 2 && !isHeaderOrNoiseLine(line, upper) && !isStopLine(upper)) {
                pendingName = line
                pendingRect = unionRect(pendingRect, row.rect)
                pendingLines.addAll(row.lines)
            }
        }

        // Nicht zugeordnete Bounding Boxes ermitteln (unerkannte Textzeilen)
        val unrecognizedBoxes = allLines.filter { it !in consumedLines }.mapNotNull { it.boundingBox }

        if (items.isEmpty()) {
            rowInfos.forEach { rowInfo ->
                val lineText = rowInfo.text.trim()
                val upper = lineText.uppercase(Locale.ROOT)
                if (!isHeaderOrNoiseLine(lineText, upper) && !isPaymentLine(upper) && !isTaxLine(upper) && !isStopLine(upper)) {
                    val letterCount = lineText.count { it.isLetter() }
                    if (letterCount >= 3) {
                        val priceMatch = Regex("""(-?\d+[,.]\d{2})\s*[A-Z0-9*]?""").find(lineText)
                        val price = priceMatch?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
                        val cleanName = lineText.replace(Regex("""-?\d+[,.]\d{2}\s*[A-Z0-9*]?"""), "").trim()
                        val validName = if (cleanName.length >= 3 && cleanName.count { it.isLetter() } >= 3) cleanName else lineText
                        if (validName.count { it.isLetter() } >= 3) {
                            addProductSafely(validName, if (price > 0.0) price else 1.0, 1, items, corrections, fullSupermarket, null, rectToString(rowInfo.rect))
                        }
                    }
                }
            }
        }

        val inferredWidth = if (imageWidth > 0) imageWidth else (allLines.mapNotNull { it.boundingBox?.right }.maxOrNull() ?: 1000).coerceAtLeast(1)
        val inferredHeight = if (imageHeight > 0) imageHeight else (allLines.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: 2000).coerceAtLeast(1)

        val ocrLinePositions = rowInfos.mapNotNull { rowInfo ->
            val r = rowInfo.rect ?: return@mapNotNull null
            val (normBox, normY) = formatNormalizedBox(r, inferredWidth, inferredHeight)
            if (normBox != null && normY != null) {
                OcrLinePosition(
                    text = rowInfo.text,
                    rect = r,
                    normalizedBox = normBox,
                    normalizedY = normY,
                    pageIndex = pageIndex
                )
            } else null
        }

        val finalItems = attachCoordinatesToProducts(
            products = items.map { it.copy(supermarket = fullSupermarket, purchaseDate = fullDate, pageIndex = pageIndex) },
            linePositions = ocrLinePositions,
            imageWidth = inferredWidth,
            imageHeight = inferredHeight,
            pageIndex = pageIndex
        )
        return ParseVisionResult(
            products = finalItems,
            unrecognizedBoxes = unrecognizedBoxes,
            supermarket = fullSupermarket,
            purchaseDate = fullDate,
            detectedTotal = detectedVisionTotal,
            depositSum = Math.round(visionDepositSum * 100.0) / 100.0,
            discountSum = Math.round(visionDiscountSum * 100.0) / 100.0,
            linePositions = ocrLinePositions,
            dateDetected = fullDateDetected
        )
    }

    private fun parseBoxRect(boxStr: String): Rect? {
        val parts = boxStr.split(",").mapNotNull { it.toIntOrNull() }
        return if (parts.size == 4) Rect(parts[0], parts[1], parts[2], parts[3]) else null
    }

    fun normalizeText(text: String): String {
        return normalizeWeightOcr(
            ReceiptImportSanitizer.fixUmlautsAndEncoding(text)
                .replace('\u202F', ' ')
                .replace('\u00A0', ' ')
                .replace('\u2007', ' ')
                .replace('\uFEFF', ' ')
        )
    }

    fun parseReceiptText(text: String, corrections: Map<String, String> = emptyMap(), filename: String? = null): List<Product> {
        return parseReceiptDetailed(text, corrections, filename).products
    }

    fun parseReceiptDetailed(text: String, corrections: Map<String, String> = emptyMap(), filename: String? = null): ParseResult {
        val normalizedText = normalizeText(text)
        // Keine Teiltreffer aus überlangen OCR-Zahlen als gültigen Preis lesen.
        val invalidAmount = Regex("""(?<!\d)\d{6,}[.,]\d{2}\s*€?\s*$""")
        val allRawLines = normalizedText.lines().filterNot { line ->
            invalidAmount.containsMatchIn(line) || (line.length > 1024 && line.all { it == line.first() })
        }
        val upperText = normalizedText.uppercase(Locale.ROOT)

        val supermarket = detectSupermarket(allRawLines.take(8).joinToString("\n").uppercase(Locale.ROOT), filename)
            ?: detectSupermarket(upperText, filename)
        val (purchaseDate, dateDetected) = extractDateWithFlag(normalizedText, filename)
        val extractedTotal = extractBonTotal(allRawLines)

        // Stufe 2: Header-Rauschen vor dem ersten Artikel abschneiden und alles ab SUMME/ZAHLBETRAG/KARTENZAHLUNG/GESPART hart kappen
        val rawLines = stripLeadingHeaderLines(truncateAtFooterCut(allRawLines))

        val isKaufland = supermarket == "Kaufland" || upperText.contains("K CARD") || upperText.contains("PREIS EUR")

        val (items, sumDeposit, sumDiscounts) = if (isKaufland) {
            parseKauflandInterleavedDetailed(rawLines, corrections)
        } else {
            parseStandardReceiptDetailed(rawLines, corrections, supermarket)
        }

        val rawFinalItems = items.map { it.copy(supermarket = supermarket, purchaseDate = purchaseDate) }
        val finalItems = reconcileDuplicatesAgainstTotal(rawFinalItems, extractedTotal, sumDeposit, sumDiscounts)
        val sumItems = finalItems.sumOf { it.price }
        val calculatedTotal = Math.round((sumItems + sumDeposit - sumDiscounts) * 100.0) / 100.0
        val totalToCompare = if (extractedTotal > 0.0) extractedTotal else calculatedTotal
        val diff = Math.round((calculatedTotal - totalToCompare) * 100.0) / 100.0
        val isPlausible = abs(diff) <= 0.05

        return ParseResult(
            products = finalItems,
            supermarket = supermarket,
            purchaseDate = purchaseDate,
            totalAmount = totalToCompare,
            sumItems = Math.round(sumItems * 100.0) / 100.0,
            sumDeposit = Math.round(sumDeposit * 100.0) / 100.0,
            sumDiscounts = Math.round(sumDiscounts * 100.0) / 100.0,
            calculatedTotal = calculatedTotal,
            isPlausible = isPlausible,
            difference = diff,
            dateDetected = dateDetected,
            extractedReceiptTotal = extractedTotal
        )
    }

    fun extractReceiptTotal(rawLines: List<String>): Double = extractBonTotal(rawLines)

    // FIX: Uhrzeiten (z. B. 10:15 / 10:15 Uhr), Daten, Zwischensummen und Rabattzeilen strikt von der Bon-Summe ausschließen.
    fun extractBonTotal(rawLines: List<String>): Double {
        val primaryTotalKeywords = listOf("ZAHLBETRAG", "ZU ZAHLEN", "ENDSUMME", "GESAMTBETRAG", "SUMME EUR", "SUMME", "GESAMT", "TOTAL")
        val excludedTotalKeywords = listOf(
            "ZWISCHENSUMME", "CWISCHENSUMME", "GESPART", "ERSPARNIS", "SPAREN",
            "RABATT", "K-CARD", "K CARD", "KCARD", "XTRA", "VORTEIL", "COUPON", "GUTSCHEIN",
            "MWST", "STEUER", "NETTO", "BRUTTO", "PFAND", "LEERGUT", "RÜCKGELD", "RUECKGELD",
            "GEGEBEN", "PUNKTE", "UHRZEIT", "UHR", "DATUM", "ZEIT", "TSE", "KARTENBETRAG"
        )
        fun isExcludedLine(u: String): Boolean =
            excludedTotalKeywords.any { u.contains(it) } ||
                Regex("""ZW[I1L]?\s*SCHEN\s*SUMME|ZW[I1L]SCHEN\s*SU""").containsMatchIn(u)

        val timeOrDateNoise = Regex(
            """\b\d{1,2}\s*[:.]\s*\d{2}\s*UHR\b|\b\d{1,2}:\d{2}(?::\d{2})?\b|\b\d{1,2}[./]\d{1,2}[./]\d{2,4}\b""",
            RegexOption.IGNORE_CASE
        )

        fun extractPositiveCurrency(line: String): Double? {
            val cleaned = timeOrDateNoise.replace(line, " ")
            val match = PRICE_REGEX.findAll(cleaned).lastOrNull() ?: return null
            val rawVal = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            if (rawVal <= 0.0) return null
            val beforeMatch = cleaned.substring(0, match.range.first).trimEnd()
            if (beforeMatch.endsWith("-") || beforeMatch.endsWith(":")) return null
            val afterMatch = cleaned.substring(match.range.last + 1).trimStart()
            if (afterMatch.startsWith(":")) return null
            return rawVal
        }

        // Pass 1: Explizite Endsummen-Zeilen (SUMME / ZAHLBETRAG / ZU ZAHLEN / GESAMT / TOTAL) von unten nach oben bevorzugen
        for (idx in rawLines.indices.reversed()) {
            val line = rawLines[idx].trim()
            val upper = line.uppercase(Locale.GERMAN)
            if (isExcludedLine(upper)) continue
            if (primaryTotalKeywords.any { kw -> upper.contains(kw) }) {
                val directPrice = extractPositiveCurrency(line)
                if (directPrice != null) return directPrice
                val nextLine = rawLines.getOrNull(idx + 1)?.trim()
                if (!nextLine.isNullOrBlank() && !isExcludedLine(nextLine.uppercase(Locale.GERMAN))) {
                    val nextPrice = extractPositiveCurrency(nextLine)
                    if (nextPrice != null) return nextPrice
                }
            }
        }
        // Pass 2: Fallback auf Zahlungszeile (KARTENZAHLUNG / GIROCARD / EC-CASH / BAR)
        for (line in rawLines.reversed()) {
            val upper = line.uppercase(Locale.GERMAN)
            if (isExcludedLine(upper)) continue
            if (upper.contains("KARTENZAHLUNG") || upper.contains("GIROCARD") || upper.contains("EC-CASH") ||
                Regex("""\bBAR\b""").containsMatchIn(upper)) {
                val price = extractPositiveCurrency(line)
                if (price != null) return price
            }
        }
        return 0.0
    }

    fun detectSupermarket(text: String, filename: String? = null): String? {
        val upper = text.uppercase(Locale.ROOT)
        val fnUpper = filename?.uppercase(Locale.ROOT) ?: ""

        if (upper.contains("GLOBUS")) return "Globus"
        if (upper.contains("KAUFLAND") || upper.contains("K CARD") || upper.contains("KAUFLAND CARD")) return "Kaufland"
        if (upper.contains("REWE") || upper.contains("NAHKAUF")) return "Rewe"
        if (upper.contains("LIDL")) return "Lidl"
        if (upper.contains("ALDI")) return "Aldi"
        if (upper.contains("PENNY")) return "Penny"
        if (upper.contains("METRO")) return "Metro"
        if (upper.contains("EDEKA")) return "Edeka"
        // FIX: NETTO-Check hinter Lidl, Aldi, Edeka etc. verschoben, damit "DEIN EINKAUF VOM" nicht fälschlich als Netto klassifiziert wird.
        if (upper.contains("NETTO-ONLINE") || upper.contains("NETTO APP") || upper.contains("NETTO PLUS") ||
            upper.contains("DEIN EINKAUF VOM") ||
            fnUpper.contains("NETTO") ||
            Regex("""\bNETTO\b(?!\s*(?:EUR|%|STEUER|BRUTTO))""").containsMatchIn(upper) ||
            Regex("""FILIALE\s+\d+\s*/\s*POS\s+\d+\s*/\s*BON-NR""").containsMatchIn(upper)
        ) {
            return "Netto"
        }
        if (upper.contains("DM-DROGERIE") || upper.contains(" DM ")) return "dm"
        if (upper.contains("ROSSMANN")) return "Rossmann"
        if (upper.contains("NORMA")) return "Norma"
        if (upper.contains("TEGUT")) return "Tegut"
        return supermarketProfiles.find { p -> p.trigger.any { upper.contains(it.uppercase(Locale.ROOT)) } }?.name
    }

    fun extractDate(text: String, filename: String? = null): Long {
        return extractDateWithFlag(text, filename).first
    }

    // FIX: Kaufland-/EC-Beleg-Datumsformate (inkl. 2-stelligem Jahr .26, Leerzeichen & Komma statt Punkt) über den gesamten Bon inkl. Zahlungsbeleg erkennen.
    fun extractDateWithFlag(text: String, filename: String? = null): Pair<Long, Boolean> {
        return extractDateWithPriority(text, filename).let { Pair(it.first, it.second > 0) }
    }

    // priority: 3 = Keyword + vollst. Datum, 2 = vollst. Datum (mit 2/4-stelligem Jahr), 1 = Kurzdatum / Dateiname, 0 = Fallback (heute)
    private fun extractDateWithPriority(text: String, filename: String? = null): Triple<Long, Int, Boolean> {
        val allLines = text.lines()
        val tailText = allLines.takeLast(25).joinToString("\n")
        val searchScopes = listOf(tailText, text)

        // 1. Explicit keyword: Datum / Einkauf vom / Stand / Belegdatum / Kaufdatum / EC-Beleg / Kartenbeleg / Zahlung / Transaktion / Termin
        val explicitPattern = Regex(
            """(?:Datum|Einkauf\s+vom|Stand:?|Belegdatum|Kaufdatum|Beleg|Zahlung|Transaktion|Kartenbeleg|EC[-\s]?Beleg|Termin)\s*:?\s*(\d{1,2})\s*[.,/\-]\s*(\d{1,2})\s*[.,/\-]\s*(\d{2,4})(?!\d)""",
            RegexOption.IGNORE_CASE
        )
        for (scope in searchScopes) {
            for (mExplicit in explicitPattern.findAll(scope)) {
                val d = mExplicit.groupValues[1].toIntOrNull() ?: continue
                val m = (mExplicit.groupValues[2].toIntOrNull() ?: continue) - 1
                var y = mExplicit.groupValues[3].toIntOrNull() ?: continue
                if (y < 100) y += 2000
                if (d in 1..31 && m in 0..11 && y in 2020..2035) {
                    return Triple(createCalendarMillis(y, m, d), 3, true)
                }
            }
        }

        // 2. General DD.MM.YYYY or DD.MM.YY (inkl. Komma statt Punkt & OCR-Leerzeichen wie "23.12.26 10:15", "23,12,26", "23 . 12 . 2026")
        val genPattern = Regex("""(?<!\d)(\d{1,2})\s*[.,/]\s*(\d{1,2})\s*[.,/]\s*(\d{2,4})(?!\d)""")
        for (scope in searchScopes) {
            for (m in genPattern.findAll(scope)) {
                val raw = m.value
                val d = m.groupValues[1].toIntOrNull() ?: continue
                val mo = (m.groupValues[2].toIntOrNull() ?: continue) - 1
                var y = m.groupValues[3].toIntOrNull() ?: continue
                // Reinen Preis/Dezimalzahl wie "12,34.56" ausschließen: Tag 1..31, Monat 1..12, Jahr 20..35 oder 2020..2035
                if (y in 0..99) {
                    if (y !in 20..35) continue
                    y += 2000
                }
                if (raw.contains(",") && !Regex("""\s""").containsMatchIn(raw) && !scope.contains("Datum", ignoreCase = true) && y == 2020) {
                    // Sehr unwahrscheinlich, falls nur ein Preis-Tippfehler
                }
                if (d in 1..31 && mo in 0..11 && y in 2020..2035) {
                    return Triple(createCalendarMillis(y, mo, d), 2, true)
                }
            }
        }

        // 3. ISO timestamp (e.g. TSE-Start / TSE-Stop: 2026-09-18)
        val isoPattern = Regex("""(?<!\d)(20\d{2})\s*[-/.,]\s*(\d{2})\s*[-/.,]\s*(\d{2})(?!\d)""")
        for (scope in searchScopes) {
            val mIso = isoPattern.find(scope)
            if (mIso != null) {
                val y = mIso.groupValues[1].toIntOrNull() ?: continue
                val m = (mIso.groupValues[2].toIntOrNull() ?: continue) - 1
                val d = mIso.groupValues[3].toIntOrNull() ?: continue
                if (d in 1..31 && m in 0..11 && y in 2020..2035) {
                    return Triple(createCalendarMillis(y, m, d), 2, true)
                }
            }
        }

        // 4. Short date without year (e.g. "23.12." oder "23. 12.") -> aktuelles Jahr, sofern nicht in der Zukunft
        val shortDatePattern = Regex("""(?:^|[\s,(])(\d{1,2})\s*\.\s*(\d{1,2})\.(?!\d)""")
        val nowCal = Calendar.getInstance()
        val currentYear = nowCal.get(Calendar.YEAR)
        val endOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        for (scope in searchScopes) {
            for (m in shortDatePattern.findAll(scope)) {
                val d = m.groupValues[1].toIntOrNull() ?: continue
                val mo = (m.groupValues[2].toIntOrNull() ?: continue) - 1
                if (d in 1..31 && mo in 0..11) {
                    var candidateMillis = createCalendarMillis(currentYear, mo, d)
                    if (candidateMillis > endOfToday) {
                        candidateMillis = createCalendarMillis(currentYear - 1, mo, d)
                    }
                    return Triple(candidateMillis, 1, true)
                }
            }
        }

        // 5. Fallback from filename (e.g. Netto_Kassenbon_20260502-130704.pdf or 20260726_...)
        if (filename != null) {
            val fnPattern = Regex("""(20\d{2})[-_]?(\d{2})[-_]?(\d{2})""")
            val mFn = fnPattern.find(filename)
            if (mFn != null) {
                val y = mFn.groupValues[1].toIntOrNull()
                val m = mFn.groupValues[2].toIntOrNull()?.minus(1)
                val d = mFn.groupValues[3].toIntOrNull()
                if (y != null && m != null && d != null && d in 1..31 && m in 0..11 && y in 2020..2035) {
                    return Triple(createCalendarMillis(y, m, d), 1, true)
                }
            }
        }

        return Triple(System.currentTimeMillis(), 0, false)
    }

    // FIX: Mehrseiten-Kaufdatum über ALLE Seiten-Texte (vollständige Datumsangaben ab letzter Seite/Zahlungsbeleg bevorzugt).
    fun extractDateAcrossPages(pageLines: List<List<String>>, filename: String? = null): Pair<Long, Boolean> {
        var bestMillis = System.currentTimeMillis()
        var bestPriority = 0
        for (lines in pageLines.reversed()) {
            val pageText = lines.joinToString("\n")
            val (millis, priority, _) = extractDateWithPriority(pageText, null)
            if (priority >= 3) return Pair(millis, true)
            if (priority > bestPriority) {
                bestPriority = priority
                bestMillis = millis
            }
        }
        if (bestPriority >= 2) return Pair(bestMillis, true)
        val combined = pageLines.flatten().joinToString("\n")
        val (combMillis, combPrio, _) = extractDateWithPriority(combined, filename)
        return if (combPrio > bestPriority) Pair(combMillis, combPrio > 0) else Pair(bestMillis, bestPriority > 0)
    }

    private fun createCalendarMillis(year: Int, month0: Int, day: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month0)
        cal.set(Calendar.DAY_OF_MONTH, day)
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    // FIX: State-Machine repariert, um Duplikate zu verhindern, und Title-Case-Sanitization für besseres OCR-Matching eingebaut.
    private fun parseKauflandInterleavedDetailed(
        rawLines: List<String>,
        corrections: Map<String, String>
    ): Triple<List<Product>, Double, Double> {
        val items = mutableListOf<Product>()
        var depositSum = 0.0
        var discountSum = 0.0
        val nameBuffer = StringBuilder()
        var tempQty = 1
        var pendingDeposit = false
        var pendingDepositIsReturn = false
        var pendingDiscount = false
        var afterSubtotal = false
        var pendingQty = 1
        var pendingUnitPrice: Double? = null
        val supermarket = "Kaufland"

        fun isContinuationLineOnly(raw: String): Boolean {
            val t = normalizeWeightOcr(raw).trim()
            return Regex("""(?i)^\d+(?:[.,]\d+)?\s*(?:kg|g|ml|l|stk|st|stück)(?:\s*[*xX]\s*\d+[,.]\d{2}.*)?$""").matches(t) ||
                Regex("""(?i)^\d{1,2}\s*[*xX]\s*\d+[,.]\d{2}.*$""").matches(t)
        }

        for (rawLine in rawLines) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            val upper = line.uppercase(Locale.ROOT)

            if (upper.startsWith("ZWISCHENSUMME") || upper.startsWith("CWISCHENSUMME") ||
                upper.contains("ZWISCHENSUMME") || upper.contains("CWISCHENSUMME") ||
                Regex("""ZW[I1L]?\s*SCHEN\s*SUMME|ZW[I1L]SCHEN\s*SU""").containsMatchIn(upper)) {
                afterSubtotal = true
                nameBuffer.clear()
                pendingDeposit = false
                pendingDiscount = false
                tempQty = 1
                continue
            }

            // Harter Schnitt (Cut-off): Sobald Wörter wie "Summe", "Zahlbetrag", "Cwischensumme", "Zwischensumme", "Los(e)" oder "Gespart" auftauchen, breche das Parsen SOFORT ab
            val isKauflandCutOff = upper.contains("SUMME") || upper.contains("ZAHLBETRAG") || upper.contains("GESPART") ||
                upper.contains("CWISCHENSUMME") || upper.contains("ZWISCHENSUMME") ||
                ((upper.startsWith("LOS ") || upper.startsWith("LOSE ") || upper == "LOS" || upper == "LOSE" || upper.contains("GLÜCKSLOS") || Regex("""\b\d+\s*LOS(?:E)?\b""").containsMatchIn(upper)) && !upper.contains("BANANE") && !upper.contains("PAPRIKA") && !upper.contains("OBST") && !upper.contains("GEMÜSE"))
            
            // FIX: Niemals Preise aus Stop-/Summen-/Zwischensummen-Zeilen (z. B. 79,18 €) an den letzten Artikel im nameBuffer hängen.
            if (isStopLine(upper) || isKauflandCutOff) {
                nameBuffer.clear()
                pendingDiscount = false
                tempQty = 1
                break
            }

            if (isDepositLine(upper)) {
                pendingDepositIsReturn = upper.contains("LEERGUT") || upper.contains("RÜCK") || upper.contains("RUECK")
                pendingDiscount = false
                val inlineMult = KAUFLAND_INLINE_MULT.find(line) ?: MULTIPLIER_REGEX.find(line)
                if (inlineMult != null) {
                    val isKauflandMult = inlineMult == KAUFLAND_INLINE_MULT.find(line)
                    val qtyVal = inlineMult.groupValues[if (isKauflandMult) 2 else 1].replace(',', '.').toDoubleOrNull()?.toInt() ?: 1
                    val unitPrice = inlineMult.groupValues[if (isKauflandMult) 3 else 2].replace(',', '.').toDoubleOrNull() ?: 0.0
                    pendingDeposit = true
                    pendingQty = qtyVal
                    pendingUnitPrice = unitPrice
                    nameBuffer.clear()
                    tempQty = 1
                    continue
                }
                val pfandMatch = PRICE_REGEX.findAll(line).lastOrNull()
                if (pfandMatch != null) {
                    val amount = pfandMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
                    depositSum += if (pendingDepositIsReturn || amount < 0) -abs(amount) else abs(amount)
                    pendingDeposit = false
                } else {
                    pendingDeposit = true
                }
                nameBuffer.clear()
                tempQty = 1
                continue
            }

            if (isTaxLine(upper) || isPaymentLine(upper) || isDateOrTimeLine(line, upper)) {
                nameBuffer.clear()
                pendingDiscount = false
                tempQty = 1
                continue
            }

            if (upper.contains("SIE SPAREN") || upper.contains("ODER EUR")) {
                nameBuffer.clear()
                pendingDiscount = false
                tempQty = 1
                continue
            }

            val isKCardXtra = upper.contains("K-CARD") || upper.contains("K CARD") || upper.contains("KCARD") ||
                Regex("""\bXTRA\b""").containsMatchIn(upper)
            val isExplicitDiscountKeyword = isKCardXtra || upper.contains("RABATT") || upper.contains("PREISVORTEIL") ||
                upper.contains("MENGENRABATT") || upper.contains("COUPON") || upper.contains("SOFORT-RABATT")

            if (isHeaderOrNoiseLine(line, upper) && !isExplicitDiscountKeyword && !line.startsWith("-")) {
                if (isNonFoodOrGarbage(upper)) {
                    nameBuffer.clear()
                    pendingDiscount = false
                    tempQty = 1
                }
                continue
            }

            if (pendingDeposit) {
                val pfandMatch = PRICE_REGEX.findAll(line).lastOrNull()
                if (pfandMatch != null) {
                    val amount = pfandMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
                    val pfandVal = abs(amount)
                    val totPfand = if (pendingQty > 1 && pendingUnitPrice != null && abs(pfandVal - pendingUnitPrice) < 0.05) {
                        pendingQty * pendingUnitPrice
                    } else pfandVal
                    depositSum += if (pendingDepositIsReturn || amount < 0) -abs(totPfand) else abs(totPfand)
                }
                pendingDeposit = false
                pendingQty = 1
                pendingUnitPrice = null
                nameBuffer.clear()
                tempQty = 1
                continue
            }

            // FIX: Folgezeile einer expliziten Rabattzeile (z. B. "K Card XTRA Rabatt" -> "-0,30" oder "0,30") strikt als Rabatt trennen, niemals als Artikelpreis.
            if (pendingDiscount) {
                val discOnlyMatch = PRICE_REGEX.findAll(line).lastOrNull()
                val textWithoutPrice = line.replace(PRICE_REGEX, "").replace(Regex("""[AB12*#€\s.,+-]"""), "")
                val hasNeg = line.contains(Regex("""-\s*\d+"""))
                if (discOnlyMatch != null && textWithoutPrice.isEmpty()) {
                    val rawAmount = discOnlyMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
                    val discVal = abs(rawAmount)
                    // Nur eindeutige Rabattbeträge (negativ oder <= 20 €) anrechnen, keine verschobenen Artikelsummen
                    if (discVal in 0.01..20.0 || (hasNeg && discVal <= 50.0)) {
                        if (!afterSubtotal && items.isNotEmpty() && discVal < items.last().price) {
                            val last = items.last()
                            items[items.lastIndex] = last.copy(
                                price = Math.max(0.01, Math.round((last.price - discVal) * 100.0) / 100.0)
                            )
                        } else {
                            discountSum += discVal
                        }
                    }
                    pendingDiscount = false
                    nameBuffer.clear()
                    tempQty = 1
                    continue
                }
                pendingDiscount = false
            }

            val isPureNegativePriceLine = line.startsWith("-") &&
                PRICE_REGEX.containsMatchIn(line) &&
                line.replace(PRICE_REGEX, "").replace(Regex("""[AB12*#€\s.,+-]"""), "").isEmpty()

            if (isExplicitDiscountKeyword || isPureNegativePriceLine) {
                val discountMatch = PRICE_REGEX.findAll(line).lastOrNull()
                if (discountMatch != null) {
                    val rawAmount = discountMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
                    val discountVal = abs(rawAmount)
                    val hasNegativeSign = rawAmount < 0.0 || line.contains(Regex("""-\s*\d+"""))
                    val isUnambiguousDiscountWord = upper.contains("RABATT") || upper.contains("PREISVORTEIL") ||
                        upper.contains("MENGENRABATT") || upper.contains("SOFORT-RABATT")
                    if (discountVal in 0.01..50.0 && (hasNegativeSign || isUnambiguousDiscountWord)) {
                        if (!afterSubtotal && items.isNotEmpty() && discountVal < items.last().price) {
                            val last = items.last()
                            items[items.lastIndex] = last.copy(
                                price = Math.max(0.01, Math.round((last.price - discountVal) * 100.0) / 100.0)
                            )
                        } else {
                            discountSum += discountVal
                        }
                    }
                    pendingDiscount = false
                } else if (isExplicitDiscountKeyword) {
                    pendingDiscount = true
                }
                nameBuffer.clear()
                tempQty = 1
                continue
            }

            if (afterSubtotal) continue

            val multRegex = Regex("""(?:\b|^)(\d{1,2})\s*[*xX]\s*(\d+[,.]\d{2})""")
            val multMatch = multRegex.find(line)
            val allPrices = PRICE_REGEX.findAll(line).toList()

            if (multMatch != null) {
                // Multiplikator gefunden (z.B. "2 * 1,11" oder "3x 0,99") – Gewichtsangaben wie "750g" ausschließen
                val parsedQty = multMatch.groupValues[1].toIntOrNull() ?: 1
                tempQty = if (parsedQty in 1..98) parsedQty else 1

                // Vorangestellten Text im nameBuffer sammeln (ohne vorherige fremde Artikelnamen anzukleben)
                val prefixText = line.substring(0, multMatch.range.first).trim()
                if (prefixText.isNotBlank() && !isHeaderOrNoiseLine(prefixText, prefixText.uppercase(Locale.ROOT))) {
                    if (prefixText.count { it.isLetter() } >= 3 && !isContinuationLineOnly(prefixText)) {
                        nameBuffer.clear()
                        nameBuffer.append(prefixText)
                    } else {
                        if (nameBuffer.isNotEmpty()) nameBuffer.append(" ")
                        nameBuffer.append(prefixText)
                    }
                }

                // Als Endpreis gilt IMMER und AUSSCHLIESSLICH der am weitesten rechts stehende Preis (Gesamtpreis)
                val priceAfterMult = allPrices.lastOrNull { it.range.first >= multMatch.range.last }
                val numericPricesAfter = allPrices.filter { it.range.first >= multMatch.range.last }
                    .mapNotNull { it.groupValues[1].replace(',', '.').toDoubleOrNull()?.let { p -> abs(p) } }
                val unitPriceVal = multMatch.groupValues[2].replace(',', '.').toDoubleOrNull() ?: 0.0
                if (priceAfterMult != null) {
                    val lineTotal = validateMultiplierLineTotal(tempQty, unitPriceVal, numericPricesAfter)
                    val midText = line.substring(multMatch.range.last, priceAfterMult.range.first).trim()
                    val cleanedMid = TAX_SUFFIX_REGEX.replace(midText, "").replace(Regex("""[*#xX\s]+$"""), "").trim()
                    if (cleanedMid.isNotBlank() && !isHeaderOrNoiseLine(cleanedMid, cleanedMid.uppercase(Locale.ROOT))) {
                        if (nameBuffer.isNotEmpty()) nameBuffer.append(" ")
                        nameBuffer.append(cleanedMid)
                    }

                    val finalName = nameBuffer.toString().trim()
                    if (finalName.isNotBlank() && lineTotal > 0.05) {
                        addProductSafely(finalName, lineTotal, tempQty, items, corrections, supermarket)
                    }
                    // Sobald ein Produkt erzeugt wurde: Leere den nameBuffer ZWINGEND sofort und setze tempQty = 1 zurück
                    nameBuffer.clear()
                    tempQty = 1
                }
                // Wenn kein Preis nach dem Multiplikator in dieser Zeile steht, bleibt nameBuffer und tempQty für die Folgezeile erhalten
                continue
            }

            val rightmostPrice = allPrices.lastOrNull()
            if (rightmostPrice != null) {
                val priceVal = abs(rightmostPrice.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0)
                var textBeforePrice = line.substring(0, rightmostPrice.range.first).trim()
                textBeforePrice = TAX_SUFFIX_REGEX.replace(textBeforePrice, "").replace(Regex("""[*#xX\s]+$"""), "").trim()

                // FIX: Zwei Produktzeilen niemals zusammenkleben – hat diese Zeile bereits einen eigenen Artikelnamen, wird der verwaiste nameBuffer verworfen.
                val finalName = if (textBeforePrice.isNotBlank() && !isHeaderOrNoiseLine(textBeforePrice, textBeforePrice.uppercase(Locale.ROOT))) {
                    if (isContinuationLineOnly(textBeforePrice) && nameBuffer.isNotEmpty()) {
                        "${nameBuffer.toString().trim()} $textBeforePrice".trim()
                    } else if (textBeforePrice.count { it.isLetter() } >= 3) {
                        textBeforePrice
                    } else if (nameBuffer.isNotEmpty()) {
                        "${nameBuffer.toString().trim()} $textBeforePrice".trim()
                    } else {
                        textBeforePrice
                    }
                } else {
                    nameBuffer.toString().trim()
                }

                if (finalName.isNotBlank() && priceVal > 0.05) {
                    addProductSafely(finalName, priceVal, tempQty, items, corrections, supermarket)
                }
                // Sobald ein Produkt erzeugt wurde: Leere den nameBuffer ZWINGEND sofort und setze tempQty = 1 zurück
                nameBuffer.clear()
                tempQty = 1
                continue
            }

            // FIX: Kein Preis in dieser Zeile – nur echte Mengenangaben/Gewichts-Folgezeilen an nameBuffer anhängen, neue Produktnamen ersetzen ihn.
            if (line.length >= 2 && !isHeaderOrNoiseLine(line, upper)) {
                if (isContinuationLineOnly(line) && nameBuffer.isNotEmpty()) {
                    nameBuffer.append(" ").append(line)
                } else {
                    nameBuffer.clear()
                    nameBuffer.append(line)
                }
            }
        }

        if (items.isEmpty()) {
            for (rawLine in rawLines) {
                val line = rawLine.trim()
                if (line.isBlank()) continue
                val upper = line.uppercase(Locale.ROOT)
                if (!isHeaderOrNoiseLine(line, upper) && !isPaymentLine(upper) && !isTaxLine(upper) && !isStopLine(upper)) {
                    val letterCount = line.count { it.isLetter() }
                    if (letterCount >= 3) {
                        val priceMatch = Regex("""(-?\d+[,.]\d{2})\s*[A-Z0-9*]?""").find(line)
                        val price = priceMatch?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
                        val cleanName = line.replace(Regex("""-?\d+[,.]\d{2}\s*[A-Z0-9*]?"""), "").trim()
                        val validName = if (cleanName.length >= 3 && cleanName.count { it.isLetter() } >= 3) cleanName else line
                        if (validName.count { it.isLetter() } >= 3) {
                            addProductSafely(validName, if (price > 0.0) price else 1.0, 1, items, corrections, supermarket)
                        }
                    }
                }
            }
        }

        return Triple(bundleIdenticalProducts(items), depositSum, discountSum)
    }

    private fun parseStandardReceiptDetailed(
        rawLines: List<String>,
        corrections: Map<String, String>,
        detectedSupermarket: String? = null
    ): Triple<List<Product>, Double, Double> {
        val items = mutableListOf<Product>()
        var depositSum = 0.0
        var discountSum = 0.0
        var pendingName: String? = null
        var pendingQty = 1
        var pendingUnitPrice: Double? = null
        var pendingDeposit = false
        var pendingBarcode: String? = null
        var pendingDiscount = false

        val textSnippet = rawLines.take(5).joinToString(" ")
        val supermarket = detectedSupermarket ?: supermarketProfiles.find { p -> 
            p.trigger.any { textSnippet.contains(it, ignoreCase = true) } 
        }?.name

        for (rawLine in rawLines) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            val upper = line.uppercase(Locale.ROOT)

            if (isAddressOrHeaderLine(line, upper)) {
                pendingName = null
                pendingQty = 1
                pendingUnitPrice = null
                continue
            }

            // Stufe 2: Harter Footer-Cut ab SUMME, GESAMT oder KARTENZAHLUNG
            if (isHardFooterCutLine(upper) || (items.isNotEmpty() && isStopLine(upper))) break

            // Pfand / Leergut / Träger
            if (isDepositLine(upper)) {
                val priceMatch = PRICE_REGEX.find(line)
                if (priceMatch != null) {
                    val pfandVal = priceMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
                    depositSum += pfandVal
                    pendingDeposit = false
                } else {
                    pendingDeposit = true
                }
                pendingName = null
                continue
            }

            if (isTaxLine(upper) || isDateOrTimeLine(line, upper)) {
                pendingName = null
                continue
            }

            // FIX: Generische Rabatt-Behandlung für alle Märkte (Lidl Plus, PAYBACK, DeutschlandCard, App-Rabatt, Coupon, Aktionsrabatt, Preisvorteil, Sie sparen, negative Beträge).
            val hasDiscountKeyword = isExplicitDiscountLine(line, upper) ||
                upper.contains("AKTION") || pendingDiscount
            if (hasDiscountKeyword) {
                val discountMatch = PRICE_REGEX.findAll(line).lastOrNull()
                if (discountMatch != null) {
                    val rawAmount = discountMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
                    val discountVal = abs(rawAmount)
                    val hasNeg = rawAmount < 0.0 || line.contains(Regex("""-\s*\d+"""))
                    val isDefiniteDiscount = hasNeg || upper.contains("RABATT") || upper.contains("PREISVORTEIL") ||
                        upper.contains("COUPON") || upper.contains("APP-RABATT") || upper.contains("PREISAENDERUNG") ||
                        upper.contains("PREISÄNDERUNG") || pendingDiscount
                    if (isDefiniteDiscount && discountVal in 0.01..50.0) {
                        if (items.isNotEmpty() && discountVal < items.last().price) {
                            val last = items.last()
                            items[items.lastIndex] = last.copy(
                                price = Math.max(0.01, Math.round((last.price - discountVal) * 100.0) / 100.0)
                            )
                        } else {
                            discountSum += discountVal
                        }
                    }
                    pendingDiscount = false
                } else if (upper.contains("RABATT") || upper.contains("PREISVORTEIL") ||
                    upper.contains("COUPON") || upper.contains("APP-RABATT") ||
                    upper.contains("PREISAENDERUNG") || upper.contains("PREISÄNDERUNG")
                ) {
                    pendingDiscount = true
                }
                pendingName = null
                pendingQty = 1
                pendingUnitPrice = null
                continue
            }

            if (isPaymentLine(upper)) {
                pendingName = null
                continue
            }

            // Barcode (e.g. Globus "#4009268333093" before product)
            val eanMatch = Regex("""^#\s*(\d{8,14})""").find(line)
            if (eanMatch != null) {
                pendingBarcode = eanMatch.groupValues[1]
                continue
            }

            if (isHeaderOrNoiseLine(line, upper) && !ALDI_MULT_REGEX.matches(line) && !LIDL_MULT_REGEX.matches(line) && !MULTIPLIER_REGEX.containsMatchIn(line) && !WEIGHING_REGEX.containsMatchIn(line)) {
                pendingName = null
                continue
            }

            // Weighing (e.g. "0,224 kg x 4,99 €/kg 1,12 2" or Netto "0,40 g x 1,79 EUR/g")
            val weighMatch = WEIGHING_REGEX.find(line)
            if (weighMatch != null) {
                val weightVal = weighMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
                val unitPrice = weighMatch.groupValues[3].replace(',', '.').toDoubleOrNull() ?: 0.0
                val g4 = weighMatch.groupValues.getOrNull(4) ?: ""
                val lineTotal = if (g4.isNotBlank()) {
                    abs(g4.replace(',', '.').toDoubleOrNull() ?: (weightVal * unitPrice))
                } else {
                    Math.round(weightVal * unitPrice * 100.0) / 100.0
                }

                if (pendingName != null) {
                    addProductSafely(pendingName, lineTotal, 1, items, corrections, supermarket, pendingBarcode)
                    if (items.isNotEmpty()) {
                        items[items.lastIndex] = items.last().copy(unit = "kg")
                    }
                    pendingBarcode = null
                    pendingName = null
                    pendingQty = 1
                } else if (items.isNotEmpty()) {
                    val last = items.last()
                    val updatedPrice = if (lineTotal > 0.05) lineTotal else last.price
                    items[items.lastIndex] = last.copy(price = updatedPrice, unit = "kg")
                    pendingQty = 1
                }
                continue
            }

            val aldiMatch = ALDI_MULT_REGEX.matchEntire(line)
            if (aldiMatch != null) {
                val qty = aldiMatch.groupValues[1].toIntOrNull() ?: 1
                val inlineName = aldiMatch.groupValues[3].trim()
                val priceStr = aldiMatch.groupValues[4].replace(',', '.')
                val price = priceStr.toDoubleOrNull() ?: 0.0
                val rawName = if (inlineName.count { it.isLetter() } >= 2) inlineName else pendingName
                if (rawName != null) {
                    addProductSafely(rawName, price, qty, items, corrections, supermarket, pendingBarcode)
                }
                pendingBarcode = null
                pendingName = null
                pendingQty = 1
                continue
            }

            val aldiLine2Match = ALDI_LINE2_MULT_REGEX.matchEntire(line)
            if (aldiLine2Match != null) {
                val qty = aldiLine2Match.groupValues[1].toIntOrNull() ?: 1
                val priceStr = aldiLine2Match.groupValues[3].replace(',', '.')
                val price = priceStr.toDoubleOrNull() ?: 0.0
                if (pendingName != null) {
                    addProductSafely(pendingName, price, qty, items, corrections, supermarket, pendingBarcode)
                }
                pendingBarcode = null
                pendingName = null
                pendingQty = 1
                continue
            }

            val lidlMatch = LIDL_MULT_REGEX.matchEntire(line)
            if (lidlMatch != null) {
                val rawName = lidlMatch.groupValues[1].trim()
                val qty = lidlMatch.groupValues[3].toIntOrNull() ?: 1
                val priceStr = lidlMatch.groupValues[4].replace(',', '.')
                val price = priceStr.toDoubleOrNull() ?: 0.0
                addProductSafely(rawName, price, qty, items, corrections, supermarket, pendingBarcode)
                pendingBarcode = null
                pendingName = null
                pendingQty = 1
                continue
            }

            val multMatch = MULTIPLIER_REGEX.find(line)
            if (multMatch != null) {
                // FIX: Multi-Line Parsing (3-Zeilen-Logik für gesplittete Namen, Mengen und Preise)
                val qtyStr = multMatch.groupValues[1].replace(',', '.')
                val parsedQty = if (qtyStr.contains('.')) 1 else qtyStr.toIntOrNull() ?: 1
                val unitPrice = multMatch.groupValues[2].replace(',', '.').toDoubleOrNull() ?: 0.0
                
                val lineNoMult = line.substring(multMatch.range.last + 1).trim()
                val priceMatches = PRICE_REGEX.findAll(lineNoMult).toList()
                val linePrice = if (priceMatches.isNotEmpty()) {
                    abs(priceMatches.last().groupValues[1].replace(',', '.').toDoubleOrNull() ?: (parsedQty * unitPrice))
                } else 0.0

                if (priceMatches.isNotEmpty()) {
                    val lastPriceMatch = priceMatches.last()
                    var itemNamePart = lineNoMult.substring(0, lastPriceMatch.range.first).trim()
                    itemNamePart = TAX_SUFFIX_REGEX.replace(itemNamePart, "").trim()
                    itemNamePart = itemNamePart.replace(Regex("""^[AB12*#€]\s+""", RegexOption.IGNORE_CASE), "").trim()
                    
                    val nameToUse = if (itemNamePart.length >= 2 && itemNamePart.count { it.isLetter() } >= 2) itemNamePart else pendingName
                    if (nameToUse != null) {
                        addProductSafely(nameToUse, linePrice, parsedQty, items, corrections, supermarket, pendingBarcode)
                        pendingBarcode = null
                        pendingName = null
                        pendingQty = 1
                        pendingUnitPrice = null
                        continue
                    }
                }

                if (pendingName != null) {
                    val totalToUse = unitPrice
                    addProductSafely(pendingName, totalToUse, parsedQty, items, corrections, supermarket, pendingBarcode)
                    pendingBarcode = null
                    pendingName = null
                    pendingQty = 1
                    pendingUnitPrice = null
                } else if (items.isNotEmpty()) {
                    val last = items.last()
                    val expectedTotal = Math.round(parsedQty * unitPrice * 100.0) / 100.0
                    val updatedPrice = if (last.price < expectedTotal - 0.05) expectedTotal else last.price
                    items[items.lastIndex] = last.copy(quantity = parsedQty, price = updatedPrice)
                    pendingQty = 1
                    pendingUnitPrice = null
                } else {
                    pendingQty = parsedQty
                    pendingUnitPrice = unitPrice
                }
                continue
            }

            val stdMatch = STANDARD_LINE_REGEX.matchEntire(line)
            if (stdMatch != null && !MULTIPLIER_REGEX.containsMatchIn(line)) {
                val rawName = stdMatch.groupValues[1].trim()
                val priceStr = stdMatch.groupValues[2].replace(',', '.')
                val price = priceStr.toDoubleOrNull() ?: 0.0

                if (rawName.count { it.isLetter() } >= 2) {
                    val totalToUse = if (pendingQty > 1 && pendingUnitPrice != null && abs(price - pendingUnitPrice) < 0.05) {
                        pendingQty * pendingUnitPrice
                    } else price
                    addProductSafely(rawName, totalToUse, pendingQty, items, corrections, supermarket, pendingBarcode)
                    pendingBarcode = null
                    pendingName = null
                    pendingQty = 1
                    pendingUnitPrice = null
                    continue
                }
            }

            val priceMatch = PRICE_REGEX.find(line)
            if (priceMatch != null) {
                val priceVal = abs(priceMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0)
                if (pendingDeposit) {
                    depositSum += priceVal
                    pendingDeposit = false
                    pendingName = null
                    continue
                }
                val lineWithoutPrice = line.replace(PRICE_REGEX, "")
                    .replace(Regex("""^[*#\s.-]+"""), "")
                    .replace(Regex("""[AB12*#€0-9\s]+$"""), "")
                    .trim()
                if (pendingName != null && lineWithoutPrice.isEmpty() && priceVal > 0.05) {
                    val totalToUse = if (pendingQty > 1 && pendingUnitPrice != null && abs(priceVal - pendingUnitPrice) < 0.05) {
                        pendingQty * pendingUnitPrice
                    } else priceVal
                    addProductSafely(pendingName, totalToUse, pendingQty, items, corrections, supermarket, pendingBarcode)
                    pendingBarcode = null
                    pendingName = null
                    pendingQty = 1
                    pendingUnitPrice = null
                } else if (pendingName == null && lineWithoutPrice.isEmpty() && items.isNotEmpty() && priceVal > 0.05) {
                    val last = items.last()
                    if (last.quantity > 1) {
                        items[items.lastIndex] = last.copy(price = priceVal)
                    }
                } else if (lineWithoutPrice.length >= 3 && !isHeaderOrNoiseLine(lineWithoutPrice, lineWithoutPrice.uppercase(Locale.ROOT))) {
                    val totalToUse = if (pendingQty > 1 && pendingUnitPrice != null && abs(priceVal - pendingUnitPrice) < 0.05) {
                        pendingQty * pendingUnitPrice
                    } else priceVal
                    addProductSafely(lineWithoutPrice, totalToUse, pendingQty, items, corrections, supermarket, pendingBarcode)
                    pendingBarcode = null
                    pendingName = null
                    pendingQty = 1
                    pendingUnitPrice = null
                }
                continue
            }

            if (line.length >= 2 && !isHeaderOrNoiseLine(line, upper) && !isStopLine(upper)) {
                pendingName = line
            }
        }

        if (items.isEmpty()) {
            for (rawLine in rawLines) {
                val line = rawLine.trim()
                if (line.isBlank()) continue
                val upper = line.uppercase(Locale.ROOT)
                if (!isHeaderOrNoiseLine(line, upper) && !isPaymentLine(upper) && !isTaxLine(upper) && !isStopLine(upper)) {
                    val letterCount = line.count { it.isLetter() }
                    if (letterCount >= 3) {
                        val priceMatch = Regex("""(-?\d+[,.]\d{2})\s*[A-Z0-9*]?""").find(line)
                        val price = priceMatch?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
                        val cleanName = line.replace(Regex("""-?\d+[,.]\d{2}\s*[A-Z0-9*]?"""), "").trim()
                        val validName = if (cleanName.length >= 3 && cleanName.count { it.isLetter() } >= 3) cleanName else line
                        if (validName.count { it.isLetter() } >= 3) {
                            addProductSafely(validName, if (price > 0.0) price else 1.0, 1, items, corrections, supermarket)
                        }
                    }
                }
            }
        }

        return Triple(bundleIdenticalProducts(items), depositSum, discountSum)
    }

    /**
     * Stufe 2: Harter Cut ab SUMME, ZAHLBETRAG, KARTENZAHLUNG, GESAMT oder GESPART.
     */
    // FIX: Generische Fußzeilen-Grenze für alle deutschen Märkte (Summen-, Zahlungs-, TSE- und Steuerblöcke).
    fun isHardFooterCutLine(upper: String): Boolean {
        val trimmed = upper.trim()
        return Regex("""^(?:SUMME|GESAMT|GESAMTBETRAG|ENDSUMME|ZU\s*ZA[H]?\s*[L]?\s*EN|ZU\s*ZA.{0,3}EN|ZU\s*Z.{0,4}EN|SU.{0,2}ME|GES.{0,2}MT|ZAHLBETRAG|KARTENZAHLUNG|EC[-\s]?CASH|GIROCARD|TERMINAL|KUNDENBELEG|K[-\s]*U[-\s]*N[-\s]*D[-\s]*E|BEZAHLT|TSE|STEUER\s*%|MWST\s*%|GESPART|SIE\s+HABEN\s+GESPART|GESAMTERSPARNIS)\b""").containsMatchIn(trimmed) ||
            Regex("""\b(?:ZU\s*ZA[H]?\s*EN|ZU\s*ZA.{0,3}EN|ZU\s*Z.{0,4}EN|SU.{0,2}ME|GES.{0,2}MT|ZAHLBETRAG|KARTENZAHLUNG|EC[-\s]?CASH|GIROCARD|TERMINAL|KUNDENBELEG|K[-\s]*U[-\s]*N[-\s]*D[-\s]*E|BEZAHLT|ENDSUMME|GESAMTSUMME|TSE[-\s]?(?:SIGNATUR|SERIEN|START|STOP|ZEIT)|STEUER\s*%|GESPART|GESAMTERSPARNIS)\b""").containsMatchIn(trimmed) ||
            (trimmed.startsWith("GESPART") && !trimmed.contains("BANANE"))
    }

    /**
     * Stufe 2: Schneidet reine Bon-Header-Zeilen (Marktadresse, Filiale, Telefon, USt-ID, Spaltenköpfe wie "PREIS EUR", "ARTIKEL BEZEICHNUNG", "MENGE STK")
     * am Anfang des Belegs generisch für alle deutschen Märkte sauber ab.
     */
    // FIX: Generische Kopf-/Spaltenzeilen-Erkennung (EUR, Preis, Artikel, Bezeichnung, Stk, Menge, PLZ/Ort, Tel., DE\d{9}) statt nur Kaufland-"PREIS EUR".
    fun stripLeadingHeaderLines(lines: List<String>): List<String> {
        val headerScanLimit = minOf(lines.size, 18)
        val columnHeaderPattern = Regex("""^(?:ARTIKEL|BEZEICHNUNG|PRODUKT|STK\.?|MENGE|PREIS|EUR|WÄHRUNG|WAEHRUNG|MWST|ST\.?)(?:\s+(?:ARTIKEL|BEZEICHNUNG|PRODUKT|STK\.?|MENGE|PREIS|EUR|WÄHRUNG|WAEHRUNG|MWST|ST\.?))*$""")
        var columnHeaderIdx = -1
        for (i in 0 until headerScanLimit) {
            val line = lines[i].trim()
            if (PRICE_REGEX.containsMatchIn(line)) continue
            val u = line.uppercase(Locale.ROOT)
            if (columnHeaderPattern.matches(u)) {
                columnHeaderIdx = i
                break
            }
        }
        var firstArticleIdx = if (columnHeaderIdx >= 0) columnHeaderIdx + 1 else 0
        while (firstArticleIdx < lines.size) {
            val l = lines[firstArticleIdx].trim()
            val u = l.uppercase(Locale.GERMAN)
            if (l.isBlank() || isHeaderOrNoiseLine(l, u) || isAddressOrHeaderLine(l, u) || isDateOrTimeLine(l, u) ||
                Regex("""\bDE\d{9}\b""").containsMatchIn(u)
            ) {
                firstArticleIdx++
            } else {
                break
            }
        }
        return if (firstArticleIdx in 1..lines.size) lines.subList(firstArticleIdx, lines.size) else lines
    }

    fun truncateAtFooterCut(lines: List<String>): List<String> {
        val result = ArrayList<String>(lines.size)
        for (line in lines) {
            val upper = line.uppercase(Locale.GERMAN).trim()
            if (isHardFooterCutLine(upper)) break
            result.add(line)
        }
        return result
    }

    /**
     * Stufe 2: Rechen-Plausibilitätsprüfung für Multiplikatoren (Menge * Einzelpreis = Gesamtpreis).
     * Übernimmt immer nur den letzten (am weitesten rechts stehenden) Gesamtpreis der Zeile.
     */
    fun validateMultiplierLineTotal(qty: Int, unitPrice: Double, trailingPrices: List<Double>): Double {
        val calculatedTotal = Math.round(qty.coerceAtLeast(1) * unitPrice * 100.0) / 100.0
        if (trailingPrices.isEmpty()) return calculatedTotal
        val rightmost = trailingPrices.last()
        return when {
            abs(rightmost - calculatedTotal) <= 0.06 -> rightmost
            qty > 1 && abs(rightmost - unitPrice) <= 0.03 && calculatedTotal > 0.05 -> calculatedTotal
            rightmost > 0.05 -> rightmost
            else -> calculatedTotal
        }
    }

    private fun isStopLine(upper: String): Boolean {
        if (isTotalOrSumLine(upper)) return true
        if (isPaymentLine(upper)) return true
        if (upper.contains("ANZ. ARTIKEL") || upper.contains("ANZ.ARTIKEL")) return true
        if (upper.contains("NETTO APP") || upper.contains("NETTO PLUS APP")) return true
        if (upper.contains("PAYBACK")) return true
        if (upper.contains("BARAUSZAHLUNG")) return true
        if (FOOTER_STOP_WORDS.any { 
            if (it.length <= 4) {
                upper == it || upper.startsWith("$it ") || upper.contains(" $it ") || upper.endsWith(" $it")
            } else {
                upper.contains(it)
            }
        }) return true
        if (Regex("""\bBAR\b""").containsMatchIn(upper)) return true
        return false
    }

    private fun isHeaderOrNoiseLine(line: String, upper: String): Boolean {
        if (upper in listOf("EUR", "PREIS EUR", "PREIS", "WÄHRUNG", "WAEHRUNG")) return true
        if (upper.startsWith("DEIN EINKAUF VOM") || upper.startsWith("FILIALE ")) return true
        if (upper.startsWith("*** EBON ***")) return true
        if (isUnwantedReceiptLine(line, upper)) return true
        if (Regex("""^\d{5}\s+\p{L}""").containsMatchIn(line.trim()) && !PRICE_REGEX.containsMatchIn(line)) return true
        if (Regex("""\b\d{5}\b""").containsMatchIn(line)) {
            val hasPrice = PRICE_REGEX.containsMatchIn(line)
            val hasAddressOrCity = upper.contains("STRASSE") || upper.contains("STRAßE") || upper.contains("STR.") || upper.contains("GMBH") ||
                upper.contains("WEIMAR") || upper.contains("WE IMAR") ||
                Regex("""\b(?:STR|WEG|GASSE|ALLEE|PLATZ|HAUSNR|PLZ|ISSERSTEDT|JENA)\b""").containsMatchIn(upper)
            if (!hasPrice && hasAddressOrCity) return true
        }
        if (upper.contains("STRASSE") || upper.contains("STRAßE") || upper.contains("STR.") ||
            Regex("""\bSTR\b""").containsMatchIn(upper) ||
            Regex("""\b(?:WEG|GASSE|ALLEE|PLATZ|HAUSNR|PLZ|ISSERSTEDT|JENA)\b""").containsMatchIn(upper)) return true
        if (upper.contains("GMBH") || upper.contains("CO. KG") || upper.contains("CO.KG") ||
            upper.contains(" CO KG") || Regex("""\b(?:E\.K\.|E\.V\.)\b""").containsMatchIn(upper)) return true
        if (Regex("""\b(?:TEL|TELEFON|FON|FAX|UST-ID|ST-NR|STNR|ST\.-NR|STEUER)\b""").containsMatchIn(upper) ||
            Regex("""\bDE\d+""").containsMatchIn(upper) ||
            Regex("""(?:\+49|0\d{2,4})[\s/-]?\d{5,}""").containsMatchIn(line) ||
            Regex("""\b\d{3,5}[/-]\d{3,8}\b""").containsMatchIn(line)) return true

        return isNoise(upper)
    }

    private fun isNoise(upper: String): Boolean {
        if (upper.isBlank()) return true
        if (upper.startsWith("#") || upper.matches(Regex("""^#\d+.*"""))) return true
        if (upper == "EUR" || upper == "PREIS EUR" || upper == "PREIS") return true
        if (upper.contains("STRASSE") || upper.contains("STRAßE") || upper.contains("STR.") || upper.contains("HAUSNR") || upper.contains("PLZ")) return true
        if (upper.matches(Regex("""^DE\d+.*""", RegexOption.IGNORE_CASE)) ||
            upper.matches(Regex("""^UST[-.\s]*ID.*""", RegexOption.IGNORE_CASE)) ||
            upper.matches(Regex("""^ST[-.\s]*NR.*""", RegexOption.IGNORE_CASE)) ||
            upper.matches(Regex("""^TSE.*""", RegexOption.IGNORE_CASE)) ||
            upper.matches(Regex("""^BELEG.*""", RegexOption.IGNORE_CASE)) ||
            upper.matches(Regex("""^KASSE.*""", RegexOption.IGNORE_CASE))) return true
        return IGNORE_KEYWORDS.any { upper == it || upper.startsWith("$it ") || upper.contains(" $it ") }
    }

    // FIX: Isolierte OCR-Sinnlos-Fragmente (z. B. "Ivla") ohne sinnvollen Lebensmittel-Bezug verwerfen.
    fun isGarbageOcrFragment(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return true
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in setOf("ivla", "ivia", "xnl", "bepf", "pos", "eur", "stk")) return true
        val lettersOnly = lower.replace(Regex("""[^a-zäöüß]"""), "")
        if (lettersOnly.length <= 4 && !trimmed.contains(" ")) {
            val validShortFoods = setOf(
                "eier", "brot", "käse", "kaese", "obst", "salz", "mehl", "reis", "senf", "bier",
                "wein", "saft", "tee", "eis", "kohl", "mais", "hack", "pute", "rind", "kalb",
                "lamm", "ente", "gans", "thun", "keks", "tofu", "skyr", "dill", "cola", "limo",
                "sekt", "nuss", "kiwi", "lime", "kaki", "soja", "sugo", "dip", "mix", "öl", "oel",
                "feta", "brie", "pita", "naan", "tofu", "miso", "taco", "wrap", "fisch", "milch"
            )
            if (lettersOnly in validShortFoods) return false
            val hasImpossibleCluster = Regex("""(vl|jv|qj|qx|zx|xj|vf|vw|bk|dg|fj|gk|hj|kz|mq|pv|qk|vb|vj|vq|vx|vz|wj|wx|xz|zj|zv)""").containsMatchIn(lettersOnly)
            val vowelCount = lettersOnly.count { it in "aeiouäöüy" }
            if (hasImpossibleCluster || vowelCount == 0) return true
        }
        return false
    }

    private fun addProductSafely(
        rawName: String,
        price: Double,
        qty: Int,
        items: MutableList<Product>,
        corrections: Map<String, String>,
        supermarket: String? = null,
        barcode: String? = null,
        boundingBox: String? = null
    ) {
        // FIX: Preis-Plausibilitätscheck – unplausible Fantasiepreise > 100 € pro Einzellebensmittel verhindern.
        val safeQtyForPrice = if (qty in 1..98) qty else 1
        if (price <= 0.05 || price > 250.0) return
        if (price > 100.0 && (safeQtyForPrice <= 1 || price / safeQtyForPrice > 50.0)) return

        // FIX: Multi-Line Textblöcke säubern & begrenzen gegen Compose-UI Zerstörung
        var cleanName = rawName.replace("\n", " ").replace("\r", " ").trim()
        if (cleanName.isBlank()) return
        if (cleanName.length > 80) cleanName = cleanName.take(80).trim()
        val upperRaw = cleanName.uppercase(Locale.ROOT)
        if (isUnwantedReceiptLine(cleanName, upperRaw) || isHeaderOrNoiseLine(cleanName, upperRaw) || isStopLine(upperRaw)) return
        if (cleanName.matches(Regex("""\d+\s*Stk.*""", RegexOption.IGNORE_CASE))) return
        if (cleanName.length < 2) return

        // Frischetheken-Codes wie Metzgerei.*PLU.* direkt auf Fleisch-/Wurstwaren (Theke) mappen
        if (Regex("""(?i)\bmetzgerei\b.*\bplu\b|\bfleischtheke\b.*\bplu\b""").containsMatchIn(cleanName)) {
            items.add(
                Product(
                    name = "Fleisch-/Wurstwaren (Theke)",
                    price = Math.round(price * 100.0) / 100.0,
                    quantity = if (qty in 1..98) qty else 1,
                    unit = "Pkg.",
                    barcode = barcode,
                    rawText = rawName,
                    boundingBox = boundingBox,
                    category = FoodCategory.FLEISCH_FISCH.displayName,
                    supermarket = supermarket,
                    purchaseDate = System.currentTimeMillis(),
                    expiryDays = 3
                )
            )
            return
        }

        val (extractedQty, extractedUnit) = ReceiptImportSanitizer.extractQuantityAndUnit(cleanName, qty, "Stk.")
        val leadingQtyMatch = Regex("""^(\d+)\s*(?:5tk|stk|st|x)\s+""", RegexOption.IGNORE_CASE).find(cleanName)
        var initialQty = extractedQty
        if (leadingQtyMatch != null && initialQty == 1) {
            initialQty = leadingQtyMatch.groupValues[1].toIntOrNull() ?: 1
        }

        // Punkte und Unterstriche vor der Bereinigung zu Leerzeichen wandeln (Kommazahlen bleiben erhalten)
        val dotCleanedName = cleanName
            .replace('_', ' ')
            .replace(Regex("""(?<=\p{L})\.(?=\p{L}|\s|$)"""), " ")

        var clean = dotCleanedName
            .replace(Regex("""^\d+\s*(?:5tk|stk|st|x)\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^[AB12*#€]\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b\d+([.,]\d+)?%"""), "")
            .replace(Regex("""\s+\d+[,.]\d{2}\s*€?$"""), "")
            .replace(Regex("""\s+\d{1,2}\s*$"""), "")
            .replace(Regex("""[,.]\d{2}\s*$"""), "")
            .replace(Regex("""\s+-QS\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b\d+\s*(?:stk|st|stück|stueck)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b\d+([.,]\d+)?\s*(?:kg|g|l|ml)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^[-*#\s.+]+"""), "")
            .replace(Regex("""[-*#\s.+]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (clean.length > 60) clean = clean.take(60).trim()

        val cleanUpper = clean.uppercase(Locale.ROOT)
        if (cleanUpper == "EUR" || cleanUpper == "PREIS EUR" || cleanUpper == "PREIS" || cleanUpper.length < 3) return
        if (clean.count { it.isLetter() } < 2) return
        if (isUnwantedReceiptLine(clean, cleanUpper) || isGarbageOcrFragment(clean)) return

        if (cleanUpper.matches(Regex("""^DE\d+.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^UST[-.\s]*ID.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^ST[-.\s]*NR.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^TSE.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^BELEG.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^KASSE.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^BON\d+.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^NR\.?\s*\d+.*""", RegexOption.IGNORE_CASE)) ||
            cleanUpper.matches(Regex("""^[\d\s./*#:-]+$""")) ||
            cleanUpper.matches(Regex("""^[A-Z]?\d{4,}(?:\s+[A-Z0-9]+)*$""")) ||
            (clean.count { it.isDigit() } >= 3 && clean.count { it.isLetter() } <= 2)) {
            return
        }

        // FIX: Getrennte OCR-Wortfragmente (z. B. "Clement Inen" -> "Clementinen", "Vesperbauchsche ib" -> "Vesperbauchscheib") sauber wieder verbinden.
        clean = rejoinBrokenOcrWords(clean)

        // FIX: Handelsmarken-Abkürzungen marktübergreifend sauber ausschreiben, OHNE den Produktnamen dahinter zu verlieren.
        clean = expandStoreBrandPrefixes(clean)

        var finalName = applyFuzzyCorrections(clean, corrections)
        finalName = finalName.replace(Regex("""^[AB12*#€]\s+""", RegexOption.IGNORE_CASE), "").trim()

        finalName = finalName.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                when {
                    word.equals("gut", true) -> "Gut"
                    word.equals("günstig", true) -> "Günstig"
                    word.equals("h-milch", true) -> "H-Milch"
                    word.equals("dmbio", true) -> "dmBio"
                    word.equals("k-classic", true) -> "K-Classic"
                    word.equals("k-purland", true) -> "K-Purland"
                    word.equals("k-bio", true) -> "K-Bio"
                    word.equals("k-favourites", true) -> "K-Favourites"
                    else -> word.lowercase(Locale.ROOT).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.GERMANY) else it.toString() }
                }
            }

        // FIX: Ein reiner Markenname ohne Produktbezeichnung (wie "K-Classic") darf niemals als vollständiger Artikelname gespeichert werden.
        if (isBareBrandOnly(finalName)) return

        val cleanUpperCheck = finalName.uppercase(Locale.ROOT)
        if (isUnwantedReceiptLine(finalName, cleanUpperCheck)) return

        val maxParserQty = if (extractedUnit == "g" || extractedUnit == "ml") 10000 else 98
        var finalQty = if (initialQty > maxParserQty || initialQty <= 0) 1 else initialQty
        var finalPrice = price
        val smartUnit = determineSmartUnit(finalName, finalPrice, finalQty, rawName)
        val isWeightOrVolumeUnit = extractedUnit in setOf("g", "kg", "ml", "l") ||
            Regex("""^\d+(?:[.,]\d+)?(?:g|kg|ml|l)$""", RegexOption.IGNORE_CASE).matches(extractedUnit)
        val finalUnit = if (isWeightOrVolumeUnit && (smartUnit == "Stk." || smartUnit == "Packung" || smartUnit == "Pkg.")) {
            extractedUnit
        } else {
            smartUnit
        }

        // FIX: Automatische MHD-Schätzung (Smart Expiry) basierend auf Produktkategorien integriert.
        val estimatedExpiry = estimateSmartExpiryDays(finalName)

        items.add(
            Product(
                name = finalName,
                price = Math.round(finalPrice * 100.0) / 100.0,
                quantity = finalQty,
                unit = finalUnit,
                barcode = barcode,
                rawText = rawName,
                boundingBox = boundingBox,
                supermarket = supermarket,
                purchaseDate = System.currentTimeMillis(),
                expiryDays = estimatedExpiry
            )
        )
    }

    fun estimateSmartExpiryDays(productName: String): Int {
        val lower = productName.lowercase(Locale.ROOT)
        return when {
            lower.contains("hack") || lower.contains("lachs") || lower.contains("geflügel") ||
            lower.contains("gefluegel") || lower.contains("brustfilet") || lower.contains("fisch") ||
            lower.contains("fleisch") || lower.contains("schnitzel") || lower.contains("steak") -> 2

            lower.contains("frischmilch") || lower.contains("joghurt") || lower.contains("quark") ||
            lower.contains("sahne") || lower.contains("schmand") || lower.contains("salat") ||
            lower.contains("obst") || lower.contains("gemüse") || lower.contains("apfel") ||
            lower.contains("banane") || lower.contains("tomate") || lower.contains("gurke") -> 7

            lower.contains("h-milch") || lower.contains("gouda") || lower.contains("emmentaler") ||
            lower.contains("käse") || lower.contains("kaese") || lower.contains("butter") ||
            lower.contains("wurst") || lower.contains("salami") || lower.contains("schinken") -> 14

            lower.contains("reis") || lower.contains("nudeln") || lower.contains("konserve") ||
            lower.contains("saft") || lower.contains("bier") || lower.contains("wasser") ||
            lower.contains("dosen") || lower.contains("mehl") || lower.contains("zucker") ||
            lower.contains("getränk") || lower.contains("cola") || lower.contains("limo") -> 180

            else -> CategoryDetector.detectCategory(productName).expiryDays
        }
    }

    private fun applyDiscountToLastItem(line: String, items: MutableList<Product>) {
        val match = PRICE_REGEX.find(line)
        if (match != null && items.isNotEmpty()) {
            val discountStr = match.groupValues[1].replace(',', '.')
            val discount = abs(discountStr.toDoubleOrNull() ?: 0.0)
            val last = items.last()
            items[items.lastIndex] = last.copy(
                price = Math.max(0.01, Math.round((last.price - discount) * 100.0) / 100.0)
            )
        }
    }

    private fun bundleIdenticalProducts(items: List<Product>): List<Product> {
        val bundled = mutableListOf<Product>()
        for (item in items) {
            val itemUnitPrice = if (item.quantity > 0) item.price / item.quantity else item.price
            
            val idx = bundled.indexOfFirst {
                val existingUnitPrice = if (it.quantity > 0) it.price / it.quantity else it.price
                it.name.equals(item.name, ignoreCase = true) &&
                abs(existingUnitPrice - itemUnitPrice) < 0.05
            }
            if (idx != -1) {
                val existing = bundled[idx]
                bundled[idx] = existing.copy(
                    quantity = existing.quantity + item.quantity,
                    price = existing.price + item.price,
                    barcode = existing.barcode ?: item.barcode,
                    boundingBox = existing.boundingBox ?: item.boundingBox
                )
            } else {
                bundled.add(item)
            }
        }
        return bundled
    }

    // FIX: Handelsmarken-Abkürzungen marktübergreifend erweitern (KLC/Klc -> K-Classic, KPUR -> K-Purland, G&G -> Gut & Günstig, JA! -> Ja).
    fun expandStoreBrandPrefixes(raw: String): String {
        var result = raw.trim()
        for ((shortBrand, fullBrand) in BRAND_DATABASE) {
            if (result.equals(shortBrand, ignoreCase = true) || result.contains(shortBrand, ignoreCase = true)) {
                val pattern = if (shortBrand.endsWith(".")) {
                    Regex("""\b${Regex.escape(shortBrand)}""", RegexOption.IGNORE_CASE)
                } else {
                    Regex("""\b${Regex.escape(shortBrand)}\b""", RegexOption.IGNORE_CASE)
                }
                result = result.replace(pattern, "$fullBrand ")
            }
        }
        return result
            .replace(Regex("""(?i)\bklc\.?\s*"""), "K-Classic ")
            .replace(Regex("""(?i)\bkpur\.?\s*"""), "K-Purland ")
            .replace(Regex("""(?i)\bkbio\.?\s*"""), "K-Bio ")
            .replace(Regex("""(?i)\bkfav\.?\s*"""), "K-Favourites ")
            .replace(Regex("""\s+"""), " ")
            .replace(Regex("""(?i)^(K-Classic\s+){2,}"""), "K-Classic ")
            .trim()
    }

    // FIX: Verbindet offensichtlich durch OCR getrennte Wortfragmente (z. B. "Clement Inen" -> "Clementinen", "Vesperbauchsche ib" -> "Vesperbauchscheib").
    fun rejoinBrokenOcrWords(raw: String): String {
        val tokens = raw.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.size < 2) return raw.trim()

        val fragmentSuffixes = setOf(
            "inen", "ine", "ib", "ibe", "iben", "chen", "lein", "heit", "keit",
            "ung", "ungen", "lich", "isch", "sch", "cht", "st", "t", "n", "r"
        )
        val keepStandalone = setOf(
            "st", "stk", "kg", "g", "ml", "l", "gr", "kl", "fr", "ms", "tk",
            "in", "im", "am", "an", "ab", "ob", "ok", "ja", "xl", "xs", "nr",
            "dr", "co", "de", "eu", "ar", "art", "bio", "eco", "mix", "duo", "fit"
        )

        val merged = mutableListOf<String>()
        for (token in tokens) {
            val lower = token.lowercase(Locale.ROOT)
            val prev = merged.lastOrNull()
            val shouldJoin = prev != null &&
                prev.length >= 4 &&
                prev.all { it.isLetter() || it == '-' } &&
                token.all { it.isLetter() } &&
                token.length <= 4 &&
                lower in fragmentSuffixes &&
                lower !in keepStandalone
            if (shouldJoin && prev != null) {
                merged[merged.lastIndex] = prev + token.lowercase(Locale.ROOT)
            } else {
                merged.add(token)
            }
        }
        return merged.joinToString(" ")
    }

    // FIX: Reine Handelsmarkennamen ohne Produktbezeichnung erkennen.
    val BARE_BRAND_NAMES = setOf(
        "k-classic", "k classic", "kclassic", "klc", "clc",
        "k-purland", "purland", "k-bio", "kbio", "k-favourites", "kfav",
        "gut & günstig", "gut und günstig", "gut&g", "g&g",
        "rewe beste", "rewe beste wahl", "lidl plus", "lidl plus vorteil",
        "ja!", "ja", "milsani", "milsa", "dmbio", "dein bestes", "alnatura", "edeka"
    )

    fun isBareBrandOnly(name: String): Boolean {
        val norm = name.trim().lowercase(Locale.ROOT).replace(Regex("""[.\-_]+$"""), "").trim()
        return norm.isBlank() || norm in BARE_BRAND_NAMES
    }

    // FIX: Fuzzy-Korrekturen dürfen einen vollständigen Produktnamen niemals auf einen bloßen Markennamen (wie "K-Classic") kürzen!
    private fun applyFuzzyCorrections(name: String, corrections: Map<String, String>): String {
        val upper = name.uppercase(Locale.ROOT)
        val normalized = upper.replace('0', 'O').replace('1', 'I').replace(Regex("[^A-Z0-9]"), "")
        for ((key, value) in corrections) {
            if (isBareBrandOnly(key) || isBareBrandOnly(value)) continue
            val normalizedKey = key.uppercase(Locale.ROOT).replace('0', 'O').replace('1', 'I').replace(Regex("[^A-Z0-9]"), "")
            if (normalizedKey.length < 4) continue
            if (upper == key.uppercase(Locale.ROOT) ||
                normalized == normalizedKey ||
                (normalizedKey.length >= 6 && (upper.contains(key.uppercase(Locale.ROOT)) || normalized.contains(normalizedKey)))
            ) {
                return value
            }
        }
        return name
    }

    fun determineSmartUnit(name: String, price: Double, quantity: Int, rawText: String? = null): String {
        val lower = name.lowercase(Locale.ROOT)
        val rawLower = rawText?.lowercase(Locale.ROOT) ?: ""
        val combined = "$lower $rawLower"
        val detectedCat = CategoryDetector.detectCategory(name)

        return when {
            combined.contains("kiste") || combined.contains("kasten") || combined.contains("20x") || combined.contains("24x") || combined.contains("12x") || combined.contains("träger") || combined.contains("traeger") ||
            ((combined.contains("wasser") || combined.contains("bier") || combined.contains("cola") || combined.contains("limo") || combined.contains("waldquell")) && price >= 3.50) -> "Kiste"

            combined.contains("brötchen") || combined.contains("broetchen") || combined.contains("rusti") || combined.contains("krüstchen") -> "Stk."

            combined.contains("becher") || combined.contains("sahnebecher") ||
            combined.contains("sahne") || combined.contains("schlagsahne") || combined.contains("saure sahne") ||
            combined.contains("sauerrahm") || combined.contains("schmand") || combined.contains("creme fraiche") ||
            combined.contains("crème fraîche") || combined.contains("joghurt") || combined.contains("quark") ||
            combined.contains("pudding") || combined.contains("milchreis") || combined.contains("margarine") ||
            combined.contains("rama") || combined.contains("lätta") || combined.contains("tzatziki") ||
            combined.contains("aioli") || combined.contains("fleischsalat") || combined.contains("krautsalat") ||
            combined.contains("feinkostsalat") || combined.contains("mascarpone") || combined.contains("ricotta") ||
            combined.contains("hüttenkäse") || combined.contains("miree") || combined.contains("frischkäse") ||
            combined.contains("aufstrich") || combined.contains("dip") || combined.contains("eiscreme") || combined.contains("ben & jerry") -> "Becher"

            combined.contains("dose") || combined.contains("red bull") || combined.contains("monster energy") ||
            combined.contains("energy") || combined.contains("thunfisch") || combined.contains("tuna") ||
            combined.contains("konserve") || combined.contains("eintopf") || combined.contains("gestückelte tomaten") ||
            combined.contains("schältomaten") || combined.contains("mais") || combined.contains("sardinen") -> "Dose"

            combined.contains("glas") || combined.contains("marmelade") || combined.contains("konfitüre") ||
            combined.contains("honig") || combined.contains("senf") || combined.contains("nutella") ||
            combined.contains("apfelmus") || combined.contains("gewürzgurten") || combined.contains("gurken") ||
            combined.contains("rotkohl") || combined.contains("sauerkraut") || combined.contains("sauerkirschen") ||
            combined.contains("pesto") || combined.contains("oliven") || combined.contains("kapern") ||
            combined.contains("babybrei") -> "Glas"

            combined.contains("flasche") || combined.contains("fl.") || combined.contains("wein") ||
            combined.contains("sekt") || combined.contains("prosecco") || combined.contains("champagner") ||
            combined.contains("spirituose") || combined.contains("rum") || combined.contains("vodka") ||
            combined.contains("gin") || combined.contains("whisky") || combined.contains("likör") ||
            combined.contains("sirup") || combined.contains("essig") || combined.contains("olivenöl") ||
            combined.contains("rapsöl") || combined.contains("sonnenblumenöl") || combined.contains("ketchup") ||
            combined.contains("dressing") || combined.contains("smoothie") || combined.contains("mönchshof") ||
            combined.contains("mönchof") || combined.contains("mönch") || combined.contains("zwickel") ||
            combined.contains("pils") || combined.contains("radler") || combined.contains("export") ||
            combined.contains("weizen") || combined.contains("helles") || combined.contains("köstritzer") ||
            combined.contains("radeberger") || combined.contains("paulaner") || combined.contains("augustiner") ||
            combined.contains("erdinger") || combined.contains("franziskaner") || combined.contains("krombacher") ||
            combined.contains("oettinger") || combined.contains("bitburger") || combined.contains("jever") ||
            combined.contains("becks") || combined.contains("astra") || combined.contains("urtyp") ||
            combined.contains("bier") || combined.contains("spezi") || combined.contains("limonade") ||
            combined.contains("eistee") || combined.contains("weichspüler") || combined.contains("kuschelweich") ||
            combined.contains("lenor") || combined.contains("softlan") || combined.contains("vernel") ||
            combined.contains("spülmittel") || combined.contains("pril") || combined.contains("palmolive") ||
            combined.contains("fairy") || combined.contains("reiniger") || combined.contains("glasreiniger") ||
            combined.contains("scheibenklar") || combined.contains("shampoo") || combined.contains("duschgel") ||
            combined.contains("flüssigseife") ||
            (detectedCat == FoodCategory.GETRAENKE && !combined.contains("tetrapak") && !combined.contains("pack") && !combined.contains("dose")) ||
            (combined.contains("saft") && !combined.contains("tetrapak") && !combined.contains("pack")) ||
            (combined.contains("wasser") && price < 3.50) -> "Flasche"

            combined.contains("tüte") || combined.contains("beutel") || combined.contains("chips") ||
            combined.contains("flips") || combined.contains("popcorn") || combined.contains("gummibärchen") ||
            combined.contains("haribo") || combined.contains("bonbons") || combined.contains("pommes") ||
            combined.contains("gefriergemüse") || combined.contains("reibekäse") || combined.contains("streukäse") ||
            combined.contains("salatbeutel") || combined.contains("nüsse") || combined.contains("studentenfutter") -> "Tüte"

            combined.contains("schale") || combined.contains("erdbeeren") || combined.contains("himbeeren") ||
            combined.contains("heidelbeeren") || combined.contains("weintrauben") || combined.contains("champignons") ||
            combined.contains("pilze") || combined.contains("cherrytomaten") || combined.contains("hackfleisch") -> "Schale"

            combined.contains("netz") || combined.contains("kartoffeln") || combined.contains("zwiebeln") ||
            combined.contains("orangen") || combined.contains("mandarinen") || combined.contains("clementinen") ||
            combined.contains("zitronen") || combined.contains("knoblauch") -> "Netz"

            combined.contains("bund") || combined.contains("radieschen") || combined.contains("lauchzwiebeln") ||
            combined.contains("frühlingszwiebeln") || combined.contains("petersilie") || combined.contains("dill") ||
            combined.contains("schnittlauch") -> "Bund"

            combined.contains("tafel") || combined.contains("schokolade") || combined.contains("ritter sport") ||
            combined.contains("milka") || combined.contains("lindt") -> "Tafel"

            combined.contains("rolle") || combined.contains("küchenrolle") || combined.contains("toilettenpapier") ||
            combined.contains("klopapier") || combined.contains("müllbeutel") || combined.contains("alufolie") ||
            combined.contains("backpapier") || combined.contains("prinzenrolle") -> "Rolle"

            combined.contains("packung") || combined.contains("pack.") || combined.contains("pack") ||
            combined.contains("käse") || combined.contains("aufschnitt") || combined.contains("schinken") ||
            combined.contains("salami") || combined.contains("wurst") || combined.contains("butter") ||
            combined.contains("toast") || combined.contains("brot") || combined.contains("nudeln") ||
            combined.contains("spaghetti") || combined.contains("müsli") || combined.contains("cornflakes") ||
            combined.contains("eier") || combined.contains("pizza") || combined.contains("tee") ||
            combined.contains("kaffee") || combined.contains("milch") || combined.contains("h-milch") ||
            combined.contains("frischmilch") || combined.contains("waschmittel") -> "Packung"

            else -> "Stk."
        }
    }

    fun processPdf(
        context: Context,
        pdfFile: File,
        recognizer: TextRecognizer,
        corrections: Map<String, String> = emptyMap(),
        originalFileName: String? = null
    ): Pair<List<Product>, Bitmap?> {
        return PdfReceiptHelper.processPdf(context, pdfFile, recognizer, corrections, originalFileName)
    }
}
