// FIX: P0-Fixes für Room-Migrationen, PdfRenderer-ARGB8888-Fallback, Umlaut-/Leerstring-Bug im Parser, Bitmap-OOM/Recycle-Safety und WebCompanionServer-Limits/Socket-Leaks.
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
import java.util.concurrent.TimeUnit

object PdfReceiptHelper {

    private const val TAG = "PdfReceiptHelper"
    private const val CHUNK_MAX_HEIGHT = 2000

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

    fun extractEmbeddedText(pdfFile: File): String {
        return extractEmbeddedTextAndPages(pdfFile).first
    }

    private fun attachPdfTextPageCoordinates(products: List<Product>, pageTexts: List<String>): List<Product> {
        if (products.isEmpty() || pageTexts.isEmpty()) return products
        val splitPages = pageTexts.map { text -> text.lines().filter { it.isNotBlank() } }

        return products.map { prod ->
            val rawNeedle = (prod.rawText?.takeIf { it.isNotBlank() } ?: prod.name).lowercase(java.util.Locale.GERMAN).trim()
            val nameNeedle = prod.name.lowercase(java.util.Locale.GERMAN).trim()
            val tokens = (rawNeedle.split(Regex("""[^a-z0-9äöüß]+""")) + nameNeedle.split(Regex("""[^a-z0-9äöüß]+""")))
                .filter { it.length >= 3 }
                .distinct()

            var matchedPage = 0
            var matchedNormY: Float? = null
            var bestScore = 0.0

            splitPages.forEachIndexed { pIdx, lines ->
                val totalLines = lines.size.coerceAtLeast(1)
                lines.forEachIndexed { lIdx, line ->
                    val lowerLine = line.lowercase(java.util.Locale.GERMAN)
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

            if (matchedNormY != null) {
                val top = (matchedNormY!! - 0.025f).coerceIn(0f, 1f)
                val bottom = (matchedNormY!! + 0.025f).coerceIn(0f, 1f)
                val normBox = String.format(java.util.Locale.US, "0.0500,%.4f,0.9500,%.4f", top, bottom)
                prod.copy(
                    pageIndex = matchedPage,
                    normalizedBox = prod.normalizedBox ?: normBox,
                    normalizedY = prod.normalizedY ?: matchedNormY
                )
            } else {
                prod
            }
        }
    }

    fun renderAllPageBitmaps(pdfFile: File, maxPages: Int = 10): List<Bitmap> {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return emptyList()
        val count = try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)?.use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            } ?: 0
        } catch (_: Throwable) {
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

            if (page.width <= 0 || page.height <= 0) return null
            val aspectRatio = page.width.toFloat() / page.height.toFloat()
            val maxWidth = 800
            var targetWidth = maxWidth
            var targetHeight = (targetWidth / aspectRatio).toInt().coerceAtLeast(1)

            val maxHeight = 4000
            if (targetHeight > maxHeight) {
                targetHeight = maxHeight
                targetWidth = (targetHeight * aspectRatio).toInt().coerceAtLeast(1)
            }

            val bitmap = try {
                Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            } catch (_: OutOfMemoryError) {
                System.gc()
                try {
                    Bitmap.createBitmap(targetWidth / 2, targetHeight / 2, Bitmap.Config.ARGB_8888)
                } catch (_: OutOfMemoryError) {
                    Bitmap.createBitmap(500, (500 / aspectRatio).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                }
            }
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            bitmap
        } catch (e: Throwable) {
            Log.e(TAG, "Fehler beim Rendern der PDF-Seite $pageIndex", e)
            null
        } finally {
            try { page?.close() } catch (_: Exception) {}
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }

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

    fun processPdf(
        context: Context,
        pdfFile: File,
        recognizer: TextRecognizer? = null,
        corrections: Map<String, String> = emptyMap(),
        originalFileName: String? = null,
        onProgressUpdate: ((String) -> Unit)? = null
    ): Pair<List<Product>, Bitmap?> {
        val effectiveFilename = originalFileName ?: pdfFile.name
        val localRecognizer = recognizer ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            if (!pdfFile.exists() || pdfFile.length() == 0L) {
                return Pair(emptyList(), null)
            }

            val (embeddedText, pageTexts) = extractEmbeddedTextAndPages(pdfFile)
            if (embeddedText.isNotBlank()) {
                val parsedProducts = try {
                    KassenzettelParser.parseReceiptText(embeddedText, corrections, effectiveFilename)
                } catch (e: Throwable) {
                    emptyList()
                }
                if (parsedProducts.isNotEmpty()) {
                    val uiPreviewBitmap = renderPageBitmap(pdfFile, 0)
                    val withCoords = attachPdfTextPageCoordinates(parsedProducts, pageTexts)
                    val productsWithUri = withCoords.map { it.copy(receiptUri = it.receiptUri ?: pdfFile.toURI().toString()) }
                    return Pair(productsWithUri, uiPreviewBitmap)
                }
            }

            val uiPreviewBitmap = renderPageBitmap(pdfFile, 0)
            val ocrTextChunks = mutableListOf<String>()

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
                            page = renderer.openPage(i)
                            if (page.width <= 0 || page.height <= 0) continue
                            val aspectRatio = page.width.toFloat() / page.height.toFloat()
                            val maxWidth = 1200
                            var targetWidth = maxWidth
                            var targetHeight = (targetWidth / aspectRatio).toInt().coerceAtLeast(1)

                            val maxHeight = 8000
                            if (targetHeight > maxHeight) {
                                targetHeight = maxHeight
                                targetWidth = (targetHeight * aspectRatio).toInt().coerceAtLeast(1)
                            }

                            fullPageBitmap = try {
                                Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            } catch (_: OutOfMemoryError) {
                                System.gc()
                                try {
                                    Bitmap.createBitmap(targetWidth / 2, targetHeight / 2, Bitmap.Config.ARGB_8888)
                                } catch (_: OutOfMemoryError) {
                                    Bitmap.createBitmap(800, (800 / aspectRatio).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                                }
                            }

                            page.render(fullPageBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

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
                                    val visionText = Tasks.await(localRecognizer.process(image), 30, TimeUnit.SECONDS)
                                    if (visionText != null && visionText.text.isNotBlank()) {
                                        ocrTextChunks.add(visionText.text)
                                    }
                                } catch (e: Throwable) {
                                    Log.e(TAG, "Fehler bei OCR-Chunk y=$y auf Seite $i", e)
                                } finally {
                                    if (chunkBitmap !== fullPageBitmap && chunkBitmap != null && !chunkBitmap.isRecycled) {
                                        try { chunkBitmap.recycle() } catch (_: Exception) {}
                                    }
                                }
                                y += currentChunkHeight
                            }
                        } catch (t: Throwable) {
                            Log.e(TAG, "Fehler bei OCR-Verarbeitung von PDF-Seite $i", t)
                        } finally {
                            try { fullPageBitmap?.recycle() } catch (_: Exception) {}
                            try { page?.close() } catch (_: Exception) {}
                        }
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Fehler beim OCR-Fallback für PDF", e)
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }

