// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: Komplexe Listen-Logik strikt ins ViewModel ausgelagert (AppState-Muster), um Compose-Lags und Recompositions zu verhindern.
// FIX: Mindestbestand-Automatik, Laufweg-Sortierung für Einkäufe und JSON-Backup-Funktion implementiert.
package com.example.myapplication

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.myapplication.billing.BillingManager
import com.example.myapplication.data.BudgetConfig
import com.example.myapplication.data.CachedProduct
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.ChefkochHelper
import com.example.myapplication.data.ConsumedItem
import com.example.myapplication.data.ConsumptionPattern
import com.example.myapplication.data.DealWorker
import com.example.myapplication.data.ExpiryCalendar
import com.example.myapplication.data.ExpiryDateHelper
import com.example.myapplication.data.FoodCategory
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.FridgeItemDao
import com.example.myapplication.data.GeminiRepository
import com.example.myapplication.data.InventoryFilters
import com.example.myapplication.data.ReceiptTextReanalysisPolicy
import com.example.myapplication.data.Household
import com.example.myapplication.data.HouseholdLog
import com.example.myapplication.data.LearningEntry
import com.example.myapplication.data.LocationHelper
import com.example.myapplication.data.MealPlan
import com.example.myapplication.data.OpenFoodFactsApi
import com.example.myapplication.data.OpenFoodFactsRepository
import com.example.myapplication.data.PriceRecord
import com.example.myapplication.data.Product
import com.example.myapplication.data.ProductRepository
import com.example.myapplication.data.PurchaseHistoryEntry
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.data.StatisticsHelper
import com.example.myapplication.data.StatisticsTimeFrame
import com.example.myapplication.data.StoreOffer
import com.example.myapplication.data.UserLearnedCorrection
import com.example.myapplication.data.ProductLearningHelper
import com.example.myapplication.data.WastedItem
import com.google.android.gms.tasks.Tasks
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import retrofit2.HttpException
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.round

data class FreshnessUiState(
    val totalCount: Int = 0,
    val freshCount: Int = 0,
    val expiringCount: Int = 0,
    val expiredCount: Int = 0,
    val freshPercentage: Int = 100
)

data class FridgeFilterCriteria(
    val householdId: String = "default",
    val searchInput: String = "",
    val filterExpiryDays: Int = 0,
    val filterCategory: String? = null,
    val filterLocation: String? = null,
    val filterFavoritesOnly: Boolean = false,
    val sortOrder: String = "expiry"
)

data class RescuePlanDay(
    val dayNumber: Int,
    val title: String,
    val items: List<FridgeItem>,
    val chefkochQuery: String
)

// FIX: Mehrfachzeilen bleiben einzelne, eindeutig identifizierte Bonpositionen.
internal fun snapshotReceiptItem(item: FridgeItem): FridgeItem = item.copy().also {
    it.isDuplicate = item.isDuplicate
    it.hasRecall = item.hasRecall
    it.recallReason = item.recallReason
    it.recallManufacturer = item.recallManufacturer
    it.recallTitle = item.recallTitle
    it.recallLink = item.recallLink
    it.confidence = item.confidence
    it.pageIndex = item.pageIndex
    it.normalizedBox = item.normalizedBox
    it.normalizedY = item.normalizedY
}

internal fun preserveReceiptSelection(previous: Set<String>, oldIds: Set<String>, newIds: List<String>) =
    newIds.filter { it in previous || it !in oldIds }.toSet()

// FIX: Stabile 1:1-Zuordnung – mehrdeutige Rohzeilen/EANs werden nicht per firstOrNull an die falsche Position gebunden
internal fun takeReceiptMatch(remaining: MutableList<FridgeItem>, product: Product): FridgeItem? {
    val rawRegex = Regex("""RAW:([^@#]+)""")
    val productBarcode = product.barcode?.trim()?.takeIf { it.isNotBlank() }
    val productRaw = product.rawText?.trim()?.takeIf { it.isNotBlank() }
    val roundedProductPrice = Math.round(product.price * 100)

    val match = remaining.firstOrNull { it.id == product.id }
        ?: (if (productBarcode != null) {
            val byBcRaw = if (productRaw != null) {
                remaining.filter {
                    it.barcode?.trim() == productBarcode &&
                        Math.round(it.price * 100) == roundedProductPrice &&
                        rawRegex.find(it.notes)?.groupValues?.get(1)?.trim().equals(productRaw, ignoreCase = true)
                }.singleOrNull()
            } else null
            byBcRaw ?: remaining.filter {
                it.barcode?.trim() == productBarcode &&
                    Math.round(it.price * 100) == roundedProductPrice
            }.singleOrNull()
        } else null)
        ?: (if (productRaw != null) {
            remaining.filter {
                rawRegex.find(it.notes)?.groupValues?.get(1)?.trim().equals(productRaw, ignoreCase = true) &&
                    Math.round(it.price * 100) == roundedProductPrice
            }.singleOrNull()
        } else null)
        ?: run {
            val nameMatches = remaining.filter {
                it.name.trim().equals(product.name.trim(), true) &&
                    Math.round(it.price * 100) == roundedProductPrice
            }
            val hasConflictingBarcode = nameMatches.mapNotNull { it.barcode?.trim()?.takeIf { bc -> bc.isNotBlank() } }.distinct().size > 1
            val hasConflictingRaw = nameMatches.mapNotNull { rawRegex.find(it.notes)?.groupValues?.get(1)?.trim()?.takeIf { r -> r.isNotBlank() } }.distinct().size > 1
            when {
                nameMatches.size == 1 -> nameMatches.single()
                !hasConflictingBarcode && !hasConflictingRaw && productBarcode == null && productRaw == null -> nameMatches.firstOrNull()
                else -> null
            }
        }
    if (match != null) remaining.remove(match)
    return match
}

class FridgeViewModelFactory(private val dao: FridgeItemDao, private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = FridgeViewModel(dao, context.applicationContext) as T
}

// FIX: Ungültige MHD-Angaben ohne Kalenderüberlauf ablehnen.
internal fun parseExpiryDateFromText(text: String): Long? {
    val dateRegex = Regex("""\b(\d{1,2})[./-](\d{1,2})[./-](\d{2,4})\b""")
    val match = dateRegex.find(text) ?: return null
    return try {
        val day = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt() - 1
        var year = match.groupValues[3].toInt()
        if (year < 100) year += 2000
        val cal = Calendar.getInstance()
        cal.isLenient = false
        cal.clear()
        cal.set(year, month, day, 23, 59, 59)
        cal.set(Calendar.MILLISECOND, 0)
        cal.timeInMillis
    } catch (_: IllegalArgumentException) {
        null
    }
}

// FIX: Ein Mindestbestand von null deaktiviert den Nachkauf bei Teilverbrauch.
internal fun needsPartialRestock(minStock: Int, remaining: Double) = minStock > 0 && remaining <= minStock

class FridgeViewModel(val dao: FridgeItemDao, private val applicationContext: Context) : ViewModel() {
    companion object {
        val STORAGE_LOCATIONS = listOf("Kühlschrank", "Gefrierfach", "Vorratskammer")
    }
    val STORAGE_LOCATIONS = FridgeViewModel.STORAGE_LOCATIONS

    private val productRepository by lazy {
        val marketDb = com.example.myapplication.data.MarketProductDatabase.getInstance(applicationContext)
        ProductRepository(
            dao = dao,
            openFoodFactsApi = api,
            marketProductDao = marketDb.marketProductDao(),
            productDao = marketDb.productDao(),
            openFoodFactsRepository = offRepository
        )
    }

    suspend fun fetchProductImage(ocrText: String): String {
        return productRepository.fetchProductImage(ocrText)
    }

    suspend fun searchOnlineProductSuggestions(query: String): List<com.example.myapplication.data.ProductData> {
        return productRepository.searchFoodsWithUsdaFallback(query, skipLocal = true)
    }

