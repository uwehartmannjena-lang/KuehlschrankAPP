package com.example.myapplication

import com.example.myapplication.data.ConsumedItem
import com.example.myapplication.data.ConsumptionPattern
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.FridgeItemDao
import com.example.myapplication.data.LearningEntry
import com.example.myapplication.data.LocalImageStorage
import com.example.myapplication.data.OfferRepository
import com.example.myapplication.data.ProductLearningHelper
import com.example.myapplication.data.UserLearnedCorrection
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// FIX: Regressionstests für manuelle Korrektur-Priorität, Fake-Deals, atomare Teilmengenbuchung, sicheren Bildtausch und Room-Schemas
class SevenPointsRegressionTest {

    @Test
    fun manualCorrectionOverridesAiCorrectionByEanAndRawName() = runTest {
        val dao = mockk<FridgeItemDao>(relaxed = true)
        val ean = "4001234567890"
        coEvery { dao.getLearningEntry(ean) } returns LearningEntry(
            rawName = ean,
            correctedName = "KI Name",
            source = ProductLearningHelper.CorrectionSource.AI.key
        )
        coEvery { dao.getAllUserLearnedCorrectionsSync() } returns listOf(
            UserLearnedCorrection(
                receiptRawText = ean,
                correctedName = "KI Korrektur",
                eanCode = ean,
                timestamp = 200L,
                source = ProductLearningHelper.CorrectionSource.AI.key
            ),
            UserLearnedCorrection(
                receiptRawText = ean,
                correctedName = "Manueller Produktname",
                eanCode = ean,
                timestamp = 100L,
                source = ProductLearningHelper.CorrectionSource.MANUAL.key
            )
        )

        val manual = ProductLearningHelper.getManualCorrection(dao, rawName = "ROH TEXT", barcode = ean)
        assertNotNull(manual)
        assertEquals("Manueller Produktname", manual?.correctedName)

        val learned = ProductLearningHelper.getLearnedCorrection(dao, rawName = "ROH TEXT", barcode = ean)
        assertNotNull(learned)
        assertEquals("Manueller Produktname", learned?.correctedName)
    }

    @Test
    fun manualCorrectionDoesNotReturnAiOnlyEntry() = runTest {
        val dao = mockk<FridgeItemDao>(relaxed = true)
        coEvery { dao.getLearningEntry("ROH_MILCH") } returns LearningEntry(
            rawName = "ROH_MILCH",
            correctedName = "KI Milch",
            source = ProductLearningHelper.CorrectionSource.AI.key
        )
        coEvery { dao.getAllUserLearnedCorrectionsSync() } returns listOf(
            UserLearnedCorrection(
                receiptRawText = "ROH_MILCH",
                correctedName = "KI Milch",
                source = ProductLearningHelper.CorrectionSource.AI.key
            )
        )

        val manual = ProductLearningHelper.getManualCorrection(dao, rawName = "ROH_MILCH", barcode = null)
        assertNull(manual)
    }

    @Test
    fun fallbackOffersAreMarkedUnverifiedWithoutFakePriceOrTimestamp() {
        val offers = OfferRepository.getFallbackOffers("07743")
        assertTrue(offers.isNotEmpty())
        assertTrue(offers.all { !it.isVerified && it.price == 0.0 && it.validUntilTimestamp == 0L })
        val hasConfirmed = offers.any { it.isVerified && it.price > 0.0 && it.validUntilTimestamp > 0L }
        assertFalse(hasConfirmed)
    }

