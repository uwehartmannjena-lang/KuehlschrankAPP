package com.example.myapplication.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.annotation.Keep
import java.util.UUID

// FIX: Architektur-Upgrade auf TextFieldState, typsicheres R8 @Keep und ungebündeltes GMS ML Kit implementiert.
@Keep
@Entity(tableName = "custom_units")
data class CustomUnit(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val unitName: String
)

@Keep
@Entity(tableName = "favorite_recipes")
data class FavoriteRecipe(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val ingredients: String,
    val instructions: String
)

@Keep
@Entity(tableName = "price_history")
data class PriceRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val itemId: String,
    val itemName: String,
    val price: Double,
    val quantity: Int = 1,
    val unit: String = "Stk.",
    val barcode: String? = null,
    val date: Long = System.currentTimeMillis()
)

@Keep
@Entity(tableName = "recent_barcodes")
data class RecentBarcode(
    @PrimaryKey val barcode: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Keep
@Entity(tableName = "loyalty_cards")
data class LoyaltyCard(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val storeName: String,
    val cardNumber: String
)

@Keep
@Entity(tableName = "learning_data")
data class LearningEntry(
    @PrimaryKey val rawName: String, 
    val correctedName: String,       
    val defaultStorageLocation: String? = null,
    val defaultCategory: String? = null,
    val defaultImageUrl: String? = null,
    val defaultBarcode: String? = null,
    val defaultUnit: String? = null,
    val defaultPackSize: Double? = null,
    val usageCount: Int = 1,
    // FIX: Herkunfts-/Prioritätsmerkmal ("MANUAL" vs. "AI") schützt manuelle Korrekturen vor KI-Überschreibung
    val source: String = ProductLearningHelper.CorrectionSource.MANUAL.key
)

@Keep
@Entity(tableName = "UserCorrections")
data class UserCorrection(
    @PrimaryKey val rawReceiptText: String,
    val correctedName: String,
    val imageUrl: String? = null,
    val category: String? = null,
    val storageLocation: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Keep
@Entity(
    tableName = "UserLearnedCorrections",
    indices = [Index(value = ["eanCode"], name = "idx_user_learned_corrections_ean")]
)
data class UserLearnedCorrection(
    @PrimaryKey
    @ColumnInfo(name = "receipt_raw_text") val receiptRawText: String,
    @ColumnInfo(name = "corrected_name") val correctedName: String,
    @ColumnInfo(name = "image_url") val imageUrl: String? = null,
    val eanCode: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    // FIX: Herkunfts-/Prioritätsmerkmal ("MANUAL" vs. "AI") ergänzt
    val source: String = ProductLearningHelper.CorrectionSource.MANUAL.key
)

@Keep
@Entity(tableName = "shopping_list")
data class ShoppingItem(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val quantity: Int = 1,
    val unit: String = "Stk.",
    val isChecked: Boolean = false,
    val priceEstimate: Double = 0.0,
    val store: String? = null,
    val note: String? = null,
    val urgency: String = "NORMAL",
    val category: String? = null,
    val isFavorite: Boolean = false
)

@Keep
@Entity(tableName = "budget_config")
data class BudgetConfig(
    @PrimaryKey val monthYear: String,
    val limit: Double
)

@Keep
@Entity(
    tableName = "market_dictionary",
    indices = [
        Index(value = ["market"], name = "idx_market"),
        Index(value = ["market_id"], name = "idx_market_id"),
        Index(value = ["receiptPattern"], name = "idx_receipt_pattern"),
        Index(value = ["cleanName"], name = "idx_clean_name")
    ]
)
data class MarketProductEntry(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val market: String = "general",
    @ColumnInfo(name = "market_id") val marketId: String? = null,
    val receiptPattern: String,
    val cleanName: String,
    val category: String = "SONSTIGES",
    val defaultStorage: String = "Kühlschrank",
    val defaultShelfLifeDays: Int = 7,
    @ColumnInfo(name = "purchase_count") val purchaseCount: Int = 0,
    val synonyms: String? = null
)

@Keep
@Fts4(contentEntity = MarketProductEntry::class)
@Entity(tableName = "market_dictionary_fts")
data class MarketProductFts(
    val receiptPattern: String,
    val cleanName: String,
    val category: String,
    val synonyms: String?
)

@Keep
@Entity(
    tableName = "purchase_history",
    indices = [Index(value = ["productName"], name = "idx_purchase_history_product_name")]
)
data class PurchaseHistoryEntry(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val productName: String,
    val purchaseDate: String,
    val storeName: String,
    val price: Double,
    val timestamp: Long = System.currentTimeMillis()
)

@Keep
@Entity(
    tableName = "imported_receipts",
    indices = [Index(value = ["fingerprint"], name = "idx_imported_receipts_fingerprint", unique = true)]
)
data class ImportedReceiptEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val fingerprint: String,
    val supermarket: String,
    val purchaseDate: Long,
    val totalAmount: Double,
    val itemCount: Int,
    val importedAt: Long = System.currentTimeMillis(),
    val sourceType: String = "MANUAL"
)

fun buildReceiptFingerprint(
    supermarket: String?,
    purchaseDate: Long,
    totalAmount: Double,
    itemCount: Int
): String {
    val cleanMarket = supermarket?.trim()?.uppercase()?.ifBlank { "UNKNOWN" } ?: "UNKNOWN"
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
    val dateStr = if (purchaseDate > 0) sdf.format(java.util.Date(purchaseDate)) else "NO_DATE"
    val amountStr = String.format(java.util.Locale.ROOT, "%.2f", totalAmount)
    return "${cleanMarket}_${dateStr}_${amountStr}_${itemCount}"
}
