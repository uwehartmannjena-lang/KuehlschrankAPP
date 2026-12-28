package com.example.myapplication

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.BarcodeScanResult
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.ProductData
import com.example.myapplication.data.ProductRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.
data class BarcodeUiState(
    val isLoading: Boolean = false,
    val scannedProduct: BarcodeScanResult.Success? = null,
    val showManualInputDialog: Boolean = false,
    val pendingBarcode: String? = null,
    val errorMessage: String? = null,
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
    val ingredientsText: String? = null,
    val searchResults: List<ProductData> = emptyList(),
    val scanMode: ScanMode = ScanMode.ADD
)

enum class ScanMode {
    ADD, REMOVE
}

class BarcodeScannerViewModel(
    application: Application,
    private val repository: ProductRepository = ProductRepository(
        dao = AppDatabase.getDatabase(application).fridgeItemDao(),
        marketProductDao = MarketProductDatabase.getInstance(application).marketProductDao(),
        productDao = MarketProductDatabase.getInstance(application).productDao()
    )
) : AndroidViewModel(application) {

    private val dao = AppDatabase.getDatabase(application).fridgeItemDao()

    private val _uiState = MutableStateFlow(BarcodeUiState())
    val uiState: StateFlow<BarcodeUiState> = _uiState.asStateFlow()

    fun toggleScanMode() {
        _uiState.value = _uiState.value.copy(
            scanMode = if (_uiState.value.scanMode == ScanMode.ADD) ScanMode.REMOVE else ScanMode.ADD
        )
    }

    fun onBarcodeScanned(barcode: String) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                errorMessage = null,
                scannedProduct = null,
                nutriScore = null,
                caloriesKcal = null,
                fat = null,
                saturatedFat = null,
                carbohydrates = null,
                sugars = null,
                proteins = null,
                salt = null,
                sourceName = null,
                sourceType = null,
                ingredientsText = null
            )

            when (val result = repository.lookupBarcode(cleanBarcode)) {
                is BarcodeScanResult.Success -> {
                    if (_uiState.value.scanMode == ScanMode.REMOVE) {
                        handleReverseScan(result.barcode, result.name)
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            scannedProduct = result,
                            showManualInputDialog = false,
                            pendingBarcode = null,
                            errorMessage = null,
                            nutriScore = result.nutriScore,
                            caloriesKcal = result.caloriesKcal,
                            fat = result.fat,
                            saturatedFat = result.saturatedFat,
                            carbohydrates = result.carbohydrates,
                            sugars = result.sugars,
                            proteins = result.proteins,
                            salt = result.salt,
                            sourceName = result.sourceName,
                            sourceType = result.sourceType,
                            ingredientsText = result.ingredientsText
                        )
                    }
                }
                is BarcodeScanResult.Failure.NotFound -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        scannedProduct = null,
                        showManualInputDialog = true,
                        pendingBarcode = cleanBarcode,
                        errorMessage = "Artikel nicht gelistet. Bitte manuell erfassen."
                    )
                }
                is BarcodeScanResult.Failure.NetworkError -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        scannedProduct = null,
                        showManualInputDialog = true,
                        pendingBarcode = cleanBarcode,
                        errorMessage = "Offline oder Netzwerk-Timeout. Bitte Artikel manuell eingeben."
                    )
                }
            }
        }
    }

    private suspend fun handleReverseScan(barcode: String, name: String) {
        try {
            // Find item in inventory
            val inventoryItems = dao.getAllFridgeItemsSync()
            val matchedItem = inventoryItems.find { it.barcode == barcode || it.name.equals(name, ignoreCase = true) }
            
            if (matchedItem != null) {
                val newQuantity = matchedItem.quantity - 1
                if (newQuantity > 0) {
                    dao.updateItem(matchedItem.copy(quantity = newQuantity))
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = "${matchedItem.name} Menge reduziert auf $newQuantity."
                    )
                } else {
                    dao.deleteItem(matchedItem)
                    dao.insertShoppingItem(com.example.myapplication.data.ShoppingItem(
                        name = matchedItem.name,
                        quantity = 1,
                        unit = matchedItem.unit,
                        category = matchedItem.category,
                        urgency = "STOCK",
                        note = "Automatisch bei Verbrauch (Reverse-Scan) hinzugefügt"
                    ))
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = "${matchedItem.name} aufgebraucht und auf Einkaufsliste gesetzt!"
                    )
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "Artikel nicht im Bestand gefunden."
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                errorMessage = "Fehler beim Mülleimer-Scan."
            )
        }
    }

    fun saveManualEntry(
        name: String,
        brand: String? = null,
        quantity: Int = 1,
        unit: String = "Stk.",
        category: String = "Sonstiges",
        nutriScore: String? = null,
        caloriesKcal: Double? = null,
        fat: Double? = null,
        saturatedFat: Double? = null,
        carbohydrates: Double? = null,
        sugars: Double? = null,
        proteins: Double? = null,
        salt: Double? = null
    ) {
        val barcode = _uiState.value.pendingBarcode ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            repository.saveManualBarcodeProduct(
                barcode = barcode,
                name = name,
                brand = brand,
                quantity = quantity,
                unit = unit,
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
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                showManualInputDialog = false,
                pendingBarcode = null,
                errorMessage = null,
                nutriScore = nutriScore,
                caloriesKcal = caloriesKcal,
                fat = fat,
                saturatedFat = saturatedFat,
                carbohydrates = carbohydrates,
                sugars = sugars,
                proteins = proteins,
                salt = salt,
                scannedProduct = BarcodeScanResult.Success(
                    barcode = barcode,
                    name = name,
                    brand = brand,
                    quantity = quantity,
                    unit = unit,
                    category = category,
                    isFromOfflineDb = true,
                    nutriScore = nutriScore,
                    caloriesKcal = caloriesKcal,
                    fat = fat,
                    saturatedFat = saturatedFat,
                    carbohydrates = carbohydrates,
                    sugars = sugars,
                    proteins = proteins,
                    salt = salt
                )
            )
        }
    }

    fun dismissManualDialog() {
        _uiState.value = _uiState.value.copy(
            showManualInputDialog = false,
            pendingBarcode = null,
            errorMessage = null
        )
    }

    fun clearScannedProduct() {
        _uiState.value = _uiState.value.copy(
            scannedProduct = null,
            nutriScore = null,
            caloriesKcal = null,
            fat = null,
            saturatedFat = null,
            carbohydrates = null,
            sugars = null,
            proteins = null,
            salt = null,
            sourceName = null,
            sourceType = null,
            ingredientsText = null
        )
    }

    /**
     * Sucht unverpackte Grundlebensmittel mit Fallback auf Open Food Facts und USDA FoodData Central.
     */
    fun searchFoodsWithFallback(query: String) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) {
            _uiState.value = _uiState.value.copy(searchResults = emptyList())
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val results = repository.searchFoodsWithUsdaFallback(cleanQuery)
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                searchResults = results
            )
        }
    }
}
