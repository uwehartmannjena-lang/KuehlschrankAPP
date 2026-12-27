// FIX: Room-DB für Offline-Sync vorbereitet (UUIDs, Soft Deletes, Timestamps)
package com.example.myapplication.data

import androidx.annotation.Keep
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

// FIX: KotlinX Serialization für performanten Quick Share P2P-Sync integriert
@Keep
@Serializable
@Entity(
    tableName = "market_products",
    indices = [
        Index(value = ["market_id"]), // FIX: Suchindex auch bei Neuinstallation.
        Index(value = ["receiptPattern"], name = "idx_market_products_receipt_pattern"),
        Index(value = ["cleanName"], name = "idx_market_products_clean_name")
    ]
)
data class ProductEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val cleanName: String,
    val receiptPattern: String,
    val category: String = "SONSTIGES",
    val defaultStorage: String = "Kühlschrank",
    val defaultShelfLifeDays: Int = 7,
    val market: String = "general",
    @ColumnInfo(name = "market_id")
    val marketId: String? = null,
    @ColumnInfo(name = "purchase_count")
    val purchaseCount: Int = 0,
    val synonyms: String? = null,
    val nutriScore: String? = null,
    val caloriesKcal: Double? = null,
    val fat: Double? = null,
    val saturatedFat: Double? = null,
    val carbohydrates: Double? = null,
    val sugars: Double? = null,
    val proteins: Double? = null,
    val salt: Double? = null,
    val allergens: String? = null,
    val additives_tags: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)
