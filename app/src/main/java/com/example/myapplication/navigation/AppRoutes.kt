package com.example.myapplication.navigation

import kotlinx.serialization.Serializable

// FIX: Navigation vollständig auf typensichere Jetpack Navigation 3 (@Serializable) migriert.
@Serializable
data object HomeRoute

@Serializable
data object ShoppingRoute

@Serializable
data object PlanRoute

@Serializable
data object StatisticsRoute

@Serializable
data class DetailRoute(val itemId: String) {
    constructor(id: Int) : this(id.toString())
}

@Serializable
data object SettingsRoute

// FIX: ReceiptScannerRoute um autoFetchEmails-Parameter für direkten E-Mail-Postfach-Abruf erweitert.
@Serializable
data class ReceiptScannerRoute(val autoFetchEmails: Boolean = false)

@Serializable
data object OffersRoute
