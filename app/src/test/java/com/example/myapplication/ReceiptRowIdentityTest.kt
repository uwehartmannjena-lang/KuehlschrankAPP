package com.example.myapplication
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.Product
import org.junit.Assert.*
import org.junit.Test

class ReceiptRowIdentityTest {
    @Test fun undoSnapshotKeepsPreviewMetadataAndIsIndependent() {
        val item = FridgeItem(name = "Milch").apply {
            isDuplicate = true
            pageIndex = 2
            normalizedY = 0.5f
            confidence = 0.7f
            hasRecall = true
        }
        val snapshot = snapshotReceiptItem(item)
        item.name = "Geändert"
        assertEquals("Milch", snapshot.name)
        assertTrue(snapshot.isDuplicate)
        assertTrue(snapshot.hasRecall)
        assertEquals(2, snapshot.pageIndex)
        assertEquals(0.5f, snapshot.normalizedY)
        assertEquals(0.7f, snapshot.confidence)
    }

    @Test fun deselectionSurvivesAndNewItemsAreSelected() {
        assertEquals(setOf("b", "c"), preserveReceiptSelection(setOf("b"), setOf("a", "b"), listOf("a", "b", "c")))
        assertEquals(emptySet<String>(), preserveReceiptSelection(emptySet(), setOf("a"), listOf("a")))
    }

    @Test fun repeatedNamesConsumeDifferentRows() {
        val a = FridgeItem(id = "a", name = "Milch", price = 1.5)
        val b = a.copy(id = "b")
        val rows = mutableListOf(a, b)
        val product = Product(id = "new", name = "Milch", price = 1.5)
        assertEquals("a", takeReceiptMatch(rows, product)?.id)
        assertEquals("b", takeReceiptMatch(rows, product)?.id)
        assertNull(takeReceiptMatch(rows, product))
    }
    @Test fun repeatedModelIdCannotReuseAnExistingRow() {
        val rows = mutableListOf(FridgeItem(id = "same", name = "Brot", price = 2.0))
        val product = Product(id = "same", name = "Brot", price = 2.0)
        assertNotNull(takeReceiptMatch(rows, product))
        assertNull(takeReceiptMatch(rows, product))
    }
}
