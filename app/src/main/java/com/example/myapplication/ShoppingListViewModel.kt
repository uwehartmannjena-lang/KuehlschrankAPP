// FIX: Mindestbestand-Automatik, Laufweg-Sortierung für Einkäufe und JSON-Backup-Funktion implementiert.
package com.example.myapplication

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.ConsumptionPattern
import com.example.myapplication.data.FoodCategory
import com.example.myapplication.data.FridgeDao
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.data.ShoppingListDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

typealias ShoppingViewModel = ShoppingListViewModel

class ShoppingListViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val shoppingListDao = AppDatabase.getDatabase(application).shoppingListDao()
    private val fridgeDao = AppDatabase.getDatabase(application).fridgeItemDao()

    // Laufweg-Sortierung: Obst & Gemüse -> Brot & Backwaren -> Kühlung & Milch -> Fleisch & Fisch -> Vorrat -> Getränke -> Drogerie/Haushalt -> Sonstiges
    val shoppingItems: StateFlow<List<ShoppingItem>> = shoppingListDao.getAllShoppingItems()
        .map { list ->
            list.sortedWith(
                compareBy<ShoppingItem> { it.isChecked }
                    .thenBy { CategoryDetector.detectCategory(it.name).aisleOrder }
                    .thenBy { it.name }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // FIX: Duplikat-Warnung mit Abbruchschutz (Job.cancel + Generation-Token + isActive) gegen veraltete Suchergebnisse
    private val _duplicateWarningHint = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val duplicateWarningHint: StateFlow<String?> = _duplicateWarningHint
    private var duplicateCheckJob: kotlinx.coroutines.Job? = null
    private val duplicateCheckGeneration = AtomicLong(0L)

    fun checkDuplicateAsync(query: String) {
        duplicateCheckJob?.cancel()
        val generation = duplicateCheckGeneration.incrementAndGet()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _duplicateWarningHint.value = null
            return
        }
        val appContext = getApplication<Application>()
        duplicateCheckJob = viewModelScope.launch(Dispatchers.IO) {
            val hint = try {
                val items = fridgeDao.getAllFridgeItemsSync()
                if (!isActive || duplicateCheckGeneration.get() != generation) return@launch
                buildDuplicateHint(trimmed, items, context = appContext)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
            if (isActive && duplicateCheckGeneration.get() == generation) {
                _duplicateWarningHint.value = hint
            }
        }
    }

    // Prädiktive Nachkauf-Vorschläge basierend auf ConsumptionPattern.predictedNextNeed
    val suggestedRestockItems: StateFlow<List<ConsumptionPattern>> = fridgeDao.getAllConsumptionPatterns()
        .map { patterns ->
            val now = System.currentTimeMillis()
            val threeDaysMs = 3 * 24 * 60 * 60 * 1000L
            patterns.filter { pattern ->
                pattern.predictedNextNeed > 0 && pattern.predictedNextNeed <= (now + threeDaysMs)
            }.sortedBy { it.predictedNextNeed }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun getCategoryForItem(item: ShoppingItem): FoodCategory {
        return CategoryDetector.detectCategory(item.name)
    }

    fun onItemChecked(item: ShoppingItem, onTransferSuccess: ((String) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val cat = CategoryDetector.detectCategory(item.name)
            val expiryMs = System.currentTimeMillis() + (cat.expiryDays * 24 * 60 * 60 * 1000L)
            val fridgeItem = FridgeItem(
                name = item.name.trim(),
                quantity = item.quantity.coerceAtLeast(1).toDouble(),
                unit = item.unit.ifBlank { "Stk." },
                category = cat.displayName,
                storageLocation = "Kühlschrank",
                expiryDate = expiryMs,
                price = item.priceEstimate,
                purchaseDate = System.currentTimeMillis()
            )
            fridgeDao.insertItem(fridgeItem)
            shoppingListDao.deleteShoppingItem(item)

            withContext(Dispatchers.Main) {
                // FIX: Hartkodierten Text in strings.xml ausgelagert
                val msg = getApplication<Application>().getString(R.string.shopping_item_moved_to_fridge, item.name)
                onTransferSuccess?.invoke(msg)
            }
        }
    }

    fun addItem(name: String, quantity: Int = 1, unit: String = "Stk.") {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val newItem = ShoppingItem(
                name = cleanName,
                quantity = quantity.coerceAtLeast(1),
                unit = unit.ifBlank { "Stk." },
                isChecked = false
            )
            shoppingListDao.insertShoppingItem(newItem)
        }
    }

    fun addSuggestedRestockItem(pattern: ConsumptionPattern) {
        addItem(name = pattern.itemName, quantity = 1, unit = pattern.unit.ifBlank { "Stk." })
    }

    fun deleteItem(item: ShoppingItem) {
        viewModelScope.launch(Dispatchers.IO) {
            shoppingListDao.deleteShoppingItem(item)
        }
    }

    fun updateQuantity(item: ShoppingItem, newQuantity: Int) {
        if (newQuantity <= 0) {
            deleteItem(item)
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                shoppingListDao.updateShoppingItem(item.copy(quantity = newQuantity))
            }
        }
    }

    companion object {
        // FIX: Exakte Treffer bevorzugen, nach Produktname + Einheit gruppieren (keine Vermischung z. B. l/ml) und sauber lokalisieren
        fun buildDuplicateHint(
            query: String,
            items: List<FridgeItem>,
            nowMs: Long = System.currentTimeMillis(),
            context: android.content.Context? = null
        ): String? {
            val cleanQuery = query.trim().lowercase(java.util.Locale.ROOT)
            if (cleanQuery.length < 2) return null

            val activeItems = items.filter { !it.isDeleted && it.quantity > 0.0 }
            val exactMatches = activeItems.filter {
                it.name.trim().lowercase(java.util.Locale.ROOT) == cleanQuery
            }
            val matching = if (exactMatches.isNotEmpty()) {
                exactMatches
            } else {
                activeItems.filter { item ->
                    val itemName = item.name.trim().lowercase(java.util.Locale.ROOT)
                    itemName.contains(cleanQuery) || cleanQuery.contains(itemName)
                }
            }
            if (matching.isEmpty()) return null

            val groups = matching
                .groupBy {
                    it.name.trim().lowercase(java.util.Locale.ROOT) to
                        it.unit.trim().lowercase(java.util.Locale.ROOT)
                }
                .values
                .map { groupItems ->
                    val representative = groupItems.minByOrNull { it.expiryDate ?: Long.MAX_VALUE } ?: groupItems.first()
                    val totalQty = groupItems.sumOf { it.quantity }
                    val qtyStr = com.example.myapplication.data.CurrencyFormatter.formatQuantity(totalQty)
                    val unitStr = representative.unit.trim()
                    val label = if (unitStr.isNotEmpty()) {
                        "$qtyStr $unitStr ${representative.name.trim()}"
                    } else {
                        "${qtyStr}× ${representative.name.trim()}"
                    }
                    Triple(representative.expiryDate ?: Long.MAX_VALUE, representative.name.trim(), label)
                }
                .sortedWith(compareBy<Triple<Long, String, String>> { it.first }.thenBy { it.second.lowercase(java.util.Locale.ROOT) })

            val visibleLabels = groups.take(2).map { it.third }.toMutableList()
            val remainingCount = groups.size - 2
            if (remainingCount > 0) {
                visibleLabels.add(
                    context?.getString(R.string.shopping_duplicate_more, remainingCount)
                        ?: "+$remainingCount weitere"
                )
            }

            val earliestExpiry = groups.firstOrNull()?.first?.takeIf { it != Long.MAX_VALUE }
            val mhdSuffix = earliestExpiry?.let { exp ->
                val days = com.example.myapplication.data.ExpiryCalendar.daysRemaining(exp, nowMs)
                val mhdText = when {
                    days < 0 -> context?.getString(R.string.shopping_duplicate_mhd_expired) ?: "abgelaufen"
                    days == 0 -> context?.getString(R.string.shopping_duplicate_mhd_today) ?: "MHD heute"
                    days == 1 -> context?.getString(R.string.shopping_duplicate_mhd_tomorrow) ?: "MHD morgen"
                    else -> context?.getString(R.string.shopping_duplicate_mhd_days, days) ?: "MHD in $days Tagen"
                }
                " · $mhdText"
            }.orEmpty()

            val summary = visibleLabels.joinToString(", ") + mhdSuffix
            return context?.getString(R.string.shopping_duplicate_in_stock, summary)
                ?: "Schon im Vorrat: $summary"
        }
    }
}
