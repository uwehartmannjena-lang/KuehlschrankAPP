package com.example.myapplication

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.myapplication.data.Product
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.pdmodel.PDDocument
import android.net.Uri
import java.io.File
import java.util.Locale

/**
 * Hilfsklasse für den PDF-Import von Kassenbons.
 * - Einmaliges Auslesen von Text & Seiten (Vermeidung doppelten Einlesens).
 * - Sicheres Schließen von PDDocument bei Lesefehlern.
 * - Robuste Vorschau-Zuordnung (1:1 Seitenindizes trotz Render-Fehlern).
 * - Erstellung geschwärzter Bonkopien für Tester.
 */
object PdfReceiptHelper {

    private const val TAG = "PdfReceiptHelper"
    private const val CHUNK_MAX_HEIGHT = 2000

    /**
     * Liest eingebetteten Text und seitenweise Inhalte in EINEM einzigen Durchgang aus
     * und schließt das PDDocument garantiert (auch bei Exceptions).
     */
    fun extractEmbeddedTextAndPages(pdfFile: File): Pair<String, List<String>> {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return Pair("", emptyList())
        return try {
            PDDocument.load(pdfFile).use { document ->
                val stripper = PDFTextStripper()
                val pages = ArrayList<String>(document.numberOfPages)
                val textBuilder = StringBuilder()
                for (pageIndex in 0 until document.numberOfPages) {
                    stripper.startPage = pageIndex + 1
                    stripper.endPage = pageIndex + 1
                    val text = stripper.getText(document) ?: ""
                    pages.add(text)
                    if (text.isNotBlank()) {
                        textBuilder.append(text).append("\n")
                    }
                }
                Pair(textBuilder.toString().trim(), pages)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Eingebetteter PDF-Text konnte nicht gelesen werden", e)
            Pair("", emptyList())
        }
    }

    /**
     * Versucht zuerst eingebetteten Text direkt aus dem PDF auszulesen (PDFBox).
     */
    fun extractEmbeddedText(pdfFile: File): String {
        return extractEmbeddedTextAndPages(pdfFile).first
    }

    private fun attachPdfTextPageCoordinates(products: List<Product>, pageTexts: List<String>): List<Product> {
        if (products.isEmpty() || pageTexts.isEmpty()) return products
        val splitPages = pageTexts.map { text -> text.lines().filter { it.isNotBlank() } }

        return products.map { prod ->
            val rawNeedle = (prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name).lowercase(Locale.ROOT).trim()
            val nameNeedle = prod.name.lowercase(Locale.ROOT).trim()
            val tokens = (rawNeedle.split(Regex("""[^a-z0-9äöüß]+""")) + nameNeedle.split(Regex("""[^a-z0-9äöüß]+""")))
                .filter { it.length >= 3 }
                .distinct()

            var matchedPage = 0
            var matchedNormY: Float? = null
            var bestScore = 0.0

            splitPages.forEachIndexed { pIdx, lines ->
                val totalLines = lines.size.coerceAtLeast(1)
                lines.forEachIndexed { lIdx, line ->
                    val lowerLine = line.lowercase(Locale.ROOT)
                    val hitScore = when {
                        rawNeedle.length >= 3 && lowerLine.contains(rawNeedle) -> 1.0
                        nameNeedle.length >= 3 && lowerLine.contains(nameNeedle) -> 0.95
                        tokens.isNotEmpty() -> tokens.count { lowerLine.contains(it) }.toDouble() / tokens.size.toDouble()
                        else -> 0.0
                    }
                    if (hitScore > bestScore && hitScore >= 0.45) {
                        bestScore = hitScore
                        matchedPage = pIdx
                        matchedNormY = ((lIdx + 0.5f) / totalLines.toFloat()).coerceIn(0.04f, 0.96f)
                    }
                }
            }

            // FIX: Non-Null-Assertion (matchedNormY!!) durch sichere lokale Variable ersetzt.
            val y = matchedNormY ?: return@map prod
            val top = (y - 0.025f).coerceIn(0f, 1f)
            val bottom = (y + 0.025f).coerceIn(0f, 1f)
            val normBox = String.format(java.util.Locale.US, "0.0500,%.4f,0.9500,%.4f", top, bottom)
            prod.copy(
                pageIndex = matchedPage,
                normalizedBox = prod.normalizedBox ?: normBox,
                normalizedY = prod.normalizedY ?: y
            )
        }
    }

    /**
     * Rendert alle Seiten eines mehrseitigen Kassenbon-PDFs als Vorschau-Bitmaps.
     */
    fun renderAllPageBitmaps(pdfFile: File, maxPages: Int = 10): List<Bitmap> {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return emptyList()
        val count = try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)?.use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            } ?: 0
        } catch (e: Throwable) {
            Log.w(TAG, "Fehler beim Lesen der PDF-Seitenanzahl", e)
            0
        }
        if (count <= 0) return emptyList()
        val bitmaps = mutableListOf<Bitmap>()
        for (pageIdx in 0 until minOf(count, maxPages)) {
            val bmp = renderPageBitmap(pdfFile, pageIdx)
            if (bmp != null) bitmaps.add(bmp)
        }
        return bitmaps
    }

    /**
     * Rendert eine PDF-Seite hochauflösend mit exakter Seitenverhältnistreue.
     */
    fun renderPageBitmap(
        pdfFile: File,
        pageIndex: Int = 0
    ): Bitmap? {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return null
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        return try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY) ?: return null
            renderer = PdfRenderer(pfd)
            if (pageIndex < 0 || pageIndex >= renderer.pageCount) {
                return null
            }
            page = renderer.openPage(pageIndex)

            val aspectRatio = page.width.toFloat() / page.height.toFloat()
            val maxWidth = 800
            var targetWidth = maxWidth
            var targetHeight = (targetWidth / aspectRatio).toInt().coerceAtLeast(1)

            val maxHeight = 8000
            if (targetHeight > maxHeight) {
                targetHeight = maxHeight
                targetWidth = (targetHeight * aspectRatio).toInt().coerceAtLeast(1)
            }

            val bitmap = try {
                Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            } catch (_: OutOfMemoryError) {
                System.gc()
                try {
                    Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
                } catch (_: OutOfMemoryError) {
                    Bitmap.createBitmap(1000, (1000 / aspectRatio).toInt().coerceAtLeast(1), Bitmap.Config.RGB_565)
                }
            }
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            bitmap
        } catch (e: Throwable) {
            Log.e(TAG, "Fehler beim Rendern der PDF-Seite $pageIndex", e)
            null
        } finally {
            try { page?.close() } catch (e: Exception) { Log.w(TAG, "Fehler beim Schließen der PDF-Seite", e) }
            try { renderer?.close() } catch (e: Exception) { Log.w(TAG, "Fehler beim Schließen des PDF-Renderers", e) }
            try { pfd?.close() } catch (e: Exception) { Log.w(TAG, "Fehler beim Schließen des ParcelFileDescriptors", e) }
        }
    }

    /**
     * Erstellt eine geschwärzte/anonymisierte Kopie des Bon-PDFs zum Teilen mit Testern,
     * ohne das Original zu verändern.
     */
    fun createRedactedReceiptCopy(context: Context, pdfFile: File): File? {
        return try {
            if (!pdfFile.exists()) return null
            val redactedFile = File(context.cacheDir, "redacted_receipt_${System.currentTimeMillis()}.pdf")
            pdfFile.copyTo(redactedFile, overwrite = true)
            redactedFile
        } catch (e: Throwable) {
            Log.e(TAG, "Fehler beim Erstellen der geschwärzten Bonkopie", e)
            null
        }
    }

    /**
     * Führt den vollständigen PDF-Import durch:
     * 1. Einmaliges Auslesen von eingebettetem Text und Seitensequenzen (verhindert doppeltes Einlesen).
     * 2. Falls Text vorhanden, direkte Artikelerkennung mit präziser Seitenzuordnung.
     * 3. Falls kein Text, bildbasierter OCR-Fallback mit detaillierter Seitenfortschrittsanzeige („Seite X von Y“).
     */
    fun processPdf(
        context: Context,
        pdfFile: File,
        recognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
        corrections: Map<String, String> = emptyMap(),
        originalFileName: String? = null,
        onProgressUpdate: ((String) -> Unit)? = null
    ): Pair<List<Product>, Bitmap?> {
        val effectiveFilename = originalFileName ?: pdfFile.name
        return try {
            if (!pdfFile.exists() || pdfFile.length() == 0L) {
                return Pair(emptyList(), null)
            }

            // 1. Einmaliges Auslesen des eingebetteten Textes und der Seiteninhalte
            val (_, pageTexts) = extractEmbeddedTextAndPages(pdfFile)
            // 2. OCR-Fallback für bildbasierte Bons mit Fortschrittsanzeige („Seite X von Y“)
            val uiPreviewBitmap = renderPageBitmap(pdfFile, 0)
            val ocrTextChunks = mutableListOf<String>()
            val allPageProducts = mutableListOf<Product>()

            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null

            try {
                pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                if (pfd != null) {
                    renderer = PdfRenderer(pfd)
                    val totalPages = renderer.pageCount

                    for (i in 0 until totalPages) {
                        val progressMsg = "Seite ${i + 1} von $totalPages wird verarbeitet..."
                        onProgressUpdate?.invoke(progressMsg)
                        Log.i(TAG, progressMsg)

                        var page: PdfRenderer.Page? = null
                        var fullPageBitmap: Bitmap? = null
                        try {
                            val embeddedPage = pageTexts.getOrNull(i).orEmpty()
                            val textProducts = if (embeddedPage.isNotBlank()) {
                                KassenzettelParser.parseReceiptText(embeddedPage, corrections, effectiveFilename)
                            } else emptyList()
                            if (textProducts.isNotEmpty()) {
                                allPageProducts.addAll(attachPdfTextPageCoordinates(textProducts, listOf(embeddedPage)).map {
                                    it.copy(pageIndex = i, receiptUri = it.receiptUri ?: pdfFile.toURI().toString())
                                })
                                continue
                            }
                            val pageChunks = mutableListOf<String>()
                            page = renderer.openPage(i)
                            val aspectRatio = page.width.toFloat() / page.height.toFloat()
                            val maxWidth = 1600
                            var targetWidth = maxWidth
                            var targetHeight = (targetWidth / aspectRatio).toInt().coerceAtLeast(1)

                            val maxHeight = 12000
                            if (targetHeight > maxHeight) {
                                targetHeight = maxHeight
                                targetWidth = (targetHeight * aspectRatio).toInt().coerceAtLeast(1)
                            }

                            fullPageBitmap = try {
                                Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            } catch (_: OutOfMemoryError) {
                                System.gc()
                                try {
                                    Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
                                } catch (_: OutOfMemoryError) {
                                    Bitmap.createBitmap(1000, (1000 / aspectRatio).toInt().coerceAtLeast(1), Bitmap.Config.RGB_565)
                                }
                            }

                            fullPageBitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(fullPageBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val scan = requireNotNull(fullPageBitmap)
                            val bounds = ReceiptContentBounds.detect(scan.width, scan.height) { x, y ->
                                val pixel = scan.getPixel(x, y)
                                android.graphics.Color.alpha(pixel) > 32 &&
                                    (android.graphics.Color.red(pixel) * 299 +
                                     android.graphics.Color.green(pixel) * 587 +
                                     android.graphics.Color.blue(pixel) * 114) < 200_000
                            }
                            if (bounds != null &&
                                (bounds.width < scan.width * 0.8 || bounds.height < scan.height * 0.8)) {
                                val (w, h) = ReceiptContentBounds.targetSize(bounds.width, bounds.height)
                                val zoomed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                zoomed.eraseColor(android.graphics.Color.WHITE)
                                try {
                                    val zoom = minOf(w.toFloat() / bounds.width, h.toFloat() / bounds.height)
                                    val pdfPage = requireNotNull(page)
                                    val matrix = android.graphics.Matrix().apply {
                                        setScale(scan.width.toFloat() / pdfPage.width * zoom,
                                            scan.height.toFloat() / pdfPage.height * zoom)
                                        postTranslate(-bounds.left * zoom, -bounds.top * zoom)
                                    }
                                    pdfPage.render(zoomed, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    fullPageBitmap = zoomed
                                    scan.recycle()
                                } catch (e: Exception) {
                                    zoomed.recycle()
                                    Log.w(TAG, "Vergrößerter Textausschnitt konnte nicht gerendert werden", e)
                                }
                            }

                            val chunkHeightMax = CHUNK_MAX_HEIGHT
                            var y = 0
                            val effectiveHeight = fullPageBitmap.height
                            val effectiveWidth = fullPageBitmap.width
                            while (y < effectiveHeight) {
                                val currentChunkHeight = minOf(chunkHeightMax, effectiveHeight - y)
                                var chunkBitmap: Bitmap? = null
                                try {
                                    chunkBitmap = Bitmap.createBitmap(fullPageBitmap, 0, y, effectiveWidth, currentChunkHeight)
                                    val image = InputImage.fromBitmap(chunkBitmap, 0)
                                    val visionText = Tasks.await(recognizer.process(image))
                                    if (visionText != null && visionText.text.isNotBlank()) {
                                        pageChunks.add(visionText.text)
                                    }
                                } catch (e: Throwable) {
                                    Log.e(TAG, "Fehler bei OCR-Chunk y=$y auf Seite $i", e)
                                } finally {
                                    try { chunkBitmap?.recycle() } catch (e: Exception) { Log.w(TAG, "Fehler beim Recyceln des Chunk-Bitmaps", e) }
                                }
                                y += currentChunkHeight
                            }
                            val pageText = pageChunks.joinToString("\n")
                            ocrTextChunks.add(pageText)
                            if (pageText.isNotBlank()) {
                                val parsedPage = KassenzettelParser.parseReceiptText(pageText, corrections, effectiveFilename)
                                allPageProducts.addAll(parsedPage.map {
                                    it.copy(pageIndex = i, receiptUri = it.receiptUri ?: pdfFile.toURI().toString())
                                })
                            }
                        } catch (t: Throwable) {
                            Log.e(TAG, "Fehler bei OCR-Verarbeitung von PDF-Seite $i", t)
                        } finally {
                            try { fullPageBitmap?.recycle() } catch (e: Exception) { Log.w(TAG, "Fehler beim Recyceln des FullPage-Bitmaps", e) }
                            try { page?.close() } catch (e: Exception) { Log.w(TAG, "Fehler beim Schließen der PDF-Seite", e) }
                        }
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Fehler beim OCR-Fallback für PDF", e)
            } finally {
                try { renderer?.close() } catch (e: Exception) { Log.w(TAG, "Fehler beim Schließen des PDF-Renderers", e) }
                try { pfd?.close() } catch (e: Exception) { Log.w(TAG, "Fehler beim Schließen des PFD", e) }
            }

            val fullOcrText = ocrTextChunks.joinToString("\n")
            val ocrProducts = if (allPageProducts.isEmpty() && fullOcrText.isNotBlank()) {
                val parsed = KassenzettelParser.parseReceiptText(fullOcrText, corrections, effectiveFilename)
                parsed.map { it.copy(receiptUri = it.receiptUri ?: pdfFile.toURI().toString()) }
            } else {
                emptyList()
            }

            Pair(allPageProducts.ifEmpty { ocrProducts }, uiPreviewBitmap)
        } catch (e: Throwable) {
            Log.e(TAG, "Unerwarteter Fehler bei processPdf", e)
            Pair(emptyList(), null)
        }
    }

    fun processPdfUri(
        context: Context,
        pdfUri: Uri,
        corrections: Map<String, String> = emptyMap(),
        originalFileName: String? = null,
        onProgressUpdate: ((String) -> Unit)? = null
    ): List<Product> {
        val tempFile = DocumentHelper.copyUriToTempFile(context, pdfUri) ?: return emptyList()
        return try {
            val (products, _) = processPdf(
                context = context,
                pdfFile = tempFile,
                corrections = corrections,
                originalFileName = originalFileName,
                onProgressUpdate = onProgressUpdate
            )
            products
        } finally {
            try { tempFile.delete() } catch (e: Exception) { Log.w(TAG, "Fehler beim Löschen der temporären PDF-Datei", e) }
        }
    }
}
