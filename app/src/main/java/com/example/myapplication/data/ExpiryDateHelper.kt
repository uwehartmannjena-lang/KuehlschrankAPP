package com.example.myapplication.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Zentrale Helper-Klasse für einheitliche Datumsberechnungen in lokalen Kalendertagen.
 * Verhinderung von Versatz durch UTC/Uhrzeit-Stempel (z. B. MHD heute vs. morgen vs. abgelaufen).
 */
object ExpiryDateHelper {

    fun calculateDaysRemaining(
        expiryDateMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Int {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val expiryDate = Instant.ofEpochMilli(expiryDateMs).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, expiryDate)
            .coerceIn(-Int.MAX_VALUE.toLong(), Int.MAX_VALUE.toLong())
            .toInt()
    }

    /**
     * b) Filter „Abgelaufen“: nur Tage < 0 (0 darf nicht unter Abgelaufen landen).
     */
    fun isExpired(
        expiryDateMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        return calculateDaysRemaining(expiryDateMs, nowMs, zone) < 0
    }

    /**
     * c) Filter und Zähler „< 3 Tage“: Tage im Bereich 0..2, sodass der Zähler immer exakt der Listenlänge entspricht.
     */
    fun isExpiringSoon(
        expiryDateMs: Long,
        thresholdDays: Int = 3,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val days = calculateDaysRemaining(expiryDateMs, nowMs, zone)
        return days in 0 until thresholdDays
    }
}
