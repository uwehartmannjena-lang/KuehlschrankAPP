package com.example.myapplication

import com.example.myapplication.data.FridgeItemDao
import com.example.myapplication.data.LearningEntry
import com.example.myapplication.data.ProductLearningHelper
import com.example.myapplication.data.UserLearnedCorrection
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// FIX: Unit-Tests für KI-nach-manuell-Schutz und EAN-Trennung in ProductLearningHelper ergänzt
class ProductLearningHelperTest {

    @Test
    fun `ki korrektur ueberschreibt manuelle korrektur nicht`() = runBlocking {
        val learningEntries = mutableMapOf<String, LearningEntry>()
        val userCorrections = mutableMapOf<String, UserLearnedCorrection>()

        val dao = mockk<FridgeItemDao>()
        coEvery { dao.getLearningEntry(any()) } answers { learningEntries[firstArg()] }
        coEvery { dao.insertLearningEntry(any()) } answers {
            val entry = firstArg<LearningEntry>()
            learningEntries[entry.rawName] = entry
        }
        coEvery { dao.getAllUserLearnedCorrectionsSync() } answers { userCorrections.values.toList() }
        coEvery { dao.insertUserLearnedCorrection(any()) } answers {
            val entry = firstArg<UserLearnedCorrection>()
            userCorrections[entry.receiptRawText] = entry
        }

        // 1. Manuelle Korrektur speichern
        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "VOLLMILCH 3,8%",
            correctedName = "Bio Vollmilch 3,8%",
            barcode = "4001234567890",
            source = ProductLearningHelper.CorrectionSource.MANUAL
        )

        // 2. KI-Korrektur mit gleichem Rohname darf manuelle Korrektur nicht überschreiben
        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "VOLLMILCH 3,8%",
            correctedName = "Fettarme Milch 1,5%",
            barcode = "4001234567890",
            source = ProductLearningHelper.CorrectionSource.AI
        )

        val resolved = ProductLearningHelper.getLearnedCorrection(dao, "VOLLMILCH 3,8%", "4001234567890")
        assertEquals("Bio Vollmilch 3,8%", resolved?.correctedName)
        assertEquals(ProductLearningHelper.CorrectionSource.MANUAL.key, learningEntries["VOLLMILCH 3,8%"]?.source)
        coVerify(exactly = 1) { dao.insertLearningEntry(any()) }
    }

    @Test
    fun `manuelle korrektur ueberschreibt vorherige ki korrektur`() = runBlocking {
        val learningEntries = mutableMapOf<String, LearningEntry>()
        val userCorrections = mutableMapOf<String, UserLearnedCorrection>()

        val dao = mockk<FridgeItemDao>()
        coEvery { dao.getLearningEntry(any()) } answers { learningEntries[firstArg()] }
        coEvery { dao.insertLearningEntry(any()) } answers {
            val entry = firstArg<LearningEntry>()
            learningEntries[entry.rawName] = entry
        }
        coEvery { dao.getAllUserLearnedCorrectionsSync() } answers { userCorrections.values.toList() }
        coEvery { dao.insertUserLearnedCorrection(any()) } answers {
            val entry = firstArg<UserLearnedCorrection>()
            userCorrections[entry.receiptRawText] = entry
        }

        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "KAESE SCHEIBEN",
            correctedName = "Gouda jung",
            source = ProductLearningHelper.CorrectionSource.AI
        )

        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "KAESE SCHEIBEN",
            correctedName = "Emmentaler Scheiben",
            source = ProductLearningHelper.CorrectionSource.MANUAL
        )

        val resolved = ProductLearningHelper.getLearnedCorrection(dao, "KAESE SCHEIBEN")
        assertEquals("Emmentaler Scheiben", resolved?.correctedName)
        assertEquals(ProductLearningHelper.CorrectionSource.MANUAL.key, learningEntries["KAESE SCHEIBEN"]?.source)
    }

    @Test
    fun `verschiedene eans blockieren falsche rohname zuordnung`() = runBlocking {
        val learningEntries = mutableMapOf<String, LearningEntry>()
        val userCorrections = mutableMapOf<String, UserLearnedCorrection>()

        val dao = mockk<FridgeItemDao>()
        coEvery { dao.getLearningEntry(any()) } answers { learningEntries[firstArg()] }
        coEvery { dao.insertLearningEntry(any()) } answers {
            val entry = firstArg<LearningEntry>()
            learningEntries[entry.rawName] = entry
        }
        coEvery { dao.getAllUserLearnedCorrectionsSync() } answers { userCorrections.values.toList() }
        coEvery { dao.insertUserLearnedCorrection(any()) } answers {
            val entry = firstArg<UserLearnedCorrection>()
            userCorrections[entry.receiptRawText] = entry
        }

        ProductLearningHelper.learnProductCorrection(
            dao = dao,
            rawName = "JOGHURT NATUR",
            correctedName = "Naturjoghurt 3,5%",
            barcode = "4000000000001",
            source = ProductLearningHelper.CorrectionSource.MANUAL
        )

        // Gleicher Rohname, aber andere EAN -> darf nicht die Korrektur der ersten EAN zurückgeben
        val otherEanResult = ProductLearningHelper.getLearnedCorrection(
            dao = dao,
            rawName = "JOGHURT NATUR",
            barcode = "4000000000002"
        )
        assertNull(otherEanResult)

        // Passende EAN -> liefert die gelernte Korrektur
        val matchingEanResult = ProductLearningHelper.getLearnedCorrection(
            dao = dao,
            rawName = "JOGHURT NATUR",
            barcode = "4000000000001"
        )
        assertEquals("Naturjoghurt 3,5%", matchingEanResult?.correctedName)
    }
}
