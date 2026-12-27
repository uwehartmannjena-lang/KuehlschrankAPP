package com.example.myapplication

import org.junit.Assert.*
import org.junit.Test

class ReceiptContentBoundsTest {
    @Test fun schmalerBonAufBreiterSeiteWirdGefunden() {
        val b = ReceiptContentBounds.detect(800, 400) { x, y ->
            x in 350..449 && y in 50..349 && y % 8 < 3
        }!!
        assertTrue(b.left < 350 && b.right > 449)
        assertTrue(b.top < 50 && b.bottom > 349)
        assertTrue(b.width < 160)
        assertTrue(b.height > 290)
    }

    @Test fun weisseSeiteBleibtUnveraendert() {
        assertNull(ReceiptContentBounds.detect(800, 400) { _, _ -> false })
    }

    @Test fun einzelneStaubpunkteWerdenIgnoriert() {
        assertNull(ReceiptContentBounds.detect(100, 100) { x, y -> x == y })
    }

    @Test fun textAmRandWirdNichtAbgeschnitten() {
        val b = ReceiptContentBounds.detect(200, 200) { x, y -> x < 80 && y > 100 }!!
        assertEquals(0, b.left)
        assertEquals(200, b.bottom)
        assertTrue(b.right <= 200)
    }

    @Test fun sehrLangeBonsBleibenImSpeicherbudget() {
        val (width, height) = ReceiptContentBounds.targetSize(1000, 50000)
        assertTrue(width > 0 && height > 0)
        assertTrue(height <= 10000)
        assertTrue(width.toLong() * height <= 12000000)
        assertEquals(50.0, height.toDouble() / width, 0.1)
    }

    @Test fun schmalerTextWirdFuerOcrVergroessert() {
        assertEquals(1600 to 6400, ReceiptContentBounds.targetSize(100, 400))
    }
}
