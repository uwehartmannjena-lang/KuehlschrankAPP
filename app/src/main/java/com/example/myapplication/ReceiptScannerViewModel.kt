// FIX: E-Mail-Postfach-Scan und PDF-Extraktion für automatisierte Kassenbon-Übernahme implementiert.
package com.example.myapplication

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.UnconfirmedReceiptItem
import com.example.myapplication.data.UnconfirmedReceiptsRepository
import com.example.myapplication.data.UserLearnedCorrection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReceiptScannerViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val fridgeItemDao = db.fridgeItemDao()
    private val userLearnedDao = db.userLearnedDao()

    private val _isFetchingEmails = MutableStateFlow(false)
    val isFetchingEmails: StateFlow<Boolean> = _isFetchingEmails.asStateFlow()

    val itemsToConfirm: StateFlow<List<UnconfirmedReceiptItem>> =
        UnconfirmedReceiptsRepository.unconfirmedItems
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    fun confirmItem(item: UnconfirmedReceiptItem, correctedName: String) {
        val trimmed = correctedName.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            val fridgeItem = FridgeItem(
                name = trimmed,
                quantity = item.quantity,
                unit = item.unit,
                category = item.category,
                storageLocation = "Kühlschrank",
                price = item.price,
                expiryDate = System.currentTimeMillis() + (7L * 24 * 60 * 60 * 1000L),
                purchaseDate = item.purchaseDate, // FIX: Kaufdatum durchreichen
                supermarket = item.supermarket // FIX: Supermarkt durchreichen
            )
            fridgeItemDao.insertItem(fridgeItem)

            val correction = UserLearnedCorrection(
                receiptRawText = item.rawText,
                correctedName = trimmed,
                timestamp = System.currentTimeMillis()
            )
            userLearnedDao.insertCorrection(correction)
            ReceiptImportSanitizer.addLearnedCorrection(item.rawText, trimmed)

            UnconfirmedReceiptsRepository.removeItem(item.id)
        }
    }

    fun dismissItem(itemId: String) {
        UnconfirmedReceiptsRepository.removeItem(itemId)
    }

    /**
     * Ruft digitale Kassenbons (REWE, Netto) im Hintergrund oder aus lokalen E-Bon-Dateien ab
     * und leitet sie in die Liste unbestätigter Artikel weiter.
     */
    fun fetchEmailReceipts(context: Context, onComplete: ((Int) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _isFetchingEmails.value = true
            try {
                val products = EmailFetchWorker.fetchEmailReceiptsDirectly(context)
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(products.size)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(0)
                }
            } finally {
                _isFetchingEmails.value = false
            }
        }
    }
}
