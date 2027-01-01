package com.example.myapplication.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptReanalysisDiffHelperTest {

    @Test
    fun computeProductChangesReportsOnlyChangedItems() {
        val before = listOf(
            Product(id = "1", name = "MILCH 1L", rawText = "MILCH 1L", price = 1.19, quantity = 1),
            Product(id = "2", name = "Apfel", rawText = "APFEL", price = 2.00, quantity = 1)
        )
        val after = listOf(
            Product(id = "1", name = "Vollmilch 1L", rawText = "MILCH 1L", price = 1.29, quantity = 2),
            Product(id = "2", name = "Apfel", rawText = "APFEL", price = 2.00, quantity = 1)
        )

        val changes = ReceiptReanalysisDiffHelper.computeProductChanges(before, after)
        assertEquals(1, changes.size)
        val c = changes.single()
        assertEquals("1", c.id)
        assertEquals("MILCH 1L", c.oldName)
        assertEquals("Vollmilch 1L", c.newName)
        assertTrue(c.nameChanged)
        assertTrue(c.priceChanged)
        assertTrue(c.quantityChanged)
        assertEquals(1.19, c.oldPrice, 0.0001)
        assertEquals(1.29, c.newPrice, 0.0001)
        assertEquals(1.0, c.oldQuantity, 0.0001)
        assertEquals(2.0, c.newQuantity, 0.0001)
    }

    @Test
    fun computeFridgeItemChangesDetectsPriceOrNameChanges() {
        val before = listOf(
            FridgeItem(id = "a", name = "BIO HAFER", price = 1.79, quantity = 1.0),
            FridgeItem(id = "b", name = "Butter", price = 2.49, quantity = 1.0)
        )
        val after = listOf(
            FridgeItem(id = "a", name = "Bio Haferdrink", price = 1.79, quantity = 1.0),
            FridgeItem(id = "b", name = "Butter", price = 2.49, quantity = 1.0)
        )

        val changes = ReceiptReanalysisDiffHelper.computeFridgeItemChanges(before, after)
        assertEquals(1, changes.size)
        assertTrue(changes.single().nameChanged)
        assertFalse(changes.single().priceChanged)
        assertFalse(changes.single().quantityChanged)
    }
}
