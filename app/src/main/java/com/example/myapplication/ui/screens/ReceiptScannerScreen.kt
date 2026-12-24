// FIX: ReceiptScannerScreen mit Scaffold, TopAppBar, Zurück-Button, WindowInsets, automatischem E-Mail-Postfach-Abruf und Status-/Fehleranzeige ausgestattet.
// FIX: Entwickler-Logs aus UI entfernt und alle Kassenbon-Import-Optionen in einem kompakten Material 3 ModalBottomSheet gebündelt.
// FIX: CameraX Pipeline optimiert und speicherschonend an On-Device KI (Gemini Nano) angebunden.
// FIX: E-Mail-Postfach-Scan und PDF-Extraktion für automatisierte Kassenbon-Übernahme implementiert.
// FIX: ML Kit Decisions API als lokaler Schärfe-Check vor dem Kassenbon-Scan integriert
package com.example.myapplication.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.CameraHelper
import com.example.myapplication.DocumentHelper
import com.example.myapplication.FolderObserverWorker
import com.example.myapplication.KassenzettelParser
import com.example.myapplication.PdfReceiptHelper
import com.example.myapplication.ReceiptImportSanitizer
import com.example.myapplication.ReceiptScannerViewModel
import com.example.myapplication.EmailReceiptSelectionDialog
import androidx.activity.result.IntentSenderRequest
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MlKitHelper
import com.example.myapplication.ui.BarcodeScannerIconButton
import com.example.myapplication.ui.rememberBarcodeScanner
import com.example.myapplication.data.Product
import com.example.myapplication.data.UnconfirmedReceiptItem
import com.example.myapplication.data.UnconfirmedReceiptsRepository
import com.example.myapplication.data.UserLearnedCorrection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScannerScreen(
    viewModel: ReceiptScannerViewModel = viewModel(),
    autoFetchEmails: Boolean = false,
    onScanFinished: (List<Product>) -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isProcessing by remember { mutableStateOf(false) }
    var detectedProducts by remember { mutableStateOf<List<Product>>(emptyList()) }
    val itemsToConfirm by viewModel.itemsToConfirm.collectAsState()
    val isFetchingEmails by viewModel.isFetchingEmails.collectAsState()
    val emailStatusMessage by viewModel.emailStatusMessage.collectAsState()
    val emailErrorMessage by viewModel.emailErrorMessage.collectAsState()
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showImportBottomSheet by remember { mutableStateOf(false) }

    var sharpnessHint by remember { mutableStateOf<String?>(null) }
    var sharpnessConfidence by remember { mutableStateOf<Float?>(null) }
    var isFetchingEmailReceipts by remember { mutableStateOf(false) }
    var isImportingEmails by remember { mutableStateOf(false) }

    val showEmailDialog by viewModel.showEmailReceiptSelectionDialog.collectAsState()
    val foundReceipts by viewModel.foundEmailReceipts.collectAsState()
    val isImportingSelected by viewModel.isImportingSelectedEmails.collectAsState()

    LaunchedEffect(autoFetchEmails) {
        if (autoFetchEmails) {
            viewModel.searchEmailReceipts(context)
        }
    }

    if (showEmailDialog && foundReceipts.isNotEmpty()) {
        EmailReceiptSelectionDialog(
            receipts = foundReceipts,
            isImporting = isImportingSelected,
            onDismiss = {
                viewModel.dismissEmailSelectionDialog()
            },
            onImportSelected = { selected: List<com.example.myapplication.EmailReceiptInfo> ->
                viewModel.importSelectedReceipts(context, selected) { count ->
                    if (count > 0) {
                        onScanFinished(emptyList())
                    }
                }
            },
            onImportAllDirectly = { selected: List<com.example.myapplication.EmailReceiptInfo> ->
                viewModel.importAllEmailReceiptItems(context, selected, fridgeViewModel = null) { count ->
                    if (count > 0) {
                        onScanFinished(emptyList())
                    }
                }
            }
        )
    }

    val docScannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }
    val docScanner = remember { GmsDocumentScanning.getClient(docScannerOptions) }

    val docScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pages = scanResult?.pages ?: emptyList()
            if (pages.isNotEmpty()) {
                isProcessing = true
                scope.launch {
                    val allProducts = mutableListOf<Product>()
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    for (page in pages) {
                        try {
                            val uri = page.imageUri
                            val image = InputImage.fromFilePath(context, uri)
                            val visionText = recognizer.process(image).await()
                            val db = AppDatabase.getDatabase(context)
                            val corrections = db.fridgeItemDao().getAllLearningDataSync().associate {
                                it.rawName to it.correctedName
                            }
                            val products = KassenzettelParser.parseReceipt(visionText, corrections)
                            allProducts.addAll(products)
                        } catch (e: Exception) {
                            Log.e("ReceiptScannerScreen", "Fehler bei GmsDocumentScanning OCR", e)
                        }
                    }
                    if (allProducts.isNotEmpty()) {
                        detectedProducts = allProducts
                        onScanFinished(allProducts)
                        Toast.makeText(context, "${allProducts.size} Artikel erkannt", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Keine Produkte im Bild erkannt", Toast.LENGTH_SHORT).show()
                    }
                    isProcessing = false
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success) {
            val uri = tempCameraUri
            if (uri != null) {
                isProcessing = true
                sharpnessHint = null
                sharpnessConfidence = null
                scope.launch {
                    val sharpnessDecision = MlKitHelper.checkReceiptSharpness(context, uri)
                    if (sharpnessDecision.usedDecisionsApi && !sharpnessDecision.isSharpAndReadable) {
                        val hintText = sharpnessDecision.hint ?: MlKitHelper.BLURRY_RECEIPT_HINT
                        sharpnessHint = hintText
                        sharpnessConfidence = sharpnessDecision.confidence
                        Toast.makeText(context, hintText, Toast.LENGTH_SHORT).show()
                        isProcessing = false
                        return@launch
                    }

                    val products = withContext(Dispatchers.IO) {
                        try {
                            val decoded = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
                            if (decoded != null) {
                                com.example.myapplication.data.ReceiptScannerService.recognizeAndParseBitmap(decoded)
                            } else {
                                val image = InputImage.fromFilePath(context, uri)
                                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                val visionText = recognizer.process(image).await()
                                KassenzettelParser.parseReceipt(visionText)
                            }
                        } catch (e: Exception) {
                            Log.e("ReceiptScannerScreen", "Fehler beim Lesen des Kamerabildes", e)
                            emptyList<Product>()
                        }
                    }
                    if (products.isNotEmpty()) {
                        detectedProducts = products
                        onScanFinished(products)
                        Toast.makeText(context, "${products.size} Artikel erkannt", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Keine Produkte im Bild erkannt", Toast.LENGTH_SHORT).show()
                    }
                    isProcessing = false
                }
            }
        }
    }

    val fileOrMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessing = true
            scope.launch {
                val mimeType = context.contentResolver.getType(uri) ?: ""
                val isPdf = mimeType.equals("application/pdf", ignoreCase = true) || uri.toString().endsWith(".pdf", ignoreCase = true)

                if (isPdf) {
                    val tempFile = DocumentHelper.copyUriToTempFile(context, uri)
                    if (tempFile != null) {
                        try {
                            val (products, _) = withContext(Dispatchers.IO) {
                                PdfReceiptHelper.processPdf(context, tempFile)
                            }
                            if (products.isNotEmpty()) {
                                detectedProducts = products
                                onScanFinished(products)
                                Toast.makeText(context, "${products.size} Artikel eingelesen", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Keine Produkte im PDF erkannt", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            try {
                                if (tempFile.exists()) tempFile.delete()
                            } catch (_: Exception) {}
                        }
                    } else {
                        Toast.makeText(context, "PDF konnte nicht geöffnet werden", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val products = withContext(Dispatchers.IO) {
                        try {
                            val decoded = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
                            if (decoded != null) {
                                com.example.myapplication.data.ReceiptScannerService.recognizeAndParseBitmap(decoded)
                            } else {
                                val image = InputImage.fromFilePath(context, uri)
                                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                val visionText = recognizer.process(image).await()
                                KassenzettelParser.parseReceipt(visionText)
                            }
                        } catch (e: Exception) {
                            Log.e("ReceiptScannerScreen", "Fehler beim Lesen des Bildes", e)
                            emptyList<Product>()
                        }
                    }
                    if (products.isNotEmpty()) {
                        detectedProducts = products
                        onScanFinished(products)
                        Toast.makeText(context, "${products.size} Artikel erkannt", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Keine Produkte im Bild erkannt", Toast.LENGTH_SHORT).show()
                    }
                }
                isProcessing = false
            }
        }
    }

    if (showImportBottomSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showImportBottomSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Beleg hinzufügen / importieren",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Wähle die gewünschte Importmethode für deinen Kassenbon:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))

                // Kachel 1: Foto aufnehmen
                Surface(
                    onClick = {
                        showImportBottomSheet = false
                        val activity = context as? androidx.activity.ComponentActivity
                        if (activity != null) {
                            docScanner.getStartScanIntent(activity)
                                .addOnSuccessListener { intentSender ->
                                    docScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                }
                                .addOnFailureListener {
                                    val uri = CameraHelper.createTempPictureUri(context)
                                    tempCameraUri = uri
                                    cameraLauncher.launch(uri)
                                }
                        } else {
                            val uri = CameraHelper.createTempPictureUri(context)
                            tempCameraUri = uri
                            cameraLauncher.launch(uri)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ReceiptScannerButton_Camera"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.CameraAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Foto aufnehmen",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Kassenzettel mit der Kamera scannen (OCR)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Kachel 2: PDF / Bild auswählen
                Surface(
                    onClick = {
                        showImportBottomSheet = false
                        fileOrMediaLauncher.launch(arrayOf("application/pdf", "image/*"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ReceiptScannerButton_Pdf"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.InsertDriveFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PDF / Bild auswählen",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Gespeicherten Beleg oder PDF-Dokument laden",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Kachel 3: E-Mail-Postfach abrufen
                Surface(
                    onClick = {
                        showImportBottomSheet = false
                        viewModel.searchEmailReceipts(context)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ReceiptScannerButton_FetchEmails"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Email,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "E-Mail-Postfach abrufen",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Automatisch nach digitalen eBons im Postfach suchen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (autoFetchEmails) "E-Mail-Postfach" else "Beleg importieren",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Übersichtskarte für E-Mail-Postfach & Beleg-Import
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (autoFetchEmails) Icons.Outlined.Email else Icons.AutoMirrored.Outlined.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (autoFetchEmails) "Digitale eBons aus deinem Postfach" else "Kassenbon oder eBon importieren",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "REWE, PENNY, Netto & METRO Belege direkt abrufen oder scannen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.searchEmailReceipts(context) },
                        enabled = !isProcessing && !isFetchingEmails && !isImportingSelected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ReceiptScannerButton_FetchEmailsPrimary"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Email,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isFetchingEmails) "Suche läuft…" else "E-Mail-Postfach abrufen",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = { showImportBottomSheet = true },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ReceiptScannerButton_Import"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Beleg importieren (Foto / PDF)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            emailErrorMessage?.let { errMsg ->
                Spacer(Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            emailStatusMessage?.let { statusMsg ->
                if (!isFetchingEmails && emailErrorMessage == null) {
                    Spacer(Modifier.height(10.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

        sharpnessHint?.let { hint ->
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ReceiptScannerSharpnessHint"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            sharpnessConfidence?.let { conf ->
                                Text(
                                    text = "Sicherheit: ${(conf * 100).toInt()} %",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            sharpnessHint = null
                            sharpnessConfidence = null
                            val uri = CameraHelper.createTempPictureUri(context)
                            tempCameraUri = uri
                            cameraLauncher.launch(uri)
                        },
                        enabled = !isProcessing
                    ) {
                        Text("Neu", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        val backgroundState by com.example.myapplication.data.BackgroundTaskMonitor.state.collectAsState()
        val showProgress = isProcessing || isFetchingEmailReceipts || isFetchingEmails || isImportingEmails || backgroundState.isRunning

        if (showProgress) {
            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                ),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(40.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (backgroundState.title.isNotBlank()) backgroundState.title else "Verbinde mit E-Mail-Postfach & suche Kassenbons...",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                    if (backgroundState.detail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = backgroundState.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (backgroundState.progress != null) {
                        LinearProgressIndicator(
                            progress = { backgroundState.progress!!.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }

        if (itemsToConfirm.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Zu bestätigen (${itemsToConfirm.size}):",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = { UnconfirmedReceiptsRepository.clear() }) {
                            Text("Alle verwerfen")
                        }
                    }
                    Text(
                        text = "Tippe auf den Namen, um ihn zu korrigieren und dauerhaft zu lernen:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(itemsToConfirm, key = { it.id }) { item ->
                            UnconfirmedItemCard(
                                item = item,
                                onConfirm = { correctedName ->
                                    viewModel.confirmItem(item, correctedName)
                                    Toast.makeText(context, "Gelernt: $correctedName", Toast.LENGTH_SHORT).show()
                                },
                                onDiscard = {
                                    viewModel.dismissItem(item.id)
                                }
                            )
                        }
                    }
                }
            }
        } else if (detectedProducts.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Erkannte Produkte (${detectedProducts.size}):", style = MaterialTheme.typography.titleMedium)
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(detectedProducts) { product ->
                    ListItem(
                        headlineContent = { Text(product.name) },
                        supportingContent = { Text("${product.price} € • ${product.category}") }
                    )
                }
            }
        }
        }
    }
}

@Composable
fun UnconfirmedItemCard(
    item: UnconfirmedReceiptItem,
    onConfirm: (String) -> Unit,
    onDiscard: () -> Unit
) {
    val context = LocalContext.current
    var editedName by remember(item.id) { mutableStateOf(item.suggestedName) }
    var scannedImageUrl by remember(item.id) { mutableStateOf<String?>(null) }

    val barcodeScanner = rememberBarcodeScanner { scanned ->
        editedName = scanned.productName
        scannedImageUrl = scanned.imageUrl
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Gescannter Text: \"${item.rawText}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = editedName,
                onValueChange = { editedName = it },
                label = { Text("Produktname zuweisen") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                trailingIcon = {
                    BarcodeScannerIconButton(controller = barcodeScanner)
                }
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDiscard) {
                    Text("Verwerfen", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val finalName = editedName.trim()
                    if (finalName.isBlank()) {
                        Toast.makeText(context, "Artikelname fehlt – bitte eingeben", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val currentBarcode = barcodeScanner.lastScannedBarcode
                    if (!currentBarcode.isNullOrBlank() && finalName.isNotBlank()) {
                        barcodeScanner.saveLearnedMapping(
                            barcode = currentBarcode,
                            finalName = finalName,
                            imageUrl = scannedImageUrl,
                            originalName = item.rawText
                        )
                    }
                    onConfirm(finalName)
                }) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bestätigen")
                }
            }
        }
    }
}
