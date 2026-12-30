package com.example.myapplication

import com.example.myapplication.data.PackSizeParser
import org.junit.Assert.*
import org.junit.Test

class PackSizeParserTest {

    @Test
    fun testAufbackbroetchenSixStk() {
        val info = PackSizeParser.parsePackSize("Aufbackbrötchen 6 Stk.")
        assertNotNull(info)
        assertEquals(6.0, info!!.count, 0.001)
        assertEquals("Stk.", info.unit)

        val (totalQty, unit) = PackSizeParser.calculateTotalQuantity("Aufbackbrötchen 6 Stk.", 1.0)
        assertEquals(6.0, totalQty, 0.001)
        assertEquals("Stk.", unit)
    }

    @Test
    fun testActimelEightTimesHundredG() {
        val info = PackSizeParser.parsePackSize("Actimel Erdbeere 8x100g")
        assertNotNull(info)
        assertEquals(8.0, info!!.count, 0.001)
        assertEquals("Becher", info.unit)

        val (totalQty, _) = PackSizeParser.calculateTotalQuantity("Actimel Erdbeere 8x100g", 1.0)
        assertEquals(8.0, totalQty, 0.001)
    }

    @Test
    fun testActimelFourEr() {
        val info = PackSizeParser.parsePackSize("Actimel 4er")
        assertNotNull(info)
        assertEquals(4.0, info!!.count, 0.001)
        assertEquals("Stk.", info.unit)

        val (totalQty, _) = PackSizeParser.calculateTotalQuantity("Actimel 4er", 1.0)
        assertEquals(4.0, totalQty, 0.001)
    }

    @Test
    fun testNoFalsePositivesForStandardVolumeAndWeight() {
        assertNull(PackSizeParser.parsePackSize("Vollmilch 1L"))
        assertNull(PackSizeParser.parsePackSize("Quark 500g"))
        assertNull(PackSizeParser.parsePackSize("Gouda 200g"))
        assertNull(PackSizeParser.parsePackSize("Mineralwasser 0,5L"))

        assertEquals(1.0, PackSizeParser.calculateTotalQuantity("Vollmilch 1L", 1.0).first, 0.001)
        assertEquals(1.0, PackSizeParser.calculateTotalQuantity("Quark 500g", 1.0).first, 0.001)
    }

    @Test
    fun testTwoPackagesBroetchenSixEr() {
        val (totalQty, unit) = PackSizeParser.calculateTotalQuantity("Brötchen 6er", 2.0)
        assertEquals(12.0, totalQty, 0.001)
        assertEquals("Stk.", unit)
    }
}
