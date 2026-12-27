// FIX: Ordner-Wächter (FolderObserverWorker) speichert Beleg-Positionen nun persistent, bevor die Quelldatei als erledigt markiert wird.
package com.example.myapplication.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID

data class UnconfirmedReceiptItem(
    val id: String = UUID.randomUUID().toString(),
    val rawText: String,
    val suggestedName: String,
    val price: Double = 0.0,
    val quantity: Int = 1,
    val unit: String = "Stk.",
    val category: String = "Sonstiges",
    val sourceFile: String? = null,
    val purchaseDate: Long = System.currentTimeMillis(), // FIX: Kaufdatum und Supermarkt in UnconfirmedReceiptItem aufgenommen
    val supermarket: String? = null
)

object UnconfirmedReceiptsRepository {
    private val _unconfirmedItems = MutableStateFlow<List<UnconfirmedReceiptItem>>(emptyList())
    val unconfirmedItems: StateFlow<List<UnconfirmedReceiptItem>> = _unconfirmedItems.asStateFlow()
    private var persistenceFile: File? = null
    private val gson = Gson()

    fun init(context: Context) {
        try {
            persistenceFile = File(context.applicationContext.filesDir, "unconfirmed_receipt_items.json")
            if (persistenceFile?.exists() == true) {
                val json = persistenceFile?.readText()
                if (!json.isNullOrBlank()) {
                    val type = object : TypeToken<List<UnconfirmedReceiptItem>>() {}.type
                    val list: List<UnconfirmedReceiptItem> = gson.fromJson(json, type) ?: emptyList()
                    _unconfirmedItems.value = list
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Synchronized private fun persist() {
        try {
            persistenceFile?.let { file ->
                val json = gson.toJson(_unconfirmedItems.value)
                file.writeText(json)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun addItem(item: UnconfirmedReceiptItem) {
        _unconfirmedItems.update { current ->
            if (current.none { it.rawText.equals(item.rawText, ignoreCase = true) }) {
                current + item
            } else {
                current
            }
        }
        persist()
    }

    fun addItems(items: List<UnconfirmedReceiptItem>) {
        _unconfirmedItems.update { current ->
            fun key(item: UnconfirmedReceiptItem) = if (item.id.startsWith("imap:")) item.id
                else "text:" + item.rawText.lowercase().trim()
            val existing = current.map(::key).toMutableSet()
            val newItems = items.filter { item ->
                if (item.id.startsWith("imap:")) existing.add(key(item)) else key(item) !in existing
            }
            current + newItems
        }
        persist()
    }

    fun removeItem(id: String) {
        _unconfirmedItems.update { current -> current.filterNot { it.id == id } }
        persist()
    }

    fun clear() {
        _unconfirmedItems.value = emptyList()
        persist()
    }
}
