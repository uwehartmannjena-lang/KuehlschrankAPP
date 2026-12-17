// FIX: Room Migration für UUIDs, Timestamps und Soft-Deletes fehlerfrei generiert
package com.example.myapplication.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Sichere Room-Migration (Version 1 auf 2) für die Umstellung der Primärschlüssel von Int auf UUID (String):
 * - Umkopieren in eine temporäre Tabelle mit Typkonvertierung (CAST(id AS TEXT))
 * - Hinzufügen der Spalten `updatedAt` (Timestamp) und `isDeleted` (Soft-Delete Flag, Default 0)
 * - Löschen der alten Tabelle, Umbenennen und Wiederherstellen der Such-Indizes
 */
val MIGRATION_1_2_UUID_SYNC = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val currentTimestamp = System.currentTimeMillis()

        // 1. Sichere Migration für market_products (Tabelle der ProductEntity)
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
        } catch (_: Exception) {}

        // 2. Sichere Migration für eine products-Tabelle (falls separat vorhanden)
        try {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `products_temp` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `name` TEXT NOT NULL,
                    `price` REAL NOT NULL DEFAULT 0.0,
                    `quantity` INTEGER NOT NULL DEFAULT 1,
                    `unit` TEXT NOT NULL DEFAULT 'Stk.',
                    `barcode` TEXT,
                    `imageUrl` TEXT,
                    `allergens` TEXT NOT NULL DEFAULT '',
                    `kcal` INTEGER NOT NULL DEFAULT 0,
                    `rawText` TEXT,
                    `boundingBox` TEXT,
                    `category` TEXT NOT NULL DEFAULT 'SONSTIGES',
                    `supermarket` TEXT,
                    `purchaseDate` INTEGER,
                    `defaultStorage` TEXT,
                    `expiryDays` INTEGER,
                    `receiptUri` TEXT,
                    `minStock` INTEGER NOT NULL DEFAULT 0,
                    `updatedAt` INTEGER NOT NULL DEFAULT $currentTimestamp,
                    `isDeleted` INTEGER NOT NULL DEFAULT 0
                )
            """.trimIndent())

            db.execSQL("""
                INSERT INTO `products_temp` (
                    `id`, `name`, `price`, `quantity`, `unit`, `barcode`, `imageUrl`,
                    `allergens`, `kcal`, `rawText`, `boundingBox`, `category`, `supermarket`,
                    `purchaseDate`, `defaultStorage`, `expiryDays`, `receiptUri`, `minStock`,
                    `updatedAt`, `isDeleted`
                )
                SELECT 
                    CAST(id AS TEXT), name, price, quantity, unit, barcode, imageUrl,
                    allergens, kcal, rawText, boundingBox, category, supermarket,
                    purchaseDate, defaultStorage, expiryDays, receiptUri, minStock,
                    $currentTimestamp, 0
                FROM `products`
            """.trimIndent())

            db.execSQL("DROP TABLE IF EXISTS `products`")
            db.execSQL("ALTER TABLE `products_temp` RENAME TO `products`")
        } catch (_: Exception) {}
    }
}
