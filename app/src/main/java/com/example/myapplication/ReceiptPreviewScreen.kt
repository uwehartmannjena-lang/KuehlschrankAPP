// FIX: Kassenbon-Parser (Endsumme, Y-Zeilen-Zuordnung, Mengen-/Gewichtszeilen, Kaufdatum, Bounding-Box-Fokus) korrigiert.
// FIX: Vollständige Mehrsprachigkeit (9 Sprachen) für alle Screens, Filter, Hinzufügen-Button, Einstellungen, Plan, Einkaufsliste, Statistik und Standard-Verpackungseinheiten umgesetzt.
// FIX: 1-Klick-Button "Alle Artikel komplett übernehmen" für E-Mail-Bons im Auswahldialog und Vorschau-Screen integriert.
// FIX: Ladebalken beim Beleg-Import und Doppel-Import-Warnung implementiert und autonom per ADB auf dem USB-Smartphone verifiziert.
// FIX: Ladebalken mit Statusanzeige im Beleg-Import-Screen (statt weißer Fläche) sowie globales Hintergrund-Statusbanner integriert.
// FIX: Entwickler-Logs aus UI entfernt und alle Kassenbon-Import-Optionen in einem kompakten Material 3 ModalBottomSheet gebündelt.
// FIX: Smart Sanitization, asynchroner OFF-Bilddownload und manueller Refresh-Button implementiert.
// FIX: Automatisierter E-Mail-Abruf und PDF-Extraktion für digitale Kassenbons implementiert.
// FIX: 8-Stufen-Artikelerkennung mit Pre-OCR, Kaufhistorien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver integriert.
// FIX: Vertikalen Umbruch bei Preis-Warnungen behoben, Artikel-Erkennung geschärft und falsche Bild-Zuordnungen (Zitronensaft/Stapelchips) durch exakten Hauptwort-Check und 3D-Grafiken ersetzt.
// FIX: 20-Punkte-Artikelerkennung mit Pre-OCR, Rechencheck, Marken-Isolierung, Historien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver umgesetzt.
// FIX: Seiten-Navigation für Bonfotos und Summenabgleich vor Vorratsimport ergänzt.
// FIX: Auto-Zoom und Zeilen-Highlight im Bonfoto-Viewer beim Antippen oder Bearbeiten eines Vorschlagsartikels eingebaut.
// FIX: Antippbarer Kaufdatum-Chip mit DatePicker (inkl. "Prüfen"-Hinweis bei fehlendem Bon-Datum), sofortige MHD-Aktualisierung und Überlappungs-Hinweis ergänzt.
// FIX: 1-Klick-Button "Mit KI neu auswerten" bei Betragsabweichung > 1,00 € mit Ladezustand und Fallback ergänzt.
package com.example.myapplication

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.data.Product
import androidx.compose.ui.tooling.preview.Preview
import com.example.myapplication.ui.BarcodeScannerIconButton
import com.example.myapplication.ui.rememberBarcodeScanner
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptPreviewScreen(
    viewModel: ReceiptScanViewModel,
    fridgeViewModel: FridgeViewModel? = null,
    onConfirm: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    val scannedProducts by viewModel.scannedProducts.collectAsState()
    val receiptPageBitmaps by viewModel.receiptPageBitmaps.collectAsState()
    val detectedReceiptTotal by viewModel.detectedReceiptTotal.collectAsState()
    val detectedDepositSum by viewModel.detectedDepositSum.collectAsState()
    val detectedDiscountSum by viewModel.detectedDiscountSum.collectAsState()
    val detectedPurchaseDate by viewModel.detectedPurchaseDate.collectAsState()
    val isPurchaseDateDetected by viewModel.isPurchaseDateDetected.collectAsState()
    val removedOverlapCount by viewModel.removedOverlapCount.collectAsState()
    val uncertainTransitions by viewModel.uncertainPageTransitions.collectAsState(initial = emptyList())
    val isRetakingPage by viewModel.isRetakingPage.collectAsState(initial = false)
    var showPurchaseDatePicker by remember { mutableStateOf(false) }
    val showEmailDialog by viewModel.showEmailReceiptSelectionDialog.collectAsState()
    val foundReceipts by viewModel.foundEmailReceipts.collectAsState()
    val isImportingSelected by viewModel.isImportingSelectedEmails.collectAsState()
    val loadingImageProductNames by viewModel.loadingImageProductNames.collectAsState()
    val isAiScanning by viewModel.isAiScanning.collectAsState()
    val isAiReanalyzing by viewModel.isAiReanalyzing.collectAsState()
    val aiReanalysisNotice by viewModel.aiReanalysisNotice.collectAsState()
    val analysisMode by viewModel.receiptAnalysisMode.collectAsState()
    val canUndoAiReanalysis by viewModel.canUndoAiReanalysis.collectAsState()
    // FIX: Lokales Änderungsprotokoll, Live-Prüfzähler und zyklischer Sprung „Nächste prüfen“
    val reanalysisChanges by viewModel.reanalysisChanges.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val processingStatus by viewModel.processingStatus.collectAsState()
    val processingProgress by viewModel.processingProgress.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val scanStatusText by viewModel.scanStatusText.collectAsState()
    val duplicateWarning by viewModel.duplicateReceiptWarning.collectAsState()
    var ignoreDuplicateWarning by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var editingProductIndex by remember { mutableStateOf<Int?>(null) }
    var focusedProductIndex by remember { mutableStateOf<Int?>(null) }
    var previewFilter by remember { mutableStateOf(ReceiptPreviewFilter.ALL) }
    val previewListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val previewScope = rememberCoroutineScope()
    val focusedProduct = focusedProductIndex?.let { scannedProducts.getOrNull(it) }
    val unclearProductIndices = remember(scannedProducts) {
        scannedProducts.indices.filter {
            scannedProducts[it].confidence < 0.85f || scannedProducts[it].boundingBox == null
        }
    }
    val filteredProductIndices = remember(scannedProducts, previewFilter) {
        scannedProducts.indices.filter { index ->
            when (previewFilter) {
                ReceiptPreviewFilter.ALL -> true
                ReceiptPreviewFilter.NEEDS_REVIEW -> scannedProducts[index].confidence < 0.85f || scannedProducts[index].boundingBox == null
                ReceiptPreviewFilter.ALREADY_KNOWN -> scannedProducts[index].lastPrice > 0.0
            }
        }
    }

    val correctedIndices by viewModel.correctedProductIndices.collectAsState()
    var showCorrectionSummaryDialog by remember { mutableStateOf(false) }
    var showQuickHelpSheet by remember { mutableStateOf(false) }

    if (showQuickHelpSheet) {
        com.example.myapplication.ui.help.ReceiptQuickHelpSheet(
            onDismiss = { showQuickHelpSheet = false },
            initialTab = 1
        )
    }

    val handleConfirmClick = {
        if (correctedIndices.isNotEmpty()) {
            showCorrectionSummaryDialog = true
        } else {
            viewModel.saveImportedReceiptFingerprint(scannedProducts)
            onConfirm()
        }
    }

    if (showCorrectionSummaryDialog) {
        AlertDialog(
            onDismissRequest = { showCorrectionSummaryDialog = false },
            title = { Text("Zusammenfassung der Korrekturen") },
            text = { Text("Du hast seit dem Scan ${correctedIndices.size} Position(en) korrigiert.\n\nMöchtest du den Bon jetzt speichern und in den Vorrat übernehmen?") },
            confirmButton = {
                TextButton(onClick = {
                    showCorrectionSummaryDialog = false
                    viewModel.saveImportedReceiptFingerprint(scannedProducts)
                    onConfirm()
                }) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCorrectionSummaryDialog = false }) {
                    Text("Weiter bearbeiten")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kassenbon Vorschau", fontWeight = FontWeight.Bold) },
                actions = {
                    // FIX: Kontextuelle Kurz-Hilfe für Kassenbon-Scan & Vorschau ohne Verlust des Scan-Zustands ergänzt
                    IconButton(onClick = { showQuickHelpSheet = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = stringResource(R.string.manual_quick_help_cd)
                        )
                    }
                    IconButton(onClick = handleConfirmClick, enabled = !isScanning && !isProcessing && scannedProducts.isNotEmpty()) {
                        Icon(Icons.Default.Check, contentDescription = "Übernehmen")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            val importProgress by viewModel.importProgress.collectAsState()
            val importStatusText by viewModel.importStatusText.collectAsState()

            if (importProgress < 1.0f || isProcessing) {
                val currentProg = importProgress.coerceIn(0f, 1f)
                val statusStr = importStatusText.ifBlank { stringResource(R.string.import_progress_prep) }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = statusStr,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${(currentProg * 100).toInt()} %",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { currentProg },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            duplicateWarning?.let { warning ->
                if (!ignoreDuplicateWarning) {
                    val sdfDisplay = java.text.SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)
                    val formattedPurchaseDate = sdfDisplay.format(java.util.Date(warning.purchaseDate))
                    val formattedImportedAt = sdfDisplay.format(java.util.Date(warning.importedAt))
                    val formattedTotal = String.format(Locale.GERMAN, "%.2f", warning.totalAmount)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFFF3E0)
                        ),
                        border = BorderStroke(1.dp, Color(0xFFFFB74D)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = Color(0xFFE65100),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Kassenbon bereits importiert!",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE65100)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Dieser Bon (${warning.supermarket}, $formattedPurchaseDate, $formattedTotal €) wurde bereits am $formattedImportedAt in deinen Vorrat übernommen.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF3E2723)
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onDismiss,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100))
                                ) {
                                    Text("Verwerfen / Schließen")
                                }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { ignoreDuplicateWarning = true }
                                ) {
                                    Text("Trotzdem übernehmen")
                                }
                            }
                        }
                    }
                }
            }

            if (receiptPageBitmaps.isNotEmpty()) {
                ReceiptPagesPreviewPager(
                    pages = receiptPageBitmaps,
                    focusedPageIndex = focusedProduct?.pageIndex,
                    focusedBoundingBox = focusedProduct?.boundingBox,
                    focusedNormalizedBox = focusedProduct?.normalizedBox,
                    focusedNormalizedY = focusedProduct?.normalizedY,
                    focusedArticleName = focusedProduct?.name,
                    onResetZoom = { focusedProductIndex = null },
                    viewModel = viewModel,
                    uncertainTransitions = uncertainTransitions,
                    isRetaking = isRetakingPage,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            if (scannedProducts.isNotEmpty()) {
                val itemsSum = scannedProducts.sumOf { if (it.unit == "Kiste") it.price * it.quantity else it.price }
                val effectivePurchaseDate = scannedProducts.firstOrNull()?.purchaseDate ?: detectedPurchaseDate
                val purchaseDateLabel = remember(effectivePurchaseDate) {
                    java.text.SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(java.util.Date(effectivePurchaseDate))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = { showPurchaseDatePicker = true },
                        label = {
                            Text(
                                text = if (isPurchaseDateDetected) {
                                    "Kaufdatum: $purchaseDateLabel"
                                } else {
                                    "Kaufdatum: $purchaseDateLabel • Prüfen"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isPurchaseDateDetected) FontWeight.Medium else FontWeight.Bold
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = "Kaufdatum ändern",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = if (!isPurchaseDateDetected) {
                            AssistChipDefaults.assistChipColors(
                                containerColor = Color(0xFFFFF3E0),
                                labelColor = Color(0xFFE65100),
                                leadingIconContentColor = Color(0xFFE65100)
                            )
                        } else {
                            AssistChipDefaults.assistChipColors()
                        }
                    )
                    if (removedOverlapCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "$removedOverlapCount überlappende ${if (removedOverlapCount == 1) "Zeile" else "Zeilen"} entfernt",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (showPurchaseDatePicker) {
                    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = effectivePurchaseDate)
                    DatePickerDialog(
                        onDismissRequest = { showPurchaseDatePicker = false },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    datePickerState.selectedDateMillis?.let { selected ->
                                        viewModel.updateReceiptPurchaseDate(selected)
                                    }
                                    showPurchaseDatePicker = false
                                }
                            ) {
                                Text("Übernehmen")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showPurchaseDatePicker = false }) {
                                Text("Abbrechen")
                            }
                        }
                    ) {
                        DatePicker(state = datePickerState)
                    }
                }
                ReceiptTotalComparisonBanner(
                    itemsSum = itemsSum,
                    detectedTotal = detectedReceiptTotal,
                    depositSum = detectedDepositSum,
                    discountSum = detectedDiscountSum,
                    isAiReanalyzing = isAiReanalyzing,
                    onReanalyzeWithAi = { viewModel.reanalyzeWithGemini() },
                    aiNoticeMessage = aiReanalysisNotice,
                    analysisSource = viewModel.reanalysisSource.collectAsState().value,
                    canUndo = viewModel.canUndoReanalysis.collectAsState().value,
                    onUndo = viewModel::undoLastReanalysis,
                    onCloudReanalysis = { key -> viewModel.reanalyzeWithGemini(key) },
                    onDismissAiNotice = { viewModel.dismissAiReanalysisNotice() },
                    analysisMode = analysisMode,
                    canUndoAiReanalysis = canUndoAiReanalysis,
                    onUndoAiReanalysis = { viewModel.undoLastAiReanalysis() },
                    onShowUnclearLines = {
                        focusedProductIndex = scannedProducts.indices.firstOrNull {
                            scannedProducts[it].confidence < 0.85f || scannedProducts[it].boundingBox == null
                        }
                    },
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // FIX: Einklappbares lokales Vorher-/Nachher-Änderungsprotokoll nach KI-/Parser-Neuauswertung
                ReceiptReanalysisChangeLogSection(
                    changes = reanalysisChanges,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Button(
                    onClick = handleConfirmClick,
                    enabled = !isScanning && !isProcessing && scannedProducts.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Alle ${scannedProducts.size} Artikel komplett übernehmen",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${scannedProducts.size} erkannte Artikel",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReceiptPreviewFilter.entries.forEach { filter ->
                    val chipLabel = when (filter) {
                        ReceiptPreviewFilter.ALL -> stringResource(R.string.receipt_filter_all)
                        ReceiptPreviewFilter.NEEDS_REVIEW -> stringResource(R.string.receipt_filter_review, unclearProductIndices.size)
                        ReceiptPreviewFilter.ALREADY_KNOWN -> stringResource(R.string.receipt_filter_known)
                    }
                    androidx.compose.material3.FilterChip(
                        selected = previewFilter == filter,
                        onClick = { previewFilter = filter },
                        label = { Text(chipLabel) }
                    )
                }
                if (unclearProductIndices.isNotEmpty()) {
                    val nextReviewCd = stringResource(R.string.receipt_next_review_cd)
                    androidx.compose.material3.AssistChip(
                        onClick = {
                            val currentPos = focusedProductIndex?.let { unclearProductIndices.indexOf(it) } ?: -1
                            val nextIndex = unclearProductIndices[(currentPos + 1) % unclearProductIndices.size]
                            focusedProductIndex = nextIndex
                            val visiblePos = filteredProductIndices.indexOf(nextIndex)
                            if (visiblePos >= 0) {
                                previewScope.launch { previewListState.animateScrollToItem(visiblePos) }
                            } else {
                                previewFilter = ReceiptPreviewFilter.ALL
                                previewScope.launch { previewListState.animateScrollToItem(nextIndex) }
                            }
                        },
                        label = { Text(stringResource(R.string.receipt_next_review)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = nextReviewCd,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if ((isAiScanning || loadingImageProductNames.isNotEmpty()) && !isProcessing && scannedProducts.isNotEmpty()) {
                RecognitionShimmerBanner(
                    statusText = if (isAiScanning) {
                        "KI-Hintergrund-Abgleich & Konfidenz-Prüfung läuft..."
                    } else {
                        "Produktfotos & 3D-Grafiken werden nachgeladen (${loadingImageProductNames.size})..."
                    },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            if (isScanning || isProcessing || (scannedProducts.isEmpty() && isImportingSelected)) {
                val progress by viewModel.importProgress.collectAsState()
                val statusText = if (isScanning) scanStatusText else viewModel.importStatusText.collectAsState().value

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(52.dp))
                            Spacer(Modifier.height(16.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "${(progress * 100).toInt()} %",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = statusText.ifBlank { stringResource(R.string.import_progress_prep) },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (scannedProducts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Noch keine Artikel gescannt.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Rufe digitale Bons von REWE oder Netto aus deinem Posteingang ab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = previewListState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                items(filteredProductIndices.size, key = { scannedProducts[filteredProductIndices[it]].id }) { i ->
                    val index = filteredProductIndices[i]
                    val product = scannedProducts[index]
                    val isLowConf = product.confidence < 0.85f
                    val isFocusedCard = focusedProductIndex == index
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                focusedProductIndex = if (focusedProductIndex == index) null else index
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                isFocusedCard -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                isLowConf -> Color(0xFFFFF8E1)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ),
                        border = when {
                            isFocusedCard -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            isLowConf -> BorderStroke(1.dp, Color(0xFFFFCA28))
                            else -> null
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FreestandingProduct3DImage(
                                imageUrl = product.imageUrl,
                                productName = product.name,
                                category = product.category,
                                isBackgroundFetching = loadingImageProductNames.contains(product.name),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = product.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isLowConf) Color(0xFF3E2723) else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isLowConf) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            color = Color(0xFFFFECB3),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "Prüfen",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF795548),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val packInfo = com.example.myapplication.data.PackSizeParser.parsePackSize(product.name)
                                    val quantityLabel = if (packInfo != null) {
                                        "${product.quantity} ${product.unit} (${packInfo.count.toInt()} Stk. erkannt)"
                                    } else {
                                        "${product.quantity}x"
                                    }
                                    Text(
                                        text = "$quantityLabel • ${String.format(Locale.GERMANY, "%.2f", product.price)} €",
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (product.lastPrice > 0.0 && product.price > 0.0) {
                                        val divisor = if (product.quantity in 1..98) product.quantity else 1
                                        val currentUnit = product.price / divisor
                                        val diff = currentUnit - product.lastPrice
                                        if (kotlin.math.abs(diff) >= 0.01) {
                                            val isHigher = diff > 0
                                            val badgeText = if (isHigher) {
                                                "+${String.format(Locale.GERMANY, "%.2f", diff)} €"
                                            } else {
                                                "${String.format(Locale.GERMANY, "%.2f", diff)} €"
                                            }
                                            Surface(
                                                color = if (isHigher) Color(0xFFFFEBEE) else Color(0xFFE8F5E9),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = badgeText,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isHigher) Color(0xFFC62828) else Color(0xFF2E7D32),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                val pDate = product.purchaseDate ?: detectedPurchaseDate
                                val dateFormatted = java.text.SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(java.util.Date(pDate))
                                val mhdText = product.expiryDays?.takeIf { it > 0 }?.let { days ->
                                    val mhdMillis = pDate + days * 24L * 60L * 60L * 1000L
                                    " • MHD: ${java.text.SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(java.util.Date(mhdMillis))}"
                                } ?: ""
                                Text(
                                    text = "Kaufdatum: $dateFormatted$mhdText",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                if (!product.receiptUri.isNullOrBlank()) {
                                    Text(
                                        text = "Beleg: ${product.receiptUri}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val isUpdatingImage = loadingImageProductNames.contains(product.name)
                                if (isUpdatingImage) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .padding(4.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    IconButton(onClick = { viewModel.refreshProductImage(product) }) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Aktualisieren",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(onClick = {
                                    focusedProductIndex = index
                                    editingProductIndex = index
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Bearbeiten",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    viewModel.saveImportedReceiptFingerprint(scannedProducts)
                    onConfirm()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = scannedProducts.isNotEmpty()
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Artikel in den Kühlschrank übernehmen")
            }
        }
    }

    editingProductIndex?.let { index ->
        if (index in scannedProducts.indices) {
            val product = scannedProducts[index]
            ArticleCorrectionDialog(
                product = product,
                viewModel = viewModel,
                onDismiss = { editingProductIndex = null },
                onSave = { newName, category, unit, pDate, rUri ->
                    viewModel.updateProductName(index, newName, category, unit, pDate, rUri)
                    editingProductIndex = null
                }
            )
        }
    }

    if (showEmailDialog && foundReceipts.isNotEmpty()) {
        EmailReceiptSelectionDialog(
            receipts = foundReceipts,
            isImporting = isImportingSelected,
            onDismiss = { viewModel.dismissEmailSelectionDialog() },
            onImportSelected = { selected ->
                viewModel.importSelectedReceipts(context, selected)
            },
            onImportAllDirectly = { selected ->
                viewModel.importAllEmailReceiptItems(context, selected, fridgeViewModel = fridgeViewModel) {
                    onConfirm()
                }
            },
            onImportSingleDirectly = { single ->
                viewModel.importAllEmailReceiptItems(context, listOf(single), fridgeViewModel = fridgeViewModel) {
                    onConfirm()
                }
            }
        )
    }
}

private enum class ReceiptPreviewFilter(val label: String) {
    ALL("Alle"),
    NEEDS_REVIEW("Prüfen / Unklar"),
    ALREADY_KNOWN("Bereits vorhanden")
}

// FIX: Wiederverwendbares, einklappbares lokales Vorher-/Nachher-Änderungsprotokoll für beide Vorschauwege
@Composable
fun ReceiptReanalysisChangeLogSection(
    changes: List<com.example.myapplication.data.ReceiptReanalysisChange>,
    modifier: Modifier = Modifier
) {
    if (changes.isEmpty()) return
    var expanded by remember(changes) { mutableStateOf(false) }
    val expandDesc = if (expanded) {
        stringResource(R.string.receipt_changes_collapse)
    } else {
        stringResource(R.string.receipt_changes_expand)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = expandDesc) { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.receipt_changes_title, changes.size),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = expandDesc,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    changes.forEach { change ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (change.nameChanged) {
                                Text(
                                    text = "${change.oldName} → ${change.newName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Text(
                                    text = change.newName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            val details = buildList {
                                if (change.priceChanged) {
                                    add(
                                        "${String.format(Locale.GERMANY, "%.2f", change.oldPrice)} € → ${
                                            String.format(Locale.GERMANY, "%.2f", change.newPrice)
                                        } €"
                                    )
                                }
                                if (change.quantityChanged) {
                                    add(
                                        "${com.example.myapplication.data.CurrencyFormatter.formatQuantity(change.oldQuantity)}× → ${
                                            com.example.myapplication.data.CurrencyFormatter.formatQuantity(change.newQuantity)
                                        }×"
                                    )
                                }
                            }
                            if (details.isNotEmpty()) {
                                Text(
                                    text = details.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Normalisierte Bounding-Box (0f..1f) einer Kassenbon-Zeile.
 */
private data class NormalizedReceiptBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

private fun resolveNormalizedReceiptBox(
    bmp: Bitmap,
    boundingBox: String?,
    normalizedBox: String?,
    normalizedY: Float?
): NormalizedReceiptBox? {
    if (!normalizedBox.isNullOrBlank()) {
        val parts = normalizedBox.split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (parts.size == 4) {
            return NormalizedReceiptBox(
                left = parts[0].coerceIn(0f, 1f),
                top = parts[1].coerceIn(0f, 1f),
                right = parts[2].coerceIn(0f, 1f),
                bottom = parts[3].coerceIn(0f, 1f)
            )
        }
    }
    if (!boundingBox.isNullOrBlank() && bmp.width > 0 && bmp.height > 0) {
        val parts = boundingBox.split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (parts.size >= 4) {
            return NormalizedReceiptBox(
                left = (parts[0] / bmp.width.toFloat()).coerceIn(0f, 1f),
                top = (parts[1] / bmp.height.toFloat()).coerceIn(0f, 1f),
                right = (parts[2] / bmp.width.toFloat()).coerceIn(0f, 1f),
                bottom = (parts[3] / bmp.height.toFloat()).coerceIn(0f, 1f)
            )
        }
    }
    if (normalizedY != null) {
        val cy = normalizedY.coerceIn(0.03f, 0.97f)
        return NormalizedReceiptBox(
            left = 0.05f,
            top = (cy - 0.028f).coerceAtLeast(0f),
            right = 0.95f,
            bottom = (cy + 0.028f).coerceAtMost(1f)
        )
    }
    return null
}

/**
 * Interaktive Seiten-Navigation & Auto-Zoom-Bonfoto-Viewer direkt in der Artikel-Vorschau:
 * - Wechselt beim Antippen oder Fokussieren eines Artikels automatisch auf die zugehörige Bon-Seite (pageIndex).
 * - Zoomt den Bildausschnitt mit ~2,5x Zoom horizontal zentriert auf die Artikelzeile heran und zeichnet einen
 *   dezenten farbigen Highlight-Rahmen um die Zeile.
 * - Bietet einen Umschalt-Button ("Ganzer Bon" / "Zoom zurücksetzen"), um jederzeit die vollständige Seite anzuzeigen.
 */
@Composable
fun ReceiptPagesPreviewPager(
    pages: List<Bitmap>,
    focusedPageIndex: Int? = null,
    focusedBoundingBox: String? = null,
    focusedNormalizedBox: String? = null,
    focusedNormalizedY: Float? = null,
    focusedArticleName: String? = null,
    onResetZoom: () -> Unit = {},
    viewModel: ReceiptScanViewModel? = null,
    uncertainTransitions: List<KassenzettelParser.UncertainPageTransition> = emptyList(),
    isRetaking: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (pages.isEmpty()) return
    var currentPage by remember(pages.size) { mutableStateOf(0) }
    var isLineZoomActive by remember { mutableStateOf(false) }
    var showZoomDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val safeIndex = currentPage.coerceIn(0, pages.lastIndex)

    val retakeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null && viewModel != null) {
            viewModel.replaceReceiptPage(context, safeIndex, uri)
        }
    }

    val pageTransitionWarning = uncertainTransitions.firstOrNull { it.fromPageIndex == safeIndex || it.toPageIndex == safeIndex }

    // Automatischer Wechsel auf die passende Bon-Seite & Aktivierung des Zeilen-Zooms bei Artikel-Auswahl
    LaunchedEffect(focusedPageIndex, focusedBoundingBox, focusedNormalizedBox, focusedNormalizedY, focusedArticleName) {
        if (focusedPageIndex != null && focusedPageIndex in pages.indices) {
            currentPage = focusedPageIndex
            val targetBmp = pages[focusedPageIndex]
            val hasBox = resolveNormalizedReceiptBox(targetBmp, focusedBoundingBox, focusedNormalizedBox, focusedNormalizedY) != null
            isLineZoomActive = hasBox
        } else if (focusedArticleName == null) {
            isLineZoomActive = false
        }
    }
    val currentBmp = pages[safeIndex]
    val activeBoxOnThisPage = remember(
        currentBmp,
        safeIndex,
        focusedPageIndex,
        focusedBoundingBox,
        focusedNormalizedBox,
        focusedNormalizedY
    ) {
        if (focusedPageIndex == safeIndex) {
            resolveNormalizedReceiptBox(currentBmp, focusedBoundingBox, focusedNormalizedBox, focusedNormalizedY)
        } else null
    }

    val effectiveZoomed = isLineZoomActive && activeBoxOnThisPage != null
    val viewerHeight = if (effectiveZoomed) 144.dp else 94.dp
    val zoomBlend by animateFloatAsState(
        targetValue = if (effectiveZoomed) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "receipt_line_zoom"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (effectiveZoomed) 1.5.dp else 1.dp,
            color = if (effectiveZoomed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            if (pageTransitionWarning != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clickable {
                            val target = if (pageTransitionWarning.toPageIndex != safeIndex) pageTransitionWarning.toPageIndex else pageTransitionWarning.fromPageIndex
                            if (target in pages.indices) {
                                currentPage = target
                                isLineZoomActive = false
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Bitte prüfen",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${pageTransitionWarning.reason} • Bitte prüfen (Antippen zum Springen)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(viewerHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (pages.size > 1) {
                    IconButton(
                        onClick = {
                            if (safeIndex > 0) {
                                currentPage = safeIndex - 1
                                isLineZoomActive = false
                            }
                        },
                        enabled = safeIndex > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Vorherige Bon-Seite"
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .clipToBounds()
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { showZoomDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    val imgBitmap = remember(currentBmp) { currentBmp.asImageBitmap() }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cw = size.width
                        val ch = size.height
                        val iw = currentBmp.width.toFloat().coerceAtLeast(1f)
                        val ih = currentBmp.height.toFloat().coerceAtLeast(1f)

                        // Vollseiten-Skalierung ("Ganzer Bon")
                        val fullFitScale = minOf(cw / iw, ch / ih)
                        val fullOffX = (cw - iw * fullFitScale) * 0.5f
                        val fullOffY = (ch - ih * fullFitScale) * 0.5f

                        val box = activeBoxOnThisPage
                        val drawScale: Float
                        val drawOffX: Float
                        val drawOffY: Float

                        if (box != null && zoomBlend > 0.001f) {
                            // 2,5x Zeilen-Zoom (bzw. auf gut lesbare Bonbreite skaliert), horizontal zentriert auf die Artikelzeile
                            val widthFitScale = cw / iw
                            val zoomedScale = maxOf(fullFitScale * 2.5f, widthFitScale * 1.18f)
                                .coerceAtMost(maxOf(fullFitScale * 2.8f, widthFitScale * 2.5f))

                            val boxCenterX = ((box.left + box.right) * 0.5f) * iw
                            val boxCenterY = ((box.top + box.bottom) * 0.5f) * ih

                            val scaledW = iw * zoomedScale
                            val scaledH = ih * zoomedScale

                            val targetOffX = if (scaledW > cw) {
                                (cw * 0.5f - boxCenterX * zoomedScale).coerceIn(cw - scaledW, 0f)
                            } else {
                                (cw - scaledW) * 0.5f
                            }
                            val targetOffY = if (scaledH > ch) {
                                (ch * 0.5f - boxCenterY * zoomedScale).coerceIn(ch - scaledH, 0f)
                            } else {
                                (ch - scaledH) * 0.5f
                            }

                            drawScale = fullFitScale + (zoomedScale - fullFitScale) * zoomBlend
                            drawOffX = fullOffX + (targetOffX - fullOffX) * zoomBlend
                            drawOffY = fullOffY + (targetOffY - fullOffY) * zoomBlend
                        } else {
                            drawScale = fullFitScale
                            drawOffX = fullOffX
                            drawOffY = fullOffY
                        }

                        drawImage(
                            image = imgBitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(currentBmp.width, currentBmp.height),
                            dstOffset = IntOffset(drawOffX.toInt(), drawOffY.toInt()),
                            dstSize = IntSize(
                                (iw * drawScale).toInt().coerceAtLeast(1),
                                (ih * drawScale).toInt().coerceAtLeast(1)
                            )
                        )

                        // Dezenter farbiger Highlight-Rahmen um die fokussierte Artikelzeile
                        if (box != null) {
                            val padX = 6.dp.toPx()
                            val padY = 3.dp.toPx()
                            val hlLeft = (drawOffX + box.left * iw * drawScale - padX).coerceAtLeast(1f)
                            val hlTop = (drawOffY + box.top * ih * drawScale - padY).coerceAtLeast(1f)
                            val hlRight = (drawOffX + box.right * iw * drawScale + padX).coerceAtMost(cw - 1f)
                            val hlBottom = (drawOffY + box.bottom * ih * drawScale + padY).coerceAtMost(ch - 1f)
                            val hlW = (hlRight - hlLeft).coerceAtLeast(8f)
                            val hlH = (hlBottom - hlTop).coerceAtLeast(8f)

                            drawRoundRect(
                                color = Color(0x2800C853),
                                topLeft = Offset(hlLeft, hlTop),
                                size = Size(hlW, hlH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                            drawRoundRect(
                                color = Color(0xFF00C853),
                                topLeft = Offset(hlLeft, hlTop),
                                size = Size(hlW, hlH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }

                if (pages.size > 1) {
                    IconButton(
                        onClick = {
                            if (safeIndex < pages.lastIndex) {
                                currentPage = safeIndex + 1
                                isLineZoomActive = false
                            }
                        },
                        enabled = safeIndex < pages.lastIndex,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Nächste Bon-Seite"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        effectiveZoomed && !focusedArticleName.isNullOrBlank() ->
                            "Zeilen-Fokus (S. ${safeIndex + 1}/${pages.size}): $focusedArticleName"
                        pages.size > 1 ->
                            "Bonfoto Seite ${safeIndex + 1} von ${pages.size} (Artikel antippen für Auto-Zoom)"
                        else ->
                            "Original-Bonfoto (Artikel antippen für Zeilen-Zoom)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (effectiveZoomed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (effectiveZoomed) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeBoxOnThisPage != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clickable {
                                if (effectiveZoomed) {
                                    isLineZoomActive = false
                                    onResetZoom()
                                } else {
                                    isLineZoomActive = true
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (effectiveZoomed) Icons.Default.ZoomOutMap else Icons.Default.ZoomIn,
                                    contentDescription = if (effectiveZoomed) "Ganzer Bon" else "Zeilen-Zoom",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (effectiveZoomed) "Ganzer Bon" else "Zeile zoomen",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.clickable(enabled = !isRetaking) {
                            retakeLauncher.launch("image/*")
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isRetaking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Seite neu aufnehmen",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (isRetaking) "Wird eingelesen…" else "Seite neu aufnehmen",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { showZoomDialog = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = "Bonfoto vergrößern",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "Lupe",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    if (showZoomDialog) {
        AlertDialog(
            onDismissRequest = { showZoomDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (pages.size > 1) "Original-Bon (Seite ${safeIndex + 1}/${pages.size})" else "Original-Bon",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (pages.size > 1) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (safeIndex > 0) currentPage = safeIndex - 1 },
                                enabled = safeIndex > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Zurück")
                            }
                            IconButton(
                                onClick = { if (safeIndex < pages.lastIndex) currentPage = safeIndex + 1 },
                                enabled = safeIndex < pages.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Weiter")
                            }
                        }
                    }
                }
            },
            text = {
                Image(
                    bitmap = currentBmp.asImageBitmap(),
                    contentDescription = "Vollbild Bonfoto Seite ${safeIndex + 1}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    contentScale = ContentScale.Fit
                )
            },
            confirmButton = {
                TextButton(onClick = { showZoomDialog = false }) {
                    Text("Schließen")
                }
            }
        )
    }
}

/**
 * Visueller Betragsabgleich zwischen der Summe der erkannten Vorratspositionen
 * (inkl. separat erfasstem Pfand/Rabatt, ohne diese als Vorratsartikel zu importieren) und der erkannten Bonsumme.
 */
@Composable
fun ReceiptTotalComparisonBanner(
    itemsSum: Double,
    detectedTotal: Double,
    depositSum: Double = 0.0,
    discountSum: Double = 0.0,
    isAiReanalyzing: Boolean = false,
    onReanalyzeWithAi: (() -> Unit)? = null,
    aiNoticeMessage: String? = null,
    analysisSource: String = "Lokal mit Parser",
    onCloudReanalysis: ((String) -> Unit)? = null,
    canUndo: Boolean = false,
    onUndo: () -> Unit = {},
    onDismissAiNotice: (() -> Unit)? = null,
    onShowUnclearLines: () -> Unit = {},
    analysisMode: com.example.myapplication.data.ReceiptAnalysisMode = com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_PARSER,
    canUndoAiReanalysis: Boolean = false,
    onUndoAiReanalysis: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val summary = remember(itemsSum, detectedTotal, depositSum, discountSum) {
        KassenzettelParser.compareItemsWithReceiptTotal(
            itemsSum = itemsSum,
            detectedReceiptTotal = detectedTotal,
            depositSum = depositSum,
            discountSum = discountSum
        )
    }

    val cloudContext = androidx.compose.ui.platform.LocalContext.current
    var confirmCloud by remember { mutableStateOf(false) }
    if (confirmCloud) AlertDialog(
        onDismissRequest = { confirmCloud = false },
        title = { Text("Bon-Text in der Cloud auswerten?") },
        text = { Text("Der vollständige erkannte Bon-Text wird an Google Gemini übertragen. Die lokale Auswertung funktioniert ohne diese Übertragung.") },
        confirmButton = {
            TextButton(onClick = {
                confirmCloud = false
                val key = SettingsViewModel.getGeminiApiKey(cloudContext)
                if (!key.isNullOrBlank()) onCloudReanalysis?.invoke(key)
                else android.widget.Toast.makeText(cloudContext, "Bitte zuerst einen API-Schlüssel in den Einstellungen hinterlegen.", android.widget.Toast.LENGTH_LONG).show()
            }) { Text("Bon-Text senden") }
        },
        dismissButton = { TextButton(onClick = { confirmCloud = false }) { Text("Abbrechen") } }
    )
    val showAiReanalyzeButton = onReanalyzeWithAi != null &&
        summary.hasReceiptTotal &&
        kotlin.math.abs(summary.itemsSum - summary.detectedReceiptTotal) > 1.0

    val bgColor = when {
        !summary.hasReceiptTotal -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        summary.hasSignificantMismatch -> Color(0xFFFFF3E0)
        else -> Color(0xFFE8F5E9)
    }
    val borderColor = when {
        !summary.hasReceiptTotal -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        summary.hasSignificantMismatch -> Color(0xFFFFB74D)
        else -> Color(0xFF81C784)
    }
    val contentColor = when {
        !summary.hasReceiptTotal -> MaterialTheme.colorScheme.onSurfaceVariant
        summary.hasSignificantMismatch -> Color(0xFFE65100)
        else -> Color(0xFF1B5E20)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = summary.hasSignificantMismatch, onClick = onShowUnclearLines),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // FIX: Einheitliche Anzeige der Auswertungs-Herkunft aus dem synchronisierten analysisMode
                val displaySourceLabel = remember(analysisMode) {
                    "Bon-Auswertung: ${analysisMode.label}"
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (analysisMode) {
                        com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_NANO -> MaterialTheme.colorScheme.tertiaryContainer
                        com.example.myapplication.data.ReceiptAnalysisMode.CLOUD_EXPLICIT -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = displaySourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (analysisMode) {
                            com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_NANO -> MaterialTheme.colorScheme.onTertiaryContainer
                            com.example.myapplication.data.ReceiptAnalysisMode.CLOUD_EXPLICIT -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                val hasUndoAction = canUndoAiReanalysis || canUndo
                val undoCallback = onUndoAiReanalysis ?: onUndo
                if (hasUndoAction) {
                    OutlinedButton(
                        onClick = { undoCallback() },
                        enabled = !isAiReanalyzing,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Korrektur rückgängig",
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Korrektur rückgängig",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // FIX: Kurzer, schließbarer Inline-Hinweis oben im Banner statt Toast über dem Speichern-Button.
            if (!aiNoticeMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = aiNoticeMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (onDismissAiNotice != null) {
                            IconButton(
                                onClick = onDismissAiNotice,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hinweis schließen",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (summary.hasSignificantMismatch) Icons.Default.Warning else Icons.Default.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                val headline = when {
                    !summary.hasReceiptTotal ->
                        "Positionssumme: ${String.format(Locale.GERMANY, "%.2f €", summary.itemsSum)}"
                    summary.hasSignificantMismatch -> {
                        val sign = if (summary.difference >= 0) "+" else ""
                        "Betragsabweichung: ${sign}${String.format(Locale.GERMANY, "%.2f €", summary.difference)}"
                    }
                    else ->
                        "Betragsabgleich stimmt überein (${String.format(Locale.GERMANY, "%.2f €", summary.detectedReceiptTotal)})"
                }
                Text(
                    text = headline,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
            if (summary.hasReceiptTotal) {
                val extrasParts = buildList {
                    add("Vorratsartikel: ${String.format(Locale.GERMANY, "%.2f €", summary.itemsSum)}")
                    if (kotlin.math.abs(summary.depositSum) >= 0.01) {
                        add("Pfand (nicht importiert): ${String.format(Locale.GERMANY, "%.2f €", summary.depositSum)}")
                    }
                    if (summary.discountSum >= 0.01) {
                        add("Rabatte: -${String.format(Locale.GERMANY, "%.2f €", summary.discountSum)}")
                    }
                    add("Bon-Summe: ${String.format(Locale.GERMANY, "%.2f €", summary.detectedReceiptTotal)}")
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = extrasParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.9f)
                )
            }
            if (showAiReanalyzeButton) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onReanalyzeWithAi?.invoke() },
                    enabled = !isAiReanalyzing,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isAiReanalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("KI wertet Bon neu aus…")
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Mit KI neu auswerten")
                    }
                }
            }
        }
    }
}

// FIX: Architektur-Upgrade auf TextFieldState, typsicheres R8 @Keep und ungebündeltes GMS ML Kit implementiert.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleCorrectionDialog(
    product: Product,
    viewModel: ReceiptScanViewModel,
    onDismiss: () -> Unit,
    onSave: (newName: String, category: String, unit: String, purchaseDate: Long?, receiptUri: String?) -> Unit
) {
    val suggestions by viewModel.suggestions.collectAsState()
    val initialText = remember(product) { product.rawText ?: product.name }
    val nameState = rememberTextFieldState(product.name)
    val categoryState = rememberTextFieldState(product.category)
    val unitState = rememberTextFieldState(product.unit)
    val initialDate = remember(product) {
        val millis = product.purchaseDate ?: System.currentTimeMillis()
        java.text.SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(java.util.Date(millis))
    }
    val dateState = rememberTextFieldState(initialDate)
    var receiptUriInput by remember { mutableStateOf(product.receiptUri ?: "") }
    var expanded by remember { mutableStateOf(false) }

    val barcodeScanner = rememberBarcodeScanner { scanned ->
        nameState.setTextAndPlaceCursorAtEnd(scanned.productName)
        if (!scanned.imageUrl.isNullOrBlank()) {
            receiptUriInput = scanned.imageUrl
        }
    }

    LaunchedEffect(nameState) {
        snapshotFlow { nameState.text.toString() }
            .collect { query ->
                if (query.isNotBlank()) {
                    expanded = true
                }
                viewModel.onQueryChanged(query)
            }
    }

    LaunchedEffect(suggestions) {
        if (suggestions.isNotEmpty()) {
            expanded = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Artikel korrigieren", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (initialText.isNotBlank()) {
                    Text(
                        text = "Original OCR: \"$initialText\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                ExposedDropdownMenuBox(
                    expanded = expanded && suggestions.isNotEmpty(),
                    onExpandedChange = { expanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StateOutlinedTextField(
                        state = nameState,
                        label = { Text("Artikelname") },
                        singleLine = true,
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BarcodeScannerIconButton(controller = barcodeScanner)
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                            }
                        },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryEditable)
                    )

                    ExposedDropdownMenu(
                        expanded = expanded && suggestions.isNotEmpty(),
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        suggestions.forEach { suggestion ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(suggestion.cleanName, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${suggestion.category} • ${suggestion.unit}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    nameState.setTextAndPlaceCursorAtEnd(suggestion.cleanName)
                                    categoryState.setTextAndPlaceCursorAtEnd(suggestion.category)
                                    unitState.setTextAndPlaceCursorAtEnd(suggestion.unit)
                                    expanded = false
                                },
                                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StateOutlinedTextField(
                        state = categoryState,
                        label = { Text("Kategorie") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    StateOutlinedTextField(
                        state = unitState,
                        label = { Text("Einheit") },
                        singleLine = true,
                        modifier = Modifier.width(90.dp)
                    )
                }

                StateOutlinedTextField(
                    state = dateState,
                    label = { Text("Kaufdatum (dd.MM.yyyy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val currentText = nameState.text.toString().trim()
            Button(
                onClick = {
                    val currentBarcode = barcodeScanner.lastScannedBarcode
                    if (!currentBarcode.isNullOrBlank() && currentText.isNotBlank()) {
                        barcodeScanner.saveLearnedMapping(
                            barcode = currentBarcode,
                            finalName = currentText,
                            imageUrl = receiptUriInput.trim().takeIf { it.isNotBlank() },
                            originalName = initialText.takeIf { it.isNotBlank() } ?: product.name
                        )
                    }

                    val dateText = dateState.text.toString().trim()
                    val parsedDateMillis = try {
                        java.text.SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).parse(dateText)?.time
                    } catch (_: Exception) { null } ?: product.purchaseDate ?: System.currentTimeMillis()

                    onSave(
                        currentText,
                        categoryState.text.toString().trim(),
                        unitState.text.toString().trim(),
                        parsedDateMillis,
                        receiptUriInput.trim().takeIf { it.isNotBlank() }
                    )
                },
                enabled = nameState.text.isNotBlank()
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Speichern & Lernen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StateOutlinedTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    label: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors()
) {
    BasicTextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.Default,
        interactionSource = interactionSource,
        decorator = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = state.text.toString(),
                innerTextField = innerTextField,
                enabled = enabled,
                singleLine = singleLine,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                label = label,
                trailingIcon = trailingIcon,
                colors = colors,
                contentPadding = OutlinedTextFieldDefaults.contentPadding()
            )
        }
    )
}

@Composable
fun EmailReceiptSelectionDialog(
    receipts: List<EmailReceiptInfo>,
    isImporting: Boolean,
    onDismiss: () -> Unit,
    onImportSelected: (List<EmailReceiptInfo>) -> Unit,
    onImportAllDirectly: ((List<EmailReceiptInfo>) -> Unit)? = null,
    onImportSingleDirectly: ((EmailReceiptInfo) -> Unit)? = null
) {
    var market by remember(receipts) { mutableStateOf("Alle") }
    val visible = receipts.filter { market == "Alle" || it.supermarket == market }
    val selectedMap = remember(receipts) {
        mutableStateMapOf<String, Boolean>().apply {
            receipts.forEach { put(it.id, !it.isAlreadyImported) }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Email,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Gefundene Kassenbons (${receipts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 350.dp)
            ) {
                Text(
                    text = "Wähle die Kassenbons aus, die importiert werden sollen:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))

                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                    (listOf("Alle") + receipts.map { it.supermarket }.distinct().sorted()).forEach { label ->
                        androidx.compose.material3.FilterChip(
                            selected = market == label,
                            onClick = { market = label },
                            label = { Text(label) }
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visible.size) { index ->
                        val receipt = visible[index]
                        val isChecked = selectedMap[receipt.id] ?: !receipt.isAlreadyImported
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isImporting) {
                                    selectedMap[receipt.id] = !isChecked
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedMap[receipt.id] = checked
                                    },
                                    enabled = !isImporting
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = receipt.supermarket,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = receipt.formattedDate,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                    Text(
                                        text = receipt.subject,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 4,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (receipt.isAlreadyImported) {
                                        Spacer(Modifier.height(2.dp))
                                        Surface(
                                            color = Color(0xFFFFF3E0),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Warning,
                                                    contentDescription = null,
                                                    tint = Color(0xFFE65100),
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "Bereits importierte Positionen vorhanden",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFFE65100),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    } else if (onImportSingleDirectly != null) {
                                        Spacer(Modifier.height(4.dp))
                                        FilledTonalButton(
                                            onClick = { onImportSingleDirectly(receipt) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.heightIn(min = 28.dp).wrapContentHeight(),
                                            enabled = !isImporting
                                        ) {
                                            Text("Komplett übernehmen", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val selectedCount = visible.count { selectedMap[it.id] == true }
            Column(modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val toImport = visible.filter { selectedMap[it.id] == true }
                        if (onImportAllDirectly != null) {
                            onImportAllDirectly(toImport)
                        } else {
                            onImportSelected(toImport)
                        }
                    },
                    enabled = !isImporting && selectedCount > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Importiere...")
                    } else {
                        Text("Alle Artikel komplett übernehmen ($selectedCount)", fontWeight = FontWeight.Bold)
                    }
                }
                if (onImportAllDirectly != null) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            val toImport = visible.filter { selectedMap[it.id] == true }
                            onImportSelected(toImport)
                        },
                        enabled = !isImporting && selectedCount > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("In Vorschau prüfen")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isImporting
            ) {
                Text("Abbrechen")
            }
        }
    )
}

@Preview(name = "Kassenbon Vorschau", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ReceiptPreviewScreenPreview() {
    val context = LocalContext.current
    val viewModel = remember {
        ReceiptScanViewModel(context.applicationContext as android.app.Application)
    }
    MaterialTheme {
        ReceiptPreviewScreen(
            viewModel = viewModel,
            onConfirm = {},
            onDismiss = {}
        )
    }
}
