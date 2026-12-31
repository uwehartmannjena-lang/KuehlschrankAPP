// FIX: 4-Stufen-Artikelerkennung mit OFF-Treffer-Validierung sowie zweistufiger Bild-Downloader mit 3D-/fotorealistischen Produkt-Fallbacks integriert.
// FIX: 8-Stufen-Artikelerkennung mit Pre-OCR, Kaufhistorien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver integriert.
// FIX: Vertikalen Umbruch bei Preis-Warnungen behoben, Artikel-Erkennung geschärft und falsche Bild-Zuordnungen (Zitronensaft/Stapelchips) durch exakten Hauptwort-Check und 3D-Grafiken ersetzt.
// FIX: 20-Punkte-Artikelerkennung mit Pre-OCR, Rechencheck, Marken-Isolierung, Historien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver umgesetzt.
package com.example.myapplication

import android.content.Context
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.FoodCategory

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class Food3DShape {
    ROUND_FRUIT,
    BANANA,
    BERRY,
    CITRUS,
    TOMATO,
    ELONGATED_VEG,
    CARROT,
    POTATO_ONION,
    LEAFY_VEG,
    MILK_CARTON,
    BUTTER_BLOCK,
    CHEESE_WEDGE,
    YOGHURT_CUP,
    EGG,
    MEAT_CUT,
    SAUSAGE,
    FISH_FILLET,
    BREAD_LOAF,
    BUN_PASTRY,
    PASTA_GRAIN,
    CAN_JAR,
    BOTTLE_DRINK,
    SWEET_SNACK,
    PET_BOWL,
    HOUSEHOLD_BOX
}

data class Food3DVisualSpec(
    val id: String,
    val shape: Food3DShape,
    val primaryLight: Color,
    val primaryMid: Color,
    val primaryDark: Color,
    val accentColor: Color,
    val detailColor: Color = Color.White
)

data class ResolvedOffProduct(
    val validatedName: String?,
    val imageUrl: String?,
    val brand: String? = null,
    val nutriScore: String? = null,
    val kcal: Int? = null
)

object ProductImageResolver {

    private val imageCache = ConcurrentHashMap<String, String>()
    private val negativeCache = ConcurrentHashMap.newKeySet<String>()

