// FIX: Kassenbon-Bilder für Gemini zur Akkuschonung herunterskaliert
// FIX: CameraX Pipeline optimiert und speicherschonend an On-Device KI (Gemini Nano) angebunden.
// FIX: ML Kit Decisions API als lokaler Schärfe-Check vor dem Kassenbon-Scan integriert
// FIX: Seiten-Navigation für Bonfotos und Summenabgleich vor Vorratsimport ergänzt.
// FIX: Auto-Zoom und Zeilen-Highlight im Bonfoto-Viewer beim Antippen oder Bearbeiten eines Vorschlagsartikels eingebaut.
package com.example.myapplication

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import com.example.myapplication.data.MlKitHelper
import com.example.myapplication.data.Product
import com.google.gson.Gson
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
class KassenzettelScannerActivity : ComponentActivity() {

    
    private val scannerOptions = GmsDocumentScannerOptions.Builder()
        .setGalleryImportAllowed(true)
        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
        .build()
        
    private val scanner = GmsDocumentScanning.getClient(scannerOptions)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val isFridgeMode = intent.getBooleanExtra("IS_FRIDGE_SCAN", false)
        setContent {
            MaterialTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(if (isFridgeMode) "Vorrats-Scanner" else "Kassenbon Scanner") },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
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
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        ScannerScreen()
                    }
                }
            }
        }
    }

    @Composable
    fun ScannerScreen() {
        val context = LocalContext.current
        var pageBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
        var currentPageIndex by remember { mutableStateOf(0) }
        val bitmap: Bitmap? = pageBitmaps.getOrNull(currentPageIndex)
        var isAnalyzing by remember { mutableStateOf(false) }
        var showLiveCamera by remember { mutableStateOf(false) }
        var detectedItems by remember { mutableStateOf<List<Product>>(emptyList()) }
        var unrecognizedBoxesByPage by remember { mutableStateOf<Map<Int, List<android.graphics.Rect>>>(emptyMap()) }
        var detectedBoxesByPage by remember { mutableStateOf<Map<Int, List<String>>>(emptyMap()) }
        var detectedBonTotal by remember { mutableStateOf(0.0) }
        var detectedDepositSum by remember { mutableStateOf(0.0) }
        var detectedDiscountSum by remember { mutableStateOf(0.0) }
        var detectedPurchaseDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
        var detectedDateFound by remember { mutableStateOf(false) }
        var overlapRemovedCount by remember { mutableStateOf(0) }
        var stitchedTextForAi by remember { mutableStateOf("") }
        var uncertainTransitions by remember { mutableStateOf<List<KassenzettelParser.UncertainPageTransition>>(emptyList()) }
        var confirmedOverlaps by remember { mutableStateOf<List<KassenzettelParser.PageOverlap>>(emptyList()) }
        var cachedPageLines by remember { mutableStateOf<List<List<String>>>(emptyList()) }
        var cachedPagePositions by remember { mutableStateOf<List<List<KassenzettelParser.OcrLinePosition>>>(emptyList()) }
        var retakeTargetPageIndex by remember { mutableStateOf<Int?>(null) }
        var sharpnessHint by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        fun filterNonStockReceiptLines(items: List<Product>): List<Product> {
            return items.filter { item ->
                val upper = (item.rawText ?: item.name).uppercase()
                val nameUpper = item.name.uppercase()
                item.price > 0.0 &&
                    !KassenzettelParser.isDepositLine(upper) &&
                    !KassenzettelParser.isDepositLine(nameUpper) &&
                    !KassenzettelParser.isTotalOrSumLine(upper) &&
                    !KassenzettelParser.isTotalOrSumLine(nameUpper) &&
                    !KassenzettelParser.isTaxLine(upper) &&
                    !KassenzettelParser.isPaymentLine(upper) &&
                    !nameUpper.contains("RABATT") &&
                    !nameUpper.contains("PREISVORTEIL") &&
                    !nameUpper.contains("PFAND") &&
                    !nameUpper.contains("LEERGUT")
            }
        }
        
        val scannerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            if (result.resultCode == RESULT_OK) {
                val scanResult = com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult.fromActivityResultIntent(result.data)
                val pages = scanResult?.pages ?: emptyList()
                
                if (pages.isNotEmpty()) {
                    isAnalyzing = true
                    sharpnessHint = null
                    scope.launch {
                        try {
                            val isFridgeMode = intent.getBooleanExtra("IS_FRIDGE_SCAN", false)
                            if (!isFridgeMode) {
                                val sharpnessDecision = MlKitHelper.checkReceiptSharpness(context, pages.first().imageUri)
                                if (sharpnessDecision.usedDecisionsApi && !sharpnessDecision.isSharpAndReadable) {
                                    val hintText = sharpnessDecision.hint ?: MlKitHelper.BLURRY_RECEIPT_HINT
                                    sharpnessHint = hintText
                                    detectedItems = emptyList()
                                    unrecognizedBoxesByPage = emptyMap()
                                    detectedBoxesByPage = emptyMap()
                                    Toast.makeText(context, hintText, Toast.LENGTH_SHORT).show()
                                    return@launch
                                }
                            }

                            val bitmaps = pages.mapNotNull { page ->
                                processAndScaleImage(context, page.imageUri, isFridgeMode = isFridgeMode)
                            }
                            
                            if (bitmaps.isNotEmpty()) {
                                pageBitmaps = bitmaps
                                currentPageIndex = 0

                                if (isFridgeMode) {
                                    val fridgeItems = bitmaps.flatMapIndexed { pageIndex, pageBitmap ->
                                        filterNonStockReceiptLines(analyzeReceiptOfflineDetailed(pageBitmap, pageIndex).products)
                                    }
                                    detectedItems = fridgeItems
                                    unrecognizedBoxesByPage = emptyMap()
                                    detectedBoxesByPage = emptyMap()
                                    detectedBonTotal = 0.0
                                    detectedDepositSum = 0.0
                                    detectedDiscountSum = 0.0
                                } else {
                                    // FIX: Stitch-First Pipeline für mehrseitige Kamera-Scans (erst OCR-Zeilen zusammenkleben, dann 1x parseReceiptDetailed).
                                    val (stitchedItems, detailedResult, detBoxMap) = withContext(Dispatchers.IO) {
                                        ReceiptImportSanitizer.loadDictionaryFromAssets(applicationContext)
                                        val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                                            com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
                                        )
                                        val db = com.example.myapplication.data.AppDatabase.getDatabase(applicationContext)
                                        val corrections = try {
                                            db.fridgeItemDao().getAllLearningDataSync().associate { it.rawName to it.correctedName }
                                        } catch (_: Exception) { emptyMap() }

                                        val pageLinesList = mutableListOf<List<String>>()
                                        val perPagePosList = mutableListOf<List<KassenzettelParser.OcrLinePosition>>()
                                        val allPositions = mutableListOf<KassenzettelParser.OcrLinePosition>()

                                        bitmaps.forEachIndexed { pageIdx, pageBmp ->
                                            val preOcrBitmap = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(pageBmp)
                                            val image = com.google.mlkit.vision.common.InputImage.fromBitmap(preOcrBitmap, 0)
                                            val visionText = com.google.android.gms.tasks.Tasks.await(recognizer.process(image))
                                            if (preOcrBitmap !== pageBmp && !preOcrBitmap.isRecycled) {
                                                try { preOcrBitmap.recycle() } catch (_: Throwable) {}
                                            }
                                            val (orderedLines, positions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                                                visionText = visionText,
                                                pageIndex = pageIdx,
                                                imageWidth = pageBmp.width,
                                                imageHeight = pageBmp.height
                                            )
                                            pageLinesList.add(orderedLines)
                                            perPagePosList.add(positions)
                                            allPositions.addAll(positions)
                                        }

                                        // FIX: Bei 1-Seiten-Scan (<= 1 Seite) stitchOcrPagesDetailed NICHT ausführen und overlapRemovedCount strikt auf 0 setzen.
                                        val nonEmptyCount = pageLinesList.count { it.isNotEmpty() }
                                        val stitchResult = if (nonEmptyCount > 1) {
                                            KassenzettelParser.stitchOcrPagesDetailed(pageLinesList)
                                        } else {
                                            KassenzettelParser.StitchResult(lines = pageLinesList.firstOrNull { it.isNotEmpty() }.orEmpty())
                                        }
                                        val removedLines = if (nonEmptyCount > 1) stitchResult.removedLineCount else 0
                                        val stitchedText = stitchResult.lines.joinToString("\n")
                                        val (crossPageDate, crossPageDateDetected) = KassenzettelParser.extractDateAcrossPages(pageLinesList)
                                        val detailed = KassenzettelParser.parseReceiptDetailed(stitchedText, corrections)
                                        val effectiveDate = if (crossPageDateDetected) crossPageDate else detailed.purchaseDate
                                        val effectiveDateDetected = crossPageDateDetected || detailed.dateDetected
                                        val detailedWithDate = detailed.copy(
                                            purchaseDate = effectiveDate,
                                            dateDetected = effectiveDateDetected
                                        )
                                        val withCoords = KassenzettelParser.deduplicateCrossPageProducts(
                                            products = KassenzettelParser.attachCoordinatesToProducts(
                                                products = detailed.products.map { it.copy(purchaseDate = effectiveDate) },
                                                linePositions = allPositions,
                                                imageWidth = bitmaps.first().width,
                                                imageHeight = bitmaps.first().height,
                                                pageIndex = 0
                                            ),
                                            confirmedOverlaps = stitchResult.overlaps
                                        )
                                        val filtered = filterNonStockReceiptLines(withCoords)
                                        val productDao = com.example.myapplication.data.MarketProductDatabase.getInstance(applicationContext).productDao()
                                        val matched = filtered.map { prod ->
                                            val queryStr = prod.rawText ?: prod.name
                                            val match = productDao.matchOcrText(queryStr) ?: productDao.findByReceiptPattern(queryStr)
                                            if (match != null && ReceiptImportSanitizer.calculateSimilarity(queryStr, match.receiptPattern) >= 0.85) {
                                                prod.copy(name = match.cleanName, category = match.category, defaultStorage = match.defaultStorage)
                                            } else prod
                                        }
                                        val boxesByPage = matched.groupBy { it.pageIndex }
                                            .mapValues { (_, list) -> list.mapNotNull { it.boundingBox } }
                                        stitchedTextForAi = stitchedText
                                        overlapRemovedCount = removedLines
                                        uncertainTransitions = stitchResult.uncertainTransitions
                                        confirmedOverlaps = stitchResult.overlaps
                                        cachedPageLines = pageLinesList.toList()
                                        cachedPagePositions = perPagePosList.toList()
                                        Triple(matched, detailedWithDate, boxesByPage)
                                    }

                                    unrecognizedBoxesByPage = emptyMap()
                                    detectedBoxesByPage = detBoxMap
                                    detectedBonTotal = detailedResult.extractedReceiptTotal
                                    detectedDepositSum = detailedResult.sumDeposit
                                    detectedDiscountSum = detailedResult.sumDiscounts
                                    detectedPurchaseDateMillis = detailedResult.purchaseDate
                                    detectedDateFound = detailedResult.dateDetected
                                    detectedItems = stitchedItems

                                    if (detectedItems.isEmpty()) {
                                        Toast.makeText(context, "Keine Artikel erkannt. Bitte Aufnahme prüfen.", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        } finally {
                            isAnalyzing = false
                        }
                    }
                }
            }
        }

        if (showLiveCamera) {
            CameraXLiveScannerView(
                onPhotoCaptured = { uri ->
                    val replaceIndex = retakeTargetPageIndex
                    retakeTargetPageIndex = null
                    showLiveCamera = false
                    isAnalyzing = true
                    sharpnessHint = null
                    scope.launch {
                        try {
                            val isFridgeMode = intent.getBooleanExtra("IS_FRIDGE_SCAN", false)
                            val scaledBmp = processAndScaleImage(context, uri, isFridgeMode = isFridgeMode)
                            if (scaledBmp != null) {
                                if (replaceIndex != null && replaceIndex in pageBitmaps.indices && !isFridgeMode) {
                                    // FIX: Einzelne unscharfe Bonseite ersetzen und OCR nur für diese Seite neu ausführen.
                                    val updatedBitmaps = pageBitmaps.toMutableList().also { it[replaceIndex] = scaledBmp }
                                    pageBitmaps = updatedBitmaps
                                    currentPageIndex = replaceIndex
                                    val (stitchedItems, detailedResult, detBoxMap) = withContext(Dispatchers.IO) {
                                        ReceiptImportSanitizer.loadDictionaryFromAssets(applicationContext)
                                        val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                                            com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
                                        )
                                        val db = com.example.myapplication.data.AppDatabase.getDatabase(applicationContext)
                                        val corrections = try {
                                            db.fridgeItemDao().getAllLearningDataSync().associate { it.rawName to it.correctedName }
                                        } catch (_: Exception) { emptyMap() }

                                        val linesMut = cachedPageLines.toMutableList()
                                        val posMut = cachedPagePositions.toMutableList()
                                        while (linesMut.size < updatedBitmaps.size) linesMut.add(emptyList())
                                        while (posMut.size < updatedBitmaps.size) posMut.add(emptyList())

                                        val preOcrBitmap = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(scaledBmp)
                                        val image = com.google.mlkit.vision.common.InputImage.fromBitmap(preOcrBitmap, 0)
                                        val visionText = com.google.android.gms.tasks.Tasks.await(recognizer.process(image))
                                        if (preOcrBitmap !== scaledBmp && !preOcrBitmap.isRecycled) {
                                            try { preOcrBitmap.recycle() } catch (_: Throwable) {}
                                        }
                                        val (newLines, newPositions) = KassenzettelParser.extractOrderedVisionLinesWithPositions(
                                            visionText = visionText,
                                            pageIndex = replaceIndex,
                                            imageWidth = scaledBmp.width,
                                            imageHeight = scaledBmp.height
                                        )
                                        linesMut[replaceIndex] = newLines
                                        posMut[replaceIndex] = newPositions

                                        val nonEmptyCount = linesMut.count { it.isNotEmpty() }
                                        val stitchResult = if (nonEmptyCount > 1) {
                                            KassenzettelParser.stitchOcrPagesDetailed(linesMut)
                                        } else {
                                            KassenzettelParser.StitchResult(lines = linesMut.firstOrNull { it.isNotEmpty() }.orEmpty())
                                        }
                                        val stitchedText = stitchResult.lines.joinToString("\n")
                                        val (crossPageDate, crossPageDateDetected) = KassenzettelParser.extractDateAcrossPages(linesMut)
                                        val detailed = KassenzettelParser.parseReceiptDetailed(stitchedText, corrections)
                                        val effectiveDate = if (crossPageDateDetected) crossPageDate else detailed.purchaseDate
                                        val effectiveDateDetected = crossPageDateDetected || detailed.dateDetected
                                        val detailedWithDate = detailed.copy(purchaseDate = effectiveDate, dateDetected = effectiveDateDetected)
                                        val withCoords = KassenzettelParser.deduplicateCrossPageProducts(
                                            products = KassenzettelParser.attachCoordinatesToProducts(
                                                products = detailed.products.map { it.copy(purchaseDate = effectiveDate) },
                                                linePositions = posMut.flatten(),
                                                imageWidth = updatedBitmaps.first().width,
                                                imageHeight = updatedBitmaps.first().height,
                                                pageIndex = 0
                                            ),
                                            confirmedOverlaps = stitchResult.overlaps
                                        )
                                        val filtered = filterNonStockReceiptLines(withCoords)
                                        val productDao = com.example.myapplication.data.MarketProductDatabase.getInstance(applicationContext).productDao()
                                        val matched = filtered.map { prod ->
                                            val queryStr = prod.rawText ?: prod.name
                                            val match = productDao.matchOcrText(queryStr) ?: productDao.findByReceiptPattern(queryStr)
                                            if (match != null && ReceiptImportSanitizer.calculateSimilarity(queryStr, match.receiptPattern) >= 0.85) {
                                                prod.copy(name = match.cleanName, category = match.category, defaultStorage = match.defaultStorage)
                                            } else prod
                                        }
                                        val boxesByPage = matched.groupBy { it.pageIndex }
                                            .mapValues { (_, list) -> list.mapNotNull { it.boundingBox } }
                                        stitchedTextForAi = stitchedText
                                        overlapRemovedCount = if (nonEmptyCount > 1) stitchResult.removedLineCount else 0
                                        uncertainTransitions = stitchResult.uncertainTransitions
                                        confirmedOverlaps = stitchResult.overlaps
                                        cachedPageLines = linesMut.toList()
                                        cachedPagePositions = posMut.toList()
                                        Triple(matched, detailedWithDate, boxesByPage)
                                    }
                                    detectedBoxesByPage = detBoxMap
                                    detectedBonTotal = detailedResult.extractedReceiptTotal
                                    detectedDepositSum = detailedResult.sumDeposit
                                    detectedDiscountSum = detailedResult.sumDiscounts
                                    detectedPurchaseDateMillis = detailedResult.purchaseDate
                                    detectedDateFound = detailedResult.dateDetected
                                    detectedItems = stitchedItems
                                } else {
                                    // FIX: 1-Seiten-Scan setzt Überlappungszähler immer auf 0 und speichert echten OCR-Text + Datum für spätere Neuauswertung.
                                    overlapRemovedCount = 0
                                    uncertainTransitions = emptyList()
                                    confirmedOverlaps = emptyList()
                                    pageBitmaps = listOf(scaledBmp)
                                    currentPageIndex = 0
                                    val offlineVision = analyzeReceiptOfflineDetailed(scaledBmp, 0)
                                    val offlineItems = filterNonStockReceiptLines(offlineVision.products)
                                    unrecognizedBoxesByPage = mapOf(0 to offlineVision.unrecognizedBoxes)
                                    detectedBonTotal = if (isFridgeMode) 0.0 else offlineVision.detectedTotal
                                    detectedDepositSum = if (isFridgeMode) 0.0 else offlineVision.depositSum
                                    detectedDiscountSum = if (isFridgeMode) 0.0 else offlineVision.discountSum
                                    detectedPurchaseDateMillis = offlineVision.purchaseDate
                                    detectedDateFound = offlineVision.dateDetected
                                    val pageLines = offlineVision.linePositions.map { it.text }
                                    stitchedTextForAi = pageLines.joinToString("\n")
                                    cachedPageLines = listOf(pageLines)
                                    cachedPagePositions = listOf(offlineVision.linePositions)

                                    val finalItems = offlineItems
                                    detectedBoxesByPage = mapOf(0 to finalItems.mapNotNull { it.boundingBox })
                                    detectedItems = finalItems
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("ScannerScreen", "Fehler bei Kamera-Aufnahme", e)
                            Toast.makeText(context, "Fehler beim Verarbeiten des Fotos.", Toast.LENGTH_SHORT).show()
                        } finally {
                            isAnalyzing = false
                        }
                    }
                },
                onClose = {
                    retakeTargetPageIndex = null
                    showLiveCamera = false
                }
            )
            return
        }
        val galleryLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            if (uri != null) {
                isAnalyzing = true
                scope.launch {
                    try {
                        val isFridgeMode = intent.getBooleanExtra("IS_FRIDGE_SCAN", false)
                        val scaledBmp = processAndScaleImage(context, uri, isFridgeMode = isFridgeMode)
                        if (scaledBmp != null) {
                            overlapRemovedCount = 0
                            pageBitmaps = listOf(scaledBmp)
                            currentPageIndex = 0
                            val offlineVision = analyzeReceiptOfflineDetailed(scaledBmp, 0)
                            val offlineItems = filterNonStockReceiptLines(offlineVision.products)
                            unrecognizedBoxesByPage = mapOf(0 to offlineVision.unrecognizedBoxes)
                            detectedBonTotal = if (isFridgeMode) 0.0 else offlineVision.detectedTotal
                            detectedDepositSum = if (isFridgeMode) 0.0 else offlineVision.depositSum
                            detectedDiscountSum = if (isFridgeMode) 0.0 else offlineVision.discountSum
                            detectedPurchaseDateMillis = offlineVision.purchaseDate
                            detectedDateFound = offlineVision.dateDetected
                            stitchedTextForAi = offlineVision.linePositions.joinToString("\n") { it.text }

                            val finalItems = offlineItems
                            detectedBoxesByPage = mapOf(0 to finalItems.mapNotNull { it.boundingBox })
                            detectedItems = finalItems
                            if (detectedItems.isEmpty()) {
                                Toast.makeText(context, "Keine Artikel erkannt.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("ScannerScreen", "Fehler bei Galerie-Import", e)
                        Toast.makeText(context, "Fehler beim Laden des Bildes.", Toast.LENGTH_SHORT).show()
                    } finally {
                        isAnalyzing = false
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val isFridgeMode = intent.getBooleanExtra("IS_FRIDGE_SCAN", false)
            Text(
                text = if (isFridgeMode) "Fotografiere mehrere Artikel gleichzeitig" else "Scanne deinen Beleg für den Auto-Import",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (bitmap != null) {
                val pageUnrecBoxes = unrecognizedBoxesByPage[currentPageIndex].orEmpty()
                val pageDetBoxes = detectedBoxesByPage[currentPageIndex].orEmpty()
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .height(240.dp)
                            .fillMaxWidth()
                    ) {
                        val bmp = bitmap
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Bon Foto Seite ${currentPageIndex + 1}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit
                        )
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val scale = minOf(size.width / bmp.width, size.height / bmp.height)
                            val offsetX = (size.width - bmp.width * scale) / 2f
                            val offsetY = (size.height - bmp.height * scale) / 2f

                            pageUnrecBoxes.forEach { rect ->
                                drawRect(
                                    color = androidx.compose.ui.graphics.Color.Red.copy(alpha = 0.85f),
                                    topLeft = androidx.compose.ui.geometry.Offset(offsetX + rect.left * scale, offsetY + rect.top * scale),
                                    size = androidx.compose.ui.geometry.Size(rect.width() * scale, rect.height() * scale),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                )
                            }

                            pageDetBoxes.forEach { boxStr ->
                                val parts = boxStr.split(",").mapNotNull { it.toIntOrNull() }
                                if (parts.size == 4) {
                                    val (l, t, r, b) = parts
                                    drawRect(
                                        color = androidx.compose.ui.graphics.Color(0xFF00C853),
                                        topLeft = androidx.compose.ui.geometry.Offset(offsetX + l * scale, offsetY + t * scale),
                                        size = androidx.compose.ui.geometry.Size((r - l) * scale, (b - t) * scale),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pageBitmaps.size > 1) {
                            IconButton(
                                onClick = { if (currentPageIndex > 0) currentPageIndex-- },
                                enabled = currentPageIndex > 0
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Vorherige Seite")
                            }
                            Text(
                                text = "Seite ${currentPageIndex + 1} / ${pageBitmaps.size}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            IconButton(
                                onClick = { if (currentPageIndex < pageBitmaps.lastIndex) currentPageIndex++ },
                                enabled = currentPageIndex < pageBitmaps.lastIndex
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Nächste Seite")
                            }
                        }
                        if (!isFridgeMode) {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    retakeTargetPageIndex = currentPageIndex
                                    showLiveCamera = true
                                },
                                enabled = !isAnalyzing
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Seite neu aufnehmen", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (uncertainTransitions.isNotEmpty() && pageBitmaps.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            uncertainTransitions.forEach { transition ->
                                androidx.compose.material3.AssistChip(
                                    onClick = {
                                        currentPageIndex = transition.toPageIndex.coerceIn(0, pageBitmaps.lastIndex)
                                    },
                                    label = {
                                        Text(
                                            text = "S. ${transition.fromPageIndex + 1}→${transition.toPageIndex + 1}: Bitte prüfen",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Seitenübergang prüfen",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(
                                        containerColor = androidx.compose.ui.graphics.Color(0xFFFFF3E0),
                                        labelColor = androidx.compose.ui.graphics.Color(0xFFE65100),
                                        leadingIconContentColor = androidx.compose.ui.graphics.Color(0xFFE65100)
                                    )
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.height(250.dp).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Nutze den Google Doc Scanner für beste Ergebnisse")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            sharpnessHint?.let { hint ->
                androidx.compose.material3.Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = hint,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showLiveCamera = true },
                    enabled = !isAnalyzing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFridgeMode) "Foto" else "Kamera")
                }

                OutlinedButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    enabled = !isAnalyzing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Galerie")
                }
            }

            if (isAnalyzing) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
                Text("Analysiere lokal mit ML Kit...")
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (detectedItems.isNotEmpty()) {
                val itemsSum = detectedItems.sumOf { if (it.unit == "Kiste") it.price * it.quantity else it.price }
                val totalCheck = KassenzettelParser.compareItemsWithReceiptTotal(
                    itemsSum = itemsSum,
                    detectedReceiptTotal = detectedBonTotal,
                    depositSum = detectedDepositSum,
                    discountSum = detectedDiscountSum
                )
                if (totalCheck.hasReceiptTotal) {
                    androidx.compose.material3.Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = if (totalCheck.hasSignificantMismatch) {
                                androidx.compose.ui.graphics.Color(0xFFFFF3E0)
                            } else {
                                androidx.compose.ui.graphics.Color(0xFFE8F5E9)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (totalCheck.hasSignificantMismatch) Icons.Default.Warning else Icons.Default.Check,
                                contentDescription = null,
                                tint = if (totalCheck.hasSignificantMismatch) {
                                    androidx.compose.ui.graphics.Color(0xFFE65100)
                                } else {
                                    androidx.compose.ui.graphics.Color(0xFF2E7D32)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            val diffSign = if (totalCheck.difference >= 0) "+" else ""
                            Text(
                                text = if (totalCheck.hasSignificantMismatch) {
                                    "Abweichung: Positionen ${String.format(java.util.Locale.GERMANY, "%.2f €", totalCheck.calculatedReceiptTotal)} vs. Bon ${String.format(java.util.Locale.GERMANY, "%.2f €", totalCheck.detectedReceiptTotal)} ($diffSign${String.format(java.util.Locale.GERMANY, "%.2f €", totalCheck.difference)})"
                                } else {
                                    "Betragsabgleich OK: ${String.format(java.util.Locale.GERMANY, "%.2f €", totalCheck.detectedReceiptTotal)}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (totalCheck.hasSignificantMismatch) {
                                    androidx.compose.ui.graphics.Color(0xFFE65100)
                                } else {
                                    androidx.compose.ui.graphics.Color(0xFF1B5E20)
                                }
                            )
                        }
                    }
                }

                Text("Erkannte Artikel:", style = MaterialTheme.typography.titleMedium)
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(detectedItems) { item ->
                        ListItem(
                            headlineContent = { Text(item.name) },
                            supportingContent = { Text("${item.quantity}x - ${item.price}€") }
                        )
                    }
                }
                
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val shareText = buildString {
                                appendLine("🧾 Erkannte Artikel (${java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date())}):")
                                appendLine("─────────────────")
                                detectedItems.forEach {
                                    appendLine("• ${it.quantity}x ${it.name} (${String.format(java.util.Locale.GERMANY, "%.2f €", it.price)})")
                                }
                                appendLine("─────────────────")
                                val sum = detectedItems.sumOf { it.price * it.quantity }
                                if (sum > 0) appendLine("Gesamt: ${String.format(java.util.Locale.GERMANY, "%.2f €", sum)}")
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            startActivity(Intent.createChooser(shareIntent, "Einkauf teilen"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Teilen")
                    }

                    Button(
                        onClick = {
                            val resultIntent = Intent().apply {
                                putExtra("SCAN_RESULTS", Gson().toJson(detectedItems))
                                putExtra("SCAN_DETECTED_TOTAL", detectedBonTotal)
                                putExtra("SCAN_DEPOSIT_SUM", detectedDepositSum)
                                putExtra("SCAN_DISCOUNT_SUM", detectedDiscountSum)
                                putExtra("SCAN_PURCHASE_DATE", detectedPurchaseDateMillis)
                                putExtra("SCAN_DATE_DETECTED", detectedDateFound)
                                putExtra("SCAN_OVERLAP_REMOVED", overlapRemovedCount)
                                putExtra("SCAN_STITCHED_TEXT", stitchedTextForAi)
                                putExtra("SCAN_UNCERTAIN_TRANSITIONS", Gson().toJson(uncertainTransitions))
                                putExtra("SCAN_CONFIRMED_OVERLAPS", Gson().toJson(confirmedOverlaps))
                                putExtra("SCAN_PAGE_LINES_JSON", Gson().toJson(cachedPageLines))
                                val savedPaths = ArrayList<String>()
                                pageBitmaps.forEachIndexed { idx, bmp ->
                                    try {
                                        val tempFile = File(cacheDir, "temp_receipt_page_$idx.jpg")
                                        FileOutputStream(tempFile).use { out ->
                                            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                                            out.flush()
                                        }
                                        savedPaths.add(tempFile.absolutePath)
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                }
                                if (savedPaths.isNotEmpty()) {
                                    putExtra("SCAN_BITMAP_PATH", savedPaths.first())
                                    putStringArrayListExtra("SCAN_BITMAP_PATHS", savedPaths)
                                }
                            }
                            setResult(RESULT_OK, resultIntent)
                            finish()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Übernehmen")
                    }
                }
            }
        }
    }

    private suspend fun analyzeReceiptOfflineDetailed(
        bitmap: Bitmap,
        pageIndex: Int = 0
    ): KassenzettelParser.ParseVisionResult = withContext(Dispatchers.IO) {
        try {
            ReceiptImportSanitizer.loadDictionaryFromAssets(applicationContext)
            val preOcrBitmap = com.example.myapplication.data.ReceiptScannerService.preprocessBitmapForOcr(bitmap)
            val image = com.google.mlkit.vision.common.InputImage.fromBitmap(preOcrBitmap, 0)
            val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
            )
            val visionText = com.google.android.gms.tasks.Tasks.await(recognizer.process(image))
            if (preOcrBitmap !== bitmap && !preOcrBitmap.isRecycled) {
                try { preOcrBitmap.recycle() } catch (_: Throwable) {}
            }

            val db = com.example.myapplication.data.AppDatabase.getDatabase(applicationContext)
            val corrections = db.fridgeItemDao().getAllLearningDataSync().associate {
                it.rawName to it.correctedName
            }

            val parseResult = KassenzettelParser.parseReceiptWithBoxes(
                visionText = visionText,
                corrections = corrections,
                pageIndex = pageIndex,
                imageWidth = bitmap.width,
                imageHeight = bitmap.height
            )
            val rawProducts = parseResult.products

            val productDao = com.example.myapplication.data.MarketProductDatabase.getInstance(applicationContext).productDao()
            val matchedProducts = rawProducts.map { prod ->
                val queryStr = prod.rawText ?: prod.name
                val match = productDao.matchOcrText(queryStr)
                    ?: productDao.findByReceiptPattern(queryStr)
                if (match != null && ReceiptImportSanitizer.calculateSimilarity(queryStr, match.receiptPattern) >= 0.85) {
                    prod.copy(
                        name = match.cleanName,
                        category = match.category,
                        defaultStorage = match.defaultStorage
                    )
                } else {
                    prod
                }
            }
            parseResult.copy(products = matchedProducts)
        } catch (e: Exception) {
            e.printStackTrace()
            KassenzettelParser.ParseVisionResult(emptyList(), emptyList(), null, System.currentTimeMillis())
        }
    }

    private suspend fun processAndScaleImage(context: Context, uri: Uri, isFridgeMode: Boolean): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val exifOrientation = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Throwable) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val rotationDegrees = when (exifOrientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }

            val inputStream = context.contentResolver.openInputStream(uri)
            val decodedBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()

            if (decodedBitmap == null) return@withContext null

            val originalBitmap = if (rotationDegrees != 0) {
                val matrix = android.graphics.Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                val rotated = Bitmap.createBitmap(decodedBitmap, 0, 0, decodedBitmap.width, decodedBitmap.height, matrix, true)
                if (rotated != decodedBitmap) decodedBitmap.recycle()
                rotated
            } else {
                decodedBitmap
            }

            // 1. Skalierung (ressourcen- und akkuschonend auf maximal 1024 Pixel Kantenlänge)
            val maxDim = 1024
            val scaledBitmap = try {
                if (originalBitmap.width > maxDim || originalBitmap.height > maxDim) {
                    val scale = maxDim.toFloat() / Math.max(originalBitmap.width, originalBitmap.height)
                    Bitmap.createScaledBitmap(
                        originalBitmap,
                        (originalBitmap.width * scale).toInt().coerceAtLeast(1),
                        (originalBitmap.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    originalBitmap
                }
            } catch (oom: OutOfMemoryError) {
                Log.e("KassenzettelScannerActivity", "OOM beim Skalieren des Bildes", oom)
                originalBitmap
            }

            // 2. Kontrastverstärkung NUR für Kassenbons
            val finalBitmap = if (isFridgeMode) {
                scaledBitmap
            } else {
                val enhancedBitmap = enhanceReceiptContrast(scaledBitmap)
                if (scaledBitmap != originalBitmap) scaledBitmap.recycle()
                enhancedBitmap
            }
            
            if (originalBitmap != scaledBitmap && originalBitmap != finalBitmap) originalBitmap.recycle() 

            return@withContext finalBitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Erhöht Kontrast und Schärfe für blassen Thermodruck.
     */
    private fun enhanceReceiptContrast(src: Bitmap): Bitmap {
        val dest = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(dest)
        val paint = Paint()

        // Graustufen + starker Kontrast
        val cm = ColorMatrix().apply {
            setSaturation(0f) // Sättigung raus -> Schwarz/Weiß
            val scale = 1.6f  // Kontrast um 60 % anheben
            val translate = -60f // Dunkle Stellen schwärzen, helle Stellen weißer machen
            postConcat(ColorMatrix(floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return dest
    }
}

@Composable
fun CameraXLiveScannerView(
    modifier: Modifier = Modifier,
    onPhotoCaptured: (Uri) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    var totalLinesCount by remember { mutableIntStateOf(0) }
    var priceLinesCount by remember { mutableIntStateOf(0) }
    var liveBoundingBoxes by remember { mutableStateOf<List<android.graphics.Rect>>(emptyList()) }
    var imageWidth by remember { mutableIntStateOf(1080) }
    var imageHeight by remember { mutableIntStateOf(1920) }
    var isTorchOn by remember { mutableStateOf(false) }
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val executor = ContextCompat.getMainExecutor(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    imageCapture = capture

                    var lastAnalyzedTime = 0L
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(Executors.newSingleThreadExecutor(), object : ImageAnalysis.Analyzer {
                        @androidx.camera.core.ExperimentalGetImage
                        override fun analyze(imageProxy: ImageProxy) {
                            val now = System.currentTimeMillis()
                            if (now - lastAnalyzedTime >= 500) {
                                lastAnalyzedTime = now
                                val mediaImage = imageProxy.image
                                if (mediaImage != null) {
                                    val rotation = imageProxy.imageInfo.rotationDegrees
                                    val img = InputImage.fromMediaImage(mediaImage, rotation)
                                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                    recognizer.process(img)
                                        .addOnSuccessListener { visionText ->
                                            val lines = visionText.textBlocks.flatMap { it.lines }
                                            val priceRegex = Regex("""\d+[,.]\d{2}""")
                                            val prices = lines.count { priceRegex.containsMatchIn(it.text) }
                                            totalLinesCount = lines.size
                                            priceLinesCount = prices
                                            imageWidth = if (rotation == 90 || rotation == 270) mediaImage.height else mediaImage.width
                                            imageHeight = if (rotation == 90 || rotation == 270) mediaImage.width else mediaImage.height
                                            liveBoundingBoxes = lines.mapNotNull { it.boundingBox }
                                        }
                                        .addOnCompleteListener {
                                            imageProxy.close()
                                        }
                                } else {
                                    imageProxy.close()
                                }
                            } else {
                                imageProxy.close()
                            }
                        }
                    })

                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                    try {
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner, cameraSelector, preview, capture, analysis
                        )
                        cameraControl = camera.cameraControl
                    } catch (e: Exception) {
                        Log.e("CameraXLiveScannerView", "Kamera konnte nicht gestartet werden", e)
                    }
                }, executor)
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // BoundingBox Overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleX = size.width / imageWidth.toFloat().coerceAtLeast(1f)
            val scaleY = size.height / imageHeight.toFloat().coerceAtLeast(1f)

            liveBoundingBoxes.forEach { rect ->
                val left = rect.left * scaleX
                val top = rect.top * scaleY
                val width = rect.width() * scaleX
                val height = rect.height() * scaleY

                drawRect(
                    color = if (priceLinesCount >= 2) Color(0xFF00C853) else Color(0xFFFFB300),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Top Status Card with Progress Bar & Hints
        val progress = (priceLinesCount * 15).coerceIn(0, 100) / 100f
        val isReady = priceLinesCount >= 2
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 40.dp)
                .align(Alignment.TopCenter),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Black.copy(alpha = 0.75f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isReady) "$priceLinesCount Artikelzeilen erkannt – Bereit zum Auslösen!" else if (totalLinesCount > 0) "$totalLinesCount Zeilen – Bon näher heranhalten..." else "Bon ausrichten & ruhig halten...",
                        color = if (isReady) Color(0xFF66BB6A) else Color(0xFFFFCA28),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            isTorchOn = !isTorchOn
                            cameraControl?.enableTorch(isTorchOn)
                        }
                    ) {
                        Icon(
                            imageVector = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "Taschenlampe",
                            tint = if (isTorchOn) Color.Yellow else Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                    color = if (isReady) Color(0xFF4CAF50) else Color(0xFFFFB300),
                    trackColor = Color.White.copy(alpha = 0.2f)
                )
            }
        }

        // Bottom Controls (Back & Shutter Button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 36.dp, start = 24.dp, end = 24.dp)
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(52.dp)
                    .background(Color.White.copy(alpha = 0.3f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Zurück",
                    tint = Color.White
                )
            }

            // Shutter Button
            IconButton(
                onClick = {
                    if (!isCapturing && imageCapture != null) {
                        isCapturing = true
                        val photoFile = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                        imageCapture?.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    isCapturing = false
                                    val savedUri = Uri.fromFile(photoFile)
                                    onPhotoCaptured(savedUri)
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    isCapturing = false
                                    Log.e("CameraXLiveScannerView", "Fehler beim Foto-Aufnehmen", exception)
                                    Toast.makeText(context, "Fehler bei Aufnahme", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                },
                enabled = !isCapturing,
                modifier = Modifier
                    .size(76.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .background(if (isReady) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.8f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Foto auslösen",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(Modifier.width(52.dp))
        }
    }
}
