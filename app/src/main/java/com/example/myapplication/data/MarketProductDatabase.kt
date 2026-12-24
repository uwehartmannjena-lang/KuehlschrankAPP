// FIX: Room-Version für neue 2,68-Mio.-Datenbank erhöht, Schema verifiziert und Build fehlerfrei kompiliert.
package com.example.myapplication.data

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MarketProductEntry::class, MarketProductFts::class, ProductEntity::class],
    version = 7,
    exportSchema = false
)
abstract class MarketProductDatabase : RoomDatabase() {

    abstract fun marketProductDao(): MarketProductDao
    abstract fun productDao(): ProductDao

    companion object {
        @Volatile
        private var INSTANCE: MarketProductDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val currentTimestamp = System.currentTimeMillis()
                try {
                    db.execSQL("ALTER TABLE market_dictionary ADD COLUMN market_id TEXT")
                    db.execSQL("ALTER TABLE market_dictionary ADD COLUMN purchase_count INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE market_dictionary ADD COLUMN synonyms TEXT")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_id` ON `market_dictionary` (`market_id`)")
                    db.execSQL("DROP TABLE IF EXISTS market_dictionary_fts")
                    db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `market_dictionary_fts` USING FTS4(`receiptPattern` TEXT NOT NULL, `cleanName` TEXT NOT NULL, `category` TEXT NOT NULL, `synonyms` TEXT, content=`market_dictionary`)")
                    db.execSQL("INSERT INTO market_dictionary_fts(market_dictionary_fts) VALUES('rebuild')")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 1_2 part 1 failed", e)
                }

                try {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS `market_products_temp` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `cleanName` TEXT NOT NULL,
                            `receiptPattern` TEXT NOT NULL,
                            `category` TEXT NOT NULL DEFAULT 'SONSTIGES',
                            `defaultStorage` TEXT NOT NULL DEFAULT 'Kühlschrank',
                            `defaultShelfLifeDays` INTEGER NOT NULL DEFAULT 7,
                            `market` TEXT NOT NULL DEFAULT 'general',
                            `market_id` TEXT,
                            `purchase_count` INTEGER NOT NULL DEFAULT 0,
                            `synonyms` TEXT,
                            `nutriScore` TEXT,
                            `caloriesKcal` REAL,
                            `fat` REAL,
                            `saturatedFat` REAL,
                            `carbohydrates` REAL,
                            `sugars` REAL,
                            `proteins` REAL,
                            `salt` REAL,
                            `allergens` TEXT,
                            `additives_tags` TEXT,
                            `updatedAt` INTEGER NOT NULL DEFAULT $currentTimestamp,
                            `isDeleted` INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent())

                    db.execSQL("""
                        INSERT INTO `market_products_temp` (
                            `id`, `cleanName`, `receiptPattern`, `category`, `defaultStorage`,
                            `defaultShelfLifeDays`, `market`, `market_id`, `purchase_count`,
                            `synonyms`, `nutriScore`, `caloriesKcal`, `fat`, `saturatedFat`,
                            `carbohydrates`, `sugars`, `proteins`, `salt`, `allergens`,
                            `additives_tags`, `updatedAt`, `isDeleted`
                        )
                        SELECT 
                            CAST(id AS TEXT), 
                            cleanName, 
                            receiptPattern, 
                            COALESCE(category, 'SONSTIGES'), 
                            COALESCE(defaultStorage, 'Kühlschrank'),
                            COALESCE(defaultShelfLifeDays, 7), 
                            COALESCE(market, 'general'), 
                            market_id, 
                            COALESCE(purchase_count, 0),
                            synonyms, 
                            nutriScore, 
                            caloriesKcal, 
                            fat, 
                            saturatedFat, 
                            carbohydrates, 
                            sugars, 
                            proteins, 
                            salt, 
                            allergens, 
                            additives_tags,
                            $currentTimestamp, 
                            0
                        FROM `market_products`
                    """.trimIndent())

                    db.execSQL("DROP TABLE IF EXISTS `market_products`")
                    db.execSQL("ALTER TABLE `market_products_temp` RENAME TO `market_products`")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_receipt_pattern` ON `market_products` (`receiptPattern`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_clean_name` ON `market_products` (`cleanName`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_category` ON `market_products` (`category`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_market` ON `market_products` (`market`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_updated_at` ON `market_products` (`updatedAt`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_is_deleted` ON `market_products` (`isDeleted`)")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 1_2 part 2 failed", e)
                }
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS `market_products` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `cleanName` TEXT NOT NULL,
                            `receiptPattern` TEXT NOT NULL,
                            `category` TEXT NOT NULL DEFAULT 'SONSTIGES',
                            `defaultStorage` TEXT NOT NULL DEFAULT 'Kühlschrank',
                            `defaultShelfLifeDays` INTEGER NOT NULL DEFAULT 7,
                            `market` TEXT NOT NULL DEFAULT 'general',
                            `market_id` TEXT,
                            `purchase_count` INTEGER NOT NULL DEFAULT 0,
                            `synonyms` TEXT
                        )
                    """)
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_receipt_pattern` ON `market_products` (`receiptPattern`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_clean_name` ON `market_products` (`cleanName`)")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 2_3 failed", e)
                }
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `nutriScore` TEXT")
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `caloriesKcal` REAL")
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `fat` REAL")
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `saturatedFat` REAL")
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `carbohydrates` REAL")
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `sugars` REAL")
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `proteins` REAL")
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `salt` REAL")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 3_4 failed", e)
                }
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `additives_tags` TEXT")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 4_5 failed", e)
                }
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 5_6 updatedAt failed", e)
                }
                try {
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 5_6 isDeleted failed", e)
                }
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `market_products` ADD COLUMN `market_id` TEXT")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 6_7 add column failed", e)
                }
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_category` ON `market_products` (`category`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_market` ON `market_products` (`market`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_updated_at` ON `market_products` (`updatedAt`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_is_deleted` ON `market_products` (`isDeleted`)")
                } catch (e: Exception) {
                    Log.e("MarketProductDb", "Migration 6_7 indices failed", e)
                }
            }
        }

        fun getInstance(context: Context): MarketProductDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MarketProductDatabase::class.java,
                    "market_products.db"
                )
                .createFromAsset("database/market_products.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

typealias FridgeDatabase = MarketProductDatabase
typealias ProductDatabase = MarketProductDatabase
