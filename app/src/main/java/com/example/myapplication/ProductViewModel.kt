// FIX: Room Paging 3 für flüssige Suche in großer Produktdatenbank implementiert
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
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.Product
import com.example.myapplication.data.ProductDao
import com.example.myapplication.data.ProductEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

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

class ProductViewModel(
    application: Application,
    private val productDao: ProductDao = MarketProductDatabase.getInstance(application).productDao()
) : AndroidViewModel(application) {

    val availableCount = productDao.observeAvailableCount()
    private val recent = MutableStateFlow<List<String>>(emptyList())
    val recentSearches = recent.asStateFlow()

    fun rememberSearch() {
        val term = _searchQuery.value.trim()
        if (term.isNotEmpty()) {
            recent.value = (listOf(term) + recent.value.filterNot { it.equals(term, true) }).take(5)
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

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
