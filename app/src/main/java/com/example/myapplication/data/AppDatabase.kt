// FIX: Übergreifende Kassenbon-Duplikaterkennung mit Fingerabdruck-Prüfung und Warnhinweisen für E-Mail, App-Teilen und Scanner integriert.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication.data

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [
    FridgeItem::class, WastedItem::class, ConsumedItem::class, CustomUnit::class, 
    FavoriteRecipe::class, PriceRecord::class, RecentBarcode::class, 
    LoyaltyCard::class, LearningEntry::class, ShoppingItem::class, 
    MealPlan::class, ConsumptionPattern::class,
    Household::class, HouseholdLog::class, UserProfile::class,
    BudgetConfig::class, Receipt::class, CachedProduct::class, UserCorrection::class, UserLearnedCorrection::class,
    MarketProductEntry::class, MarketProductFts::class,
    PurchaseHistoryEntry::class, ProductRecall::class, ImportedReceiptEntity::class
], version = 41, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun fridgeItemDao(): FridgeItemDao
    abstract fun userLearnedDao(): UserLearnedDao
    abstract fun shoppingListDao(): ShoppingListDao
    abstract fun mealPlanDao(): MealPlanDao
    abstract fun productRecallDao(): ProductRecallDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_33_34 = object : androidx.room.migration.Migration(33, 34) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shopping_list ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_35_36 = object : androidx.room.migration.Migration(35, 36) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN calories TEXT NOT NULL DEFAULT ''")
                } catch (_: Exception) {}
            }
        }

        val MIGRATION_37_38 = object : androidx.room.migration.Migration(37, 38) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN isOpened INTEGER NOT NULL DEFAULT 0")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN openedDate INTEGER DEFAULT NULL")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN consumptionAfterOpeningDays INTEGER DEFAULT NULL")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN isRecallChecked INTEGER NOT NULL DEFAULT 0")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN lastRecallStatus TEXT NOT NULL DEFAULT 'OK'")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN freezerDrawer INTEGER NOT NULL DEFAULT 0")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN isDonationCandidate INTEGER NOT NULL DEFAULT 0")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN sharedWithUserId TEXT DEFAULT NULL")
                } catch (_: Exception) {}
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN nfcTagId TEXT DEFAULT NULL")
                } catch (_: Exception) {}
                try {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS purchase_history (
                            id TEXT PRIMARY KEY NOT NULL,
                            productName TEXT NOT NULL,
                            price REAL NOT NULL,
                            supermarket TEXT NOT NULL,
                            timestamp INTEGER NOT NULL,
                            receiptId TEXT
                        )
                    """.trimIndent())
                } catch (_: Exception) {}
            }
        }

        val MIGRATION_38_39 = object : androidx.room.migration.Migration(38, 39) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                try {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS product_recalls (
                            id TEXT PRIMARY KEY NOT NULL,
                            title TEXT NOT NULL,
                            manufacturer TEXT NOT NULL DEFAULT '',
                            reason TEXT NOT NULL DEFAULT '',
                            link TEXT NOT NULL DEFAULT '',
                            publishDate INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent())
                } catch (_: Exception) {}
            }
        }

        val MIGRATION_39_40 = object : androidx.room.migration.Migration(39, 40) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                try {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS imported_receipts (
                            id TEXT PRIMARY KEY NOT NULL,
                            fingerprint TEXT NOT NULL,
                            supermarket TEXT NOT NULL,
                            purchaseDate INTEGER NOT NULL,
                            totalAmount REAL NOT NULL,
                            itemCount INTEGER NOT NULL,
                            importedAt INTEGER NOT NULL,
                            sourceType TEXT NOT NULL
                        )
                    """.trimIndent())
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `idx_imported_receipts_fingerprint` ON `imported_receipts` (`fingerprint`)")
                } catch (_: Exception) {}
            }
        }

        val MIGRATION_40_41 = object : androidx.room.migration.Migration(40, 41) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                } catch (_: Exception) {}
            }
        }

        // Direkter Upgrade-Pfad für die im Repository belegten Altstände.
        // Bestehende Spalten (und damit ihre Werte) werden nicht überschrieben.
        private fun legacyMigrationTo41(from: Int) = object : androidx.room.migration.Migration(from, 41) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                try {
                    val fridgeColumns = columnNames(db, "fridge_items")
                    val optionalColumns = mapOf(
                        "calories" to "TEXT NOT NULL DEFAULT ''",
                        "lastModified" to "INTEGER NOT NULL DEFAULT 0",
                        "isOpened" to "INTEGER NOT NULL DEFAULT 0",
                        "isDeleted" to "INTEGER NOT NULL DEFAULT 0",
                        "openedDate" to "INTEGER",
                        "consumptionAfterOpeningDays" to "INTEGER",
                        "isRecallChecked" to "INTEGER NOT NULL DEFAULT 0",
                        "lastRecallStatus" to "TEXT",
                        "freezerDrawer" to "INTEGER NOT NULL DEFAULT 1",
                        "isDonationCandidate" to "INTEGER NOT NULL DEFAULT 0",
                        "sharedWithUserId" to "TEXT",
                        "nfcTagId" to "TEXT"
                    )
                    for ((col, def) in optionalColumns) {
                        if (col !in fridgeColumns) {
                            try { db.execSQL("ALTER TABLE fridge_items ADD COLUMN `$col` $def") } catch (_: Exception) {}
                        }
                    }
                    if ("lastModified" in columnNames(db, "fridge_items")) {
                        try { db.execSQL("UPDATE fridge_items SET lastModified = purchaseDate WHERE lastModified = 0") } catch (_: Exception) {}
                    }
                    if ("isOpened" in columnNames(db, "fridge_items")) {
                        try { db.execSQL("UPDATE fridge_items SET isOpened = 1 WHERE openedDate IS NOT NULL AND isOpened = 0") } catch (_: Exception) {}
                    }

                    if ("isFavorite" !in columnNames(db, "shopping_list")) {
                        try { db.execSQL("ALTER TABLE shopping_list ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0") } catch (_: Exception) {}
                    }
                    val correctionColumns = columnNames(db, "UserLearnedCorrections")
                    if ("image_url" !in correctionColumns) {
                        try { db.execSQL("ALTER TABLE UserLearnedCorrections ADD COLUMN image_url TEXT") } catch (_: Exception) {}
                    }
                    if ("eanCode" !in correctionColumns) {
                        try { db.execSQL("ALTER TABLE UserLearnedCorrections ADD COLUMN eanCode TEXT") } catch (_: Exception) {}
                    }

                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_clean_name` ON `market_dictionary` (`cleanName`)")
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS product_recalls (
                            id TEXT NOT NULL PRIMARY KEY,
                            title TEXT NOT NULL,
                            manufacturer TEXT NOT NULL,
                            reason TEXT NOT NULL,
                            link TEXT NOT NULL,
                            publishDate INTEGER NOT NULL
                        )
                    """.trimIndent())
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS imported_receipts (
                            id TEXT NOT NULL PRIMARY KEY,
                            fingerprint TEXT NOT NULL,
                            supermarket TEXT NOT NULL,
                            purchaseDate INTEGER NOT NULL,
                            totalAmount REAL NOT NULL,
                            itemCount INTEGER NOT NULL,
                            importedAt INTEGER NOT NULL,
                            sourceType TEXT NOT NULL
                        )
                    """.trimIndent())
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `idx_imported_receipts_fingerprint` ON `imported_receipts` (`fingerprint`)")
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS purchase_history (
                            id TEXT NOT NULL PRIMARY KEY,
                            name TEXT NOT NULL,
                            price REAL NOT NULL,
                            purchaseDate INTEGER NOT NULL,
                            quantity REAL NOT NULL,
                            unit TEXT NOT NULL,
                            supermarket TEXT,
                            category TEXT
                        )
                    """.trimIndent())
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration legacyMigrationTo41 failed", e)
                }
            }
        }

        private fun columnNames(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Set<String> =
            db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                val names = mutableSetOf<String>()
                while (cursor.moveToNext()) names.add(cursor.getString(nameIndex))
                names
            }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fridge_database"
                )
                .addMigrations(MIGRATION_33_34, MIGRATION_35_36, MIGRATION_37_38, MIGRATION_38_39, MIGRATION_39_40, MIGRATION_40_41)
                .addMigrations(legacyMigrationTo41(33), legacyMigrationTo41(34), legacyMigrationTo41(35), legacyMigrationTo41(36))
                // Kein destruktiver Fallback: Nicht unterstützte Pfade löschen keine Nutzerdaten.
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
