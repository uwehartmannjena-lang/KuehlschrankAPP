// FIX: Room-Version für neue 2,68-Mio.-Datenbank erhöht, Schema verifiziert und Build fehlerfrei kompiliert.
package com.example.myapplication.data

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * MarketProductDatabase liest den vorinstallierten Produktkatalog aus der Asset-Datei
 * "database/market_products.db" (createFromAsset) und nutzt legacyAssetCallback sowie
 * die Room-Migrationen 1_2 bis 7_8.
 */
// FIX: exportSchema = true für nachvollziehbaren Schema-Export aktiviert (Migrationen/Trigger/FTS unverändert)
@Database(
    entities = [MarketProductEntry::class, MarketProductFts::class, ProductEntity::class],
    version = 8,
    exportSchema = true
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

        // FIX: Fehlende Suchindizes (inkl. cleanName & receiptPattern) ohne Änderung der Bestandsdaten ergänzen.
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_receipt_pattern` ON `market_products` (`receiptPattern`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_clean_name` ON `market_products` (`cleanName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_market_products_market_id` ON `market_products` (`market_id`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val hasMarketId = db.query("PRAGMA table_info(market_products)").use { cursor ->
                    val name = cursor.getColumnIndexOrThrow("name")
                    var found = false
                    while (cursor.moveToNext()) if (cursor.getString(name) == "market_id") found = true
                    found
                }
                if (!hasMarketId) db.execSQL("ALTER TABLE market_products ADD COLUMN market_id TEXT")
                for (suffix in listOf("category", "market", "updated_at", "is_deleted")) {
                    db.execSQL("DROP INDEX IF EXISTS idx_market_products_$suffix")
                }
            }
        }

        /**
         * Passt ausschließlich eine frisch kopierte alte Katalogdatei an.
         * Die im Repository mitgelieferte SQLite-Datei enthält 20.000
         * Einträge in market_dictionary, aber noch nicht alle Room-Felder.
         * Bereits installierte Datenbanken laufen weiterhin über die
         * bestehenden Migrationen; es werden keine Benutzervorräte geändert.
         */
        // FIX: internal für echte Asset-Callback-Integrationstests freigegeben
        internal val legacyAssetCallback = object : RoomDatabase.PrepackagedDatabaseCallback() {
            override fun onOpenPrepackagedDatabase(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`market_dictionary`)").use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) columns.add(cursor.getString(nameIndex))
                }

                val legacyColumns = setOf(
                    "id", "market", "receiptPattern", "cleanName", "category",
                    "defaultStorage", "defaultShelfLifeDays"
                )
                // Neuere Assets mit vollständigem Schema unverändert lassen.
                if (columns != legacyColumns) return

                val productsTableExists = db.query(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'market_products'"
                ).use { it.moveToFirst() }
                if (productsTableExists) return

                db.beginTransaction()
                try {
                    db.execSQL("ALTER TABLE `market_dictionary` ADD COLUMN `market_id` TEXT")
                    db.execSQL("ALTER TABLE `market_dictionary` ADD COLUMN `purchase_count` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE `market_dictionary` ADD COLUMN `synonyms` TEXT")
                    db.execSQL("UPDATE `market_dictionary` SET `market_id` = `market` WHERE `market` != ''")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market` ON `market_dictionary` (`market`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_id` ON `market_dictionary` (`market_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_receipt_pattern` ON `market_dictionary` (`receiptPattern`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_clean_name` ON `market_dictionary` (`cleanName`)")

                    // FTS ist ein abgeleiteter Suchindex. Die Originalartikel bleiben erhalten.
                    db.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_market_dictionary_fts_BEFORE_UPDATE")
                    db.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_market_dictionary_fts_BEFORE_DELETE")
                    db.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_market_dictionary_fts_AFTER_UPDATE")
                    db.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_market_dictionary_fts_AFTER_INSERT")
                    db.execSQL("DROP TABLE IF EXISTS `market_dictionary_fts`")
                    db.execSQL("""
                        CREATE VIRTUAL TABLE IF NOT EXISTS `market_dictionary_fts` USING FTS4(
                            `receiptPattern` TEXT NOT NULL, `cleanName` TEXT NOT NULL,
                            `category` TEXT NOT NULL, `synonyms` TEXT, content=`market_dictionary`
                        )
                    """.trimIndent())
                    db.execSQL("INSERT INTO market_dictionary_fts(market_dictionary_fts) VALUES('rebuild')")
                    db.execSQL("""
                        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_BEFORE_UPDATE
                        BEFORE UPDATE ON `market_dictionary` BEGIN
                            DELETE FROM `market_dictionary_fts` WHERE `docid`=OLD.`rowid`;
                        END
                    """.trimIndent())
                    db.execSQL("""
                        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_BEFORE_DELETE
                        BEFORE DELETE ON `market_dictionary` BEGIN
                            DELETE FROM `market_dictionary_fts` WHERE `docid`=OLD.`rowid`;
                        END
                    """.trimIndent())
                    db.execSQL("""
                        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_AFTER_UPDATE
                        AFTER UPDATE ON `market_dictionary` BEGIN
                            INSERT INTO `market_dictionary_fts` (`docid`, `receiptPattern`, `cleanName`, `category`, `synonyms`)
                            VALUES (NEW.`rowid`, NEW.`receiptPattern`, NEW.`cleanName`, NEW.`category`, NEW.`synonyms`);
                        END
                    """.trimIndent())
                    db.execSQL("""
                        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_AFTER_INSERT
                        AFTER INSERT ON `market_dictionary` BEGIN
                            INSERT INTO `market_dictionary_fts` (`docid`, `receiptPattern`, `cleanName`, `category`, `synonyms`)
                            VALUES (NEW.`rowid`, NEW.`receiptPattern`, NEW.`cleanName`, NEW.`category`, NEW.`synonyms`);
                        END
                    """.trimIndent())

                    // Die paginierte Produktliste liest market_products. Die vorhandenen
                    // Katalogartikel mit ihren Original-IDs auch dort verfügbar machen.
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS `market_products` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `cleanName` TEXT NOT NULL,
                            `receiptPattern` TEXT NOT NULL,
                            `category` TEXT NOT NULL,
                            `defaultStorage` TEXT NOT NULL,
                            `defaultShelfLifeDays` INTEGER NOT NULL,
                            `market` TEXT NOT NULL,
                            `market_id` TEXT,
                            `purchase_count` INTEGER NOT NULL,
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
                            `updatedAt` INTEGER NOT NULL,
                            `isDeleted` INTEGER NOT NULL
                        )
                    """.trimIndent())
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_receipt_pattern` ON `market_products` (`receiptPattern`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_products_clean_name` ON `market_products` (`cleanName`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_market_products_market_id ON market_products (market_id)")
                    db.execSQL("""
                        INSERT INTO `market_products` (
                            `id`, `cleanName`, `receiptPattern`, `category`, `defaultStorage`,
                            `defaultShelfLifeDays`, `market`, `market_id`, `purchase_count`,
                            `synonyms`, `updatedAt`, `isDeleted`
                        )
                        SELECT `id`, `cleanName`, `receiptPattern`, `category`, `defaultStorage`,
                               `defaultShelfLifeDays`, `market`, `market_id`, `purchase_count`,
                               `synonyms`, 0, 0
                        FROM `market_dictionary`
                    """.trimIndent())

                    // Den alten Asset-Hash nicht als gültigen Room-Hash ausgeben.
                    // Room validiert das Schema und schreibt bei der Erstöffnung selbst.
                    db.execSQL("DROP TABLE IF EXISTS `room_master_table`")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        fun getInstance(context: Context): MarketProductDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE?.let { return@synchronized it }
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MarketProductDatabase::class.java,
                    "market_products.db"
                )
                .createFromAsset("database/market_products.db", legacyAssetCallback)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

typealias FridgeDatabase = MarketProductDatabase
typealias ProductDatabase = MarketProductDatabase
