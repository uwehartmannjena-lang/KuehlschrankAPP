package com.example.myapplication

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MarketProductDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// FIX: Instrumentierte Migrations-, Trigger/FTS-, EXPLAIN- und Transaktionstests für Katalog- & Vorratsdatenbank
@RunWith(AndroidJUnit4::class)
class MarketProductMigrationAndFtsTest {

    @Test
    fun bundledAssetDatabaseOpensWithFtsTriggersAndIndexes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "test_bundled_market_products.db"
        context.deleteDatabase(dbName)

        val db = Room.databaseBuilder(
            context,
            MarketProductDatabase::class.java,
            dbName
        )
            // FIX: Produktiven legacyAssetCallback im echten Asset-Update-Pfad mittesten
            .createFromAsset("database/market_products.db", MarketProductDatabase.legacyAssetCallback)
            .addMigrations(
                MarketProductDatabase.MIGRATION_1_2,
                MarketProductDatabase.MIGRATION_2_3,
                MarketProductDatabase.MIGRATION_3_4,
                MarketProductDatabase.MIGRATION_4_5,
                MarketProductDatabase.MIGRATION_5_6,
                MarketProductDatabase.MIGRATION_6_7,
                MarketProductDatabase.MIGRATION_7_8
            )
            .build()

        try {
            val count = db.marketProductDao().getMarketProductCount()
            assertTrue("Katalog sollte Einträge enthalten, war $count", count > 0)

            val sqlite = db.openHelper.readableDatabase
            val hasFts = sqlite.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='market_dictionary_fts'"
            ).use { it.moveToFirst() }
            assertTrue("FTS4-Tabelle market_dictionary_fts fehlt", hasFts)

