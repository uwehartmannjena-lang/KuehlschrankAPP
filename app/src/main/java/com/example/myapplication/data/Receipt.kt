package com.example.myapplication.data

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// FIX: Architektur-Upgrade auf TextFieldState, typsicheres R8 @Keep und ungebündeltes GMS ML Kit implementiert.
@Keep
@Entity(tableName = "receipts")
data class Receipt(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val supermarket: String?,
    val date: Long,
    val total: Double = 0.0,
    val note: String = ""
)
