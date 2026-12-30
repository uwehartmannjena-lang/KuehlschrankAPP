package com.example.myapplication

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PartialRestockTest {
    @Test fun disabledAtZero() {
        assertFalse(needsPartialRestock(0, 0))
        assertFalse(needsPartialRestock(0, 1))
        assertFalse(needsPartialRestock(-1, 0))
    }

    @Test fun enabledOnlyAtOrBelowThreshold() {
        assertTrue(needsPartialRestock(2, 0))
        assertTrue(needsPartialRestock(2, 2))
        assertFalse(needsPartialRestock(2, 3))
    }

    @Test fun partialQuantityCalculationNoIntegerRoundUp() {
        val currentQty = 1.0
        val consumed = 0.5
        val remaining = currentQty - consumed
        val newQty = remaining.toInt()
        org.junit.Assert.assertEquals(0, newQty)
        assertFalse(needsPartialRestock(0, newQty))

        val currentQty2 = 2.0
        val remaining2 = currentQty2 - consumed
        org.junit.Assert.assertEquals(1, remaining2.toInt())
    }
}