    @Test
    fun atomicPartialConsumeTwoRapidHalfBookingsYieldExactHistoryAndZeroRemainder() = runTest {
        var currentItem: FridgeItem? = FridgeItem(
            id = "item-1",
            name = "Vollmilch",
            quantity = 1.0,
            unit = "l",
            category = "Molkereiprodukte",
            kcal = 640,
            purchaseDate = 1000L
        )
        val consumedHistory = mutableListOf<ConsumedItem>()
        var storedPattern: ConsumptionPattern? = null

        val dao = mockk<FridgeItemDao>(relaxed = true)
        coEvery { dao.getItemById("item-1") } answers { currentItem }
        coEvery { dao.getConsumptionPattern("Vollmilch") } answers { storedPattern }
        coEvery { dao.insertConsumptionPattern(any()) } answers {
            storedPattern = firstArg()
        }
        coEvery { dao.insertConsumedItem(any()) } answers {
            consumedHistory.add(firstArg())
        }
        coEvery { dao.updateItem(any()) } answers {
            currentItem = firstArg()
        }
        coEvery { dao.deleteItem(any()) } answers {
            currentItem = null
        }
        coEvery { dao.consumePartialQuantityAtomic(any(), any(), any()) } coAnswers {
            callOriginal()
        }

        val first = dao.consumePartialQuantityAtomic("item-1", 0.5, now = 10_000L)
        assertNotNull(first)
        assertEquals(0.5, first!!.consumedAmount, 0.0001)
        assertEquals(0.5, first.remainingQuantity, 0.0001)
        assertFalse(first.depleted)

        val second = dao.consumePartialQuantityAtomic("item-1", 0.5, now = 10_500L)
        assertNotNull(second)
        assertEquals(0.5, second!!.consumedAmount, 0.0001)
        assertEquals(0.0, second.remainingQuantity, 0.0001)
        assertTrue(second.depleted)

        val third = dao.consumePartialQuantityAtomic("item-1", 0.5, now = 11_000L)
        assertNull(third)

        assertNull(currentItem)
        assertEquals(2, consumedHistory.size)
        assertEquals(1.0, consumedHistory.sumOf { it.quantity }, 0.0001)
    }