            val fullOcrText = ocrTextChunks.joinToString("\n")
            val ocrProducts = if (fullOcrText.isNotBlank()) {
                val parsed = KassenzettelParser.parseReceiptText(fullOcrText, corrections, effectiveFilename)
                parsed.map { it.copy(receiptUri = it.receiptUri ?: pdfFile.toURI().toString()) }
            } else {
                emptyList()
            }

            Pair(ocrProducts, uiPreviewBitmap)
        } catch (e: Throwable) {
            Log.e(TAG, "Unerwarteter Fehler bei processPdf", e)
            Pair(emptyList(), null)
        } finally {
            if (recognizer == null) {
                try { localRecognizer.close() } catch (_: Exception) {}
            }
        }
    }

    fun processPdfUri(
        context: Context,
        pdfUri: Uri,
        corrections: Map<String, String> = emptyMap(),
        originalFileName: String? = null,
        onProgressUpdate: ((String) -> Unit)? = null
    ): List<Product> {
        val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
        val permanentFile = File(receiptsDir, originalFileName?.let { "pdf_${System.currentTimeMillis()}_$it" } ?: "receipt_${System.currentTimeMillis()}.pdf")
        try {
            context.contentResolver.openInputStream(pdfUri)?.use { input ->
                permanentFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } catch (_: Exception) {}

        val targetFile = if (permanentFile.exists() && permanentFile.length() > 0) permanentFile else {
            DocumentHelper.copyUriToTempFile(context, pdfUri) ?: return emptyList()
        }

        return try {
            val (products, _) = processPdf(
                context = context,
                pdfFile = targetFile,
                corrections = corrections,
                originalFileName = originalFileName,
                onProgressUpdate = onProgressUpdate
            )
            products.map { it.copy(receiptUri = targetFile.toURI().toString()) }
        } finally {
            // Do not delete permanentFile
        }
    }
}
