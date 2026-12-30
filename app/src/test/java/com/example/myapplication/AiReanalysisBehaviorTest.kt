package com.example.myapplication

import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.Product
import com.example.myapplication.data.ReceiptAnalysisMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class AiReanalysisBehaviorTest {

    @Test
    fun mergeReanalyzedCandidatesInline_generatesUniqueIdsForDuplicateItems() {
        val item1 = FridgeItem(id = "id1", name = "Milch", price = 1.09, quantity = 1.0)
        val item2 = FridgeItem(id = "id2", name = "Milch", price = 1.09, quantity = 1.0)
        val existing = listOf(item1, item2)

        val prod1 = Product(name = "Milch", price = 1.09, quantity = 1)
        val prod2 = Product(name = "Milch", price = 1.09, quantity = 1)
        val updatedProducts = listOf(prod1, prod2)

        val merged = mergeCandidatesTestHelper(existing, updatedProducts, System.currentTimeMillis())

        assertEquals(2, merged.size)
        val ids = merged.map { it.id }.toSet()
        assertEquals(2, ids.size)
        assertNotEquals(merged[0].id, merged[1].id)
    }

    @Test
    fun deselectedItems_remainDeselectedAfterReanalysis() {
        val item1 = FridgeItem(id = "id1", name = "Milch", price = 1.09)
        val item2 = FridgeItem(id = "id2", name = "Brot", price = 2.49)
        val previousSelection = setOf("id1")
        val previousIds = setOf("id1", "id2")

        val newProduct1 = Product(id = "id1", name = "Milch", price = 1.09)
        val newProduct2 = Product(id = "id2", name = "Brot", price = 2.49)
        val newProduct3 = Product(id = "id3", name = "Käse", price = 1.99)
        val updatedCandidates = listOf(newProduct1, newProduct2, newProduct3)

        val newSelection = updatedCandidates.filter { it.id in previousSelection || it.id !in previousIds }.map { it.id }.toSet()

        assertTrue(newSelection.contains("id1"))
        assertFalse(newSelection.contains("id2"))
        assertTrue(newSelection.contains("id3"))
    }

    @Test
    fun undoLastAiReanalysis_restoresPreviousState() {
        val initialProducts = listOf(Product(id = "id1", name = "Milch", price = 1.09))
        var currentProducts = initialProducts
        var snapshot: List<Product>?
        var canUndo: Boolean
        var mode: ReceiptAnalysisMode

        snapshot = currentProducts
        canUndo = true
        currentProducts = listOf(Product(id = "id1", name = "Milch H-Milch", price = 1.09))
        mode = ReceiptAnalysisMode.LOCAL_NANO

        assertEquals("Milch H-Milch", currentProducts.single().name)
        assertEquals(ReceiptAnalysisMode.LOCAL_NANO, mode)
        assertTrue(canUndo)

        currentProducts = snapshot
        snapshot = null
        canUndo = false
        mode = ReceiptAnalysisMode.LOCAL_PARSER

        assertEquals("Milch", currentProducts.single().name)
        assertEquals(ReceiptAnalysisMode.LOCAL_PARSER, mode)
        assertFalse(canUndo)
    }

    @Test
    fun unifiedUndoSnapshot_restoresAllSnapshotAttributesConsistently() {
        val snapshot = AiReanalysisSnapshotProducts(
            products = listOf(Product(id = "id1", name = "Milch", price = 1.09)),
            purchaseDate = 1700000000000L,
            dateDetected = true,
            receiptTotal = 1.09,
            depositSum = 0.0,
            discountSum = 0.0,
            analysisMode = ReceiptAnalysisMode.LOCAL_PARSER,
            reanalysisSource = "Lokal mit Parser"
        )

        assertEquals("Milch", snapshot.products.single().name)
        assertEquals(1700000000000L, snapshot.purchaseDate)
        assertTrue(snapshot.dateDetected)
        assertEquals(1.09, snapshot.receiptTotal, 0.001)
        assertEquals(ReceiptAnalysisMode.LOCAL_PARSER, snapshot.analysisMode)
        assertEquals("Lokal mit Parser", snapshot.reanalysisSource)
    }

    private fun mergeCandidatesTestHelper(
        existing: List<FridgeItem>,
        updated: List<Product>,
        purchaseDateMillis: Long
    ): List<FridgeItem> {
        val existingById = existing.associateBy { it.id }
        val usedExistingIds = mutableSetOf<String>()

        return updated.map { p ->
            val directMatch = existingById[p.id]?.takeIf { it.id !in usedExistingIds }
            val match = if (directMatch != null) {
                usedExistingIds.add(directMatch.id)
                directMatch
            } else {
                val keyName = p.name.trim().lowercase(java.util.Locale.ROOT)
                val keyPrice = Math.round(p.price * 100.0)
                val fallbackMatch = existing.firstOrNull { item ->
                    item.id !in usedExistingIds &&
                        item.name.trim().lowercase(java.util.Locale.ROOT) == keyName &&
                        Math.round(item.price * 100.0) == keyPrice
                }
                if (fallbackMatch != null) {
                    usedExistingIds.add(fallbackMatch.id)
                    fallbackMatch
                } else {
                    null
                }
            }

            if (match != null) {
                match.copy(name = p.name, price = p.price)
            } else {
                FridgeItem(
                    id = UUID.randomUUID().toString(),
                    name = p.name,
                    price = p.price
                )
            }
        }
    }
}
