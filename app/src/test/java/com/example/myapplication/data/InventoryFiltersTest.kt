package com.example.myapplication.data

import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class InventoryFiltersTest {
    @Test fun fristenUndFehlendesMhd() {
        val now = System.currentTimeMillis()
        fun date(offset: Long) = java.time.Instant.ofEpochMilli(now)
            .atZone(ZoneId.systemDefault()).plusDays(offset).toInstant().toEpochMilli()
        assertTrue(InventoryFilters.matchesExpiry(date(0), 3, now))
        assertTrue(InventoryFilters.matchesExpiry(date(2), 3, now))
        assertFalse(InventoryFilters.matchesExpiry(date(3), 3, now))
        assertFalse(InventoryFilters.matchesExpiry(date(-1), 3, now))
        assertTrue(InventoryFilters.matchesExpiry(date(6), 7, now))
        assertFalse(InventoryFilters.matchesExpiry(date(7), 7, now))
        assertTrue(InventoryFilters.matchesExpiry(date(-1), -1, now))
        assertFalse(InventoryFilters.matchesExpiry(date(0), -1, now))
        assertTrue(InventoryFilters.matchesExpiry(null, -2, now))
        assertTrue(InventoryFilters.matchesExpiry(null, 0, now))
        assertFalse(InventoryFilters.matchesExpiry(null, 3, now))
        assertFalse(InventoryFilters.matchesExpiry(date(0), -2, now))
    }

    @Test fun kalendertageBeiZeitumstellung() {
        val zone = ZoneId.of("Europe/Berlin")
        for (day in listOf("2026-03-29", "2026-10-25")) {
            val start = java.time.LocalDate.parse(day).atStartOfDay(zone)
            val next = start.plusDays(1)
            assertEquals(1, ExpiryCalendar.daysRemaining(
                next.toInstant().toEpochMilli(), start.toInstant().toEpochMilli(), zone))
            assertEquals(0, ExpiryCalendar.daysRemaining(
                start.toInstant().toEpochMilli(), start.plusHours(8).toInstant().toEpochMilli(), zone))
        }
    }

    @Test fun sucheNachNameMarkeUndBarcode() {
        assertTrue(InventoryFilters.matchesSearch(" MIL ", "Milch", null, null))
        assertTrue(InventoryFilters.matchesSearch("hof", "Milch", "Biohof", null))
        assertTrue(InventoryFilters.matchesSearch("012", "Milch", null, "00123"))
        assertTrue(InventoryFilters.matchesSearch(" ", "Milch", null, null))
        assertFalse(InventoryFilters.matchesSearch("Saft", "Milch", null, null))
    }

    @Test fun nurFavoriten() {
        assertTrue(InventoryFilters.matchesFavorite(false, false))
        assertTrue(InventoryFilters.matchesFavorite(false, true))
        assertTrue(InventoryFilters.matchesFavorite(true, true))
        assertFalse(InventoryFilters.matchesFavorite(true, false))
    }
}
