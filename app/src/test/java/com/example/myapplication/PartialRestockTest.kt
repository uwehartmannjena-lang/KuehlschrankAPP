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
}
