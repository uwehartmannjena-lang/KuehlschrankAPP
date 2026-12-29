package com.example.myapplication.data

import com.example.myapplication.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale

// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.
class OpenFoodFactsRepository(
    private val api: OpenFoodFactsApi = OpenFoodFactsApi.create(),
    private val usdaFoodDataRepository: UsdaFoodDataRepository? = UsdaFoodDataRepository()
) {
    companion object {
        private const val PER_SOURCE_TIMEOUT_MS = 6_000L
        private val FALLBACK_SOURCES = listOf(
            OpenFactsSource.FOOD,
            OpenFactsSource.NON_FOOD,
            OpenFactsSource.BEAUTY,
            OpenFactsSource.PET_FOOD
        )
    }

    suspend fun searchProducts(query: String): List<ProductData> = withContext(Dispatchers.IO) {
        try {
            val cleanQuery = query.trim()
            if (cleanQuery.length < 2) return@withContext emptyList()
            val queryTokens = cleanQuery
                .lowercase(Locale.ROOT)
                .split(Regex("[\\s,\\-/().]+"))
                .filter { it.length >= 2 }

            val response = api.searchProduktByName(cleanQuery)
            response.products
                ?.mapNotNull { product ->
                    val displayName = product.resolvedDisplayName() ?: return@mapNotNull null
                    val haystack = buildString {
                        append(displayName.lowercase(Locale.ROOT))
                        product.marke?.let { append(' ').append(it.lowercase(Locale.ROOT)) }
                        product.categories?.let { append(' ').append(it.lowercase(Locale.ROOT)) }
                    }
                    val isRelevant = queryTokens.isEmpty() || queryTokens.any { token -> haystack.contains(token) }
                    if (!isRelevant) return@mapNotNull null

                    product.copy(
                        productName = displayName,
                        ingredientsText = product.resolvedIngredientsText(),
                        sourceName = product.sourceName ?: OpenFactsSource.FOOD.displayName,
                        sourceType = product.sourceType ?: OpenFactsSource.FOOD.type
                    )
                }
                ?: emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.log(
                AppLogger.Level.WARN,
                AppLogger.Category.IMPORT,
                "[DB-Lookup] OpenFoodFacts-Suche fehlgeschlagen: ${e.javaClass.simpleName}"
            )
            emptyList()
        }
    }

    // FIX: Fehlende Felder (Name, Bild, Marke, Nährwerte, Inhaltsstoffe) über mehrere Teil-Treffer hinweg zusammenführen.
    private fun mergeProductData(
        existing: ProductData?,
        candidate: ProductData,
        sourceName: String,
        sourceType: String
    ): ProductData {
        val existingRealName = existing?.resolvedProductNameOnly()
        val candidateRealName = candidate.resolvedProductNameOnly()
        val chosenName = existingRealName ?: candidateRealName
        val nameCameFromCandidate = existingRealName == null && candidateRealName != null

        val mergedNutriments = when {
            existing?.nutriments == null -> candidate.nutriments
            candidate.nutriments == null -> existing.nutriments
            else -> NutrimentsData(
                kcal100g = existing.nutriments.kcal100g ?: candidate.nutriments.kcal100g,
                kcalServing = existing.nutriments.kcalServing ?: candidate.nutriments.kcalServing,
                proteins100g = existing.nutriments.proteins100g ?: candidate.nutriments.proteins100g,
                sugars100g = existing.nutriments.sugars100g ?: candidate.nutriments.sugars100g,
                salt100g = existing.nutriments.salt100g ?: candidate.nutriments.salt100g,
                fat100g = existing.nutriments.fat100g ?: candidate.nutriments.fat100g,
                saturatedFat100g = existing.nutriments.saturatedFat100g ?: candidate.nutriments.saturatedFat100g,
                carbohydrates100g = existing.nutriments.carbohydrates100g ?: candidate.nutriments.carbohydrates100g
            )
        }

        return ProductData(
            code = existing?.code?.takeIf { it.isNotBlank() } ?: candidate.code,
            productName = chosenName,
            productNameDe = existing?.productNameDe?.trim()?.takeIf { it.isNotBlank() } ?: candidate.productNameDe?.trim()?.takeIf { it.isNotBlank() },
            productNameEn = existing?.productNameEn?.trim()?.takeIf { it.isNotBlank() } ?: candidate.productNameEn?.trim()?.takeIf { it.isNotBlank() },
            productNameFr = existing?.productNameFr?.trim()?.takeIf { it.isNotBlank() } ?: candidate.productNameFr?.trim()?.takeIf { it.isNotBlank() },
            genericName = existing?.genericName?.trim()?.takeIf { it.isNotBlank() } ?: candidate.genericName?.trim()?.takeIf { it.isNotBlank() },
            genericNameDe = existing?.genericNameDe?.trim()?.takeIf { it.isNotBlank() } ?: candidate.genericNameDe?.trim()?.takeIf { it.isNotBlank() },
            marke = existing?.marke?.trim()?.takeIf { it.isNotBlank() } ?: candidate.marke?.trim()?.takeIf { it.isNotBlank() },
            imageFrontUrl = existing?.imageFrontUrl?.trim()?.takeIf { it.isNotBlank() } ?: candidate.imageFrontUrl?.trim()?.takeIf { it.isNotBlank() },
            imageUrl = existing?.imageUrl?.trim()?.takeIf { it.isNotBlank() } ?: candidate.imageUrl?.trim()?.takeIf { it.isNotBlank() },
            imageSmallUrl = existing?.imageSmallUrl?.trim()?.takeIf { it.isNotBlank() } ?: candidate.imageSmallUrl?.trim()?.takeIf { it.isNotBlank() },
            nutriScore = existing?.nutriScore?.trim()?.takeIf { it.isNotBlank() } ?: candidate.nutriScore?.trim()?.takeIf { it.isNotBlank() },
            ecoScore = existing?.ecoScore?.trim()?.takeIf { it.isNotBlank() } ?: candidate.ecoScore?.trim()?.takeIf { it.isNotBlank() },
            allergens = existing?.allergens?.trim()?.takeIf { it.isNotBlank() } ?: candidate.allergens?.trim()?.takeIf { it.isNotBlank() },
            allergensTags = existing?.allergensTags?.takeIf { it.isNotEmpty() } ?: candidate.allergensTags,
            additivesTags = existing?.additivesTags?.takeIf { it.isNotEmpty() } ?: candidate.additivesTags,
            categories = if (nameCameFromCandidate) {
                candidate.categories?.trim()?.takeIf { it.isNotBlank() } ?: existing?.categories?.trim()?.takeIf { it.isNotBlank() }
            } else {
                existing?.categories?.trim()?.takeIf { it.isNotBlank() } ?: candidate.categories?.trim()?.takeIf { it.isNotBlank() }
            },
            categoriesTags = if (nameCameFromCandidate) {
                candidate.categoriesTags?.takeIf { it.isNotEmpty() } ?: existing?.categoriesTags
            } else {
                existing?.categoriesTags?.takeIf { it.isNotEmpty() } ?: candidate.categoriesTags
            },
            quantity = existing?.quantity?.trim()?.takeIf { it.isNotBlank() } ?: candidate.quantity?.trim()?.takeIf { it.isNotBlank() },
            ingredientsText = existing?.resolvedIngredientsText() ?: candidate.resolvedIngredientsText(),
            nutriments = mergedNutriments,
            sourceName = if (nameCameFromCandidate || existing?.sourceName.isNullOrBlank()) sourceName else existing?.sourceName,
            sourceType = if (nameCameFromCandidate || existing?.sourceType.isNullOrBlank()) sourceType else existing?.sourceType
        )
    }

    /**
     * Sequenzielle, zeitlich begrenzte Barcode-Fallback-Kette:
     * FOOD -> NON_FOOD -> BEAUTY -> PET_FOOD -> USDA FoodData Central.
     * Ein Treffer ohne echten Produktnamen bricht die Suche NIEMALS vorzeitig ab, sondern sammelt
     * vorhandene Teilfelder (z. B. Bild, Marke) und fragt die übrigen Datenbanken weiter ab.
     */
    suspend fun getProductByBarcode(barcode: String): Result<ProductData?> = withContext(Dispatchers.IO) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) return@withContext Result.success(null)

        var lastNetworkError: Throwable? = null
        var networkFailureCount = 0
        val lookupTrace = mutableListOf<String>()
        var mergedPartial: ProductData? = null
        var sawNamelessHit = false

        for (source in FALLBACK_SOURCES) {
            val url = "${source.baseUrl}api/v0/product/$cleanBarcode.json"
            try {
                val httpResponse = withTimeoutOrNull(PER_SOURCE_TIMEOUT_MS) {
                    api.getProduktResponseByUrl(url)
                }
                if (httpResponse == null) {
                    lookupTrace.add("${source.type}=timeout")
                    AppLogger.log(
                        AppLogger.Level.WARN,
                        AppLogger.Category.IMPORT,
                        "[DB-Lookup] Barcode $cleanBarcode: ${source.type}=timeout (${source.displayName}), wechsle zur nächsten DB"
                    )
                    continue
                }
                if (httpResponse.code() == 404) {
                    lookupTrace.add("${source.type}=miss")
                    continue
                }
                if (!httpResponse.isSuccessful) {
                    lookupTrace.add("${source.type}=http_${httpResponse.code()}")
                    AppLogger.log(
                        AppLogger.Level.WARN,
                        AppLogger.Category.IMPORT,
                        "[DB-Lookup] Barcode $cleanBarcode: ${source.type}=HTTP ${httpResponse.code()} (${source.displayName}), wechsle zur nächsten DB"
                    )
                    continue
                }

                val body = httpResponse.body()
                val product = body?.product
                if (body?.status == 1 && product != null) {
                    val realName = product.resolvedProductNameOnly()
                    val mergedNow = mergeProductData(
                        existing = mergedPartial,
                        candidate = product,
                        sourceName = source.displayName,
                        sourceType = source.type
                    )
                    mergedPartial = mergedNow

                    if (realName.isNullOrBlank()) {
                        sawNamelessHit = true
                        lookupTrace.add("${source.type}=partial(no_name)")
                        continue
                    }

                    lookupTrace.add("${source.type}=hit (${source.displayName})")
                    val hasCompleteCoreFields = !mergedNow.resolvedProductNameOnly().isNullOrBlank() &&
                        (!sawNamelessHit || (!mergedNow.bestImageUrl().isNullOrBlank() && !mergedNow.marke.isNullOrBlank()))

                    if (hasCompleteCoreFields) {
                        val finalName = mergedNow.resolvedProductNameOnly() ?: realName
                        AppLogger.log(
                            AppLogger.Level.INFO,
                            AppLogger.Category.IMPORT,
                            "[DB-Lookup] Barcode $cleanBarcode: ${lookupTrace.joinToString(", ")}"
                        )
                        return@withContext Result.success(mergedNow.copy(productName = finalName))
                    }
                } else {
                    lookupTrace.add("${source.type}=miss")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                networkFailureCount++
                lastNetworkError = e
                lookupTrace.add("${source.type}=offline(${e.javaClass.simpleName})")
            } catch (e: Exception) {
                lookupTrace.add("${source.type}=err(${e.javaClass.simpleName})")
                AppLogger.log(
                    AppLogger.Level.WARN,
                    AppLogger.Category.IMPORT,
                    "[DB-Lookup] Barcode $cleanBarcode: ${source.type} Fehler ${e.javaClass.simpleName}, wechsle zur nächsten DB"
                )
            }
        }

        // Falls bisher noch kein nutzbarer Produktname gefunden wurde (oder Bild/Marke nach namenlosem Treffer fehlen),
        // USDA FoodData Central als weitere Produktdatenbank abfragen und fehlende Felder zusammenführen.
        val needsUsdaLookup = usdaFoodDataRepository != null && (
            mergedPartial?.resolvedProductNameOnly().isNullOrBlank() ||
                (sawNamelessHit && mergedPartial?.marke.isNullOrBlank())
            )
        if (needsUsdaLookup && usdaFoodDataRepository != null) {
            try {
                val usdaHit = withTimeoutOrNull(PER_SOURCE_TIMEOUT_MS) {
                    usdaFoodDataRepository.findByBarcode(cleanBarcode)
                }
                if (usdaHit != null && !usdaHit.resolvedProductNameOnly().isNullOrBlank()) {
                    lookupTrace.add("USDA=hit (${UsdaFoodDataRepository.SOURCE_NAME})")
                    mergedPartial = mergeProductData(
                        existing = mergedPartial,
                        candidate = usdaHit,
                        sourceName = UsdaFoodDataRepository.SOURCE_NAME,
                        sourceType = UsdaFoodDataRepository.SOURCE_TYPE
                    )
                } else {
                    lookupTrace.add("USDA=miss")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lookupTrace.add("USDA=err(${e.javaClass.simpleName})")
            }
        }

        val finalProduct = mergedPartial
        val finalName = finalProduct?.resolvedProductNameOnly()
        if (finalProduct != null && !finalName.isNullOrBlank()) {
            AppLogger.log(
                AppLogger.Level.INFO,
                AppLogger.Category.IMPORT,
                "[DB-Lookup] Barcode $cleanBarcode: ${lookupTrace.joinToString(", ")}"
            )
            return@withContext Result.success(finalProduct.copy(productName = finalName))
        }

        val allOffline = networkFailureCount == FALLBACK_SOURCES.size && lastNetworkError != null
        AppLogger.log(
            if (allOffline) AppLogger.Level.WARN else AppLogger.Level.INFO,
            AppLogger.Category.IMPORT,
            "[DB-Lookup] Barcode $cleanBarcode: ${lookupTrace.joinToString(", ")}"
        )

        if (allOffline && lastNetworkError != null) {
            Result.failure(lastNetworkError)
        } else {
            Result.success(null)
        }
    }

    suspend fun fetchScannedProduct(barcode: String): Result<ScannedProductDetails?> = withContext(Dispatchers.IO) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) return@withContext Result.success(null)
        getProductByBarcode(cleanBarcode).map { product ->
            val displayName = product?.resolvedDisplayName()
            if (product != null && !displayName.isNullOrBlank()) {
                val bestImage = product.imageFrontUrl?.trim()?.takeIf { it.isNotBlank() }
                    ?: product.imageUrl?.trim()?.takeIf { it.isNotBlank() }
                    ?: product.imageSmallUrl?.trim()?.takeIf { it.isNotBlank() }
                val score = product.nutriScore?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                val cal = product.nutriments?.kcal100g?.toInt()?.toString()
                    ?: product.nutriments?.kcalServing?.toInt()?.toString()
                val detectedCategory = mapOpenFoodFactsCategory(
                    categories = product.categories,
                    categoriesTags = product.categoriesTags,
                    sourceType = product.sourceType
                )
                ScannedProductDetails(
                    name = displayName,
                    brand = product.marke?.trim(),
                    imageUrl = bestImage,
                    nutriScore = score,
                    calories = cal,
                    category = detectedCategory,
                    rawCategories = product.categories,
                    categoriesTags = product.categoriesTags,
                    sourceName = product.sourceName,
                    sourceType = product.sourceType,
                    ingredientsText = product.resolvedIngredientsText()
                )
            } else {
                null
            }
        }
    }

    fun mapOpenFoodFactsCategory(
        categories: String?,
        categoriesTags: List<String>?,
        sourceType: String? = null
    ): String {
        val sourceFallback = FALLBACK_SOURCES.firstOrNull { it.type == sourceType }?.fallbackCategory ?: "Sonstiges"
        return try {
            val tokens = mutableListOf<String>()
            categoriesTags?.forEach { tag ->
                tokens.add(tag.lowercase(Locale.ROOT).removePrefix("en:").removePrefix("de:").replace('-', ' '))
            }
            categories?.split(',', ';')?.forEach { cat ->
                tokens.add(cat.trim().lowercase(Locale.ROOT))
            }

            if (tokens.isEmpty()) return sourceFallback
            val fullText = tokens.joinToString(" ")

            when {
                // Getränke (vor Obst/Gemüse wegen 'plant-based beverages')
                fullText.containsAny("beverage", "beverages", "getränk", "getraenk", "drink", "drinks", "water", "wasser", "juice", "juices", "saft", "säfte", "soda", "limo", "beer", "bier", "wine", "wein", "tea", "tee", "coffee", "kaffee", "cola") -> "Getränke"

                // Milchprodukte
                fullText.containsAny("dairy", "dairies", "milk", "milch", "cheese", "cheeses", "käse", "kaese", "joghurt", "yogurt", "yogurts", "butter", "quark", "cream", "creams", "sahne", "schmand", "fromage", "curd", "mozzarella", "milchprodukt", "milchprodukte") -> "Milchprodukte"

                // Fleisch & Fisch
                fullText.containsAny("meat", "meats", "fleisch", "poultry", "geflügel", "gefluegel", "chicken", "hähnchen", "haehnchen", "beef", "rind", "rinder", "pork", "schwein", "fish", "fishes", "fisch", "seafood", "sausage", "sausages", "wurst", "würstchen", "ham", "hams", "schinken", "charcuterie", "salmon", "lachs", "tuna", "thunfisch") -> "Fleisch"

                // Brot & Backwaren
                fullText.containsAny("bread", "breads", "brot", "bakery", "backwaren", "pastry", "pastries", "gebäck", "gebaeck", "cake", "cakes", "kuchen", "biscuit", "biscuits", "keks", "kekse", "cookie", "cookies", "croissant", "toast", "roll", "rolls", "brötchen", "broetchen", "baguette") -> "Brot & Backwaren"

                // Obst & Gemüse
                fullText.containsAny("fruit", "fruits", "obst", "vegetable", "vegetables", "gemüse", "gemuese", "plant based foods", "fresh vegetable", "fresh fruit", "salad", "salads", "salat", "apple", "apfel", "banana", "banane", "tomato", "tomate", "potato", "kartoffel") -> "Obst & Gemüse"

                // Vorrat & Konserven
                fullText.containsAny("canned", "konserve", "konserven", "pasta", "nudeln", "spaghetti", "rice", "reis", "cereal", "cereals", "müsli", "muesli", "flour", "mehl", "sugar", "zucker", "sauce", "sauces", "soße", "sosse", "spice", "spices", "gewürz", "oil", "öl", "oils", "vinegar", "essig", "jam", "marmelade", "honey", "honig", "spread", "aufstrich", "snack", "snacks", "chocolate", "schokolade") -> "Vorrat & Konserven"

                // Drogerie & Hygiene / Kosmetik
                fullText.containsAny("hygiene", "cosmetics", "kosmetik", "soap", "seife", "shampoo", "toothpaste", "zahnpasta", "deo", "beauty", "skin care", "hair", "creme", "lotion", "shower", "dusch") ->
                    if (sourceType == OpenFactsSource.BEAUTY.type) OpenFactsSource.BEAUTY.fallbackCategory else "Drogerie & Hygiene"

                // Haushalt
                fullText.containsAny("household", "haushalt", "cleaning", "reiniger", "detergent", "paper") -> "Haushalt"

                // Haustier
                fullText.containsAny("pet food", "cat food", "dog food", "tiernahrung", "katzenfutter", "hundefutter", "pets", "pet") ->
                    if (sourceType == OpenFactsSource.PET_FOOD.type) OpenFactsSource.PET_FOOD.fallbackCategory else "Haustier"

                else -> sourceFallback
            }
        } catch (e: Exception) {
            AppLogger.log(
                AppLogger.Level.WARN,
                AppLogger.Category.IMPORT,
                "Kategorie-Mapping fehlgeschlagen: ${e.javaClass.simpleName}"
            )
            sourceFallback
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it, ignoreCase = true) }
    }

    fun parseNutriments(productData: ProductData?): ParsedNutrition {
        val nutriments = productData?.nutriments
        return ParsedNutrition(
            nutriScore = productData?.nutriScore?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() },
            caloriesKcal = nutriments?.kcal100g ?: nutriments?.kcalServing,
            fat = nutriments?.fat100g,
            saturatedFat = nutriments?.saturatedFat100g,
            carbohydrates = nutriments?.carbohydrates100g,
            sugars = nutriments?.sugars100g,
            proteins = nutriments?.proteins100g,
            salt = nutriments?.salt100g,
            allergens = parseAllergens(productData),
            additives = parseAdditives(productData),
            sourceName = productData?.sourceName,
            sourceType = productData?.sourceType,
            ingredientsText = productData?.resolvedIngredientsText()
        )
    }

    fun parseAllergens(productData: ProductData?): String? {
        val tags = productData?.allergensTags
        if (!tags.isNullOrEmpty()) {
            return tags.joinToString(", ") { tag ->
                tag.removePrefix("en:").removePrefix("de:").replace('-', ' ')
            }.trim().takeIf { it.isNotBlank() }
        }
        return productData?.allergens?.trim()?.takeIf { it.isNotBlank() }
    }

    fun parseAdditives(productData: ProductData?): String? {
        val tags = productData?.additivesTags
        if (!tags.isNullOrEmpty()) {
            return tags.joinToString(", ") { tag ->
                tag.removePrefix("en:").removePrefix("de:").uppercase(Locale.ROOT)
            }.trim().takeIf { it.isNotBlank() }
        }
        return null
    }
}

data class ParsedNutrition(
    val nutriScore: String? = null,
    val caloriesKcal: Double? = null,
    val fat: Double? = null,
    val saturatedFat: Double? = null,
    val carbohydrates: Double? = null,
    val sugars: Double? = null,
    val proteins: Double? = null,
    val salt: Double? = null,
    val allergens: String? = null,
    val additives: String? = null,
    val sourceName: String? = null,
    val sourceType: String? = null,
    val ingredientsText: String? = null
)

data class ScannedProductDetails(
    val name: String,
    val brand: String? = null,
    val imageUrl: String? = null,
    val nutriScore: String? = null,
    val calories: String? = null,
    val category: String? = null,
    val rawCategories: String? = null,
    val categoriesTags: List<String>? = null,
    val sourceName: String? = null,
    val sourceType: String? = null,
    val ingredientsText: String? = null
)