    /**
     * Ermittelt Quellenangabe & INCI-Inhaltsstoffe für ProductDetailScreen (aus Notes oder per Online-Nachladung).
     */
    suspend fun resolveProductMetadataForDetail(item: FridgeItem): Triple<String?, String?, String?> = withContext(Dispatchers.IO) {
        val existingSource = com.example.myapplication.data.ProductSourceMetadata.extractSourceName(item.notes)
        val existingType = com.example.myapplication.data.ProductSourceMetadata.extractSourceType(item.notes)
        val existingInci = com.example.myapplication.data.ProductSourceMetadata.extractIngredientsText(item.notes)
        if (!existingSource.isNullOrBlank()) {
            return@withContext Triple(existingSource, existingType, existingInci)
        }
        val bcode = item.barcode?.trim()
        if (!bcode.isNullOrBlank()) {
            val online = offRepository.getProductByBarcode(bcode).getOrNull()
            if (online != null) {
                val updatedNotes = com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                    existingNotes = item.notes,
                    sourceName = online.sourceName,
                    sourceType = online.sourceType,
                    ingredientsText = online.resolvedIngredientsText()
                )
                if (updatedNotes != item.notes) {
                    dao.updateItem(item.copy(notes = updatedNotes))
                }
                return@withContext Triple(online.sourceName, online.sourceType, online.resolvedIngredientsText())
            }
        }
        Triple(existingSource, existingType, existingInci)
    }

    fun saveUserCorrection(ocrText: String, correctProductId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            productRepository.saveUserCorrection(ocrText, correctProductId)
        }
    }

    // FIX: Automatisches Produktrückruf-Warnsystem (BVL) mit rotem Warndreieck und Detail-Dialog integriert.
    private val recallDao by lazy { com.example.myapplication.data.AppDatabase.getDatabase(applicationContext).productRecallDao() }

    val activeProductRecalls = MutableStateFlow<Map<String, com.example.myapplication.data.ProductRecall>>(emptyMap())

    val allFridgeItems: Flow<List<FridgeItem>> = dao.getAllFridgeItems().combine(recallDao.getAllRecallsFlow()) { items, recalls ->
        android.util.Log.d("RecallDebug", "Flow combine: items=${items.size}, recalls=${recalls.size}")
        val map = mutableMapOf<String, com.example.myapplication.data.ProductRecall>()
        val genericFoodWords = setOf("gerieben", "frisch", "mild", "scharf", "natur", "light", "bio", "gut", "fein", "extra", "classic", "original", "stk", "kg", "g", "ml", "l")
        if (recalls.isNotEmpty()) {
            items.forEach { item ->
                val cleanItemName = item.name.trim().lowercase()
                val significantWords = cleanItemName.split(Regex("""\s+"""))
                    .map { it.trim() }
                    .filter { it.length >= 4 && it !in genericFoodWords }

                val matchingRecall = recalls.firstOrNull { recall ->
                    val recallTitle = recall.title.lowercase()
                    val recallManuf = recall.manufacturer.lowercase()
                    val brandMatch = item.brand?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { brand ->
                        recallManuf.contains(brand) || recallTitle.contains(brand)
                    } == true

                    cleanItemName.isNotBlank() && (
                        recallTitle.contains(cleanItemName) ||
                        (recallManuf.isNotBlank() && recallManuf.contains(cleanItemName)) ||
                        (brandMatch && significantWords.isNotEmpty()) ||
                        (significantWords.size >= 2 && significantWords.all { word -> recallTitle.contains(word) })
                    )
                }
                if (matchingRecall != null) {
                    item.hasRecall = true
                    item.recallReason = matchingRecall.reason
                    item.recallManufacturer = matchingRecall.manufacturer
                    item.recallTitle = matchingRecall.title
                    item.recallLink = matchingRecall.link
                    map[item.id] = matchingRecall
                } else {
                    item.hasRecall = false
                    item.recallReason = ""
                }
            }
        }
        activeProductRecalls.value = map
        android.util.Log.d("RecallDebug", "activeProductRecalls size=${map.size}")
        items
    }

    suspend fun checkRecallsForItems(items: List<FridgeItem>): List<FridgeItem> = withContext(Dispatchers.IO) {
        try {
            val recalls = recallDao.getAllRecalls()
            if (recalls.isEmpty()) {
                activeProductRecalls.value = emptyMap()
                items
            } else {
                val map = mutableMapOf<String, com.example.myapplication.data.ProductRecall>()
                val genericFoodWords = setOf("gerieben", "frisch", "mild", "scharf", "natur", "light", "bio", "gut", "fein", "extra", "classic", "original", "stk", "kg", "g", "ml", "l")
                val result = items.map { item ->
                    val cleanItemName = item.name.trim().lowercase()
                    val significantWords = cleanItemName.split(Regex("""\s+"""))
                        .map { it.trim() }
                        .filter { it.length >= 4 && it !in genericFoodWords }

                    val matchingRecall = recalls.firstOrNull { recall ->
                        val recallTitle = recall.title.lowercase()
                        val recallManuf = recall.manufacturer.lowercase()
                        val brandMatch = item.brand?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { brand ->
                            recallManuf.contains(brand) || recallTitle.contains(brand)
                        } == true

                        cleanItemName.isNotBlank() && (
                            recallTitle.contains(cleanItemName) ||
                            (recallManuf.isNotBlank() && recallManuf.contains(cleanItemName)) ||
                            (brandMatch && significantWords.isNotEmpty()) ||
                            (significantWords.size >= 2 && significantWords.all { word -> recallTitle.contains(word) })
                        )
                    }
                    if (matchingRecall != null) {
                        item.hasRecall = true
                        item.recallReason = matchingRecall.reason
                        item.recallManufacturer = matchingRecall.manufacturer
                        item.recallTitle = matchingRecall.title
                        item.recallLink = matchingRecall.link
                        map[item.id] = matchingRecall
                    } else {
                        item.hasRecall = false
                        item.recallReason = ""
                    }
                    item
                }
                activeProductRecalls.value = map
                result
            }
        } catch (_: Exception) {
            items
        }
    }
    val wastedItems = dao.getAllWastedItems()
    val consumedItems = dao.getAllConsumedItems()
    val mealPlans = dao.getAllMealPlans()
    val recommendations = dao.getAllConsumptionPatterns()

    // FIX: OpenFoodFacts API-Anbindung für asynchrones Nachladen von fehlenden Produktbildern
    val isFetchingImages = mutableStateOf(false)
    private val offRepository = OpenFoodFactsRepository()

    fun fetchMissingImages() {
        if (isFetchingImages.value) return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isFetchingImages.value = true }
            try {
                val currentItems = dao.getAllFridgeItems().first()
                for (item in currentItems) {
                    try {
                        val hasDiskImage = com.example.myapplication.data.LocalImageStorage.hasLocalImage(applicationContext, item.barcode, item.name)
                        val needsRevalidation = item.barcode.isNullOrBlank() &&
                            (item.name.contains("zitronensaft", ignoreCase = true) ||
                                (item.name.contains("stapelchips", ignoreCase = true) && !item.notes.contains("stapelchips", ignoreCase = true)))
                        if ((!item.imageUrl.isNullOrBlank() || hasDiskImage) && !needsRevalidation) {
                            if (item.imageUrl.isNullOrBlank() && hasDiskImage) {
                                val localUri = com.example.myapplication.data.LocalImageStorage.getLocalImageUriIfPresent(applicationContext, item.barcode, item.name)
                                if (localUri != null) {
                                    dao.updateItem(item.copy(imageUrl = localUri))
                                }
                            }
                            continue
                        }

                        val cleanName = item.name.replace(Regex("""\b\d+([.,]\d+)?\s*(g|kg|ml|l|stk|stück)\b""", RegexOption.IGNORE_CASE), "").trim()
                        if (cleanName.length < 2 && item.barcode.isNullOrBlank()) continue

                        val bestImage = ProductImageResolver.resolveProductImageUrl(
                            cleanName = cleanName,
                            barcode = item.barcode,
                            context = applicationContext,
                            // FIX: Bei gezielter Revalidierung vorhandenen Disk-Cache umgehen
                            forceRefresh = needsRevalidation
                        )
                        if (!bestImage.isNullOrBlank()) {
                            val permanentUri = com.example.myapplication.data.LocalImageStorage.saveImagePermanently(
                                context = applicationContext,
                                imageUrl = bestImage,
                                barcode = item.barcode,
                                name = item.name,
                                // FIX: Bei gezieltem Refresh vorhandene Bilddatei atomar ersetzen
                                forceReplace = needsRevalidation
                            )
                            // FIX: Bei fehlgeschlagenem Download bestehende gültige lokale Bildreferenz erhalten
                            if (!permanentUri.isNullOrBlank() && permanentUri != item.imageUrl) {
                                dao.updateItem(item.copy(imageUrl = permanentUri))
                            }
                        } else if (needsRevalidation && item.imageUrl != null && !item.imageUrl.orEmpty().startsWith("file:/")) {
                            dao.updateItem(item.copy(imageUrl = null))
                        }
                    } catch (_: Throwable) {}
                }
            } catch (e: Throwable) {
                Log.e("FridgeViewModel", "Fehler beim Nachladen der Bilder über ProductImageResolver", e)
            } finally {
                withContext(Dispatchers.Main) { isFetchingImages.value = false }
            }
        }
    }

    val currentHouseholdId = mutableStateOf("default")
    val currentUserRole = mutableStateOf("Erwachsener")

    fun setHousehold(id: String) { currentHouseholdId.value = id; saveSetting("current_household", id) }
    fun setUserRole(role: String) { currentUserRole.value = role; saveSetting("user_role", role) }

    fun addHousehold(name: String) {
        viewModelScope.launch {
            dao.insertHousehold(Household(name = name, color = Color.Gray.toArgb()))
        }
    }

    fun logAction(action: String, itemName: String) {
        viewModelScope.launch {
            dao.insertLog(HouseholdLog(
                householdId = currentHouseholdId.value,
                userId = "user_1",
                userName = "Ich",
                action = action,
                itemName = itemName
            ))
        }
    }

    fun processVoiceInput(text: String) {
        viewModelScope.launch {
            val normalized = text.lowercase().replace(" und ", " , ")
            val parts = normalized.split(",")
            for (part in parts) {
                val cleanPart = part.trim()
                if (cleanPart.isBlank()) continue
                
                // Extrahiere Menge
                val quantityMatch = Regex("(\\d+|ein|eine|zwei|drei|vier|fünf|sechs)").find(cleanPart)
                val quantityStr = quantityMatch?.value ?: "1"
                val quantity = when (quantityStr) {
                    "ein", "eine" -> 1.0
                    "zwei" -> 2.0
                    "drei" -> 3.0
                    "vier" -> 4.0
                    "fünf" -> 5.0
                    "sechs" -> 6.0
                    else -> quantityStr.toDoubleOrNull() ?: 1.0
                }
                
                // Extrahiere Einheit
                var unit = "Stk."
                if (cleanPart.contains("packung")) unit = "Pkg."
                else if (cleanPart.contains("glas") || cleanPart.contains("gläser")) unit = "Glas"
                else if (cleanPart.contains("flasche")) unit = "Fl."
                else if (cleanPart.contains("liter")) unit = "l"
                else if (cleanPart.contains("gramm")) unit = "g"
                else if (cleanPart.contains("kilo")) unit = "kg"
                
                // Säubere Name
                var name = cleanPart
                    .replace(Regex("(\\d+|ein|eine|zwei|drei|vier|fünf|sechs)"), "")
                    .replace("packungen", "").replace("packung", "")
                    .replace("gläser", "").replace("glas", "")
                    .replace("flaschen", "").replace("flasche", "")
                    .replace("liter", "").replace("gramm", "").replace("kilo", "")
                    .replace("füge", "").replace("hinzu", "")
                    .trim()
                
                if (name.isBlank()) name = "Unbekannt"
                
                addItem(FridgeItem(
                    name = name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }, 
                    quantity = quantity, 
                    unit = unit, 
                    householdId = currentHouseholdId.value
                ))
                logAction("Hinzugefügt (Sprache)", name)
            }
        }
    }

    val searchInput = mutableStateOf("")
    val themeColor = mutableStateOf(Color(0xFF4CAF50))
    val isSyncing = mutableStateOf(false)
    val expiryWarningDays = mutableIntStateOf(3)
    val filterExpiryDays = mutableIntStateOf(0)
    val itemSpacing = mutableIntStateOf(8)
    val selectedItems = mutableStateOf(setOf<String>())
    val isCompactMode = mutableStateOf(false)
    val cardCornerRadius = mutableIntStateOf(12)
    val favoriteIconName = mutableStateOf("Star")
    val favoriteIconColor = mutableStateOf(Color(0xFFFFB300))

    val showImportPreview = mutableStateOf(false)
    val importCandidates = mutableStateOf(emptyList<FridgeItem>())
    val importProgress = MutableStateFlow(0f)
    val importStatusText = MutableStateFlow("")
    val recognizedCount = mutableIntStateOf(0)
    val isPreparingImport = mutableStateOf(false)
    val importFailureMessage = mutableStateOf<String?>(null)
    val canRetryReceiptImport = mutableStateOf(false)
    private var retryReceiptImport: (() -> Unit)? = null

    fun retryReceiptRecognition() {
        if (!isSyncing.value && !isPreparingImport.value) retryReceiptImport?.invoke()
    }

    val receiptBitmap = mutableStateOf<Bitmap?>(null)
    val receiptPageBitmaps = mutableStateOf<List<Bitmap>>(emptyList())
    val detectedReceiptTotal = mutableStateOf(0.0)
    val detectedDepositSum = mutableStateOf(0.0)
    val detectedDiscountSum = mutableStateOf(0.0)
    val detectedPurchaseDate = mutableStateOf(System.currentTimeMillis())
    val isPurchaseDateDetected = mutableStateOf(false)
    val removedOverlapCount = mutableIntStateOf(0)
    val stitchedReceiptText = mutableStateOf("")
    val uncertainPageTransitions = mutableStateOf<List<KassenzettelParser.UncertainPageTransition>>(emptyList())
    val isRetakingPage = mutableStateOf(false)
    val isAiReanalyzing = mutableStateOf(false)
    val aiReanalysisNotice = mutableStateOf<String?>(null)

    private val cachedImportPageLines = mutableListOf<List<String>>()
    private val cachedImportPagePositions = mutableListOf<List<KassenzettelParser.OcrLinePosition>>()
    private var lastImportConfirmedOverlaps: List<KassenzettelParser.PageOverlap> = emptyList()

    fun setScannedPageCache(
        pageLines: List<List<String>>,
        uncertainTransitions: List<KassenzettelParser.UncertainPageTransition>,
        confirmedOverlaps: List<KassenzettelParser.PageOverlap> = emptyList()
    ) {
        cachedImportPageLines.clear()
        cachedImportPageLines.addAll(pageLines)
        cachedImportPagePositions.clear()
        uncertainPageTransitions.value = uncertainTransitions
        lastImportConfirmedOverlaps = confirmedOverlaps
    }

    // FIX: Eine Neuauswertung kann mit ihren Summen und ihrer Herkunft zurückgenommen werden.
    val receiptAnalysisMode = mutableStateOf(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER)
    // FIX: reanalysisSource konsistent mit receiptAnalysisMode.label synchronisiert
    val reanalysisSource = mutableStateOf(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER.label)
    val canUndoReanalysis = mutableStateOf(false)
    val canUndoAiReanalysis: androidx.compose.runtime.State<Boolean> get() = canUndoReanalysis
    // FIX: Lokales Vorher-/Nachher-Änderungsprotokoll der letzten Bon-Neuauswertung
    val reanalysisChanges = mutableStateOf<List<com.example.myapplication.data.ReceiptReanalysisChange>>(emptyList())
    private var undoReanalysisAction: (() -> Unit)? = null
    // FIX: Generations-Token und Job-Referenz verhindern Überschreiben neuer Bons durch alte Hintergrundtasks
    private var reanalysisJob: kotlinx.coroutines.Job? = null
    private var receiptSessionGeneration: Long = 0L

    // FIX: Einheitlicher Setter hält receiptAnalysisMode und reanalysisSource stets synchron
    private fun setReceiptAnalysisMode(mode: com.example.myapplication.data.ReceiptAnalysisMode) {
        receiptAnalysisMode.value = mode
        reanalysisSource.value = mode.label
    }

    // FIX: Verwirft Undo-Snapshot und bricht laufende KI-Neuauswertung bei neuem Bon sauber ab
    private fun resetReanalysisState() {
        receiptSessionGeneration++
        reanalysisJob?.cancel()
        reanalysisJob = null
        isAiReanalyzing.value = false
        undoReanalysisAction = null
        canUndoReanalysis.value = false
        reanalysisChanges.value = emptyList()
        setReceiptAnalysisMode(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER)
    }

    fun undoLastReanalysis() {
        if (isAiReanalyzing.value) return
        // FIX: Stellt auch receiptAnalysisMode und reanalysisSource aus dem Snapshot wieder her statt sie zu überschreiben
        undoReanalysisAction?.invoke()
        undoReanalysisAction = null
        canUndoReanalysis.value = false
        reanalysisChanges.value = emptyList()
    }

    fun undoLastAiReanalysis() {
        undoLastReanalysis()
    }

    fun dismissAiReanalysisNotice() {
        aiReanalysisNotice.value = null
    }

    // FIX: Kaufdatum & MHD aller Vorschau-Kandidaten sofort aktualisieren.
    fun updateImportPurchaseDate(newPurchaseDateMillis: Long) {
        detectedPurchaseDate.value = newPurchaseDateMillis
        isPurchaseDateDetected.value = true
        val newDateFormatted = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date(newPurchaseDateMillis))
        importCandidates.value = importCandidates.value.map { item ->
            val days = KassenzettelParser.estimateSmartExpiryDays(item.name)
            val updatedNotes = if (item.notes.contains("#")) {
                item.notes.replace(Regex("""#\d{2}\.\d{2}\.\d{4}"""), "#$newDateFormatted")
            } else {
                "${item.notes} #$newDateFormatted".trim()
            }
            item.copy(
                purchaseDate = newPurchaseDateMillis,
                expiryDate = newPurchaseDateMillis + days * 24L * 60L * 60L * 1000L,
                notes = updatedNotes
            ).apply {
                this.isDuplicate = item.isDuplicate
                this.confidence = item.confidence
                this.lastPrice = item.lastPrice
                this.pageIndex = item.pageIndex
                this.normalizedBox = item.normalizedBox
                this.normalizedY = item.normalizedY
            }
        }
    }

    // FIX: Lokale 2-Stufen-Auswertung ohne API-Key: (1) Gemini Nano via ML Kit Prompt API, (2) vollwertiger Offline-Fallback über lokale Assets/DBs & Parser.
    fun reanalyzeWithGemini(apiKey: String? = null) {
        if (isAiReanalyzing.value) return
        val currentItems = importCandidates.value.map(::snapshotReceiptItem)
        val textToAnalyze = stitchedReceiptText.value.ifBlank {
            currentItems.joinToString("\n") { item ->
                "${item.name} ${String.format(java.util.Locale.GERMANY, "%.2f", item.price)}"
            }
        }
        if (textToAnalyze.isBlank() && currentItems.isEmpty()) {
            aiReanalysisNotice.value = "Kein Bon-Text für lokale Neuauswertung vorhanden."
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Lokale Neuauswertung abgebrochen: leerer Bon-Text")
            return
        }

        val beforeText = stitchedReceiptText.value
        val beforeDate = detectedPurchaseDate.value
        val beforeDateFound = isPurchaseDateDetected.value
        val beforeTotal = detectedReceiptTotal.value
        val beforeDeposit = detectedDepositSum.value
        val beforeDiscount = detectedDiscountSum.value
        val beforeMode = receiptAnalysisMode.value
        val beforeSource = reanalysisSource.value
        val beforeNotice = aiReanalysisNotice.value
        val beforeItems = importCandidates.value.map(::snapshotReceiptItem)
        val beforeSelected = selectedItems.value.toSet()
        // FIX: Generations-Token verhindert Überschreiben neuer Bons durch alte Hintergrundtask
        val sessionGen = receiptSessionGeneration

        undoReanalysisAction = undo@{
            if (receiptSessionGeneration != sessionGen || stitchedReceiptText.value != beforeText) return@undo
            importCandidates.value = beforeItems
            detectedPurchaseDate.value = beforeDate
            isPurchaseDateDetected.value = beforeDateFound
            detectedReceiptTotal.value = beforeTotal
            detectedDepositSum.value = beforeDeposit
            detectedDiscountSum.value = beforeDiscount
            // FIX: Auswertungs-Herkunft (Mode & Source) vollständig aus Snapshot wiederherstellen
            receiptAnalysisMode.value = beforeMode
            reanalysisSource.value = beforeSource
            aiReanalysisNotice.value = beforeNotice
            selectedItems.value = beforeSelected
            recognizedCount.intValue = beforeItems.size
        }
        canUndoReanalysis.value = true
        isAiReanalyzing.value = true
        aiReanalysisNotice.value = null
        reanalysisJob?.cancel()
        reanalysisJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                // FIX: Ein gespeicherter Cloud-Schlüssel ist keine Zustimmung zum Versand des Bon-Textes.
                val resolvedApiKey = ReceiptTextReanalysisPolicy.explicitCloudKey(apiKey)
                val repo = GeminiRepository(applicationContext, resolvedApiKey)
                val existingAsProducts = currentItems.map { item ->
                    Product(
                        id = item.id,
                        name = item.name,
                        price = item.price,
                        quantity = item.quantity.toInt().coerceAtLeast(1),
                        unit = item.unit,
                        barcode = item.barcode,
                        imageUrl = item.imageUrl,
                        // FIX: Vorhandene Kategorie, Lagerort und Konfidenz für ReceiptReanalysisIdentity erhalten
                        category = item.category,
                        defaultStorage = item.storageLocation,
                        confidence = item.confidence,
                        rawText = item.notes.substringAfter("RAW:", "").substringBefore(" @").substringBefore(" #").ifBlank { item.name },
                        purchaseDate = item.purchaseDate,
                        pageIndex = item.pageIndex,
                        boundingBox = item.boundingBox,
                        normalizedBox = item.normalizedBox,
                        normalizedY = item.normalizedY
                    )
                }

                val aiProducts = try {
                    repo.analyzeReceiptText(
                        rawOcrText = textToAnalyze,
                        allowCloudFallback = resolvedApiKey != null,
                        // FIX: Original-Referenzen (ID, rawText, EAN) an KI-Analyse übergeben
                        existingProducts = existingAsProducts
                    )
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (e: Exception) {
                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Gemini-Aufruf fehlgeschlagen (${e.javaClass.simpleName}) – Offline-Fallback aktiv")
                    emptyList()
                }
                val filtered = aiProducts.filter { p ->
                    val u = p.name.uppercase(java.util.Locale.ROOT)
                    p.name.isNotBlank() && !KassenzettelParser.isNonFoodOrGarbage(u) && p.price in 0.05..100.0
                }

                if (filtered.isNotEmpty()) {
                    val (extractedDate, dateFound) = KassenzettelParser.extractDateWithFlag(textToAnalyze)
                    val targetDate = if (dateFound) extractedDate else detectedPurchaseDate.value
                    val dedupedAi = KassenzettelParser.reconcileDuplicatesAgainstTotal(
                        products = KassenzettelParser.deduplicateCrossPageProducts(
                            filtered.map { it.copy(purchaseDate = targetDate) },
                            confirmedOverlaps = lastImportConfirmedOverlaps
                        ),
                        extractedReceiptTotal = detectedReceiptTotal.value,
                        depositSum = detectedDepositSum.value,
                        discountSum = detectedDiscountSum.value
                    )
                    // FIX: Manuelle Produktkorrekturen (MANUAL > AI) auch im ImportPreviewDialog/FridgeViewModel vor der Anzeige anwenden und Original-EAN erhalten
                    val resolvedAi = applyManualCorrectionsToAiProducts(dao, currentItems, dedupedAi)
                    val changedCount = ReceiptScanViewModel.countProductImprovements(existingAsProducts, resolvedAi)
                    val bannerText = when {
                        changedCount == 0 -> ReceiptScanViewModel.NO_LOCAL_IMPROVEMENTS_MESSAGE
                        repo.lastUsedLocalGeminiNano -> "Lokal mit Gemini Nano optimiert ($changedCount Änderungen)."
                        else -> "KI-Auswertung abgeschlossen ($changedCount Änderungen)."
                    }
                    withContext(Dispatchers.Main) {
                        if (receiptSessionGeneration != sessionGen || stitchedReceiptText.value != beforeText) {
                            throw kotlinx.coroutines.CancellationException()
                        }
                        // FIX: receiptAnalysisMode und reanalysisSource einheitlich synchronisieren
                        val resolvedMode = when {
                            repo.lastUsedLocalGeminiNano -> com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_NANO
                            resolvedApiKey != null -> com.example.myapplication.data.ReceiptAnalysisMode.CLOUD_EXPLICIT
                            else -> com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER
                        }
                        setReceiptAnalysisMode(resolvedMode)
                        if (dateFound) {
                            detectedPurchaseDate.value = targetDate
                            isPurchaseDateDetected.value = true
                        }
                        // FIX: Artikelliste inline ohne Vollbild-Ladeoverlay ("Kassenbon wird analysiert...") aktualisieren.
                        if (changedCount > 0) {
                            val updatedCandidates = mergeReanalyzedCandidatesInline(currentItems, resolvedAi, targetDate)
                            reanalysisChanges.value = com.example.myapplication.data.ReceiptReanalysisDiffHelper
                                .computeFridgeItemChanges(currentItems, updatedCandidates)
                            importCandidates.value = updatedCandidates
                            recognizedCount.intValue = updatedCandidates.size
                            selectedItems.value = preserveReceiptSelection(selectedItems.value, currentItems.map { it.id }.toSet(), updatedCandidates.map { it.id })
                        } else {
                            reanalysisChanges.value = emptyList()
                        }
                        aiReanalysisNotice.value = bannerText
                    }
                } else {
                    // Stufe 2: Vollwertige lokale Offline-Neuauswertung OHNE API-Key
                    val learnedMap = try {
                        dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    val offlineResult = ReceiptScanViewModel.runLocalOfflineReanalysisWithContext(
                        context = applicationContext,
                        rawText = textToAnalyze,
                        existingProducts = existingAsProducts,
                        pageLines = cachedImportPageLines.toList(),
                        learnedCorrections = learnedMap,
                        existingReceiptTotal = detectedReceiptTotal.value,
                        existingDepositSum = detectedDepositSum.value,
                        existingDiscountSum = detectedDiscountSum.value
                    )
                    // FIX: Auch beim lokalen Offline-Fallback manuelle Korrekturen (MANUAL > DB/Parser) außerhalb des Main-Threads anwenden
                    val resolvedOfflineProducts = if (offlineResult.improvedCount > 0 && offlineResult.products.isNotEmpty()) {
                        applyManualCorrectionsToAiProducts(dao, currentItems, offlineResult.products)
                    } else {
                        offlineResult.products
                    }
                    withContext(Dispatchers.Main) {
                        if (receiptSessionGeneration != sessionGen || stitchedReceiptText.value != beforeText) {
                            throw kotlinx.coroutines.CancellationException()
                        }
                        // FIX: receiptAnalysisMode und reanalysisSource einheitlich synchronisieren
                        setReceiptAnalysisMode(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER)
                        if (offlineResult.dateDetected) {
                            detectedPurchaseDate.value = offlineResult.purchaseDate
                            isPurchaseDateDetected.value = true
                        }
                        // FIX: Bereits erkannte Bon-Summe und Rabatte niemals durch Artikel-Summe oder 0,00 überschreiben.
                        if (detectedReceiptTotal.value <= 0.0 && offlineResult.detectedTotal > 0.0) {
                            detectedReceiptTotal.value = offlineResult.detectedTotal
                        }
                        if (offlineResult.depositSum != 0.0) {
                            detectedDepositSum.value = offlineResult.depositSum
                        }
                        if (offlineResult.discountSum > 0.0) {
                            detectedDiscountSum.value = offlineResult.discountSum
                        }
                        if (offlineResult.improvedCount > 0 && resolvedOfflineProducts.isNotEmpty()) {
                            val updatedCandidates = mergeReanalyzedCandidatesInline(
                                currentItems,
                                resolvedOfflineProducts,
                                offlineResult.purchaseDate
                            )
                            reanalysisChanges.value = com.example.myapplication.data.ReceiptReanalysisDiffHelper
                                .computeFridgeItemChanges(currentItems, updatedCandidates)
                            importCandidates.value = updatedCandidates
                            recognizedCount.intValue = updatedCandidates.size
                            selectedItems.value = preserveReceiptSelection(selectedItems.value, currentItems.map { it.id }.toSet(), updatedCandidates.map { it.id })
                            aiReanalysisNotice.value = "Lokal ohne API optimiert (${offlineResult.improvedCount} Artikel/Namen verbessert)."
                        } else {
                            reanalysisChanges.value = emptyList()
                            aiReanalysisNotice.value = ReceiptScanViewModel.NO_LOCAL_IMPROVEMENTS_MESSAGE
                        }
                    }
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                AppLogger.log(
                    AppLogger.Level.WARN,
                    AppLogger.Category.PARSER,
                    "Lokale Neuauswertung Fehler (${e.javaClass.simpleName}: ${e.message ?: "unbekannt"})"
                )
                withContext(Dispatchers.Main) {
                    if (receiptSessionGeneration == sessionGen) {
                        aiReanalysisNotice.value = ReceiptScanViewModel.NO_LOCAL_IMPROVEMENTS_MESSAGE
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    if (receiptSessionGeneration == sessionGen) {
                        isAiReanalyzing.value = false
                    }
                }
            }
        }
    }

    // FIX: Führt Neuauswertungs-Ergebnisse ruhig inline in importCandidates zusammen, ohne bestehende Bilder oder den Vorschau-Dialog zu flackern.
    private fun mergeReanalyzedCandidatesInline(
        existing: List<FridgeItem>,
        updated: List<Product>,
        purchaseDateMillis: Long
    ): List<FridgeItem> {
        // FIX: Jede alte Zeile höchstens einmal zuordnen.
        val remaining = existing.toMutableList()
        return updated.map { p ->
            val match = takeReceiptMatch(remaining, p)
            val expiryDays = p.expiryDays ?: KassenzettelParser.estimateSmartExpiryDays(p.name)
            val dateFormatted = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date(purchaseDateMillis))
            val baseItem = match?.copy(
                name = p.name,
                price = p.price,
                quantity = p.quantity.toDouble(),
                unit = p.unit.ifBlank { match.unit },
                // FIX: EAN und Bildreferenz aus Original-Artikel erhalten, sofern KI keinen gültigen Wert liefert
                barcode = match.barcode?.takeIf { it.isNotBlank() } ?: p.barcode,
                imageUrl = match.imageUrl?.takeIf { it.isNotBlank() } ?: p.imageUrl,
                category = p.category.takeIf { it.isNotBlank() } ?: match.category,
                storageLocation = p.defaultStorage?.takeIf { it.isNotBlank() } ?: match.storageLocation,
                purchaseDate = purchaseDateMillis,
                expiryDate = purchaseDateMillis + expiryDays * 24L * 60L * 60L * 1000L,
                notes = if (match.notes.contains("#")) {
                    match.notes.replace(Regex("""#\d{2}\.\d{2}\.\d{4}"""), "#$dateFormatted")
                } else {
                    "${match.notes} #$dateFormatted".trim()
                }
            )?.apply {
                this.isDuplicate = match.isDuplicate
                this.confidence = match.confidence
                this.lastPrice = match.lastPrice
                this.pageIndex = p.pageIndex
                this.normalizedBox = p.normalizedBox ?: match.normalizedBox
                this.normalizedY = p.normalizedY ?: match.normalizedY
            } ?: FridgeItem(
                name = p.name,
                price = p.price,
                quantity = p.quantity.toDouble(),
                unit = p.unit,
                barcode = p.barcode,
                imageUrl = p.imageUrl,
                notes = (p.rawText?.let { "RAW:$it" } ?: "") + (p.supermarket?.let { " @$it" } ?: "") + " #$dateFormatted",
                purchaseDate = purchaseDateMillis,
                expiryDate = purchaseDateMillis + expiryDays * 24L * 60L * 60L * 1000L,
                storageLocation = if (ReceiptImportSanitizer.isNonFood(p.name) || ReceiptImportSanitizer.isPetFood(p.name)) "Vorratskammer" else (p.defaultStorage ?: "Kühlschrank")
            ).apply {
                this.confidence = p.confidence
                this.pageIndex = p.pageIndex
                this.normalizedBox = p.normalizedBox
                this.normalizedY = p.normalizedY
            }
            baseItem
        }
    }

    // FIX: Gemeinsamer Helfer zum Anwenden manueller Korrekturen (EAN aus Original-Artikel erhalten, MANUAL > AI)
    internal suspend fun applyManualCorrectionsToAiProducts(
        dao: FridgeItemDao,
        originalItems: List<FridgeItem>,
        aiProducts: List<Product>
    ): List<Product> = ProductLearningHelper.applyManualCorrectionsForImportPreview(
        dao = dao,
        originalItems = originalItems,
        aiProducts = aiProducts,
        matchOriginal = { remaining, product -> takeReceiptMatch(remaining, product) }
    )
    val currentIconIndex = mutableIntStateOf(1)
    val warnerMessages = mutableStateListOf<String>()
    val learnedCorrections = mutableStateMapOf<String, String>()
    val learnedEntriesMap = mutableStateMapOf<String, LearningEntry>()
    val shareCorrectionsEnabled = mutableStateOf(true)
    val syncedCorrectionsCount = mutableIntStateOf(0)
    val pendingCorrectionsCount = mutableIntStateOf(0)
    val isSyncingCorrections = mutableStateOf(false)

    init {
        viewModelScope.launch {
            dao.getAllLearningData().collect { list ->
                learnedCorrections.clear()
                learnedEntriesMap.clear()
                list.forEach {
                    learnedCorrections[it.rawName] = it.correctedName
                    learnedEntriesMap[it.rawName] = it
                }
            }
        }
        try {
            com.example.myapplication.data.RecallSyncWorker.schedulePeriodic(applicationContext)
            com.example.myapplication.data.RecallSyncWorker.syncImmediately(applicationContext)
            viewModelScope.launch(Dispatchers.IO) {
                recallDao.insertRecalls(com.example.myapplication.data.RecallSyncWorker.getCuratedRecalls())
            }
        } catch (_: Exception) {}
        loadRescuePlan()
    }

    val rescuePlanDays = MutableStateFlow<List<RescuePlanDay>>(emptyList())

    fun loadRescuePlan() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val items = dao.getAllFridgeItems().first()
                val sorted = items.filter { it.expiryDate != null && !it.isDeleted }
                    .sortedBy { it.expiryDate ?: Long.MAX_VALUE }
                    .take(9)

                if (sorted.isEmpty()) {
                    rescuePlanDays.value = emptyList()
                    return@launch
                }

                val chunks = sorted.chunked(maxOf(1, (sorted.size + 2) / 3))
                val days = chunks.mapIndexed { index, chunk ->
                    val dayNum = index + 1
                    val names = chunk.joinToString(", ") { it.name }
                    val query = chunk.take(3).joinToString(" ") { it.name }
                    RescuePlanDay(
                        dayNumber = dayNum,
                        title = names,
                        items = chunk,
                        chefkochQuery = query
                    )
                }
                rescuePlanDays.value = days
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Laden des Rettungsplans", e)
                rescuePlanDays.value = emptyList()
            }
        }
    }

    fun addMissingIngredientsForRescue(day: RescuePlanDay, context: Context) {
        viewModelScope.launch {
            try {
                val basicEssentials = listOf("Salz", "Pfeffer", "Öl", "Zwiebeln", "Knoblauch")
                basicEssentials.forEach { basic ->
                    addToShoppingList(ShoppingItem(name = basic, quantity = 1, unit = "Stk."))
                }
                day.items.forEach { item ->
                    addToShoppingList(ShoppingItem(name = item.name, quantity = 1, unit = item.unit))
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Zutaten für Tag ${day.dayNumber} auf die Einkaufsliste gesetzt!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Hinzufügen fehlender Zutaten", e)
            }
        }
    }

    val filterCategory = mutableStateOf<String?>(null)
    val filterLocation = mutableStateOf<String?>(null)
    val filterFavoritesOnly = mutableStateOf(false)
    val sortOrder = mutableStateOf("expiry") // "name", "price", "expiry", "location", "category"

    // FIX: Komplexe Listen-Logik strikt ins ViewModel ausgelagert (AppState-Muster), um Compose-Lags und Recompositions zu verhindern.
    val displayedFridgeItems: StateFlow<List<FridgeItem>> = combine(
        allFridgeItems,
        snapshotFlow {
            FridgeFilterCriteria(
                householdId = currentHouseholdId.value,
                searchInput = searchInput.value,
                filterExpiryDays = filterExpiryDays.intValue,
                filterCategory = filterCategory.value,
                filterLocation = filterLocation.value,
                filterFavoritesOnly = filterFavoritesOnly.value,
                sortOrder = sortOrder.value
            )
        }
    ) { items, criteria ->
        val now = System.currentTimeMillis()

        items.filter { item ->
            val matchesHousehold = item.householdId == criteria.householdId || criteria.householdId == "default"
            val matchesSearch = criteria.searchInput.isBlank() || item.name.contains(criteria.searchInput, ignoreCase = true)
            // FIX: MHD-Filter auf lokale Kalendertage vereinheitlicht (MHD == heute nicht als abgelaufen klassifizieren)
            val matchesExpiry = InventoryFilters.matchesExpiry(item.expiryDate, criteria.filterExpiryDays, now)
            val matchesCategoryFilter = when (criteria.filterCategory) {
                null, "Alle Kategorien" -> true
                "Protein" -> item.protein >= 10.0
                "LowCarb" -> item.sugar in 0.0..5.0
                "Vegan" -> item.isVegan
                else -> item.category.equals(criteria.filterCategory, ignoreCase = true)
            }
            val locFilter = criteria.filterLocation
            val matchesLocation = if (locFilter == "BALD_ABLAUFEND") {
                // FIX: Bald-ablaufend-Filter auf lokale Kalendertage vereinheitlicht
                InventoryFilters.matchesExpiry(item.expiryDate, 3, now)
            } else {
                locFilter == null || item.storageLocation.equals(locFilter, ignoreCase = true)
            }
            val matchesFavorite = !criteria.filterFavoritesOnly || item.isFavorite
            matchesHousehold && matchesSearch && matchesExpiry && matchesCategoryFilter && matchesLocation && matchesFavorite
        }.let { filtered ->
            when (criteria.sortOrder) {
                "name" -> filtered.sortedBy { it.name.lowercase() }
                "price" -> filtered.sortedByDescending { it.price }
                "location" -> filtered.sortedBy { it.storageLocation.lowercase() }
                "category" -> filtered.sortedBy { it.category }
                "protein" -> filtered.sortedByDescending { it.protein }
                else -> filtered.sortedBy { it.expiryDate ?: Long.MAX_VALUE }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val freshnessUiState: StateFlow<FreshnessUiState> = displayedFridgeItems.map { items ->
        val total = items.size
        if (total == 0) return@map FreshnessUiState()

        val now = System.currentTimeMillis()

        // FIX: MHD-Zähler auf lokale Kalendertage vereinheitlicht (MHD == heute zählt als bald fällig, nicht abgelaufen)
        val expiredCount = items.count { it.expiryDate?.let { expiry -> ExpiryDateHelper.isExpired(expiry, now) } == true }
        val expiringCount = items.count { it.expiryDate?.let { expiry -> ExpiryDateHelper.isExpiringSoon(expiry, 3, now) } == true }
        val freshCount = (total - expiredCount - expiringCount).coerceAtLeast(0)
        val freshPct = if (total > 0) ((freshCount.toDouble() / total) * 100).toInt() else 100

        FreshnessUiState(
            totalCount = total,
            freshCount = freshCount,
            expiringCount = expiringCount,
            expiredCount = expiredCount,
            freshPercentage = freshPct
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FreshnessUiState()
    )

    val shelfGroupedFridgeItems: StateFlow<Map<String, List<FridgeItem>>> = displayedFridgeItems.map { items ->
        items.groupBy { it.storageLocation }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyMap()
    )

    // FIX: App Shortcuts (Quick Actions) für Kassenbon-Scan und Einkaufsliste sowie App-Tour-Trigger implementiert.
    val targetSelectedTab = mutableStateOf<Int?>(null)
    val shouldOpenReceiptScanner = mutableStateOf(false)
    val shouldStartTour = mutableStateOf(false)

    val viewMode = mutableStateOf("list") // "list", "grid", "gallery", "kanban", "calendar", "tree", "carousel"
    val showNutritionalDetails = mutableStateOf(false)

    val billingManager = BillingManager(applicationContext, viewModelScope)

    val allShoppingItems = dao.getAllShoppingItems()
    val householdSize = mutableIntStateOf(1)

    val selectedDietProfile = mutableStateOf("Standard")
    val allergenWarnings = mutableStateListOf<String>()

    val useLocalAIFilter = mutableStateOf(false)

    val unknownBarcodeForPhoto = mutableStateOf<String?>(null)

    val nfcScannedId = mutableStateOf<String?>(null)
    val showNfcDialog = mutableStateOf(false)

    val activeRecalls = mutableStateListOf<String>()



    fun syncWithWebservice() {
        viewModelScope.launch {
            com.example.myapplication.data.SyncManager.syncWithWebservice(applicationContext, dao)
        }
    }

    private fun runAutomaticRecallCheck() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Prüfe Lebensmittelwarnungen (BundesAPI)...", "", null)
                // Die BundesAPI fragt alle Warnungen ab
                val response = httpClient.get("https://lebensmittelwarnung.bundesapi.de/api/v1/warnings")
                val responseText = response.bodyAsText()

                // Da das Format schwankt, lesen wir alle Titel/Warnungen per Regex/JSON String-Suche aus
                val items = allFridgeItems.first()
                if (items.isEmpty()) {
                    com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Lebensmittelwarnungen geprüft")
                    return@launch
                }

                val foundWarnings = mutableSetOf<String>()

                for (item in items) {
                    val searchTerms = item.name.lowercase().split(" ").filter { it.length > 3 }
                    if (searchTerms.isEmpty()) continue

                    // Simple textbasierte Suche im JSON Response
                    if (searchTerms.any { responseText.lowercase().contains(it) } || responseText.lowercase().contains(item.name.lowercase())) {
                        foundWarnings.add("⚠️ Rückruf-Verdacht für: ${item.name}!\nBitte prüfe die offizielle Seite (lebensmittelwarnung.de).")
                    }
                }

                withContext(Dispatchers.Main) {
                    if (foundWarnings.isNotEmpty()) {
                        activeRecalls.addAll(foundWarnings)
                    }
                }
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Lebensmittelwarnungen geprüft")
            } catch (e: Exception) {
                // Fallback: Wenn die BundesAPI down ist, scrapen wir die offizielle Seite
                try {
                    val document = Jsoup.connect("https://www.lebensmittelwarnung.de/").get()
                    val text = document.text().lowercase()
                    val items = allFridgeItems.first()

                    val foundWarnings = mutableSetOf<String>()
                    for (item in items) {
                        if (item.name.length > 3 && text.contains(item.name.lowercase())) {
                            foundWarnings.add("⚠️ Rückruf-Verdacht für: ${item.name}!\nAuf lebensmittelwarnung.de gelistet.")
                        }
                    }
                    withContext(Dispatchers.Main) {
                        activeRecalls.addAll(foundWarnings)
                    }
                    com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Lebensmittelwarnungen geprüft")
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }
        }
    }

    fun handleNfcDiscovery(tagId: String) {
        viewModelScope.launch {
            nfcScannedId.value = tagId
            val items = allFridgeItems.first()
            val existingItem = items.find { it.nfcTagId == tagId }
            if (existingItem != null) {
                if (existingItem.storageLocation == "Gefrierfach") {
                    consumeItem(existingItem)
                    Toast.makeText(applicationContext, "${existingItem.name} ausgebucht!", Toast.LENGTH_SHORT).show()
                } else {
                    dealAlertItem.value = Pair("Inhalt: ${existingItem.name}", "Gefrierdose")
                }
            } else {
                showNfcDialog.value = true
            }
        }
    }

    fun linkNfcTagToItem(item: FridgeItem) {
        val tagId = nfcScannedId.value ?: return
        viewModelScope.launch {
            dao.updateItem(item.copy(nfcTagId = tagId))
            showNfcDialog.value = false
            nfcScannedId.value = null
        }
    }

    val predictiveShoppingList: Flow<List<ShoppingItem>> = combine(
        allFridgeItems,
        recommendations
    ) { inventory, patterns ->
        patterns.filter { pattern ->
            val inInventory = inventory.any { it.name.contains(pattern.itemName, true) }
            val predictionDue = pattern.predictedNextNeed < System.currentTimeMillis() + TimeUnit.DAYS.toMillis(4)
            !inInventory || predictionDue
        }.map { ShoppingItem(name = it.itemName, quantity = 1, unit = it.unit) }
    }

    private val httpClient = HttpClient(OkHttp) {
        install(ContentNegotiation) { kotlinx.serialization.json.Json { ignoreUnknownKeys = true } }
    }
    private val offerRepository = com.example.myapplication.data.OfferRepository(httpClient)
    private val geminiRepository = GeminiRepository(applicationContext)

    private val _isGeminiNanoSupported = MutableStateFlow(geminiRepository.isGeminiNanoSupported(applicationContext))
    val isGeminiNanoSupported: StateFlow<Boolean> = _isGeminiNanoSupported.asStateFlow()

    val useGeminiNano = mutableStateOf(false)

    fun checkGeminiNanoSupport(): Boolean {
        val supported = geminiRepository.isGeminiNanoSupported(applicationContext)
        _isGeminiNanoSupported.value = supported
        if (!supported && useGeminiNano.value) {
            setUseGeminiNano(false)
        }
        return supported
    }

    fun setUseGeminiNano(enabled: Boolean) {
        val allowed = enabled && isGeminiNanoSupported.value
        useGeminiNano.value = allowed
        saveSetting("use_gemini_nano", allowed)
    }

    val dealAlertStores = mutableStateOf(setOf("Kaufland", "Lidl", "Rewe", "Aldi", "Edeka", "dm"))
    val dealAlertItem = mutableStateOf<Pair<String, String>?>(null)
    val dealSearchMethod = mutableIntStateOf(0)

    val currentOffers = mutableStateListOf<StoreOffer>()
    val showOfferAlert = mutableStateOf(false)
    val offerPopupInterval = mutableStateOf("DAILY")
    val lastOfferPopupTime = mutableStateOf(0L)
    val watchlist = mutableStateOf(setOf<String>())
    val userZipCode = mutableStateOf("07743")
    val userCity = mutableStateOf("Jena")
    val isGpsActive = mutableStateOf(false)

    fun updateLocation(zip: String, city: String = "") {
        userZipCode.value = zip
        if (city.isNotBlank()) userCity.value = city
        isGpsActive.value = false
        saveSetting("user_zip_code", zip)
        if (city.isNotBlank()) saveSetting("user_city", city)
        checkOffersForFavorites()
    }

    fun refreshLocationFromGps(context: Context) {
        viewModelScope.launch {
            val result = LocationHelper.detectLocation(context)
            userZipCode.value = result.zip
            userCity.value = result.city
            isGpsActive.value = result.isGps
            saveSetting("user_zip_code", result.zip)
            saveSetting("user_city", result.city)
            checkOffersForFavorites()
        }
    }

    fun toggleWatchlist(name: String) {
        val current = watchlist.value.toMutableSet()
        if (current.contains(name)) current.remove(name) else current.add(name)
        watchlist.value = current
        saveSetting("global_watchlist", current)
        checkOffersForFavorites()
    }

    fun checkOffersForFavorites() {
        viewModelScope.launch {
            try {
                isSyncing.value = true
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Suche aktuelle Wochenangebote...", "", null)
                val favoriteFridgeNames = allFridgeItems.first().filter { it.isFavorite }.map { it.name }
                val favoriteShoppingNames = dao.getAllShoppingItems().first().filter { it.isFavorite }.map { it.name }
                val allSearchItems = (favoriteFridgeNames + favoriteShoppingNames + watchlist.value).distinct()

                val offers = if (allSearchItems.isNotEmpty()) {
                    val found = offerRepository.checkLocalOffers(allSearchItems, userZipCode.value)
                        .filter { it.isCurrentlyValid() }
                    if (found.isNotEmpty()) found else offerRepository.getFallbackOffers(userZipCode.value)
                } else {
                    offerRepository.getFallbackOffers(userZipCode.value)
                }

                currentOffers.clear()
                currentOffers.addAll(offers)
                // FIX: Kein Angebots-Popup mehr für unbestätigte Vorlagen (Preis=0, Datum=0) auslösen
                val hasConfirmedOffers = offers.any { it.isVerified && it.price > 0.0 && it.validUntilTimestamp > 0L }
                if (hasConfirmedOffers && shouldShowOfferPopup()) {
                    showOfferAlert.value = true
                    markOfferPopupShown()
                }
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Wochenangebote geprüft")
            } catch (e: Exception) {
                currentOffers.clear()
                currentOffers.addAll(offerRepository.getFallbackOffers(userZipCode.value))
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Wochenangebote geprüft")
            } finally {
                isSyncing.value = false
            }
        }
    }

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val api = OpenFoodFactsApi.create()

    val recipeSuggestions = mutableStateListOf<String>()
    val isRecipeLoading = mutableStateOf(false)

    fun getRecipeSuggestions() {
        viewModelScope.launch {
            isRecipeLoading.value = true
            com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Generiere Rezeptvorschläge...", "", null)
            val inventory = allFridgeItems.first()
            val now = System.currentTimeMillis()
            // FIX: MHD-Prüfung für Rezeptvorschläge auf lokale Kalendertage vereinheitlicht
            val soonExpiring = inventory.filter {
                it.expiryDate?.let { expiry -> ExpiryCalendar.daysRemaining(expiry, now) <= 3 } == true
            }

            val suggestions = mutableListOf<String>()
            if (soonExpiring.isNotEmpty()) {
                val names = soonExpiring.map { it.name }.distinct()
                suggestions.add("Express-Pfanne mit ${names.take(2).joinToString(" & ")}")
                suggestions.add("Kühlschrank-Resteauflauf")
                suggestions.add("Bunter Mix-Salat mit ${names.last()}")
            } else {
                suggestions.add("Basis-Rezept: Pasta Aglio e Olio")
                suggestions.add("Gemüse-Quiche")
            }

            recipeSuggestions.clear()
            recipeSuggestions.addAll(suggestions)
            isRecipeLoading.value = false
            com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Rezeptvorschläge geladen")
        }
    }

    val swipeLeftAction = mutableStateOf("Müll")
    val swipeRightAction = mutableStateOf("Verbraucht")
    val swipeUpAction = mutableStateOf("Favorit")
    val swipeDownAction = mutableStateOf("Geöffnet")
    // FIX: Einstellungs-Option und dynamische Umschaltung für die 5 verschiedenen App-Design-Stile implementiert.
    val appDesignStyle = mutableStateOf(SettingsViewModel.DESIGN_STYLE_FRIDGE_3D)

    fun syncSettings() {
        val prefs = applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        appDesignStyle.value = prefs.getString(SettingsViewModel.PREF_APP_DESIGN_STYLE, SettingsViewModel.DESIGN_STYLE_FRIDGE_3D) ?: SettingsViewModel.DESIGN_STYLE_FRIDGE_3D
        themeColor.value = Color(prefs.getInt("theme_color", Color(0xFF4CAF50).toArgb()))
        expiryWarningDays.intValue = prefs.getInt("expiry_warning", 3)
        itemSpacing.intValue = prefs.getInt("item_spacing", 8)
        isCompactMode.value = prefs.getBoolean("is_compact", false)
        cardCornerRadius.intValue = prefs.getInt("corner_radius", 12)
        householdSize.intValue = prefs.getInt("household_size", 1)
        useLocalAIFilter.value = prefs.getBoolean("use_ai_filter", false)
        useGeminiNano.value = prefs.getBoolean("use_gemini_nano", false) && isGeminiNanoSupported.value
        currentIconIndex.intValue = prefs.getInt("app_icon_index", 4)
        favoriteIconName.value = prefs.getString("favorite_icon_name", "Star") ?: "Star"
        selectedDietProfile.value = prefs.getString("diet_profile", "Standard") ?: "Standard"
        currentHouseholdId.value = prefs.getString("current_household", "default") ?: "default"
        currentUserRole.value = prefs.getString("user_role", "Erwachsener") ?: "Erwachsener"
        favoriteIconColor.value = Color(prefs.getInt("favorite_icon_color", Color(0xFFFFB300).toArgb()))

        val savedWatchlist = prefs.getStringSet("global_watchlist", emptySet()) ?: emptySet()
        watchlist.value = savedWatchlist

        swipeLeftAction.value = prefs.getString("swipe_left_action", "Müll") ?: "Müll"
        swipeRightAction.value = prefs.getString("swipe_right_action", "Verbraucht") ?: "Verbraucht"
        swipeUpAction.value = prefs.getString("swipe_up_action", "Favorit") ?: "Favorit"
        swipeDownAction.value = prefs.getString("swipe_down_action", "Geöffnet") ?: "Geöffnet"

        val allergenList = prefs.getStringSet("allergen_warnings", emptySet()) ?: emptySet()
        allergenWarnings.clear()
        allergenWarnings.addAll(allergenList)

        shareCorrectionsEnabled.value = prefs.getBoolean("share_corrections_enabled", true)
        syncedCorrectionsCount.intValue = prefs.getInt("synced_corrections_count", 0)
        userZipCode.value = prefs.getString("user_zip_code", "07743") ?: "07743"
        userCity.value = prefs.getString("user_city", "Jena") ?: "Jena"
        offerPopupInterval.value = prefs.getString("offer_popup_interval", "DAILY") ?: "DAILY"
        lastOfferPopupTime.value = prefs.getLong("last_offer_popup_time", 0L)
        updatePendingCorrectionsCount()
    }

    init {
        syncSettings()
        runAutomaticRecallCheck()
        billingManager.startConnection()
        viewModelScope.launch {
            com.example.myapplication.data.SyncManager.syncWithWebservice(applicationContext, dao)
            checkOffersForFavorites()
            if (shareCorrectionsEnabled.value) {
                syncPendingCorrections()
            }
        }
    }

    private fun saveSetting(key: String, value: Any) {
        val prefs = applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
        when (value) {
            is Int -> prefs.putInt(key, value)
            is Long -> prefs.putLong(key, value)
            is String -> prefs.putString(key, value)
            is Boolean -> prefs.putBoolean(key, value)
            is Set<*> -> @Suppress("UNCHECKED_CAST") prefs.putStringSet(key, value as Set<String>)
        }
        prefs.apply()
    }

    fun setThemeColor(color: Color) { themeColor.value = color; saveSetting("theme_color", color.toArgb()) }

    fun setAppDesignStyle(style: String) {
        appDesignStyle.value = style
        saveSetting(SettingsViewModel.PREF_APP_DESIGN_STYLE, style)
    }

    fun setAppIcon(context: Context, index: Int) {
        if (!LauncherIconVariants.isValid(index)) return
        currentIconIndex.intValue = index
        saveSetting("app_icon_index", index)

        viewModelScope.launch(Dispatchers.IO) {
            val pm = context.packageManager
            val packageName = context.packageName

            for (i in 1..LauncherIconVariants.count) {
                val aliasClassName = LauncherIconVariants.aliasClassName(packageName, i)
                val componentName = ComponentName(packageName, aliasClassName)
                val newState = if (i == index) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                try {
                    pm.setComponentEnabledSetting(
                        componentName,
                        newState,
                        PackageManager.DONT_KILL_APP
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
    fun setFavoriteIconColor(color: Color) { favoriteIconColor.value = color; saveSetting("favorite_icon_color", color.toArgb()) }
    fun setCompactMode(enabled: Boolean) { isCompactMode.value = enabled; saveSetting("is_compact", enabled) }
    fun setCardCornerRadius(radius: Int) { cardCornerRadius.intValue = radius; saveSetting("corner_radius", radius) }
    fun setExpiryWarningDays(days: Int) { expiryWarningDays.intValue = days; saveSetting("expiry_warning", days) }
    fun setHouseholdSize(size: Int) { householdSize.intValue = size; saveSetting("household_size", size) }
    fun setFavoriteIcon(name: String) { favoriteIconName.value = name; saveSetting("favorite_icon_name", name) }
    fun setDietProfile(profile: String) { selectedDietProfile.value = profile; saveSetting("diet_profile", profile) }
    fun setSwipeLeftAction(action: String) { swipeLeftAction.value = action; saveSetting("swipe_left_action", action) }
    fun setSwipeRightAction(action: String) { swipeRightAction.value = action; saveSetting("swipe_right_action", action) }
    fun setSwipeUpAction(action: String) { swipeUpAction.value = action; saveSetting("swipe_up_action", action) }
    fun setSwipeDownAction(action: String) { swipeDownAction.value = action; saveSetting("swipe_down_action", action) }
    fun toggleAllergenWarning(allergen: String) {
        if (allergenWarnings.contains(allergen)) allergenWarnings.remove(allergen) else allergenWarnings.add(allergen)
        saveSetting("allergen_warnings", allergenWarnings.toSet())
    }

    fun setShareCorrectionsEnabled(enabled: Boolean) {
        shareCorrectionsEnabled.value = enabled
        saveSetting("share_corrections_enabled", enabled)
    }

    fun setOfferPopupInterval(interval: String) {
        offerPopupInterval.value = interval
        saveSetting("offer_popup_interval", interval)
    }

    fun markOfferPopupShown() {
        val now = System.currentTimeMillis()
        lastOfferPopupTime.value = now
        saveSetting("last_offer_popup_time", now)
    }

    fun shouldShowOfferPopup(): Boolean {
        val isTutorialCompleted = applicationContext
            .getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getBoolean("tutorial_completed", false)
        if (!isTutorialCompleted) return false

        val now = System.currentTimeMillis()
        val last = lastOfferPopupTime.value
        val diff = now - last

        return when (offerPopupInterval.value) {
            "ALWAYS" -> true
            "DAILY" -> diff >= 24 * 60 * 60 * 1000L
            "WEEKLY" -> diff >= 7 * 24 * 60 * 60 * 1000L
            "NEVER" -> false
            else -> diff >= 24 * 60 * 60 * 1000L
        }
    }

    private fun getPendingCorrectionsFile(): File {
        return File(applicationContext.filesDir, "pending_corrections.json")
    }

    fun updatePendingCorrectionsCount() {
        val file = getPendingCorrectionsFile()
        if (!file.exists()) {
            pendingCorrectionsCount.intValue = 0
            return
        }
        try {
            val content = file.readText()
            val type = object : TypeToken<List<Map<String, Any>>>() {}.type
            val list: List<Map<String, Any>> = Gson().fromJson(content, type) ?: emptyList()
            pendingCorrectionsCount.intValue = list.size
        } catch (e: Exception) {
            pendingCorrectionsCount.intValue = 0
        }
    }

    fun queuePendingCorrection(
        rawName: String,
        cleanName: String,
        unit: String = "Stk.",
        category: String = "Vorrat",
        storageLocation: String = "Kühlschrank",
        supermarket: String = ""
    ) {
        if (rawName.isBlank() || cleanName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val file = getPendingCorrectionsFile()
                val list = mutableListOf<Map<String, Any>>()
                if (file.exists()) {
                    try {
                        val content = file.readText()
                        val type = object : TypeToken<List<Map<String, Any>>>() {}.type
                        val existing: List<Map<String, Any>>? = Gson().fromJson(content, type)
                        if (existing != null) list.addAll(existing)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                list.removeAll { it["rawName"]?.toString()?.equals(rawName, ignoreCase = true) == true }
                list.add(mapOf(
                    "rawName" to rawName.trim(),
                    "cleanName" to cleanName.trim(),
                    "unit" to unit,
                    "category" to category,
                    "storageLocation" to storageLocation,
                    "supermarket" to supermarket,
                    "timestamp" to System.currentTimeMillis()
                ))

                file.writeText(Gson().toJson(list))
                withContext(Dispatchers.Main) {
                    pendingCorrectionsCount.intValue = list.size
                }

                if (shareCorrectionsEnabled.value) {
                    syncPendingCorrections()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun syncPendingCorrections(onResult: ((Boolean, Int) -> Unit)? = null) {
        if (isSyncingCorrections.value) return
        viewModelScope.launch(Dispatchers.IO) {
            isSyncingCorrections.value = true
            try {
                val file = getPendingCorrectionsFile()
                if (!file.exists()) {
                    withContext(Dispatchers.Main) {
                        pendingCorrectionsCount.intValue = 0
                        onResult?.invoke(true, 0)
                        isSyncingCorrections.value = false
                    }
                    return@launch
                }
                val content = file.readText()
                val type = object : TypeToken<List<Map<String, Any>>>() {}.type
                val pendingList: List<Map<String, Any>> = Gson().fromJson(content, type) ?: emptyList()
                if (pendingList.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        pendingCorrectionsCount.intValue = 0
                        onResult?.invoke(true, 0)
                        isSyncingCorrections.value = false
                    }
                    return@launch
                }

                val synced = com.example.myapplication.data.SyncManager.syncCorrections(applicationContext, pendingList)
                if (synced > 0) {
                    file.delete()
                    withContext(Dispatchers.Main) {
                        syncedCorrectionsCount.intValue += synced
                        pendingCorrectionsCount.intValue = 0
                        saveSetting("synced_corrections_count", syncedCorrectionsCount.intValue)
                        onResult?.invoke(true, synced)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(false, 0)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    onResult?.invoke(false, 0)
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isSyncingCorrections.value = false
                }
            }
        }
    }

    fun exportCorrectionsJson(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allLearning = dao.getAllLearningDataSync()
                val file = File(context.cacheDir, "receipt_corrections_export.json")
                file.writeText(Gson().toJson(allLearning))
                withContext(Dispatchers.Main) {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Korrekturen exportieren"))
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Export fehlgeschlagen: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun syncData() {
        viewModelScope.launch {
            isSyncing.value = true
            try {
                val items = dao.getAllFridgeItems().first()
                val totalCount = items.size
                var completedCount = 0
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Aktualisiere Vorrat & Bilder (0/$totalCount)...", "", 0.0f)
                val semaphore = Semaphore(3)

                coroutineScope {
                    items.map { item ->
                        launch(Dispatchers.IO) {
                            semaphore.withPermit {
                                var updatedItem = enrichItemWithSmartLogic(item)

                                if (updatedItem.imageUrl == null || updatedItem.brand == null) {
                                    updatedItem = enrichProductDetails(updatedItem)
                                }

                                if (updatedItem != item) {
                                    dao.updateItem(updatedItem)
                                }
                                completedCount++
                                val progressVal = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 1.0f
                                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Aktualisiere Vorrat & Bilder ($completedCount/$totalCount)...", "", progressVal)
                            }
                        }
                    }
                }

                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Vorrat & Bilder aktualisiert")
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "Daten aktualisiert & Bilder geladen!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Sync", e)
            } finally {
                isSyncing.value = false
            }
        }
    }

    fun toggleDealAlertStore(store: String) {
        val current = dealAlertStores.value.toMutableSet()
        if (current.contains(store)) current.remove(store) else current.add(store)
        dealAlertStores.value = current
    }

    fun checkFavoritesForDeals() {
        viewModelScope.launch {
            val favs = allFridgeItems.first().filter { it.isFavorite }
            if (favs.isNotEmpty()) {
                val offers = offerRepository.checkLocalOffers(favs.map { it.name })
                if (offers.isNotEmpty()) dealAlertItem.value = Pair(offers[0].title, offers[0].retailer)
            }
        }
    }

    fun setDealSearchMethod(method: Int) {
        dealSearchMethod.intValue = method
        val workManager = WorkManager.getInstance(applicationContext)
        if (method == 0) workManager.cancelUniqueWork("DealSearchWorker") else {
            val data = workDataOf("METHOD" to method)
            val workRequest = PeriodicWorkRequestBuilder<DealWorker>(12, TimeUnit.HOURS).setInputData(data).build()
            workManager.enqueueUniquePeriodicWork("DealSearchWorker", ExistingPeriodicWorkPolicy.UPDATE, workRequest)
        }
    }

    fun toggleFavorite(item: FridgeItem) { 
        viewModelScope.launch { 
            val newFavStatus = !item.isFavorite
            dao.updateItem(item.copy(isFavorite = newFavStatus))
            val current = watchlist.value.toMutableSet()
            if (newFavStatus) {
                current.add(item.name)
            } else {
                current.remove(item.name)
            }
            watchlist.value = current
            saveSetting("global_watchlist", current)
            if (newFavStatus) {
                checkOffersForFavorites()
            }
        } 
    }

    fun toggleShoppingItemFavorite(item: ShoppingItem) {
        viewModelScope.launch {
            val newFavStatus = !item.isFavorite
            dao.insertShoppingItem(item.copy(isFavorite = newFavStatus))
            val current = watchlist.value.toMutableSet()
            if (newFavStatus) {
                current.add(item.name)
            } else {
                current.remove(item.name)
            }
            watchlist.value = current
            saveSetting("global_watchlist", current)
            if (newFavStatus) {
                checkOffersForFavorites()
            }
        }
    }
    fun toggleSelection(id: String) { val current = selectedItems.value; selectedItems.value = if (current.contains(id)) current - id else current + id }

    fun discardImportCandidate(item: FridgeItem) {
        importCandidates.value -= item
    }

    fun analyzePhotoForItems(bitmap: Bitmap) {
        viewModelScope.launch {
            val products = geminiRepository.analyzeFridgePhoto(listOf(bitmap))
            handleScannedProducts(products, "PHOTO")
        }
    }

    fun toggleShoppingItem(item: ShoppingItem) {
        viewModelScope.launch {
            dao.insertShoppingItem(item.copy(isChecked = !item.isChecked))
        }
    }

    fun setShoppingItemChecked(item: ShoppingItem, checked: Boolean) {
        viewModelScope.launch {
            dao.insertShoppingItem(item.copy(isChecked = checked))
        }
    }

    fun getBudget(monthYear: String) = dao.getBudget(monthYear)

    fun extractRawName(item: FridgeItem): String {
        return if (item.notes.contains("RAW:")) {
            item.notes.substringAfter("RAW:").substringBefore(" @").substringBefore(" #").trim()
        } else {
            item.name.trim()
        }
    }

    fun ignoreCandidate(item: FridgeItem) {
        val rawName = extractRawName(item)
        if (rawName.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                val updated = LearningEntry(rawName = rawName, correctedName = "___IGNORE___")
                dao.insertLearningEntry(updated)
                withContext(Dispatchers.Main) {
                    learnedCorrections[rawName] = "___IGNORE___"
                    learnedEntriesMap[rawName] = updated
                }
            }
        }
        importCandidates.value -= item
    }

    fun updateCandidateName(candidateId: String, newName: String) {
        importCandidates.value = importCandidates.value.map {
            if (it.id == candidateId) {
                it.copy(name = newName).apply {
                    this.isDuplicate = it.isDuplicate
                    this.confidence = 1.0f
                    this.pageIndex = it.pageIndex
                    this.normalizedBox = it.normalizedBox
                    this.normalizedY = it.normalizedY
                }
            } else it
        }
    }

    fun updateCandidateImageUrl(candidateId: String, newImageUrl: String) {
        importCandidates.value = importCandidates.value.map {
            if (it.id == candidateId) {
                it.copy(imageUrl = newImageUrl).apply {
                    this.isDuplicate = it.isDuplicate
                    this.confidence = it.confidence
                    this.pageIndex = it.pageIndex
                    this.normalizedBox = it.normalizedBox
                    this.normalizedY = it.normalizedY
                }
            } else it
        }
    }

    fun updateCandidateDetails(candidateId: String, newName: String? = null, newImageUrl: String? = null) {
        importCandidates.value = importCandidates.value.map { candidate ->
            if (candidate.id == candidateId) {
                candidate.copy(
                    name = newName?.takeIf { it.isNotBlank() } ?: candidate.name,
                    imageUrl = newImageUrl?.takeIf { it.isNotBlank() } ?: candidate.imageUrl
                )
            } else candidate
        }
    }

    fun teachItemCorrection(oldItem: FridgeItem, newName: String? = null, newLocation: String? = null, newCategory: String? = null, newUnit: String? = null) {
        val rawName = extractRawName(oldItem)
        val finalNewName = newName?.trim() ?: oldItem.name.trim()

        if (rawName.isNotBlank() && (finalNewName != rawName || newLocation != null || newCategory != null)) {
            viewModelScope.launch(Dispatchers.IO) {
                val existing = dao.getLearningEntry(rawName)
                val updated = LearningEntry(
                    rawName = rawName,
                    correctedName = finalNewName,
                    defaultStorageLocation = newLocation ?: existing?.defaultStorageLocation ?: oldItem.storageLocation,
                    defaultCategory = newCategory ?: existing?.defaultCategory ?: oldItem.category,
                    defaultUnit = newUnit ?: existing?.defaultUnit ?: oldItem.unit,
                    usageCount = (existing?.usageCount ?: 0) + 1
                )
                dao.insertLearningEntry(updated)

                val userLearned = UserLearnedCorrection(
                    receiptRawText = rawName,
                    correctedName = finalNewName
                )
                dao.insertUserLearnedCorrection(userLearned)

                withContext(Dispatchers.Main) {
                    learnedCorrections[rawName] = updated.correctedName
                    learnedEntriesMap[rawName] = updated
                    ReceiptImportSanitizer.addLearnedCorrection(rawName, finalNewName)
                }

                queuePendingCorrection(
                    rawName = rawName,
                    cleanName = finalNewName,
                    unit = updated.defaultUnit ?: "Stk.",
                    category = updated.defaultCategory ?: "Vorrat",
                    storageLocation = updated.defaultStorageLocation ?: "Kühlschrank",
                    supermarket = oldItem.supermarket ?: ""
                )
            }
        }
    }

    fun teachNewName(oldItem: FridgeItem, newName: String) {
        teachItemCorrection(oldItem, newName = newName)
    }

    fun toggleDonation(item: FridgeItem) {
        viewModelScope.launch {
            dao.updateItem(item.copy(isDonationCandidate = !item.isDonationCandidate))
        }
    }

    fun getPriceHistory(itemId: String) = dao.getPriceHistory(itemId)

    fun openItem(item: FridgeItem) {
        viewModelScope.launch {
            val threeDaysMillis = 3L * 24 * 60 * 60 * 1000L
            val now = System.currentTimeMillis()
            // FIX: MHD beim Anbrechen nicht blind verlängern, sondern kürzeres Datum wählen
            val newExpiry = item.expiryDate?.let { minOf(it, now + threeDaysMillis) } ?: (now + threeDaysMillis)
            dao.updateItem(item.copy(
                isOpened = true,
                openedDate = now,
                expiryDate = newExpiry,
                consumptionAfterOpeningDays = 3
            ))
            logAction("Angebrochen", item.name)
        }
    }

    fun markAsOpened(item: FridgeItem) {
        openItem(item)
    }
    fun clearInventory() { viewModelScope.launch { dao.deleteAll() } }

    fun loadProductLexicon() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Lade Produktlexikon...", "", null)
                val json = applicationContext.assets.open("product_lexicon.json").bufferedReader().use { it.readText() }
                val type = object : com.google.gson.reflect.TypeToken<List<LexiconEntry>>() {}.type
                val entries: List<LexiconEntry> = com.google.gson.Gson().fromJson(json, type)
                entries.forEach { entry ->
                    dao.insertLearningEntry(LearningEntry(rawName = entry.raw, correctedName = entry.corrected))
                }
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Produktlexikon geladen")
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Lexicon loading failed", e)
            }
        }
    }

    data class LexiconEntry(val raw: String, val corrected: String)

    fun exportBackup(context: Context) {
        viewModelScope.launch {
            com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Erstelle Datensicherung...", "", null)
            val items = dao.getAllFridgeItems().first()
            val wasted = dao.getAllWastedItems().first()
            val backupData = mapOf("fridgeItems" to items, "wasted" to wasted)
            val json = Gson().toJson(backupData)

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, json)
                val date = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date())
                // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
                putExtra(Intent.EXTRA_SUBJECT, "FridgeSave Backup $date")
            }
            context.startActivity(Intent.createChooser(intent, "Backup speichern"))
            com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Datensicherung erfolgreich erstellt")
        }
    }
    fun restoreBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Stelle Datensicherung wieder her...", "", null)
                val inputStream = context.contentResolver.openInputStream(uri)
                val reader = inputStream?.bufferedReader()
                val json = reader?.readText()
                inputStream?.close()

                if (json != null) {
                    val type = object : TypeToken<Map<String, Any>>() {}.type
                    val data: Map<String, Any> = Gson().fromJson(json, type)

                    val itemsRaw = data["fridgeItems"] ?: data["items"]
                    val itemsJson = Gson().toJson(itemsRaw)
                    val itemsType = object : TypeToken<List<FridgeItem>>() {}.type
                    val items: List<FridgeItem> = Gson().fromJson(itemsJson, itemsType)

                    val restored = dao.restoreInventory(items)
                    val status = "$restored Artikel wiederhergestellt, ${items.size - restored} Konflikte übersprungen"
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, status, Toast.LENGTH_LONG).show()
                    }
                    com.example.myapplication.data.BackgroundTaskMonitor.finishTask(status)
                }
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Backup Fehler", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Fehler beim Laden des Backups", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun setHouseholdId(householdId: String) {
        viewModelScope.launch {
            val items = allFridgeItems.first()
            items.forEach { item ->
                dao.updateItem(item.copy(householdId = householdId, lastModified = System.currentTimeMillis()))
            }
        }
    }

    fun addItem(item: FridgeItem) {
        viewModelScope.launch {
            addItemAndReport(item)
        }
    }

    // FIX: Gibt true zurück, wenn der Datensatz tatsächlich neu in die Datenbank eingefügt/gespeichert wurde.
    private suspend fun addItemAndReport(item: FridgeItem): Boolean {
        if (currentUserRole.value == "Kind") {
            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, "Kinder dürfen nur Produkte hinzufügen (Eingeschränkt)", Toast.LENGTH_SHORT).show()
            }
        }
        val hasAllergen = allergenWarnings.any { item.allergens.contains(it, true) }
        if (hasAllergen) {
            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, "Achtung: Artikel enthält überwachte Allergene!", Toast.LENGTH_LONG).show()
            }
        }
        var recallStatus = "OK"
        item.barcode?.let {
            recallStatus = offerRepository.checkRecallStatus(it)
            if (recallStatus.startsWith("WARN")) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "ACHTUNG: $recallStatus", Toast.LENGTH_LONG).show()
                }
            }
        }

        if (item.lastPrice <= 0.0) {
            val pastRecord = dao.getHistoryByName(item.name).firstOrNull { it.price > 0.0 }
            if (pastRecord != null) {
                val prevUnit = if (pastRecord.quantity in 1..98) pastRecord.price / pastRecord.quantity else pastRecord.price
                val currDiv = if (item.quantity >= 1.0 && item.quantity <= 98.0) item.quantity else 1.0
                val currUnit = if (item.price > 0.0) item.price / currDiv else 0.0
                // FIX: Unplausible historische Vergleichspreise (z. B. verrutschte Zwischensummen) verwerfen.
                if (KassenzettelParser.isPlausibleComparisonPrice(currUnit, prevUnit)) {
                    item.lastPrice = prevUnit
                }
            }
        }

        val itemDiv = if (item.quantity >= 1.0 && item.quantity <= 98.0) item.quantity else 1.0
        if (item.price in 0.05..100.0 && (item.price / itemDiv) <= 50.0) {
            checkProductWarner(item.name, item.price, item.quantity.toInt().coerceAtLeast(1))
            dao.insertPriceRecord(PriceRecord(itemId = item.id, itemName = item.name, price = item.price, quantity = item.quantity.toInt().coerceAtLeast(1), barcode = item.barcode))
            val df = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)
            val dateStr = df.format(Date(item.purchaseDate))
            val storeStr = item.supermarket?.takeIf { it.isNotBlank() && it != "Supermarkt" } ?: "Kaufland"
            dao.insertPurchaseHistoryEntry(
                PurchaseHistoryEntry(
                    productName = item.name,
                    purchaseDate = dateStr,
                    storeName = storeStr,
                    price = item.price
                )
            )
        }

        val rawTrimmed = if (item.name.isBlank()) "Unbekannter Artikel" else item.name.trim()
        val validName = InventoryCleanupHelper.normalizeInventoryName(rawTrimmed, learnedCorrections.toMap())

        val persistedItem = item.copy(
            name = validName,
            expiryDate = item.expiryDate ?: (System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000),
            householdId = currentHouseholdId.value,
            lastRecallStatus = recallStatus,
            lastPrice = item.lastPrice
        )
        val persisted = dao.insertItemAndReport(persistedItem)

        if (persisted) {
            val shoppingList = allShoppingItems.first()
            shoppingList.find { it.name.contains(item.name, true) || item.name.contains(it.name, true) }?.let {
                removeFromShoppingList(it)
            }
            logAction("Hinzugefügt", item.name)

            // Unverpackte/manuell erfasste Grundlebensmittel ohne Barcode automatisch über Open Food Facts -> USDA anreichern
            if (persistedItem.barcode.isNullOrBlank() && persistedItem.kcal == 0 && persistedItem.importHash == null) {
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        val enriched = enrichProductDetails(persistedItem)
                        if (enriched != persistedItem) {
                            dao.updateItem(enriched)
                        }
                    } catch (e: Exception) {
                        AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "Auto-Enrich Fehler: ${e.javaClass.simpleName}")
                    }
                }
            }
        }
        return persisted
    }

    suspend fun getLatestPurchaseHistory(productName: String): PurchaseHistoryEntry? {
        return withContext(Dispatchers.IO) {
            try {
                dao.getLatestPurchaseHistoryForProduct(productName)
            } catch (e: Exception) {
                null
            }
        }
    }

    fun updateItem(item: FridgeItem) {
        if (currentUserRole.value == "Kind") return
        viewModelScope.launch {
            try {
                if (item.id.isBlank()) {
                    Log.e("FridgeViewModel", "Update abgebrochen: ID leer!")
                    return@launch
                }

                val existingItems = dao.getItemsByImportHash(item.importHash ?: "")
                val existing = if (existingItems.isNotEmpty()) existingItems.first() else dao.getAllFridgeItems().first().find { it.id == item.id }

                if (existing != null && existing.quantity > item.minStock && item.quantity <= item.minStock) {
                     addToShoppingList(ShoppingItem(name = item.name, quantity = (item.minStock - item.quantity.toInt() + 1).coerceAtLeast(1), unit = item.unit, category = item.category, urgency = "STOCK", note = "Vorratsschutz"))
                }

                teachItemCorrection(item, newName = item.name, newLocation = item.storageLocation, newCategory = item.category, newUnit = item.unit)

                dao.updateItem(item)
                logAction("Bearbeitet", item.name)
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Update", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "Fehler beim Speichern: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun removeItem(item: FridgeItem) {
        if (currentUserRole.value == "Kind") return
        viewModelScope.launch {
            dao.updateItem(item.copy(isDeleted = true, lastModified = System.currentTimeMillis()))
            logAction("Gelöscht", item.name)
        }
    }

    fun markAsConsumed(item: FridgeItem) {
        consumePartialQuantity(item, item.quantity)
    }

    fun markAsWasted(item: FridgeItem) {
        wasteItem(item)
    }

    fun consumeItem(item: FridgeItem) {
        consumePartialQuantity(item, minOf(1.0, item.quantity))
    }

    fun freezeItem(item: FridgeItem) {
        viewModelScope.launch {
            dao.updateItem(item.copy(isFrozen = true, storageLocation = "Gefrierfach"))
            logAction("Eingefroren", item.name)
        }
    }

    fun defrostItem(item: FridgeItem) {
        viewModelScope.launch {
            dao.updateItem(item.copy(isFrozen = false, storageLocation = "Kühlschrank"))
            logAction("Aufgetaut", item.name)
        }
    }

    // --- 7 ADVANCED FEATURES IMPLEMENTATION ---

    // Feature 1: Echtzeit-MHD-Erkennung per ML-Kit
    fun detectExpiryDateFromText(text: String): Long? = parseExpiryDateFromText(text)

    // Feature 2: Intelligente Verbrauchs-Statistiken
    suspend fun getWasteTrendStats(timeFrame: StatisticsTimeFrame) =
        StatisticsHelper.calculateWasteTrend(dao.getAllWastedItems().first(), timeFrame)

    suspend fun getCostProjection(timeFrame: StatisticsTimeFrame) =
        StatisticsHelper.calculateCostProjection(dao.getAllWastedItems().first(), timeFrame)

    suspend fun getFreshnessOverview() =
        StatisticsHelper.calculateFreshnessOverview(allFridgeItems.first())

    suspend fun getSustainabilityStats() =
        StatisticsHelper.calculateSustainabilityStats(dao.getAllConsumedItems().first(), dao.getAllWastedItems().first())

    // Feature 3: Resteverwerter-Rezeptgenerator
    fun openResteverwerterRecipes(context: Context) {
        viewModelScope.launch {
            val inventory = allFridgeItems.first()
            val now = System.currentTimeMillis()
            // FIX: MHD-Prüfung für Resteverwerter auf lokale Kalendertage vereinheitlicht
            val expiringSoon = inventory.filter {
                it.expiryDate?.let { expiry -> ExpiryCalendar.daysRemaining(expiry, now) <= 3 } == true
            }.map { it.name }

            val ingredients = if (expiringSoon.isNotEmpty()) expiringSoon else inventory.take(3).map { it.name }
            ChefkochHelper.openChefkoch(context, ingredients)
        }
    }

    // Feature 4: Push-Benachrichtigungen für ablaufendes MHD
    // FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
    fun scheduleMhdNotificationWorker() {
        ExpirationNotificationWorker.scheduleDaily(applicationContext)
    }

    // Feature 5: Preishistorie und Preisvergleich beim Kassenbon-Einlesen
    fun getPurchaseHistoryForProduct(productName: String) = dao.getPurchaseHistoryForProduct(productName)

    suspend fun comparePriceWithHistory(itemName: String, currentPrice: Double): String {
        val history = dao.getHistoryByName(itemName)
        if (history.isEmpty()) return "Neu erfasst: ${String.format(Locale.GERMANY, "%.2f €", currentPrice)}"
        val avg = history.map { it.price }.average()
        val diff = currentPrice - avg
        return when {
            diff < -0.05 -> "Günstiger! Schnitt war ${String.format(Locale.GERMANY, "%.2f €", avg)}"
            diff > 0.05 -> "Teurer! Schnitt war ${String.format(Locale.GERMAN, "%.2f €", avg)}"
            else -> "Üblicher Preis (${String.format(Locale.GERMANY, "%.2f €", avg)})"
        }
    }

    // Feature 6: Lokale EAN-Barcode-Lookup-Tabelle
    suspend fun lookupBarcodeLocally(barcode: String): CachedProduct? {
        if (barcode.isBlank()) return null
        return dao.getCachedProduct(barcode)
    }

    // Feature 7: Teilmengen-Verbrauch (Teilmengen-Abbuchung)
    // FIX: Verbrauchshistorie und Bestandsreduktion atomar über Room-@Transaction aus dem aktuellen DB-Wert buchen
    fun consumePartialQuantity(item: FridgeItem, consumedAmount: Double) {
        if (!consumedAmount.isFinite() || consumedAmount <= 0.0) {
            AppLogger.log("Verbrauch abgebrochen – ungültige Verbrauchsmenge ($consumedAmount) für ${item.name}")
            return
        }
        viewModelScope.launch {
            val result = dao.consumePartialQuantityAtomic(item.id, consumedAmount)
            if (result == null) {
                AppLogger.log("Verbrauch abgebrochen – ungültige oder veraltete Menge ($consumedAmount) für ${item.name}")
                return@launch
            }
            val currentItem = result.item
            if (result.depleted) {
                if (needsPartialRestock(currentItem.minStock, 0.0)) {
                    addToShoppingList(
                        ShoppingItem(
                            name = currentItem.name,
                            quantity = currentItem.minStock.coerceAtLeast(1),
                            unit = currentItem.unit,
                            category = currentItem.category,
                            urgency = "STOCK",
                            note = "Teilmenge aufgebraucht"
                        )
                    )
                }
            } else {
                if (needsPartialRestock(currentItem.minStock, result.remainingQuantity)) {
                    val needed = (currentItem.minStock - result.remainingQuantity.toInt() + 1).coerceAtLeast(1)
                    addToShoppingList(
                        ShoppingItem(
                            name = currentItem.name,
                            quantity = needed,
                            unit = currentItem.unit,
                            category = currentItem.category,
                            urgency = "STOCK",
                            note = "Mindestbestand unterschritten"
                        )
                    )
                }
            }
            logAction("Teilmenge verbraucht (${com.example.myapplication.data.CurrencyFormatter.formatQuantity(result.consumedAmount)})", currentItem.name)
        }
    }

    fun wasteItem(item: FridgeItem) {
        viewModelScope.launch {
            val lowerCat = item.category.lowercase()
            val co2Factor = when {
                lowerCat.contains("fleisch") || lowerCat.contains("fisch") || lowerCat.contains("wurst") -> 15.0
                lowerCat.contains("milch") || lowerCat.contains("käse") || lowerCat.contains("quark") -> 5.0
                lowerCat.contains("obst") || lowerCat.contains("gemüse") -> 1.0
                else -> 2.5
            }
            dao.insertWastedItem(WastedItem(
                name = item.name,
                price = item.price,
                // FIX: Teilmengen als Double speichern statt Int-Abschneiden
                quantity = item.quantity.coerceAtLeast(0.01),
                unit = item.unit,
                category = item.category,
                brand = item.brand ?: "",
                carbonFootprint = item.carbonFootprint.takeIf { it > 0 } ?: (co2Factor * item.quantity)
            ))
            dao.deleteItem(item)
            
            // Auto-Nachschub: Wenn der Artikel im Müll landet und minStock definiert ist
            if (item.minStock >= 0) { // oder > 0, aber generell auch bei 0 für auto-rebuy
                addToShoppingList(ShoppingItem(name = item.name, quantity = 1, unit = item.unit, category = item.category, urgency = "STOCK", note = "Weggeworfen, Nachschub benötigt"))
            }

            logAction("Müll", item.name)
        }
    }

    fun setBudgetLimit(monthYear: String, limit: Double) {
        viewModelScope.launch {
            dao.insertBudget(BudgetConfig(monthYear, limit))
        }
    }

    fun shareShoppingList(context: Context, shoppingItems: List<ShoppingItem>) {
        if (shoppingItems.isEmpty()) return
        val shareText = generateShoppingListShareText(shoppingItems)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Einkaufsliste - FridgeSave")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Einkaufsliste teilen via..."))
    }

    fun generateShoppingListShareText(items: List<ShoppingItem>): String {
        if (items.isEmpty()) return "Meine Einkaufsliste ist leer."

        val sb = StringBuilder()
        sb.append("🛒 *Einkaufsliste - FridgeSave*\n\n")

        val unchecked = items.filter { !it.isChecked }
        val checked = items.filter { it.isChecked }

        val grouped = unchecked.groupBy { CategoryDetector.detectCategory(it.name) }
            .toSortedMap(compareBy<FoodCategory> { it.aisleOrder })

        grouped.forEach { (cat, catItems) ->
            sb.append("${cat.displayName}:\n")
            catItems.forEach { item ->
                val qtyStr = if (item.quantity > 1 || item.unit != "Stk.") "${item.quantity} ${item.unit} " else ""
                val urgencyTag = if (item.urgency == "URGENT") "‼️ " else ""
                val noteTag = if (!item.note.isNullOrBlank()) " (${item.note})" else ""
                val priceTag = if (item.priceEstimate > 0) " [ca. ${String.format(Locale.GERMANY, "%.2f €", item.priceEstimate * item.quantity)}]" else ""
                sb.append(" • $urgencyTag$qtyStr${item.name}$noteTag$priceTag\n")
            }
            sb.append("\n")
        }

        if (checked.isNotEmpty()) {
            sb.append("✅ *Bereits im Einkaufswagen:* (${checked.size})\n")
            checked.forEach { item ->
                sb.append(" • ~${item.name}~\n")
            }
            sb.append("\n")
        }

        val totalEstimate = items.sumOf { it.quantity * it.priceEstimate }
        if (totalEstimate > 0) {
            sb.append("💰 *Geschätzter Gesamtwert:* ca. ${String.format(Locale.GERMANY, "%.2f €", totalEstimate)}")
        }

        return sb.toString().trim()
    }

    // Ansatz 4: Zwischenablage (Clipboard-Export)
    fun copyShoppingListToClipboard(context: Context, items: List<ShoppingItem>) {
        if (items.isEmpty()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = generateShoppingListShareText(items)
        val clip = ClipData.newPlainText("Einkaufsliste", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Einkaufsliste in Zwischenablage kopiert", Toast.LENGTH_SHORT).show()
    }

    suspend fun getEstimatedPrice(itemName: String): Double {
        try {
            val history = dao.getHistoryByName(itemName)
            if (history.isNotEmpty()) {
                val valid = history.firstOrNull { it.price > 0 }
                if (valid != null) return valid.price
            }
            val existing = allFridgeItems.first().find { it.name.equals(itemName, ignoreCase = true) }
            if (existing != null && existing.price > 0.0) {
                return existing.price
            }
        } catch (_: Exception) {}
        return 0.0
    }

    fun addQuickInputShoppingItems(input: String) {
        if (input.isBlank()) return
        viewModelScope.launch {
            val rawItems = input.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }
            for (raw in rawItems) {
                val parsed = parseShoppingInputItem(raw)
                if (parsed.name.isNotBlank()) {
                    val estPrice = getEstimatedPrice(parsed.name)
                    val cat = CategoryDetector.detectCategory(parsed.name)
                    dao.insertShoppingItem(
                        ShoppingItem(
                            name = parsed.name,
                            quantity = parsed.quantity,
                            unit = parsed.unit,
                            priceEstimate = estPrice,
                            category = cat.displayName
                        )
                    )
                }
            }
        }
    }

    fun parseSpeechInputToShoppingList(spokenText: String) {
        if (spokenText.isBlank()) return
        viewModelScope.launch {
            // "Zwei Äpfel und 3x Milch sowie 1 Packung Butter"
            val textToParse = spokenText.lowercase()
                .replace(" und ", ",")
                .replace(" sowie ", ",")
                .replace(" dazu ", ",")
                .replace("ein ", "1 ")
                .replace("eine ", "1 ")
                .replace("zwei ", "2 ")
                .replace("drei ", "3 ")
                .replace("vier ", "4 ")
                .replace("fünf ", "5 ")
                .replace("sechs ", "6 ")
                .replace("sieben ", "7 ")
                .replace("acht ", "8 ")
                .replace("neun ", "9 ")
                .replace("zehn ", "10 ")

            val rawItems = textToParse.split(',').map { it.trim() }.filter { it.isNotBlank() }
            for (raw in rawItems) {
                val parsed = parseShoppingInputItem(raw)
                if (parsed.name.isNotBlank()) {
                    val formattedName = parsed.name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
                    val estPrice = getEstimatedPrice(formattedName)
                    val cat = CategoryDetector.detectCategory(formattedName)
                    dao.insertShoppingItem(
                        ShoppingItem(
                            name = formattedName,
                            quantity = parsed.quantity,
                            unit = parsed.unit,
                            priceEstimate = estPrice,
                            category = cat.displayName
                        )
                    )
                }
            }
        }
    }

    fun updateShoppingItemQuantity(item: ShoppingItem, newQuantity: Int) {
        if (newQuantity <= 0) {
            removeFromShoppingList(item)
        } else {
            viewModelScope.launch {
                dao.insertShoppingItem(item.copy(quantity = newQuantity))
            }
        }
    }

    fun updateShoppingItemNote(item: ShoppingItem, note: String?) {
        viewModelScope.launch {
            dao.insertShoppingItem(item.copy(note = note?.takeIf { it.isNotBlank() }))
        }
    }

    fun updateShoppingItemUrgency(item: ShoppingItem, urgency: String) {
        viewModelScope.launch {
            dao.insertShoppingItem(item.copy(urgency = urgency))
        }
    }

    fun updateShoppingItemPrice(item: ShoppingItem, price: Double) {
        viewModelScope.launch {
            dao.insertShoppingItem(item.copy(priceEstimate = price.coerceAtLeast(0.0)))
        }
    }

    fun clearCheckedShoppingItems() {
        viewModelScope.launch {
            val list = dao.getAllShoppingItems().first()
            list.filter { it.isChecked }.forEach { item ->
                dao.deleteShoppingItem(item)
            }
        }
    }

    fun transferShoppingItemToInventory(
        item: ShoppingItem,
        targetLocation: String = "Kühlschrank",
        customExpiryDays: Int? = null
    ) {
        viewModelScope.launch {
            val cat = CategoryDetector.detectCategory(item.name)
            val days = customExpiryDays ?: cat.expiryDays
            val expiryMs = System.currentTimeMillis() + (days * 24 * 60 * 60 * 1000L)

            val fridgeItem = FridgeItem(
                name = item.name,
                quantity = item.quantity.toDouble(),
                unit = item.unit,
                category = cat.displayName,
                storageLocation = targetLocation,
                expiryDate = expiryMs,
                price = item.priceEstimate,
                purchaseDate = System.currentTimeMillis()
            )
            dao.insertItem(fridgeItem)
            if (SettingsViewModel.isAutoCleanShoppingList(applicationContext)) {
                dao.deleteShoppingItem(item)
            } else {
                dao.insertShoppingItem(item.copy(isChecked = true))
            }
            logAction("Eingeräumt", item.name)
        }
    }

    fun transferAllCheckedShoppingItemsToInventory(targetLocation: String = "Kühlschrank") {
        viewModelScope.launch {
            val list = dao.getAllShoppingItems().first()
            val checked = list.filter { it.isChecked }
            for (item in checked) {
                val cat = CategoryDetector.detectCategory(item.name)
                val expiryMs = System.currentTimeMillis() + (cat.expiryDays * 24 * 60 * 60 * 1000L)
                val fridgeItem = FridgeItem(
                    name = item.name,
                    quantity = item.quantity.toDouble(),
                    unit = item.unit,
                    category = cat.displayName,
                    storageLocation = targetLocation,
                    expiryDate = expiryMs,
                    price = item.priceEstimate,
                    purchaseDate = System.currentTimeMillis()
                )
                dao.insertItem(fridgeItem)
                dao.deleteShoppingItem(item)
                logAction("Eingeräumt", item.name)
            }
        }
    }

    fun addToShoppingList(item: ShoppingItem) {
        viewModelScope.launch {
            val estPrice = if (item.priceEstimate == 0.0) getEstimatedPrice(item.name) else item.priceEstimate
            val cat = if (item.category.isNullOrBlank()) CategoryDetector.detectCategory(item.name).displayName else item.category
            // FIX: Nur automatische Nachbestellungen zusammenfassen.
            val prepared = item.copy(priceEstimate = estPrice, category = cat)
            if (prepared.urgency == "STOCK" && !prepared.isChecked) dao.addStock(prepared)
            else dao.insertShoppingItem(prepared)
        }
    }

    private val _newlyAddedShoppingCount = MutableStateFlow(0)
    val newlyAddedShoppingCount: StateFlow<Int> = _newlyAddedShoppingCount.asStateFlow()

    fun clearShoppingBadge() {
        _newlyAddedShoppingCount.value = 0
    }

    fun addOfferToShoppingList(productName: String, storeName: String?, price: Double? = null) {
        val cleanName = productName.replace("\n", " ").replace("\r", " ").trim()
        if (cleanName.isBlank()) return
        _newlyAddedShoppingCount.value += 1
        viewModelScope.launch(Dispatchers.IO) {
            val list = dao.getAllShoppingItems().first()
            val existing = list.find { it.name.equals(cleanName, ignoreCase = true) || it.name.contains(cleanName, ignoreCase = true) }
            if (existing != null) {
                dao.insertShoppingItem(existing.copy(
                    quantity = existing.quantity + 1,
                    priceEstimate = if (price != null && price > 0.0) price else existing.priceEstimate,
                    store = if (!storeName.isNullOrBlank()) storeName else existing.store
                ))
            } else {
                val cat = CategoryDetector.detectCategory(cleanName).displayName
                val estPrice = if (price != null && price > 0.0) price else getEstimatedPrice(cleanName)
                dao.insertShoppingItem(
                    ShoppingItem(
                        name = cleanName,
                        quantity = 1,
                        priceEstimate = estPrice,
                        category = cat,
                        store = storeName,
                        isChecked = false
                    )
                )
            }
        }
    }
    fun removeFromShoppingList(item: ShoppingItem) { viewModelScope.launch { dao.deleteShoppingItem(item) } }

    fun addMealPlan(plan: MealPlan) { viewModelScope.launch { dao.insertMealPlan(plan) } }
    fun deleteMealPlan(id: String) { viewModelScope.launch { dao.deleteMealPlan(id) } }



    fun importFromImage(context: Context, uri: Uri, isFridgePhoto: Boolean = false) {
        retryReceiptImport = { importFromImage(context.applicationContext, uri, isFridgePhoto) }
        canRetryReceiptImport.value = true
        importFailureMessage.value = null
        importCandidates.value = emptyList()
        recognizedCount.intValue = 0
        selectedItems.value = emptySet()
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isSyncing.value = true
                showImportPreview.value = true
                receiptBitmap.value = null
                receiptPageBitmaps.value = emptyList()
                detectedReceiptTotal.value = 0.0
                detectedDepositSum.value = 0.0
                detectedDiscountSum.value = 0.0
                // FIX: Alle Scan-Zwischenstände zu Beginn jedes Einzelbild-Scans sauber zurücksetzen.
                removedOverlapCount.intValue = 0
                stitchedReceiptText.value = ""
                // FIX: Neuer Bon verwirft alte Rücknahme und bricht laufende KI-Neuauswertung ab
                resetReanalysisState()
                uncertainPageTransitions.value = emptyList()
                isRetakingPage.value = false
                cachedImportPageLines.clear()
                cachedImportPagePositions.clear()
                lastImportConfirmedOverlaps = emptyList()
                aiReanalysisNotice.value = null
                isPurchaseDateDetected.value = false
                detectedPurchaseDate.value = System.currentTimeMillis()
                importProgress.value = 0.15f
                importStatusText.value = context.getString(R.string.import_progress_prep)
            }
            try {
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Lade Dokument...", "", 0.2f)
                val fileName = getFileName(context, uri) ?: "unknown_image"

                val tempFile = File(context.cacheDir, "temp_shared_image.jpg")
                val localFile = uri.path?.let { File(it) }
                if (uri.scheme == "file" && localFile != null && localFile.exists() && localFile.length() > 0) {
                    val srcFile = localFile
                    if (srcFile.absolutePath != tempFile.absolutePath) {
                        srcFile.copyTo(tempFile, overwrite = true)
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }

                val bitmap = if (tempFile.exists() && tempFile.length() > 0) {
                    BitmapFactory.decodeFile(tempFile.absolutePath)?.let { decoded ->
                        val orientation = try {
                            androidx.exifinterface.media.ExifInterface(tempFile.absolutePath).getAttributeInt(
                                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                                androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                            )
                        } catch (_: Exception) {
                            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                        }
                        val rotated = ReceiptImagePreprocessor.rotateBitmap(decoded, orientation)
                        if (rotated !== decoded) decoded.recycle()
                        rotated
                    }
                } else null

                if (bitmap == null) {
                    withContext(Dispatchers.Main) {
                        isSyncing.value = false
                        Toast.makeText(context, "Bild konnte nicht geladen werden.", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    receiptBitmap.value = bitmap
                    receiptPageBitmaps.value = listOf(bitmap)
                    detectedReceiptTotal.value = 0.0
                    detectedDepositSum.value = 0.0
                    detectedDiscountSum.value = 0.0
                    importProgress.value = 0.45f
                    importStatusText.value = context.getString(R.string.import_progress_ocr)
                }

                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Texterkennung (OCR)...", "", 0.5f)
                if (isFridgePhoto) {
                    val products = geminiRepository.analyzeFridgePhoto(listOf(bitmap))
                    importProgress.value = 0.90f
                    importStatusText.value = context.getString(R.string.import_progress_loading_images)
                    com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Gleiche mit 2,68 Mio. Produkten ab...", "", 0.8f)
                    withContext(Dispatchers.Main) {
                        handleScannedProducts(products, "FRIDGE_SCAN_" + System.currentTimeMillis())
                        importProgress.value = 1.0f
                    }
                    com.example.myapplication.data.BackgroundTaskMonitor.updateTask("${products.size} Artikel erkannt. Katalogabgleich läuft...", "", null)
                } else {
                    val corrections = dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                    var products: List<Product> = emptyList()

                    if (useGeminiNano.value && isGeminiNanoSupported.value) {
                        try {
                            products = geminiRepository.analyzeReceipt(bitmap)
                            if (products.isNotEmpty()) withContext(Dispatchers.Main) {
                                // FIX: Auswertungs-Herkunft (Mode & Source) synchron setzen
                                setReceiptAnalysisMode(
                                    if (geminiRepository.lastUsedLocalGeminiNano) {
                                        com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_NANO
                                    } else {
                                        com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER
                                    }
                                )
                            }
                        } catch (e: Exception) {
                            Log.e("FridgeViewModel", "Gemini Nano Analyse fehlgeschlagen, Fallback auf Offline-Parser", e)
                        }
                    }

                    if (products.isEmpty() || products.sumOf { it.price } <= 0.0) {
                        val preOcrBitmap = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(bitmap)
                        val image = InputImage.fromBitmap(preOcrBitmap, 0)
                        val visionText = Tasks.await(recognizer.process(image))
                        if (preOcrBitmap !== bitmap && !preOcrBitmap.isRecycled) {
                            try { preOcrBitmap.recycle() } catch (_: Throwable) {}
                        }
                        val (singleLines, singlePositions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                            visionText = visionText,
                            pageIndex = 0,
                            imageWidth = bitmap.width,
                            imageHeight = bitmap.height
                        )
                        cachedImportPageLines.clear()
                        cachedImportPageLines.add(singleLines)
                        cachedImportPagePositions.clear()
                        cachedImportPagePositions.add(singlePositions)
                        importProgress.value = 0.75f
                        importStatusText.value = context.getString(R.string.import_progress_mapping)
                        products = try {
                            val visionRes = KassenzettelParser.parseReceiptWithBoxes(
                                visionText = visionText,
                                corrections = corrections,
                                pageIndex = 0,
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height
                            )
                            withContext(Dispatchers.Main) {
                                detectedReceiptTotal.value = visionRes.detectedTotal
                                detectedDepositSum.value = visionRes.depositSum
                                detectedDiscountSum.value = visionRes.discountSum
                            }
                            visionRes.products.ifEmpty {
                                KassenzettelParser.parseReceiptText(visionText.text, corrections, fileName)
                            }
                        } catch (e: Exception) {
                            emptyList()
                        }
                    }

                    importProgress.value = 0.90f
                    importStatusText.value = context.getString(R.string.import_progress_loading_images)
                    com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Gleiche mit 2,68 Mio. Produkten ab...", "", 0.8f)
                    withContext(Dispatchers.Main) {
                        handleScannedProducts(products, fileName)
                        importProgress.value = 1.0f
                    }
                    com.example.myapplication.data.BackgroundTaskMonitor.updateTask("${products.size} Artikel erkannt. Katalogabgleich läuft...", "", null)
                }
            } catch (oom: OutOfMemoryError) {
                Log.e("FridgeViewModel", "OutOfMemoryError beim Bild-Import", oom)
                System.gc()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Speicher voll. Bitte ein kleineres Bild wählen.", Toast.LENGTH_LONG).show()
                    handleScannedProducts(emptyList(), "OOM_ERROR")
                }
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Bild-Import", e)
                withContext(Dispatchers.Main) {
                    handleScannedProducts(emptyList(), "ERROR")
                }
            } finally {
                withContext(Dispatchers.Main) { isSyncing.value = false }
            }
        }
    }

    fun isPdf(context: Context, uri: Uri): Boolean {
        val mimeType = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        if (mimeType == "application/pdf") return true
        val name = getFileName(context, uri)?.lowercase() ?: ""
        if (name.endsWith(".pdf")) return true
        if (uri.toString().lowercase().contains(".pdf")) return true
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(4)
                val read = stream.read(header)
                read == 4 && header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
                        header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun importFromPdf(context: Context, uri: Uri, autoConfirm: Boolean = false) {
        retryReceiptImport = { importFromPdf(context.applicationContext, uri, autoConfirm = false) }
        canRetryReceiptImport.value = true
        importFailureMessage.value = null
        importCandidates.value = emptyList()
        recognizedCount.intValue = 0
        selectedItems.value = emptySet()
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isSyncing.value = true
                showImportPreview.value = true
                receiptBitmap.value = null
                receiptPageBitmaps.value = emptyList()
                detectedReceiptTotal.value = 0.0
                detectedDepositSum.value = 0.0
                detectedDiscountSum.value = 0.0
                // FIX: Alle Scan-Zwischenstände zu Beginn jedes PDF-Imports sauber zurücksetzen.
                removedOverlapCount.intValue = 0
                stitchedReceiptText.value = ""
                // FIX: Neuer Bon verwirft alte Rücknahme und bricht laufende KI-Neuauswertung ab
                resetReanalysisState()
                uncertainPageTransitions.value = emptyList()
                isRetakingPage.value = false
                cachedImportPageLines.clear()
                cachedImportPagePositions.clear()
                lastImportConfirmedOverlaps = emptyList()
                aiReanalysisNotice.value = null
                isPurchaseDateDetected.value = false
                detectedPurchaseDate.value = System.currentTimeMillis()
            }

            try {
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Lade Dokument...", "", 0.2f)
                val fileName = getFileName(context, uri) ?: "unknown_pdf"

                val tempFile = File(context.cacheDir, "temp_shared_receipt.pdf")
                val localFile = uri.path?.let { File(it) }
                if (uri.scheme == "file" && localFile != null && localFile.exists() && localFile.length() > 0) {
                    val srcFile = localFile
                    if (srcFile.absolutePath != tempFile.absolutePath) {
                        srcFile.copyTo(tempFile, overwrite = true)
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }

                if (!tempFile.exists() || tempFile.length() == 0L) {
                    withContext(Dispatchers.Main) {
                        isSyncing.value = false
                        Toast.makeText(context, "PDF konnte nicht geöffnet werden.", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Texterkennung (OCR)...", "", 0.5f)
                val corrections = dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                val allPdfPages = PdfReceiptHelper.renderAllPageBitmaps(tempFile)
                val embeddedPdfText = PdfReceiptHelper.extractEmbeddedText(tempFile)
                val detailedPdf = if (embeddedPdfText.isNotBlank()) {
                    KassenzettelParser.parseReceiptDetailed(embeddedPdfText, corrections, fileName)
                } else null
                val (pdfProducts, previewBmp) = PdfReceiptHelper.processPdf(
                    context, tempFile, recognizer, corrections, originalFileName = fileName,
                    onProgressUpdate = { status ->
                        com.example.myapplication.data.BackgroundTaskMonitor.updateTask(status, "", null)
                    }
                )

                withContext(Dispatchers.Main) {
                    val pages = if (allPdfPages.isNotEmpty()) allPdfPages else listOfNotNull(previewBmp)
                    receiptPageBitmaps.value = pages
                    receiptBitmap.value = pages.firstOrNull() ?: previewBmp
                    detectedReceiptTotal.value = detailedPdf?.totalAmount ?: 0.0
                    detectedDepositSum.value = detailedPdf?.sumDeposit ?: 0.0
                    detectedDiscountSum.value = detailedPdf?.sumDiscounts ?: 0.0
                }

                val finalProducts = pdfProducts.toMutableList()

                tempFile.delete()

                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Gleiche mit 2,68 Mio. Produkten ab...", "", 0.8f)
                withContext(Dispatchers.Main) {
                    handleScannedProducts(finalProducts, fileName)
                    if (autoConfirm) {
                        confirmAndImport()
                    }
                }
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("${finalProducts.size} Artikel erkannt. Katalogabgleich läuft...", "", null)
            } catch (oom: OutOfMemoryError) {
                // FIX: ML Kit Document Scanner API integriert und OCR-Bildverarbeitung asynchron gegen OOM-Crashes abgesichert.
                Log.e("FridgeViewModel", "OutOfMemoryError beim PDF-Import", oom)
                System.gc()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Speicher voll. Bitte kleinere PDF wählen.", Toast.LENGTH_LONG).show()
                    handleScannedProducts(emptyList(), "OOM_ERROR")
                }
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "PDF Fehler", e)
                withContext(Dispatchers.Main) {
                    handleScannedProducts(emptyList(), "ERROR")
                }
            } finally {
                withContext(Dispatchers.Main) { isSyncing.value = false }
            }
        }
    }

    fun importMultipleFiles(context: Context, uris: List<Uri>) {
        retryReceiptImport = { importMultipleFiles(context.applicationContext, uris.toList()) }
        canRetryReceiptImport.value = true
        importFailureMessage.value = null
        importCandidates.value = emptyList()
        recognizedCount.intValue = 0
        selectedItems.value = emptySet()
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isSyncing.value = true
                showImportPreview.value = true
                receiptBitmap.value = null
                receiptPageBitmaps.value = emptyList()
                detectedReceiptTotal.value = 0.0
                detectedDepositSum.value = 0.0
                detectedDiscountSum.value = 0.0
                // FIX: Alle Scan-Zwischenstände zu Beginn jedes Mehrfach-Uploads sauber zurücksetzen.
                removedOverlapCount.intValue = 0
                stitchedReceiptText.value = ""
                // FIX: Neuer Bon verwirft alte Rücknahme und bricht laufende KI-Neuauswertung ab
                resetReanalysisState()
                uncertainPageTransitions.value = emptyList()
                isRetakingPage.value = false
                cachedImportPageLines.clear()
                cachedImportPagePositions.clear()
                lastImportConfirmedOverlaps = emptyList()
                aiReanalysisNotice.value = null
                isPurchaseDateDetected.value = false
                detectedPurchaseDate.value = System.currentTimeMillis()
            }

            val allProducts = mutableListOf<Product>()
            val allPageBitmaps = mutableListOf<Bitmap>()
            val pageLinesList = mutableListOf<List<String>>()
            val perPagePositions = mutableListOf<List<KassenzettelParser.OcrLinePosition>>()
            val allLinePositions = mutableListOf<KassenzettelParser.OcrLinePosition>()
            var multiDetectedTotal = 0.0
            var multiDepositSum = 0.0
            var multiDiscountSum = 0.0
            val corrections = dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
            var previewBitmap: Bitmap? = null

            for ((index, uri) in uris.withIndex()) {
                try {
                    val fileName = getFileName(context, uri) ?: "beleg_$index"
                    val isPdfFile = isPdf(context, uri)

                    if (isPdfFile) {
                        val tempFile = File(context.cacheDir, "temp_multi_${index}.pdf")
                        val localFile = uri.path?.let { File(it) }
                        if (uri.scheme == "file" && localFile != null && localFile.exists()) {
                            localFile.copyTo(tempFile, overwrite = true)
                        } else {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                            }
                        }
                        if (tempFile.exists() && tempFile.length() > 0) {
                            val pdfBitmaps = PdfReceiptHelper.renderAllPageBitmaps(tempFile)
                            allPageBitmaps.addAll(pdfBitmaps)
                            val embedded = PdfReceiptHelper.extractEmbeddedText(tempFile)
                            if (embedded.isNotBlank()) {
                                pageLinesList.add(embedded.lines().map { it.trim() }.filter { it.isNotBlank() })
                                perPagePositions.add(emptyList())
                                for (extra in 1 until pdfBitmaps.size) {
                                    pageLinesList.add(emptyList())
                                    perPagePositions.add(emptyList())
                                }
                                val det = KassenzettelParser.parseReceiptDetailed(embedded, corrections, fileName)
                                if (det.extractedReceiptTotal > 0.0) multiDetectedTotal = det.extractedReceiptTotal
                                multiDepositSum += det.sumDeposit
                                multiDiscountSum += det.sumDiscounts
                            } else {
                                repeat(pdfBitmaps.size) {
                                    pageLinesList.add(emptyList())
                                    perPagePositions.add(emptyList())
                                }
                            }
                            val (pdfProducts, previewBmp) = KassenzettelParser.processPdf(
                                context, tempFile, recognizer, corrections, originalFileName = fileName
                            )
                            if (previewBitmap == null && previewBmp != null) {
                                previewBitmap = previewBmp
                            }
                            allProducts.addAll(pdfProducts)
                            tempFile.delete()
                        }
                    } else {
                        val tempFile = File(context.cacheDir, "temp_multi_${index}.jpg")
                        val localFile = uri.path?.let { File(it) }
                        if (uri.scheme == "file" && localFile != null && localFile.exists()) {
                            localFile.copyTo(tempFile, overwrite = true)
                        } else {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                            }
                        }
                        val bitmap = if (tempFile.exists() && tempFile.length() > 0) {
                            BitmapFactory.decodeFile(tempFile.absolutePath)
                        } else null

                        if (bitmap != null) {
                            allPageBitmaps.add(bitmap)
                            if (previewBitmap == null) {
                                previewBitmap = bitmap
                            }
                            val preOcrBitmap = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(bitmap)
                            val image = InputImage.fromBitmap(preOcrBitmap, 0)
                            val visionText = Tasks.await(recognizer.process(image))
                            if (preOcrBitmap !== bitmap && !preOcrBitmap.isRecycled) {
                                try { preOcrBitmap.recycle() } catch (_: Throwable) {}
                            }
                            val pageIdx = allPageBitmaps.lastIndex.coerceAtLeast(0)
                            val (orderedLines, linePositions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                                visionText = visionText,
                                pageIndex = pageIdx,
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height
                            )
                            pageLinesList.add(orderedLines)
                            perPagePositions.add(linePositions)
                            allLinePositions.addAll(linePositions)
                            if (orderedLines.isNotEmpty()) {
                                val detailed = KassenzettelParser.parseReceiptDetailed(orderedLines.joinToString("\n"), corrections, fileName)
                                if (detailed.extractedReceiptTotal > 0.0) multiDetectedTotal = detailed.extractedReceiptTotal
                                allProducts.addAll(
                                    KassenzettelParser.attachCoordinatesToProducts(
                                        products = detailed.products,
                                        linePositions = linePositions,
                                        imageWidth = bitmap.width,
                                        imageHeight = bitmap.height,
                                        pageIndex = pageIdx
                                    )
                                )
                            }
                            tempFile.delete()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("FridgeViewModel", "Fehler beim Verarbeiten von Mehrfach-Upload $uri", e)
                }
            }

            cachedImportPageLines.clear()
            cachedImportPageLines.addAll(pageLinesList)
            cachedImportPagePositions.clear()
            cachedImportPagePositions.addAll(perPagePositions)

            // FIX: Im 2-/Mehrseiten-Scan Stitch-First mit StitchResult (confirmedOverlaps & uncertainTransitions) ausführen.
            val (crossPageDate, crossPageDateDetected) = if (pageLinesList.isNotEmpty()) {
                KassenzettelParser.extractDateAcrossPages(pageLinesList)
            } else {
                Pair(System.currentTimeMillis(), false)
            }
            val nonEmptyPagesCount = pageLinesList.count { it.isNotEmpty() }
            val stitchResult = if (nonEmptyPagesCount > 1) {
                KassenzettelParser.stitchOcrPagesDetailed(pageLinesList)
            } else {
                KassenzettelParser.StitchResult(lines = pageLinesList.firstOrNull { it.isNotEmpty() }.orEmpty())
            }
            lastImportConfirmedOverlaps = stitchResult.overlaps
            val stitchedText = stitchResult.lines.joinToString("\n")
            val stitchedParsed = if (stitchedText.isNotBlank()) {
                KassenzettelParser.parseReceiptDetailed(stitchedText, corrections)
            } else null

            if (stitchedParsed != null) {
                if (stitchedParsed.extractedReceiptTotal > 0.0) multiDetectedTotal = stitchedParsed.extractedReceiptTotal
                multiDepositSum = stitchedParsed.sumDeposit
                multiDiscountSum = stitchedParsed.sumDiscounts
            }

            val firstBmp = allPageBitmaps.firstOrNull()
            val stitchedSourceProducts = if (stitchedParsed != null && stitchedParsed.products.isNotEmpty()) {
                KassenzettelParser.attachCoordinatesToProducts(
                    products = stitchedParsed.products,
                    linePositions = allLinePositions,
                    imageWidth = firstBmp?.width ?: 1000,
                    imageHeight = firstBmp?.height ?: 2000,
                    pageIndex = 0
                )
            } else {
                allProducts
            }

            // FIX: Seitenübergreifende Duplikate nur bei bestätigter Seitenüberlappung entfernen (echte Doppelkäufe erhalten).
            val dedupedBase = if (allPageBitmaps.size > 1) {
                KassenzettelParser.deduplicateCrossPageProducts(
                    products = stitchedSourceProducts,
                    confirmedOverlaps = stitchResult.overlaps
                )
            } else {
                stitchedSourceProducts
            }
            val effectiveDate = when {
                crossPageDateDetected -> crossPageDate
                stitchedParsed?.dateDetected == true -> stitchedParsed.purchaseDate
                else -> System.currentTimeMillis()
            }
            val effectiveDateDetected = crossPageDateDetected || (stitchedParsed?.dateDetected == true)
            val dedupedWithDate = if (effectiveDateDetected) {
                dedupedBase.map { it.copy(purchaseDate = effectiveDate) }
            } else {
                dedupedBase
            }
            val dedupedMultiProducts = KassenzettelParser.reconcileDuplicatesAgainstTotal(
                products = dedupedWithDate,
                extractedReceiptTotal = multiDetectedTotal,
                depositSum = multiDepositSum,
                discountSum = multiDiscountSum
            )
            val overlapRemoved = if (nonEmptyPagesCount > 1) stitchResult.removedLineCount else 0

            withContext(Dispatchers.Main) {
                previewBitmap?.let { receiptBitmap.value = it }
                if (allPageBitmaps.isNotEmpty()) {
                    receiptPageBitmaps.value = allPageBitmaps
                }
                detectedReceiptTotal.value = multiDetectedTotal
                detectedDepositSum.value = multiDepositSum
                detectedDiscountSum.value = multiDiscountSum
                stitchedReceiptText.value = stitchedText
                uncertainPageTransitions.value = stitchResult.uncertainTransitions
                if (effectiveDateDetected) {
                    detectedPurchaseDate.value = effectiveDate
                    isPurchaseDateDetected.value = true
                }
                removedOverlapCount.intValue = overlapRemoved
                isSyncing.value = false
                if (dedupedMultiProducts.isNotEmpty()) {
                    handleScannedProducts(dedupedMultiProducts, "MULTI_UPLOAD_" + System.currentTimeMillis())
                } else {
                    Toast.makeText(applicationContext, "Keine Artikel in den ausgewählten Belegen erkannt.", Toast.LENGTH_SHORT).show()
                    showImportPreview.value = false
                }
            }
        }
    }

    // FIX: Einzelne unscharfe Bonseite an pageIndex im ImportPreviewDialog neu aufnehmen (OCR nur für pageIndex, Rest aus Cache).
    fun replaceImportPageFromUri(context: Context, pageIndex: Int, newPageUri: Uri) {
        val currentPages = receiptPageBitmaps.value
        if (pageIndex !in currentPages.indices || isRetakingPage.value) return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isRetakingPage.value = true
                aiReanalysisNotice.value = null
            }
            try {
                val prepped = ReceiptImagePreprocessor.prepareBitmapFromUri(context, newPageUri)
                val newBitmap = prepped?.first ?: CameraHelper.downscaleBitmap(newPageUri, context, 2200)
                if (prepped != null && prepped.second !== prepped.first && !prepped.second.isRecycled) {
                    try { prepped.second.recycle() } catch (_: Throwable) {}
                }
                if (newBitmap == null) return@launch

                val updatedPages = receiptPageBitmaps.value.toMutableList()
                if (pageIndex !in updatedPages.indices) return@launch
                updatedPages[pageIndex] = newBitmap

                while (cachedImportPageLines.size < updatedPages.size) cachedImportPageLines.add(emptyList())
                while (cachedImportPagePositions.size < updatedPages.size) cachedImportPagePositions.add(emptyList())

                // Nur noch nicht gecachte Nachbarseiten einmalig initialisieren (bereits gecachte Seiten werden NICHT neu gescannt)
                for (idx in updatedPages.indices) {
                    if (idx != pageIndex && cachedImportPageLines[idx].isEmpty()) {
                        val bmp = updatedPages[idx]
                        val preOcr = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(bmp)
                        val vision = Tasks.await(recognizer.process(InputImage.fromBitmap(preOcr, 0)))
                        if (preOcr !== bmp && !preOcr.isRecycled) {
                            try { preOcr.recycle() } catch (_: Throwable) {}
                        }
                        val (lines, positions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                            visionText = vision,
                            pageIndex = idx,
                            imageWidth = bmp.width,
                            imageHeight = bmp.height
                        )
                        cachedImportPageLines[idx] = lines
                        cachedImportPagePositions[idx] = positions
                    }
                }

                // OCR ausschließlich für die ersetzte Seite pageIndex neu ausführen
                val preOcrTarget = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(newBitmap)
                val targetVision = Tasks.await(recognizer.process(InputImage.fromBitmap(preOcrTarget, 0)))
                if (preOcrTarget !== newBitmap && !preOcrTarget.isRecycled) {
                    try { preOcrTarget.recycle() } catch (_: Throwable) {}
                }
                val (newLines, newPositions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                    visionText = targetVision,
                    pageIndex = pageIndex,
                    imageWidth = newBitmap.width,
                    imageHeight = newBitmap.height
                )
                cachedImportPageLines[pageIndex] = newLines
                cachedImportPagePositions[pageIndex] = newPositions

                val corrections = try {
                    dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                } catch (_: Exception) {
                    emptyMap()
                }
                val pageLinesSnapshot = cachedImportPageLines.toList()
                val allPositions = cachedImportPagePositions.flatten()
                val nonEmptyPagesCount = pageLinesSnapshot.count { it.isNotEmpty() }
                val stitchResult = if (nonEmptyPagesCount > 1) {
                    KassenzettelParser.stitchOcrPagesDetailed(pageLinesSnapshot)
                } else {
                    KassenzettelParser.StitchResult(lines = pageLinesSnapshot.firstOrNull { it.isNotEmpty() }.orEmpty())
                }
                lastImportConfirmedOverlaps = stitchResult.overlaps
                val stitchedText = stitchResult.lines.joinToString("\n")
                val (crossPageDate, crossPageDateDetected) = KassenzettelParser.extractDateAcrossPages(pageLinesSnapshot)
                val detailed = if (stitchedText.isNotBlank()) {
                    KassenzettelParser.parseReceiptDetailed(stitchedText, corrections)
                } else null

                val effectiveDate = when {
                    crossPageDateDetected -> crossPageDate
                    detailed?.dateDetected == true -> detailed.purchaseDate
                    else -> detectedPurchaseDate.value
                }
                val effectiveDateDetected = crossPageDateDetected || (detailed?.dateDetected == true) || isPurchaseDateDetected.value

                val firstBmp = updatedPages.firstOrNull()
                val updatedProducts = if (detailed != null && detailed.products.isNotEmpty()) {
                    val withCoords = KassenzettelParser.attachCoordinatesToProducts(
                        products = detailed.products.map { it.copy(purchaseDate = effectiveDate) },
                        linePositions = allPositions,
                        imageWidth = firstBmp?.width ?: 1000,
                        imageHeight = firstBmp?.height ?: 2000,
                        pageIndex = 0
                    )
                    val dedupedBase = if (updatedPages.size > 1) {
                        KassenzettelParser.deduplicateCrossPageProducts(withCoords, stitchResult.overlaps)
                    } else {
                        withCoords
                    }
                    val totalForReconcile = detailed.extractedReceiptTotal.takeIf { it > 0.0 } ?: detectedReceiptTotal.value
                    KassenzettelParser.reconcileDuplicatesAgainstTotal(
                        products = dedupedBase,
                        extractedReceiptTotal = totalForReconcile,
                        depositSum = detailed.sumDeposit,
                        discountSum = detailed.sumDiscounts
                    )
                } else emptyList()

                withContext(Dispatchers.Main) {
                    receiptPageBitmaps.value = updatedPages.toList()
                    if (pageIndex == 0) receiptBitmap.value = newBitmap
                    stitchedReceiptText.value = stitchedText
                    uncertainPageTransitions.value = stitchResult.uncertainTransitions
                    removedOverlapCount.intValue = if (nonEmptyPagesCount > 1) stitchResult.removedLineCount else 0
                    if (detailed != null) {
                        if (detailed.extractedReceiptTotal > 0.0) detectedReceiptTotal.value = detailed.extractedReceiptTotal
                        detectedDepositSum.value = detailed.sumDeposit
                        detectedDiscountSum.value = detailed.sumDiscounts
                    }
                    detectedPurchaseDate.value = effectiveDate
                    isPurchaseDateDetected.value = effectiveDateDetected
                    if (updatedProducts.isNotEmpty()) {
                        handleScannedProducts(updatedProducts, "SCAN_RETAKE_${System.currentTimeMillis()}")
                    }
                }
            } catch (e: Exception) {
                AppLogger.log(
                    AppLogger.Level.WARN,
                    AppLogger.Category.IMPORT,
                    "Seiten-Neuaufnahme im Import-Dialog für Seite ${pageIndex + 1} fehlgeschlagen: ${e.javaClass.simpleName}"
                )
            } finally {
                withContext(Dispatchers.Main) {
                    isRetakingPage.value = false
                }
            }
        }
    }

    fun searchAndAddItems(text: String) {
        viewModelScope.launch {
            try {
                isSyncing.value = true
                showImportPreview.value = true

                val newItems = mutableListOf<FridgeItem>()
                val sourceId = "TEXT_IMPORT_" + text.hashCode().toString()

                val parsedResult = KassenzettelParser.parseReceiptDetailed(text)
                val parsedProducts = parsedResult.products
                val corrections = learnedCorrections.toMap()

                parsedProducts.forEach { p ->
                    val purchaseDateMillis = p.purchaseDate ?: parsedResult.purchaseDate ?: System.currentTimeMillis()
                    val dateFormatted = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date(purchaseDateMillis))
                    val marketTag = if (p.supermarket != null) " @${p.supermarket}" else if (parsedResult.supermarket != null) " @${parsedResult.supermarket}" else ""
                    val dateTag = " #$dateFormatted"
                    val itemNotes = (p.rawText?.let { "RAW:$it" } ?: "") + marketTag + dateTag

                    val item = FridgeItem(
                        name = p.name,
                        price = p.price,
                        quantity = p.quantity.toDouble(),
                        unit = p.unit.ifBlank { if (p.rawText?.contains("kg", true) == true) "kg" else "Stk." },
                        barcode = p.barcode,
                        notes = itemNotes,
                        purchaseDate = purchaseDateMillis,
                        importHash = generateImportHash(sourceId, p.name)
                    )
                    val enriched = enrichItemWithSmartLogic(item, corrections)
                    if (enriched.name != "___IGNORE___") {
                        newItems.add(enriched)
                    }
                }

                if (newItems.isNotEmpty()) {
                    importCandidates.value = newItems
                    recognizedCount.intValue = newItems.size
                    selectedItems.value = newItems.map { it.id }.toSet()
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(applicationContext, "Keine Artikel im Text erkannt.", Toast.LENGTH_SHORT).show()
                        showImportPreview.value = false
                    }
                }
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Text-Import", e)
            } finally {
                isSyncing.value = false
            }
        }
    }

    fun cleanSearchTerm(rawName: String): String {
        return ReceiptImportSanitizer.cleanSearchTerm(rawName)
    }

    fun fetchProductDataFromOpenFoodFacts(item: FridgeItem, customQuery: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Lade Produktdaten & Nährwerte...", "", null)
            val query = customQuery?.ifBlank { null } ?: cleanSearchTerm(item.name)
            try {
                // FIX: Gemeinsame Open-Facts-Fallback-Kette (FOOD -> NON_FOOD -> BEAUTY -> PET_FOOD) + USDA-Fallback statt direktem OpenFoodFactsApi-Aufruf nutzen.
                val barcodeValue = item.barcode?.trim()
                val byBarcode = if (!barcodeValue.isNullOrBlank()) {
                    offRepository.getProductByBarcode(barcodeValue).getOrNull()
                } else {
                    null
                }
                val productData = byBarcode ?: run {
                    val searchMatches = productRepository.searchFoodsWithUsdaFallback(query)
                    searchMatches.firstOrNull { !it.imageFrontUrl.isNullOrBlank() || !it.imageUrl.isNullOrBlank() }
                        ?: searchMatches.firstOrNull()
                }

                if (productData != null) {
                    val bestImg = productData.imageFrontUrl?.takeIf { it.isNotBlank() }
                        ?: productData.imageUrl?.takeIf { it.isNotBlank() }
                        ?: productData.imageSmallUrl?.takeIf { it.isNotBlank() }
                    val updatedNotes = com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                        existingNotes = item.notes,
                        sourceName = productData.sourceName,
                        sourceType = productData.sourceType,
                        ingredientsText = productData.resolvedIngredientsText()
                    )
                    val updatedItem = item.copy(
                        imageUrl = bestImg ?: item.imageUrl,
                        brand = productData.marke ?: item.brand,
                        nutriScore = productData.nutriScore?.uppercase(Locale.ROOT) ?: item.nutriScore,
                        ecoScore = productData.ecoScore?.uppercase(Locale.ROOT) ?: item.ecoScore,
                        allergens = productData.allergens ?: item.allergens,
                        kcal = productData.nutriments?.kcal100g?.toInt() ?: item.kcal,
                        sugar = productData.nutriments?.sugars100g ?: item.sugar,
                        salt = productData.nutriments?.salt100g ?: item.salt,
                        protein = productData.nutriments?.proteins100g ?: item.protein,
                        fat = productData.nutriments?.fat100g ?: item.fat,
                        notes = updatedNotes,
                        barcode = if (item.barcode.isNullOrBlank()) {
                            productData.code?.takeUnless { it.startsWith("usda:") } ?: item.barcode
                        } else {
                            item.barcode
                        }
                    )
                    dao.updateItem(updatedItem)

                    withContext(Dispatchers.Main) {
                        Toast.makeText(applicationContext, "Produktdaten für '${item.name}' aktualisiert", Toast.LENGTH_SHORT).show()
                    }
                    com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Produktdaten & Nährwerte geladen")
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(applicationContext, "Keine Online-Daten für '$query' gefunden", Toast.LENGTH_SHORT).show()
                    }
                    com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Produktdaten & Nährwerte geladen")
                }
            } catch (e: HttpException) {
                Log.e("FridgeViewModel", "OpenFoodFacts HTTP Fehler: ${e.code()}", e)
                val userMsg = if (e.code() == 503 || e.code() == 502 || e.code() == 504) {
                    "OpenFoodFacts Server vorübergehend überlastet (HTTP ${e.code()}). Bitte später erneut versuchen."
                } else {
                    "OpenFoodFacts Serverfehler (HTTP ${e.code()})"
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, userMsg, Toast.LENGTH_LONG).show()
                }
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Produktdaten & Nährwerte geladen")
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Laden von OpenFoodFacts", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "Verbindungsfehler beim Laden von OpenFoodFacts", Toast.LENGTH_SHORT).show()
                }
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Produktdaten & Nährwerte geladen")
            }
        }
    }

    fun reloadImageFromOpenFoodFacts(item: FridgeItem) {
        fetchProductDataFromOpenFoodFacts(item)
    }

    private fun cleanAndFormatProductName(rawName: String): String {
        var name = rawName.trim()

        // 1. OCR Doppelbuchstaben-Fehler am Anfang korrigieren (z.B. Cchia -> Chia, Kakarotten -> Karotten, Pgourmet -> Gourmet)
        if (name.startsWith("Cchia", ignoreCase = true)) name = name.substring(1)
        if (name.startsWith("Kakarotten", ignoreCase = true)) name = name.substring(2)
        if (name.startsWith("Pgourmet", ignoreCase = true)) name = name.substring(1)

        // 2. Abkürzungen & Tippfehler mit Regex ersetzen
        val replacements = listOf(
            Regex("""\bklc\.?\s*cash\.?\s*cranb\.?\s*mix\b""", RegexOption.IGNORE_CASE) to "K-Classic Cashew-Cranberry-Mix",
            Regex("""\bklc\.?\s*royal\s*nuts\b""", RegexOption.IGNORE_CASE) to "K-Classic Royal Nuts",
            Regex("""\bklc\.?\s*lachsfilet\s*(250\s*g)?\b""", RegexOption.IGNORE_CASE) to "K-Classic Lachsfilet 250g",
            Regex("""\bkbio\.?\s*bandn\.?\s*(500\s*g)?\b""", RegexOption.IGNORE_CASE) to "K-Bio Bandnudeln 500g",
            Regex("""\btradizion\.?\s*speciale\b""", RegexOption.IGNORE_CASE) to "Tradizionale Pizza Speciale",
            Regex("""\bkart\.?\s*vfk\s*(2[,.]5\s*kg)?\b""", RegexOption.IGNORE_CASE) to "Speisekartoffeln vorwiegend festkochend (2,5 kg)",
            Regex("""\bfin\.?\s*sweet\s*chili\s*(100\s*g)?\b""", RegexOption.IGNORE_CASE) to "Herta Finesse Sweet Chili 100g",
            Regex("""\bfinesse\s*hähnchen\s*bbq\b""", RegexOption.IGNORE_CASE) to "Herta Finesse Hähnchenbrust BBQ",
            Regex("""\bmetzgerei\s*sb\s*plu\s*602\b""", RegexOption.IGNORE_CASE) to "Metzgerei SB Frischetheke (PLU 602)",
            Regex("""\bma\.?\s*fix\s*bandn\.?\s*lachs\b""", RegexOption.IGNORE_CASE) to "Maggi Fix Bandnudeln mit Lachs",
            Regex("""\bmaggi\s*fix\s*carbo\b""", RegexOption.IGNORE_CASE) to "Maggi Fix Carbonara",
            Regex("""\berben\s*grauburg\.?\b""", RegexOption.IGNORE_CASE) to "Erben Grauburgunder Weißwein",
            Regex("""\breb\.?\s*müller[- ]?thurgau\b""", RegexOption.IGNORE_CASE) to "Rebenschoppen Müller-Thurgau",
            Regex("""\breb\.?\s*reinhessen\b""", RegexOption.IGNORE_CASE) to "Rebenschoppen Rheinhessen",
            Regex("""\bhähn\.?\s*mini[- ]?schnitte\b""", RegexOption.IGNORE_CASE) to "Hähnchen Mini-Schnitzel",
            Regex("""\bbrotauf\.?\s*tom\.?\s*/?\s*mozz\.?\b""", RegexOption.IGNORE_CASE) to "Brotaufstrich Tomate-Mozzarella",
            Regex("""\bknoten\s*vanille\b""", RegexOption.IGNORE_CASE) to "Vanille-Knoten",
            Regex("""\bchio\s*popcorn\s*(süss|suess|süß)\b""", RegexOption.IGNORE_CASE) to "Chio Popcorn süß",
            Regex("""\bja!?\s*schlagsahne\b""", RegexOption.IGNORE_CASE) to "ja! Schlagsahne",
            Regex("""\bk\.?\s*schlagsahne\b""", RegexOption.IGNORE_CASE) to "K-Classic Schlagsahne",
            Regex("""\bmoench\.?\s*landbier\b""", RegexOption.IGNORE_CASE) to "Mönchshof Landbier",
            Regex("""\bmoenchshof\s*zwick\b""", RegexOption.IGNORE_CASE) to "Mönchshof Zwickl",
            Regex("""\bkochschinken\s*o\.?\b""", RegexOption.IGNORE_CASE) to "Kochschinken ohne Fettrand",
            Regex("""\brosenbroe\.?\s*dkl\.?\b""", RegexOption.IGNORE_CASE) to "Rosenbrötchen dunkel",
            Regex("""\brosenbroe\.?\s*mohn\b""", RegexOption.IGNORE_CASE) to "Rosenbrötchen Mohn",
            Regex("""\brosenbroe\.?\b""", RegexOption.IGNORE_CASE) to "Rosenbrötchen",
            Regex("""\bkarottenkruest\.?\b""", RegexOption.IGNORE_CASE) to "Karottenkrüstchen",
            Regex("""\bdinkelbroetchen\b""", RegexOption.IGNORE_CASE) to "Dinkelbrötchen",
            Regex("""\bkfav\.?\s*v[- ]?f\.?\s*brötchen\b""", RegexOption.IGNORE_CASE) to "K-Favourites Vollkorn-Fit-Brötchen",
            Regex("""\bvollkorn\s*kumpel(\s*brot)?\b""", RegexOption.IGNORE_CASE) to "Vollkorn-Kumpel",
            Regex("""\broggen\s*x\b""", RegexOption.IGNORE_CASE) to "Roggen-Ecke",
            Regex("""\b(Pres\.la\s*Briqü|Pres\.la\s*Brique|PRES\.?\s*La\s*Brique)\b""", RegexOption.IGNORE_CASE) to "Président La Brique",
            Regex("""\b(PRES\.?|Pres\.)\b""", RegexOption.IGNORE_CASE) to "Président",
            Regex("""\b(TH\.WQ\.?|Thüringer\s*Waldqüll|Waldqüll)\b""", RegexOption.IGNORE_CASE) to "Thüringer Waldquell",
            Regex("""\b(Ma\.fix|Mag\.fix|M\.fix)\b""", RegexOption.IGNORE_CASE) to "Maggi Fix",
            Regex("""\b(n\.Fix|N\.fix)\b""", RegexOption.IGNORE_CASE) to "Knorr Fix",
            Regex("""\bChili\s+C\.?car\b""", RegexOption.IGNORE_CASE) to "Chili con Carne",
            Regex("""\bCurry\s+Gesch\b""", RegexOption.IGNORE_CASE) to "Curry Geschnetzeltes",
            Regex("""\b(KLC\.?|K-classic\.?)\b""", RegexOption.IGNORE_CASE) to "K-Classic ",
            Regex("""\bCash\.?cranb\.?mix\b""", RegexOption.IGNORE_CASE) to "Cashew-Cranberry-Mix",
            Regex("""\bErdn\.?gerös/?ges\b""", RegexOption.IGNORE_CASE) to "Erdnüsse geröstet & gesalzen",
            Regex("""\bKidneybohnen\b""", RegexOption.IGNORE_CASE) to "Kidney-Bohnen",
            Regex("""\bGemüsemais\b""", RegexOption.IGNORE_CASE) to "Gemüsemais",
            Regex("""\bWalnusskerne\b""", RegexOption.IGNORE_CASE) to "Walnusskerne",
            Regex("""\bCantuccini\b""", RegexOption.IGNORE_CASE) to "Cantuccini",
            Regex("""\bK\.schww\.schinken\b""", RegexOption.IGNORE_CASE) to "K-Classic Schwarzwälder Schinken",
            Regex("""\bSchwarzwälder\s+Schink\b""", RegexOption.IGNORE_CASE) to "K-Classic Schwarzwälder Schinken",
            Regex("""\bPutenlachsschinken\b""", RegexOption.IGNORE_CASE) to "Puten-Lachsschinken",
            Regex("""\bHähnchensalami\b""", RegexOption.IGNORE_CASE) to "Hähnchen-Salami",
            Regex("""\bGeflügelfleischwurst\b""", RegexOption.IGNORE_CASE) to "Geflügel-Fleischwurst",
            Regex("""\bHähnchenbrust\b""", RegexOption.IGNORE_CASE) to "Hähnchenbrust",
            Regex("""\bCorned\s+Turke(y)?\b""", RegexOption.IGNORE_CASE) to "Corned Turkey",
            Regex("""\bKpur\.h\.brustfilet\b""", RegexOption.IGNORE_CASE) to "Purland Hähnchenbrustfilet",
            Regex("""\bRinderhackfleisch\b""", RegexOption.IGNORE_CASE) to "Purland Rinderhackfleisch",
            Regex("""\bSteinofen\s+Pizz(a)?\b""", RegexOption.IGNORE_CASE) to "Original Wagner Steinofen Pizza",
            Regex("""\bBadejunge\s+Camembert\s+Ca\b""", RegexOption.IGNORE_CASE) to "Rügener Badejunge Camembert",
            Regex("""\bRügener\s+Badejunge\b""", RegexOption.IGNORE_CASE) to "Rügener Badejunge Camembert",
            Regex("""\bMeg\.feinesüssrahm\b""", RegexOption.IGNORE_CASE) to "Meggler Feine Süßrahmbutter",
            Regex("""\bCocktailrisp\.?\b""", RegexOption.IGNORE_CASE) to "Cocktail Rispentomaten",
            Regex("""\bGurken\s+St\b""", RegexOption.IGNORE_CASE) to "Gurken",
            Regex("""\bHerzhaft\s+Scheiben\b""", RegexOption.IGNORE_CASE) to "Bergader Heumilch Käse Herzhaft",
            Regex("""\bBergbauern\s+Tilsit\.?\b""", RegexOption.IGNORE_CASE) to "Bergader Bergbauern Käse Milder Tilsiter",
            Regex("""\bBergb___au___rn?\b""", RegexOption.IGNORE_CASE) to "Bergader Bergbauern Käse Milder Tilsiter",
            Regex("""\bProtein\s+Käse\s+mild\b""", RegexOption.IGNORE_CASE) to "Quäse Protein Käse Mild",
            Regex("""\bens\s+Expressreis\b""", RegexOption.IGNORE_CASE) to "Ben's Original Expressreis",
            Regex("""\bhia-Sky-Brötchen\b""", RegexOption.IGNORE_CASE) to "Chia-Skyr-Brötchen",
            Regex("""\bchia-skyr-brötchen\b""", RegexOption.IGNORE_CASE) to "Chia-Skyr-Brötchen",
            Regex("""\brottenkrüstchen\b""", RegexOption.IGNORE_CASE) to "Karottenkrüstchen",
            Regex("""\bGewürzs?\s*600g?\b""", RegexOption.IGNORE_CASE) to "Gewürz-Spekulatius",
            Regex("""\bGewürz-spekulatius\b""", RegexOption.IGNORE_CASE) to "Gewürz-Spekulatius",
            Regex("""\bGourmet\s+Perle\s+Katzenfutter\b""", RegexOption.IGNORE_CASE) to "Gourmet Perle Katzenfutter",
            Regex("""\berle\s+Lachs\s+Gelee\b""", RegexOption.IGNORE_CASE) to "Gourmet Perle Katzenfutter Lachs Gelee",
            Regex("""\bPerle\s+Lachs\s+Gelee\b""", RegexOption.IGNORE_CASE) to "Gourmet Perle Katzenfutter Lachs Gelee",
            Regex("""\bBree\s+Fruity\s+Weiss\b""", RegexOption.IGNORE_CASE) to "Bree Fruity Weißwein"
        )

        for (rule in replacements) {
            name = name.replace(rule.first, rule.second)
        }

        // 3. Doppelte Markennamen entfernen (z.B. "Bergader Bergader", "Gutfried Gutfried")
        val brandList = listOf("Bergader", "Gutfried", "K-Classic", "Purland", "Maggi Fix", "Knorr Fix", "Président", "Bree", "Rügener")
        for (b in brandList) {
            name = name.replace(Regex("""\b($b)\s+\1\b""", RegexOption.IGNORE_CASE), b)
        }

        // 4. Richtige Groß-/Kleinschreibung (Title Case für Bindestrich-Wörter & Marken)
        name = name
            .replace("K-classic", "K-Classic", ignoreCase = true)
            .replace("K-bio eier", "K-Bio Eier", ignoreCase = true)
            .replace("kidneybohnen", "Kidneybohnen", ignoreCase = true)
            .replace("kidney-bohnen", "Kidneybohnen", ignoreCase = true)
            .replace("cashew-cranberry-mix", "Cashew-Cranberry-Mix", ignoreCase = true)
            .replace("Puten-lachsschinken", "Puten-Lachsschinken", ignoreCase = true)
            .replace("Geflügel-fleischwurst", "Geflügel-Fleischwurst", ignoreCase = true)
            .replace("Hähnchen-salami", "Hähnchen-Salami", ignoreCase = true)
            .replace("Chia-skyr-brötchen", "Chia-Skyr-Brötchen", ignoreCase = true)
            .replace("chia sky brötchen", "Chia-Skyr-Brötchen", ignoreCase = true)
            .replace("Gewürz-spekulatius", "Gewürz-Spekulatius", ignoreCase = true)
            .replace("spekulatius", "Spekulatius", ignoreCase = true)
            .replace("Cocktail-rispen-tomaten", "Cocktail Rispentomaten", ignoreCase = true)
            .replace("Cocktail Rispentomaten", "Cocktail Rispentomaten", ignoreCase = true)
            .replace("salami", "Salami", ignoreCase = true)
            .replace("schinken", "Schinken", ignoreCase = true)
            .replace("lachsschinken", "Lachsschinken", ignoreCase = true)
            .replace("fleischwurst", "Fleischwurst", ignoreCase = true)
            .replace("wagner steinofen pizza", "Wagner Steinofen Pizza", ignoreCase = true)
            .replace("steinofen pizza", "Steinofen Pizza", ignoreCase = true)
            .replace(Regex("""\s+"""), " ")
            .trim()

        // 5. Doppelte identische Nachbarwörter (z.B. "Brot Brot" -> "Brot") deduplizieren
        name = name.replace(Regex("""\b(\p{L}+)\s+\1\b""", RegexOption.IGNORE_CASE), "$1")

        return name
    }

    private fun enrichItemWithSmartLogic(item: FridgeItem, providedCorrections: Map<String, String>? = null): FridgeItem {
        val rawName = extractRawName(item)

        val effectiveCorrections = providedCorrections ?: learnedCorrections
        val learnedEntry = if (rawName.isNotBlank()) learnedEntriesMap[rawName] else learnedEntriesMap[item.name]

        val isUserTaught = learnedEntry != null && learnedEntry.correctedName.isNotBlank()

        var name = when {
            isUserTaught && learnedEntry != null -> learnedEntry.correctedName
            rawName.isNotBlank() && effectiveCorrections.containsKey(rawName) -> effectiveCorrections[rawName] ?: item.name.trim()
            else -> item.name.trim()
        }

        if (!isUserTaught && !(rawName.isNotBlank() && effectiveCorrections.containsKey(rawName))) {
            name = cleanAndFormatProductName(name)
        }

        val lower = name.lowercase()
        val detectedCat = com.example.myapplication.data.CategoryDetector.detectCategory(name)
        val catName = learnedEntry?.defaultCategory ?: detectedCat.displayName

        var location = learnedEntry?.defaultStorageLocation ?: when {
            lower.contains("tiefkühl") || lower.contains("tk ") || lower.contains("eis ") || lower.contains("spinat") ||
                    (lower.contains("pizza") && !lower.contains("brötchen")) || lower.contains("pommes") || lower.contains("gefroren") ||
                    lower.contains("tradizionale") || lower.contains("speciale") || lower.contains("frikassee") -> "Gefrierfach"

            detectedCat == FoodCategory.MILCHPRODUKTE ||
                    detectedCat == FoodCategory.FLEISCH_FISCH ||
                    lower.contains("sahne") || lower.contains("schlagsahne") || lower.contains("saure sahne") ||
                    lower.contains("schmand") || lower.contains("sauerrahm") || lower.contains("creme fraiche") ||
                    lower.contains("crème fraîche") || lower.contains("mascarpone") || lower.contains("ricotta") ||
                    lower.contains("frischkäse") || lower.contains("hüttenkäse") || lower.contains("käse") ||
                    lower.contains("brique") || lower.contains("la brique") || lower.contains("président") ||
                    lower.contains("president") || lower.contains("butter") || lower.contains("milch") ||
                    lower.contains("joghurt") || lower.contains("quark") || lower.contains("skyr") ||
                    lower.contains("miree") || lower.contains("aufstrich") || lower.contains("brotaufstrich") ||
                    lower.contains("wurst") || lower.contains("fleisch") || lower.contains("schinken") ||
                    lower.contains("salami") || lower.contains("schnitzel") || lower.contains("finesse") ||
                    lower.contains("lachs") || lower.contains("feinkost") || lower.contains("senf") ||
                    lower.contains("kefir") || lower.contains("nackenst") || lower.contains("gurke") ||
                    lower.contains("kohlrabi") || lower.contains("salat") || lower.contains("aufschnitt") ||
                    lower.contains("wiener") || lower.contains("hefe") || lower.contains("mozzarella") || 
                    lower.contains("parmesan") || lower.contains("dressing") || lower.contains("pesto") ||
                    lower.contains("bier") || lower.contains("pils") || lower.contains("landbier") ||
                    lower.contains("zwickl") || lower.contains("lübzer") || lower.contains("mönchshof") -> "Kühlschrank"

            lower.contains("kuschelweich") || lower.contains("weichspüler") || lower.contains("reiniger") ||
                    lower.contains("shampoo") || lower.contains("seife") || lower.contains("katzenfutter") ||
                    lower.contains("tasche") || lower.contains("batterie") || lower.contains("folie") ||
                    lower.contains("spülmittel") || lower.contains("esmara") || lower.contains("bluse") ||
                    lower.contains("hundefutter") || lower.contains("hygiene") || lower.contains("toilettenpapier") ||
                    lower.contains("küchenrolle") || detectedCat == FoodCategory.HAUSHALT || 
                    detectedCat == FoodCategory.DROGERIE_HYGIENE -> "Haushalt"

            else -> "Vorratskammer"
        }

        if ((lower.contains("wurst") || lower.contains("käse") || lower.contains("sahne") || lower.contains("schmand") || lower.contains("brique") || lower.contains("miree")) && location == "Vorratskammer") {
            location = "Kühlschrank"
        }

        val expiryDays = when {
            lower.contains("cornedbeef") || lower.contains("corned beef") || lower.contains("konserve") -> 730L
            lower.contains("essig") || lower.contains("öl") || lower.contains("salz") || lower.contains("zucker") || lower.contains("reis") || lower.contains("nudeln") -> 365L
            location == "Gefrierfach" -> 180L
            lower.contains("brötchen") || lower.contains("brot") || lower.contains("baguette") || lower.contains("croissant") || detectedCat == FoodCategory.BROT_BACKWAREN -> 3L
            lower.contains("lachs") || lower.contains("hackfleisch") || lower.contains("fisch") -> 2L
            lower.contains("steak") || lower.contains("geflügel") || lower.contains("hähnchen") || lower.contains("beeren") -> 3L
            lower.contains("obst") || lower.contains("gemüse") || lower.contains("salat") || lower.contains("gurke") || lower.contains("tomate") || lower.contains("kohlrabi") || detectedCat == FoodCategory.OBST_GEMUESE -> 7L
            lower.contains("sahne") || lower.contains("schlagsahne") || lower.contains("saure sahne") ||
                    lower.contains("schmand") || lower.contains("sauerrahm") || lower.contains("creme fraiche") ||
                    lower.contains("crème fraîche") || lower.contains("milch") || lower.contains("joghurt") ||
                    lower.contains("quark") || lower.contains("skyr") -> 10L
            lower.contains("käse") || lower.contains("frischkäse") || lower.contains("brique") || lower.contains("miree") || lower.contains("wurst") || lower.contains("salami") || lower.contains("schinken") -> 14L
            detectedCat == FoodCategory.MILCHPRODUKTE -> 10L
            detectedCat == FoodCategory.FLEISCH_FISCH -> 3L
            detectedCat == FoodCategory.GETRAENKE || lower.contains("bier") || lower.contains("mönchshof") || lower.contains("sekt") || lower.contains("wasser") || lower.contains("cola") || lower.contains("saft") -> 180L
            location == "Kühlschrank" -> 7L
            location == "Haushalt" || detectedCat == FoodCategory.HAUSHALT || detectedCat == FoodCategory.DROGERIE_HYGIENE -> 730L
            location == "Vorratskammer" -> 180L
            else -> 14L
        }
        val expiryDate = item.purchaseDate + (expiryDays * 24 * 60 * 60 * 1000)

        var unit = learnedEntry?.defaultUnit ?: if (item.unit == "Stk." || item.unit.isBlank()) {
            KassenzettelParser.determineSmartUnit(name, item.price, item.quantity.toInt().coerceAtLeast(1), item.notes)
        } else {
            item.unit
        }
        var quantity = item.quantity

        val isVegan = lower.contains("vegan") || lower.contains("soja") || lower.contains("hafer")
        val protein = if (detectedCat == com.example.myapplication.data.FoodCategory.FLEISCH_FISCH) 20.0 else item.protein
        val sugar = if (lower.contains("cola") || lower.contains("limo")) 10.0 else item.sugar

        var formattedName = if (isUserTaught) {
            name
        } else {
            name.split(" ")
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.split("-").joinToString("-") { part ->
                        part.lowercase().replaceFirstChar { c -> c.uppercase() }
                    }
                }
                .take(60)
        }

        if (!isUserTaught && ((formattedName.startsWith("2 St") || formattedName.startsWith("2 Stk") || formattedName == "Tiefkühlpizza") && item.price == 0.59)) {
            formattedName = "Brötchen"
        }

        return item.copy(
            name = formattedName, category = catName, storageLocation = location,
            expiryDate = item.expiryDate ?: expiryDate, unit = unit, quantity = quantity,
            isVegan = isVegan || item.isVegan, protein = protein, sugar = sugar
        )
    }

    fun handleScannedProducts(rawProducts: List<Product>, sourceId: String = "SCAN") {
        // FIX: Neuer Bon verwirft alte Rücknahme und bricht laufende KI-Neuauswertung ab
        resetReanalysisState()

        isPreparingImport.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
            ReceiptImportSanitizer.loadDictionaryFromAssets(applicationContext)
            
            val fullText = rawProducts.joinToString(" ") { it.rawText ?: "" }
            MarketDictionaryHelper.detectMarket(fullText)
            MarketDictionaryHelper.loadDictionaries(applicationContext)

            // FIX: Keine stille Reduzierung gegenüber der Vorschau – bereits vorgeprüfte Scan-Artikel 1:1 erhalten.
            val cascaded = ReceiptImportSanitizer.runFourStageCascade(
                applicationContext, rawProducts,
                onProgressUpdate = { message ->
                    com.example.myapplication.data.BackgroundTaskMonitor.updateTask(message, "", null)
                }
            )
            val products = if (sourceId.startsWith("SCAN_") && cascaded.size < rawProducts.size) {
                val cascadedById = cascaded.associateBy { it.id }
                rawProducts.filter { it.name.isNotBlank() }.map { raw -> cascadedById[raw.id] ?: raw }
            } else {
                cascaded
            }
            if (products.isEmpty()) {
                withContext(Dispatchers.Main) {
                    importCandidates.value = emptyList()
                    recognizedCount.intValue = 0
                    selectedItems.value = emptySet()
                    importFailureMessage.value = "Keine Artikel erkannt. Bitte erneut einlesen oder einen schärferen Originalbeleg wählen."
                    Toast.makeText(applicationContext, "Keine gültigen Artikel auf dem Bon gefunden.", Toast.LENGTH_LONG).show()
                }
                return@launch
            }

            try {
                val supermarket = products.firstOrNull()?.supermarket ?: "Kassenbon"
                val purchaseDate = products.firstOrNull()?.purchaseDate ?: System.currentTimeMillis()
                val totalAmount = products.sumOf { it.price }
                val itemCount = products.size
                val fingerprint = com.example.myapplication.data.buildReceiptFingerprint(supermarket, purchaseDate, totalAmount, itemCount)

                dao.insertImportedReceipt(
                    com.example.myapplication.data.ImportedReceiptEntity(
                        fingerprint = fingerprint,
                        supermarket = supermarket,
                        purchaseDate = purchaseDate,
                        totalAmount = totalAmount,
                        itemCount = itemCount,
                        sourceType = sourceId
                    )
                )
            } catch (_: Exception) {}

            val existingHashes = dao.getImportHashes().toSet()
            val correctionsCopy = learnedCorrections.toMap()

            val newItems = products.mapNotNull { p ->
                val hash = p.mailImportHash ?: generateImportHash(sourceId, p.name)
                val duplicate = existingHashes.contains(hash)

                val purchaseDateMillis = p.purchaseDate ?: System.currentTimeMillis()
                val dateFormatted = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date(purchaseDateMillis))
                val marketTag = if (p.supermarket != null) " @${p.supermarket}" else ""
                val dateTag = " #$dateFormatted"
                val itemNotes = (p.rawText?.let { "RAW:$it" } ?: "") + marketTag + dateTag

                // FIX: Keyword-Filterung für Haushalt und Tiernahrung integriert.
                val suggestedStorage = p.defaultStorage
                val defaultStorageLoc = when {
                    ReceiptImportSanitizer.isNonFood(p.name) || ReceiptImportSanitizer.isPetFood(p.name) -> "Vorratskammer"
                    !suggestedStorage.isNullOrBlank() -> suggestedStorage
                    else -> "Kühlschrank"
                }

                val item = FridgeItem(
                    name = p.name, price = p.price, quantity = p.quantity.toDouble(), unit = p.unit, barcode = p.barcode,
                    imageUrl = p.imageUrl, allergens = p.allergens, kcal = p.kcal,
                    notes = itemNotes,
                    boundingBox = p.boundingBox, purchaseDate = purchaseDateMillis,
                    importHash = hash,
                    storageLocation = defaultStorageLoc,
                    expiryDate = p.expiryDays?.let { purchaseDateMillis + it * 24L * 60L * 60L * 1000L }
                ).apply {
                    this.isDuplicate = duplicate
                    this.confidence = p.confidence
                    this.pageIndex = p.pageIndex
                    this.normalizedBox = p.normalizedBox
                    this.normalizedY = p.normalizedY
                }

                val enrichedRaw = enrichItemWithSmartLogic(item, correctionsCopy)
                val normalizedEnrichedName = if (enrichedRaw.name == "___IGNORE___") {
                    if (sourceId.startsWith("SCAN_")) p.name else enrichedRaw.name
                } else {
                    InventoryCleanupHelper.normalizeInventoryName(enrichedRaw.name, correctionsCopy)
                }
                val enriched = enrichedRaw.copy(name = normalizedEnrichedName).apply {
                    this.isDuplicate = duplicate
                    this.confidence = p.confidence
                    this.pageIndex = p.pageIndex
                    this.normalizedBox = p.normalizedBox
                    this.normalizedY = p.normalizedY
                }

                if (enriched.name == "___IGNORE___" && !sourceId.startsWith("SCAN_")) {
                    null
                } else {
                    // Automatische Preishistorie: Stückpreise mit früheren Einkäufen abgleichen (ohne Ausreißer wie Zwischensummen)
                    val currentDiv = if (p.quantity in 1..98) p.quantity else 1
                    val currentUnit = if (p.price > 0.0) p.price / currentDiv else 0.0
                    val pastRecord = dao.getHistoryByName(enriched.name).firstOrNull { it.price > 0.0 }
                        ?: dao.getHistoryByName(p.name).firstOrNull { it.price > 0.0 }
                    if (pastRecord != null) {
                        val divisor = if (pastRecord.quantity in 1..98) pastRecord.quantity else 1
                        val prevUnit = pastRecord.price / divisor
                        if (KassenzettelParser.isPlausibleComparisonPrice(currentUnit, prevUnit)) {
                            enriched.lastPrice = prevUnit
                        }
                    }

                    if (p.price in 0.05..100.0 && currentUnit <= 50.0 && !duplicate) {
                        checkProductWarner(enriched.name, p.price, p.quantity)
                        dao.insertPriceRecord(PriceRecord(itemId = enriched.id, itemName = enriched.name, price = p.price, quantity = p.quantity, barcode = p.barcode))
                    }
                    enriched
                }
            }

            withContext(Dispatchers.Main) {
                importCandidates.value = newItems
                isPreparingImport.value = false
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Vorschau bereit: ${newItems.size} Artikel")
                recognizedCount.intValue = newItems.size
                // Select all scanned items by default
                selectedItems.value = newItems.map { it.id }.toSet()
                showImportPreview.value = true

                Log.d("RECEIPT_AUDIT", "==================================================")
                Log.d("RECEIPT_AUDIT", "=== RECEIPT AUDIT ERGEBNIS (${newItems.size} Artikel) ===")
                newItems.forEachIndexed { idx, item ->
                    Log.d("RECEIPT_AUDIT", "Artikel #${idx+1}: ${item.quantity}x ${item.name} | ${String.format(java.util.Locale.GERMANY, "%.2f €", item.price)} | Ort: ${item.storageLocation}")
                }
                Log.d("RECEIPT_AUDIT", "==================================================")

                if (newItems.isNotEmpty() && newItems.all { it.isDuplicate }) {
                    Toast.makeText(applicationContext, "Bereits importiert. Du kannst den Beleg zur Korrektur überschreiben.", Toast.LENGTH_LONG).show()
                }
            }

            val enrichedCandidates = newItems.map { item ->
                viewModelScope.async(Dispatchers.IO) {
                    if (item.imageUrl == null) enrichProductDetails(item) else item
                }
            }.awaitAll()

            withContext(Dispatchers.Main) {
                // WICHTIG: Wir dürfen hier nicht einfach die Liste überschreiben,
                // da der Nutzer in den 2-3 Sekunden Ladezeit evtl. schon Namen korrigiert hat!
                // Stattdessen mergen wir nur die neu gefundenen Bilder und Nährwerte rein.
                importCandidates.value = importCandidates.value.map { current ->
                    val enriched = enrichedCandidates.find { it.id == current.id }
                    if (enriched != null) {
                        current.copy(
                            name = if (current.name == enriched.name || current.name.length < enriched.name.length) enriched.name else current.name,
                            imageUrl = enriched.imageUrl ?: current.imageUrl,
                            brand = enriched.brand ?: current.brand,
                            kcal = if (enriched.kcal > 0) enriched.kcal else current.kcal,
                            nutriScore = if (enriched.nutriScore.isNotBlank()) enriched.nutriScore else current.nutriScore
                        ).apply {
                            this.isDuplicate = current.isDuplicate
                            this.confidence = current.confidence
                            this.pageIndex = current.pageIndex
                            this.normalizedBox = current.normalizedBox
                            this.normalizedY = current.normalizedY
                        }
                    } else current
                }
            }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Artikelaufbereitung fehlgeschlagen", e)
                withContext(Dispatchers.Main) {
                    importFailureMessage.value = "Die Artikel konnten nicht aufbereitet werden. Bitte erneut einlesen."
                }
            } finally {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                    isPreparingImport.value = false
                }
            }
        }
    }

    private fun generateImportHash(source: String, itemName: String): String = "${source}_${itemName}".hashCode().toString()

    private fun getFileName(context: Context, uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index != -1) result = cursor.getString(index)
                }
            }
        }
        if (result == null) {
            result = uri.path?.substringAfterLast('/')
        }
        return result
    }

    private suspend fun checkProductWarner(name: String, currentPrice: Double, currentQty: Int) {
        val history = dao.getHistoryByName(name)
        if (history.isNotEmpty()) {
            val last = history.first()
            val currentUnit = if (currentQty > 0) currentPrice / currentQty else currentPrice
            val lastUnit = if (last.quantity > 0) last.price / last.quantity else last.price
            
            val priceChanged = Math.abs(currentUnit - lastUnit) > 0.02 && currentPrice > 0
            val qtyChanged = currentQty != last.quantity && currentQty > 0

            if (priceChanged || qtyChanged) {
                val msg = StringBuilder("Produktwarner für '$name':\n")
                if (priceChanged) {
                    val trend = if (currentUnit > lastUnit) "Teurer!" else "Günstiger"
                    msg.append("• Einzelpreis: ${String.format(Locale.GERMANY, "%.2f", lastUnit)}€ ➔ ${String.format(Locale.GERMANY, "%.2f", currentUnit)}€ ($trend)\n")
                }
                if (qtyChanged) {
                    val trend = if (currentQty < last.quantity) "Weniger Inhalt! (Shrinkflation?)" else "Mehr Inhalt"
                    msg.append("• Menge: ${last.quantity}${last.unit} ➔ $currentQty${last.unit} ($trend)")
                }
                withContext(Dispatchers.Main) {
                    if (!warnerMessages.contains(msg.toString())) warnerMessages.add(msg.toString())
                }
            }
        }
    }
    fun fetchProductDetails(barcode: String, nameQuery: String? = null, onResult: (FridgeItem?) -> Unit) {
        viewModelScope.launch {
            try {
                // FIX: Dashboard-Scanner und Produktsuche über ProductRepository (Open-Facts-Fallback-Kette + USDA) statt Direktaufruf auf OpenFoodFactsApi leiten.
                val cleanBarcode = barcode.trim()
                if (cleanBarcode.isNotBlank()) {
                    when (val scanResult = productRepository.lookupBarcode(cleanBarcode)) {
                        is com.example.myapplication.data.BarcodeScanResult.Success -> {
                            val cached = withContext(Dispatchers.IO) { dao.getCachedProduct(cleanBarcode) }
                            val metaNotes = com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                                existingNotes = "",
                                sourceName = scanResult.sourceName,
                                sourceType = scanResult.sourceType,
                                ingredientsText = scanResult.ingredientsText
                            )
                            val item = FridgeItem(
                                name = scanResult.name,
                                brand = scanResult.brand,
                                quantity = scanResult.quantity.toDouble(),
                                unit = scanResult.unit,
                                imageUrl = scanResult.imageUrl,
                                nutriScore = scanResult.nutriScore ?: cached?.nutriScore.orEmpty(),
                                ecoScore = cached?.ecoScore.orEmpty(),
                                allergens = cached?.allergens.orEmpty(),
                                kcal = scanResult.caloriesKcal?.toInt() ?: cached?.kcal ?: 0,
                                barcode = cleanBarcode,
                                category = scanResult.category,
                                sugar = scanResult.sugars ?: cached?.sugar ?: 0.0,
                                salt = scanResult.salt ?: cached?.salt ?: 0.0,
                                protein = scanResult.proteins ?: cached?.protein ?: 0.0,
                                fat = scanResult.fat ?: cached?.fat ?: 0.0,
                                notes = metaNotes
                            )
                            onResult(item)
                            return@launch
                        }
                        is com.example.myapplication.data.BarcodeScanResult.Failure -> {
                            // Falls kein NameQuery übergeben wurde, unbekannten Barcode melden
                            if (nameQuery.isNullOrBlank()) {
                                unknownBarcodeForPhoto.value = cleanBarcode
                                onResult(null)
                                return@launch
                            }
                        }
                    }
                }

                if (!nameQuery.isNullOrBlank()) {
                    val matches = productRepository.searchFoodsWithUsdaFallback(nameQuery)
                    if (matches.isNotEmpty()) {
                        val p = matches.first()
                        val bestImg = p.imageFrontUrl?.takeIf { it.isNotBlank() }
                            ?: p.imageUrl?.takeIf { it.isNotBlank() }
                            ?: p.imageSmallUrl?.takeIf { it.isNotBlank() }
                        val resolvedCategory = offRepository.mapOpenFoodFactsCategory(
                            categories = p.categories,
                            categoriesTags = p.categoriesTags,
                            sourceType = p.sourceType
                        )
                        val cleanCode = p.code?.takeUnless { it.startsWith("usda:") }.orEmpty()
                        val metaNotes = com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                            existingNotes = "",
                            sourceName = p.sourceName,
                            sourceType = p.sourceType,
                            ingredientsText = p.resolvedIngredientsText()
                        )
                        val item = FridgeItem(
                            name = p.resolvedDisplayName() ?: nameQuery,
                            brand = p.marke,
                            imageUrl = bestImg,
                            barcode = cleanCode,
                            category = resolvedCategory,
                            kcal = p.nutriments?.kcal100g?.toInt() ?: 0,
                            nutriScore = p.nutriScore ?: "",
                            sugar = p.nutriments?.sugars100g ?: 0.0,
                            salt = p.nutriments?.salt100g ?: 0.0,
                            protein = p.nutriments?.proteins100g ?: 0.0,
                            fat = p.nutriments?.fat100g ?: 0.0,
                            notes = metaNotes
                        )
                        val cacheCode = cleanCode.ifBlank { "SEARCH_${nameQuery.hashCode()}" }
                        withContext(Dispatchers.IO) {
                            dao.insertCachedProduct(
                                CachedProduct(
                                    barcode = cacheCode,
                                    name = item.name,
                                    brand = p.marke,
                                    imageUrl = bestImg,
                                    imageSmallUrl = p.imageSmallUrl,
                                    kcal = item.kcal,
                                    nutriScore = item.nutriScore,
                                    allergens = item.allergens,
                                    ecoScore = item.ecoScore,
                                    categories = resolvedCategory,
                                    sugar = item.sugar,
                                    salt = item.salt,
                                    protein = item.protein,
                                    fat = item.fat,
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                        }
                        onResult(item)
                    } else {
                        onResult(null)
                    }
                } else {
                    onResult(null)
                }
            } catch (e: Exception) {
                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "fetchProductDetails Fehler: ${e.javaClass.simpleName}")
                onResult(null)
            }
        }
    }

    private suspend fun enrichProductDetails(item: FridgeItem): FridgeItem {
        return try {
            val rawHint = item.notes.substringAfter("RAW:", "").substringBefore(" @").substringBefore(" #").trim()
            val isLockedByStage1 = ReceiptImportSanitizer.resolveStage1LearnedOrEan(rawHint, item.name, item.barcode) != null

            // 1. Bei vorhandenem Barcode zuerst die 4-stufige Open-Facts-Kette abfragen (FOOD -> NON_FOOD -> BEAUTY -> PET_FOOD)
            val itemBarcode = item.barcode?.trim()
            if (!itemBarcode.isNullOrBlank()) {
                val barcodeProduct = offRepository.getProductByBarcode(itemBarcode).getOrNull()
                if (barcodeProduct != null) {
                    val bestImg = barcodeProduct.imageFrontUrl?.takeIf { it.isNotBlank() }
                        ?: barcodeProduct.imageUrl?.takeIf { it.isNotBlank() }
                        ?: barcodeProduct.imageSmallUrl?.takeIf { it.isNotBlank() }
                    val detectedCat = offRepository.mapOpenFoodFactsCategory(
                        categories = barcodeProduct.categories,
                        categoriesTags = barcodeProduct.categoriesTags,
                        sourceType = barcodeProduct.sourceType
                    )
                    val updatedNotes = com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                        existingNotes = item.notes,
                        sourceName = barcodeProduct.sourceName,
                        sourceType = barcodeProduct.sourceType,
                        ingredientsText = barcodeProduct.resolvedIngredientsText()
                    )
                    return item.copy(
                        name = if (!isLockedByStage1) (barcodeProduct.resolvedDisplayName() ?: item.name) else item.name,
                        brand = barcodeProduct.marke ?: item.brand,
                        category = if (item.category.isBlank() || item.category.equals("Sonstiges", ignoreCase = true)) detectedCat else item.category,
                        imageUrl = item.imageUrl?.takeIf { it.isNotBlank() } ?: bestImg,
                        nutriScore = barcodeProduct.nutriScore?.uppercase(Locale.ROOT) ?: item.nutriScore,
                        kcal = if (item.kcal > 0) item.kcal else (barcodeProduct.nutriments?.kcal100g?.toInt() ?: item.kcal),
                        sugar = if (item.sugar > 0.0) item.sugar else (barcodeProduct.nutriments?.sugars100g ?: item.sugar),
                        salt = if (item.salt > 0.0) item.salt else (barcodeProduct.nutriments?.salt100g ?: item.salt),
                        protein = if (item.protein > 0.0) item.protein else (barcodeProduct.nutriments?.proteins100g ?: item.protein),
                        fat = if (item.fat > 0.0) item.fat else (barcodeProduct.nutriments?.fat100g ?: item.fat),
                        notes = updatedNotes
                    )
                }
            }

            // 2. Bild- & Namens-Prüfung über ProductImageResolver
            val resolved = ProductImageResolver.resolveOffProductDetails(item.name, item.barcode)
            val validatedName = resolved.validatedName?.takeIf { candidate ->
                !isLockedByStage1 && ReceiptImportSanitizer.isValidOffProductNameMatch(item.name, candidate)
            }

            var workingItem = if (resolved.imageUrl != null || validatedName != null || resolved.brand != null || resolved.nutriScore != null) {
                item.copy(
                    name = validatedName ?: item.name,
                    brand = resolved.brand ?: item.brand,
                    imageUrl = item.imageUrl?.takeIf { it.isNotBlank() } ?: resolved.imageUrl,
                    nutriScore = resolved.nutriScore ?: item.nutriScore,
                    kcal = if (item.kcal > 0) item.kcal else (resolved.kcal ?: item.kcal)
                )
            } else {
                item
            }

            // 3. Falls weiterhin keine Nährwerte vorhanden sind (z. B. unverpacktes Grundlebensmittel): Open Food Facts -> USDA FoodData Central
            if (workingItem.kcal == 0) {
                val fallbackProduct = productRepository.searchFoodsWithUsdaFallback(
                    query = cleanSearchTerm(workingItem.name),
                    requireNutrition = true
                ).firstOrNull()
                if (fallbackProduct != null) {
                    val bestImg = fallbackProduct.imageFrontUrl?.takeIf { it.isNotBlank() }
                        ?: fallbackProduct.imageUrl?.takeIf { it.isNotBlank() }
                        ?: fallbackProduct.imageSmallUrl?.takeIf { it.isNotBlank() }
                    val updatedNotes = com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                        existingNotes = workingItem.notes,
                        sourceName = fallbackProduct.sourceName,
                        sourceType = fallbackProduct.sourceType,
                        ingredientsText = fallbackProduct.resolvedIngredientsText()
                    )
                    workingItem = workingItem.copy(
                        brand = fallbackProduct.marke ?: workingItem.brand,
                        imageUrl = workingItem.imageUrl?.takeIf { it.isNotBlank() } ?: bestImg,
                        nutriScore = fallbackProduct.nutriScore?.uppercase(Locale.ROOT) ?: workingItem.nutriScore,
                        kcal = fallbackProduct.nutriments?.kcal100g?.toInt() ?: workingItem.kcal,
                        sugar = if (workingItem.sugar > 0.0) workingItem.sugar else (fallbackProduct.nutriments?.sugars100g ?: workingItem.sugar),
                        salt = if (workingItem.salt > 0.0) workingItem.salt else (fallbackProduct.nutriments?.salt100g ?: workingItem.salt),
                        protein = if (workingItem.protein > 0.0) workingItem.protein else (fallbackProduct.nutriments?.proteins100g ?: workingItem.protein),
                        fat = if (workingItem.fat > 0.0) workingItem.fat else (fallbackProduct.nutriments?.fat100g ?: workingItem.fat),
                        notes = updatedNotes
                    )
                }
            }
            workingItem
        } catch (e: Exception) {
            Log.e("FridgeViewModel", "Fehler bei ProductImageResolver enrichment für '${item.name}'", e)
            item
        }
    }

    fun confirmAndImport() {
        viewModelScope.launch {
            val candidates = importCandidates.value
            var toImport = candidates.filter { selectedItems.value.contains(it.id) }

            if (toImport.isEmpty() && candidates.isNotEmpty()) {
                toImport = candidates
            }

            if (toImport.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "Keine Artikel zum Speichern vorhanden.", Toast.LENGTH_SHORT).show()
                }
                showImportPreview.value = false
                return@launch
            }

            // FIX: Tatsächlich neu angelegte vs. aktualisierte Datensätze exakt zählen (kein "35 gespeichert" bei 32 im Vorrat).
            var newlySavedCount = 0
            var updatedCount = 0
            toImport.forEach { item ->
                // Finale Korrektur abspeichern, falls der Name manuell geändert wurde
                teachItemCorrection(item, newName = item.name)

                val duplicateHash = item.importHash
                if (item.isDuplicate && duplicateHash != null) {
                    val existingList = dao.getItemsByImportHash(duplicateHash)
                    if (existingList.isNotEmpty()) {
                        existingList.forEach { existing ->
                            existing.name = item.name
                            existing.category = item.category
                            existing.price = item.price
                            existing.lastPrice = item.lastPrice
                            existing.isVegan = item.isVegan
                            existing.storageLocation = item.storageLocation
                            existing.imageUrl = item.imageUrl ?: existing.imageUrl
                            dao.updateItem(existing)
                        }
                        updatedCount++
                        return@forEach
                    }
                }
                if (addItemAndReport(item)) {
                    newlySavedCount++
                }
            }
            showImportPreview.value = false
            importCandidates.value = emptyList()
            selectedItems.value = emptySet()
            receiptBitmap.value = null
            receiptPageBitmaps.value = emptyList()
            detectedReceiptTotal.value = 0.0
            detectedDepositSum.value = 0.0
            detectedDiscountSum.value = 0.0
            removedOverlapCount.intValue = 0
            stitchedReceiptText.value = ""
            // FIX: Nach Abschluss des Imports Undo-Zustand und Herkunft sauber zurücksetzen
            resetReanalysisState()
            aiReanalysisNotice.value = null
            isPurchaseDateDetected.value = false
            fetchMissingImages()
            val savedMsg = when {
                newlySavedCount > 0 && updatedCount > 0 -> "$newlySavedCount Artikel gespeichert ($updatedCount aktualisiert)!"
                newlySavedCount > 0 -> "$newlySavedCount Artikel gespeichert!"
                else -> "$updatedCount Artikel aktualisiert!"
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, savedMsg, Toast.LENGTH_SHORT).show()
            }
            if (shareCorrectionsEnabled.value) {
                syncPendingCorrections()
            }
        }
    }

    fun enrichItemManually(item: FridgeItem) {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Lade Produktdaten & Nährwerte...", "", null)
            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, "Suche in offenen Produktdatenbanken...", Toast.LENGTH_SHORT).show()
            }
            val enriched = enrichProductDetails(item)
            if (enriched != item) {
                updateItem(enriched)
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "Daten & Bild erfolgreich aktualisiert!", Toast.LENGTH_SHORT).show()
                }
            } else {
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "Keine neuen Daten gefunden.", Toast.LENGTH_SHORT).show()
                }
            }
            com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Produktdaten & Nährwerte geladen")
        }
    }

    fun freezeItemToday(item: FridgeItem, drawer: Int = 1) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val cat = item.category.lowercase()
                val addDays = when {
                    cat.contains("fleisch") || cat.contains("fisch") || cat.contains("wurst") -> 90
                    cat.contains("brot") || cat.contains("back") -> 90
                    cat.contains("obst") || cat.contains("gemüse") -> 180
                    else -> 90
                }
                val newExpiry = now + addDays * 24L * 60L * 60L * 1000L
                val updated = item.copy(
                    storageLocation = "Gefrierfach",
                    isFrozen = true,
                    freezerDrawer = drawer,
                    expiryDate = newExpiry,
                    lastModified = now
                )
                dao.updateItem(updated)
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "${item.name} in Schublade $drawer eingefroren (MHD +$addDays Tage)", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("FridgeViewModel", "Fehler beim Einfrieren", e)
            }
        }
    }

    suspend fun compareRetailerPrices(items: List<ShoppingItem>): Map<String, Double> = offerRepository.calculateBestRetailer(items)
}

