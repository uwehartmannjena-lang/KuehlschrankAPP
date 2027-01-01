package com.example.myapplication.data

import com.example.myapplication.ReceiptImportSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ProductLearningHelper {

    // FIX: Herkunfts-/Prioritätsmodell für Lernkorrekturen (MANUAL überschreibt AI, AI darf MANUAL nicht überschreiben)
    enum class CorrectionSource(val priority: Int, val key: String) {
        AI(1, "AI"),
        MANUAL(2, "MANUAL");

        companion object {
            fun fromKey(key: String?): CorrectionSource {
                return if (key.equals(AI.key, ignoreCase = true)) AI else MANUAL
            }
        }
    }

    data class LearnedProductData(
        val correctedName: String,
        val category: String? = null,
        val storageLocation: String? = null,
        val unit: String? = null,
        val imageUrl: String? = null,
        val barcode: String? = null,
        val packSize: Double? = null
    )

    suspend fun learnProductCorrection(
        dao: FridgeItemDao,
        rawName: String,
        correctedName: String,
        category: String? = null,
        storageLocation: String? = null,
        unit: String? = null,
        barcode: String? = null,
        imageUrl: String? = null,
        packSize: Double? = null,
        // FIX: Herkunftsparameter (Standard MANUAL), um KI-Korrekturen niedriger zu priorisieren
        source: CorrectionSource = CorrectionSource.MANUAL
    ) = withContext(Dispatchers.IO) {
        val cleanRaw = rawName.trim()
        val cleanCorrected = correctedName.trim()
        val cleanBarcode = barcode?.trim()?.takeIf { it.isNotBlank() }
        val cleanCategory = category?.trim()?.takeIf { it.isNotBlank() }
        val cleanStorage = storageLocation?.trim()?.takeIf { it.isNotBlank() }
        val cleanUnit = unit?.trim()?.takeIf { it.isNotBlank() }
        val cleanImage = imageUrl?.trim()?.takeIf { it.isNotBlank() }

        if (cleanCorrected.isBlank()) return@withContext
        if (cleanRaw.isBlank() && cleanBarcode == null) return@withContext

        val effectivePackSize = packSize ?: PackSizeParser.parsePackSize(cleanCorrected)?.count ?: PackSizeParser.parsePackSize(cleanRaw)?.count

        val nameChanged = cleanRaw.isNotBlank() && !cleanRaw.equals(cleanCorrected, ignoreCase = true)
        val hasCustomFields = cleanCategory != null || cleanStorage != null || cleanUnit != null || cleanBarcode != null || cleanImage != null || effectivePackSize != null
        if (!nameChanged && !hasCustomFields) return@withContext

        val effectiveRaw = if (cleanRaw.isNotBlank()) cleanRaw else cleanBarcode!!

        val existingLearning = dao.getLearningEntry(effectiveRaw)
        // FIX: Manuelle Korrekturen dürfen nicht von KI-Korrekturen (niedrigere Priorität) überschrieben werden
        if (existingLearning != null && CorrectionSource.fromKey(existingLearning.source).priority > source.priority) {
            return@withContext
        }
        val existingCorrections = dao.getAllUserLearnedCorrectionsSync()
        val existingManualRaw = existingCorrections.firstOrNull {
            it.receiptRawText.equals(effectiveRaw, ignoreCase = true) &&
                CorrectionSource.fromKey(it.source).priority > source.priority
        }
        if (existingManualRaw != null) {
            return@withContext
        }

        val updatedLearning = LearningEntry(
            rawName = effectiveRaw,
            correctedName = cleanCorrected,
            defaultStorageLocation = cleanStorage ?: existingLearning?.defaultStorageLocation,
            defaultCategory = cleanCategory ?: existingLearning?.defaultCategory,
            defaultImageUrl = cleanImage ?: existingLearning?.defaultImageUrl,
            defaultBarcode = cleanBarcode ?: existingLearning?.defaultBarcode,
            defaultUnit = cleanUnit ?: existingLearning?.defaultUnit,
            defaultPackSize = effectivePackSize ?: existingLearning?.defaultPackSize,
            usageCount = (existingLearning?.usageCount ?: 0) + 1,
            source = source.key
        )
        dao.insertLearningEntry(updatedLearning)

        val userLearned = UserLearnedCorrection(
            receiptRawText = effectiveRaw,
            correctedName = cleanCorrected,
            imageUrl = cleanImage ?: existingLearning?.defaultImageUrl,
            eanCode = cleanBarcode ?: existingLearning?.defaultBarcode,
            timestamp = System.currentTimeMillis(),
            source = source.key
        )
        dao.insertUserLearnedCorrection(userLearned)

        if (cleanBarcode != null && cleanBarcode != effectiveRaw) {
            val existingManualBarcode = existingCorrections.firstOrNull {
                (it.receiptRawText.equals(cleanBarcode, ignoreCase = true) || it.eanCode == cleanBarcode) &&
                    CorrectionSource.fromKey(it.source).priority > source.priority
            }
            if (existingManualBarcode == null) {
                val barcodeLearned = UserLearnedCorrection(
                    receiptRawText = cleanBarcode,
                    correctedName = cleanCorrected,
                    imageUrl = cleanImage ?: existingLearning?.defaultImageUrl,
                    eanCode = cleanBarcode,
                    timestamp = System.currentTimeMillis(),
                    source = source.key
                )
                dao.insertUserLearnedCorrection(barcodeLearned)
                ReceiptImportSanitizer.addLearnedCorrection(cleanBarcode, cleanCorrected, cleanBarcode)
            }
        }

        ReceiptImportSanitizer.addLearnedCorrection(effectiveRaw, cleanCorrected, cleanBarcode)
    }

    // FIX: Liest ausschließlich manuelle Benutzerkorrekturen (MANUAL > AI), zuerst per EAN, dann per Rohname
    suspend fun getManualCorrection(
        dao: FridgeItemDao,
        rawName: String?,
        barcode: String? = null
    ): LearnedProductData? = withContext(Dispatchers.IO) {
        val cleanBarcode = barcode?.trim()?.takeIf { it.isNotBlank() }
        val cleanRaw = rawName?.trim()?.takeIf { it.isNotBlank() }
        val allCorrections = dao.getAllUserLearnedCorrectionsSync()
            .filter { CorrectionSource.fromKey(it.source) == CorrectionSource.MANUAL }
            .sortedByDescending { it.timestamp }

        // 1. Barcode-Lookup (100% Priorität)
        if (cleanBarcode != null) {
            val barcodeEntry = dao.getLearningEntry(cleanBarcode)
            if (barcodeEntry != null &&
                barcodeEntry.correctedName.isNotBlank() &&
                CorrectionSource.fromKey(barcodeEntry.source) == CorrectionSource.MANUAL
            ) {
                val parsedPack = PackSizeParser.parsePackSize(barcodeEntry.correctedName)
                return@withContext LearnedProductData(
                    correctedName = barcodeEntry.correctedName,
                    category = barcodeEntry.defaultCategory,
                    storageLocation = barcodeEntry.defaultStorageLocation,
                    unit = barcodeEntry.defaultUnit ?: parsedPack?.unit,
                    imageUrl = barcodeEntry.defaultImageUrl,
                    barcode = cleanBarcode,
                    packSize = barcodeEntry.defaultPackSize ?: parsedPack?.count
                )
            }
            val barcodeCorrection = allCorrections.firstOrNull { it.eanCode == cleanBarcode }
            if (barcodeCorrection != null && barcodeCorrection.correctedName.isNotBlank()) {
                val parsedPack = PackSizeParser.parsePackSize(barcodeCorrection.correctedName)
                return@withContext LearnedProductData(
                    correctedName = barcodeCorrection.correctedName,
                    imageUrl = barcodeCorrection.imageUrl,
                    barcode = cleanBarcode,
                    unit = parsedPack?.unit,
                    packSize = parsedPack?.count
                )
            }
        }

        // 2. RawName-Lookup mit Barcode-Schutz
        if (cleanRaw != null) {
            val nameEntry = dao.getLearningEntry(cleanRaw)
            if (nameEntry != null &&
                nameEntry.correctedName.isNotBlank() &&
                CorrectionSource.fromKey(nameEntry.source) == CorrectionSource.MANUAL
            ) {
                val learnedBarcode = nameEntry.defaultBarcode?.trim()?.takeIf { it.isNotBlank() }
                if (learnedBarcode != null && cleanBarcode != null && learnedBarcode != cleanBarcode) {
                    return@withContext null
                }
                val parsedPack = PackSizeParser.parsePackSize(nameEntry.correctedName) ?: PackSizeParser.parsePackSize(cleanRaw)
                return@withContext LearnedProductData(
                    correctedName = nameEntry.correctedName,
                    category = nameEntry.defaultCategory,
                    storageLocation = nameEntry.defaultStorageLocation,
                    unit = nameEntry.defaultUnit ?: parsedPack?.unit,
                    imageUrl = nameEntry.defaultImageUrl,
                    barcode = learnedBarcode ?: cleanBarcode,
                    packSize = nameEntry.defaultPackSize ?: parsedPack?.count
                )
            }

            val nameCorrection = allCorrections.firstOrNull {
                it.receiptRawText.equals(cleanRaw, ignoreCase = true)
            }
            if (nameCorrection != null && nameCorrection.correctedName.isNotBlank()) {
                val learnedEan = nameCorrection.eanCode?.trim()?.takeIf { it.isNotBlank() }
                if (learnedEan != null && cleanBarcode != null && learnedEan != cleanBarcode) {
                    return@withContext null
                }
                val parsedPack = PackSizeParser.parsePackSize(nameCorrection.correctedName) ?: PackSizeParser.parsePackSize(cleanRaw)
                return@withContext LearnedProductData(
                    correctedName = nameCorrection.correctedName,
                    imageUrl = nameCorrection.imageUrl,
                    barcode = learnedEan ?: cleanBarcode,
                    unit = parsedPack?.unit,
                    packSize = parsedPack?.count
                )
            }
        }

        null
    }

    suspend fun getLearnedCorrection(
        dao: FridgeItemDao,
        rawName: String?,
        barcode: String? = null
    ): LearnedProductData? = withContext(Dispatchers.IO) {
        // FIX: Manuelle Korrekturen (MANUAL) immer vor KI-Korrekturen (AI) priorisieren
        getManualCorrection(dao, rawName, barcode)?.let { return@withContext it }

        val cleanBarcode = barcode?.trim()?.takeIf { it.isNotBlank() }
        val cleanRaw = rawName?.trim()?.takeIf { it.isNotBlank() }
        val sortedCorrections = dao.getAllUserLearnedCorrectionsSync()
            .sortedWith(compareByDescending<UserLearnedCorrection> { CorrectionSource.fromKey(it.source).priority }.thenByDescending { it.timestamp })

        // 1. Barcode-Lookup (100% Priorität)
        if (cleanBarcode != null) {
            val barcodeEntry = dao.getLearningEntry(cleanBarcode)
            if (barcodeEntry != null && barcodeEntry.correctedName.isNotBlank()) {
                val parsedPack = PackSizeParser.parsePackSize(barcodeEntry.correctedName)
                return@withContext LearnedProductData(
                    correctedName = barcodeEntry.correctedName,
                    category = barcodeEntry.defaultCategory,
                    storageLocation = barcodeEntry.defaultStorageLocation,
                    unit = barcodeEntry.defaultUnit ?: parsedPack?.unit,
                    imageUrl = barcodeEntry.defaultImageUrl,
                    barcode = cleanBarcode,
                    packSize = barcodeEntry.defaultPackSize ?: parsedPack?.count
                )
            }
            val barcodeCorrection = sortedCorrections.firstOrNull { it.eanCode == cleanBarcode }
            if (barcodeCorrection != null && barcodeCorrection.correctedName.isNotBlank()) {
                val parsedPack = PackSizeParser.parsePackSize(barcodeCorrection.correctedName)
                return@withContext LearnedProductData(
                    correctedName = barcodeCorrection.correctedName,
                    imageUrl = barcodeCorrection.imageUrl,
                    barcode = cleanBarcode,
                    unit = parsedPack?.unit,
                    packSize = parsedPack?.count
                )
            }
        }

        // 2. RawName-Lookup mit Barcode-Schutz
        if (cleanRaw != null) {
            val nameEntry = dao.getLearningEntry(cleanRaw)
            if (nameEntry != null && nameEntry.correctedName.isNotBlank()) {
                val learnedBarcode = nameEntry.defaultBarcode?.trim()?.takeIf { it.isNotBlank() }
                if (learnedBarcode != null && cleanBarcode != null && learnedBarcode != cleanBarcode) {
                    return@withContext null
                }
                val parsedPack = PackSizeParser.parsePackSize(nameEntry.correctedName) ?: PackSizeParser.parsePackSize(cleanRaw)
                return@withContext LearnedProductData(
                    correctedName = nameEntry.correctedName,
                    category = nameEntry.defaultCategory,
                    storageLocation = nameEntry.defaultStorageLocation,
                    unit = nameEntry.defaultUnit ?: parsedPack?.unit,
                    imageUrl = nameEntry.defaultImageUrl,
                    barcode = learnedBarcode ?: cleanBarcode,
                    packSize = nameEntry.defaultPackSize ?: parsedPack?.count
                )
            }

            val nameCorrection = sortedCorrections.firstOrNull {
                it.receiptRawText.equals(cleanRaw, ignoreCase = true)
            }
            if (nameCorrection != null && nameCorrection.correctedName.isNotBlank()) {
                val learnedEan = nameCorrection.eanCode?.trim()?.takeIf { it.isNotBlank() }
                if (learnedEan != null && cleanBarcode != null && learnedEan != cleanBarcode) {
                    return@withContext null
                }
                val parsedPack = PackSizeParser.parsePackSize(nameCorrection.correctedName) ?: PackSizeParser.parsePackSize(cleanRaw)
                return@withContext LearnedProductData(
                    correctedName = nameCorrection.correctedName,
                    imageUrl = nameCorrection.imageUrl,
                    barcode = learnedEan ?: cleanBarcode,
                    unit = parsedPack?.unit,
                    packSize = parsedPack?.count
                )
            }
        }

        // 3. Direkter Parser-Fallback bei bekannten Stückzahl-Mustern (z. B. "Aufbackbrötchen 6 Stk.")
        val parsedDirect = PackSizeParser.parsePackSize(cleanRaw)
        if (parsedDirect != null) {
            return@withContext LearnedProductData(
                correctedName = cleanRaw!!,
                unit = parsedDirect.unit,
                packSize = parsedDirect.count
            )
        }

        null
    }

    // FIX: Wendet manuelle Korrekturen (EAN vor Rohname, MANUAL > AI) einheitlich auf KI-Ergebnisse an
    suspend fun applyManualCorrectionsToProducts(
        dao: FridgeItemDao,
        products: List<Product>
    ): List<Product> = withContext(Dispatchers.IO) {
        products.map { p ->
            val manual = getManualCorrection(
                dao = dao,
                rawName = p.rawText ?: p.name,
                barcode = p.barcode
            )
            if (manual != null) {
                p.copy(
                    name = manual.correctedName.ifBlank { p.name },
                    category = manual.category?.takeIf { it.isNotBlank() } ?: p.category,
                    defaultStorage = manual.storageLocation?.takeIf { it.isNotBlank() } ?: p.defaultStorage,
                    unit = manual.unit?.takeIf { it.isNotBlank() } ?: p.unit,
                    barcode = manual.barcode?.takeIf { it.isNotBlank() } ?: p.barcode,
                    imageUrl = manual.imageUrl?.takeIf { it.isNotBlank() } ?: p.imageUrl,
                    confidence = 1.0f
                )
            } else {
                p
            }
        }
    }

    // FIX: Wendet manuelle Korrekturen auch für FridgeViewModel/ImportPreviewDialog an und erhält die EAN aus dem Original-Artikel
    suspend fun applyManualCorrectionsForImportPreview(
        dao: FridgeItemDao,
        originalItems: List<FridgeItem>,
        aiProducts: List<Product>,
        matchOriginal: (MutableList<FridgeItem>, Product) -> FridgeItem?
    ): List<Product> = withContext(Dispatchers.IO) {
        val remaining = originalItems.toMutableList()
        val rawRegex = Regex("""RAW:([^@#]+)""")
        aiProducts.map { p ->
            val matchedOriginal = matchOriginal(remaining, p)
            // FIX: Das Original (nicht die KI) entscheidet über ID, EAN und Rohtext.
            val effectiveBarcode = matchedOriginal?.barcode?.takeIf { it.isNotBlank() }
                ?: p.barcode?.takeIf { it.isNotBlank() }
            val effectiveRaw = matchedOriginal?.notes?.let { rawRegex.find(it)?.groupValues?.get(1)?.trim() }
                ?.takeIf { it.isNotBlank() }
                ?: p.rawText?.takeIf { it.isNotBlank() }
                ?: matchedOriginal?.name
                ?: p.name
            val identified = p.copy(id = matchedOriginal?.id ?: p.id, barcode = effectiveBarcode, rawText = effectiveRaw)
            val manual = getManualCorrection(
                dao = dao,
                rawName = effectiveRaw,
                barcode = effectiveBarcode
            )
            if (manual != null) {
                identified.copy(
                    name = manual.correctedName.ifBlank { p.name },
                    category = manual.category?.takeIf { it.isNotBlank() } ?: p.category,
                    defaultStorage = manual.storageLocation?.takeIf { it.isNotBlank() } ?: p.defaultStorage,
                    unit = manual.unit?.takeIf { it.isNotBlank() } ?: p.unit,
                    barcode = manual.barcode?.takeIf { it.isNotBlank() } ?: effectiveBarcode,
                    imageUrl = manual.imageUrl?.takeIf { it.isNotBlank() } ?: p.imageUrl,
                    confidence = 1.0f
                )
            } else {
                identified
            }
        }
    }
}
