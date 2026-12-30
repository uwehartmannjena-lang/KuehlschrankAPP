// FIX: Status- und Fehler-StateFlows für E-Mail-Postfach-Import in ReceiptScannerViewModel ergänzt.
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
import com.example.myapplication.EmailReceiptInfo
import com.example.myapplication.AppLogger
import com.example.myapplication.EmailFetchWorker
import com.example.myapplication.ReceiptImportSanitizer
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
                importHash = item.id.takeIf { it.startsWith("imap:") },
                quantity = item.quantity.toDouble(),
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

    // FIX: E-Mail-Bon-Abruf nach Button-Entfernung wieder vollständig verdrahtet (Shared ViewModel, Host-AlertDialog „Gefundene Kassenbons“)
    val foundEmailReceipts = MutableStateFlow<List<EmailReceiptInfo>>(emptyList())
    val showEmailReceiptSelectionDialog = MutableStateFlow(false)
    val isImportingSelectedEmails = MutableStateFlow(false)
    private val _emailStatusMessage = MutableStateFlow<String?>(null)
    val emailStatusMessage: StateFlow<String?> = _emailStatusMessage.asStateFlow()
    private val _emailErrorMessage = MutableStateFlow<String?>(null)
    val emailErrorMessage: StateFlow<String?> = _emailErrorMessage.asStateFlow()

    fun searchEmailReceipts(context: Context, onError: ((String) -> Unit)? = null, onFound: ((List<EmailReceiptInfo>) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _isFetchingEmails.value = true
            _emailErrorMessage.value = null
            _emailStatusMessage.value = "Verbinde mit E-Mail-Postfach und suche nach Kassenbons…"
            try {
                AppLogger.log("ReceiptScannerViewModel: Suche E-Mail-Kassenbons...")
                val receipts = EmailFetchWorker.discoverEmailReceipts(context)
                withContext(Dispatchers.Main) {
                    foundEmailReceipts.value = receipts
                    if (receipts.isNotEmpty()) {
                        _emailStatusMessage.value = "${receipts.size} Kassenbons im E-Mail-Postfach gefunden."
                        showEmailReceiptSelectionDialog.value = true
                        onFound?.invoke(receipts)
                    } else {
                        _emailStatusMessage.value = "Keine neuen E-Mail-Kassenbons gefunden."
                        android.widget.Toast.makeText(context, "Keine neuen E-Mail-Kassenbons von REWE oder Netto gefunden", android.widget.Toast.LENGTH_SHORT).show()
                        onFound?.invoke(emptyList())
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.message ?: "E-Mail-Login fehlgeschlagen. Bitte Zugangsdaten prüfen."
                AppLogger.log("ReceiptScannerViewModel Fehler: $errorMsg")
                withContext(Dispatchers.Main) {
                    _emailErrorMessage.value = errorMsg
                    _emailStatusMessage.value = null
                    onError?.invoke(errorMsg)
                    android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    _isFetchingEmails.value = false
                }
            }
        }
    }

    fun importSelectedReceipts(context: Context, selectedReceipts: List<EmailReceiptInfo>, onComplete: ((Int) -> Unit)? = null) {
        if (selectedReceipts.isEmpty()) {
            dismissEmailSelectionDialog()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            isImportingSelectedEmails.value = true
            try {
                AppLogger.log("ReceiptScannerViewModel: Importiere ${selectedReceipts.size} ausgewählte Bons...")
                val products = EmailFetchWorker.fetchAndProcessSelectedReceipts(context, selectedReceipts, enqueueForReview = false)
                if (products.isNotEmpty()) {
                    val sanitized = ReceiptImportSanitizer.runFourStageCascade(context, products)
                    val unconfirmedItems = sanitized.map { prod ->
                        UnconfirmedReceiptItem(
                            id = prod.mailImportHash ?: java.util.UUID.randomUUID().toString(),
                            rawText = prod.rawText?.ifBlank { prod.name } ?: prod.name,
                            suggestedName = prod.name,
                            price = prod.price,
                            quantity = prod.quantity,
                            category = prod.category,
                            unit = prod.unit,
                            sourceFile = prod.supermarket ?: "E-Mail-Bon",
                            purchaseDate = prod.purchaseDate ?: System.currentTimeMillis(),
                            supermarket = prod.supermarket
                        )
                    }
                    UnconfirmedReceiptsRepository.addItems(unconfirmedItems)
                    withContext(Dispatchers.Main) {
                        dismissEmailSelectionDialog()
                        android.widget.Toast.makeText(context, "${sanitized.size} Artikel erfolgreich importiert", android.widget.Toast.LENGTH_SHORT).show()
                        onComplete?.invoke(sanitized.size)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        dismissEmailSelectionDialog()
                        android.widget.Toast.makeText(context, "Keine Artikel in den ausgewählten Bons gefunden", android.widget.Toast.LENGTH_SHORT).show()
                        onComplete?.invoke(0)
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.message ?: "Fehler beim Importieren der ausgewählten Bons."
                AppLogger.log("ReceiptScannerViewModel Import-Fehler: $errorMsg")
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isImportingSelectedEmails.value = false
                }
            }
        }
    }

    fun importAllEmailReceiptItems(
        context: Context,
        receipts: List<EmailReceiptInfo>,
        fridgeViewModel: FridgeViewModel? = null,
        onComplete: ((Int) -> Unit)? = null
    ) {
        if (receipts.isEmpty()) {
            dismissEmailSelectionDialog()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            isImportingSelectedEmails.value = true
            try {
                AppLogger.log("ReceiptScannerViewModel: Direkt-Import von ${receipts.size} E-Mail-Bons...")
                val products = EmailFetchWorker.fetchAndProcessSelectedReceipts(context, receipts, enqueueForReview = false)
                if (products.isNotEmpty()) {
                    val sanitized = ReceiptImportSanitizer.runFourStageCascade(context, products)
                    val dao = AppDatabase.getDatabase(context).fridgeItemDao()
                    sanitized.forEach { p ->
                        val purchaseDateMillis = p.purchaseDate ?: System.currentTimeMillis()
                        val item = FridgeItem(
                            importHash = p.mailImportHash, name = p.name,
                            price = p.price,
                            quantity = p.quantity.toDouble(),
                            barcode = p.barcode,
                            imageUrl = p.imageUrl,
                            allergens = p.allergens,
                            kcal = p.kcal,
                            purchaseDate = purchaseDateMillis,
                            storageLocation = "Kühlschrank",
                            supermarket = p.supermarket,
                            expiryDate = purchaseDateMillis + (7L * 24 * 60 * 60 * 1000L)
                        )
                        dao.insertItem(item)
                    }
                    withContext(Dispatchers.Main) {
                        dismissEmailSelectionDialog()
                        android.widget.Toast.makeText(
                            context,
                            "${sanitized.size} Artikel aus E-Mail-Bon komplett in den Vorrat übernommen!",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        onComplete?.invoke(sanitized.size)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        dismissEmailSelectionDialog()
                        android.widget.Toast.makeText(context, "Keine Artikel in den ausgewählten Bons gefunden", android.widget.Toast.LENGTH_SHORT).show()
                        onComplete?.invoke(0)
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.message ?: "Fehler beim Direkt-Import der E-Mail-Bons."
                AppLogger.log("ReceiptScannerViewModel Direkt-Import Fehler: $errorMsg")
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isImportingSelectedEmails.value = false
                }
            }
        }
    }

    fun dismissEmailSelectionDialog() {
        showEmailReceiptSelectionDialog.value = false
        foundEmailReceipts.value = emptyList()
    }
}
