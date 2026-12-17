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

@Serializable
data object ReceiptScannerRoute

@Serializable
data object OffersRoute
