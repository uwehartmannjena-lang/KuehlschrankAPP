// FIX: Material 3 Design, Swipe-to-Action (Verbraucht/Müll) und Angebrochen-Timer implementiert.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Keep
@Serializable
@Entity(
    tableName = "fridge_items",
    indices = [
        Index(value = ["item_name"]), // FIX: Suchindex auch bei Neuinstallation.
        Index(value = ["importHash"], unique = true),
        Index(value = ["expiry_date"]),
        Index(value = ["storage_location"]),
        Index(value = ["barcode"]),
        Index(value = ["isDeleted"]),
        Index(value = ["householdId"])
    ]
)
data class FridgeItem(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "item_name")
    var name: String,
    var quantity: Double = 1.0,
    var unit: String = "Stk.",
    var category: String = "Sonstiges",
    @ColumnInfo(name = "expiry_date")
    var expiryDate: Long? = null,
    @ColumnInfo(name = "min_stock")
    var minStock: Int = 0,
    @ColumnInfo(name = "storage_location")
    var storageLocation: String = "Kühlschrank",
    var price: Double = 0.0,
    var brand: String? = null,
    var kcal: Int = 0,
    var calories: String = "",
    var nutriScore: String = "",
    var allergens: String = "",
    var isOrganic: Boolean = false,
    var isFavorite: Boolean = false,
    var notes: String = "",
    var imageUrl: String? = null,
    var barcode: String? = null,
    var hasOffer: Boolean = false,
    var purchaseDate: Long = System.currentTimeMillis(),
    var ecoScore: String = "",
    var isFrozen: Boolean = false,
    var defrostTimestamp: Long? = null,
    var lastPrice: Double = 0.0,
    var carbonFootprint: Double = 0.0,
    var boundingBox: String? = null,
    
    // Multi-Haushalt
    var householdId: String = "default",
    var lastModified: Long = System.currentTimeMillis(),
    
    // Nährwerte pro 100g/ml
    var sugar: Double = 0.0,
    var salt: Double = 0.0,
    var protein: Double = 0.0,
    var fat: Double = 0.0,
    
    // Ernährungsprofile
    var isVegan: Boolean = false,
    var isVegetarian: Boolean = false,
    var isGlutenFree: Boolean = false,
    var isLactoseFree: Boolean = false,
    var isLowCarb: Boolean = false,

    // NEU: Advanced Management
    var freezerDrawer: Int = 0, // 0 = kein Gefrierfach, 1-N = Fachnummer
    var isOpened: Boolean = false,
    var openedDate: Long? = null,
    var consumptionAfterOpeningDays: Int? = null, // Empfohlene Haltbarkeit nach Öffnen
    var isRecallChecked: Boolean = false,
    var lastRecallStatus: String = "OK", // "OK", "WARN", "UNKNOWN"
    
    // NEU: Donation & Sharing
    var isDonationCandidate: Boolean = false,
    var sharedWithUserId: String? = null,

    // Hash zur Vermeidung von Doppel-Imports (Dateiname + Artikel)
    var importHash: String? = null,

    // Verknüpfung zum Beleg-Archiv
    var receiptId: String? = null,
    var supermarket: String? = null,
    
    // NFC-Tag ID für Gefrierdosen
    var nfcTagId: String? = null,

    // Individuelle Favoriten-Farbe
    var favoriteColor: Int? = null,

    // Soft-Delete-Flag für aktive Artikel-Abfragen (z. B. Ablauf-Benachrichtigungen)
    var isDeleted: Boolean = false
) {
    @Ignore
    @Transient
    var isDuplicate: Boolean = false
    @Ignore
    @Transient
    var hasRecall: Boolean = false
    @Ignore
    @Transient
    var recallReason: String = ""
    @Ignore
    @Transient
    var recallManufacturer: String = ""
    @Ignore
    @Transient
    var recallTitle: String = ""
    @Ignore
    @Transient
    var recallLink: String = ""
    @Ignore
    @Transient
    var confidence: Float = 1.0f
    @Ignore
    @Transient
    var pageIndex: Int = 0
    @Ignore
    @Transient
    var normalizedBox: String? = null
    @Ignore
    @Transient
    var normalizedY: Float? = null
}

@Keep
@Entity(tableName = "cached_products")
data class CachedProduct(
    @PrimaryKey val barcode: String,
    val name: String,
    val brand: String?,
    val imageUrl: String?,
    val imageSmallUrl: String?,
    val kcal: Int,
    val nutriScore: String,
    val allergens: String,
    val ecoScore: String,
    val categories: String,
    val sugar: Double,
    val salt: Double,
    val protein: Double,
    val fat: Double,
    val timestamp: Long = System.currentTimeMillis()
)
