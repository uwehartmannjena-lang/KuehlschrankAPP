package com.example.myapplication

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpiryTextTest {
    @Test fun rejectsOverflow() {
        listOf("32.13.2026", "31/04/2026", "29-02-2025", "00.01.26", "01.00.26").forEach {
            assertNull(it, parseExpiryDateFromText(it))
        }
    }

    @Test fun leapDayEndsAtExactSecond() {
        val expected = Calendar.getInstance().apply {
            clear()
            set(2024, Calendar.FEBRUARY, 29, 23, 59, 59)
        }.timeInMillis
        assertEquals(expected, parseExpiryDateFromText("MHD 29.02.2024"))
        assertEquals(expected, parseExpiryDateFromText("29/2/24"))
    }
}
