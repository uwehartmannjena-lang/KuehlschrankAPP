// FIX: Übergreifende Kassenbon-Duplikaterkennung mit Fingerabdruck-Prüfung und Warnhinweisen für E-Mail, App-Teilen und Scanner integriert.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication.data

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [
    FridgeItem::class, WastedItem::class, ConsumedItem::class, CustomUnit::class, 
    FavoriteRecipe::class, PriceRecord::class, RecentBarcode::class, 
    LoyaltyCard::class, LearningEntry::class, ShoppingItem::class, 
    MealPlan::class, ConsumptionPattern::class,
    Household::class, HouseholdLog::class, UserProfile::class,
    BudgetConfig::class, Receipt::class, CachedProduct::class, UserCorrection::class, UserLearnedCorrection::class,
    MarketProductEntry::class, MarketProductFts::class,
    PurchaseHistoryEntry::class, ProductRecall::class, ImportedReceiptEntity::class
], version = 46, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun fridgeItemDao(): FridgeItemDao
    abstract fun userLearnedDao(): UserLearnedDao
    abstract fun shoppingListDao(): ShoppingListDao
    abstract fun mealPlanDao(): MealPlanDao
    abstract fun productRecallDao(): ProductRecallDao

    companion object {
        // FIX: Einheitliches TAG für strukturiertes Migrations-Logging
        private const val TAG = "AppDatabase"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE shopping_list ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 33_34 failed", e)
                }
            }
        }

        val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN category TEXT NOT NULL DEFAULT 'Sonstiges'")
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 34_35 failed", e)
                }
            }
        }

        val MIGRATION_35_36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN calories TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 35_36 failed", e)
                }
            }
        }

        val MIGRATION_36_37 = object : Migration(36, 37) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN brand TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 36_37 failed", e)
                }
            }
        }

        val MIGRATION_37_38 = object : Migration(37, 38) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN isOpened INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 isOpened", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN openedDate INTEGER DEFAULT NULL")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 openedDate", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN consumptionAfterOpeningDays INTEGER DEFAULT NULL")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 consumptionAfterOpeningDays", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN isRecallChecked INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 isRecallChecked", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN lastRecallStatus TEXT NOT NULL DEFAULT 'OK'")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 lastRecallStatus", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN freezerDrawer INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 freezerDrawer", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN isDonationCandidate INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 isDonationCandidate", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN sharedWithUserId TEXT DEFAULT NULL")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 sharedWithUserId", e) }
                try {
                    db.execSQL("ALTER TABLE fridge_items ADD COLUMN nfcTagId TEXT DEFAULT NULL")
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 nfcTagId", e) }
                try {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS purchase_history (
                            id TEXT PRIMARY KEY NOT NULL,
                            productName TEXT NOT NULL,
                            purchaseDate TEXT NOT NULL DEFAULT '',
                            storeName TEXT NOT NULL DEFAULT '',
                            price REAL NOT NULL,
                            timestamp INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent())
                } catch (e: Exception) { Log.e("AppDatabase", "M37_38 purchase_history", e) }
            }
        }

        val MIGRATION_38_39 = object : Migration(38, 39) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 38_39 failed", e)
                }
            }
        }

        val MIGRATION_39_40 = object : Migration(39, 40) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 39_40 failed", e)
                }
            }
        }

        val MIGRATION_40_41 = object : Migration(40, 41) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    if ("isDeleted" !in columnNames(db, "fridge_items")) {
                        db.execSQL("ALTER TABLE fridge_items ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                    }
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 40_41 failed", e)
                }
            }
        }

        // FIX: Suchindizes ohne Änderung der Bestandsdaten ergänzen.
        val MIGRATION_42_43 = object : Migration(42, 43) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fridge_items_expiry_date ON fridge_items (expiry_date)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fridge_items_storage_location ON fridge_items (storage_location)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fridge_items_barcode ON fridge_items (barcode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fridge_items_item_name ON fridge_items (item_name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fridge_items_isDeleted ON fridge_items (isDeleted)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fridge_items_householdId ON fridge_items (householdId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_user_learned_corrections_ean ON UserLearnedCorrections (eanCode)")
            }
        }

        val MIGRATION_44_45 = object : Migration(44, 45) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE learning_data ADD COLUMN defaultPackSize REAL DEFAULT NULL")
                } catch (e: Exception) {
                    Log.e(TAG, "Migration 44_45 failed", e)
                }
            }
        }

        // FIX: Room-Migration 45 -> 46 für Double-Teilmengen in wasted_items/consumed_items und source-Priorität in learning_data/UserLearnedCorrections
        val MIGRATION_45_46 = object : Migration(45, 46) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `wasted_items_new` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `quantity` REAL NOT NULL,
                        `unit` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `price` REAL NOT NULL,
                        `wasteDate` INTEGER NOT NULL,
                        `reason` TEXT NOT NULL,
                        `brand` TEXT NOT NULL,
                        `carbonFootprint` REAL NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO `wasted_items_new` (`id`, `name`, `quantity`, `unit`, `category`, `price`, `wasteDate`, `reason`, `brand`, `carbonFootprint`)
                    SELECT `id`, `name`, CAST(`quantity` AS REAL), `unit`, `category`, `price`, `wasteDate`, `reason`, `brand`, `carbonFootprint`
                    FROM `wasted_items`
                """.trimIndent())
                db.execSQL("DROP TABLE `wasted_items`")
                db.execSQL("ALTER TABLE `wasted_items_new` RENAME TO `wasted_items`")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `consumed_items_new` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `quantity` REAL NOT NULL,
                        `unit` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `kcal` INTEGER NOT NULL,
                        `consumeDate` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO `consumed_items_new` (`id`, `name`, `quantity`, `unit`, `category`, `kcal`, `consumeDate`)
                    SELECT `id`, `name`, CAST(`quantity` AS REAL), `unit`, `category`, `kcal`, `consumeDate`
                    FROM `consumed_items`
                """.trimIndent())
                db.execSQL("DROP TABLE `consumed_items`")
                db.execSQL("ALTER TABLE `consumed_items_new` RENAME TO `consumed_items`")

                if ("source" !in columnNames(db, "learning_data")) {
                    db.execSQL("ALTER TABLE `learning_data` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'MANUAL'")
                }
                if ("source" !in columnNames(db, "UserLearnedCorrections")) {
                    db.execSQL("ALTER TABLE `UserLearnedCorrections` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'MANUAL'")
                }
            }
        }

        val MIGRATION_43_44 = object : Migration(43, 44) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `fridge_items_new` (
                        `id` TEXT NOT NULL,
                        `item_name` TEXT NOT NULL,
                        `quantity` REAL NOT NULL,
                        `unit` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `expiry_date` INTEGER,
                        `min_stock` INTEGER NOT NULL,
                        `storage_location` TEXT NOT NULL,
                        `price` REAL NOT NULL,
                        `brand` TEXT,
                        `kcal` INTEGER NOT NULL,
                        `calories` TEXT NOT NULL,
                        `nutriScore` TEXT NOT NULL,
                        `allergens` TEXT NOT NULL,
                        `isOrganic` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `imageUrl` TEXT,
                        `barcode` TEXT,
                        `hasOffer` INTEGER NOT NULL,
                        `purchaseDate` INTEGER NOT NULL,
                        `ecoScore` TEXT NOT NULL,
                        `isFrozen` INTEGER NOT NULL,
                        `defrostTimestamp` INTEGER,
                        `lastPrice` REAL NOT NULL,
                        `carbonFootprint` REAL NOT NULL,
                        `boundingBox` TEXT,
                        `householdId` TEXT NOT NULL,
                        `lastModified` INTEGER NOT NULL,
                        `sugar` REAL NOT NULL,
                        `salt` REAL NOT NULL,
                        `protein` REAL NOT NULL,
                        `fat` REAL NOT NULL,
                        `isVegan` INTEGER NOT NULL,
                        `isVegetarian` INTEGER NOT NULL,
                        `isGlutenFree` INTEGER NOT NULL,
                        `isLactoseFree` INTEGER NOT NULL,
                        `isLowCarb` INTEGER NOT NULL,
                        `freezerDrawer` INTEGER NOT NULL,
                        `isOpened` INTEGER NOT NULL,
                        `openedDate` INTEGER,
                        `consumptionAfterOpeningDays` INTEGER,
                        `isRecallChecked` INTEGER NOT NULL,
                        `lastRecallStatus` TEXT NOT NULL,
                        `isDonationCandidate` INTEGER NOT NULL,
                        `sharedWithUserId` TEXT,
                        `importHash` TEXT,
                        `receiptId` TEXT,
                        `supermarket` TEXT,
                        `nfcTagId` TEXT,
                        `favoriteColor` INTEGER,
                        `isDeleted` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO `fridge_items_new` (
                        `id`, `item_name`, `quantity`, `unit`, `category`, `expiry_date`, `min_stock`,
                        `storage_location`, `price`, `brand`, `kcal`, `calories`, `nutriScore`, `allergens`,
                        `isOrganic`, `isFavorite`, `notes`, `imageUrl`, `barcode`, `hasOffer`, `purchaseDate`,
                        `ecoScore`, `isFrozen`, `defrostTimestamp`, `lastPrice`, `carbonFootprint`, `boundingBox`,
                        `householdId`, `lastModified`, `sugar`, `salt`, `protein`, `fat`, `isVegan`, `isVegetarian`,
                        `isGlutenFree`, `isLactoseFree`, `isLowCarb`, `freezerDrawer`, `isOpened`, `openedDate`,
                        `consumptionAfterOpeningDays`, `isRecallChecked`, `lastRecallStatus`, `isDonationCandidate`,
                        `sharedWithUserId`, `importHash`, `receiptId`, `supermarket`, `nfcTagId`, `favoriteColor`, `isDeleted`
                    )
                    SELECT
                        `id`, `item_name`, CAST(`quantity` AS REAL), `unit`, `category`, `expiry_date`, `min_stock`,
                        `storage_location`, `price`, `brand`, `kcal`, `calories`, `nutriScore`, `allergens`,
                        `isOrganic`, `isFavorite`, `notes`, `imageUrl`, `barcode`, `hasOffer`, `purchaseDate`,
                        `ecoScore`, `isFrozen`, `defrostTimestamp`, `lastPrice`, `carbonFootprint`, `boundingBox`,
                        `householdId`, `lastModified`, `sugar`, `salt`, `protein`, `fat`, `isVegan`, `isVegetarian`,
                        `isGlutenFree`, `isLactoseFree`, `isLowCarb`, `freezerDrawer`, `isOpened`, `openedDate`,
                        `consumptionAfterOpeningDays`, `isRecallChecked`, `lastRecallStatus`, `isDonationCandidate`,
                        `sharedWithUserId`, `importHash`, `receiptId`, `supermarket`, `nfcTagId`, `favoriteColor`, `isDeleted`
                    FROM `fridge_items`
                """.trimIndent())
                db.execSQL("DROP TABLE `fridge_items`")
                db.execSQL("ALTER TABLE `fridge_items_new` RENAME TO `fridge_items`")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_item_name` ON `fridge_items` (`item_name`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fridge_items_importHash` ON `fridge_items` (`importHash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_expiry_date` ON `fridge_items` (`expiry_date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_storage_location` ON `fridge_items` (`storage_location`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_barcode` ON `fridge_items` (`barcode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_isDeleted` ON `fridge_items` (`isDeleted`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_householdId` ON `fridge_items` (`householdId`)")
            }
        }

        // FIX: Exakte Room-Indexnamen für fridge_items und UserLearnedCorrections in MIGRATION_41_42 ergänzt (behebt IllegalStateException beim App-Start).
        val MIGRATION_41_42 = object : Migration(41, 42) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("DROP INDEX IF EXISTS `idx_fridge_expiry_date`")
                    db.execSQL("DROP INDEX IF EXISTS `idx_fridge_storage_location`")
                    db.execSQL("DROP INDEX IF EXISTS `idx_fridge_barcode`")
                    db.execSQL("DROP INDEX IF EXISTS `idx_fridge_is_deleted`")
                    db.execSQL("DROP INDEX IF EXISTS `idx_fridge_household_id`")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_expiry_date` ON `fridge_items` (`expiry_date`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_storage_location` ON `fridge_items` (`storage_location`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_barcode` ON `fridge_items` (`barcode`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_isDeleted` ON `fridge_items` (`isDeleted`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_fridge_items_householdId` ON `fridge_items` (`householdId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_user_learned_corrections_ean` ON `UserLearnedCorrections` (`eanCode`)")
                } catch (e: Exception) {
                    Log.e("AppDatabase", "Migration 41_42 failed", e)
                }
            }
        }

        private fun legacyMigrationTo41(from: Int) = object : Migration(from, 41) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    val fridgeColumns = columnNames(db, "fridge_items")
                    val optionalColumns = mapOf(
                        "category" to "TEXT NOT NULL DEFAULT 'Sonstiges'",
                        "brand" to "TEXT DEFAULT NULL",
                        "calories" to "TEXT NOT NULL DEFAULT ''",
                        "lastModified" to "INTEGER NOT NULL DEFAULT 0",
                        "isOpened" to "INTEGER NOT NULL DEFAULT 0",
                        "isDeleted" to "INTEGER NOT NULL DEFAULT 0",
                        "openedDate" to "INTEGER",
                        "consumptionAfterOpeningDays" to "INTEGER",
                        "isRecallChecked" to "INTEGER NOT NULL DEFAULT 0",
                        "lastRecallStatus" to "TEXT NOT NULL DEFAULT 'OK'",
                        "freezerDrawer" to "INTEGER NOT NULL DEFAULT 0",
                        "isDonationCandidate" to "INTEGER NOT NULL DEFAULT 0",
                        "sharedWithUserId" to "TEXT",
                        "nfcTagId" to "TEXT"
                    )
                    for ((col, def) in optionalColumns) {
                        if (col !in fridgeColumns) {
                            try { db.execSQL("ALTER TABLE fridge_items ADD COLUMN `$col` $def") } catch (e: Exception) { Log.e(TAG, "legacy add $col", e) }
                        }
                    }
                    if ("lastModified" in columnNames(db, "fridge_items")) {
                        try { db.execSQL("UPDATE fridge_items SET lastModified = purchaseDate WHERE lastModified = 0") } catch (e: Exception) { Log.e(TAG, "legacy update lastModified", e) }
                    }
                    if ("isOpened" in columnNames(db, "fridge_items")) {
                        try { db.execSQL("UPDATE fridge_items SET isOpened = 1 WHERE openedDate IS NOT NULL AND isOpened = 0") } catch (e: Exception) { Log.e(TAG, "legacy update isOpened", e) }
                    }

                    if ("isFavorite" !in columnNames(db, "shopping_list")) {
                        try { db.execSQL("ALTER TABLE shopping_list ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0") } catch (e: Exception) { Log.e(TAG, "legacy shopping_list isFavorite", e) }
                    }

                    try {
                        val correctionColumns = columnNames(db, "UserLearnedCorrections")
                        if ("image_url" !in correctionColumns) {
                            try { db.execSQL("ALTER TABLE UserLearnedCorrections ADD COLUMN image_url TEXT") } catch (e: Exception) { Log.e(TAG, "legacy add image_url", e) }
                        }
                        if ("eanCode" !in correctionColumns) {
                            try { db.execSQL("ALTER TABLE UserLearnedCorrections ADD COLUMN eanCode TEXT") } catch (e: Exception) { Log.e(TAG, "legacy add eanCode", e) }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "legacy UserLearnedCorrections columns check failed", e)
                    }

                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_clean_name` ON `market_dictionary` (`cleanName`)")
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS product_recalls (
                            id TEXT NOT NULL PRIMARY KEY,
                            title TEXT NOT NULL,
                            manufacturer TEXT NOT NULL DEFAULT '',
                            reason TEXT NOT NULL DEFAULT '',
                            link TEXT NOT NULL DEFAULT '',
                            publishDate INTEGER NOT NULL DEFAULT 0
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
                            productName TEXT NOT NULL,
                            purchaseDate TEXT NOT NULL DEFAULT '',
                            storeName TEXT NOT NULL DEFAULT '',
                            price REAL NOT NULL,
                            timestamp INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent())
                } catch (e: Exception) {
                    // FIX: Geloggtes Exception-Handling mit TAG in legacyMigrationTo41
                    Log.e(TAG, "Migration legacyMigrationTo41 failed", e)
                }
            }
        }

        private fun columnNames(db: SupportSQLiteDatabase, table: String): Set<String> {
            val names = mutableSetOf<String>()
            try {
                db.query("PRAGMA table_info(`$table`)").use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    if (nameIndex >= 0) {
                        while (cursor.moveToNext()) {
                            names.add(cursor.getString(nameIndex))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("AppDatabase", "Failed to read columns for table $table", e)
            }
            return names
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fridge_database"
                )
                .addMigrations(
                    MIGRATION_33_34, MIGRATION_34_35, MIGRATION_35_36, MIGRATION_36_37,
                    MIGRATION_37_38, MIGRATION_38_39, MIGRATION_39_40, MIGRATION_40_41, MIGRATION_41_42, MIGRATION_42_43, MIGRATION_43_44, MIGRATION_44_45, MIGRATION_45_46
                )
                .addMigrations(
                    legacyMigrationTo41(1), legacyMigrationTo41(2), legacyMigrationTo41(3), legacyMigrationTo41(4),
                    legacyMigrationTo41(5), legacyMigrationTo41(6), legacyMigrationTo41(7), legacyMigrationTo41(8),
                    legacyMigrationTo41(9), legacyMigrationTo41(10), legacyMigrationTo41(11), legacyMigrationTo41(12),
                    legacyMigrationTo41(13), legacyMigrationTo41(14), legacyMigrationTo41(15), legacyMigrationTo41(16),
                    legacyMigrationTo41(17), legacyMigrationTo41(18), legacyMigrationTo41(19), legacyMigrationTo41(20),
                    legacyMigrationTo41(21), legacyMigrationTo41(22), legacyMigrationTo41(23), legacyMigrationTo41(24),
                    legacyMigrationTo41(25), legacyMigrationTo41(26), legacyMigrationTo41(27), legacyMigrationTo41(28),
                    legacyMigrationTo41(29), legacyMigrationTo41(30), legacyMigrationTo41(31), legacyMigrationTo41(32),
                    legacyMigrationTo41(33), legacyMigrationTo41(34), legacyMigrationTo41(35), legacyMigrationTo41(36)
                )
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
