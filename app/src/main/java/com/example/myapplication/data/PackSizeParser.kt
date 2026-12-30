package com.example.myapplication.data

object PackSizeParser {

    data class PackSizeInfo(
        val count: Double,
        val unit: String
    )

    fun parsePackSize(productName: String?): PackSizeInfo? {
        if (productName.isNullOrBlank()) return null
        val clean = productName.trim()

        // 1. Multi-Pack mit Inhalt (z. B. "4x100g", "6x1,5L", "8x100ml", "4 x 125g")
        val multiPackWeightRegex = Regex("""(?i)\b(\d+)\s*x\s*(\d+(?:[.,]\d+)?)\s*(g|kg|ml|l|liter|fl|flaschen|becher|dosen)?\b""")
        val matchWeight = multiPackWeightRegex.find(clean)
        if (matchWeight != null) {
            val count = matchWeight.groupValues[1].toDoubleOrNull()
            if (count != null && count > 1.0 && count <= 200.0) {
                val unitTag = matchWeight.groupValues[3].lowercase()
                val unit = when (unitTag) {
                    "l", "liter", "fl", "flaschen" -> "Fl."
                    "ml", "g", "kg", "becher" -> "Becher"
                    "dosen" -> "Dose"
                    else -> "Stk."
                }
                return PackSizeInfo(count = count, unit = unit)
            }
        }

        // 2. "er" Packungsbezeichnung (z. B. "6er", "6er-Pack", "8er Pack", "4er", "10er", "12er")
        val erPackRegex = Regex("""(?i)\b(\d+)\s*er(?:\s*[-]?\s*pack)?\b""")
        val matchEr = erPackRegex.find(clean)
        if (matchEr != null) {
            val count = matchEr.groupValues[1].toDoubleOrNull()
            if (count != null && count > 1.0 && count <= 200.0) {
                return PackSizeInfo(count = count, unit = "Stk.")
            }
        }

        // 3. Stück-Muster (z. B. "6 Stk.", "6 Stk", "6 Stück", "6Stk")
        val stkRegex = Regex("""(?i)\b(\d+)\s*(?:stk\.|stk|stück)\b""")
        val matchStk = stkRegex.find(clean)
        if (matchStk != null) {
            val count = matchStk.groupValues[1].toDoubleOrNull()
            if (count != null && count > 1.0 && count <= 200.0) {
                return PackSizeInfo(count = count, unit = "Stk.")
            }
        }

        // 4. "x" Multi-Pack ohne Gewicht (z. B. "6x", "6 x")
        val xRegex = Regex("""(?i)\b(\d+)\s*x\b(?!\s*\d+(?:[.,]\d+)?\s*(?:g|kg|ml|l|liter))""")
        val matchX = xRegex.find(clean)
        if (matchX != null) {
            val count = matchX.groupValues[1].toDoubleOrNull()
            if (count != null && count > 1.0 && count <= 200.0) {
                return PackSizeInfo(count = count, unit = "Stk.")
            }
        }

        return null
    }

    fun calculateTotalQuantity(productName: String?, packageQuantity: Double = 1.0): Pair<Double, String?> {
        val info = parsePackSize(productName) ?: return Pair(packageQuantity, null)
        val total = packageQuantity * info.count
        return Pair(kotlin.math.round(total * 100.0) / 100.0, info.unit)
    }
}
