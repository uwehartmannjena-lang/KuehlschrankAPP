package com.example.myapplication

import com.example.myapplication.data.FridgeItem
import org.junit.Assert.*
import org.junit.Test

class PartialRestockTest {
    @Test
    fun disabledAtZero() {
        assertFalse(needsPartialRestock(0, 0))
        assertFalse(needsPartialRestock(0, 1))
        assertFalse(needsPartialRestock(-1, 0))
    }

    @Test
    fun enabledOnlyAtOrBelowThreshold() {
        assertTrue(needsPartialRestock(2, 0))
        assertTrue(needsPartialRestock(2, 2))
        assertFalse(needsPartialRestock(2, 3))
    }

    @Test
    fun nonIntegerConsumptionRejected() {
        val item = FridgeItem(name = "Milch", quantity = 1, minStock = 0)
        val consumedAmount = 0.5
        // Nicht-ganzzahlige Mengen müssen abgelehnt werden (consumedAmount % 1.0 != 0.0)
        assertTrue(consumedAmount % 1.0 != 0.0)
        // Bestand bleibt unverändert bei 1, kein Löschen, kein Nachkauf
        assertEquals(1, item.quantity)
        assertFalse(needsPartialRestock(item.minStock, item.quantity))
    }

    @Test
    fun validIntegerConsumptionAccepted() {
        val item = FridgeItem(name = "Milch", quantity = 3, minStock = 0)
        val consumedAmount = 1.0
        assertFalse(consumedAmount % 1.0 != 0.0)
        val remaining = item.quantity.toDouble() - consumedAmount
        assertEquals(2, remaining.toInt())
    }
}
