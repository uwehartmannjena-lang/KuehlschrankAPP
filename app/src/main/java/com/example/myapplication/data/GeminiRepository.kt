// FIX: Kassenbon-Bilder für Gemini zur Akkuschonung herunterskaliert
// FIX: CameraX Pipeline optimiert und speicherschonend an On-Device KI (Gemini Nano) angebunden.
// FIX: NPU-Auslastungs-Check für lokalen Gemini Nano Scan integriert
package com.example.myapplication.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.widget.Toast
import com.example.myapplication.AppLogger
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.ai.client.generativeai.type.generationConfig
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Status der lokalen NPU / AICore (Gemini Nano) Hardware-Verfügbarkeit.
 */
enum class NpuAvailabilityStatus {
    READY,
    DOWNLOADING_DELTA_UPDATE,
    NPU_OVERLOADED_OR_THERMAL_THROTTLING,
    UNAVAILABLE
}

class GeminiRepository(
    private val context: Context? = null,
    private val apiKey: String? = null
) {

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
    private val gson = Gson()
    @Volatile
    var lastUsedLocalGeminiNano: Boolean = false
        private set

    // FIX: Echter lokaler On-Device Gemini-Nano-Aufruf über ML Kit GenAI Prompt API (AICore) – komplett ohne API-Key.
    private suspend fun runLocalGeminiNano(prompt: String, bitmap: Bitmap? = null): String {
        lastUsedLocalGeminiNano = false
        val client = try {
            Generation.getClient()
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            AppLogger.log(
                AppLogger.Level.WARN,
                AppLogger.Category.PARSER,
                "Gemini Nano Client nicht initialisierbar (${t.javaClass.simpleName}) – Offline-Fallback aktiv"
            )
            return ""
        }
        return try {
            val status = client.checkStatus()
            when (status) {
                FeatureStatus.AVAILABLE -> {
                    val request = if (bitmap != null) {
                        generateContentRequest(ImagePart(bitmap), TextPart(prompt)) {
                            temperature = 0.1f
                        }
                    } else {
                        generateContentRequest(TextPart(prompt)) {
                            temperature = 0.1f
                        }
                    }
                    val response = client.generateContent(request)
                    val out = response.candidates.firstOrNull()?.text.orEmpty()
                    if (out.isNotBlank()) {
                        lastUsedLocalGeminiNano = true
                    } else {
                        AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Gemini Nano lieferte leere Antwort – Offline-Fallback aktiv")
                    }
                    out
                }
                FeatureStatus.DOWNLOADABLE -> {
                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Gemini Nano Status=DOWNLOADABLE (Modell noch nicht geladen) – Offline-Fallback aktiv")
                    ""
                }
                FeatureStatus.DOWNLOADING -> {
                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Gemini Nano Status=DOWNLOADING (Download läuft) – Offline-Fallback aktiv")
                    ""
                }
                else -> {
                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.PARSER, "Gemini Nano Status=UNAVAILABLE ($status) – Offline-Fallback aktiv")
                    ""
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            AppLogger.log(
                AppLogger.Level.WARN,
                AppLogger.Category.PARSER,
                "Gemini Nano Inferenz fehlgeschlagen (${t.javaClass.simpleName}: ${t.message ?: "unbekannt"}) – Offline-Fallback aktiv"
            )
            ""
        } finally {
            runCatching { client.close() }
        }
    }

    fun isGeminiNanoSupported(context: Context? = this.context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return false
        }
        val targetContext = context ?: return false
        val hasAiCorePackage = try {
            val pm = targetContext.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo("com.google.android.aicore", PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo("com.google.android.aicore", 0)
            }
            appInfo.enabled
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }

        val hasEdgeSdk = try {
            Class.forName("com.google.ai.edge.aicore.AiCore") != null ||
            Class.forName("com.google.android.apps.aicore.client.api.AiCoreClient") != null
        } catch (_: Throwable) {
            false
        }

        return hasAiCorePackage || hasEdgeSdk
    }

    /**
     * Prüft vor dem Start des lokalen Gemini Nano Modells via Google AI Edge SDK / AICore
     * die NPU-Auslastung, den thermischen Status sowie den Modell-Download-Status (Delta-Update).
     */
    fun checkNpuAndModelAvailability(context: Context? = this.context): NpuAvailabilityStatus {
        val targetContext = context ?: return NpuAvailabilityStatus.UNAVAILABLE
        if (!isGeminiNanoSupported(targetContext)) {
            return NpuAvailabilityStatus.UNAVAILABLE
        }

        try {
            // 1. Thermische & Speicher-Überlastung (NPU Throttling) prüfen
            val powerManager = targetContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
                if (powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
                    Log.w("GeminiRepository", "NPU-Auslastung kritisch (Thermal Status >= SEVERE). Wechsle zu Cloud-Fallback.")
                    return NpuAvailabilityStatus.NPU_OVERLOADED_OR_THERMAL_THROTTLING
                }
            }

            val activityManager = targetContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (activityManager != null) {
                val memInfo = ActivityManager.MemoryInfo()
                activityManager.getMemoryInfo(memInfo)
                if (memInfo.lowMemory) {
                    Log.w("GeminiRepository", "Wenig Systemspeicher für NPU-Inferenz. Wechsle zu Cloud-Fallback.")
                    return NpuAvailabilityStatus.NPU_OVERLOADED_OR_THERMAL_THROTTLING
                }
            }

            // 2. Google AI Edge SDK / AICore Feature- & Delta-Download-Status prüfen
            try {
                val generativeModelClass = Class.forName("com.google.ai.edge.aicore.GenerativeModel")
                val checkMethod = generativeModelClass.methods.firstOrNull { it.name == "checkAvailability" || it.name == "getFeatureStatus" }
                if (checkMethod != null) {
                    val statusResult = checkMethod.invoke(null)?.toString() ?: ""
                    if (statusResult.contains("DOWNLOADING", ignoreCase = true) ||
                        statusResult.contains("DOWNLOADABLE", ignoreCase = true)
                    ) {
                        return NpuAvailabilityStatus.DOWNLOADING_DELTA_UPDATE
                    }
                    if (statusResult.contains("BUSY", ignoreCase = true) ||
                        statusResult.contains("UNAVAILABLE", ignoreCase = true)
                    ) {
                        return NpuAvailabilityStatus.NPU_OVERLOADED_OR_THERMAL_THROTTLING
                    }
                }
            } catch (_: Throwable) {
                // Fallback auf lokale Systemprüfung falls AICore-Reflection nicht greift
            }

            return NpuAvailabilityStatus.READY
        } catch (e: Exception) {
            Log.e("GeminiRepository", "Fehler beim NPU-Verfügbarkeits-Check", e)
            return NpuAvailabilityStatus.UNAVAILABLE
        }
    }

    private fun notifyUserFallback(message: String) {
        val targetContext = context ?: return
        try {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(targetContext, message, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.w("GeminiRepository", "Konnte Nutzer-Hinweis nicht anzeigen: $message", e)
        }
    }

    suspend fun analyzeReceipt(bitmap: Bitmap): List<Product> = withContext(Dispatchers.IO) {
        val model = generativeModel
        val npuStatus = checkNpuAndModelAvailability(context)

        try {
            val prompt = """
                Du bist ein präziser Kassenbon-Analysator für eine deutsche Kühlschrank-App.
                Analysiere diesen Kassenbon.
                
                Ignoriere komplett: Summen, Steuern, Kartenzahlung, Rabatte, Pfand, Adressen und Müll.
                
                Extrahiere:
                1. Den Namen des Supermarkts (z.B. Kaufland, Lidl, Rewe, Edeka, Netto, Penny, dm, Rossmann).
                2. Das Kaufdatum (Format: DD.MM.YYYY).
                3. Alle gekauften Lebensmittel und Haushaltsartikel. Schreibe abgekürzte Artikel vollständig aus.
                4. Weise jedem Artikel eine Kategorie zu (z.B. Molkerei, Obst & Gemüse, Fleisch, Backwaren, Getränke, Haushalt, Drogerie).
                
                Gib das Ergebnis AUSSCHLIESSLICH als JSON-Objekt in folgendem Format zurück:
                {
                  "supermarket": "Name",
                  "date": "DD.MM.YYYY",
                  "items": [
                    {"quantity": 1, "name": "Müller Ayran", "price": 0.88, "category": "Molkerei"},
                    {"quantity": 2, "name": "Weihenstephan H-Milch 1,5%", "price": 2.22, "category": "Molkerei"}
                  ]
                }
            """.trimIndent()

            val scaledBitmap = scaleBitmapForGemini(bitmap, 1024)
            // FIX: Zuerst echten lokalen Gemini-Nano-Aufruf ohne API-Key versuchen; Cloud-Model nur als optionalen Fallback nutzen.
            val textResponse = when {
                model == null -> {
                    Log.d("GeminiRepository", "Lokale On-Device Gemini Nano Inferenz (Bild) via ML Kit Prompt API gestartet.")
                    runLocalGeminiNano(prompt, scaledBitmap)
                }
                npuStatus == NpuAvailabilityStatus.READY -> {
                    val localText = runLocalGeminiNano(prompt, scaledBitmap)
                    if (localText.isNotBlank()) {
                        localText
                    } else {
                        val inputContent = content {
                            image(scaledBitmap)
                            text(prompt)
                        }
                        model.generateContent(inputContent).text ?: ""
                    }
                }
                else -> {
                    val inputContent = content {
                        image(scaledBitmap)
                        text(prompt)
                    }
                    model.generateContent(inputContent).text ?: ""
                }
            }

            if (textResponse.isBlank()) {
                Log.d("GeminiRepository", "Keine Antwort von Modell oder On-Device Fallback erforderlich.")
                return@withContext emptyList()
            }

            Log.d("GeminiRepository", "Raw Gemini Receipt Response: $textResponse")
            
            val jsonStart = textResponse.indexOf("{")
            val jsonEnd = textResponse.lastIndexOf("}")
            
            if (jsonStart == -1 || jsonEnd == -1 || jsonEnd <= jsonStart) {
                Log.e("GeminiRepository", "Could not find valid JSON in receipt response")
                return@withContext emptyList()
            }
            
            val cleanResponse = textResponse.substring(jsonStart, jsonEnd + 1)
            Log.d("GeminiRepository", "Cleaned JSON: $cleanResponse")
            
            val result: GeminiReceipt = gson.fromJson(cleanResponse, GeminiReceipt::class.java)
            
            val purchaseDate = try {
                val sdf = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY)
                result.date?.let { sdf.parse(it)?.time }
            } catch (e: Exception) { null }

            result.items.map { 
                Product(
                    name = it.name,
                    price = it.price,
                    quantity = it.quantity,
                    rawText = it.name,
                    category = it.category ?: "Sonstiges",
                    supermarket = result.supermarket,
                    purchaseDate = purchaseDate
                )
            }
        } catch (e: Exception) {
            Log.e("GeminiRepository", "Fehler bei der Beleg-Analyse", e)
            emptyList()
        }
    }

    suspend fun analyzeReceiptText(
        rawOcrText: String,
        allowCloudFallback: Boolean = false,
        existingProducts: List<Product> = emptyList()
    ): List<Product> = withContext(Dispatchers.IO) {
        try {
            // FIX: Stabile Bonpositionen als reine, lokale Nummern referenzieren.
            // Keine EAN, internen UUIDs oder Bilder an das Modell übermitteln.
            val sourcePositions = gson.toJson(existingProducts.mapIndexed { index, product ->
                mapOf(
                    "sourceIndex" to index + 1,
                    "sourceText" to ReceiptReanalysisIdentity.sourceOf(product),
                    "price" to product.price,
                    "quantity" to product.quantity
                )
            })
            val prompt = """
                Korrigiere diesen fehlerhaften OCR-Kassenbon-Text für eine Kühlschrank-App.
                Erkenne echte Produktnamen (z.B. "SpreewH.apfelmus" -> "Spreewaldhof Apfelmus").
                Ignoriere Summen, Steuern und Rabatte.
                
                Gib AUSSCHLIESSLICH ein JSON-Objekt in folgendem Format zurück:
                {
                  "supermarket": "Unbekannt",
                  "date": "01.01.2024",
                  "items": [
                    {"quantity": 1, "name": "Korrigierter Name", "price": 0.0, "category": "Molkerei", "sourceIndex": 1, "sourceText": "Original-Rohtext"}
                  ]
                }
                
                Vorhandene Positionen: $sourcePositions
                Übernimm sourceIndex und sourceText aus dieser Liste unverändert für dieselbe Position.
                Für neu erkannte Positionen sourceIndex=null und sourceText als exakt kopierte vollständige OCR-Zeile.
                Verwechsle niemals gleich teure oder wiederholte Artikel. Erfinde keine neuen Zeilen.
                
                Text:
                $rawOcrText
            """.trimIndent()

            // FIX: Lokale Neuauswertung bleibt lokal; Cloud nur bei ausdrücklich erlaubtem Aufruf mit Schlüssel.
            val textResponse = ReceiptTextReanalysisPolicy.chooseResponse(
                allowCloudFallback = allowCloudFallback,
                local = { runLocalGeminiNano(prompt) },
                cloud = { generativeModel?.generateContent(prompt)?.text.orEmpty() }
            )

            if (textResponse.isBlank()) return@withContext emptyList()

            val jsonStart = textResponse.indexOf("{")
            val jsonEnd = textResponse.lastIndexOf("}")
            if (jsonStart == -1 || jsonEnd == -1 || jsonEnd <= jsonStart) return@withContext emptyList()

            val cleanResponse = textResponse.substring(jsonStart, jsonEnd + 1)
            val result: GeminiReceipt = gson.fromJson(cleanResponse, GeminiReceipt::class.java)
            val parsedDate = result.date?.takeIf { it.isNotBlank() }?.let {
                com.example.myapplication.KassenzettelParser.extractDateWithFlag(it).takeIf { (_, found) -> found }?.first
            } ?: com.example.myapplication.KassenzettelParser.extractDate(rawOcrText)

            val candidates = result.items.map {
                ReceiptReanalysisIdentity.Candidate(
                    sourceIndex = it.sourceIndex,
                    sourceText = it.sourceText,
                    product = Product(
                        name = it.name,
                        price = it.price,
                        quantity = it.quantity,
                        rawText = it.sourceText?.takeIf { raw -> raw.isNotBlank() } ?: it.name,
                        category = it.category ?: "Sonstiges",
                        supermarket = result.supermarket,
                        purchaseDate = parsedDate
                    )
                )
            }
            ReceiptReanalysisIdentity.reconcile(existingProducts, candidates, rawOcrText)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (e: Exception) {
            Log.w("GeminiRepository", "Beleg-Text-Analyse: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    suspend fun analyzeFridgePhoto(bitmaps: List<Bitmap>): List<Product> = withContext(Dispatchers.IO) {
        val model = generativeModel ?: return@withContext emptyList()
        try {
            if (bitmaps.isEmpty()) return@withContext emptyList()

            val prompt = """
                Du bist ein Vision-Experte für eine Kühlschrank-App. 
                Analysiere diese Fotos. Das Foto zeigt verschiedene Lebensmittelverpackungen, z.B. Aufschnitt, Käse, Gemüse oder Fertiggerichte.
                
                Lies ALLE Texte und Etiketten auf den Verpackungen, um die Produkte so genau wie möglich zu identifizieren (z.B. "Wiltmann Geflügel Salami XXL", "Herta Paprikahähnchen").
                Identifiziere alle erkennbaren Lebensmittel auf ALLEN Bildern und schätze deren Anzahl/Menge.
                Vermeide Duplikate, falls derselbe Artikel auf mehreren Bildern zu sehen ist.
                
                Extrahiere:
                1. Den exakten Namen des Artikels inklusive Marke (falls lesbar, z.B. "Herta Paprikahähnchen"). Wenn keine Marke lesbar ist, dann was es allgemein ist.
                2. Die Menge (Anzahl der Packungen).
                3. Eine passende Kategorie (z.B. Fleisch, Molkerei, Obst & Gemüse, Backwaren, Getränke).
                
                Antworte AUSSCHLIESSLICH im folgenden JSON-Format und schreibe KEINEN weiteren Text davor oder danach:
                {
                  "items": [
                    {"quantity": 1, "name": "Gurke", "category": "Obst & Gemüse"},
                    {"quantity": 2, "name": "Paprika", "category": "Obst & Gemüse"}
                  ]
                }
            """.trimIndent()

            Log.d("GeminiRepository", "Sending ${bitmaps.size} images to Gemini")
            val scaledBitmaps = bitmaps.map { scaleBitmapForGemini(it, 1024) }
            val inputContent = content {
                scaledBitmaps.forEach { image(it) }
                text(prompt)
            }

            val response = try {
                Log.d("GeminiRepository", "Sending request to Gemini 2.5 flash...")
                model.generateContent(inputContent)
            } catch (e: Exception) {
                Log.e("GeminiRepository", "Primary model failed", e)
                return@withContext emptyList()
            }

            val textResponse = response.text ?: ""
            Log.d("GeminiRepository", "Raw Gemini Response: $textResponse")
            
            // Sichere JSON-Extraktion für den Fall, dass das Modell noch zusätzlichen Text sendet
            val jsonStart = textResponse.indexOf("{")
            val jsonEnd = textResponse.lastIndexOf("}")
            
            if (jsonStart == -1 || jsonEnd == -1 || jsonEnd <= jsonStart) {
                Log.e("GeminiRepository", "Could not find valid JSON in response")
                return@withContext emptyList()
            }
            
            val cleanResponse = textResponse.substring(jsonStart, jsonEnd + 1)
            Log.d("GeminiRepository", "Cleaned JSON FridgeScan: $cleanResponse")
            
            val result: GeminiFridgeScan = gson.fromJson(cleanResponse, GeminiFridgeScan::class.java)

            Log.d("GeminiRepository", "Parsed ${result.items.size} items from JSON")

            result.items.map { 
                Product(
                    name = it.name,
                    price = 0.0,
                    quantity = it.quantity,
                    rawText = it.name,
                    category = it.category ?: "Sonstiges",
                    purchaseDate = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            Log.e("GeminiRepository", "Fehler bei der Foto-Analyse", e)
            emptyList()
        }
    }

    suspend fun getRecipeSuggestions(inventory: List<FridgeItem>, dietProfile: String): List<String> = withContext(Dispatchers.IO) {
        val model = generativeModel ?: return@withContext emptyList()
        try {
            if (inventory.isEmpty()) return@withContext emptyList()

            val inventoryText = inventory.joinToString("\n") { 
                "- ${it.name} (${it.quantity} ${it.unit}), läuft ab in ${getDaysRemaining(it.expiryDate)} Tagen"
            }

            val prompt = """
                Du bist ein kreativer Koch-Assistent für die App 'FridgeSave'.
                Hier ist mein aktueller Bestand im Kühlschrank:
                $inventoryText
                
                Mein Ernährungsprofil ist: $dietProfile
                
                Bitte schlage mir 3 leckere Gerichte vor, die ich heute kochen kann. 
                Priorisiere dabei unbedingt die Zutaten, die am baldsten ablaufen.
                
                Antworte AUSSCHLIESSLICH als JSON-Liste von Strings mit den Namen der Gerichte:
                ["Gericht 1", "Gericht 2", "Gericht 3"]
            """.trimIndent()

            val response = model.generateContent(prompt)
            val textResponse = response.text ?: ""
            
            val listType = object : TypeToken<List<String>>() {}.type
            gson.fromJson(textResponse, listType)
        } catch (e: Exception) {
            Log.e("GeminiRepository", "Fehler bei Rezept-Vorschlägen", e)
            emptyList()
        }
    }

    /**
     * Skaliert Kassenbon- und Artikelfotos ressourcen- und akkuschonend herunter.
     * Begrenzt die maximale Kantenlänge auf ca. 1024 Pixel und fängt Speicherüberläufe (OOM) sicher ab.
     */
    fun scaleBitmapForGemini(bitmap: Bitmap, maxDimension: Int = 1024): Bitmap {
        return try {
            val width = bitmap.width
            val height = bitmap.height
            if (width > maxDimension || height > maxDimension) {
                val scale = maxDimension.toFloat() / maxOf(width, height)
                val newWidth = (width * scale).toInt().coerceAtLeast(1)
                val newHeight = (height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
            } else {
                bitmap
            }
        } catch (oom: OutOfMemoryError) {
            Log.e("GeminiRepository", "Speicherüberlauf (OOM) beim Skalieren des Bildes für Gemini", oom)
            bitmap
        } catch (e: Exception) {
            Log.e("GeminiRepository", "Fehler beim Skalieren des Bildes für Gemini", e)
            bitmap
        }
    }

    private fun getDaysRemaining(expiryDate: Long?): Long {
        if (expiryDate == null) return 999
        // FIX: MHD-Berechnung auf lokale Kalendertage vereinheitlicht
        return ExpiryCalendar.daysRemaining(expiryDate).toLong()
    }

    private data class GeminiFridgeScan(
        val items: List<GeminiProduct> = emptyList()
    )

    private data class GeminiReceipt(
        val supermarket: String? = null,
        val date: String? = null,
        val items: List<GeminiProduct> = emptyList()
    )

    private data class GeminiProduct(
        val quantity: Int,
        val name: String,
        val price: Double = 0.0,
        val category: String? = null,
        @com.google.gson.annotations.SerializedName("sourceIndex") val sourceIndex: Int? = null,
        @com.google.gson.annotations.SerializedName("sourceText") val sourceText: String? = null
    )
}