    @Test
    fun replaceFileAtomicallyKeepsOldImageWhenSourceIsInvalid() {
        val tempDir = kotlin.io.path.createTempDirectory(prefix = "img_test_").toFile()
        try {
            val target = File(tempDir, "existing.jpg").apply { writeText("OLD_VALID_IMAGE_BYTES") }
            val missingSource = File(tempDir, "missing.tmp")
            val emptySource = File(tempDir, "empty.tmp").apply { writeBytes(ByteArray(0)) }

            assertFalse(LocalImageStorage.replaceFileAtomically(missingSource, target))
            assertTrue(target.exists())
            assertEquals("OLD_VALID_IMAGE_BYTES", target.readText())

            assertFalse(LocalImageStorage.replaceFileAtomically(emptySource, target))
            assertTrue(target.exists())
            assertEquals("OLD_VALID_IMAGE_BYTES", target.readText())

            val validSource = File(tempDir, "new.tmp").apply { writeText("NEW_VALID_IMAGE_BYTES") }
            assertTrue(LocalImageStorage.replaceFileAtomically(validSource, target))
            assertTrue(target.exists())
            assertEquals("NEW_VALID_IMAGE_BYTES", target.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun requiredRoomSchemaJsonFilesExist() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".")
        val schemaRoot = if (File(projectRoot, "schemas").exists()) {
            File(projectRoot, "schemas")
        } else {
            File(projectRoot, "app/schemas")
        }
        val appSchema46 = File(schemaRoot, "com.example.myapplication.data.AppDatabase/46.json")
        val marketSchema8 = File(schemaRoot, "com.example.myapplication.data.MarketProductDatabase/8.json")

        assertTrue("Fehlendes Schema: ${appSchema46.absolutePath}", appSchema46.exists() && appSchema46.length() > 100)
        assertTrue("Fehlendes Schema: ${marketSchema8.absolutePath}", marketSchema8.exists() && marketSchema8.length() > 100)
    }

    @Test
    fun failedRefreshReturnsNullAndPreservesExistingLocalImage() = runTest {
        val tempDir = kotlin.io.path.createTempDirectory(prefix = "local_img_refresh_").toFile()
        val context = mockk<android.content.Context>(relaxed = true)
        io.mockk.every { context.applicationContext } returns context
        io.mockk.every { context.filesDir } returns tempDir

        try {
            val target = LocalImageStorage.getProductImageFile(context, "4001234567890", "Bio Milch")
            target.parentFile?.mkdirs()
            val originalBytes = byteArrayOf(
                0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
                0x00, 0x10, 'J'.code.toByte(), 'F'.code.toByte(),
                'I'.code.toByte(), 'F'.code.toByte(), 0x00, 0x01
            )
            target.writeBytes(originalBytes)
            val originalUri = target.toURI().toString()

            // Offline-Anzeige mit gespeicherter lokaler Datei funktioniert weiterhin
            val offlineUri = LocalImageStorage.getLocalImageUriIfPresent(context, "4001234567890", "Bio Milch")
            assertEquals(originalUri, offlineUri)

            val savedWithoutReplace = LocalImageStorage.saveImagePermanently(
                context = context,
                imageUrl = "http://127.0.0.1:1/unreachable.jpg",
                barcode = "4001234567890",
                name = "Bio Milch",
                forceReplace = false
            )
            assertEquals(originalUri, savedWithoutReplace)

            // Fehlgeschlagener Refresh liefert null (NICHT die rohe HTTP-URL) und lässt das Altbild intakt
            val failedRefresh = LocalImageStorage.saveImagePermanently(
                context = context,
                imageUrl = "http://127.0.0.1:1/broken.jpg",
                barcode = "4001234567890",
                name = "Bio Milch",
                forceReplace = true
            )
            assertNull(failedRefresh)
            assertTrue(target.exists())
            assertEquals(originalBytes.toList(), target.readBytes().toList())
            assertEquals(originalUri, LocalImageStorage.getLocalImageUriIfPresent(context, "4001234567890", "Bio Milch"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun incompleteDownloadLengthAndInvalidHeaderAreRejected() {
        // Exakte Länge ok, unvollständige/zu große/leere Länge verwerfen
        assertTrue(LocalImageStorage.isDownloadLengthValid(declaredLength = 1024L, actualLength = 1024L))
        assertTrue(LocalImageStorage.isDownloadLengthValid(declaredLength = -1L, actualLength = 512L))
        assertFalse(LocalImageStorage.isDownloadLengthValid(declaredLength = 1024L, actualLength = 512L))
        assertFalse(LocalImageStorage.isDownloadLengthValid(declaredLength = 1024L, actualLength = 2048L))
        assertFalse(LocalImageStorage.isDownloadLengthValid(declaredLength = 0L, actualLength = 0L))
        assertFalse(LocalImageStorage.isDownloadLengthValid(declaredLength = 10L * 1024L * 1024L, actualLength = 10L * 1024L * 1024L))

        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        val htmlHeader = "<!DOCTYPE ht".toByteArray()

        assertTrue(LocalImageStorage.hasValidImageHeaderBytes(jpegHeader))
        assertTrue(LocalImageStorage.hasValidImageHeaderBytes(pngHeader))
        assertFalse(LocalImageStorage.hasValidImageHeaderBytes(htmlHeader))
        assertFalse(LocalImageStorage.hasValidImageHeaderBytes(ByteArray(4)))
    }

    @Test
    fun manualCorrectionAppliesToBothReceiptScanAndImportPreviewPathsAndPreservesOriginalEan() = runTest {
        val ean = "4009998887776"
        val dao = mockk<FridgeItemDao>(relaxed = true)
        coEvery { dao.getLearningEntry(ean) } returns LearningEntry(
            rawName = ean,
            correctedName = "Meine Lieblings-Hafermilch",
            defaultCategory = "Getränke",
            defaultStorageLocation = "Kühlschrank",
            defaultUnit = "l",
            source = ProductLearningHelper.CorrectionSource.MANUAL.key
        )
        coEvery { dao.getLearningEntry(neq(ean)) } returns null
        coEvery { dao.getAllUserLearnedCorrectionsSync() } returns emptyList()

        // Weg 1: ReceiptScanViewModel (EAN vorhanden im Produkt)
        val aiProductWithEan = com.example.myapplication.data.Product(
            name = "KI Hafer Drink Generisch",
            price = 1.79,
            unit = "Stk",
            barcode = ean,
            rawText = "BIO HAFER DRK 1L"
        )
        val resolvedReceipt = ProductLearningHelper.applyManualCorrectionsToProducts(dao, listOf(aiProductWithEan))
        assertEquals("Meine Lieblings-Hafermilch", resolvedReceipt.single().name)
        assertEquals("l", resolvedReceipt.single().unit)
        assertEquals(ean, resolvedReceipt.single().barcode)
        assertEquals(1.0f, resolvedReceipt.single().confidence, 0.0001f)

        // Weg 2: FridgeViewModel / ImportPreviewDialog (KI lässt EAN leer -> Original-Artikel liefert EAN)
        val originalItem = FridgeItem(
            id = "orig-1",
            name = "BIO HAFER DRK 1L",
            quantity = 1.0,
            unit = "l",
            barcode = ean,
            notes = "RAW:BIO HAFER DRK 1L",
            purchaseDate = 1000L
        )
        val aiProductWithoutEan = com.example.myapplication.data.Product(
            id = originalItem.id,
            name = "KI Hafer Drink Generisch",
            price = 1.79,
            unit = "Stk",
            barcode = null,
            rawText = "BIO HAFER DRK 1L"
        )
        // FIX: Echter takeReceiptMatch-Matcher statt künstlichem removeFirstOrNull
        val resolvedPreview = ProductLearningHelper.applyManualCorrectionsForImportPreview(
            dao = dao,
            originalItems = listOf(originalItem),
            aiProducts = listOf(aiProductWithoutEan),
            matchOriginal = { list, product -> takeReceiptMatch(list, product) }
        )
        assertEquals("Meine Lieblings-Hafermilch", resolvedPreview.single().name)
        assertEquals("l", resolvedPreview.single().unit)
        assertEquals(ean, resolvedPreview.single().barcode)
        assertEquals(1.0f, resolvedPreview.single().confidence, 0.0001f)
    }

    @Test
    fun renamedAiPositionUsesRealMatcherAndKeepsManualEanInBothPreviews() = runTest {
        val dao = mockk<FridgeItemDao>(relaxed = true)
        val ean = "4001234567890"
        coEvery { dao.getLearningEntry(ean) } returns LearningEntry(
            rawName = ean,
            correctedName = "Mein Milchname",
            defaultBarcode = ean,
            source = ProductLearningHelper.CorrectionSource.MANUAL.key
        )
        coEvery { dao.getLearningEntry(neq(ean)) } returns null
        coEvery { dao.getAllUserLearnedCorrectionsSync() } returns emptyList()
        val original = FridgeItem(
            id = "bon-1",
            name = "Milch alt",
            price = 1.19,
            barcode = ean,
            notes = "RAW:MILCH 1L"
        )
        val asProduct = com.example.myapplication.data.Product(
            id = original.id,
            name = original.name,
            price = original.price,
            barcode = original.barcode,
            rawText = "MILCH 1L"
        )
        val ai = com.example.myapplication.data.ReceiptReanalysisIdentity.Candidate(
            1,
            "MILCH 1L",
            com.example.myapplication.data.Product(name = "Vollmilch neu", price = 1.19)
        )
        val resolved = com.example.myapplication.data.ReceiptReanalysisIdentity.reconcile(
            listOf(asProduct),
            listOf(ai),
            "MILCH 1L"
        )
        val scanner = ProductLearningHelper.applyManualCorrectionsToProducts(dao, resolved).single()
        val preview = ProductLearningHelper.applyManualCorrectionsForImportPreview(
            dao, listOf(original), resolved, ::takeReceiptMatch
        ).single()
        for (product in listOf(scanner, preview)) {
            assertEquals(original.id, product.id)
            assertEquals(ean, product.barcode)
            assertEquals("MILCH 1L", product.rawText)
            assertEquals("Mein Milchname", product.name)
        }
    }
}
