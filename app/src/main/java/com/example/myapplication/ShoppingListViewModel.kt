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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    // FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste und Startbildschirm-Widget für MHD & Einkäufe integriert.
    private val _duplicateWarningHint = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val duplicateWarningHint: StateFlow<String?> = _duplicateWarningHint
    private var duplicateCheckJob: kotlinx.coroutines.Job? = null

    fun checkDuplicateAsync(query: String) {
        duplicateCheckJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _duplicateWarningHint.value = null
            return
        }
        duplicateCheckJob = viewModelScope.launch(Dispatchers.IO) {
            val hint = try {
                val items = fridgeDao.getAllFridgeItemsSync()
                buildDuplicateHint(trimmed, items)
            } catch (_: Exception) {
                null
            }
            _duplicateWarningHint.value = hint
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
        // FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste und Startbildschirm-Widget für MHD & Einkäufe integriert.
        fun buildDuplicateHint(
            query: String,
            items: List<FridgeItem>,
            nowMs: Long = System.currentTimeMillis()
        ): String? {
            val cleanQuery = query.trim().lowercase(java.util.Locale.ROOT)
            if (cleanQuery.length < 2) return null

            val matching = items.filter { item ->
                !item.isDeleted && item.quantity > 0.0 && run {
                    val itemName = item.name.trim().lowercase(java.util.Locale.ROOT)
                    itemName.contains(cleanQuery) || cleanQuery.contains(itemName)
                }
            }
            if (matching.isEmpty()) return null

            val best = matching.minByOrNull { it.expiryDate ?: Long.MAX_VALUE } ?: return null
            val totalQty = matching.sumOf { it.quantity }
            val qtyStr = com.example.myapplication.data.CurrencyFormatter.formatQuantity(totalQty)
            val mhdSuffix = best.expiryDate?.let { exp ->
                val days = com.example.myapplication.data.ExpiryCalendar.daysRemaining(exp, nowMs)
                when {
                    days < 0 -> " · abgelaufen"
                    days == 0 -> " · MHD heute"
                    days == 1 -> " · MHD morgen"
                    else -> " · MHD in $days Tagen"
                }
            }.orEmpty()
            return "Schon im Vorrat: ${qtyStr}× ${best.name}$mhdSuffix"
        }
    }
}
