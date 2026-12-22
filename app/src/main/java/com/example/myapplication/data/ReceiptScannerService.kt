// FIX: Automatisierter E-Mail-Abruf und PDF-Extraktion für digitale Kassenbons implementiert.
// FIX: Bild-Vorverarbeitung (Graustufen/Kontrast) und hybride KI-Namenskorrektur für maximale Bon-Erkennungsrate implementiert.
// FIX: NPU-Auslastungs-Check für lokalen Gemini Nano Scan integriert
// FIX: 8-Stufen-Artikelerkennung mit Pre-OCR, Kaufhistorien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver integriert.
// FIX: 20-Punkte-Artikelerkennung mit Pre-OCR, Rechencheck, Marken-Isolierung, Historien-Ranking, Konfidenz-Ampel und 3D-Foto-Resolver umgesetzt.
package com.example.myapplication.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.myapplication.KassenzettelParser
import com.example.myapplication.PdfReceiptHelper
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.generationConfig
import com.google.android.gms.tasks.Tasks
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ReceiptScannerService(
    private val context: Context? = null,
    private val apiKey: String? = null
) {
    private val gson = Gson()
    private val geminiRepository: GeminiRepository by lazy {
        GeminiRepository(context = context, apiKey = apiKey)
    }

    private val generativeModel: GenerativeModel? by lazy {
        if (!apiKey.isNullOrBlank()) {
            GenerativeModel(
                modelName = "gemini-2.5-flash",
                apiKey = apiKey,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    temperature = 0.1f
                }
            )
        } else {
            null
        }
    }

    /**
     * Prüft die lokale NPU/AICore-Verfügbarkeit und benachrichtigt den Nutzer bei Delta-Updates oder Überlastung,
     * bevor auf Gemini 2.5 Flash (Cloud-Fallback) ausgewichen wird.
     */
    private fun checkNpuAndNotifyFallback(): NpuAvailabilityStatus {
        val npuStatus = geminiRepository.checkNpuAndModelAvailability(context)
        if (npuStatus == NpuAvailabilityStatus.DOWNLOADING_DELTA_UPDATE) {
            showToast("Gemini Nano lädt Delta-Update – wechsle zu Gemini 2.5 Flash Cloud-Scan.")
        } else if (npuStatus == NpuAvailabilityStatus.NPU_OVERLOADED_OR_THERMAL_THROTTLING) {
            showToast("NPU ausgelastet – wechsle zu Gemini 2.5 Flash Cloud-Scan.")
        }
        return npuStatus
    }

    private fun showToast(message: String) {
        val targetContext = context ?: return
        try {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(targetContext, message, Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {}
    }

    companion object {
        /**
         * Stufe 1 (Pre-OCR): Kontrast- und Graustufen-Optimierung der Bitmap vor dem ML-Kit-OCR-Durchlauf.
         * Abgesichert gegen OutOfMemoryError und Null-/Recycled-Bitmaps.
         */
        fun preprocessBitmapForOcr(srcBitmap: Bitmap): Bitmap {
            if (srcBitmap.isRecycled || srcBitmap.width <= 0 || srcBitmap.height <= 0) return srcBitmap
            return try {
                // Hochformat ist für Kassenbons robuster: quer fotografierte Bons werden vor OCR begradigt.
                val upright = if (srcBitmap.width > srcBitmap.height) {
                    Bitmap.createBitmap(
                        srcBitmap,
                        0,
                        0,
                        srcBitmap.width,
                        srcBitmap.height,
                        Matrix().apply { postRotate(90f) },
                        true
                    )
                } else {
                    srcBitmap
                }
                val bitmap = Bitmap.createBitmap(upright.width, upright.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                val colorMatrix = ColorMatrix().apply {
                    setSaturation(0f)
                    val contrast = 1.45f
                    val translate = -24f
                    postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                contrast, 0f, 0f, 0f, translate,
                                0f, contrast, 0f, 0f, translate,
                                0f, 0f, contrast, 0f, translate,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
                canvas.drawBitmap(upright, 0f, 0f, paint)
                if (upright !== srcBitmap && !upright.isRecycled) upright.recycle()
                bitmap
            } catch (oom: OutOfMemoryError) {
                System.gc()
                srcBitmap
            } catch (_: Throwable) {
                srcBitmap
            }
        }

        /**
         * Führt Stufe 1 (Pre-OCR Kontrast/Graustufen + ML Kit OCR) und Stufe 2 (Y-Zeilen-Merge + Parser) aus.
         */
        suspend fun recognizeAndParseBitmap(
            srcBitmap: Bitmap,
            corrections: Map<String, String> = emptyMap()
        ): List<Product> = withContext(Dispatchers.IO) {
            val optimized = preprocessBitmapForOcr(srcBitmap)
            try {
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(optimized, 0)))
                KassenzettelParser.parseReceipt(visionText, corrections)
            } catch (_: Throwable) {
                emptyList()
            } finally {
                if (optimized !== srcBitmap && !optimized.isRecycled) {
                    try { optimized.recycle() } catch (_: Throwable) {}
                }
            }
        }
    }

    /**
     * 1. Bild-Vorverarbeitung: Graustufen & Kontrasterhöhung zur Beseitigung von Thermopapier-Rauschen
     */
    fun processGrayscaleAndContrast(srcBitmap: Bitmap): Bitmap = preprocessBitmapForOcr(srcBitmap)

    /**
     * 2. Zweistufige KI-Namenskorrektur (Batch-Request für extrahierte Rohtexte)
     */
    suspend fun correctRawProductNamesWithAi(rawNames: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        if (rawNames.isEmpty()) return@withContext emptyMap()
        val npuStatus = checkNpuAndNotifyFallback()
        val model = generativeModel
        if (model == null) {
            if (npuStatus != NpuAvailabilityStatus.READY) {
                Log.w("ReceiptScannerService", "Lokale NPU nicht bereit ($npuStatus) und kein Cloud-API-Key konfiguriert.")
            }
            return@withContext emptyMap()
        }
        try {
            val namesText = rawNames.joinToString("\n") { "- $it" }
            val prompt = """
                Du bist ein Kassenbon-Experte. Übersetze diese kryptischen OCR-Texte in die vollen, offiziellen deutschen Produkt- und Markennamen (z. B. 'Kfav goldkrüst' -> 'Kaufland Favorit Goldkrüstchen').
                
                $namesText
                
                Gib die Antwort AUSSCHLIESSLICH als JSON-Objekt zurück mit dem Schlüssel "corrections", welches ein Mapping von rohem Name auf korrigierten Namen enthält:
                {
                  "corrections": {
                    "Kfav goldkrüst": "Kaufland Favorit Goldkrüstchen",
                    "Exsreis": "Expressreis"
                  }
                }
            """.trimIndent()

            val response = model.generateContent(prompt)
            val textResponse = response.text ?: ""
            if (textResponse.isBlank()) return@withContext emptyMap()

            val jsonStart = textResponse.indexOf("{")
            val jsonEnd = textResponse.lastIndexOf("}")
            if (jsonStart == -1 || jsonEnd == -1) return@withContext emptyMap()

            val cleanJson = textResponse.substring(jsonStart, jsonEnd + 1)
            val result = gson.fromJson(cleanJson, GeminiNameCorrectionResponse::class.java)
            return@withContext result.corrections
        } catch (e: Exception) {
            Log.e("ReceiptScannerService", "Fehler bei der hybriden KI-Namenskorrektur: ${e.message}", e)
            return@withContext emptyMap()
        }
    }

    suspend fun analyzeRawOcrText(rawOcrText: String): List<Product> = withContext(Dispatchers.IO) {
        if (rawOcrText.isBlank()) return@withContext emptyList()
        val npuStatus = checkNpuAndNotifyFallback()
        val model = generativeModel
        if (model == null) {
            Log.d("ReceiptScannerService", "Kein API-Key für Gemini 2.5 Flash Cloud-Fallback vorhanden (NPU Status: $npuStatus).")
            return@withContext emptyList()
        }

        try {
            val prompt = """
                Analysiere diesen OCR-Kassenzettel-Text voller Tippfehler:
                
                $rawOcrText
                
                Korrigiere unverständliche Abkürzungen zu echten deutschen Produktnamen. Extrahiere Menge und Preis. Ignoriere Müllzeilen (wie Steuern, Terminal-IDs, Adressen, Zahlungsinfos). 
                Antworte AUSSCHLIESSLICH im JSON-Format als Liste von Objekten mit den Schlüsseln 'name' (String), 'quantity' (Int) und 'price' (Double).
            """.trimIndent()

            val response = model.generateContent(prompt)
            val textResponse = response.text ?: ""
            if (textResponse.isBlank()) return@withContext emptyList()

            val jsonStart = textResponse.indexOf("[")
            val jsonEnd = textResponse.lastIndexOf("]")

            if (jsonStart == -1 || jsonEnd == -1 || jsonEnd <= jsonStart) {
                Log.e("ReceiptScannerService", "Kein gültiges JSON in KI-Antwort gefunden")
                return@withContext emptyList()
            }

            val cleanJson = textResponse.substring(jsonStart, jsonEnd + 1)
            val listType = object : TypeToken<List<GeminiProductItem>>() {}.type
            val rawItems: List<GeminiProductItem> = gson.fromJson(cleanJson, listType)

            return@withContext rawItems.map {
                Product(
                    name = it.name.trim(),
                    price = it.price,
                    quantity = it.quantity.coerceAtLeast(1),
                    rawText = it.name,
                    category = CategoryDetector.detectCategory(it.name).displayName
                )
            }
        } catch (e: Exception) {
            Log.e("ReceiptScannerService", "Fehler bei der KI-Kassenbon-Korrektur: ${e.message}", e)
            return@withContext emptyList()
        }
    }

    /**
     * Verarbeitet einen E-Mail-Kassenbon (PDF-Anhang), extrahiert Produkte und fügt sie zur Bestätigung hinzu.
     */
    suspend fun processEmailReceipt(
        context: Context,
        pdfFile: File,
        emailSender: String? = null,
        emailSubject: String? = null,
        emailDate: Long? = null
    ): List<Product> = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return@withContext emptyList()

        val supermarket = when {
            emailSender?.contains("penny", ignoreCase = true) == true || emailSubject?.contains("penny", ignoreCase = true) == true -> "Penny"
            emailSender?.contains("rewe", ignoreCase = true) == true || emailSubject?.contains("rewe", ignoreCase = true) == true -> "REWE"
            emailSender?.contains("metro", ignoreCase = true) == true || emailSubject?.contains("metro", ignoreCase = true) == true -> "METRO"
            emailSender?.contains("netto", ignoreCase = true) == true || emailSubject?.contains("netto", ignoreCase = true) == true || emailSubject?.contains("marken-discount", ignoreCase = true) == true -> "Netto"
            else -> null
        }

        val (rawProducts, _) = try {
            PdfReceiptHelper.processPdf(
                context = context,
                pdfFile = pdfFile,
                originalFileName = pdfFile.name
            )
        } catch (e: Throwable) {
            Log.e("ReceiptScannerService", "Fehler beim Verarbeiten des Kassenbon-PDFs via PdfReceiptHelper", e)
            Pair(emptyList<Product>(), null)
        }

        val effectiveDate = emailDate ?: System.currentTimeMillis()
        val productsWithMeta = rawProducts.map { product ->
            product.copy(
                purchaseDate = product.purchaseDate ?: effectiveDate,
                supermarket = product.supermarket ?: supermarket,
                rawText = product.rawText?.ifBlank { product.name } ?: product.name
            )
        }
        val products = com.example.myapplication.ReceiptImportSanitizer.runEightStagePipeline(context, productsWithMeta, apiKey)

        if (products.isNotEmpty()) {
            val unconfirmedItems = products.map { prod ->
                UnconfirmedReceiptItem(
                    rawText = prod.rawText?.ifBlank { prod.name } ?: prod.name,
                    suggestedName = prod.name,
                    price = prod.price,
                    quantity = prod.quantity,
                    category = prod.category,
                    unit = prod.unit,
                    sourceFile = pdfFile.name,
                    purchaseDate = prod.purchaseDate ?: System.currentTimeMillis(), // FIX: Kaufdatum durchreichen
                    supermarket = prod.supermarket // FIX: Supermarkt durchreichen
                )
            }
            UnconfirmedReceiptsRepository.addItems(unconfirmedItems)
        }

        products
    }

    private data class GeminiNameCorrectionResponse(
        val corrections: Map<String, String> = emptyMap()
    )

    private data class GeminiProductItem(
        val name: String = "",
        val quantity: Int = 1,
        val price: Double = 0.0
    )
}
