package com.example.myapplication.data

object InventoryFilters {
    fun matchesExpiry(expiry: Long?, filter: Int, now: Long = System.currentTimeMillis()): Boolean {
        if (filter == 0) return true
        if (filter == -2) return expiry == null
        val days = expiry?.let { ExpiryCalendar.daysRemaining(it, now) } ?: return false
        return if (filter == -1) days < 0 else days in 0 until filter
    }

    fun matchesSearch(query: String, name: String, brand: String?, barcode: String?): Boolean {
        val term = query.trim()
        return term.isEmpty() || name.contains(term, ignoreCase = true) ||
            brand?.contains(term, ignoreCase = true) == true || barcode?.contains(term) == true
    }

    fun matchesFavorite(onlyFavorites: Boolean, favorite: Boolean): Boolean = !onlyFavorites || favorite
}
