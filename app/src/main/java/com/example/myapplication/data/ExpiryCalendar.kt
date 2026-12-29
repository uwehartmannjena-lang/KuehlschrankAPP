package com.example.myapplication.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Ein MHD gilt für einen Kalendertag in der lokalen Zeitzone,
 * nicht für ein Intervall von exakt 24 Stunden.
 */
object ExpiryCalendar {
    fun daysRemaining(
        expiryDateMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Int {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val expiry = Instant.ofEpochMilli(expiryDateMs).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, expiry)
            .coerceIn(-Int.MAX_VALUE.toLong(), Int.MAX_VALUE.toLong())
            .toInt()
    }
}
