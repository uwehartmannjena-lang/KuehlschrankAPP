package com.example.myapplication

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// FIX: Architektur-Upgrade auf TextFieldState, typsicheres R8 @Keep und ungebündeltes GMS ML Kit implementiert.
@Keep
@Entity(
    tableName = "kuehlschrank_tabelle",
    indices = [Index(value = ["name", "dateiname"], unique = true)]
)
data class Lebensmittel(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val barcode: String,
    val ablaufdatum: String,
    val menge: Int = 1,
    val dateiname: String? = null
)