data class ParsedShoppingInput(
    val name: String,
    val quantity: Int = 1,
    val unit: String = "Stk."
)

fun parseShoppingInputItem(raw: String): ParsedShoppingInput {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ParsedShoppingInput("")

    val regexWithUnit = Regex("""^(\d+(?:[.,]\d+)?)\s*(x|stk|stück|g|kg|l|ml|pck|packung|dose|flasche|fl|glas|beutel|bund)?\.?\s+(.+)""", RegexOption.IGNORE_CASE)
    val match = regexWithUnit.find(trimmed)
    if (match != null) {
        val qtyStr = match.groupValues[1].replace(',', '.')
        val qty = qtyStr.toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: 1
        val unitRaw = match.groupValues[2].lowercase()
        val itemName = match.groupValues[3].trim()
        val unit = when (unitRaw) {
            "x", "stk", "stück" -> "Stk."
            "g" -> "g"
            "kg" -> "kg"
            "l" -> "L"
            "ml" -> "ml"
            "pck", "packung" -> "Pck."
            "dose" -> "Dose"
            "flasche", "fl" -> "Fl."
            "glas" -> "Glas"
            "beutel" -> "Beutel"
            "bund" -> "Bund"
            else -> "Stk."
        }
        if (itemName.isNotBlank()) {
            return ParsedShoppingInput(itemName, qty, unit)
        }
    }

    val regexSuffix = Regex("""^(.+?)\s+(\d+(?:[.,]\d+)?)\s*(x|stk|stück|g|kg|l|ml|pck|packung|dose|flasche|fl|glas|beutel|bund)?\.?$""", RegexOption.IGNORE_CASE)
    val matchSuffix = regexSuffix.find(trimmed)
    if (matchSuffix != null) {
        val itemName = matchSuffix.groupValues[1].trim()
        val qtyStr = matchSuffix.groupValues[2].replace(',', '.')
        val qty = qtyStr.toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: 1
        val unitRaw = matchSuffix.groupValues[3].lowercase()
        val unit = when (unitRaw) {
            "x", "stk", "stück" -> "Stk."
            "g" -> "g"
            "kg" -> "kg"
            "l" -> "L"
            "ml" -> "ml"
            "pck", "packung" -> "Pck."
            "dose" -> "Dose"
            "flasche", "fl" -> "Fl."
            "glas" -> "Glas"
            "beutel" -> "Beutel"
            "bund" -> "Bund"
            else -> "Stk."
        }
        if (itemName.isNotBlank()) {
            return ParsedShoppingInput(itemName, qty, unit)
        }
    }

    return ParsedShoppingInput(trimmed, 1, "Stk.")
}
