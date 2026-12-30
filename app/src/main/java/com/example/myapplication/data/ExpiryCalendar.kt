package com.example.myapplication.data

import java.time.ZoneId

/**
 * Ein MHD gilt für einen Kalendertag in der lokalen Zeitzone,
 * nicht für ein Intervall von exakt 24 Stunden.
 */
object ExpiryCalendar {
    fun daysRemaining(
        expiryDateMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Int = ExpiryDateHelper.calculateDaysRemaining(expiryDateMs, nowMs, zone)
}
