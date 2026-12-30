package com.example.myapplication

import com.example.myapplication.data.FridgeItem
import org.junit.Assert.*
import org.junit.Test

class PartialRestockTest {
    @Test
    fun disabledAtZero() {
        assertFalse(needsPartialRestock(0, 0.0))
        assertFalse(needsPartialRestock(0, 1.0))
        assertFalse(needsPartialRestock(0, 0.5))
        assertFalse(needsPartialRestock(-1, 0.0))
    }

    @Test
    fun enabledOnlyAtOrBelowThreshold() {
        assertTrue(needsPartialRestock(2, 0.0))
        assertTrue(needsPartialRestock(2, 0.5))
        assertTrue(needsPartialRestock(2, 2.0))
        assertFalse(needsPartialRestock(2, 2.5))
        assertFalse(needsPartialRestock(2, 3.0))
    }

    @Test
    fun testPartialConsumptionOneMinusHalf() {
        val item = FridgeItem(name = "Milch", quantity = 1.0, minStock = 0)
        val consumedAmount = 0.5
        val remaining = kotlin.math.round((item.quantity - consumedAmount) * 100.0) / 100.0
        assertEquals(0.5, remaining, 0.001)
        assertTrue(remaining > 0.001) // Artikel bleibt erhalten
        assertFalse(needsPartialRestock(item.minStock, remaining)) // Kein Nachkauf bei minStock = 0
    }

    @Test
    fun testPartialConsumptionHalfMinusHalf() {
        val item = FridgeItem(name = "Milch", quantity = 0.5, minStock = 1)
        val consumedAmount = 0.5
        val remaining = kotlin.math.round((item.quantity - consumedAmount) * 100.0) / 100.0
        assertEquals(0.0, remaining, 0.001)
        assertTrue(remaining <= 0.001) // Artikel wird vollständig verbraucht
        assertTrue(needsPartialRestock(item.minStock, 0.0)) // Nachkauf ausgelöst bei minStock = 1
    }

    @Test
    fun testPartialConsumptionSixMinusTwo() {
        val item = FridgeItem(name = "Saft", quantity = 6.0, minStock = 2)
        val consumedAmount = 2.0
        val remaining = kotlin.math.round((item.quantity - consumedAmount) * 100.0) / 100.0
        assertEquals(4.0, remaining, 0.001)
        assertTrue(remaining > 0.001) // Artikel bleibt erhalten (4.0 übrig)
        assertFalse(needsPartialRestock(item.minStock, remaining)) // 4.0 > 2 (minStock), kein Nachkauf
    }

    @Test
    fun testMinStockZeroNoRestock() {
        val item = FridgeItem(name = "Kuchen", quantity = 2.5, minStock = 0)
        val consumedAmount = 1.5
        val remaining = item.quantity - consumedAmount
        assertEquals(1.0, remaining, 0.001)
        assertFalse(needsPartialRestock(item.minStock, remaining)) // minStock = 0 -> nie Nachkauf
    }
}