            val triggerCount = sqlite.query(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='trigger' AND tbl_name='market_dictionary'"
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            assertTrue("FTS4-Sync-Trigger fehlen auf market_dictionary", triggerCount >= 4)

            val explainPlan = buildString {
                sqlite.query(
                    """
                    EXPLAIN QUERY PLAN
                    SELECT m.* FROM market_dictionary m
                    JOIN market_dictionary_fts fts ON m.rowid = fts.docid
                    WHERE market_dictionary_fts MATCH 'milch*'
                    ORDER BY m.purchase_count DESC
                    LIMIT 50
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        appendLine(cursor.getString(3))
                    }
                }
            }
            assertTrue(
                "Query Plan sollte FTS4-Index (fts VIRTUAL TABLE INDEX) nutzen, war:\n$explainPlan",
                explainPlan.contains("VIRTUAL TABLE INDEX", ignoreCase = true) &&
                    explainPlan.contains("fts", ignoreCase = true)
            )
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migration6To8PreservesDataAndCreatesMarketIdIndex() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath("test_market_migration_6_8.db")
        if (dbFile.exists()) dbFile.delete()
        dbFile.parentFile?.mkdirs()

        val legacy = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        legacy.execSQL(
            """
            CREATE TABLE `market_products` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `cleanName` TEXT NOT NULL,
                `receiptPattern` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `defaultStorage` TEXT NOT NULL,
                `defaultShelfLifeDays` INTEGER NOT NULL,
                `market` TEXT NOT NULL,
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
            """.trimIndent()
        )
        legacy.execSQL("CREATE INDEX `idx_market_products_market` ON `market_products` (`market`)")
        legacy.execSQL(
            """
            INSERT INTO `market_products` (
                `id`, `cleanName`, `receiptPattern`, `category`, `defaultStorage`,
                `defaultShelfLifeDays`, `market`, `purchase_count`, `updatedAt`, `isDeleted`
            ) VALUES ('p1', 'Vollmilch', 'MILCH 3,5%', 'MOLKEREIPRODUKTE', 'Kühlschrank', 7, 'rewe', 3, 123, 0)
            """.trimIndent()
        )
        legacy.version = 6
        legacy.close()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        MarketProductDatabase.MIGRATION_6_7.migrate(db)
                        MarketProductDatabase.MIGRATION_7_8.migrate(db)
                    }
                })
                .build()
        )
        try {
            val migrated = helper.writableDatabase
            val indexExists = migrated.query(
                "SELECT 1 FROM sqlite_master WHERE type='index' AND name='index_market_products_market_id'"
            ).use { it.moveToFirst() }
            assertTrue("Index index_market_products_market_id fehlt nach Migration 6->8", indexExists)

            val preservedName = migrated.query(
                "SELECT cleanName FROM market_products WHERE id='p1'"
            ).use { if (it.moveToFirst()) it.getString(0) else null }
            assertEquals("Vollmilch", preservedName)
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun migration7To8PreservesFtsTriggersIndexesAndQueryPlan() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath("test_market_migration_7_8.db")
        if (dbFile.exists()) dbFile.delete()
        dbFile.parentFile?.mkdirs()

        val v7 = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v7.execSQL(
            """
            CREATE TABLE `market_dictionary` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `market` TEXT NOT NULL,
                `market_id` TEXT,
                `receiptPattern` TEXT NOT NULL,
                `cleanName` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `defaultStorage` TEXT NOT NULL,
                `defaultShelfLifeDays` INTEGER NOT NULL,
                `purchase_count` INTEGER NOT NULL DEFAULT 0,
                `synonyms` TEXT
            )
            """.trimIndent()
        )
        v7.execSQL("CREATE INDEX IF NOT EXISTS `idx_market` ON `market_dictionary` (`market`)")
        v7.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_id` ON `market_dictionary` (`market_id`)")
        v7.execSQL("CREATE INDEX IF NOT EXISTS `idx_receipt_pattern` ON `market_dictionary` (`receiptPattern`)")
        v7.execSQL("CREATE INDEX IF NOT EXISTS `idx_clean_name` ON `market_dictionary` (`cleanName`)")
        v7.execSQL(
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS `market_dictionary_fts` USING FTS4(
                `receiptPattern` TEXT NOT NULL, `cleanName` TEXT NOT NULL,
                `category` TEXT NOT NULL, `synonyms` TEXT, content=`market_dictionary`
            )
            """.trimIndent()
        )
        v7.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_BEFORE_UPDATE
            BEFORE UPDATE ON `market_dictionary` BEGIN
                DELETE FROM `market_dictionary_fts` WHERE `docid`=OLD.`rowid`;
            END
            """.trimIndent()
        )
        v7.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_BEFORE_DELETE
            BEFORE DELETE ON `market_dictionary` BEGIN
                DELETE FROM `market_dictionary_fts` WHERE `docid`=OLD.`rowid`;
            END
            """.trimIndent()
        )
        v7.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_AFTER_UPDATE
            AFTER UPDATE ON `market_dictionary` BEGIN
                INSERT INTO `market_dictionary_fts` (`docid`, `receiptPattern`, `cleanName`, `category`, `synonyms`)
                VALUES (NEW.`rowid`, NEW.`receiptPattern`, NEW.`cleanName`, NEW.`category`, NEW.`synonyms`);
            END
            """.trimIndent()
        )
        v7.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_market_dictionary_fts_AFTER_INSERT
            AFTER INSERT ON `market_dictionary` BEGIN
                INSERT INTO `market_dictionary_fts` (`docid`, `receiptPattern`, `cleanName`, `category`, `synonyms`)
                VALUES (NEW.`rowid`, NEW.`receiptPattern`, NEW.`cleanName`, NEW.`category`, NEW.`synonyms`);
            END
            """.trimIndent()
        )
        v7.execSQL(
            """
            INSERT INTO `market_dictionary` (
                `id`, `market`, `market_id`, `receiptPattern`, `cleanName`,
                `category`, `defaultStorage`, `defaultShelfLifeDays`, `purchase_count`, `synonyms`
            ) VALUES ('d1', 'rewe', 'rewe', 'BIO HAFFERMILCH 1L', 'Bio Hafermilch', 'GETRÄNKE', 'Kühlschrank', 10, 5, 'hafer drink')
            """.trimIndent()
        )
        v7.execSQL(
            """
            CREATE TABLE `market_products` (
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
            """.trimIndent()
        )
        v7.execSQL(
            """
            INSERT INTO `market_products` (
                `id`, `cleanName`, `receiptPattern`, `category`, `defaultStorage`,
                `defaultShelfLifeDays`, `market`, `market_id`, `purchase_count`, `updatedAt`, `isDeleted`
            ) VALUES ('p7', 'Bio Hafermilch', 'BIO HAFFERMILCH 1L', 'GETRÄNKE', 'Kühlschrank', 10, 'rewe', 'rewe', 5, 456, 0)
            """.trimIndent()
        )
        v7.version = 7
        v7.close()

        // FIX: Vollständige Room-Schemavalidierung nach Migration 7->8 statt bloßem SQLite-Helper
        val migratedRoomDb = Room.databaseBuilder(
            context,
            MarketProductDatabase::class.java,
            dbFile.name
        )
            .addMigrations(MarketProductDatabase.MIGRATION_7_8)
            .build()
        try {
            // Erzwingt Room-Upgrade (7->8) inklusive vollständiger Schema-, Index- und FTS4-Prüfung
            val count = runBlocking { migratedRoomDb.marketProductDao().getMarketProductCount() }
            assertEquals(1, count)

            val migrated = migratedRoomDb.openHelper.readableDatabase
            val indexExists = migrated.query(
                "SELECT 1 FROM sqlite_master WHERE type='index' AND name='index_market_products_market_id'"
            ).use { it.moveToFirst() }
            assertTrue("Index index_market_products_market_id fehlt nach Migration 7->8", indexExists)

            val triggerCount = migrated.query(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='trigger' AND tbl_name='market_dictionary'"
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            assertEquals(4, triggerCount)

            val ftsMatchCount = migrated.query(
                "SELECT COUNT(*) FROM market_dictionary_fts WHERE market_dictionary_fts MATCH 'hafermilch*'"
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            assertEquals(1, ftsMatchCount)

            val explainPlan = buildString {
                migrated.query(
                    """
                    EXPLAIN QUERY PLAN
                    SELECT m.* FROM market_dictionary m
                    JOIN market_dictionary_fts fts ON m.rowid = fts.docid
                    WHERE market_dictionary_fts MATCH 'hafermilch*'
                    ORDER BY m.purchase_count DESC
                    LIMIT 50
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) appendLine(cursor.getString(3))
                }
            }
            assertTrue(
                "Query Plan nach 7->8 sollte FTS4-Index (fts VIRTUAL TABLE INDEX) nutzen, war:\n$explainPlan",
                explainPlan.contains("VIRTUAL TABLE INDEX", ignoreCase = true) &&
                    explainPlan.contains("fts", ignoreCase = true)
            )
            val preserved = migrated.query("SELECT cleanName FROM market_products WHERE id='p7'")
                .use { if (it.moveToFirst()) it.getString(0) else null }
            assertEquals("Bio Hafermilch", preserved)
        } finally {
            migratedRoomDb.close()
            context.deleteDatabase(dbFile.name)
        }
    }

    @Test
    fun appDatabaseMigration45To46PreservesDataConvertsRealAndDefaultsManual() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath("test_app_migration_45_46.db")
        if (dbFile.exists()) dbFile.delete()
        dbFile.parentFile?.mkdirs()

        val v45 = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v45.execSQL(
            """
            CREATE TABLE `wasted_items` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `name` TEXT NOT NULL,
                `quantity` INTEGER NOT NULL,
                `unit` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `price` REAL NOT NULL,
                `wasteDate` INTEGER NOT NULL,
                `reason` TEXT NOT NULL,
                `brand` TEXT NOT NULL,
                `carbonFootprint` REAL NOT NULL
            )
            """.trimIndent()
        )
        v45.execSQL(
            "INSERT INTO `wasted_items` VALUES ('w1', 'Joghurt', 2, 'Stk', 'Milch', 1.99, 1000, 'Abgelaufen', '', 0.5)"
        )
        v45.execSQL(
            """
            CREATE TABLE `consumed_items` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `name` TEXT NOT NULL,
                `quantity` INTEGER NOT NULL,
                `unit` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `kcal` INTEGER NOT NULL,
                `consumeDate` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        v45.execSQL(
            "INSERT INTO `consumed_items` VALUES ('c1', 'Milch', 1, 'l', 'Milch', 640, 2000)"
        )
        v45.execSQL(
            """
            CREATE TABLE `learning_data` (
                `rawName` TEXT NOT NULL PRIMARY KEY,
                `correctedName` TEXT NOT NULL
            )
            """.trimIndent()
        )
        v45.execSQL("INSERT INTO `learning_data` VALUES ('ROH MILCH', 'Bio Vollmilch')")
        v45.execSQL(
            """
            CREATE TABLE `UserLearnedCorrections` (
                `receipt_raw_text` TEXT NOT NULL PRIMARY KEY,
                `corrected_name` TEXT NOT NULL
            )
            """.trimIndent()
        )
        v45.execSQL("INSERT INTO `UserLearnedCorrections` VALUES ('ROH KÄSE', 'Gouda Jung')")
        v45.version = 45
        v45.close()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(46) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        AppDatabase.MIGRATION_45_46.migrate(db)
                    }
                })
                .build()
        )
        try {
            val migrated = helper.writableDatabase
            val wastedQty = migrated.query("SELECT quantity FROM wasted_items WHERE id='w1'")
                .use { if (it.moveToFirst()) it.getDouble(0) else -1.0 }
            assertEquals(2.0, wastedQty, 0.0001)

            val consumedQty = migrated.query("SELECT quantity FROM consumed_items WHERE id='c1'")
                .use { if (it.moveToFirst()) it.getDouble(0) else -1.0 }
            assertEquals(1.0, consumedQty, 0.0001)

            val learningSource = migrated.query("SELECT source FROM learning_data WHERE rawName='ROH MILCH'")
                .use { if (it.moveToFirst()) it.getString(0) else null }
            assertEquals("MANUAL", learningSource)

            val userSource = migrated.query("SELECT source FROM UserLearnedCorrections WHERE receipt_raw_text='ROH KÄSE'")
                .use { if (it.moveToFirst()) it.getString(0) else null }
            assertEquals("MANUAL", userSource)

            // Prüfen, dass REAL-Teilmengen wie 0.5 nach Migration gespeichert werden können
            migrated.execSQL("INSERT INTO `consumed_items` VALUES ('c2', 'Hafermilch', 0.5, 'l', 'Getränke', 200, 3000)")
            val partialQty = migrated.query("SELECT quantity FROM consumed_items WHERE id='c2'")
                .use { if (it.moveToFirst()) it.getDouble(0) else -1.0 }
            assertEquals(0.5, partialQty, 0.0001)
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun consumePartialQuantityAtomicInRoomDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.fridgeItemDao()
            dao.insertItem(
                FridgeItem(
                    id = "atomic-1",
                    name = "Hafermilch",
                    quantity = 1.0,
                    unit = "l",
                    category = "Getränke",
                    kcal = 400,
                    purchaseDate = 1000L
                )
            )
            val r1 = dao.consumePartialQuantityAtomic("atomic-1", 0.5, now = 2000L)
            val r2 = dao.consumePartialQuantityAtomic("atomic-1", 0.5, now = 2500L)
            assertNotNull(r1)
            assertNotNull(r2)
            // FIX: deleteItem setzt ein Soft-Delete-Marker (isDeleted = true) für Quick-Share-Sync
            val remainingRow = dao.getItemById("atomic-1")
            assertTrue(remainingRow == null || remainingRow.isDeleted)
            assertTrue(dao.getAllFridgeItemsSync().isEmpty())
            val consumed = dao.getAllConsumedItems().first()
            assertEquals(1.0, consumed.sumOf { it.quantity }, 0.0001)
        } finally {
            db.close()
        }
    }
}
