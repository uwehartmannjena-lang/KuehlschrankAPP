// FIX: Übergreifende Kassenbon-Duplikaterkennung mit Fingerabdruck-Prüfung und Warnhinweisen für E-Mail, App-Teilen und Scanner integriert.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication.data

import android.content.Context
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
], version = 41, exportSchema = false)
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

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fridge_database"
                )
                .addMigrations(MIGRATION_33_34, MIGRATION_35_36, MIGRATION_37_38, MIGRATION_38_39, MIGRATION_39_40, MIGRATION_40_41)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
