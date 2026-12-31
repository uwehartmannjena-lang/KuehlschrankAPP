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
import org.junit.Assert.assertNull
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
            .createFromAsset("database/market_products.db")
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
                "Query Plan sollte market_dictionary_fts nutzen, war:\n$explainPlan",
                explainPlan.contains("market_dictionary_fts", ignoreCase = true)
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
            assertNull(dao.getItemById("atomic-1"))
            val consumed = dao.getAllConsumedItems().first()
            assertEquals(1.0, consumed.sumOf { it.quantity }, 0.0001)
        } finally {
            db.close()
        }
    }
}
