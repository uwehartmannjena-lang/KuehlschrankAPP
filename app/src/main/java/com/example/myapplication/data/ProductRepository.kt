package com.example.myapplication.data

import com.example.myapplication.ReceiptImportSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

private const val FRIDGE_ITEMS_SYNC_TYPE = "fridge_items"

@Serializable
data class FridgeItemsSyncPayload(
    val type: String,
    val items: List<FridgeItem>
)

// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.
sealed class BarcodeScanResult {
    data class Success(
        val barcode: String,
        val name: String,
        val brand: String? = null,
        val quantity: Int = 1,
        val unit: String = "Stk.",
        val category: String = "Sonstiges",
        val imageUrl: String? = null,
        val isFromOfflineDb: Boolean = false,
        val nutriScore: String? = null,
        val caloriesKcal: Double? = null,
        val fat: Double? = null,
        val saturatedFat: Double? = null,
        val carbohydrates: Double? = null,
        val sugars: Double? = null,
        val proteins: Double? = null,
        val salt: Double? = null,
        val sourceName: String? = null,
        val sourceType: String? = null,
        val ingredientsText: String? = null
    ) : BarcodeScanResult()

    sealed class Failure(val barcode: String) : BarcodeScanResult() {
        class NotFound(barcode: String) : Failure(barcode)
        class NetworkError(barcode: String, val throwable: Throwable) : Failure(barcode)
    }
}

