// FIX: Semantische Artikel-Validierung, dauerhaftes Lern-Gedächtnis, Supermarkt-Gang-Sortierung und echter Kaufland-Bon-Test via ADB umgesetzt.
// FIX: Smart Sanitization, asynchroner OFF-Bilddownload und manueller Refresh-Button implementiert.
// FIX: CameraX Pipeline optimiert und speicherschonend an On-Device KI (Gemini Nano) angebunden.
// FIX: E-Mail-Postfach-Verknüpfung (IMAP/App-Passwort) in Einstellungen und Worker integriert.
// FIX: 4-Stufen-Artikelerkennung mit OFF-Treffer-Validierung sowie zweistufiger Bild-Downloader mit 3D-/fotorealistischen Produkt-Fallbacks integriert.
// FIX: 8-Stufen-Artikelerkennung mit Pre-OCR, Kaufhistorien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver integriert.
// FIX: Vertikalen Umbruch bei Preis-Warnungen behoben, Artikel-Erkennung geschärft und falsche Bild-Zuordnungen (Zitronensaft/Stapelchips) durch exakten Hauptwort-Check und 3D-Grafiken ersetzt.
// FIX: 20-Punkte-Artikelerkennung mit Pre-OCR, Rechencheck, Marken-Isolierung, Historien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver umgesetzt.
// FIX: Seiten-Navigation für Bonfotos und Summenabgleich vor Vorratsimport ergänzt.
// FIX: Auto-Zoom und Zeilen-Highlight im Bonfoto-Viewer beim Antippen oder Bearbeiten eines Vorschlagsartikels eingebaut.
// FIX: Unqualifizierte lowercase()/uppercase()-Aufrufe auf Locale.ROOT umgestellt und Non-Null-Assertion (p.defaultStorage!!) entfernt.
// FIX: Multi-Page Überlappungs-Deduplizierung (deduplicateOverlappingPages), Kaufdatum-Status (dateDetected) und manuelle Datums-/MHD-Aktualisierung ergänzt.
// FIX: Multi-Page Stitch-First Pipeline (stitchOcrPages -> 1x parseReceiptDetailed), stitchedReceiptText und 1-Klick KI-Neuauswertung (reanalyzeWithGemini) ergänzt.
package com.example.myapplication

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MarketProductDatabase
import com.example.myapplication.data.MarketProductEntry
import com.example.myapplication.data.OpenFoodFactsRepository
import com.example.myapplication.data.Product
import com.example.myapplication.data.ReceiptTextReanalysisPolicy
import com.example.myapplication.data.SyncManager
import com.example.myapplication.data.UserLearnedCorrection
import com.example.myapplication.data.ProductLearningHelper
import com.example.myapplication.data.PackSizeParser
import com.google.android.gms.tasks.Tasks
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.isActive
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ProductSuggestion(
    val cleanName: String,
    val category: String = "SONSTIGES",
    val unit: String = "Stk.",
    val defaultStorage: String = "Kühlschrank",
    val source: String = "market_products.db"
)

typealias ReceiptViewModel = ReceiptScanViewModel

data class AiReanalysisSnapshotProducts(
    val products: List<Product>,
    val purchaseDate: Long,
    val dateDetected: Boolean,
    val receiptTotal: Double,
    val depositSum: Double,
    val discountSum: Double,
    val analysisMode: com.example.myapplication.data.ReceiptAnalysisMode,
    // FIX: Einheitliche Standard-Herkunft aus ReceiptAnalysisMode.label
    val reanalysisSource: String = com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER.label
)

