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
}
