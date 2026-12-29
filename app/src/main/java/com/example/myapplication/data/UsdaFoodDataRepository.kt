package com.example.myapplication.data

import androidx.annotation.Keep
import com.example.myapplication.AppLogger
import com.example.myapplication.BuildConfig
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.
@Keep
private data class UsdaSearchResponse(
    val foods: List<UsdaFoodItem>? = null
)

@Keep
private data class UsdaFoodItem(
    val fdcId: Long? = null,
    val description: String? = null,
    val gtinUpc: String? = null,
    val brandOwner: String? = null,
    val brandName: String? = null,
    val foodCategory: String? = null,
    val ingredients: String? = null,
    val foodNutrients: List<UsdaFoodNutrient>? = null
)

@Keep
private data class UsdaFoodNutrient(
    val nutrientId: Int? = null,
    val nutrientName: String? = null,
    val unitName: String? = null,
    val value: Double? = null
)

open class UsdaFoodDataRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson(),
    private val apiKey: String = BuildConfig.USDA_API_KEY.ifBlank { "DEMO_KEY" }
) {
    companion object {
        const val SOURCE_NAME = "USDA FoodData Central"
        const val SOURCE_TYPE = "FOOD"
        private const val SEARCH_ENDPOINT = "https://api.nal.usda.gov/fdc/v1/foods/search"
        private const val NUTRIENT_ENERGY_ID = 1008
        private const val NUTRIENT_PROTEIN_ID = 1003
        private const val NUTRIENT_FAT_ID = 1004
        private const val NUTRIENT_CARBS_ID = 1005
        private const val NUTRIENT_SUGARS_ID = 2000
        private const val NUTRIENT_SUGARS_ALT_ID = 1063
        private const val NUTRIENT_SAT_FAT_ID = 1258
        private const val NUTRIENT_SODIUM_ID = 1093

        // Häufige deutsche Grundlebensmittel auf englische USDA-Suchbegriffe abbilden
        private val GERMAN_TO_USDA_STAPLE_MAP = mapOf(
            "apfel" to "apple raw",
            "äpfel" to "apple raw",
            "aepfel" to "apple raw",
            "banane" to "banana raw",
            "bananen" to "banana raw",
            "birne" to "pear raw",
            "birnen" to "pear raw",
            "erdbeeren" to "strawberries raw",
            "blaubeeren" to "blueberries raw",
            "heidelbeeren" to "blueberries raw",
            "himbeeren" to "raspberries raw",
            "trauben" to "grapes raw",
            "weintrauben" to "grapes raw",
            "zitrone" to "lemon raw",
            "orange" to "orange raw",
            "mandarine" to "mandarin raw",
            "brokkoli" to "broccoli raw",
            "blumenkohl" to "cauliflower raw",
            "karotte" to "carrot raw",
            "karotten" to "carrot raw",
            "möhre" to "carrot raw",
            "möhren" to "carrot raw",
            "kartoffel" to "potato raw",
            "kartoffeln" to "potato raw",
            "süßkartoffel" to "sweet potato raw",
            "suesskartoffel" to "sweet potato raw",
            "tomate" to "tomato raw",
            "tomaten" to "tomato raw",
            "gurke" to "cucumber raw",
            "paprika" to "bell pepper raw",
            "zwiebel" to "onion raw",
            "zwiebeln" to "onion raw",
            "knoblauch" to "garlic raw",
            "spinat" to "spinach raw",
            "zucchini" to "zucchini raw",
            "aubergine" to "eggplant raw",
            "champignons" to "mushrooms raw",
            "pilze" to "mushrooms raw",
            "reis" to "rice white raw",
            "vollkornreis" to "rice brown raw",
            "haferflocken" to "oats raw",
            "mehl" to "wheat flour",
            "weizenmehl" to "wheat flour",
            "linsen" to "lentils raw",
            "rote linsen" to "red lentils raw",
            "kichererbsen" to "chickpeas raw",
            "bohnen" to "beans raw",
            "leinsamen" to "flaxseed",
            "chiasamen" to "chia seeds",
            "walnüsse" to "walnuts",
            "mandeln" to "almonds",
            "haselnüsse" to "hazelnuts",
            "ei" to "egg whole raw",
            "eier" to "egg whole raw",
            "milch" to "milk whole",
            "butter" to "butter",
            "quark" to "quark cheese",
            "hähnchen" to "chicken breast raw",
            "hähnchenbrust" to "chicken breast raw",
            "haehnchenbrust" to "chicken breast raw",
            "putenbrust" to "turkey breast raw",
            "rindfleisch" to "beef raw",
            "rinderhack" to "ground beef raw",
            "hackfleisch" to "ground beef raw",
            "schweinefleisch" to "pork raw",
            "lachs" to "salmon raw",
            "thunfisch" to "tuna raw",
            "kabeljau" to "cod raw"
        )
    }

    /**
     * Sucht unverpackte Grundlebensmittel in der offenen USDA FoodData Central Datenbank.
     * Gibt bei Fehlern oder ungültiger Antwort sicher eine leere Liste zurück und protokolliert über AppLogger.
     */
    open suspend fun searchFoods(query: String, pageSize: Int = 10): List<ProductData> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return@withContext emptyList()

        val normalizedKey = cleanQuery.lowercase(Locale.ROOT)
        val effectiveQuery = GERMAN_TO_USDA_STAPLE_MAP[normalizedKey] ?: cleanQuery

        val primaryResults = executeUsdaQuery(effectiveQuery, pageSize, preferUnpackagedDataTypes = true)
        val results = if (primaryResults.isNotEmpty()) {
            primaryResults
        } else {
            executeUsdaQuery(effectiveQuery, pageSize, preferUnpackagedDataTypes = false)
        }

        AppLogger.log(
            AppLogger.Level.INFO,
            AppLogger.Category.IMPORT,
            "[DB-Lookup] USDA FoodData Central Anfrage '$cleanQuery' (Query='$effectiveQuery', Key=${if (apiKey == "DEMO_KEY") "DEMO_KEY" else "custom"}): ${results.size} Treffer"
        )
        results
    }

    // FIX: Barcode-/GTIN-Fallback über USDA FoodData Central für unvollständige oder fehlende Open-Facts-Treffer.
    open suspend fun findByBarcode(barcode: String): ProductData? = withContext(Dispatchers.IO) {
        val clean = barcode.trim()
        if (clean.length < 6 || !clean.all { it.isDigit() }) return@withContext null
        return@withContext try {
            val url = SEARCH_ENDPOINT.toHttpUrl().newBuilder()
                .addQueryParameter("api_key", apiKey)
                .addQueryParameter("query", clean)
                .addQueryParameter("pageSize", "5")
                .build()

            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", OpenFoodFactsApi.USER_AGENT)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body.string()
                val parsed = gson.fromJson(body, UsdaSearchResponse::class.java)
                val foods = parsed?.foods.orEmpty()
                val normalizedTarget = clean.trimStart('0')
                val matched = foods.firstOrNull { item ->
                    val gtin = item.gtinUpc?.trim()
                    !gtin.isNullOrBlank() && (gtin == clean || gtin.trimStart('0') == normalizedTarget)
                }
                matched?.let(::mapFoodToProductData)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.log(
                AppLogger.Level.WARN,
                AppLogger.Category.IMPORT,
                "[DB-Lookup] USDA-Barcode-Abfrage fehlgeschlagen: ${e.javaClass.simpleName}"
            )
            null
        }
    }

    private fun executeUsdaQuery(
        effectiveQuery: String,
        pageSize: Int,
        preferUnpackagedDataTypes: Boolean
    ): List<ProductData> {
        return try {
            val urlBuilder = SEARCH_ENDPOINT.toHttpUrl().newBuilder()
                .addQueryParameter("api_key", apiKey)
                .addQueryParameter("query", effectiveQuery)
                .addQueryParameter("pageSize", pageSize.coerceIn(1, 25).toString())
            if (preferUnpackagedDataTypes) {
                urlBuilder.addQueryParameter("dataType", "Foundation,SR Legacy")
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .get()
                .header("User-Agent", OpenFoodFactsApi.USER_AGENT)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    AppLogger.log(
                        AppLogger.Level.WARN,
                        AppLogger.Category.IMPORT,
                        "[DB-Lookup] USDA-Suche HTTP-Status ${response.code}"
                    )
                    return emptyList()
                }
                val body = response.body.string()
                val parsed = gson.fromJson(body, UsdaSearchResponse::class.java)
                val foods = parsed?.foods ?: return emptyList()
                foods.mapNotNull { item -> mapFoodToProductData(item) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.log(
                AppLogger.Level.WARN,
                AppLogger.Category.IMPORT,
                "[DB-Lookup] USDA-Suche fehlgeschlagen: ${e.javaClass.simpleName}"
            )
            emptyList()
        }
    }

    private fun mapFoodToProductData(item: UsdaFoodItem): ProductData? {
        val name = item.description?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val nutrition = mapNutrients(item.foodNutrients)
        val brand = item.brandName?.trim()?.takeIf { it.isNotBlank() }
            ?: item.brandOwner?.trim()?.takeIf { it.isNotBlank() }
        val category = item.foodCategory?.trim()?.takeIf { it.isNotBlank() } ?: "Lebensmittel"

        return ProductData(
            code = item.fdcId?.let { "usda:$it" },
            productName = name,
            marke = brand,
            categories = category,
            ingredientsText = item.ingredients?.trim()?.takeIf { it.isNotBlank() },
            nutriments = NutrimentsData(
                kcal100g = nutrition.caloriesKcal,
                proteins100g = nutrition.proteins,
                fat100g = nutrition.fat,
                saturatedFat100g = nutrition.saturatedFat,
                carbohydrates100g = nutrition.carbohydrates,
                sugars100g = nutrition.sugars,
                salt100g = nutrition.salt
            ),
            sourceName = SOURCE_NAME,
            sourceType = SOURCE_TYPE
        )
    }

    private fun mapNutrients(nutrients: List<UsdaFoodNutrient>?): ParsedNutrition {
        if (nutrients.isNullOrEmpty()) {
            return ParsedNutrition(sourceName = SOURCE_NAME, sourceType = SOURCE_TYPE)
        }

        val energyNutrient = nutrients.firstOrNull { it.nutrientId == NUTRIENT_ENERGY_ID }
            ?: nutrients.firstOrNull { it.nutrientName?.equals("Energy", ignoreCase = true) == true }
        val kcal = energyNutrient?.value?.let { raw ->
            val unit = energyNutrient.unitName?.uppercase(Locale.ROOT)
            when (unit) {
                "KJ" -> raw / 4.184
                else -> raw
            }
        }

        val protein = nutrients.firstOrNull { it.nutrientId == NUTRIENT_PROTEIN_ID }?.value
            ?: nutrients.firstOrNull { it.nutrientName?.equals("Protein", ignoreCase = true) == true }?.value

        val fat = nutrients.firstOrNull { it.nutrientId == NUTRIENT_FAT_ID }?.value
            ?: nutrients.firstOrNull { it.nutrientName?.contains("Total lipid", ignoreCase = true) == true }?.value

        val saturatedFat = nutrients.firstOrNull { it.nutrientId == NUTRIENT_SAT_FAT_ID }?.value
            ?: nutrients.firstOrNull { it.nutrientName?.contains("Fatty acids, total saturated", ignoreCase = true) == true }?.value

        val carbs = nutrients.firstOrNull { it.nutrientId == NUTRIENT_CARBS_ID }?.value
            ?: nutrients.firstOrNull { it.nutrientName?.contains("Carbohydrate", ignoreCase = true) == true }?.value

        val sugars = nutrients.firstOrNull {
            it.nutrientId == NUTRIENT_SUGARS_ID || it.nutrientId == NUTRIENT_SUGARS_ALT_ID
        }?.value ?: nutrients.firstOrNull { it.nutrientName?.contains("Sugars, total", ignoreCase = true) == true }?.value

        val sodiumNutrient = nutrients.firstOrNull { it.nutrientId == NUTRIENT_SODIUM_ID }
            ?: nutrients.firstOrNull { it.nutrientName?.equals("Sodium, Na", ignoreCase = true) == true }
        val salt = sodiumNutrient?.value?.let { rawSodium ->
            val unit = sodiumNutrient.unitName?.uppercase(Locale.ROOT)
            val sodiumGrams = if (unit == "G") rawSodium else rawSodium / 1000.0
            sodiumGrams * 2.5
        }

        return ParsedNutrition(
            caloriesKcal = kcal,
            fat = fat,
            saturatedFat = saturatedFat,
            carbohydrates = carbs,
            sugars = sugars,
            proteins = protein,
            salt = salt,
            sourceName = SOURCE_NAME,
            sourceType = SOURCE_TYPE
        )
    }
}