    // Über 75 feingranulare Lebensmittel-Schlüsselwörter auf plastische 3D-Studio-Assets
    private val KEYWORD_TO_3D_SPEC: List<Pair<List<String>, Food3DVisualSpec>> = listOf(
        // Obst
        listOf("apfel", "äpfel", "pink lady", "braeburn", "elstar", "gala") to Food3DVisualSpec(
            "apple_3d", Food3DShape.ROUND_FRUIT,
            Color(0xFFFF6B6B), Color(0xFFE53935), Color(0xFF8E0000), Color(0xFF43A047)
        ),
        listOf("birne", "birnen") to Food3DVisualSpec(
            "pear_3d", Food3DShape.ROUND_FRUIT,
            Color(0xFFDCE775), Color(0xFF9CCC65), Color(0xFF558B2F), Color(0xFF6D4C41)
        ),
        listOf("banane", "bananen", "bananenchips") to Food3DVisualSpec(
            "banana_3d", Food3DShape.BANANA,
            Color(0xFFFFF59D), Color(0xFFFDD835), Color(0xFFF57F17), Color(0xFF6D4C41)
        ),
        listOf("erdbeer", "himbeer", "blaubeer", "heidelbeer", "brombeer", "cranberr", "beeren", "traube", "kirsch") to Food3DVisualSpec(
            "berry_3d", Food3DShape.BERRY,
            Color(0xFFFF5252), Color(0xFFD32F2F), Color(0xFF7F0000), Color(0xFF4CAF50)
        ),
        listOf("zitronensaft", "limettensaft") to Food3DVisualSpec(
            "lemon_juice_3d", Food3DShape.BOTTLE_DRINK,
            Color(0xFFFFF59D), Color(0xFFFDD835), Color(0xFFF9A825), Color(0xFF2E7D32)
        ),
        listOf("zitrone", "zitronen", "limette", "limetten") to Food3DVisualSpec(
            "lemon_3d", Food3DShape.CITRUS,
            Color(0xFFFFF59D), Color(0xFFFFEB3B), Color(0xFFFBC02D), Color(0xFF66BB6A)
        ),
        listOf("orange", "mandarine", "clementine", "grapefruit", "pfirsich", "nektarine", "mango") to Food3DVisualSpec(
            "orange_3d", Food3DShape.CITRUS,
            Color(0xFFFFCC80), Color(0xFFFF9800), Color(0xFFE65100), Color(0xFF43A047)
        ),

        // Gemüse
        listOf("tomate", "tomaten", "rispentomaten", "pflaumentomaten") to Food3DVisualSpec(
            "tomato_3d", Food3DShape.TOMATO,
            Color(0xFFFF7043), Color(0xFFE53935), Color(0xFF9A0007), Color(0xFF2E7D32)
        ),
        listOf("gurke", "gurken", "salatgurke", "gewürzgurken") to Food3DVisualSpec(
            "cucumber_3d", Food3DShape.ELONGATED_VEG,
            Color(0xFF81C784), Color(0xFF388E3C), Color(0xFF1B5E20), Color(0xFFC8E6C9)
        ),
        listOf("zucchini", "aubergine", "lauch", "porree", "spargel", "sellerie") to Food3DVisualSpec(
            "zucchini_3d", Food3DShape.ELONGATED_VEG,
            Color(0xFFA5D6A7), Color(0xFF2E7D32), Color(0xFF0D3B10), Color(0xFFDCEDC8)
        ),
        listOf("paprika", "chili", "peperoni") to Food3DVisualSpec(
            "pepper_3d", Food3DShape.TOMATO,
            Color(0xFFFF8A65), Color(0xFFF4511E), Color(0xFFBF360C), Color(0xFF43A047)
        ),
        listOf("möhre", "möhren", "karotte", "karotten") to Food3DVisualSpec(
            "carrot_3d", Food3DShape.CARROT,
            Color(0xFFFFAB40), Color(0xFFFB8C00), Color(0xFFD84315), Color(0xFF43A047)
        ),
        listOf("kartoffel", "kartoffeln", "kloß", "kloss", "gnocchi", "pommes") to Food3DVisualSpec(
            "potato_3d", Food3DShape.POTATO_ONION,
            Color(0xFFE6CE9A), Color(0xFFC8A165), Color(0xFF8D6E3F), Color(0xFFA1887F)
        ),
        listOf("zwiebel", "knoblauch", "schalotte", "ingwer") to Food3DVisualSpec(
            "onion_3d", Food3DShape.POTATO_ONION,
            Color(0xFFF3D5B5), Color(0xFFD49A6A), Color(0xFF8D5524), Color(0xFFFFF3E0)
        ),
        listOf("salat", "feldsalat", "eisbergsalat", "rucola", "spinat", "blattspinat", "brokkoli", "blumenkohl", "kohl", "kräuter", "basilikum", "petersilie", "avocado") to Food3DVisualSpec(
            "leafy_3d", Food3DShape.LEAFY_VEG,
            Color(0xFFA5D6A7), Color(0xFF43A047), Color(0xFF1B5E20), Color(0xFFE8F5E9)
        ),
        listOf("pilz", "champignon", "pfifferling") to Food3DVisualSpec(
            "mushroom_3d", Food3DShape.POTATO_ONION,
            Color(0xFFF5F0EB), Color(0xFFD7CCC8), Color(0xFF8D6E63), Color(0xFF5D4037)
        ),

        // Kühlung, Milchprodukte & Eier
        listOf("milch", "vollmilch", "frischmilch", "h-milch", "haferdrink", "hafermilch", "sojadrink", "mandeldrink", "kakao", "buttermilch") to Food3DVisualSpec(
            "milk_3d", Food3DShape.MILK_CARTON,
            Color(0xFFF8FAFC), Color(0xFFD6EFFF), Color(0xFF0288D1), Color(0xFF29B6F6)
        ),
        listOf("butter", "süßrahmbutter", "markenbutter", "margarine", "streichfett", "hefe") to Food3DVisualSpec(
            "butter_3d", Food3DShape.BUTTER_BLOCK,
            Color(0xFFFFF9C4), Color(0xFFFFEE58), Color(0xFFFBC02D), Color(0xFFF57F17)
        ),
        listOf("käse", "kaese", "gouda", "emmentaler", "cheddar", "parmesan", "mozzarella", "quäse", "feta", "camembert", "brie", "edelschimmel", "harzer", "heujuwel", "müritzer", "landkäse") to Food3DVisualSpec(
            "cheese_3d", Food3DShape.CHEESE_WEDGE,
            Color(0xFFFFF176), Color(0xFFFFCA28), Color(0xFFF57F17), Color(0xFFE65100)
        ),
        listOf("joghurt", "almighurt", "almjoghurt", "quark", "magerquark", "skyr", "frischkäse", "philadelphia", "exquisa", "miree", "sahne", "schlagsahne", "schmand", "crème fraîche", "creme fraiche", "pudding", "dessert") to Food3DVisualSpec(
            "yoghurt_3d", Food3DShape.YOGHURT_CUP,
            Color(0xFFFFFFFF), Color(0xFFE1F5FE), Color(0xFF4FC3F7), Color(0xFF0288D1)
        ),
        listOf("eier", "freilandeier", "bio eier", "hühnereier") to Food3DVisualSpec(
            "egg_3d", Food3DShape.EGG,
            Color(0xFFFFF8E1), Color(0xFFF5D6B4), Color(0xFFC68B59), Color(0xFFFFB300)
        ),

        // Fleisch, Wurst & Fisch
        listOf("bratwurst", "rostbratw", "würstchen", "wiener", "bockwurst", "fleischwurst", "mettwurst", "teewurst", "leberwurst", "salami", "chorizo", "wurst") to Food3DVisualSpec(
            "sausage_3d", Food3DShape.SAUSAGE,
            Color(0xFFE57373), Color(0xFFC62828), Color(0xFF6D1B1B), Color(0xFFFFCCBC)
        ),
        listOf("schinken", "kochschinken", "rohschinken", "lachsschinken", "speck", "bacon", "aufschnitt") to Food3DVisualSpec(
            "ham_3d", Food3DShape.MEAT_CUT,
            Color(0xFFF48FB1), Color(0xFFD81B60), Color(0xFF880E4F), Color(0xFFFCE4EC)
        ),
        listOf("hähnchen", "haehnchen", "pute", "geflügel", "brustfilet", "schnitzel", "geschnetzeltes", "nuggets") to Food3DVisualSpec(
            "poultry_3d", Food3DShape.MEAT_CUT,
            Color(0xFFFFCCBC), Color(0xFFFF8A65), Color(0xFFD84315), Color(0xFFFFF3E0)
        ),
        listOf("hackfleisch", "hack", "rind", "steak", "schwein", "gulasch", "kasseler", "corned beef", "fleisch", "metzgerei") to Food3DVisualSpec(
            "meat_3d", Food3DShape.MEAT_CUT,
            Color(0xFFEF5350), Color(0xFFC62828), Color(0xFF7F0000), Color(0xFFFFCDD2)
        ),
        listOf("lachs", "lachsfilet", "räucherlachs", "hering", "heringsfilet", "thunfisch", "forelle", "kabeljau", "fisch", "fischstäbchen", "garnelen", "shrimps") to Food3DVisualSpec(
            "fish_3d", Food3DShape.FISH_FILLET,
            Color(0xFFFFAB91), Color(0xFFFF7043), Color(0xFFD84315), Color(0xFFFFE0B2)
        ),

        // Brot, Backwaren & Pizza
        listOf("brötchen", "broetchen", "krüstchen", "kruestchen", "rosenbrötchen", "baguette", "croissant", "brezel", "rustipani") to Food3DVisualSpec(
            "bun_3d", Food3DShape.BUN_PASTRY,
            Color(0xFFFFE082), Color(0xFFD49A45), Color(0xFF8D5524), Color(0xFFFFF8E1)
        ),
        listOf("brot", "vollkornbrot", "toast", "kumpel", "roggen", "knäckebrot", "wrap", "tortilla") to Food3DVisualSpec(
            "bread_3d", Food3DShape.BREAD_LOAF,
            Color(0xFFD7A86E), Color(0xFFA66E38), Color(0xFF5D3A1A), Color(0xFFFFECB3)
        ),
        listOf("kuchen", "torte", "donauwelle", "muffin", "waffel", "gebäck", "backteig", "kipferl", "spekulatius", "cantuccini", "cookies", "keks", "churro") to Food3DVisualSpec(
            "pastry_3d", Food3DShape.BUN_PASTRY,
            Color(0xFFFFCC80), Color(0xFFC68B59), Color(0xFF6D4C41), Color(0xFFFFF3E0)
        ),
        listOf("pizza", "flammkuchen", "baguette") to Food3DVisualSpec(
            "pizza_3d", Food3DShape.CITRUS,
            Color(0xFFFFCC80), Color(0xFFE65100), Color(0xFFB71C1C), Color(0xFFFFEB3B)
        ),

        // Vorrat, Pasta, Reis, Konserven & Saucen
        listOf("nudeln", "spaghetti", "penne", "bandnudeln", "fusilli", "pasta", "tortellini", "lasagne") to Food3DVisualSpec(
            "pasta_3d", Food3DShape.PASTA_GRAIN,
            Color(0xFFFFF59D), Color(0xFFFBC02D), Color(0xFFF57F17), Color(0xFFFFFDE7)
        ),
        listOf("reis", "expressreis", "basmati", "risotto", "couscous", "bulgur", "quinoa", "linsen", "haferflocken", "müsli", "cornflakes", "mehl", "zucker", "speisestärke", "stärke", "backpulver") to Food3DVisualSpec(
            "grain_3d", Food3DShape.PASTA_GRAIN,
            Color(0xFFFFF8E1), Color(0xFFE0C097), Color(0xFFA1887F), Color(0xFFFFFFFF)
        ),
        listOf("dose", "konserve", "kidneybohnen", "bohnen", "mais", "gemüsemais", "erbsen", "kichererbsen", "gehackte tomaten", "apfelmus", "kompott", "suppe", "eintopf") to Food3DVisualSpec(
            "can_3d", Food3DShape.CAN_JAR,
            Color(0xFFECEFF1), Color(0xFFB0BEC5), Color(0xFF546E7A), Color(0xFFE53935)
        ),
        listOf("senf", "ketchup", "mayonnaise", "remoulade", "sauce", "soße", "pesto", "fix", "brotaufstrich", "marmelade", "konfitüre", "honig", "nutella", "aroma") to Food3DVisualSpec(
            "jar_3d", Food3DShape.CAN_JAR,
            Color(0xFFFFE082), Color(0xFFFFA000), Color(0xFFE65100), Color(0xFF37474F)
        ),
        listOf("öl", "olivenöl", "rapsöl", "sonnenblumenöl", "essig", "balsamico", "sirup") to Food3DVisualSpec(
            "oil_3d", Food3DShape.BOTTLE_DRINK,
            Color(0xFFFFF59D), Color(0xFFC0CA33), Color(0xFF827717), Color(0xFF33691E)
        ),

        // Getränke
        listOf("wasser", "mineralwasser", "waldquell", "sprudel") to Food3DVisualSpec(
            "water_3d", Food3DShape.BOTTLE_DRINK,
            Color(0xFFE1F5FE), Color(0xFF4FC3F7), Color(0xFF0277BD), Color(0xFF01579B)
        ),
        listOf("saft", "apfelsaft", "orangensaft", "multivitamin", "smoothie", "nektar", "limonade", "cola", "fanta", "sprite", "eistee", "energy") to Food3DVisualSpec(
            "juice_3d", Food3DShape.BOTTLE_DRINK,
            Color(0xFFFFCC80), Color(0xFFFB8C00), Color(0xFFE65100), Color(0xFF2E7D32)
        ),
        listOf("bier", "pils", "landbier", "zwickl", "radler", "urtyp", "weizen", "mönchshof", "astra", "lübzer") to Food3DVisualSpec(
            "beer_3d", Food3DShape.BOTTLE_DRINK,
            Color(0xFFFFCA28), Color(0xFF8D4E1F), Color(0xFF4E270B), Color(0xFFFFF8E1)
        ),
        listOf("wein", "rotwein", "weißwein", "grauburgunder", "weißburgunder", "müller-thurgau", "rheinhessen", "rebenschoppen", "sekt", "prosecco", "aperol", "white ice") to Food3DVisualSpec(
            "wine_3d", Food3DShape.BOTTLE_DRINK,
            Color(0xFFCE93D8), Color(0xFF8E24AA), Color(0xFF4A148C), Color(0xFFFFD54F)
        ),
        listOf("kaffee", "espresso", "cappuccino", "tee") to Food3DVisualSpec(
            "coffee_3d", Food3DShape.YOGHURT_CUP,
            Color(0xFFD7CCC8), Color(0xFF795548), Color(0xFF3E2723), Color(0xFFFFF8E1)
        ),

        // Süßwaren & Snacks
        listOf("schokolade", "rocher", "praline", "riegel", "bonbon", "fruchtgummi", "eis") to Food3DVisualSpec(
            "chocolate_3d", Food3DShape.SWEET_SNACK,
            Color(0xFFA1887F), Color(0xFF6D4C41), Color(0xFF3E2723), Color(0xFFFFD54F)
        ),
        listOf("stapelchips", "pringles") to Food3DVisualSpec(
            "stapelchips_3d", Food3DShape.CAN_JAR,
            Color(0xFFEF5350), Color(0xFFD32F2F), Color(0xFF8E0000), Color(0xFFFFCA28)
        ),
        listOf("erdnüsse", "erdnuesse", "cashew", "walnuss", "walnusskerne", "mandel", "nüsse", "royal nuts") to Food3DVisualSpec(
            "nuts_3d", Food3DShape.POTATO_ONION,
            Color(0xFFE6CE9A), Color(0xFFC68B59), Color(0xFF795548), Color(0xFFFFF8E1)
        ),
        listOf("chips", "popcorn", "flips", "cracker", "snack") to Food3DVisualSpec(
            "snack_3d", Food3DShape.SWEET_SNACK,
            Color(0xFFFFE082), Color(0xFFFFB300), Color(0xFFE65100), Color(0xFFD32F2F)
        ),

        // Tiernahrung & Haushalt
        listOf("katzenfutter", "hundefutter", "katzenstreu", "gourmet perle", "purina", "one indoor", "bifensis", "felix", "whiskas", "sheba", "perfect fit", "catsan", "tiernahrung") to Food3DVisualSpec(
            "pet_3d", Food3DShape.PET_BOWL,
            Color(0xFFF48FB1), Color(0xFFEC407A), Color(0xFFAD1457), Color(0xFFFFF176)
        ),
        listOf("waschmittel", "weichspüler", "kuschelweich", "spülmittel", "reiniger", "scheibenklar", "shampoo", "duschgel", "zahnpasta", "seife", "klopapier", "küchenrolle", "haushalt") to Food3DVisualSpec(
            "household_3d", Food3DShape.HOUSEHOLD_BOX,
            Color(0xFF80CBC4), Color(0xFF26A69A), Color(0xFF00695C), Color(0xFFE0F2F1)
        )
    )

