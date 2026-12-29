package com.example.myapplication.data

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// FIX: Architektur-Upgrade auf TextFieldState, typsicheres R8 @Keep und ungebündeltes GMS ML Kit implementiert.
@Keep
@Entity(tableName = "households")
data class Household(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val color: Int,
    val isCloudSynced: Boolean = false,
    val shareToken: String? = null
)

@Keep
@Entity(tableName = "household_logs")
data class HouseholdLog(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val householdId: String,
    val userId: String,
    val userName: String,
    val action: String, // "Hinzugefügt", "Verbraucht", "Müll"
    val itemName: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Keep
@Entity(tableName = "app_users")
data class UserProfile(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val role: String = "Erwachsener" // "Erwachsener", "Kind"
)
