// FIX: Room-DB für Offline-Sync vorbereitet (UUIDs, Soft Deletes, Timestamps)
package com.example.myapplication.data

import java.io.Serializable
import androidx.annotation.Keep

@Keep
data class Product(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    /** Gesamtpreis dieser Bonposition, einschließlich der erkannten Menge. */
    val price: Double = 0.0,
    val quantity: Int = 1,
    val unit: String = "Stk.",
    val barcode: String? = null,
    val imageUrl: String? = null,
    val allergens: String = "",
    val kcal: Int = 0,
    val rawText: String? = null,
    val boundingBox: String? = null,
    val pageIndex: Int = 0,
    val normalizedBox: String? = null,
    val normalizedY: Float? = null,
    val category: String = "SONSTIGES",
    val supermarket: String? = null,
    val purchaseDate: Long? = null,
    val defaultStorage: String? = null,
    val expiryDays: Int? = null,
    val receiptUri: String? = null,
    val minStock: Int = 0,
    val lastPrice: Double = 0.0,
    val confidence: Float = 1.0f,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val mailImportHash: String? = null
) : Serializable