    private val DEFAULT_3D_SPEC = Food3DVisualSpec(
        "general_food_3d", Food3DShape.ROUND_FRUIT,
        Color(0xFF80DEEA), Color(0xFF00ACC1), Color(0xFF006064), Color(0xFFA5D6A7)
    )

    /**
     * Ermittelt anhand von über 75 feingranularen Lebensmittel-Schlüsselwörtern (und Kategorie-Fallback)
     * die passende freigestellte 3D-/fotorealistische Produktgrafik-Spezifikation.
     */
    fun resolve3DVisualSpec(productName: String, category: String = ""): Food3DVisualSpec {
        val lower = productName.lowercase(Locale.GERMAN).trim()
        for ((keywords, spec) in KEYWORD_TO_3D_SPEC) {
            if (keywords.any { kw -> lower.contains(kw) }) {
                return spec
            }
        }
        val catLower = category.lowercase(Locale.GERMAN)
        return when {
            catLower.contains("milch") || catLower.contains("molkerei") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "milk_3d" }.second
            catLower.contains("obst") || catLower.contains("gemüse") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "apple_3d" }.second
            catLower.contains("fleisch") || catLower.contains("wurst") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "meat_3d" }.second
            catLower.contains("fisch") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "fish_3d" }.second
            catLower.contains("brot") || catLower.contains("back") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "bread_3d" }.second
            catLower.contains("getränk") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "water_3d" }.second
            catLower.contains("tier") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "pet_3d" }.second
            catLower.contains("haushalt") || catLower.contains("drogerie") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "household_3d" }.second
            catLower.contains("vorrat") || catLower.contains("konserv") -> KEYWORD_TO_3D_SPEC.first { it.second.id == "can_3d" }.second
            else -> DEFAULT_3D_SPEC
        }
    }

    @Composable
    fun rememberProduct3DPainter(productName: String, category: String = ""): Painter {
        val spec = remember(productName, category) {
            resolve3DVisualSpec(productName, category)
        }
        return remember(spec) { Product3DPainter(spec) }
    }

    /**
     * Extrahiert das bestimmende Haupt-Substantiv eines Produktnamens (z. B. "Bio Zitronensaft" -> "zitronensaft",
     * "Cocktail Rispentomaten" -> "rispentomaten").
     */
    fun extractPrimaryNoun(productQuery: String): String {
        val descriptorWords = setOf(
            "bio", "dmbio", "kbio", "klc", "classic", "beste", "wahl", "gut", "günstig", "guenstig",
            "feine", "welt", "favoriten", "favourites", "purland", "original", "frisch", "frische",
            "mild", "milde", "milder", "würzig", "wuerzig", "süß", "suess", "dunkel", "hell",
            "klein", "groß", "gross", "extra", "super", "premium", "vegan", "vegane", "ohne",
            "mit", "und", "art", "thüringer", "thueringer", "schwarzwälder", "schwarzwaelder"
        )
        val tokens = productQuery
            .lowercase(Locale.GERMAN)
            .split(Regex("""[^a-zäöüß]+"""))
            .filter { it.length >= 3 && it !in descriptorWords }

        if (tokens.isEmpty()) {
            return productQuery.lowercase(Locale.GERMAN).trim()
        }
        // Im Deutschen steht das Haupt-Substantiv (Grundwort) in der Regel rechts bzw. ist das längste Substantiv
        val longest = tokens.maxByOrNull { it.length } ?: tokens.last()
        val lastSubstantive = tokens.last()
        return if (lastSubstantive.length >= 4) lastSubstantive else longest
    }

    /**
     * Verschärfter Abgleich für Open-Food-Facts-Bilder:
     * 1. Das komplette Haupt-Substantiv (z. B. "zitronensaft", nicht nur "zitrone") muss exakt als Wort
     *    (oder exaktes Kompositum-Grundwort am Wortende) im Treffer-Namen enthalten sein.
     * 2. "Stapelchips" / "Pringles" darf NUR gematcht werden, wenn der Suchbegriff explizit "stapelchips" oder "pringles" enthält.
     * 3. Die Produktkategorie von Suchbegriff und OFF-Treffer muss zusammenpassen (keine Kollision wie Saft vs. Brotaufstrich/Curd).
     */
    fun isStrictOffImageMatch(searchQuery: String, candidateName: String?, candidateCategories: String = ""): Boolean {
        if (candidateName.isNullOrBlank() || searchQuery.isBlank()) return false
        val qLower = searchQuery.lowercase(Locale.GERMAN).trim()
        val cLower = candidateName.lowercase(Locale.GERMAN).trim()
        val catTagsLower = candidateCategories.lowercase(Locale.GERMAN)

        // Schutz vor falschem Stapelchips-Fallback
        val candidateIsStapelchips = cLower.contains("stapelchips") || cLower.contains("pringles")
        val queryIsStapelchips = qLower.contains("stapelchips") || qLower.contains("pringles")
        if (candidateIsStapelchips && !queryIsStapelchips) return false

        // Schutz vor bekannten Fehl-Zuordnungen (z. B. Zitronensaft -> Lemon Curd / Aufstrich / Kuchen / Bonbon / Spülmittel)
        if (qLower.contains("zitronensaft")) {
            val forbiddenForLemonJuice = listOf("curd", "aufstrich", "marmelade", "kuchen", "waffel", "bonbon", "tee", "limonade", "reiniger", "spülmittel")
            if (forbiddenForLemonJuice.any { cLower.contains(it) || catTagsLower.contains(it) }) return false
        }

        val primaryNoun = extractPrimaryNoun(qLower)
        if (primaryNoun.length < 3) return false

        val candidateTokens = cLower.split(Regex("""[^a-zäöüß]+""")).filter { it.isNotBlank() }

        val allowedVarietyPrefixes = listOf(
            "bio", "direkt", "frisch", "voll", "vollkorn", "speise", "salat", "cocktail",
            "rispen", "strauch", "cherry", "marken", "süßrahm", "suessrahm", "mild", "delikatess",
            "feinkost", "steinofen", "land", "bauern", "alpen", "berg", "weide", "freiland"
        )

        // Exakter Haupt-Substantiv-Check ("Zitronensaft" != "Zitrone" und "Zitrone" != "Zitronensaft"):
        val hasExactMainNoun = candidateTokens.any { token ->
            token == primaryNoun ||
                token == "${primaryNoun}e" ||
                token == "${primaryNoun}n" ||
                token == "${primaryNoun}s" ||
                (primaryNoun.endsWith("n") && primaryNoun.length >= 5 && token == primaryNoun.dropLast(1)) ||
                (primaryNoun.endsWith("s") && primaryNoun.length >= 5 && token == primaryNoun.dropLast(1)) ||
                (primaryNoun.length >= 5 && token.length > primaryNoun.length && token.endsWith(primaryNoun) &&
                    allowedVarietyPrefixes.any { pref -> token == "$pref$primaryNoun" })
        }
        if (!hasExactMainNoun) return false

        // FIX: Für generische Backwaren (z. B. "Dinkel Krüstchen", "Brötchen", "Weckli") kein lockeres Fuzzy-Matching erlauben,
        // damit niemals unpassende Fremdfotos (z. B. rosa Verpackungen) zugeordnet werden.
        if (isGenericBakeryItem(qLower)) {
            val normQ = qLower.replace(Regex("""[^a-z0-9äöüß]+"""), " ").trim()
            val normC = cLower.replace(Regex("""[^a-z0-9äöüß]+"""), " ").trim()
            if (normQ != normC && !normC.startsWith("$normQ ")) return false
        }

        // Kategorie-Kompatibilitäts-Prüfung
        val queryCat = CategoryDetector.detectCategory(qLower)
        val candidateCat = CategoryDetector.detectCategory("$cLower $catTagsLower")
        if (queryCat != FoodCategory.SONSTIGES && candidateCat != FoodCategory.SONSTIGES && queryCat != candidateCat) {
            // Erlaube nur eng verwandte Paare (z. B. Zitronensaft kann GETRAENKE oder VORRAT_KONSERVEN sein, aber niemals BROT_BACKWAREN oder HAUSHALT)
            val compatiblePair = (queryCat == FoodCategory.GETRAENKE && candidateCat == FoodCategory.VORRAT_KONSERVEN) ||
                (queryCat == FoodCategory.VORRAT_KONSERVEN && candidateCat == FoodCategory.GETRAENKE)
            if (!compatiblePair) return false
        }

        return true
    }

    /**
     * Sucht bevorzugt auf de.openfoodfacts.org nach einem echten Produktfoto und validiert den Produktnamen
     * strikt auf exaktes Haupt-Substantiv und passende Kategorie. Alle Abfragen sind mit try-catch auf Dispatchers.IO abgesichert.
     */
    // FIX: Unterstützt gezielten manuellen Refresh (forceRefresh) zum Umgehen und Ersetzen des lokalen Bild-Caches
    suspend fun resolveProductImageUrl(
        cleanName: String,
        barcode: String? = null,
        context: Context? = null,
        forceRefresh: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        try {
            val resolved = resolveOffProductDetails(cleanName, barcode, context, forceRefresh).imageUrl
            if (forceRefresh && context != null && !resolved.isNullOrBlank() && resolved.startsWith("http")) {
                val sanitizedQuery = ReceiptImportSanitizer.cleanReceiptText(cleanName).ifBlank { cleanName.trim() }
                val savedLocal = com.example.myapplication.data.LocalImageStorage.saveImagePermanently(
                    context = context,
                    imageUrl = resolved,
                    barcode = barcode,
                    name = sanitizedQuery,
                    forceReplace = true
                )
                // FIX: Bei fehlgeschlagenem Refresh niemals rohe Netz-URL zurückgeben, sondern gültige lokale Alt-URI erhalten
                savedLocal ?: com.example.myapplication.data.LocalImageStorage.getLocalImageUriIfPresent(context, barcode, sanitizedQuery)
            } else {
                resolved
            }
        } catch (_: Throwable) {
            null
        }
    }

    // FIX: Erkennt lose/generische Backwaren, für die ohne Barcode kein unscharfes OFF-Fremdbild geladen werden darf.
    private fun isGenericBakeryItem(name: String): Boolean {
        val lower = name.lowercase(Locale.GERMAN).trim()
        val genericBakeryTerms = listOf(
            "krüstchen", "kruestchen", "brötchen", "broetchen", "weckli",
            "semmel", "schrippe", "brezel", "croissant", "baguette", "laugen",
            "rusti", "kornspitz", "ciabatta", "schrippen"
        )
        return genericBakeryTerms.any { lower.contains(it) }
    }

    suspend fun resolveOffProductDetails(
        cleanName: String,
        barcode: String? = null,
        context: Context? = null,
        forceRefresh: Boolean = false
    ): ResolvedOffProduct = withContext(Dispatchers.IO) {
        try {
            val sanitizedQuery = ReceiptImportSanitizer.cleanReceiptText(cleanName).ifBlank { cleanName.trim() }
            val hasBarcode = !barcode.isNullOrBlank() && barcode.all { it.isDigit() } && barcode.length >= 8

            if (!forceRefresh && context != null) {
                val localDiskUri = com.example.myapplication.data.LocalImageStorage.getLocalImageUriIfPresent(context, barcode, sanitizedQuery)
                if (localDiskUri != null) {
                    return@withContext ResolvedOffProduct(validatedName = null, imageUrl = localDiskUri)
                }
            }

            // FIX: Ohne Barcode für generische/lose Backwaren (z. B. "Dinkel Krüstchen") kein OFF-Foto laden,
            // sondern das saubere lokale Kategorie-Icon / 3D-Symbol beibehalten.
            if (!hasBarcode && isGenericBakeryItem(sanitizedQuery)) {
                return@withContext ResolvedOffProduct(validatedName = null, imageUrl = null)
            }

            val cacheKey = "v3|${barcode.orEmpty()}|${sanitizedQuery.lowercase(Locale.GERMAN)}"

            if (forceRefresh) {
                imageCache.remove(cacheKey)
                negativeCache.remove(cacheKey)
            } else {
                imageCache[cacheKey]?.let { cachedUrl ->
                    return@withContext ResolvedOffProduct(validatedName = null, imageUrl = cachedUrl)
                }
                if (negativeCache.contains(cacheKey)) {
                    return@withContext ResolvedOffProduct(validatedName = null, imageUrl = null)
                }
            }

            // 1. Sequenzieller Barcode-Abruf über alle 4 Open-Facts-Datenbanken (FOOD -> NON_FOOD -> BEAUTY -> PET_FOOD)
            if (!barcode.isNullOrBlank() && barcode.all { it.isDigit() } && barcode.length >= 8) {
                val cleanCode = barcode.trim()
                val trace = mutableListOf<String>()
                for (source in com.example.myapplication.data.OpenFactsSource.entries) {
                    var conn: HttpURLConnection? = null
                    try {
                        val url = URL("${source.baseUrl}api/v0/product/$cleanCode.json")
                        conn = (url.openConnection() as HttpURLConnection).apply {
                            connectTimeout = 3500
                            readTimeout = 4500
                            requestMethod = "GET"
                            setRequestProperty("User-Agent", com.example.myapplication.data.OpenFoodFactsApi.USER_AGENT)
                        }
                        if (conn.responseCode == 200) {
                            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            val root = JsonParser.parseString(body).asJsonObject
                            if (root.get("status")?.asInt == 1 && root.has("product")) {
                                val prod = root.getAsJsonObject("product")
                                val pName = prod.optString("product_name_de")
                                    .ifBlank { prod.optString("product_name") }
                                    .ifBlank { prod.optString("generic_name_de") }
                                    .ifBlank { prod.optString("product_name_en") }
                                    .ifBlank { prod.optString("generic_name") }
                                    .ifBlank { prod.optString("brands") }
                                val img = prod.optString("image_front_small_url")
                                    .ifBlank { prod.optString("image_front_url") }
                                    .ifBlank { prod.optString("image_url") }
                                    .takeIf { it.startsWith("http") }
                                val brand = prod.optString("brands").takeIf { it.isNotBlank() }
                                val nutri = prod.optString("nutriscore_grade").takeIf { it.isNotBlank() }
                                val kcal = prod.getAsJsonObject("nutriments")?.optDouble("energy-kcal_100g")?.toInt()

                                trace.add("${source.type}=hit (${source.displayName})")
                                AppLogger.log(
                                    AppLogger.Level.INFO,
                                    AppLogger.Category.IMPORT,
                                    "[DB-Lookup] Bild-Resolver Barcode $cleanCode: ${trace.joinToString(", ")}"
                                )
                                if (img != null) imageCache[cacheKey] = img
                                return@withContext ResolvedOffProduct(
                                    validatedName = pName.takeIf { it.length >= 2 },
                                    imageUrl = img,
                                    brand = brand,
                                    nutriScore = nutri,
                                    kcal = kcal
                                )
                            } else {
                                trace.add("${source.type}=miss")
                            }
                        } else {
                            trace.add("${source.type}=miss")
                        }
                    } catch (e: Throwable) {
                        trace.add("${source.type}=err(${e.javaClass.simpleName})")
                    } finally {
                        try { conn?.disconnect() } catch (_: Throwable) {}
                    }
                }
                AppLogger.log(
                    AppLogger.Level.INFO,
                    AppLogger.Category.IMPORT,
                    "[DB-Lookup] Bild-Resolver Barcode $cleanCode: ${trace.joinToString(", ")}"
                )
            }

            if (sanitizedQuery.length < 2) {
                return@withContext ResolvedOffProduct(null, null)
            }

            // 2. Deutsche Volltextsuche bei de.openfoodfacts.org mit striktem Haupt-Substantiv- & Kategorie-Check
            var searchConn: HttpURLConnection? = null
            try {
                val encoded = URLEncoder.encode(sanitizedQuery, "UTF-8")
                val searchUrl = URL("https://de.openfoodfacts.org/cgi/search.pl?search_terms=$encoded&search_simple=1&action=process&json=1&page_size=5")
                searchConn = (searchUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 5000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", com.example.myapplication.data.OpenFoodFactsApi.USER_AGENT)
                }
                if (searchConn.responseCode == 200) {
                    val body = searchConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val root = JsonParser.parseString(body).asJsonObject
                    val productsArray = root.getAsJsonArray("products")
                    if (productsArray != null) {
                        for (elem in productsArray) {
                            if (!elem.isJsonObject) continue
                            val obj = elem.asJsonObject
                            val candidateName = obj.optString("product_name_de")
                                .ifBlank { obj.optString("product_name") }
                                .trim()
                            val candidateCategories = obj.optString("categories")
                            val imgUrl = obj.optString("image_front_small_url")
                                .ifBlank { obj.optString("image_front_url") }
                                .ifBlank { obj.optString("image_small_url") }
                                .trim()

                            if (imgUrl.startsWith("http") && isStrictOffImageMatch(sanitizedQuery, candidateName, candidateCategories)) {
                                imageCache[cacheKey] = imgUrl
                                val brand = obj.optString("brands").takeIf { it.isNotBlank() }
                                val nutri = obj.optString("nutriscore_grade").takeIf { it.isNotBlank() }
                                val kcal = obj.getAsJsonObject("nutriments")?.optDouble("energy-kcal_100g")?.toInt()
                                return@withContext ResolvedOffProduct(
                                    validatedName = candidateName.takeIf { it.length >= 3 },
                                    imageUrl = imgUrl,
                                    brand = brand,
                                    nutriScore = nutri,
                                    kcal = kcal
                                )
                            }
                        }
                    }
                    negativeCache.add(cacheKey)
                }
            } catch (_: Throwable) {
            } finally {
                try { searchConn?.disconnect() } catch (_: Throwable) {}
            }

            ResolvedOffProduct(validatedName = null, imageUrl = null)
        } catch (_: Throwable) {
            ResolvedOffProduct(validatedName = null, imageUrl = null)
        }
    }

    private fun com.google.gson.JsonObject.optString(key: String): String {
        val el = this.get(key) ?: return ""
        return if (el.isJsonPrimitive) el.asString.trim() else ""
    }

    private fun com.google.gson.JsonObject.optDouble(key: String): Double? {
        val el = this.get(key) ?: return null
        return try {
            if (el.isJsonPrimitive) el.asDouble else null
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Hochwertiger, freigestellter 3D-/Studio-Vektor-Painter mit Radial-Shading, Specular-Highlights und Tiefenwirkung.
 */
class Product3DPainter(private val spec: Food3DVisualSpec) : Painter() {

    override val intrinsicSize: Size = Size(128f, 128f)

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return

        val bodyBrush = Brush.radialGradient(
            colors = listOf(spec.primaryLight, spec.primaryMid, spec.primaryDark),
            center = Offset(w * 0.36f, h * 0.32f),
            radius = (minOf(w, h) * 0.62f).coerceAtLeast(1f)
        )
        val highlightBrush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.62f), Color.Transparent),
            center = Offset(w * 0.35f, h * 0.28f),
            radius = (minOf(w, h) * 0.25f).coerceAtLeast(1f)
        )

        when (spec.shape) {
            Food3DShape.ROUND_FRUIT, Food3DShape.TOMATO -> {
                val r = minOf(w, h) * 0.38f
                val center = Offset(w * 0.50f, h * 0.55f)
                drawCircle(brush = bodyBrush, radius = r, center = center)
                drawCircle(brush = highlightBrush, radius = r * 0.72f, center = Offset(w * 0.39f, h * 0.43f))
                // Stiel & 3D-Blatt
                val leafPath = Path().apply {
                    moveTo(w * 0.50f, h * 0.20f)
                    cubicTo(w * 0.64f, h * 0.08f, w * 0.76f, h * 0.18f, w * 0.54f, h * 0.25f)
                    close()
                }
                drawPath(leafPath, spec.accentColor)
                drawLine(Color(0xFF5D4037), Offset(w * 0.50f, h * 0.26f), Offset(w * 0.49f, h * 0.14f), strokeWidth = w * 0.045f)
            }

            Food3DShape.CITRUS -> {
                val r = minOf(w, h) * 0.39f
                val center = Offset(w * 0.50f, h * 0.53f)
                drawCircle(brush = bodyBrush, radius = r, center = center)
                drawCircle(color = Color.White.copy(alpha = 0.28f), radius = r * 0.80f, center = center, style = Stroke(width = w * 0.03f))
                drawCircle(brush = highlightBrush, radius = r * 0.68f, center = Offset(w * 0.38f, h * 0.40f))
            }

            Food3DShape.BERRY -> {
                val r = minOf(w, h) * 0.21f
                val positions = listOf(
                    Offset(w * 0.38f, h * 0.50f),
                    Offset(w * 0.62f, h * 0.50f),
                    Offset(w * 0.50f, h * 0.66f)
                )
                positions.forEach { pos ->
                    val bBrush = Brush.radialGradient(
                        listOf(spec.primaryLight, spec.primaryMid, spec.primaryDark),
                        center = Offset(pos.x - r * 0.3f, pos.y - r * 0.3f),
                        radius = (r * 1.4f).coerceAtLeast(1f)
                    )
                    drawCircle(bBrush, radius = r, center = pos)
                    drawCircle(Color.White.copy(alpha = 0.45f), radius = r * 0.28f, center = Offset(pos.x - r * 0.32f, pos.y - r * 0.32f))
                }
                val crown = Path().apply {
                    moveTo(w * 0.36f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.18f)
                    lineTo(w * 0.64f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.34f)
                    close()
                }
                drawPath(crown, spec.accentColor)
            }

            Food3DShape.BANANA -> {
                val path = Path().apply {
                    moveTo(w * 0.20f, h * 0.68f)
                    cubicTo(w * 0.32f, h * 0.88f, w * 0.78f, h * 0.78f, w * 0.84f, h * 0.24f)
                    cubicTo(w * 0.74f, h * 0.22f, w * 0.62f, h * 0.58f, w * 0.20f, h * 0.56f)
                    close()
                }
                drawPath(path, brush = bodyBrush)
                drawCircle(spec.accentColor, radius = w * 0.035f, center = Offset(w * 0.82f, h * 0.23f))
            }

            Food3DShape.ELONGATED_VEG, Food3DShape.CARROT -> {
                val path = Path().apply {
                    moveTo(w * 0.22f, h * 0.74f)
                    cubicTo(w * 0.16f, h * 0.66f, w * 0.58f, h * 0.18f, w * 0.76f, h * 0.24f)
                    cubicTo(w * 0.86f, h * 0.30f, w * 0.38f, h * 0.86f, w * 0.22f, h * 0.74f)
                    close()
                }
                drawPath(path, brush = bodyBrush)
                if (spec.shape == Food3DShape.CARROT) {
                    drawCircle(spec.accentColor, radius = w * 0.09f, center = Offset(w * 0.79f, h * 0.21f))
                }
            }

            Food3DShape.POTATO_ONION -> {
                drawOval(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.16f, h * 0.26f),
                    size = Size(w * 0.68f, h * 0.54f)
                )
                drawOval(
                    brush = highlightBrush,
                    topLeft = Offset(w * 0.24f, h * 0.31f),
                    size = Size(w * 0.34f, h * 0.22f)
                )
            }

            Food3DShape.LEAFY_VEG -> {
                val centers = listOf(
                    Offset(w * 0.38f, h * 0.54f),
                    Offset(w * 0.62f, h * 0.54f),
                    Offset(w * 0.50f, h * 0.38f),
                    Offset(w * 0.50f, h * 0.60f)
                )
                centers.forEachIndexed { idx, c ->
                    val r = minOf(w, h) * (if (idx == 3) 0.25f else 0.22f)
                    drawCircle(brush = bodyBrush, radius = r, center = c)
                }
                drawCircle(brush = highlightBrush, radius = minOf(w, h) * 0.22f, center = Offset(w * 0.44f, h * 0.36f))
            }

            Food3DShape.MILK_CARTON, Food3DShape.HOUSEHOLD_BOX -> {
                // 3D-Giebelkarton
                val roof = Path().apply {
                    moveTo(w * 0.26f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.13f)
                    lineTo(w * 0.74f, h * 0.28f)
                    close()
                }
                drawPath(roof, spec.primaryMid)
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(spec.primaryLight, spec.primaryMid)),
                    topLeft = Offset(w * 0.25f, h * 0.26f),
                    size = Size(w * 0.50f, h * 0.60f),
                    cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
                )
                // Farbige Banderole
                drawRoundRect(
                    color = spec.accentColor,
                    topLeft = Offset(w * 0.25f, h * 0.46f),
                    size = Size(w * 0.50f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
                )
                drawCircle(spec.primaryDark, radius = w * 0.055f, center = Offset(w * 0.61f, h * 0.21f))
            }

            Food3DShape.BUTTER_BLOCK -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.16f, h * 0.34f),
                    size = Size(w * 0.68f, h * 0.40f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.45f),
                    topLeft = Offset(w * 0.22f, h * 0.39f),
                    size = Size(w * 0.56f, h * 0.10f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                )
            }

            Food3DShape.CHEESE_WEDGE -> {
                val wedge = Path().apply {
                    moveTo(w * 0.16f, h * 0.68f)
                    lineTo(w * 0.84f, h * 0.68f)
                    lineTo(w * 0.84f, h * 0.36f)
                    lineTo(w * 0.32f, h * 0.24f)
                    close()
                }
                drawPath(wedge, brush = bodyBrush)
                drawCircle(spec.accentColor.copy(alpha = 0.55f), radius = w * 0.065f, center = Offset(w * 0.46f, h * 0.54f))
                drawCircle(spec.accentColor.copy(alpha = 0.55f), radius = w * 0.045f, center = Offset(w * 0.68f, h * 0.50f))
                drawCircle(spec.accentColor.copy(alpha = 0.55f), radius = w * 0.038f, center = Offset(w * 0.58f, h * 0.61f))
            }

            Food3DShape.YOGHURT_CUP -> {
                val cup = Path().apply {
                    moveTo(w * 0.24f, h * 0.30f)
                    lineTo(w * 0.76f, h * 0.30f)
                    lineTo(w * 0.68f, h * 0.82f)
                    lineTo(w * 0.32f, h * 0.82f)
                    close()
                }
                drawPath(cup, brush = bodyBrush)
                // Deckel
                drawRoundRect(
                    color = spec.accentColor,
                    topLeft = Offset(w * 0.20f, h * 0.23f),
                    size = Size(w * 0.60f, h * 0.09f),
                    cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
                )
                drawRoundRect(
                    color = spec.accentColor.copy(alpha = 0.75f),
                    topLeft = Offset(w * 0.30f, h * 0.48f),
                    size = Size(w * 0.40f, h * 0.14f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                )
            }

            Food3DShape.EGG -> {
                drawOval(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.25f, h * 0.16f),
                    size = Size(w * 0.50f, h * 0.68f)
                )
                drawOval(
                    brush = highlightBrush,
                    topLeft = Offset(w * 0.32f, h * 0.24f),
                    size = Size(w * 0.22f, h * 0.28f)
                )
            }

            Food3DShape.MEAT_CUT, Food3DShape.FISH_FILLET -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.16f, h * 0.30f),
                    size = Size(w * 0.68f, h * 0.44f),
                    cornerRadius = CornerRadius(w * 0.20f, w * 0.20f)
                )
                // Marmorierungs-Streifen
                drawLine(
                    color = spec.accentColor.copy(alpha = 0.70f),
                    start = Offset(w * 0.28f, h * 0.42f),
                    end = Offset(w * 0.66f, h * 0.60f),
                    strokeWidth = w * 0.035f
                )
                drawLine(
                    color = spec.accentColor.copy(alpha = 0.55f),
                    start = Offset(w * 0.42f, h * 0.36f),
                    end = Offset(w * 0.74f, h * 0.52f),
                    strokeWidth = w * 0.028f
                )
            }

            Food3DShape.SAUSAGE -> {
                val sausagePath = Path().apply {
                    moveTo(w * 0.18f, h * 0.62f)
                    cubicTo(w * 0.24f, h * 0.80f, w * 0.76f, h * 0.78f, w * 0.82f, h * 0.36f)
                    cubicTo(w * 0.72f, h * 0.26f, w * 0.34f, h * 0.54f, w * 0.18f, h * 0.46f)
                    close()
                }
                drawPath(sausagePath, brush = bodyBrush)
                // Grillstreifen
                drawLine(spec.primaryDark, Offset(w * 0.40f, h * 0.50f), Offset(w * 0.44f, h * 0.66f), strokeWidth = w * 0.03f)
                drawLine(spec.primaryDark, Offset(w * 0.56f, h * 0.46f), Offset(w * 0.60f, h * 0.63f), strokeWidth = w * 0.03f)
            }

            Food3DShape.BREAD_LOAF, Food3DShape.BUN_PASTRY -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.15f, h * 0.30f),
                    size = Size(w * 0.70f, h * 0.46f),
                    cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
                )
                // Bäcker-Einschnitte auf der Kruste
                drawLine(spec.accentColor.copy(alpha = 0.75f), Offset(w * 0.34f, h * 0.38f), Offset(w * 0.42f, h * 0.56f), strokeWidth = w * 0.032f)
                drawLine(spec.accentColor.copy(alpha = 0.75f), Offset(w * 0.50f, h * 0.38f), Offset(w * 0.58f, h * 0.56f), strokeWidth = w * 0.032f)
                drawLine(spec.accentColor.copy(alpha = 0.75f), Offset(w * 0.64f, h * 0.40f), Offset(w * 0.70f, h * 0.54f), strokeWidth = w * 0.028f)
            }

            Food3DShape.PASTA_GRAIN, Food3DShape.SWEET_SNACK -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.22f, h * 0.20f),
                    size = Size(w * 0.56f, h * 0.64f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
                )
                // Sichtfenster / Label
                drawRoundRect(
                    color = spec.accentColor.copy(alpha = 0.80f),
                    topLeft = Offset(w * 0.30f, h * 0.40f),
                    size = Size(w * 0.40f, h * 0.22f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                )
            }

            Food3DShape.CAN_JAR -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.24f, h * 0.24f),
                    size = Size(w * 0.52f, h * 0.60f),
                    cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
                )
                // Deckel
                drawRoundRect(
                    color = spec.accentColor,
                    topLeft = Offset(w * 0.26f, h * 0.17f),
                    size = Size(w * 0.48f, h * 0.09f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                )
                // Etikett
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.82f),
                    topLeft = Offset(w * 0.26f, h * 0.43f),
                    size = Size(w * 0.48f, h * 0.22f),
                    cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
                )
            }

            Food3DShape.BOTTLE_DRINK -> {
                // Flaschenhals
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.41f, h * 0.14f),
                    size = Size(w * 0.18f, h * 0.22f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                // Verschluss
                drawRoundRect(
                    color = spec.accentColor,
                    topLeft = Offset(w * 0.40f, h * 0.10f),
                    size = Size(w * 0.20f, h * 0.07f),
                    cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
                )
                // Flaschenkörper
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.30f, h * 0.32f),
                    size = Size(w * 0.40f, h * 0.56f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
                )
                // Etikett
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.78f),
                    topLeft = Offset(w * 0.32f, h * 0.50f),
                    size = Size(w * 0.36f, h * 0.18f),
                    cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
                )
            }

            Food3DShape.PET_BOWL -> {
                val bowl = Path().apply {
                    moveTo(w * 0.18f, h * 0.48f)
                    lineTo(w * 0.82f, h * 0.48f)
                    lineTo(w * 0.90f, h * 0.76f)
                    lineTo(w * 0.10f, h * 0.76f)
                    close()
                }
                drawPath(bowl, brush = bodyBrush)
                drawOval(
                    color = spec.primaryDark,
                    topLeft = Offset(w * 0.22f, h * 0.42f),
                    size = Size(w * 0.56f, h * 0.14f)
                )
                drawCircle(spec.accentColor, radius = w * 0.06f, center = Offset(w * 0.50f, h * 0.63f))
            }
        }
    }
}