// FIX: Voice-to-Fridge, OFF-Auto-Kategorisierung und Kamera-MHD-Scan integriert.
// FIX: Automatisierter E-Mail-Abruf und PDF-Extraktion für digitale Kassenbons implementiert.
// FIX: Erweiterte Einstellungen für KI-Zwang, Auto-Clean, Budget-Limits und Löschen des Lern-Caches integriert.
class ReceiptScanViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.getDatabase(application).fridgeItemDao()
    private val offRepository = OpenFoodFactsRepository()
    private val productRepository by lazy {
        val marketDb = com.example.myapplication.data.MarketProductDatabase.getInstance(application)
        com.example.myapplication.data.ProductRepository(
            dao = dao,
            marketProductDao = marketDb.marketProductDao(),
            productDao = marketDb.productDao(),
            openFoodFactsRepository = offRepository
        )
    }

    private val _scannedProducts = MutableStateFlow<List<Product>>(emptyList())
    val scannedProducts: StateFlow<List<Product>> = _scannedProducts

    private val _correctedProductIndices = MutableStateFlow<Set<Int>>(emptySet())
    val correctedProductIndices: StateFlow<Set<Int>> = _correctedProductIndices.asStateFlow()

    val receiptPageBitmaps = MutableStateFlow<List<Bitmap>>(emptyList())
    val detectedReceiptTotal = MutableStateFlow(0.0)
    val detectedDepositSum = MutableStateFlow(0.0)
    val detectedDiscountSum = MutableStateFlow(0.0)
    val detectedPurchaseDate = MutableStateFlow(System.currentTimeMillis())
    val isPurchaseDateDetected = MutableStateFlow(false)
    val removedOverlapCount = MutableStateFlow(0)
    val stitchedReceiptText = MutableStateFlow("")
    val uncertainPageTransitions = MutableStateFlow<List<KassenzettelParser.UncertainPageTransition>>(emptyList())
    val isRetakingPage = MutableStateFlow(false)
    val isAiReanalyzing = MutableStateFlow(false)
    val aiReanalysisNotice = MutableStateFlow<String?>(null)
    val receiptAnalysisMode = MutableStateFlow<com.example.myapplication.data.ReceiptAnalysisMode>(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER)
    // FIX: reanalysisSource konsistent mit receiptAnalysisMode.label synchronisiert
    val reanalysisSource = MutableStateFlow(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER.label)
    val canUndoAiReanalysis = MutableStateFlow(false)
    val canUndoReanalysis: MutableStateFlow<Boolean> get() = canUndoAiReanalysis
    // FIX: Lokales Vorher-/Nachher-Änderungsprotokoll der letzten Bon-Neuauswertung
    val reanalysisChanges = MutableStateFlow<List<com.example.myapplication.data.ReceiptReanalysisChange>>(emptyList())
    private val _aiReanalysisSnapshot = MutableStateFlow<AiReanalysisSnapshotProducts?>(null)
    // FIX: Generations-Token und Job-Referenz verhindern Überschreiben neuer Bons durch alte Hintergrundtasks
    private var reanalysisJob: kotlinx.coroutines.Job? = null
    private var receiptSessionGeneration: Long = 0L

    private val cachedPageOcrLines = mutableListOf<List<String>>()
    private val cachedPageLinePositions = mutableListOf<List<KassenzettelParser.OcrLinePosition>>()
    private var lastConfirmedOverlaps: List<KassenzettelParser.PageOverlap> = emptyList()

    // FIX: Einheitlicher Setter hält receiptAnalysisMode und reanalysisSource stets synchron
    private fun setAnalysisMode(mode: com.example.myapplication.data.ReceiptAnalysisMode) {
        receiptAnalysisMode.value = mode
        reanalysisSource.value = mode.label
    }

    // FIX: Verwirft Undo-Snapshot und bricht laufende KI-Neuauswertungen bei neuem Bon sauber ab
    private fun invalidateReanalysisSession() {
        receiptSessionGeneration++
        reanalysisJob?.cancel()
        reanalysisJob = null
        isAiReanalyzing.value = false
        _aiReanalysisSnapshot.value = null
        canUndoAiReanalysis.value = false
        reanalysisChanges.value = emptyList()
        setAnalysisMode(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER)
    }

    fun undoLastAiReanalysis() {
        if (isAiReanalyzing.value) return
        val snapshot = _aiReanalysisSnapshot.value ?: return
        _scannedProducts.value = snapshot.products.map { it.copy() }
        detectedPurchaseDate.value = snapshot.purchaseDate
        isPurchaseDateDetected.value = snapshot.dateDetected
        detectedReceiptTotal.value = snapshot.receiptTotal
        detectedDepositSum.value = snapshot.depositSum
        detectedDiscountSum.value = snapshot.discountSum
        // FIX: Auswertungs-Herkunft konsistent aus dem Undo-Snapshot wiederherstellen
        receiptAnalysisMode.value = snapshot.analysisMode
        reanalysisSource.value = snapshot.reanalysisSource
        _aiReanalysisSnapshot.value = null
        canUndoAiReanalysis.value = false
        reanalysisChanges.value = emptyList()
        aiReanalysisNotice.value = "KI-Korrektur rückgängig gemacht."
    }

    fun undoLastReanalysis() {
        undoLastAiReanalysis()
    }

    fun dismissAiReanalysisNotice() {
        aiReanalysisNotice.value = null
    }

    // FIX: Alle Scan-Zwischenstände zu Beginn jedes neuen Scans sauber zurücksetzen (kein Übertrag alter Zähler/Summen/Hinweise).
    fun clearPreview() {
        // FIX: Laufende Neuauswertung abbrechen und Undo-Zustand für neuen Bon verwerfen
        invalidateReanalysisSession()
        _scannedProducts.value = emptyList()
        _correctedProductIndices.value = emptySet()
        receiptPageBitmaps.value = emptyList()
        detectedReceiptTotal.value = 0.0
        detectedDepositSum.value = 0.0
        detectedDiscountSum.value = 0.0
        detectedPurchaseDate.value = System.currentTimeMillis()
        isPurchaseDateDetected.value = false
        removedOverlapCount.value = 0
        stitchedReceiptText.value = ""
        uncertainPageTransitions.value = emptyList()
        isRetakingPage.value = false
        cachedPageOcrLines.clear()
        cachedPageLinePositions.clear()
        lastConfirmedOverlaps = emptyList()
        aiReanalysisNotice.value = null
        duplicateReceiptWarning.value = null
    }

    fun setReceiptPagesAndTotals(
        pages: List<Bitmap>,
        detectedTotal: Double = 0.0,
        depositSum: Double = 0.0,
        discountSum: Double = 0.0,
        purchaseDate: Long? = null,
        dateDetected: Boolean = false,
        overlapRemovedCount: Int = 0,
        uncertainTransitions: List<KassenzettelParser.UncertainPageTransition> = emptyList()
    ) {
        // FIX: Neuer Bon verwirft alte KI-Rücknahme und verhindert Überschreiben durch laufende Hintergrundtask
        invalidateReanalysisSession()
        receiptPageBitmaps.value = pages
        detectedReceiptTotal.value = detectedTotal
        detectedDepositSum.value = depositSum
        detectedDiscountSum.value = discountSum
        if (purchaseDate != null) {
            detectedPurchaseDate.value = purchaseDate
        }
        isPurchaseDateDetected.value = dateDetected
        removedOverlapCount.value = overlapRemovedCount
        uncertainPageTransitions.value = uncertainTransitions
    }

    fun updateReceiptPurchaseDate(newPurchaseDateMillis: Long) {
        detectedPurchaseDate.value = newPurchaseDateMillis
        isPurchaseDateDetected.value = true
        _scannedProducts.update { list ->
            list.map { prod ->
                val expiryDays = prod.expiryDays ?: KassenzettelParser.estimateSmartExpiryDays(prod.name)
                prod.copy(
                    purchaseDate = newPurchaseDateMillis,
                    expiryDays = expiryDays
                )
            }
        }
    }

    val isProcessing = MutableStateFlow(false)
    val processingStatus = MutableStateFlow("Kassenbon wird eingelesen & mit Datenbank abgeglichen...")
    val processingProgress = MutableStateFlow<Float?>(null)
    val importProgress = MutableStateFlow(0f)
    val importStatusText = MutableStateFlow("")

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanStatusText = MutableStateFlow("Bereit")
    val scanStatusText: StateFlow<String> = _scanStatusText.asStateFlow()

    fun setProcessingState(running: Boolean, status: String = "Kassenbon wird eingelesen & mit Datenbank abgeglichen...", progress: Float? = null) {
        isProcessing.value = running
        processingStatus.value = status
        processingProgress.value = progress
        if (running) {
            com.example.myapplication.data.BackgroundTaskMonitor.updateTask(status, "", progress)
        }
    }

    fun finishProcessingState(successMessage: String = "Import abgeschlossen") {
        isProcessing.value = false
        processingProgress.value = 1.0f
        com.example.myapplication.data.BackgroundTaskMonitor.finishTask(successMessage)
    }

    val duplicateReceiptWarning = MutableStateFlow<com.example.myapplication.data.ImportedReceiptEntity?>(null)

    fun checkForDuplicateReceipt(products: List<Product>) {
        if (products.isEmpty()) {
            duplicateReceiptWarning.value = null
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val supermarket = products.firstOrNull()?.supermarket ?: "Kassenbon"
                val purchaseDate = products.firstOrNull()?.purchaseDate ?: System.currentTimeMillis()
                val totalAmount = products.sumOf { it.price }
                val itemCount = products.size
                val fingerprint = com.example.myapplication.data.buildReceiptFingerprint(supermarket, purchaseDate, totalAmount, itemCount)

                val existing = if (products.any { it.mailImportHash != null }) null
                    else dao.findImportedReceiptByFingerprint(fingerprint)

                duplicateReceiptWarning.value = existing
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun saveImportedReceiptFingerprint(products: List<Product>, sourceType: String = "MANUAL") {
        if (products.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val supermarket = products.firstOrNull()?.supermarket ?: "Kassenbon"
                val purchaseDate = products.firstOrNull()?.purchaseDate ?: System.currentTimeMillis()
                val totalAmount = products.sumOf { it.price }
                val itemCount = products.size
                val fingerprint = com.example.myapplication.data.buildReceiptFingerprint(supermarket, purchaseDate, totalAmount, itemCount)

                val receipt = com.example.myapplication.data.ImportedReceiptEntity(
                    fingerprint = fingerprint,
                    supermarket = supermarket,
                    purchaseDate = purchaseDate,
                    totalAmount = totalAmount,
                    itemCount = itemCount,
                    sourceType = sourceType
                )
                dao.insertImportedReceipt(receipt)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private val _loadingImageProductNames = MutableStateFlow<Set<String>>(emptySet())
    val loadingImageProductNames: StateFlow<Set<String>> = _loadingImageProductNames.asStateFlow()

    val forceOfflineAi: StateFlow<Boolean> = SettingsViewModel.getForceOfflineAiFlow(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsViewModel.isForceOfflineAi(application))

    val autoCategorization: StateFlow<Boolean> = SettingsViewModel.getAutoCategorizationFlow(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsViewModel.isAutoCategorization(application))

    // FIX: Lokale On-Device KI (Gemini Nano via ML Kit GenAI) für kostenlose Kassenbon-Korrektur integriert.
    val isAiScanning = MutableStateFlow(false)
    val isFetchingEmails = MutableStateFlow(false)
    val emailFetchError = MutableStateFlow<String?>(null)
    val foundEmailReceipts = MutableStateFlow<List<EmailReceiptInfo>>(emptyList())
    val showEmailReceiptSelectionDialog = MutableStateFlow(false)
    val isImportingSelectedEmails = MutableStateFlow(false)

    fun searchEmailReceipts(context: Context, onError: ((String) -> Unit)? = null, onFound: ((List<EmailReceiptInfo>) -> Unit)? = null) {
        setProcessingState(true, "Suche E-Mail-Kassenbons...", 0.2f)
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isFetchingEmails.value = true
                emailFetchError.value = null
            }
            try {
                AppLogger.log("ReceiptScanViewModel: Suche E-Mail-Kassenbons...")
                val receipts = EmailFetchWorker.discoverEmailReceipts(context)
                withContext(Dispatchers.Main) {
                    foundEmailReceipts.value = receipts
                    if (receipts.isNotEmpty()) {
                        showEmailReceiptSelectionDialog.value = true
                        onFound?.invoke(receipts)
                    } else {
                        android.widget.Toast.makeText(context, "Keine neuen E-Mail-Kassenbons von REWE oder Netto gefunden", android.widget.Toast.LENGTH_SHORT).show()
                        onFound?.invoke(emptyList())
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.message ?: "E-Mail-Login fehlgeschlagen. Bitte Zugangsdaten prüfen."
                AppLogger.log("ReceiptScanViewModel Fehler: $errorMsg")
                withContext(Dispatchers.Main) {
                    emailFetchError.value = errorMsg
                    onError?.invoke(errorMsg)
                    android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isFetchingEmails.value = false
                    finishProcessingState("E-Mail-Suche beendet")
                }
            }
        }
    }

    fun importSelectedReceipts(context: Context, selectedReceipts: List<EmailReceiptInfo>, onComplete: ((Int) -> Unit)? = null) {
        if (selectedReceipts.isEmpty()) {
            dismissEmailSelectionDialog()
            return
        }
        setProcessingState(true, "Importiere ${selectedReceipts.size} ausgewählte Bons...", 0.5f)
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isImportingSelectedEmails.value = true
            }
            try {
                AppLogger.log("ReceiptScanViewModel: Importiere ${selectedReceipts.size} ausgewählte Bons...")
                val products = EmailFetchWorker.fetchAndProcessSelectedReceipts(context, selectedReceipts, enqueueForReview = false)
                if (products.isNotEmpty()) {
                    val sanitized = ReceiptImportSanitizer.runFourStageCascade(context, products)
                    withContext(Dispatchers.Main) {
                        _scannedProducts.value = _scannedProducts.value + sanitized
                        checkForDuplicateReceipt(_scannedProducts.value)
                        dismissEmailSelectionDialog()
                        android.widget.Toast.makeText(context, "${sanitized.size} Artikel erfolgreich importiert", android.widget.Toast.LENGTH_SHORT).show()
                        onComplete?.invoke(sanitized.size)
                    }
                    fetchOffImagesAsync(sanitized)
                } else {
                    withContext(Dispatchers.Main) {
                        dismissEmailSelectionDialog()
                        android.widget.Toast.makeText(context, "Keine Artikel in den ausgewählten Bons gefunden", android.widget.Toast.LENGTH_SHORT).show()
                        onComplete?.invoke(0)
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.message ?: "Fehler beim Importieren der ausgewählten Bons."
                AppLogger.log("ReceiptScanViewModel Import-Fehler: $errorMsg")
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isImportingSelectedEmails.value = false
                    finishProcessingState("${selectedReceipts.size} Bons importiert")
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
        setProcessingState(true, "Übernehme Artikel aus ${receipts.size} E-Mail-Bons komplett in den Vorrat...", 0.4f)
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isImportingSelectedEmails.value = true
            }
            try {
                AppLogger.log("ReceiptScanViewModel: Direkt-Import von ${receipts.size} E-Mail-Bons...")
                val products = EmailFetchWorker.fetchAndProcessSelectedReceipts(context, receipts, enqueueForReview = false)
                if (products.isNotEmpty()) {
                    val sanitized = ReceiptImportSanitizer.runFourStageCascade(context, products)
                    saveImportedReceiptFingerprint(sanitized, sourceType = "EMAIL_DIRECT")

                    if (fridgeViewModel != null) {
                        fridgeViewModel.handleScannedProducts(sanitized, "EMAIL_DIRECT_" + System.currentTimeMillis())
                    } else {
                        val corrections = try { dao.getAllLearningDataSync().associate { it.rawName to it.correctedName } } catch (_: Exception) { emptyMap() }
                        sanitized.forEach { p ->
                            val purchaseDateMillis = p.purchaseDate ?: System.currentTimeMillis()
                            val dateFormatted = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date(purchaseDateMillis))
                            val marketTag = if (p.supermarket != null) " @${p.supermarket}" else ""
                            val dateTag = " #$dateFormatted"
                            val itemNotes = (p.rawText?.let { "RAW:$it" } ?: "") + marketTag + dateTag

                            val storage = p.defaultStorage
                            val defaultStorageLoc = when {
                                ReceiptImportSanitizer.isNonFood(p.name) || ReceiptImportSanitizer.isPetFood(p.name) -> "Vorratskammer"
                                !storage.isNullOrBlank() -> storage
                                else -> "Kühlschrank"
                            }

                            val item = FridgeItem(
                            importHash = p.mailImportHash, name = p.name, price = p.price, quantity = p.quantity.toDouble(), barcode = p.barcode,
                                imageUrl = p.imageUrl, allergens = p.allergens, kcal = p.kcal,
                                notes = itemNotes, purchaseDate = purchaseDateMillis,
                                storageLocation = defaultStorageLoc,
                                expiryDate = p.expiryDays?.let { purchaseDateMillis + it * 24L * 60L * 60L * 1000L }
                            )
                            dao.insertItem(item)
                        }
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
                AppLogger.log("ReceiptScanViewModel Direkt-Import Fehler: $errorMsg")
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isImportingSelectedEmails.value = false
                    finishProcessingState("E-Mail-Bons komplett in den Vorrat übernommen")
                }
            }
        }
    }

    fun dismissEmailSelectionDialog() {
        showEmailReceiptSelectionDialog.value = false
        foundEmailReceipts.value = emptyList()
    }

    fun fetchEmailReceipts(context: Context, onError: ((String) -> Unit)? = null, onComplete: ((Int) -> Unit)? = null) {
        searchEmailReceipts(context, onError = onError) { receipts ->
            onComplete?.invoke(receipts.size)
        }
    }

    /**
     * Voice-to-Fridge: Trennt per Regex Menge, Einheit und Name und legt den Artikel an.
     */
    fun processVoiceInput(text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val normalized = text.lowercase(Locale.ROOT).replace(" und ", " , ")
            val parts = normalized.split(",")
            val newProducts = mutableListOf<Product>()
            for (part in parts) {
                val cleanPart = part.trim()
                if (cleanPart.isBlank()) continue

                val quantityMatch = Regex("(\\d+|ein|eine|zwei|drei|vier|fünf|sechs)").find(cleanPart)
                val quantityStr = quantityMatch?.value ?: "1"
                val quantity = when (quantityStr) {
                    "ein", "eine" -> 1
                    "zwei" -> 2
                    "drei" -> 3
                    "vier" -> 4
                    "fünf" -> 5
                    "sechs" -> 6
                    else -> quantityStr.toIntOrNull() ?: 1
                }

                var unit = "Stk."
                if (cleanPart.contains("packung") || cleanPart.contains("packungen")) unit = "Pkg."
                else if (cleanPart.contains("glas") || cleanPart.contains("gläser")) unit = "Glas"
                else if (cleanPart.contains("flasche") || cleanPart.contains("flaschen")) unit = "Fl."
                else if (cleanPart.contains("liter")) unit = "l"
                else if (cleanPart.contains("gramm")) unit = "g"
                else if (cleanPart.contains("kilo")) unit = "kg"

                var name = cleanPart
                    .replace(Regex("(\\d+|ein|eine|zwei|drei|vier|fünf|sechs)"), "")
                    .replace("packungen", "").replace("packung", "")
                    .replace("gläser", "").replace("glas", "")
                    .replace("flaschen", "").replace("flasche", "")
                    .replace("liter", "").replace("gramm", "").replace("kilo", "")
                    .replace("füge", "").replace("hinzu", "")
                    .trim()

                if (name.isBlank()) name = "Unbekannt"
                val detectedCat = CategoryDetector.detectCategory(name).displayName
                val capitalized = name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }

                newProducts.add(
                    Product(
                        name = capitalized,
                        quantity = quantity,
                        unit = unit,
                        category = detectedCat,
                        purchaseDate = System.currentTimeMillis()
                    )
                )
            }
            if (newProducts.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    _scannedProducts.value = _scannedProducts.value + newProducts
                }
            }
        }
    }

    fun repairReceiptWithAi(rawOcrText: String, apiKey: String? = null) {
        if (rawOcrText.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isAiScanning.value = true }
            try {
                val corrections = try {
                    dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                } catch (_: Exception) {
                    emptyMap()
                }
                var resolvedProducts = KassenzettelParser.parseReceiptText(rawOcrText, corrections)
                if (resolvedProducts.isEmpty()) {
                    if (rawOcrText.isBlank()) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(getApplication(), "Kein Text auf dem Foto lesbar – bitte näher und heller fotografieren", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        resolvedProducts = extractFallbackProducts(rawOcrText)
                    }
                }

                if (resolvedProducts.isNotEmpty()) {
                    val sanitized = ReceiptImportSanitizer.runFourStageCascade(getApplication(), resolvedProducts)
                    withContext(Dispatchers.Main) {
                        _scannedProducts.value = sanitized
                    }
                    fetchOffImagesAsync(sanitized)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                withContext(Dispatchers.Main) { isAiScanning.value = false }
            }
        }
    }

    // FIX: Lokale 2-Stufen-Auswertung ohne API-Key: (1) Gemini Nano via ML Kit Prompt API, (2) vollwertiger Offline-Fallback über lokale Assets/DBs & Parser.
    fun reanalyzeWithGemini(apiKey: String? = null) {
        if (isAiReanalyzing.value) return
        val currentProducts = _scannedProducts.value
        val textToAnalyze = stitchedReceiptText.value.ifBlank {
            currentProducts.joinToString("\n") { p ->
                p.rawText?.takeIf { it.isNotBlank() } ?: "${p.name} ${String.format(Locale.GERMANY, "%.2f", p.price)}"
            }
        }
        if (textToAnalyze.isBlank() && currentProducts.isEmpty()) {
            aiReanalysisNotice.value = "Kein Bon-Text für lokale Neuauswertung vorhanden."
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Lokale Neuauswertung abgebrochen: leerer Bon-Text")
            return
        }

        val beforeText = stitchedReceiptText.value
        val beforeDate = detectedPurchaseDate.value
        val beforeDateFound = isPurchaseDateDetected.value
        val beforeTotal = detectedReceiptTotal.value
        val beforeDeposit = detectedDepositSum.value
        val beforeDiscount = detectedDiscountSum.value
        val beforeMode = receiptAnalysisMode.value
        val beforeSource = reanalysisSource.value
        val beforeItems = _scannedProducts.value.map { it.copy() }
        // FIX: Generations-Token sichert ab, dass eine alte Hintergrundtask keinen neuen Bon überschreibt
        val sessionGen = receiptSessionGeneration

        // FIX: Einmaliger Pre-Reanalysis-Snapshot inkl. Herkunft (wird während der Anwendung nicht überschrieben)
        _aiReanalysisSnapshot.value = AiReanalysisSnapshotProducts(
            products = beforeItems,
            purchaseDate = beforeDate,
            dateDetected = beforeDateFound,
            receiptTotal = beforeTotal,
            depositSum = beforeDeposit,
            discountSum = beforeDiscount,
            analysisMode = beforeMode,
            reanalysisSource = beforeSource
        )
        canUndoAiReanalysis.value = true
        isAiReanalyzing.value = true
        reanalysisJob?.cancel()
        reanalysisJob = viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                if (receiptSessionGeneration != sessionGen) throw kotlinx.coroutines.CancellationException()
                isAiReanalyzing.value = true
                aiReanalysisNotice.value = null
            }
            try {
                val appContext = getApplication<Application>()
                // FIX: Lokale Neuauswertung übernimmt keinen gespeicherten Cloud-Schlüssel.
                val effectiveApiKey = ReceiptTextReanalysisPolicy.explicitCloudKey(apiKey)
                val repo = com.example.myapplication.data.GeminiRepository(appContext, effectiveApiKey)

                val aiProducts = try {
                    repo.analyzeReceiptText(
                        rawOcrText = textToAnalyze,
                        allowCloudFallback = effectiveApiKey != null,
                        // FIX: Original-Referenzen (ID, rawText, EAN) an KI-Analyse übergeben
                        existingProducts = currentProducts
                    )
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (e: Exception) {
                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Gemini-Aufruf fehlgeschlagen (${e.javaClass.simpleName}) – Offline-Fallback aktiv")
                    emptyList()
                }
                val filteredAi = aiProducts.filter { p ->
                    val u = p.name.uppercase(Locale.ROOT)
                    p.name.isNotBlank() && !KassenzettelParser.isNonFoodOrGarbage(u) && p.price in 0.05..100.0
                }

                if (filteredAi.isNotEmpty()) {
                    val (extractedDate, dateFound) = KassenzettelParser.extractDateWithFlag(textToAnalyze)
                    val targetDate = if (dateFound) extractedDate else detectedPurchaseDate.value
                    val enriched = KassenzettelParser.deduplicateCrossPageProducts(
                        filteredAi.map { p ->
                            p.copy(
                                purchaseDate = targetDate,
                                expiryDays = p.expiryDays ?: KassenzettelParser.estimateSmartExpiryDays(p.name)
                            )
                        },
                        confirmedOverlaps = lastConfirmedOverlaps
                    )
                    // FIX: KI-Ergebnis vor Anzeige zwingend gegen manuelle Benutzerkorrekturen (EAN vor Rohname, MANUAL > AI) abgleichen
                    val resolvedEnriched = ProductLearningHelper.applyManualCorrectionsToProducts(dao, enriched)
                    val changedCount = countProductImprovements(currentProducts, resolvedEnriched)
                    val bannerText = when {
                        changedCount == 0 -> NO_LOCAL_IMPROVEMENTS_MESSAGE
                        repo.lastUsedLocalGeminiNano -> "Lokal mit Gemini Nano optimiert ($changedCount Änderungen)."
                        else -> "KI-Auswertung abgeschlossen ($changedCount Änderungen)."
                    }
                    withContext(Dispatchers.Main) {
                        // FIX: Abbruch bei zwischenzeitlich neu geladenem Bon
                        if (receiptSessionGeneration != sessionGen || stitchedReceiptText.value != beforeText) {
                            throw kotlinx.coroutines.CancellationException()
                        }
                        // FIX: Auswertungs-Herkunft (receiptAnalysisMode & reanalysisSource) einheitlich synchronisieren
                        val resolvedMode = when {
                            repo.lastUsedLocalGeminiNano -> com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_NANO
                            effectiveApiKey != null -> com.example.myapplication.data.ReceiptAnalysisMode.CLOUD_EXPLICIT
                            else -> com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER
                        }
                        setAnalysisMode(resolvedMode)
                        if (dateFound) {
                            detectedPurchaseDate.value = targetDate
                            isPurchaseDateDetected.value = true
                        }
                        // FIX: Ersten Undo-Snapshot vor der KI-Korrektur nicht mehr überschreiben
                        if (changedCount > 0) {
                            reanalysisChanges.value = com.example.myapplication.data.ReceiptReanalysisDiffHelper
                                .computeProductChanges(currentProducts, resolvedEnriched)
                            _scannedProducts.value = resolvedEnriched

                            for (p in resolvedEnriched) {
                                val raw = p.rawText ?: p.name
                                if (raw.isNotBlank() && p.name.isNotBlank() && !raw.equals(p.name, ignoreCase = true)) {
                                    ProductLearningHelper.learnProductCorrection(
                                        dao = dao,
                                        rawName = raw,
                                        correctedName = p.name,
                                        category = p.category,
                                        storageLocation = p.defaultStorage,
                                        unit = p.unit,
                                        barcode = p.barcode,
                                        imageUrl = p.imageUrl,
                                        // FIX: KI-Neuauswertung als Quelle AI kennzeichnen, damit manuelle Korrekturen Vorrang behalten
                                        source = ProductLearningHelper.CorrectionSource.AI
                                    )
                                }
                            }
                        }
                        aiReanalysisNotice.value = bannerText
                    }
                    if (changedCount > 0) {
                        fetchOffImagesAsync(resolvedEnriched)
                    }
                } else {
                    val learnedCorrections = try {
                        dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    val offlineResult = runLocalOfflineReanalysisWithContext(
                        context = appContext,
                        rawText = textToAnalyze,
                        existingProducts = currentProducts,
                        pageLines = cachedPageOcrLines.toList(),
                        learnedCorrections = learnedCorrections,
                        existingReceiptTotal = detectedReceiptTotal.value,
                        existingDepositSum = detectedDepositSum.value,
                        existingDiscountSum = detectedDiscountSum.value
                    )
                    // FIX: Auch beim lokalen Offline-Fallback manuelle Korrekturen (MANUAL > DB/Parser) vor Anzeige anwenden
                    val resolvedOfflineProducts = if (offlineResult.improvedCount > 0 && offlineResult.products.isNotEmpty()) {
                        ProductLearningHelper.applyManualCorrectionsToProducts(dao, offlineResult.products)
                    } else {
                        offlineResult.products
                    }
                    withContext(Dispatchers.Main) {
                        // FIX: Abbruch bei zwischenzeitlich neu geladenem Bon
                        if (receiptSessionGeneration != sessionGen || stitchedReceiptText.value != beforeText) {
                            throw kotlinx.coroutines.CancellationException()
                        }
                        // FIX: Auswertungs-Herkunft (receiptAnalysisMode & reanalysisSource) einheitlich synchronisieren
                        setAnalysisMode(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER)
                        if (offlineResult.dateDetected) {
                            detectedPurchaseDate.value = offlineResult.purchaseDate
                            isPurchaseDateDetected.value = true
                        }
                        if (detectedReceiptTotal.value <= 0.0 && offlineResult.detectedTotal > 0.0) {
                            detectedReceiptTotal.value = offlineResult.detectedTotal
                        }
                        if (offlineResult.depositSum != 0.0) {
                            detectedDepositSum.value = offlineResult.depositSum
                        }
                        if (offlineResult.discountSum > 0.0) {
                            detectedDiscountSum.value = offlineResult.discountSum
                        }
                        // FIX: Ersten Undo-Snapshot vor der KI-Korrektur nicht mehr überschreiben
                        if (offlineResult.improvedCount > 0 && resolvedOfflineProducts.isNotEmpty()) {
                            reanalysisChanges.value = com.example.myapplication.data.ReceiptReanalysisDiffHelper
                                .computeProductChanges(currentProducts, resolvedOfflineProducts)
                            _scannedProducts.value = resolvedOfflineProducts
                            aiReanalysisNotice.value = "Lokal ohne API optimiert (${offlineResult.improvedCount} Artikel/Namen verbessert)."
                        } else {
                            reanalysisChanges.value = emptyList()
                            aiReanalysisNotice.value = NO_LOCAL_IMPROVEMENTS_MESSAGE
                        }
                    }
                    if (offlineResult.improvedCount > 0 && offlineResult.products.isNotEmpty()) {
                        fetchOffImagesAsync(offlineResult.products)
                    }
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                AppLogger.log(
                    AppLogger.Level.WARN,
                    AppLogger.Category.PARSER,
                    "Lokale Neuauswertung Fehler (${e.javaClass.simpleName}: ${e.message ?: "unbekannt"})"
                )
                // FIX: Im Exception-Fallback Lernliste laden, Metadaten behalten und manuelle Korrekturen (MANUAL > AI) anwenden
                val learnedCorrections = try {
                    dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                } catch (_: Exception) {
                    emptyMap()
                }
                val fallback = runLocalOfflineReanalysis(
                    rawText = textToAnalyze,
                    existingProducts = currentProducts,
                    pageLines = cachedPageOcrLines.toList(),
                    learnedCorrections = learnedCorrections,
                    existingReceiptTotal = detectedReceiptTotal.value,
                    existingDepositSum = detectedDepositSum.value,
                    existingDiscountSum = detectedDiscountSum.value
                )
                val resolvedFallbackProducts = if (fallback.improvedCount > 0 && fallback.products.isNotEmpty()) {
                    ProductLearningHelper.applyManualCorrectionsToProducts(dao, fallback.products)
                } else {
                    fallback.products
                }
                withContext(Dispatchers.Main) {
                    if (receiptSessionGeneration != sessionGen || stitchedReceiptText.value != beforeText) {
                        throw kotlinx.coroutines.CancellationException()
                    }
                    setAnalysisMode(com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER)
                    if (fallback.improvedCount > 0 && resolvedFallbackProducts.isNotEmpty()) {
                        reanalysisChanges.value = com.example.myapplication.data.ReceiptReanalysisDiffHelper
                            .computeProductChanges(currentProducts, resolvedFallbackProducts)
                        _scannedProducts.value = resolvedFallbackProducts
                        aiReanalysisNotice.value = "Lokal ohne API optimiert (${fallback.improvedCount} Artikel/Namen verbessert)."
                    } else {
                        aiReanalysisNotice.value = NO_LOCAL_IMPROVEMENTS_MESSAGE
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    if (receiptSessionGeneration == sessionGen) {
                        isAiReanalyzing.value = false
                    }
                }
            }
        }
    }

    private val _searchResults = MutableStateFlow<List<MarketProductEntry>>(emptyList())
    val searchResults: StateFlow<List<MarketProductEntry>> = _searchResults

    private val _suggestions = MutableStateFlow<List<ProductSuggestion>>(emptyList())
    val suggestions: StateFlow<List<ProductSuggestion>> = _suggestions

    private val _queryFlow = MutableStateFlow("")

    init {
        loadUserLearnedCorrections()
        viewModelScope.launch {
            @OptIn(FlowPreview::class)
            _queryFlow
                .debounce(300)
                .distinctUntilChanged()
                .collectLatest { query ->
                    executeDebouncedSearch(query)
                }
        }
    }

    fun onQueryChanged(query: String) {
        val cleanQuery = query.trim()
        if (cleanQuery.length >= 2) {
            viewModelScope.launch(Dispatchers.IO) {
                val localSuggestions = loadLocalSuggestions(cleanQuery)
                withContext(Dispatchers.Main) {
                    if (_queryFlow.value == query || _queryFlow.value.isEmpty()) {
                        _suggestions.value = localSuggestions.take(7)
                    }
                }
            }
        } else {
            _suggestions.value = emptyList()
        }
        _queryFlow.value = query
    }

    fun searchSuggestions(query: String) {
        onQueryChanged(query)
    }

    private suspend fun loadLocalSuggestions(cleanQuery: String): List<ProductSuggestion> {
        val results = mutableListOf<ProductSuggestion>()
        try {
            // 1. UserLearnedCorrections (Höchste Priorität)
            val learnedMap = ReceiptImportSanitizer.getLearnedCorrections()
            val qLower = cleanQuery.lowercase(Locale.ROOT)
            for ((raw, corrected) in learnedMap) {
                if (raw.contains(qLower) || corrected.lowercase(Locale.ROOT).contains(qLower)) {
                    results.add(
                        ProductSuggestion(
                            cleanName = corrected,
                            category = CategoryDetector.detectCategory(corrected).displayName,
                            unit = "Stk.",
                            defaultStorage = "Kühlschrank",
                            source = "user_learned"
                        )
                    )
                }
            }

            // 2. MarketDictionaryHelper Vorschläge
            val topFromHelper = MarketDictionaryHelper.getSuggestions(cleanQuery, getApplication(), limit = 7)
            for (name in topFromHelper) {
                results.add(
                    ProductSuggestion(
                        cleanName = name,
                        category = CategoryDetector.detectCategory(name).displayName,
                        unit = "Stk.",
                        defaultStorage = "Kühlschrank",
                        source = "market_products.db"
                    )
                )
            }

            // 3. Lokale DB ProductDao
            if (results.size < 7) {
                val productDao = MarketProductDatabase.getInstance(getApplication()).productDao()
                val localEntities = productDao.searchAutocomplete(cleanQuery, limit = 7)
                for (entity in localEntities) {
                    results.add(
                        ProductSuggestion(
                            cleanName = entity.cleanName,
                            category = entity.category.ifBlank { CategoryDetector.detectCategory(entity.cleanName).displayName },
                            unit = "Stk.",
                            defaultStorage = entity.defaultStorage,
                            source = "market_products.db"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return results.distinctBy { it.cleanName.lowercase(Locale.ROOT).trim() }
    }

    private suspend fun executeDebouncedSearch(query: String) = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank() || cleanQuery.length < 2) {
            withContext(Dispatchers.Main) {
                _suggestions.value = emptyList()
            }
            return@withContext
        }

        // 1. Lokale Vorschläge laden
        val localList = loadLocalSuggestions(cleanQuery)

        // 2. Online-Suche (Open Food Facts + USDA-Fallback für Grundlebensmittel, wenn lokal leer)
        val offList = mutableListOf<ProductSuggestion>()
        try {
            val onlineProducts = if (localList.isEmpty()) {
                productRepository.searchFoodsWithUsdaFallback(cleanQuery, skipLocal = true)
            } else {
                offRepository.searchProducts(cleanQuery)
            }
            for (item in onlineProducts) {
                val name = item.resolvedDisplayName()
                val isUsda = item.sourceName == com.example.myapplication.data.UsdaFoodDataRepository.SOURCE_NAME
                if (!name.isNullOrBlank() && name.length >= 2 &&
                    (isUsda || ReceiptImportSanitizer.isValidOffProductNameMatch(cleanQuery, name))
                ) {
                    val category = CategoryDetector.detectCategory(name).displayName
                    offList.add(
                        ProductSuggestion(
                            cleanName = name,
                            category = category,
                            unit = "Stk.",
                            defaultStorage = "Kühlschrank",
                            source = item.sourceName ?: "openfoodfacts"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "Vorschlags-Suche fehlgeschlagen: ${e.javaClass.simpleName}")
        }

        // 3. Fallback: Webservice falls lokal und OFF leer
        val webList = if (localList.isEmpty() && offList.isEmpty()) {
            fetchWebserviceList(cleanQuery)
        } else emptyList()

        // 4. Beide Ergebnislisten zusammenführen (Duplikate entfernen, maximal 5 bis 7 beste Vorschläge anzeigen)
        val combined = (localList + offList + webList)
            .distinctBy { it.cleanName.lowercase(Locale.ROOT).trim() }
            .take(7)

        withContext(Dispatchers.Main) {
            _suggestions.value = combined
        }
    }

    private suspend fun fetchWebserviceList(query: String): List<ProductSuggestion> = withContext(Dispatchers.IO) {
        val webSuggestions = mutableListOf<ProductSuggestion>()
        try {
            val context = getApplication<Application>()
            val configuredUrl = SyncManager.getWebserviceUrl(context)
            val candidateUrls = listOf(
                configuredUrl,
                "http://192.168.0.223:8080",
                "http://10.0.2.2:8080",
                "http://localhost:8080"
            ).distinct()

            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            for (baseUrl in candidateUrls) {
                try {
                    val url = URL("$baseUrl/api/products/search?q=$encodedQuery")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 1500
                        readTimeout = 2000
                        requestMethod = "GET"
                        setRequestProperty("Accept", "application/json")
                    }
                    if (conn.responseCode == 200) {
                        val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        conn.disconnect()
                        val jsonObject = JsonParser.parseString(responseText).asJsonObject
                        val resultsArray = jsonObject.getAsJsonArray("results")
                        for (elem in resultsArray) {
                            val obj = elem.asJsonObject
                            webSuggestions.add(
                                ProductSuggestion(
                                    cleanName = obj.get("cleanName")?.asString ?: "",
                                    category = obj.get("category")?.asString ?: "SONSTIGES",
                                    unit = obj.get("unit")?.asString ?: "Stk.",
                                    source = obj.get("source")?.asString ?: "webservice"
                                )
                            )
                        }
                        if (webSuggestions.isNotEmpty()) return@withContext webSuggestions
                    }
                    conn.disconnect()
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        webSuggestions
    }

    // FIX: State-Machine repariert, um Duplikate zu verhindern, und Title-Case-Sanitization für besseres OCR-Matching eingebaut.
    fun setScannedProducts(products: List<Product>) {
        // FIX: Neuer Bon verwirft alte Rücknahme und bricht alte Neuauswertung ab
        invalidateReanalysisSession()

        val autoCat = autoCategorization.value
        _isScanning.value = true
        _scanStatusText.value = "Artikel werden abgeglichen…"
        setProcessingState(true, "4-Stufen-Artikelerkennung & Produktabgleich...", 0.6f)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Strikte 4-Stufen-Kaskade (1: Learned/EAN -> 2: Clean + FTS -> 3: Gemini Flash Batch -> 4: Validierte OFF-API)
                val cascaded = ReceiptImportSanitizer.runFourStageCascade(getApplication(), products)
                val db = MarketProductDatabase.getInstance(getApplication())
                val productDao = db.productDao()
                val matched = cascaded.map { prod ->
                    val stage1Locked = ReceiptImportSanitizer.resolveStage1LearnedOrEan(prod.rawText, prod.name, prod.barcode) != null
                    val alreadyWellFormed = ReceiptImportSanitizer.isAlreadyWellFormedName(prod.name, prod.rawText)
                    if (stage1Locked || alreadyWellFormed) {
                        prod
                    } else {
                        val queryStr = prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name
                        val exactMatch = try {
                            productDao.matchOcrText(queryStr) ?: productDao.findByReceiptPattern(queryStr)
                        } catch (_: Throwable) { null }
                        if (exactMatch != null &&
                            ReceiptImportSanitizer.calculateSimilarity(queryStr, exactMatch.receiptPattern) >= 0.86 &&
                            ProductImageResolver.isStrictOffImageMatch(prod.name, exactMatch.cleanName, exactMatch.category)
                        ) {
                            prod.copy(
                                name = exactMatch.cleanName,
                                category = if (autoCat) exactMatch.category else prod.category,
                                defaultStorage = exactMatch.defaultStorage
                            )
                        } else {
                            prod
                        }
                    }
                }
                val validated = validateAndEnrichItems(matched)
                withContext(Dispatchers.Main) {
                    _scannedProducts.value = validated
                    checkForDuplicateReceipt(validated)
                    finishProcessingState("${validated.size} Artikel erkannt")
                }
                fetchOffImagesAsync(validated)
            } finally {
                withContext(Dispatchers.Main) {
                    _isScanning.value = false
                }
            }
        }
    }

    suspend fun validateAndEnrichItems(products: List<Product>): List<Product> = withContext(Dispatchers.IO) {
        val learnedMap = try {
            dao.getAllUserLearnedCorrectionsSync().associate { it.receiptRawText.lowercase(Locale.ROOT).trim() to it }
        } catch (_: Exception) {
            emptyMap()
        }

        val uniqueNames = products.map { (it.rawText?.takeIf { t -> t.isNotBlank() } ?: it.name).trim() }.distinct()
        val historyMap = mutableMapOf<String, com.example.myapplication.data.PriceRecord?>()
        uniqueNames.chunked(10).forEach { batch ->
            val batchResults = coroutineScope {
                batch.map { name ->
                    async(Dispatchers.IO) {
                        name to try {
                            dao.getHistoryByName(name).firstOrNull { it.price > 0.0 }
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }.awaitAll()
            }
            historyMap.putAll(batchResults.toMap())
        }

        val validated = mutableListOf<Product>()
        for (prod in products) {
            val rawName = prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name
            val rawKey = rawName.lowercase(Locale.ROOT).trim()

            // Filter out non-plausible lines (sums, taxes, discounts, deposits, zero or negative prices)
            val upperRaw = rawName.uppercase(Locale.ROOT)
            val upperProdName = prod.name.uppercase(Locale.ROOT)
            val isIgnorable = rawName.isBlank() ||
                ReceiptImportSanitizer.isIgnorableLine(rawName) ||
                KassenzettelParser.isDepositLine(upperRaw) ||
                KassenzettelParser.isDepositLine(upperProdName) ||
                upperProdName.contains("RABATT") ||
                upperProdName.contains("PREISVORTEIL") ||
                upperProdName.contains("PFAND") ||
                upperProdName.contains("LEERGUT") ||
                prod.price <= 0.0

            if (isIgnorable) continue

            // 1. Check UserLearnedCorrections & EAN (100 % Priorität)
            val learnedData = runBlocking(Dispatchers.IO) {
                ProductLearningHelper.getLearnedCorrection(dao, rawName, prod.barcode)
            }
            val eanLearned = prod.barcode?.let { ReceiptImportSanitizer.getLearnedCorrectionByEan(it) }
            val learned = learnedMap[rawKey]
            var cleanName = learnedData?.correctedName ?: eanLearned ?: learned?.correctedName ?: prod.name
            var category = learnedData?.category ?: prod.category
            var unit = learnedData?.unit ?: prod.unit

            val packInfo: PackSizeParser.PackSizeInfo? = learnedData?.packSize?.let { PackSizeParser.PackSizeInfo(it, learnedData.unit ?: "Stk.") }
                ?: PackSizeParser.parsePackSize(cleanName)
                ?: PackSizeParser.parsePackSize(rawName)

            val calculatedQty = if (packInfo != null && packInfo.count > 1.0) {
                (prod.quantity.toDouble() * packInfo.count).toInt().coerceAtLeast(1)
            } else {
                prod.quantity
            }
            if (packInfo != null) {
                unit = learnedData?.unit ?: packInfo.unit
            }

            // 2. Fix encoding / umlauts if needed
            cleanName = ReceiptImportSanitizer.fixUmlautsAndEncoding(cleanName)

            // 3. Illogical unit check: e.g. Fleisch/Käse/Hackfleisch with "Flasche" -> "Pkg."
            val catLower = category.lowercase(Locale.ROOT)
            val nameLower = cleanName.lowercase(Locale.ROOT)
            val isMeatOrCheese = catLower.contains("fleisch") || catLower.contains("fisch") ||
                nameLower.contains("fleisch") || nameLower.contains("käse") ||
                nameLower.contains("salami") || nameLower.contains("schinken") || nameLower.contains("hack")

            if (isMeatOrCheese && (unit.contains("Flasche", ignoreCase = true) || unit.contains("Fl.", ignoreCase = true) || unit.contains("Liter", ignoreCase = true))) {
                unit = "Pkg."
            }

            // 4. Save auto-learned correction if cleanName changed from rawName
            if (rawName.isNotBlank() && cleanName.isNotBlank() && !cleanName.equals(rawName, ignoreCase = true)) {
                try {
                    saveUserLearnedCorrection(
                        rawReceiptText = rawName,
                        correctedName = cleanName,
                        category = category,
                        storageLocation = prod.defaultStorage,
                        unit = unit,
                        barcode = prod.barcode,
                        imageUrl = prod.imageUrl
                    )
                } catch (_: Exception) {}
            }

            val past = historyMap[cleanName] ?: historyMap[rawName]
            val currentDiv = if (calculatedQty in 1..98) calculatedQty else 1
            val currentUnitPrice = if (prod.price > 0.0) prod.price / currentDiv else 0.0
            val rawPrevUnitPrice = if (past != null && past.price > 0.0) {
                val div = if (past.quantity in 1..98) past.quantity else 1
                past.price / div
            } else 0.0
            val prevUnitPrice = if (KassenzettelParser.isPlausibleComparisonPrice(currentUnitPrice, rawPrevUnitPrice)) {
                rawPrevUnitPrice
            } else 0.0

            validated.add(
                prod.copy(
                    name = cleanName,
                    quantity = calculatedQty,
                    category = category,
                    unit = unit,
                    lastPrice = if (prod.lastPrice > 0.0 && KassenzettelParser.isPlausibleComparisonPrice(currentUnitPrice, prod.lastPrice)) prod.lastPrice else prevUnitPrice
                )
            )
        }
        validated
    }

    fun loadUserLearnedCorrections() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val corrections = dao.getAllUserLearnedCorrectionsSync()
                val map = corrections.associate { it.receiptRawText to it.correctedName }
                ReceiptImportSanitizer.setLearnedCorrections(map)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // FIX: Room createFromAsset für market_products.db implementiert, Suchlogik für große Datenmengen optimiert.
    private fun calculateLevenshteinDistance(s1: String, s2: String): Int {
        val lhs = s1.lowercase(Locale.ROOT)
        val rhs = s2.lowercase(Locale.ROOT)
        val lhsLength = lhs.length
        val rhsLength = rhs.length

        var cost = IntArray(rhsLength + 1) { it }
        var newCost = IntArray(rhsLength + 1)

        for (i in 1..lhsLength) {
            newCost[0] = i
            for (j in 1..rhsLength) {
                val match = if (lhs[i - 1] == rhs[j - 1]) 0 else 1
                val costReplace = cost[j - 1] + match
                val costInsert = cost[j] + 1
                val costDelete = newCost[j - 1] + 1
                newCost[j] = minOf(costReplace, minOf(costInsert, costDelete))
            }
            val swap = cost
            cost = newCost
            newCost = swap
        }
        return cost[rhsLength]
    }

    private var catalogJob: kotlinx.coroutines.Job? = null

    fun searchCatalog(query: String) {
        catalogJob?.cancel()
        val q = ReceiptImportSanitizer.intelligentSanitize(query)
        if (q.isBlank() || q.length < 2) {
            _searchResults.value = emptyList()
            return
        }
        catalogJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val dbDao = MarketProductDatabase.getInstance(getApplication()).marketProductDao()
                // 1. Vorab-Filterung via SQLite mit den ersten 2-3 Buchstaben (LIKE 'AB%')
                val prefix = q.take(3).lowercase(Locale.ROOT)
                // FIX: Späte Präfixtreffer nehmen am gleichen Ranking teil wie Seite eins.
                fun distance(entry: MarketProductEntry) = minOf(
                    calculateLevenshteinDistance(q, entry.receiptPattern),
                    calculateLevenshteinDistance(q, entry.cleanName)
                )
                val best = dbDao.getMarketProductsByPrefix(prefix).bestMatches(100, ::distance)
                val ranked = best.ifEmpty { dbDao.searchMarketProductsLike(q).sortedBy(::distance) }
                if (isActive) _searchResults.value = ranked
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                e.printStackTrace()
                if (isActive) _searchResults.value = emptyList()
            }
        }
    }

    fun updateProductName(
        index: Int,
        newName: String,
        category: String = "SONSTIGES",
        unit: String = "Stk.",
        purchaseDate: Long? = null,
        receiptUri: String? = null
    ) {
        updateProductDetails(
            index = index,
            newName = newName,
            newCategory = category,
            newUnit = unit,
            newPurchaseDate = purchaseDate,
            newReceiptUri = receiptUri
        )
    }

    fun updateProductDetails(
        index: Int,
        newName: String? = null,
        newCategory: String? = null,
        newUnit: String? = null,
        newImageUrl: String? = null,
        newPurchaseDate: Long? = null,
        newReceiptUri: String? = null
    ) {
        val currentList = _scannedProducts.value.toMutableList()
        if (index in currentList.indices) {
            val oldProduct = currentList[index]
            val updated = oldProduct.copy(
                name = newName?.takeIf { it.isNotBlank() } ?: oldProduct.name,
                category = newCategory?.takeIf { it.isNotBlank() } ?: oldProduct.category,
                unit = newUnit?.takeIf { it.isNotBlank() } ?: oldProduct.unit,
                imageUrl = newImageUrl?.takeIf { it.isNotBlank() } ?: oldProduct.imageUrl,
                purchaseDate = newPurchaseDate ?: oldProduct.purchaseDate ?: System.currentTimeMillis(),
                receiptUri = newReceiptUri ?: oldProduct.receiptUri,
                confidence = if (!newName.isNullOrBlank()) 1.0f else oldProduct.confidence
            )
            currentList[index] = updated
            _scannedProducts.value = currentList.toList()
            _correctedProductIndices.value = _correctedProductIndices.value + index

            val oldRawName = oldProduct.rawText ?: oldProduct.name
            saveUserLearnedCorrection(oldRawName, updated.name)
            oldProduct.barcode?.let { ean ->
                linkBarcodeToReceiptRawText(oldRawName, ean, updated.name)
            }
        }
    }

    // FIX: Smart Sanitization, asynchroner OFF-Bilddownload und manueller Refresh-Button implementiert.
    fun refreshProductImage(product: Product) {
        val searchName = product.name.trim()
        if (searchName.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            _loadingImageProductNames.update { it + searchName }
            try {
                val dbMatch = MarketDictionaryHelper.findBestMatch(searchName, getApplication())
                val cleanQuery = dbMatch?.clean_name?.takeIf { it.isNotBlank() } ?: searchName
                val foundImageUrl = ProductImageResolver.resolveProductImageUrl(
                    cleanQuery,
                    product.barcode,
                    getApplication(),
                    // FIX: Beim manuellen Refresh den Cache erzwingen umgehen
                    forceRefresh = true
                )

                if (!foundImageUrl.isNullOrBlank()) {
                    val permanentUri = com.example.myapplication.data.LocalImageStorage.saveImagePermanently(
                        getApplication(),
                        foundImageUrl,
                        product.barcode,
                        product.name,
                        // FIX: Vorhandene lokale Bilddatei beim manuellen Refresh gezielt ersetzen
                        forceReplace = true
                    )
                    // FIX: Bei fehlgeschlagenem Download gültige lokale Alt-URI nicht überschreiben
                    if (!permanentUri.isNullOrBlank()) {
                        withContext(Dispatchers.Main) {
                            val currentList = _scannedProducts.value.toMutableList()
                            val idx = currentList.indexOfFirst { it.id == product.id }
                            if (idx != -1) {
                                currentList[idx] = currentList[idx].copy(imageUrl = permanentUri)
                                _scannedProducts.value = currentList.toList()
                            }
                        }
                        val raw = product.rawText ?: product.name
                        MarketDictionaryHelper.addLearnedCorrectionWithImage(raw, product.name, permanentUri)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _loadingImageProductNames.update { it - searchName }
            }
        }
    }

    fun fetchOffImagesAsync(products: List<Product>) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            for (product in products) {
                // FIX: Gelöschte lokale Bilder (file:/...) erkennen und nicht überspringen, sondern neu laden
                val currentImageUrl = product.imageUrl
                val hasValidCurrentImage = if (currentImageUrl.isNullOrBlank()) {
                    false
                } else if (currentImageUrl.startsWith("file:/")) {
                    try {
                        val file = java.io.File(java.net.URI(currentImageUrl))
                        file.exists() && file.length() > 0L
                    } catch (_: Exception) {
                        false
                    }
                } else {
                    true
                }
                if (hasValidCurrentImage) continue
                val hasDiskImage = com.example.myapplication.data.LocalImageStorage.hasLocalImage(context, product.barcode, product.name)
                if (hasDiskImage) {
                    val localUri = com.example.myapplication.data.LocalImageStorage.getLocalImageUriIfPresent(context, product.barcode, product.name)
                    if (localUri != null) {
                        withContext(Dispatchers.Main) {
                            val currentList = _scannedProducts.value.toMutableList()
                            val idx = currentList.indexOfFirst { it.id == product.id }
                            if (idx != -1 && currentList[idx].imageUrl != localUri) {
                                currentList[idx] = currentList[idx].copy(imageUrl = localUri)
                                _scannedProducts.value = currentList.toList()
                            }
                        }
                        continue
                    }
                }

                val queryName = product.name.trim()
                if (queryName.length < 2) continue

                _loadingImageProductNames.update { it + queryName }
                try {
                    val foundImageUrl = ProductImageResolver.resolveProductImageUrl(queryName, product.barcode, context)
                    if (!foundImageUrl.isNullOrBlank()) {
                        val permanentUri = com.example.myapplication.data.LocalImageStorage.saveImagePermanently(
                            context,
                            foundImageUrl,
                            product.barcode,
                            product.name
                        )
                        // FIX: Nur bei tatsächlich gespeicherter lokaler URI aktualisieren
                        if (!permanentUri.isNullOrBlank()) {
                            withContext(Dispatchers.Main) {
                                val currentList = _scannedProducts.value.toMutableList()
                                val idx = currentList.indexOfFirst { it.id == product.id }
                                if (idx != -1 && (currentList[idx].imageUrl.isNullOrBlank() || currentList[idx].imageUrl == currentImageUrl)) {
                                    currentList[idx] = currentList[idx].copy(imageUrl = permanentUri)
                                    _scannedProducts.value = currentList.toList()
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    _loadingImageProductNames.update { it - queryName }
                }
            }
        }
    }

    // FIX: Marken-Isolierung (Two-Phase), supermarktspezifische Filterung und Barcode-Brücke für Originalnamen implementiert.
    fun linkBarcodeToReceiptRawText(rawText: String, ean: String, officialName: String) {
        if (rawText.isBlank() || officialName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val correction = UserLearnedCorrection(
                    receiptRawText = rawText.trim(),
                    correctedName = officialName.trim(),
                    eanCode = ean.trim()
                )
                dao.insertUserLearnedCorrection(correction)
                ReceiptImportSanitizer.addLearnedCorrection(rawText, officialName, ean.trim())
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun saveUserLearnedCorrection(
        rawReceiptText: String,
        correctedName: String,
        category: String? = null,
        storageLocation: String? = null,
        unit: String? = null,
        barcode: String? = null,
        imageUrl: String? = null
    ) {
        if (rawReceiptText.isBlank() || correctedName.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                ProductLearningHelper.learnProductCorrection(
                    dao = dao,
                    rawName = rawReceiptText,
                    correctedName = correctedName,
                    category = category,
                    storageLocation = storageLocation,
                    unit = unit,
                    barcode = barcode,
                    imageUrl = imageUrl
                )

                val file = File(getApplication<Application>().filesDir, "pending_corrections.json")
                val list = mutableListOf<Map<String, Any>>()
                if (file.exists()) {
                    try {
                        val content = file.readText()
                        val type = object : TypeToken<List<Map<String, Any>>>() {}.type
                        val existing: List<Map<String, Any>>? = Gson().fromJson(content, type)
                        if (existing != null) list.addAll(existing)
                    } catch (e: Exception) { e.printStackTrace() }
                }
                list.removeAll { it["rawName"]?.toString()?.equals(rawReceiptText, ignoreCase = true) == true }
                list.add(mapOf(
                    "rawName" to rawReceiptText.trim(),
                    "cleanName" to correctedName.trim(),
                    "unit" to "Stk.",
                    "category" to "Vorrat",
                    "storageLocation" to "Kühlschrank",
                    "timestamp" to System.currentTimeMillis()
                ))
                file.writeText(Gson().toJson(list))

                val prefs = getApplication<Application>().getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                if (prefs.getBoolean("share_corrections_enabled", true)) {
                    val synced = SyncManager.syncCorrections(getApplication(), list)
                    if (synced > 0) {
                        file.delete()
                        val curr = prefs.getInt("synced_corrections_count", 0)
                        prefs.edit().putInt("synced_corrections_count", curr + synced).apply()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // FIX: Teilenfunktion verbessert, QuickAddItemRow hinzugefügt, Einstellungen für Pop-ups implementiert.
    fun processSharedUri(context: Context, uri: Uri) {
        clearPreview()
        _isScanning.value = true
        _scanStatusText.value = "PDF wird gelesen…"
        setProcessingState(true, "Lade und verarbeite geteilten Kassenbon...", 0.3f)
        importProgress.value = 0.15f
        importStatusText.value = context.getString(R.string.import_progress_prep)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val corrections = try {
                    dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
                } catch (_: Exception) {
                    emptyMap()
                }
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val mimeType = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
                val isPdf = mimeType == "application/pdf" ||
                        uri.toString().lowercase(Locale.ROOT).endsWith(".pdf") ||
                        isPdfStream(context, uri)

                withContext(Dispatchers.Main) {
                    _scanStatusText.value = "Texterkennung läuft…"
                }
                importProgress.value = 0.45f
                importStatusText.value = context.getString(R.string.import_progress_ocr)

                val products = if (isPdf) {
                    val tempFile = File(context.cacheDir, "temp_shared_receipt.pdf")
                    copyUriToFile(context, uri, tempFile)
                    if (tempFile.exists() && tempFile.length() > 0) {
                        val pageBitmaps = PdfReceiptHelper.renderAllPageBitmaps(tempFile)
                        val embedded = PdfReceiptHelper.extractEmbeddedText(tempFile)
                        withContext(Dispatchers.Main) {
                            _scanStatusText.value = "Artikel werden abgeglichen…"
                        }
                        importProgress.value = 0.75f
                        importStatusText.value = context.getString(R.string.import_progress_mapping)
                        val detailed = if (embedded.isNotBlank()) {
                            stitchedReceiptText.value = embedded
                            KassenzettelParser.parseReceiptDetailed(embedded, corrections)
                        } else null
                        setReceiptPagesAndTotals(
                            pages = pageBitmaps,
                            detectedTotal = detailed?.extractedReceiptTotal ?: 0.0,
                            depositSum = detailed?.sumDeposit ?: 0.0,
                            discountSum = detailed?.sumDiscounts ?: 0.0,
                            purchaseDate = detailed?.purchaseDate,
                            dateDetected = detailed?.dateDetected ?: false,
                            overlapRemovedCount = 0
                        )
                        val (parsed, _) = PdfReceiptHelper.processPdf(context, tempFile, recognizer, corrections)
                        parsed
                    } else emptyList()
                } else {
                    val prepped = ReceiptImagePreprocessor.prepareBitmapFromUri(context, uri)
                    if (prepped != null) {
                        val (uiBitmap, ocrBitmap) = prepped
                        val image = InputImage.fromBitmap(ocrBitmap, 0)
                        val visionText = Tasks.await(recognizer.process(image))
                        if (!ocrBitmap.isRecycled) {
                            try { ocrBitmap.recycle() } catch (_: Throwable) {}
                        }
                        stitchedReceiptText.value = visionText.text
                        withContext(Dispatchers.Main) {
                            _scanStatusText.value = "Artikel werden abgeglichen…"
                        }
                        importProgress.value = 0.75f
                        importStatusText.value = context.getString(R.string.import_progress_mapping)
                        val (singleLines, singlePositions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                            visionText = visionText,
                            pageIndex = 0,
                            imageWidth = uiBitmap.width,
                            imageHeight = uiBitmap.height
                        )
                        cachedPageOcrLines.clear()
                        cachedPageOcrLines.add(singleLines)
                        cachedPageLinePositions.clear()
                        cachedPageLinePositions.add(singlePositions)
                        lastConfirmedOverlaps = emptyList()
                        val visionRes = KassenzettelParser.parseReceiptWithBoxes(
                            visionText = visionText,
                            corrections = corrections,
                            pageIndex = 0,
                            imageWidth = uiBitmap.width,
                            imageHeight = uiBitmap.height
                        )
                        setReceiptPagesAndTotals(
                            pages = listOf(uiBitmap),
                            detectedTotal = visionRes.detectedTotal,
                            depositSum = visionRes.depositSum,
                            discountSum = visionRes.discountSum,
                            purchaseDate = visionRes.purchaseDate,
                            dateDetected = visionRes.dateDetected,
                            overlapRemovedCount = 0,
                            uncertainTransitions = emptyList()
                        )
                        importProgress.value = 0.90f
                        importStatusText.value = context.getString(R.string.import_progress_loading_images)
                        val finalProds = if (visionRes.products.isNotEmpty()) {
                            visionRes.products
                        } else {
                            if (visionText.text.isBlank()) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Kein Text auf dem Foto lesbar – bitte näher und heller fotografieren", Toast.LENGTH_LONG).show()
                                }
                                emptyList()
                            } else {
                                extractFallbackProducts(visionText.text, visionRes.supermarket)
                            }
                        }
                        finalProds
                    } else emptyList()
                }

                withContext(Dispatchers.Main) {
                    importProgress.value = 1.0f
                    setProcessingState(false)
                    if (products.isNotEmpty()) {
                        setScannedProducts(products)
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    _isScanning.value = false
                }
            }
        }
    }

    private fun extractFallbackProducts(text: String, supermarket: String? = null): List<Product> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val items = mutableListOf<Product>()
        for (line in lines) {
            val letterCount = line.count { it.isLetter() }
            if (letterCount >= 3) {
                val priceMatch = Regex("""(-?\d+[,.]\d{2})\s*[AB12*#€]?""").find(line)
                val price = priceMatch?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
                val cleanName = line.replace(Regex("""-?\d+[,.]\d{2}\s*[AB12*#€]?"""), "").trim()
                val validName = if (cleanName.length >= 3 && cleanName.count { it.isLetter() } >= 3) cleanName else line
                if (validName.count { it.isLetter() } >= 3) {
                    items.add(
                        Product(
                            name = validName,
                            price = if (price > 0.0) price else 1.0,
                            quantity = 1,
                            category = "Sonstiges",
                            supermarket = supermarket
                        )
                    )
                }
            }
        }
        return items
    }

    fun processSharedUris(context: Context, uris: List<Uri>) {
        clearPreview()
        viewModelScope.launch(Dispatchers.IO) {
            val pageLinesList = mutableListOf<List<String>>()
            val perPagePositions = mutableListOf<List<KassenzettelParser.OcrLinePosition>>()
            val allLinePositions = mutableListOf<KassenzettelParser.OcrLinePosition>()
            val collectedBitmaps = mutableListOf<Bitmap>()
            val fallbackPageProducts = mutableListOf<List<Product>>()
            val corrections = try {
                dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
            } catch (_: Exception) {
                emptyMap()
            }
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            for ((idx, uri) in uris.withIndex()) {
                val mimeType = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
                val isPdf = mimeType == "application/pdf" ||
                        uri.toString().lowercase(Locale.ROOT).endsWith(".pdf") ||
                        isPdfStream(context, uri)

                if (isPdf) {
                    val tempFile = File(context.cacheDir, "temp_shared_$idx.pdf")
                    copyUriToFile(context, uri, tempFile)
                    if (tempFile.exists() && tempFile.length() > 0) {
                        val pdfPages = PdfReceiptHelper.renderAllPageBitmaps(tempFile)
                        collectedBitmaps.addAll(pdfPages)
                        val embedded = PdfReceiptHelper.extractEmbeddedText(tempFile)
                        if (embedded.isNotBlank()) {
                            val lines = embedded.lines().map { it.trim() }.filter { it.isNotBlank() }
                            pageLinesList.add(lines)
                            perPagePositions.add(emptyList())
                            for (extra in 1 until pdfPages.size) {
                                pageLinesList.add(emptyList())
                                perPagePositions.add(emptyList())
                            }
                        } else {
                            repeat(pdfPages.size) {
                                pageLinesList.add(emptyList())
                                perPagePositions.add(emptyList())
                            }
                            val (parsed, _) = PdfReceiptHelper.processPdf(context, tempFile, recognizer, corrections)
                            if (parsed.isNotEmpty()) fallbackPageProducts.add(parsed)
                        }
                    }
                } else {
                    val tempFile = File(context.cacheDir, "temp_shared_$idx.jpg")
                    copyUriToFile(context, uri, tempFile)
                    if (tempFile.exists() && tempFile.length() > 0) {
                        val bitmap = BitmapFactory.decodeFile(tempFile.absolutePath)
                        if (bitmap != null) {
                            collectedBitmaps.add(bitmap)
                            val preOcrBitmap = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(bitmap)
                            val image = InputImage.fromBitmap(preOcrBitmap, 0)
                            val visionText = Tasks.await(recognizer.process(image))
                            if (preOcrBitmap !== bitmap && !preOcrBitmap.isRecycled) {
                                try { preOcrBitmap.recycle() } catch (_: Throwable) {}
                            }
                            val pageIdx = collectedBitmaps.lastIndex.coerceAtLeast(0)
                            val (orderedLines, linePositions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                                visionText = visionText,
                                pageIndex = pageIdx,
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height
                            )
                            pageLinesList.add(orderedLines)
                            perPagePositions.add(linePositions)
                            allLinePositions.addAll(linePositions)
                        }
                    }
                }
            }

            cachedPageOcrLines.clear()
            cachedPageOcrLines.addAll(pageLinesList)
            cachedPageLinePositions.clear()
            cachedPageLinePositions.addAll(perPagePositions)

            // FIX: Bei 1-Seiten-Scan (<= 1 Seite) stitchOcrPagesDetailed NICHT ausführen und removedLineCount strikt auf 0 halten.
            val nonEmptyPagesCount = pageLinesList.count { it.isNotEmpty() }
            val stitchResult = if (nonEmptyPagesCount > 1) {
                KassenzettelParser.stitchOcrPagesDetailed(pageLinesList)
            } else {
                KassenzettelParser.StitchResult(lines = pageLinesList.firstOrNull { it.isNotEmpty() }.orEmpty())
            }
            lastConfirmedOverlaps = stitchResult.overlaps
            val stitchedText = stitchResult.lines.joinToString("\n")
            stitchedReceiptText.value = stitchedText
            val removedLineCount = if (nonEmptyPagesCount > 1) stitchResult.removedLineCount else 0

            val (crossPageDate, crossPageDateDetected) = KassenzettelParser.extractDateAcrossPages(pageLinesList)
            val detailed = if (stitchedText.isNotBlank()) {
                KassenzettelParser.parseReceiptDetailed(stitchedText, corrections)
            } else null

            val effectiveDate = when {
                crossPageDateDetected -> crossPageDate
                detailed?.dateDetected == true -> detailed.purchaseDate
                else -> System.currentTimeMillis()
            }
            val effectiveDateDetected = crossPageDateDetected || (detailed?.dateDetected == true)

            val stitchedProducts = if (detailed != null && detailed.products.isNotEmpty()) {
                val firstBmp = collectedBitmaps.firstOrNull()
                KassenzettelParser.deduplicateCrossPageProducts(
                    products = KassenzettelParser.attachCoordinatesToProducts(
                        products = detailed.products.map { it.copy(purchaseDate = effectiveDate) },
                        linePositions = allLinePositions,
                        imageWidth = firstBmp?.width ?: 1000,
                        imageHeight = firstBmp?.height ?: 2000,
                        pageIndex = 0
                    ),
                    confirmedOverlaps = stitchResult.overlaps
                )
            } else {
                deduplicateOverlappingPages(fallbackPageProducts).map { it.copy(purchaseDate = effectiveDate) }
            }

            setReceiptPagesAndTotals(
                pages = collectedBitmaps,
                detectedTotal = detailed?.extractedReceiptTotal ?: 0.0,
                depositSum = detailed?.sumDeposit ?: 0.0,
                discountSum = detailed?.sumDiscounts ?: 0.0,
                purchaseDate = effectiveDate,
                dateDetected = effectiveDateDetected,
                overlapRemovedCount = removedLineCount,
                uncertainTransitions = stitchResult.uncertainTransitions
            )

            withContext(Dispatchers.Main) {
                if (stitchedProducts.isNotEmpty()) {
                    setScannedProducts(stitchedProducts)
                }
            }
        }
    }

    // FIX: Einzelne unscharfe Bonseite an pageIndex austauschen, OCR nur für diese Seite neu ausführen und alle Seiten neu verschmelzen.
    fun replaceReceiptPage(context: Context, pageIndex: Int, newPageUri: Uri) {
        val currentPages = receiptPageBitmaps.value
        if (pageIndex !in currentPages.indices || isRetakingPage.value) return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isRetakingPage.value = true
                aiReanalysisNotice.value = null
            }
            try {
                val prepped = ReceiptImagePreprocessor.prepareBitmapFromUri(context, newPageUri)
                val newBitmap = prepped?.first ?: CameraHelper.downscaleBitmap(newPageUri, context, 2200)
                if (prepped != null && prepped.second !== prepped.first && !prepped.second.isRecycled) {
                    try { prepped.second.recycle() } catch (_: Throwable) {}
                }
                if (newBitmap != null) {
                    replaceReceiptPageBitmapInternal(context, pageIndex, newBitmap)
                }
            } catch (e: Exception) {
                AppLogger.log(
                    AppLogger.Level.WARN,
                    AppLogger.Category.IMPORT,
                    "Seiten-Neuaufnahme für Seite ${pageIndex + 1} fehlgeschlagen: ${e.javaClass.simpleName}"
                )
            } finally {
                withContext(Dispatchers.Main) {
                    isRetakingPage.value = false
                }
            }
        }
    }

    private suspend fun replaceReceiptPageBitmapInternal(
        context: Context,
        pageIndex: Int,
        newBitmap: Bitmap
    ) {
        val currentPages = receiptPageBitmaps.value.toMutableList()
        if (pageIndex !in currentPages.indices) return
        currentPages[pageIndex] = newBitmap

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        // Sicherstellen, dass unveränderte Nachbarseiten im OCR-Cache liegen (ohne sie erneut zu scannen, wenn bereits gecacht)
        while (cachedPageOcrLines.size < currentPages.size) cachedPageOcrLines.add(emptyList())
        while (cachedPageLinePositions.size < currentPages.size) cachedPageLinePositions.add(emptyList())

        for (idx in currentPages.indices) {
            if (idx != pageIndex && cachedPageOcrLines[idx].isEmpty()) {
                val bmp = currentPages[idx]
                val preOcr = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(bmp)
                val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(preOcr, 0)))
                if (preOcr !== bmp && !preOcr.isRecycled) {
                    try { preOcr.recycle() } catch (_: Throwable) {}
                }
                val (lines, positions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                    visionText = visionText,
                    pageIndex = idx,
                    imageWidth = bmp.width,
                    imageHeight = bmp.height
                )
                cachedPageOcrLines[idx] = lines
                cachedPageLinePositions[idx] = positions
            }
        }

        // OCR ausschließlich für die neu aufgenommene Seite pageIndex ausführen
        val preOcrTarget = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(newBitmap)
        val targetVision = Tasks.await(recognizer.process(InputImage.fromBitmap(preOcrTarget, 0)))
        if (preOcrTarget !== newBitmap && !preOcrTarget.isRecycled) {
            try { preOcrTarget.recycle() } catch (_: Throwable) {}
        }
        val (newLines, newPositions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
            visionText = targetVision,
            pageIndex = pageIndex,
            imageWidth = newBitmap.width,
            imageHeight = newBitmap.height
        )
        cachedPageOcrLines[pageIndex] = newLines
        cachedPageLinePositions[pageIndex] = newPositions

        val corrections = try {
            dao.getAllLearningDataSync().associate { it.rawName to it.correctedName }
        } catch (_: Exception) {
            emptyMap()
        }

        val pageLinesSnapshot = cachedPageOcrLines.toList()
        val allPositions = cachedPageLinePositions.flatten()
        val nonEmptyPagesCount = pageLinesSnapshot.count { it.isNotEmpty() }
        val stitchResult = if (nonEmptyPagesCount > 1) {
            KassenzettelParser.stitchOcrPagesDetailed(pageLinesSnapshot)
        } else {
            KassenzettelParser.StitchResult(lines = pageLinesSnapshot.firstOrNull { it.isNotEmpty() }.orEmpty())
        }
        lastConfirmedOverlaps = stitchResult.overlaps
        val stitchedText = stitchResult.lines.joinToString("\n")
        val (crossPageDate, crossPageDateDetected) = KassenzettelParser.extractDateAcrossPages(pageLinesSnapshot)
        val detailed = if (stitchedText.isNotBlank()) {
            KassenzettelParser.parseReceiptDetailed(stitchedText, corrections)
        } else null

        val effectiveDate = when {
            crossPageDateDetected -> crossPageDate
            detailed?.dateDetected == true -> detailed.purchaseDate
            else -> detectedPurchaseDate.value
        }
        val effectiveDateDetected = crossPageDateDetected || (detailed?.dateDetected == true) || isPurchaseDateDetected.value

        val firstBmp = currentPages.firstOrNull()
        val updatedProducts = if (detailed != null && detailed.products.isNotEmpty()) {
            KassenzettelParser.deduplicateCrossPageProducts(
                products = KassenzettelParser.attachCoordinatesToProducts(
                    products = detailed.products.map { it.copy(purchaseDate = effectiveDate) },
                    linePositions = allPositions,
                    imageWidth = firstBmp?.width ?: 1000,
                    imageHeight = firstBmp?.height ?: 2000,
                    pageIndex = 0
                ),
                confirmedOverlaps = stitchResult.overlaps
            )
        } else {
            _scannedProducts.value
        }

        stitchedReceiptText.value = stitchedText
        setReceiptPagesAndTotals(
            pages = currentPages.toList(),
            detectedTotal = detailed?.extractedReceiptTotal?.takeIf { it > 0.0 } ?: detectedReceiptTotal.value,
            depositSum = detailed?.sumDeposit ?: 0.0,
            discountSum = detailed?.sumDiscounts ?: 0.0,
            purchaseDate = effectiveDate,
            dateDetected = effectiveDateDetected,
            overlapRemovedCount = if (nonEmptyPagesCount > 1) stitchResult.removedLineCount else 0,
            uncertainTransitions = stitchResult.uncertainTransitions
        )

        withContext(Dispatchers.Main) {
            setScannedProducts(updatedProducts)
        }
    }

    private fun isPdfStream(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(4)
                val read = stream.read(header)
                read == 4 && header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
                        header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
            } ?: false
        } catch (e: Exception) {
            false
        }
    }

    private fun copyUriToFile(context: Context, uri: Uri, destFile: File) {
        try {
            if (destFile.exists()) destFile.delete()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    companion object {
        private const val OVERLAP_WINDOW_SIZE = 6
        private const val OVERLAP_MIN_SIMILARITY = 0.85
        private const val OVERLAP_PRICE_TOLERANCE = 0.05

        data class OfflineReanalysisResult(
            val products: List<Product>,
            val improvedCount: Int,
            val purchaseDate: Long,
            val dateDetected: Boolean,
            val detectedTotal: Double,
            val depositSum: Double,
            val discountSum: Double,
            val confirmedOverlaps: List<KassenzettelParser.PageOverlap> = emptyList()
        )

        const val NO_LOCAL_IMPROVEMENTS_MESSAGE =
            "Keine weiteren lokalen Verbesserungen gefunden – bitte abweichende Zeile kurz prüfen."

        fun stitchOcrPages(pageLines: List<List<String>>): List<String> =
            KassenzettelParser.stitchOcrPages(pageLines)

        // FIX: Nur tatsächlich geänderte Namen, Preise, Mengen oder entfernte/neue Zeilen zählen (niemals künstlich auf >= 1 zwingen).
        fun countProductImprovements(before: List<Product>, after: List<Product>): Int {
            if (before.isEmpty()) return after.size
            if (after.isEmpty()) return 0

            fun fingerprint(p: Product): String {
                val normName = p.name.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")
                val roundedPrice = Math.round(p.price * 100.0)
                return "$normName|$roundedPrice|${p.quantity}"
            }

            val beforeCounts = before.groupingBy { fingerprint(it) }.eachCount().toMutableMap()
            var changed = 0
            for (item in after) {
                val fp = fingerprint(item)
                val remaining = beforeCounts[fp] ?: 0
                if (remaining > 0) {
                    beforeCounts[fp] = remaining - 1
                } else {
                    changed++
                }
            }
            val removed = beforeCounts.values.sum()
            // Jede echte Ersetzung (1 entfernt + 1 geändert) zählt einmal; reine Entfernungen (Duplikat weg) zählen ebenfalls.
            return maxOf(changed, removed)
        }

        // FIX: Lokaler Offline-Fallback ohne API-Key – nutzt lokale Assets (markets/*.json, abbreviations.json, food_dictionary.json, product_lexicon.json) & MarketProductDatabase.
        suspend fun runLocalOfflineReanalysisWithContext(
            context: Context,
            rawText: String,
            existingProducts: List<Product>,
            pageLines: List<List<String>> = emptyList(),
            learnedCorrections: Map<String, String> = emptyMap(),
            existingReceiptTotal: Double = 0.0,
            existingDepositSum: Double = 0.0,
            existingDiscountSum: Double = 0.0
        ): OfflineReanalysisResult {
            ReceiptImportSanitizer.loadDictionaryFromAssets(context)
            MarketDictionaryHelper.detectMarket(rawText)
            MarketDictionaryHelper.loadDictionaries(context)

            val abbreviations = ReceiptImportSanitizer.loadAbbreviations(context)
            val productLexicon = loadProductLexiconFromAssets(context)
            val marketMappings = loadMarketMappingsFromAssets(context, MarketDictionaryHelper.currentMarket)

            val baseResult = runLocalOfflineReanalysis(
                rawText = rawText,
                existingProducts = existingProducts,
                pageLines = pageLines,
                abbreviations = abbreviations,
                productLexicon = productLexicon,
                marketMappings = marketMappings,
                learnedCorrections = learnedCorrections,
                existingReceiptTotal = existingReceiptTotal,
                existingDepositSum = existingDepositSum,
                existingDiscountSum = existingDiscountSum
            )

            val dbMatched = try {
                val productDao = MarketProductDatabase.getInstance(context).productDao()
                baseResult.products.map { prod ->
                    val queryStr = prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name
                    val dbMatch = productDao.matchOcrText(queryStr) ?: productDao.findByReceiptPattern(queryStr)
                    val dictMatch = if (dbMatch == null) MarketDictionaryHelper.findBestMatch(prod.name, context) else null
                    when {
                        dbMatch != null && ReceiptImportSanitizer.calculateSimilarity(queryStr, dbMatch.receiptPattern) >= 0.80 ->
                            prod.copy(name = dbMatch.cleanName, category = dbMatch.category, defaultStorage = dbMatch.defaultStorage)
                        dictMatch != null && ReceiptImportSanitizer.calculateSimilarity(prod.name, dictMatch.receipt_pattern) >= 0.80 ->
                            prod.copy(name = dictMatch.clean_name, category = dictMatch.category, defaultStorage = dictMatch.default_storage)
                        else -> prod
                    }
                }
            } catch (_: Throwable) {
                baseResult.products
            }

            val deduped = KassenzettelParser.deduplicateCrossPageProducts(dbMatched, baseResult.confirmedOverlaps)
            val improved = countProductImprovements(existingProducts, deduped)
            return baseResult.copy(products = deduped, improvedCount = improved)
        }

        private fun loadProductLexiconFromAssets(context: Context): Map<String, String> {
            return try {
                val json = context.assets.open("product_lexicon.json").bufferedReader().use { it.readText() }
                val arr = JsonParser.parseString(json).asJsonArray
                val map = mutableMapOf<String, String>()
                for (elem in arr) {
                    val obj = elem.asJsonObject
                    val raw = obj.get("raw")?.asString?.trim()
                    val corr = obj.get("corrected")?.asString?.trim()
                    if (!raw.isNullOrBlank() && !corr.isNullOrBlank()) {
                        map[raw.lowercase(Locale.ROOT)] = corr
                    }
                }
                map
            } catch (_: Throwable) {
                emptyMap()
            }
        }

        private fun loadMarketMappingsFromAssets(context: Context, market: String): Map<String, String> {
            val assetFile = when (market.lowercase(Locale.ROOT)) {
                "kaufland" -> "markets/kaufland.json"
                "lidl" -> "markets/lidl.json"
                "rewe" -> "markets/rewe.json"
                "edeka" -> "markets/edeka.json"
                "netto" -> "markets/netto.json"
                "aldi_nord", "aldi_sued", "aldi" -> "markets/aldi.json"
                else -> "markets/general.json"
            }
            return try {
                val json = context.assets.open(assetFile).bufferedReader().use { it.readText() }
                val type = object : TypeToken<List<MarketDictionaryEntry>>() {}.type
                val entries: List<MarketDictionaryEntry> = Gson().fromJson(json, type) ?: emptyList()
                entries.associate { it.receipt_pattern.lowercase(Locale.ROOT).trim() to it.clean_name }
            } catch (_: Throwable) {
                emptyMap()
            }
        }

        // FIX: Reine, unit-testbare Offline-Neuauswertung ohne Android-Context / ohne API-Key – fälscht niemals die Bon-Summe mit der Artikelsumme.
        fun runLocalOfflineReanalysis(
            rawText: String,
            existingProducts: List<Product>,
            pageLines: List<List<String>> = emptyList(),
            abbreviations: Map<String, String> = emptyMap(),
            productLexicon: Map<String, String> = emptyMap(),
            marketMappings: Map<String, String> = emptyMap(),
            learnedCorrections: Map<String, String> = emptyMap(),
            existingReceiptTotal: Double = 0.0,
            existingDepositSum: Double = 0.0,
            existingDiscountSum: Double = 0.0
        ): OfflineReanalysisResult {
            val effectivePages = if (pageLines.isNotEmpty()) {
                pageLines
            } else if (rawText.isNotBlank()) {
                listOf(rawText.lines())
            } else {
                emptyList()
            }
            val stitchResult = if (effectivePages.size > 1) {
                KassenzettelParser.stitchOcrPagesDetailed(effectivePages)
            } else {
                KassenzettelParser.StitchResult(lines = effectivePages.flatten())
            }
            val effectiveText = stitchResult.lines.joinToString("\n").ifBlank { rawText }

            val combinedCorrections = buildMap {
                putAll(productLexicon)
                putAll(marketMappings)
                putAll(learnedCorrections)
            }

            val (crossPageDate, crossPageDetected) = if (effectivePages.isNotEmpty()) {
                KassenzettelParser.extractDateAcrossPages(effectivePages)
            } else {
                Pair(System.currentTimeMillis(), false)
            }

            val parsed = if (effectiveText.isNotBlank()) {
                KassenzettelParser.parseReceiptDetailed(effectiveText, combinedCorrections)
            } else null

            val effectiveDate = when {
                crossPageDetected -> crossPageDate
                parsed?.dateDetected == true -> parsed.purchaseDate
                else -> existingProducts.firstOrNull()?.purchaseDate ?: System.currentTimeMillis()
            }
            val effectiveDateDetected = crossPageDetected || (parsed?.dateDetected == true)

            val sourceProducts = when {
                parsed != null && parsed.products.isNotEmpty() -> parsed.products
                else -> existingProducts
            }

            // FIX: Bereits gescannte Original-ID, EAN (barcode), Name und Bild-URL bei eindeutiger Zuordnung erhalten;
            // bei mehrdeutiger Zuordnung oder EAN-Konflikt Originalpositionen unverändert belassen und nicht durch parsed ersetzen.
            fun normalizeRawKey(text: String?): String = text.orEmpty()
                .lowercase(Locale.ROOT)
                .replace(Regex("""\s+\d+[.,]\d{2}\s*[a-z]?\s*$"""), "")
                .replace(Regex("""[^a-z0-9äöüß]+"""), " ")
                .trim()

            val remainingOriginals = existingProducts.toMutableList()
            val updatedByOriginalId = mutableMapOf<String, Product>()
            val newParsedProducts = mutableListOf<Product>()

            for (prod in sourceProducts) {
                val rawSource = prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name
                val rawLower = rawSource.lowercase(Locale.ROOT).trim()
                val rawKey = normalizeRawKey(rawSource)
                val nameLower = prod.name.lowercase(Locale.ROOT).trim()
                val nameKey = normalizeRawKey(prod.name)
                val roundedPrice = Math.round(prod.price * 100)
                val prodBarcode = prod.barcode?.trim()?.takeIf { it.isNotBlank() }

                val matchedOriginal: Product?
                val isAmbiguousOrConflict: Boolean

                if (sourceProducts === existingProducts) {
                    remainingOriginals.remove(prod)
                    matchedOriginal = prod
                    isAmbiguousOrConflict = false
                } else {
                    val exactIdMatch = remainingOriginals.firstOrNull { it.id == prod.id }
                    if (exactIdMatch != null) {
                        val origBc = exactIdMatch.barcode?.trim()?.takeIf { it.isNotBlank() }
                        if (origBc != null && prodBarcode != null && origBc != prodBarcode) {
                            matchedOriginal = null
                            isAmbiguousOrConflict = true
                        } else {
                            remainingOriginals.remove(exactIdMatch)
                            matchedOriginal = exactIdMatch
                            isAmbiguousOrConflict = false
                        }
                    } else {
                        val priceMatchedCandidates = existingProducts.filter { orig ->
                            if (Math.round(orig.price * 100) != roundedPrice) return@filter false
                            val origRawStr = orig.rawText?.takeIf { r -> r.isNotBlank() } ?: orig.name
                            val origRawKey = normalizeRawKey(origRawStr)
                            val origNameKey = normalizeRawKey(orig.name)
                            val mappedOrigName = (
                                learnedCorrections[origRawStr.lowercase(Locale.ROOT).trim()]
                                    ?: learnedCorrections[orig.name.lowercase(Locale.ROOT).trim()]
                                    ?: productLexicon[origRawStr.lowercase(Locale.ROOT).trim()]
                                    ?: productLexicon[orig.name.lowercase(Locale.ROOT).trim()]
                                    ?: marketMappings[origRawStr.lowercase(Locale.ROOT).trim()]
                                    ?: marketMappings[orig.name.lowercase(Locale.ROOT).trim()]
                                )?.let(::normalizeRawKey)

                            (rawKey.isNotBlank() && origRawKey.isNotBlank() && (
                                origRawKey == rawKey ||
                                    (origRawKey.length >= 4 && rawKey.contains(origRawKey)) ||
                                    (rawKey.length >= 4 && origRawKey.contains(rawKey))
                                )) ||
                                (nameKey.isNotBlank() && origNameKey.isNotBlank() && origNameKey == nameKey) ||
                                (nameKey.isNotBlank() && mappedOrigName != null && mappedOrigName == nameKey) ||
                                (rawKey.isNotBlank() && origNameKey.isNotBlank() && (
                                    origNameKey == rawKey ||
                                        (origNameKey.length >= 4 && rawKey.contains(origNameKey))
                                    ))
                        }
                        val allCandidates = if (priceMatchedCandidates.isNotEmpty()) {
                            priceMatchedCandidates
                        } else if (rawKey.length >= 4) {
                            // FIX: Auch bei vom Parser zusammengefassten identischen Rohzeilen (Summenpreis) Mehrdeutigkeit erkennen
                            existingProducts.filter { orig ->
                                val origRawStr = orig.rawText?.takeIf { r -> r.isNotBlank() } ?: orig.name
                                normalizeRawKey(origRawStr) == rawKey
                            }
                        } else {
                            emptyList()
                        }

                        when {
                            allCandidates.size > 1 -> {
                                // Mehrdeutige Rohzeile / EAN-Konflikt: Originale unverändert erhalten
                                matchedOriginal = null
                                isAmbiguousOrConflict = true
                            }
                            allCandidates.size == 1 -> {
                                val candidate = allCandidates.single()
                                val origBc = candidate.barcode?.trim()?.takeIf { it.isNotBlank() }
                                if (candidate !in remainingOriginals ||
                                    (origBc != null && prodBarcode != null && origBc != prodBarcode)
                                ) {
                                    matchedOriginal = null
                                    isAmbiguousOrConflict = true
                                } else {
                                    remainingOriginals.remove(candidate)
                                    matchedOriginal = candidate
                                    isAmbiguousOrConflict = false
                                }
                            }
                            else -> {
                                matchedOriginal = null
                                isAmbiguousOrConflict = false
                            }
                        }
                    }
                }

                if (isAmbiguousOrConflict) continue

                val origRawKey = matchedOriginal?.rawText?.lowercase(Locale.ROOT)?.trim()
                val origNameKey = matchedOriginal?.name?.lowercase(Locale.ROOT)?.trim()
                val directMatch = listOfNotNull(
                    learnedCorrections[rawLower],
                    origRawKey?.let { learnedCorrections[it] },
                    learnedCorrections[nameLower],
                    origNameKey?.let { learnedCorrections[it] },
                    productLexicon[rawLower],
                    productLexicon[nameLower],
                    marketMappings[rawLower],
                    marketMappings[nameLower],
                    marketMappings.entries.firstOrNull { (pat, _) ->
                        pat.length >= 4 && !KassenzettelParser.isBareBrandOnly(pat) &&
                            (rawLower.contains(pat) || ReceiptImportSanitizer.calculateSimilarity(rawLower, pat) >= 0.82)
                    }?.value
                ).firstOrNull { !KassenzettelParser.isBareBrandOnly(it) }

                val cleanedName = if (!directMatch.isNullOrBlank()) {
                    directMatch
                } else {
                    val expanded = expandTokensWithAbbreviations(
                        ReceiptImportSanitizer.cleanReceiptText(rawSource).ifBlank { prod.name },
                        abbreviations
                    )
                    val dictHit = ReceiptImportSanitizer.findBestMatch(expanded, minSimilarity = 0.80)?.name
                    ReceiptImportSanitizer.toTitleCase(dictHit ?: expanded).ifBlank { prod.name }
                }

                if (cleanedName.isBlank() ||
                    KassenzettelParser.isNonFoodOrGarbage(cleanedName.uppercase(Locale.ROOT)) ||
                    KassenzettelParser.isGarbageOcrFragment(cleanedName)
                ) {
                    continue
                }

                if (matchedOriginal != null) {
                    updatedByOriginalId[matchedOriginal.id] = matchedOriginal.copy(
                        id = matchedOriginal.id,
                        name = cleanedName,
                        price = prod.price,
                        quantity = prod.quantity,
                        barcode = matchedOriginal.barcode?.takeIf { it.isNotBlank() } ?: prod.barcode,
                        imageUrl = matchedOriginal.imageUrl?.takeIf { it.isNotBlank() } ?: prod.imageUrl,
                        rawText = matchedOriginal.rawText?.takeIf { it.isNotBlank() } ?: prod.rawText,
                        purchaseDate = effectiveDate,
                        expiryDays = matchedOriginal.expiryDays ?: prod.expiryDays ?: KassenzettelParser.estimateSmartExpiryDays(cleanedName)
                    )
                } else {
                    newParsedProducts.add(
                        prod.copy(
                            name = cleanedName,
                            purchaseDate = effectiveDate,
                            expiryDays = prod.expiryDays ?: KassenzettelParser.estimateSmartExpiryDays(cleanedName)
                        )
                    )
                }
            }

            val normalized = if (existingProducts.isNotEmpty() && sourceProducts !== existingProducts) {
                existingProducts.map { orig -> updatedByOriginalId[orig.id] ?: orig } + newParsedProducts
            } else if (sourceProducts === existingProducts) {
                existingProducts.mapNotNull { orig -> updatedByOriginalId[orig.id] }
            } else {
                newParsedProducts
            }

            val dedupedBase = KassenzettelParser.deduplicateCrossPageProducts(normalized, stitchResult.overlaps)

            // FIX: Bereits erkannte Bon-Summe und Rabatte niemals durch berechnete Artikel-Summe (calculatedTotal) oder 0,00 überschreiben.
            val preservedTotal = when {
                existingReceiptTotal > 0.0 -> existingReceiptTotal
                parsed != null && parsed.extractedReceiptTotal > 0.0 -> parsed.extractedReceiptTotal
                else -> 0.0
            }
            val preservedDeposit = if (parsed != null && parsed.sumDeposit != 0.0) parsed.sumDeposit else existingDepositSum
            val preservedDiscount = if (parsed != null && parsed.sumDiscounts > 0.0) parsed.sumDiscounts else existingDiscountSum

            // FIX: Bei deutlicher Überschreitung der echten Bon-Summe gezielt exakte name+price-Duplikate entfernen.
            val deduped = KassenzettelParser.reconcileDuplicatesAgainstTotal(
                products = dedupedBase,
                extractedReceiptTotal = preservedTotal,
                depositSum = preservedDeposit,
                discountSum = preservedDiscount
            )
            val improvedCount = countProductImprovements(existingProducts, deduped)

            return OfflineReanalysisResult(
                products = deduped,
                improvedCount = improvedCount,
                purchaseDate = effectiveDate,
                dateDetected = effectiveDateDetected,
                detectedTotal = preservedTotal,
                depositSum = preservedDeposit,
                discountSum = preservedDiscount,
                confirmedOverlaps = stitchResult.overlaps
            )
        }

        private fun expandTokensWithAbbreviations(text: String, abbreviations: Map<String, String>): String {
            if (abbreviations.isEmpty() || text.isBlank()) return text
            val lowerMap = abbreviations.entries.associate { it.key.lowercase(Locale.ROOT) to it.value }
            return text.split(Regex("""\s+""")).joinToString(" ") { token ->
                val cleanKey = token.trimEnd('.', ',', ';').lowercase(Locale.ROOT)
                lowerMap[cleanKey] ?: token
            }.trim()
        }

        private fun normalizeOverlapName(name: String): String {
            return ReceiptImportSanitizer.fixUmlautsAndEncoding(name)
                .lowercase(Locale.ROOT)
                .replace("ä", "ae")
                .replace("ö", "oe")
                .replace("ü", "ue")
                .replace("ß", "ss")
                .replace(Regex("""[^a-z0-9]+"""), " ")
                .trim()
        }

        // FIX: Überlappungs-Duplikat-Schutz für mehrseitige Scans (Seitengrenze n -> n+1, Fenster ~6 Artikel, Ähnlichkeit >= 0.85 & naher Preis).
        fun deduplicateOverlappingPages(pageProducts: List<List<Product>>): List<Product> {
            if (pageProducts.isEmpty()) return emptyList()
            if (pageProducts.size == 1) return pageProducts.first()

            val merged = mutableListOf<Product>()
            merged.addAll(pageProducts.first())

            for (pageIdx in 1 until pageProducts.size) {
                val currentPage = pageProducts[pageIdx]
                if (currentPage.isEmpty()) continue

                val prevWindowStart = (merged.size - OVERLAP_WINDOW_SIZE).coerceAtLeast(0)
                val prevWindowEnd = merged.size
                val matchedPrevIndices = mutableSetOf<Int>()

                for ((idxInPage, candidate) in currentPage.withIndex()) {
                    var duplicatePrevIdx: Int? = null
                    if (idxInPage < OVERLAP_WINDOW_SIZE && prevWindowStart < prevWindowEnd) {
                        val candNorm = normalizeOverlapName(candidate.name)
                        if (candNorm.isNotBlank()) {
                            var bestSim = 0.0
                            for (prevIdx in prevWindowStart until prevWindowEnd) {
                                if (prevIdx in matchedPrevIndices) continue
                                val prev = merged[prevIdx]
                                val prevNorm = normalizeOverlapName(prev.name)
                                if (prevNorm.isBlank()) continue
                                val sim = if (prevNorm == candNorm) {
                                    1.0
                                } else {
                                    ReceiptImportSanitizer.calculateSimilarity(prevNorm, candNorm)
                                }
                                val priceClose = if (prev.price > 0.0 && candidate.price > 0.0) {
                                    kotlin.math.abs(prev.price - candidate.price) <= OVERLAP_PRICE_TOLERANCE
                                } else {
                                    sim >= 0.92
                                }
                                if (sim >= OVERLAP_MIN_SIMILARITY && priceClose && sim > bestSim) {
                                    bestSim = sim
                                    duplicatePrevIdx = prevIdx
                                }
                            }
                        }
                    }

                    if (duplicatePrevIdx != null) {
                        matchedPrevIndices.add(duplicatePrevIdx)
                        val existing = merged[duplicatePrevIdx]
                        if (existing.boundingBox == null && candidate.boundingBox != null) {
                            merged[duplicatePrevIdx] = existing.copy(
                                boundingBox = candidate.boundingBox,
                                normalizedBox = existing.normalizedBox ?: candidate.normalizedBox,
                                normalizedY = existing.normalizedY ?: candidate.normalizedY
                            )
                        }
                    } else {
                        merged.add(candidate)
                    }
                }
            }
            return merged
        }
    }
}

