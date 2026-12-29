// FIX: Room Paging 3 für flüssige Suche in großer Produktdatenbank implementiert
// FIX: Katalog-Suche bei leerem lokalem Treffer auf ProductRepository.searchFoodsWithUsdaFallback() (Open Food Facts -> USDA FoodData Central) erweitert.
package com.example.myapplication

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.OpenFoodFactsRepository
import com.example.myapplication.data.Product
import com.example.myapplication.data.ProductDao
import com.example.myapplication.data.ProductData
import com.example.myapplication.data.ProductEntity
import com.example.myapplication.data.ProductRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

fun ProductEntity.toProduct(): Product = Product(
    id = id,
    name = cleanName,
    barcode = receiptPattern,
    category = category,
    defaultStorage = defaultStorage,
    expiryDays = defaultShelfLifeDays,
    allergens = allergens ?: "",
    kcal = caloriesKcal?.toInt() ?: 0,
    supermarket = market,
    updatedAt = updatedAt,
    isDeleted = isDeleted
)

private fun ProductData.toCatalogProduct(offRepository: OpenFoodFactsRepository): Product {
    val displayName = resolvedDisplayName() ?: "Produkt"
    val bestImg = imageFrontUrl?.takeIf { it.isNotBlank() }
        ?: imageUrl?.takeIf { it.isNotBlank() }
        ?: imageSmallUrl?.takeIf { it.isNotBlank() }
    val resolvedCategory = offRepository.mapOpenFoodFactsCategory(
        categories = categories,
        categoriesTags = categoriesTags,
        sourceType = sourceType
    )
    return Product(
        id = code?.takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString(),
        name = displayName,
        barcode = code?.takeUnless { it.startsWith("usda:") },
        imageUrl = bestImg,
        category = resolvedCategory,
        kcal = nutriments?.kcal100g?.toInt() ?: 0,
        allergens = allergens.orEmpty(),
        supermarket = sourceName
    )
}

@OptIn(FlowPreview::class)
class ProductViewModel(
    application: Application,
    private val productDao: ProductDao = MarketProductDatabase.getInstance(application).productDao()
) : AndroidViewModel(application) {

    private val offRepository = OpenFoodFactsRepository()
    private val productRepository = ProductRepository(
        dao = AppDatabase.getDatabase(application).fridgeItemDao(),
        marketProductDao = MarketProductDatabase.getInstance(application).marketProductDao(),
        productDao = productDao,
        openFoodFactsRepository = offRepository
    )

    val availableCount = productDao.observeAvailableCount()
    private val recent = MutableStateFlow<List<String>>(emptyList())
    val recentSearches = recent.asStateFlow()

    private val _onlineFallbackProducts = MutableStateFlow<List<Product>>(emptyList())
    val onlineFallbackProducts = _onlineFallbackProducts.asStateFlow()

    private val _isOnlineSearching = MutableStateFlow(false)
    val isOnlineSearching = _isOnlineSearching.asStateFlow()

    fun rememberSearch() {
        val term = _searchQuery.value.trim()
        if (term.isNotEmpty()) {
            recent.value = (listOf(term) + recent.value.filterNot { it.equals(term, true) }).take(5)
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    init {
        viewModelScope.launch {
            _searchQuery
                .debounce(350)
                .collectLatest { rawQuery ->
                    val cleanQuery = rawQuery.trim()
                    if (cleanQuery.length < 2) {
                        _onlineFallbackProducts.value = emptyList()
                        _isOnlineSearching.value = false
                        return@collectLatest
                    }
                    val localHit = try {
                        productDao.searchProductsFast(cleanQuery, limit = 1).isNotEmpty()
                    } catch (_: Exception) {
                        false
                    }
                    if (localHit) {
                        _onlineFallbackProducts.value = emptyList()
                        _isOnlineSearching.value = false
                        return@collectLatest
                    }
                    _isOnlineSearching.value = true
                    val onlineHits = productRepository.searchFoodsWithUsdaFallback(
                        query = cleanQuery,
                        skipLocal = true
                    )
                    _onlineFallbackProducts.value = onlineHits.map { it.toCatalogProduct(offRepository) }
                    _isOnlineSearching.value = false
                }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val productsFlow: Flow<PagingData<Product>> = _searchQuery
        .flatMapLatest { query ->
            searchProducts(query)
        }
        .cachedIn(viewModelScope)

    fun onSearchQueryChanged(newQuery: String) {
        _searchQuery.value = newQuery
    }

    /**
     * Stellt die Produktdatenbank als paginierten Stream für die Compose-UI bereit.
     * Nutzt Paging 3 mit pageSize = 20 zur Vermeidung von Rucklern bei großen Datenmengen.
     * Mit Try-Catch gegen Abfragefehler abgesichert.
     */
    fun searchProducts(query: String): Flow<PagingData<Product>> {
        return try {
            Pager(
                config = PagingConfig(
                    // FIX: Nur die Umgebung der aktuellen Katalogseite im Speicher halten.
                    pageSize = 20,
                    maxSize = 120,
                    prefetchDistance = 5,
                    enablePlaceholders = false
                ),
                pagingSourceFactory = { productDao.searchProducts(query) }
            ).flow
                .map { pagingData ->
                    pagingData.map { it.toProduct() }
                }
        } catch (e: Exception) {
            Log.e("ProductViewModel", "Fehler bei der Paging-Abfrage für '$query'", e)
            emptyFlow()
        }
    }
}
