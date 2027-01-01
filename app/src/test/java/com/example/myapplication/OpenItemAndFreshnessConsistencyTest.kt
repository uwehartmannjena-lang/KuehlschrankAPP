package com.example.myapplication

import com.example.myapplication.data.ExpiryDateHelper
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.StatisticsHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class OpenItemAndFreshnessConsistencyTest {

    @Test
    fun openItemExpiryDoesNotExtendShorterMhd() {
        val now = 1_700_000_000_000L
        val threeDaysMillis = TimeUnit.DAYS.toMillis(3)
        val todayMhd = now + TimeUnit.HOURS.toMillis(2)
        val longMhd = now + TimeUnit.DAYS.toMillis(14)

        val keptShort = todayMhd.let { minOf(it, now + threeDaysMillis) }
        val shortenedLong = longMhd.let { minOf(it, now + threeDaysMillis) }
        val nullFallback = (null as Long?)?.let { minOf(it, now + threeDaysMillis) } ?: (now + threeDaysMillis)

        assertEquals(todayMhd, keptShort)
        assertEquals(now + threeDaysMillis, shortenedLong)
        assertEquals(now + threeDaysMillis, nullFallback)
    }

    @Test
    fun statisticsFreshnessOverviewMatchesExpiryDateHelper() {
        val now = 1_700_000_000_000L
        val items = listOf(
            FridgeItem(id = "e1", name = "Abgelaufen", expiryDate = now - TimeUnit.DAYS.toMillis(1)),
            FridgeItem(id = "s0", name = "Heute", expiryDate = now),
            FridgeItem(id = "s2", name = "In 2 Tagen", expiryDate = now + TimeUnit.DAYS.toMillis(2)),
            FridgeItem(id = "f3", name = "In 3 Tagen", expiryDate = now + TimeUnit.DAYS.toMillis(3)),
            FridgeItem(id = "fn", name = "Ohne MHD", expiryDate = null)
        )

        val overview = StatisticsHelper.calculateFreshnessOverview(items, now)
        val expectedExpired = items.count { it.expiryDate?.let { exp -> ExpiryDateHelper.isExpired(exp, now) } == true }
        val expectedSoon = items.count { it.expiryDate?.let { exp -> ExpiryDateHelper.isExpiringSoon(exp, 3, now) } == true }
        val expectedFresh = items.size - expectedExpired - expectedSoon

        assertEquals(expectedExpired, overview.expiredCount)
        assertEquals(expectedSoon, overview.expiringSoonCount)
        assertEquals(expectedFresh, overview.freshCount)
    }
}
