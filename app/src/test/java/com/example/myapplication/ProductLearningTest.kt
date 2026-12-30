package com.example.myapplication

import com.example.myapplication.data.FridgeItemDao
import com.example.myapplication.data.LearningEntry
import com.example.myapplication.data.ProductLearningHelper
import com.example.myapplication.data.UserLearnedCorrection
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ProductLearningTest {

    @Test
    fun testManualCorrectionOverwritesAiCorrection() = runBlocking {
        val dao = mockk<FridgeItemDao>(relaxed = true)
        val learningStore = mutableMapOf<String, LearningEntry>()
        val userLearnedStore = mutableMapOf<String, UserLearnedCorrection>()

        coEvery { dao.getLearningEntry(any()) } answers { learningStore[firstArg()] }
        coEvery { dao.insertLearningEntry(any()) } answers {
            val entry = firstArg<LearningEntry>()
            learningStore[entry.rawName] = entry
        }
        coEvery { dao.insertUserLearnedCorrection(any()) } answers {
            val correction = firstArg<UserLearnedCorrection>()
            userLearnedStore[correction.receiptRawText] = correction
        }

        // 1. KI-Korrektur: "Bautz.Senf" -> "Bautzner Senf Mittelscharf" (Kategorie: "Saucen & Gewürze")
        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "Bautz.Senf",
            correctedName = "Bautzner Senf Mittelscharf",
            category = "Saucen & Gewürze",
            storageLocation = "Vorratskammer",
            unit = "Glas"
        )

        val aiResult = ProductLearningHelper.getLearnedCorrection(dao, "Bautz.Senf")
        assertNotNull(aiResult)
        assertEquals("Bautzner Senf Mittelscharf", aiResult?.correctedName)

        // 2. Händische Nachkorrektur überschreibt die KI-Korrektur: -> "Bautzner Senf" (Kategorie: "Feinkost", Lagerort: "Kühlschrank")
        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "Bautz.Senf",
            correctedName = "Bautzner Senf",
            category = "Feinkost",
            storageLocation = "Kühlschrank",
            unit = "Becher"
        )

        val manualResult = ProductLearningHelper.getLearnedCorrection(dao, "Bautz.Senf")
        assertNotNull(manualResult)
        assertEquals("Bautzner Senf", manualResult?.correctedName)
        assertEquals("Feinkost", manualResult?.category)
        assertEquals("Kühlschrank", manualResult?.storageLocation)
        assertEquals("Becher", manualResult?.unit)
    }

    @Test
    fun testEditItemCorrectionRecognizedInReceiptImport() = runBlocking {
        val dao = mockk<FridgeItemDao>(relaxed = true)
        val learningStore = mutableMapOf<String, LearningEntry>()

        coEvery { dao.getLearningEntry(any()) } answers { learningStore[firstArg()] }
        coEvery { dao.insertLearningEntry(any()) } answers {
            val entry = firstArg<LearningEntry>()
            learningStore[entry.rawName] = entry
        }

        // Korrektur in "Artikel bearbeiten": "H-Milch 1.5%" -> "Haltbare Vollmilch", "Milchprodukte", "Vorratskammer", "Packung"
        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "H-Milch 1.5%",
            correctedName = "Haltbare Vollmilch",
            category = "Milchprodukte",
            storageLocation = "Vorratskammer",
            unit = "Packung"
        )

        // Nächster Bon-Import mit "H-Milch 1.5%"
        val importResult = ProductLearningHelper.getLearnedCorrection(dao, "H-Milch 1.5%")
        assertNotNull(importResult)
        assertEquals("Haltbare Vollmilch", importResult?.correctedName)
        assertEquals("Milchprodukte", importResult?.category)
        assertEquals("Vorratskammer", importResult?.storageLocation)
        assertEquals("Packung", importResult?.unit)
    }

    @Test
    fun testDifferentBarcodesNotMixedAcrossSameName() = runBlocking {
        val dao = mockk<FridgeItemDao>(relaxed = true)
        val learningStore = mutableMapOf<String, LearningEntry>()

        coEvery { dao.getLearningEntry(any()) } answers { learningStore[firstArg()] }
        coEvery { dao.insertLearningEntry(any()) } answers {
            val entry = firstArg<LearningEntry>()
            learningStore[entry.rawName] = entry
        }

        // Korrektur für Produkt A mit Barcode "40001"
        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "Bio Apfelsaft",
            correctedName = "Bio Apfelsaft Naturtrüb",
            barcode = "40001"
        )

        // Abfrage für Produkt B mit gleichem Namen "Bio Apfelsaft", aber anderem Barcode "40002"
        val resultProductB = ProductLearningHelper.getLearnedCorrection(
            dao = dao,
            rawName = "Bio Apfelsaft",
            barcode = "40002"
        )

        // Barcode-Schutz greift: Namensgleicher Treffer für Barcode "40001" wird NICHT für Barcode "40002" übernommen!
        assertNull(resultProductB)

        // Abfrage für Produkt A mit passendem Barcode "40001" greift
        val resultProductA = ProductLearningHelper.getLearnedCorrection(
            dao = dao,
            rawName = "Bio Apfelsaft",
            barcode = "40001"
        )
        assertNotNull(resultProductA)
        assertEquals("Bio Apfelsaft Naturtrüb", resultProductA?.correctedName)
    }
}
