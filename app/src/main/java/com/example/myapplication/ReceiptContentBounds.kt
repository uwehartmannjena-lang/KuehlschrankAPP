package com.example.myapplication

import kotlin.math.min
import kotlin.math.sqrt

/** Ermittelt einen beschnittenen Textbereich, ohne die Bilddatei zu verändern. */
object ReceiptContentBounds {
    data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    fun detect(width: Int, height: Int, isDark: (Int, Int) -> Boolean): Bounds? {
        if (width <= 0 || height <= 0) return null
        val step = maxOf(1, width / 400, height / 1200)
        var left = width
        var right = 0
        var top = height
        var bottom = 0
        var samples = 0
        for (y in 0 until height step step) {
            var rowLeft = width
            var rowRight = 0
            var hits = 0
            for (x in 0 until width step step) {
                if (isDark(x, y)) {
                    rowLeft = minOf(rowLeft, x)
                    rowRight = x
                    hits++
                }
            }
            if (hits >= 2) {
                left = minOf(left, rowLeft)
                right = maxOf(right, rowRight + step)
                top = minOf(top, y)
                bottom = maxOf(bottom, y + step)
                samples += hits
            }
        }
        if (samples < 30 || right - left < 16 || bottom - top < 16) return null
        val padding = maxOf(8, (right - left) / 25)
        return Bounds(
            (left - padding).coerceAtLeast(0),
            (top - padding).coerceAtLeast(0),
            (right + padding).coerceAtMost(width),
            (bottom + padding).coerceAtMost(height)
        )
    }

    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        require(width > 0 && height > 0)
        val scale = min(1600.0 / width, min(10000.0 / height,
            sqrt(12_000_000.0 / (width.toDouble() * height))))
        return maxOf(1, (width * scale).toInt()) to maxOf(1, (height * scale).toInt())
    }
}
