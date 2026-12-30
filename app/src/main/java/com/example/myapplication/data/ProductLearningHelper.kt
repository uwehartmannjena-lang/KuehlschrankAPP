package com.example.myapplication.data

import com.example.myapplication.ReceiptImportSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ProductLearningHelper {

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
        packSize: Double? = null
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
        val updatedLearning = LearningEntry(
            rawName = effectiveRaw,
            correctedName = cleanCorrected,
            defaultStorageLocation = cleanStorage ?: existingLearning?.defaultStorageLocation,
            defaultCategory = cleanCategory ?: existingLearning?.defaultCategory,
            defaultImageUrl = cleanImage ?: existingLearning?.defaultImageUrl,
            defaultBarcode = cleanBarcode ?: existingLearning?.defaultBarcode,
            defaultUnit = cleanUnit ?: existingLearning?.defaultUnit,
            defaultPackSize = effectivePackSize ?: existingLearning?.defaultPackSize,
            usageCount = (existingLearning?.usageCount ?: 0) + 1
        )
        dao.insertLearningEntry(updatedLearning)

        val userLearned = UserLearnedCorrection(
            receiptRawText = effectiveRaw,
            correctedName = cleanCorrected,
            imageUrl = cleanImage ?: existingLearning?.defaultImageUrl,
            eanCode = cleanBarcode ?: existingLearning?.defaultBarcode,
            timestamp = System.currentTimeMillis()
        )
        dao.insertUserLearnedCorrection(userLearned)

        if (cleanBarcode != null && cleanBarcode != effectiveRaw) {
            val barcodeLearned = UserLearnedCorrection(
                receiptRawText = cleanBarcode,
                correctedName = cleanCorrected,
                imageUrl = cleanImage ?: existingLearning?.defaultImageUrl,
                eanCode = cleanBarcode,
                timestamp = System.currentTimeMillis()
            )
            dao.insertUserLearnedCorrection(barcodeLearned)
        }

        ReceiptImportSanitizer.addLearnedCorrection(effectiveRaw, cleanCorrected, cleanBarcode)
        if (cleanBarcode != null && cleanBarcode != effectiveRaw) {
            ReceiptImportSanitizer.addLearnedCorrection(cleanBarcode, cleanCorrected, cleanBarcode)
        }
    }

    suspend fun getLearnedCorrection(
        dao: FridgeItemDao,
        rawName: String?,
        barcode: String? = null
    ): LearnedProductData? = withContext(Dispatchers.IO) {
        val cleanBarcode = barcode?.trim()?.takeIf { it.isNotBlank() }
        val cleanRaw = rawName?.trim()?.takeIf { it.isNotBlank() }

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
            val barcodeCorrection = dao.getAllUserLearnedCorrectionsSync().firstOrNull { it.eanCode == cleanBarcode }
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

            val nameCorrection = dao.getAllUserLearnedCorrectionsSync().firstOrNull {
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
}
