// FIX: Jetpack AppState für UI/Background-Entkopplung integriert
package com.example.myapplication

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.Product
import com.example.myapplication.data.ProductDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Globaler Jetpack AppState zur strikten Entkopplung von UI und speicherintensiven Hintergrundprozessen.
 * Verlagert speicherintensive Tasks (Room Paging für 424k Artikel) und Netzwerkaufgaben (IMAP EmailFetchWorker)
 * in den application-weiten AppState, damit sie beim Minimieren der App ungestört weiterlaufen (Doze 3.0 & ANR-Schutz).
 */
class AppState private constructor(private val appContext: Context) {

    // Eigener Application-Scope: Überlebt Lifecycle-Events (Minimieren, Drehen, Activity-Zerstörung)
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val productDao: ProductDao by lazy {
        MarketProductDatabase.getInstance(appContext).productDao()
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isEmailSyncing = MutableStateFlow(value = false)
    val isEmailSyncing: StateFlow<Boolean> = _isEmailSyncing.asStateFlow()

    /**
     * Speicherintensiver Paging-Stream für die 424k Artikel aus der Room-Datenbank.
     * Im appScope gecacht, um Recomputation und UI-Freezes (ANRs) beim Minimieren zu verhindern.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val productsFlow: Flow<PagingData<Product>> = _searchQuery
        .flatMapLatest { query ->
            searchProducts(query)
        }
        .cachedIn(appScope)

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /**
     * Erstellt einen Paging-Flow mit optimierter PagingConfig (pageSize = 30, prefetchDistance = 10, maxSize = 200)
     * für performanten Speicherverbrauch bei über 400.000 Artikeln.
     */
    fun searchProducts(query: String): Flow<PagingData<Product>> {
        return try {
            Pager(
                config = PagingConfig(
                    pageSize = 30,
                    prefetchDistance = 10,
                    enablePlaceholders = false,
                    maxSize = 200,
                ),
                pagingSourceFactory = { productDao.searchProducts(query) }
            ).flow
                .map { pagingData ->
                    pagingData.map { it.toProduct() }
                }
                .cachedIn(appScope)
        } catch (e: Exception) {
            Log.e(TAG, "Fehler bei Room-Paging für '$query'", e)
            emptyFlow()
        }
    }

    /**
     * Startet den IMAP EmailFetchWorker im Hintergrund entkoppelt von der UI.
     * Nutzt Expedited Work Request und Doze-Resistenz, um auch beim Minimieren der App weiterzulaufen.
     */
    fun triggerEmailSync() {
        appScope.launch(Dispatchers.IO) {
            try {
                _isEmailSyncing.value = true
                Log.d(TAG, "Starte entkoppelten E-Mail-Abruf via AppState...")
                EmailFetchWorker.runOnce(appContext)
            } catch (e: Exception) {
                Log.e(TAG, "Fehler beim Anstoßen des E-Mail-Abrufs im AppState", e)
            } finally {
                _isEmailSyncing.value = false
            }
        }
    }

    companion object {
        private const val TAG = "AppState"

        @Volatile
        private var INSTANCE: AppState? = null

        fun getInstance(context: Context): AppState {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppState(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

/**
 * MainViewModel verbindet Compose UI mit dem AppState.
 * Leichtgewichtig und frei von blockierenden Tasks (ANR-Prävention).
 */
class MainViewModel(
    application: Application,
    private val appState: AppState = AppState.getInstance(application)
) : AndroidViewModel(application) {

    val searchQuery: StateFlow<String> = appState.searchQuery
    val productsFlow: Flow<PagingData<Product>> = appState.productsFlow
    val isEmailSyncing: StateFlow<Boolean> = appState.isEmailSyncing

    fun onSearchQueryChanged(newQuery: String) {
        appState.updateSearchQuery(newQuery)
    }

    fun syncEmails() {
        appState.triggerEmailSync()
    }
}