/**
 * Freigestellter 3D-Produkt-Container ohne harte weiße Rahmen mit weichem 3D-Kontaktschatten
 * und dezentem CircularProgressIndicator beim Nachladen.
 */
@Composable
fun FreestandingProduct3DImage(
    imageUrl: String?,
    productName: String,
    category: String = "",
    isBackgroundFetching: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    var isCoilLoading by remember(imageUrl) { mutableStateOf(false) }
    var imageLoadFailed by remember(imageUrl) { mutableStateOf(false) }

    val clickMod = if (onClick != null) {
        Modifier.clickable { onClick() }
    } else {
        Modifier
    }

    val lowerHint = remember(productName, category) { "${category.lowercase()} ${productName.lowercase()}" }
    val categoryIcon = remember(lowerHint) {
        when {
            listOf("milch", "käse", "joghurt", "butter", "quark", "ei", "sahne", "molkerei").any { lowerHint.contains(it) } ->
                androidx.compose.material.icons.Icons.Outlined.Egg
            listOf("obst", "gemüse", "apfel", "salat", "tomate", "gurke", "beeren", "banane", "bio").any { lowerHint.contains(it) } ->
                androidx.compose.material.icons.Icons.Outlined.Eco
            listOf("getränk", "wasser", "saft", "cola", "bier", "wein", "kaffee", "tee", "drink").any { lowerHint.contains(it) } ->
                androidx.compose.material.icons.Icons.Outlined.LocalDrink
            listOf("brot", "brötchen", "back", "kuchen", "toast", "croissant", "mehl").any { lowerHint.contains(it) } ->
                androidx.compose.material.icons.Icons.Outlined.BakeryDining
            listOf("tiefkühl", "eis", "tk", "pizza", "gefrier").any { lowerHint.contains(it) } ->
                androidx.compose.material.icons.Icons.Outlined.AcUnit
            listOf("fleisch", "wurst", "hähnchen", "fisch", "schnitzel", "bratwurst", "rinder", "lachs").any { lowerHint.contains(it) } ->
                androidx.compose.material.icons.Icons.Outlined.Restaurant
            else ->
                androidx.compose.material.icons.Icons.Outlined.Kitchen
        }
    }

    val hasValidUrl = !imageUrl.isNullOrBlank() && !imageLoadFailed

    Box(
        modifier = modifier
            .then(clickMod)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        if (hasValidUrl) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(imageUrl)
                    .crossfade(true)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = productName,
                onLoading = { isCoilLoading = true },
                onSuccess = {
                    isCoilLoading = false
                    imageLoadFailed = false
                },
                onError = {
                    isCoilLoading = false
                    imageLoadFailed = true
                },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (!hasValidUrl || isCoilLoading) {
            androidx.compose.material3.Icon(
                imageVector = categoryIcon,
                contentDescription = productName,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                modifier = Modifier.size(24.dp)
            )
        }

        if (isCoilLoading || (isBackgroundFetching && imageUrl.isNullOrBlank())) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(14.dp)
                    .padding(1.dp),
                strokeWidth = 1.6.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Animierter Shimmer- und Fortschrittsindikator während der 8-Stufen-Hintergrund-Erkennung.
 */
@Composable
fun RecognitionShimmerBanner(
    statusText: String = "8-Stufen-Artikelerkennung & Bildabgleich läuft...",
    progress: Float? = null,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "recognition_shimmer")
    val shimmerShift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        start = Offset(shimmerShift, 0f),
        end = Offset(shimmerShift + 260f, 120f)
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(8.dp))
            // Shimmer-Skeleton-Zeilen für visuelles Feedback
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(shimmerBrush)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(shimmerBrush)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                }
            }
            if (progress != null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
