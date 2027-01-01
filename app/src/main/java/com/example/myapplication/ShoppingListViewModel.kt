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
}