class ProductRepository(
    private val dao: FridgeItemDao,
    private val openFoodFactsApi: OpenFoodFactsApi = OpenFoodFactsApi.create(),
    private val marketProductDao: MarketProductDao? = null,
    private val productDao: ProductDao? = null,
    private val openFoodFactsRepository: OpenFoodFactsRepository = OpenFoodFactsRepository(openFoodFactsApi),
    private val usdaFoodDataRepository: UsdaFoodDataRepository = UsdaFoodDataRepository()
) {

    /**
     * Multi-API Kaskade (Wasserfall-Prinzip):
     * SCHRITT A: Prüfe ZUERST die lokale Room-Tabelle `UserCorrections`.
     * SCHRITT B: Wenn A leer, frage OpenFoodFacts API.
     * SCHRITT C: Wenn B leer, frage Fallback-Routine (generische Bilder).
     */
    suspend fun fetchProductImage(ocrText: String): String {
        val cleanOcr = ReceiptImportSanitizer.cleanReceiptText(ocrText)

        // SCHRITT A: Lokale Room-Tabelle UserCorrections
        val localCorrection = dao.getUserCorrection(cleanOcr) ?: dao.getUserCorrection(ocrText)
        if (!localCorrection?.imageUrl.isNullOrBlank()) {
            return localCorrection.imageUrl
        }

        // SCHRITT B: Gemeinsame OpenFoodFactsRepository-Suche
        val products = openFoodFactsRepository.searchProducts(cleanOcr)
        val bestImageUrl = products.firstNotNullOfOrNull { product ->
            product.imageFrontUrl?.trim()?.takeIf { it.isNotBlank() }
                ?: product.imageUrl?.trim()?.takeIf { it.isNotBlank() }
                ?: product.imageSmallUrl?.trim()?.takeIf { it.isNotBlank() }
        }
        if (bestImageUrl != null) {
            return bestImageUrl
        }

        // SCHRITT C: Alternative Fallback-API
        return "" // FIX: Fallback auf "" gesetzt
    }

    /**
     * Speichert die manuelle Produktbild/ID-Korrektur des Nutzers dauerhaft in UserCorrections.
     */
    suspend fun saveUserCorrection(ocrText: String, correctProductId: String) {
        val cleanOcr = ReceiptImportSanitizer.cleanReceiptText(ocrText)
        val correction = UserCorrection(
            rawReceiptText = cleanOcr.ifBlank { ocrText },
            correctedName = cleanOcr,
            imageUrl = correctProductId
        )
        dao.insertUserCorrection(correction)
    }

    /**
     * Scan-Kaskade für Barcodes / EAN:
     * 1. Lokale Room-Datenbanken abfragen (market_products.db und FridgeDatabase)
     * 2. Falls nicht vorhanden: Automatische Anfrage an Open Food Facts
     * 3. Gefundene Produktdaten parsen und sofort in die lokale DB übernehmen (für Offline-Verfügbarkeit)
     * 4. Fehlerbehandlung (Timeout, Offline, nicht gelistet)
     */
    suspend fun lookupBarcode(barcode: String): BarcodeScanResult = withContext(Dispatchers.IO) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) {
            return@withContext BarcodeScanResult.Failure.NotFound(barcode)
        }

        // 0. Zentrale UserLearnedCorrections / ProductLearningHelper
        val learned = ProductLearningHelper.getLearnedCorrection(dao, null, cleanBarcode)
        if (learned != null && learned.correctedName.isNotBlank()) {
            com.example.myapplication.AppLogger.log(
                com.example.myapplication.AppLogger.Level.INFO,
                com.example.myapplication.AppLogger.Category.IMPORT,
                "[DB-Lookup] Barcode $cleanBarcode: lokal=hit (UserLearnedCorrections)"
            )
            return@withContext BarcodeScanResult.Success(
                barcode = cleanBarcode,
                name = learned.correctedName,
                quantity = 1,
                unit = learned.unit ?: "Stk.",
                category = learned.category ?: "Sonstiges",
                imageUrl = learned.imageUrl,
                isFromOfflineDb = true
            )
        }

        // 1a. Lokale FridgeDatabase: cached_products
        val cached = dao.getCachedProduct(cleanBarcode)
        if (cached != null && cached.name.isNotBlank() && cached.name != "Unbekannter Artikel") {
            com.example.myapplication.AppLogger.log(
                com.example.myapplication.AppLogger.Level.INFO,
                com.example.myapplication.AppLogger.Category.IMPORT,
                "[DB-Lookup] Barcode $cleanBarcode: lokal=hit (cached_products)"
            )
            val firstCat = cached.categories.split(",").firstOrNull()?.trim() ?: "Sonstiges"
            return@withContext BarcodeScanResult.Success(
                barcode = cleanBarcode,
                name = cached.name,
                brand = cached.brand,
                quantity = 1,
                unit = "Stk.",
                category = if (firstCat.isNotBlank()) firstCat else "Sonstiges",
                imageUrl = cached.imageUrl,
                isFromOfflineDb = true,
                caloriesKcal = cached.kcal.takeIf { it > 0 }?.toDouble(),
                nutriScore = cached.nutriScore.takeIf { it.isNotBlank() },
                sugars = cached.sugar.takeIf { it > 0.0 },
                salt = cached.salt.takeIf { it > 0.0 },
                proteins = cached.protein.takeIf { it > 0.0 },
                fat = cached.fat.takeIf { it > 0.0 }
            )
        }

        // 1b. Lokale FridgeDatabase: fridge_items
        val existingItem = dao.getItemByBarcode(cleanBarcode)
        if (existingItem != null && existingItem.name.isNotBlank() && existingItem.name != "Unbekannter Artikel") {
            com.example.myapplication.AppLogger.log(
                com.example.myapplication.AppLogger.Level.INFO,
                com.example.myapplication.AppLogger.Category.IMPORT,
                "[DB-Lookup] Barcode $cleanBarcode: lokal=hit (fridge_items)"
            )
            return@withContext BarcodeScanResult.Success(
                barcode = cleanBarcode,
                name = existingItem.name,
                brand = existingItem.brand,
                quantity = existingItem.quantity.toInt().coerceAtLeast(1),
                unit = existingItem.unit,
                category = existingItem.category,
                imageUrl = existingItem.imageUrl,
                isFromOfflineDb = true,
                sourceName = ProductSourceMetadata.extractSourceName(existingItem.notes),
                sourceType = ProductSourceMetadata.extractSourceType(existingItem.notes),
                ingredientsText = ProductSourceMetadata.extractIngredientsText(existingItem.notes)
            )
        }

        // 1c. Lokale market_products.db (ProductDao / MarketProductDao)
        val productEntity = productDao?.findByReceiptPattern(cleanBarcode)
        if (productEntity != null && productEntity.cleanName.isNotBlank()) {
            com.example.myapplication.AppLogger.log(
                com.example.myapplication.AppLogger.Level.INFO,
                com.example.myapplication.AppLogger.Category.IMPORT,
                "[DB-Lookup] Barcode $cleanBarcode: lokal=hit (market_products)"
            )
            return@withContext BarcodeScanResult.Success(
                barcode = cleanBarcode,
                name = productEntity.cleanName,
                quantity = 1,
                unit = "Stk.",
                category = productEntity.category,
                isFromOfflineDb = true,
                nutriScore = productEntity.nutriScore,
                caloriesKcal = productEntity.caloriesKcal,
                fat = productEntity.fat,
                saturatedFat = productEntity.saturatedFat,
                carbohydrates = productEntity.carbohydrates,
                sugars = productEntity.sugars,
                proteins = productEntity.proteins,
                salt = productEntity.salt
            )
        }

        val marketDictEntry = marketProductDao?.findExactMatchGeneral(cleanBarcode)
        if (marketDictEntry != null && marketDictEntry.cleanName.isNotBlank()) {
            com.example.myapplication.AppLogger.log(
                com.example.myapplication.AppLogger.Level.INFO,
                com.example.myapplication.AppLogger.Category.IMPORT,
                "[DB-Lookup] Barcode $cleanBarcode: lokal=hit (market_dictionary)"
            )
            return@withContext BarcodeScanResult.Success(
                barcode = cleanBarcode,
                name = marketDictEntry.cleanName,
                quantity = 1,
                unit = "Stk.",
                category = marketDictEntry.category,
                isFromOfflineDb = true
            )
        }

        // 2. Open-Facts-Fallback-Kette (FOOD -> NON_FOOD -> BEAUTY -> PET_FOOD)
        val apiResult = openFoodFactsRepository.getProductByBarcode(cleanBarcode)

        apiResult.fold(
            onSuccess = { productData ->
                if (productData != null && !productData.productName.isNullOrBlank()) {
                    val name = productData.productName.trim()
                    val brand = productData.marke?.trim()
                    val (qty, unit) = parseQuantityAndUnit(productData.quantity)
                    val category = openFoodFactsRepository.mapOpenFoodFactsCategory(
                        categories = productData.categories,
                        categoriesTags = productData.categoriesTags,
                        sourceType = productData.sourceType
                    )

                    val nutrition = openFoodFactsRepository.parseNutriments(productData)

                    val bestImageUrl = productData.imageFrontUrl?.trim()?.takeIf { it.isNotBlank() }
                        ?: productData.imageUrl?.trim()?.takeIf { it.isNotBlank() }
                        ?: productData.imageSmallUrl?.trim()?.takeIf { it.isNotBlank() }

                    // 3. Sofort in lokale Datenbank cachen für zukünftige Offline-Scans
                    val newCachedProduct = CachedProduct(
                        barcode = cleanBarcode,
                        name = name,
                        brand = brand,
                        imageUrl = bestImageUrl,
                        imageSmallUrl = productData.imageSmallUrl,
                        kcal = nutrition.caloriesKcal?.toInt() ?: 0,
                        nutriScore = nutrition.nutriScore ?: "",
                        allergens = productData.allergens ?: "",
                        ecoScore = productData.ecoScore ?: "",
                        categories = category,
                        sugar = nutrition.sugars ?: 0.0,
                        salt = nutrition.salt ?: 0.0,
                        protein = nutrition.proteins ?: 0.0,
                        fat = nutrition.fat ?: 0.0,
                        timestamp = System.currentTimeMillis()
                    )
                    dao.insertCachedProduct(newCachedProduct)

                    // In market_products als ProductEntity sichern
                    val newProductEntity = ProductEntity(
                        id = java.util.UUID.randomUUID().toString(),
                        cleanName = name,
                        receiptPattern = cleanBarcode,
                        category = category,
                        nutriScore = nutrition.nutriScore,
                        caloriesKcal = nutrition.caloriesKcal,
                        fat = nutrition.fat,
                        saturatedFat = nutrition.saturatedFat,
                        carbohydrates = nutrition.carbohydrates,
                        sugars = nutrition.sugars,
                        proteins = nutrition.proteins,
                        salt = nutrition.salt,
                        allergens = nutrition.allergens,
                        additives_tags = nutrition.additives
                    )
                    productDao?.insertProducts(listOf(newProductEntity))

                    BarcodeScanResult.Success(
                        barcode = cleanBarcode,
                        name = name,
                        brand = brand,
                        quantity = qty,
                        unit = unit,
                        category = category,
                        imageUrl = bestImageUrl,
                        isFromOfflineDb = false,
                        nutriScore = nutrition.nutriScore,
                        caloriesKcal = nutrition.caloriesKcal,
                        fat = nutrition.fat,
                        saturatedFat = nutrition.saturatedFat,
                        carbohydrates = nutrition.carbohydrates,
                        sugars = nutrition.sugars,
                        proteins = nutrition.proteins,
                        salt = nutrition.salt,
                        sourceName = productData.sourceName,
                        sourceType = productData.sourceType,
                        ingredientsText = productData.ingredientsText
                    )
                } else {
                    BarcodeScanResult.Failure.NotFound(cleanBarcode)
                }
            },
            onFailure = { throwable ->
                // Bei Timeout oder fehlender Internetverbindung
                BarcodeScanResult.Failure.NetworkError(cleanBarcode, throwable)
            }
        )
    }

    /**
     * Freitextsuche mit gestaffeltem Fallback:
     * 1. Lokale Room-Datenbank (market_products), sofern nicht bereits vom Aufrufer geprüft (skipLocal)
     * 2. Open Food Facts
     * 3. USDA FoodData Central (für unverpackte Grundlebensmittel, wenn 1 & 2 keine passenden Treffer liefern)
     */
    suspend fun searchFoodsWithUsdaFallback(
        query: String,
        skipLocal: Boolean = false,
        requireNutrition: Boolean = false
    ): List<ProductData> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return@withContext emptyList()

        val localMatches = if (skipLocal) {
            emptyList()
        } else {
            try {
                productDao?.searchProductsFast(cleanQuery, limit = 10).orEmpty()
                    .filter { !requireNutrition || (it.caloriesKcal != null && it.caloriesKcal > 0.0) }
                    .map { entity ->
                        ProductData(
                            code = entity.receiptPattern.takeIf { it.isNotBlank() },
                            productName = entity.cleanName,
                            categories = entity.category,
                            nutriScore = entity.nutriScore,
                            allergens = entity.allergens,
                            nutriments = NutrimentsData(
                                kcal100g = entity.caloriesKcal,
                                proteins100g = entity.proteins,
                                fat100g = entity.fat,
                                saturatedFat100g = entity.saturatedFat,
                                carbohydrates100g = entity.carbohydrates,
                                sugars100g = entity.sugars,
                                salt100g = entity.salt
                            ),
                            sourceName = "Lokale Datenbank",
                            sourceType = OpenFactsSource.FOOD.type
                        )
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.example.myapplication.AppLogger.log(
                    com.example.myapplication.AppLogger.Level.WARN,
                    com.example.myapplication.AppLogger.Category.DB,
                    "Lokale Produktsuche fehlgeschlagen: ${e.javaClass.simpleName}"
                )
                emptyList()
            }
        }
        if (localMatches.isNotEmpty()) {
            com.example.myapplication.AppLogger.log(
                com.example.myapplication.AppLogger.Level.INFO,
                com.example.myapplication.AppLogger.Category.IMPORT,
                "[DB-Lookup] Suche '$cleanQuery': lokal=${localMatches.size}, OFF=0, USDA=0"
            )
            return@withContext localMatches
        }

        val offMatches = openFoodFactsRepository.searchProducts(cleanQuery)
            .filter { !requireNutrition || ((it.nutriments?.kcal100g ?: it.nutriments?.kcalServing ?: 0.0) > 0.0) }
        if (offMatches.isNotEmpty()) {
            com.example.myapplication.AppLogger.log(
                com.example.myapplication.AppLogger.Level.INFO,
                com.example.myapplication.AppLogger.Category.IMPORT,
                "[DB-Lookup] Suche '$cleanQuery': lokal=0, OFF=${offMatches.size}, USDA=0"
            )
            return@withContext offMatches
        }

        val usdaMatches = usdaFoodDataRepository.searchFoods(cleanQuery)
        com.example.myapplication.AppLogger.log(
            com.example.myapplication.AppLogger.Level.INFO,
            com.example.myapplication.AppLogger.Category.IMPORT,
            "[DB-Lookup] Suche '$cleanQuery': lokal=0, OFF=0, USDA=${usdaMatches.size}"
        )
        usdaMatches
    }

    /**
     * Speichert eine manuelle Zuweisung eines Barcodes lokal in Room ab.
     */
    suspend fun saveManualBarcodeProduct(
        barcode: String,
        name: String,
        brand: String? = null,
        quantity: Int = 1,
        unit: String = "Stk.",
        category: String = "Sonstiges",
        imageUrl: String? = null,
        nutriScore: String? = null,
        caloriesKcal: Double? = null,
        fat: Double? = null,
        saturatedFat: Double? = null,
        carbohydrates: Double? = null,
        sugars: Double? = null,
        proteins: Double? = null,
        salt: Double? = null
    ) = withContext(Dispatchers.IO) {
        val cleanBarcode = barcode.trim()
        val cleanName = name.trim()
        if (cleanBarcode.isBlank() || cleanName.isBlank()) return@withContext

        val cachedProduct = CachedProduct(
            barcode = cleanBarcode,
            name = cleanName,
            brand = brand?.trim(),
            imageUrl = imageUrl,
            imageSmallUrl = null,
            kcal = caloriesKcal?.toInt() ?: 0,
            nutriScore = nutriScore ?: "",
            allergens = "",
            ecoScore = "",
            categories = category,
            sugar = sugars ?: 0.0,
            salt = salt ?: 0.0,
            protein = proteins ?: 0.0,
            fat = fat ?: 0.0,
            timestamp = System.currentTimeMillis()
        )
        dao.insertCachedProduct(cachedProduct)

        val productEntity = ProductEntity(
            id = java.util.UUID.randomUUID().toString(),
            cleanName = cleanName,
            receiptPattern = cleanBarcode,
            category = category,
            nutriScore = nutriScore,
            caloriesKcal = caloriesKcal,
            fat = fat,
            saturatedFat = saturatedFat,
            carbohydrates = carbohydrates,
            sugars = sugars,
            proteins = proteins,
            salt = salt
        )
        productDao?.insertProducts(listOf(productEntity))
    }

    /**
     * Exportiert Kühlschrankartikel in einem eindeutig typisierten Quick-Share-Payload.
     */
    suspend fun exportDataForSync(): String = withContext(Dispatchers.IO) {
        Json.encodeToString(
            FridgeItemsSyncPayload(
                type = FRIDGE_ITEMS_SYNC_TYPE,
                items = dao.getFridgeItemsForQuickShare().map {
                    if (it.isDeleted) it.toQuickShareDeletionMarker() else it
                }
            )
        )
    }

    /**
     * Übernimmt eingehende Quick-Share-Payloads. Bestehende ProductEntity-Listen
     * bleiben kompatibel; Kühlschrankartikel werden in die fridge_items-Tabelle geschrieben.
     */
    suspend fun applyReceivedSync(jsonString: String): Int = withContext(Dispatchers.IO) {
        if (jsonString.isBlank()) return@withContext 0

        if (isFridgeItemsSyncPayload(jsonString)) {
            applySyncedFridgeItems(jsonString)
        } else {
            reconcileSyncedProducts(jsonString)
        }
    }

    private fun isFridgeItemsSyncPayload(jsonString: String): Boolean =
        runCatching {
            Json.parseToJsonElement(jsonString)
                .jsonObject["type"]
                ?.jsonPrimitive
                ?.content == FRIDGE_ITEMS_SYNC_TYPE
        }.getOrDefault(false)

    private suspend fun applySyncedFridgeItems(jsonString: String): Int {
        return try {
            val remoteItems = Json.decodeFromString<FridgeItemsSyncPayload>(jsonString).items
            dao.applyQuickShareItems(remoteItems)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ProductRepository", "Fehler beim Quick-Share-Import von Kühlschrankartikeln", e)
            throw e
        }
    }

    /**
     * Übernimmt den bestehenden ProductEntity-Sync nach dem Last-Write-Wins-Prinzip.
     */
    suspend fun reconcileSyncedProducts(jsonString: String): Int = withContext(Dispatchers.IO) {
        if (jsonString.isBlank()) return@withContext 0
        val targetDao = productDao ?: return@withContext 0

        try {
            val gson = com.google.gson.Gson()
            val listType = object : com.google.gson.reflect.TypeToken<List<ProductEntity>>() {}.type
            val remoteProducts: List<ProductEntity> = gson.fromJson(jsonString, listType) ?: emptyList()

            var appliedCount = 0
            for (remoteProduct in remoteProducts) {
                if (remoteProduct.id.isBlank()) continue

                val localProduct = targetDao.getProductByIdForSync(remoteProduct.id)
                if (localProduct == null) {
                    targetDao.insertProduct(remoteProduct)
                    appliedCount++
                } else if (remoteProduct.updatedAt > localProduct.updatedAt) {
                    if (remoteProduct.isDeleted) {
                        targetDao.delete(
                            localProduct.copy(
                                isDeleted = true,
                                updatedAt = remoteProduct.updatedAt
                            )
                        )
                    } else {
                        targetDao.updateProduct(remoteProduct)
                    }
                    appliedCount++
                }
            }
            appliedCount
        } catch (e: Exception) {
            android.util.Log.e("ProductRepository", "Fehler bei P2P-Sync Last-Write-Wins Verarbeitung", e)
            0
        }
    }

    private fun parseQuantityAndUnit(raw: String?): Pair<Int, String> {
        if (raw.isNullOrBlank()) return Pair(1, "Stk.")
        val regex = Regex("""^(\d+(?:[.,]\d+)?)\s*([a-zA-ZäöüÄÖÜ%]+)?.*$""")
        val match = regex.find(raw.trim())
        return if (match != null) {
            val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull()?.toInt() ?: 1
            val unit = match.groupValues.getOrNull(2)?.ifBlank { "Stk." } ?: "Stk."
            Pair(if (amount <= 0) 1 else amount, unit)
        } else {
            Pair(1, "Stk.")
        }
    }
}
