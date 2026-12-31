// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication.data

import androidx.room.*
import androidx.paging.PagingSource
import kotlinx.coroutines.flow.Flow

@Dao
interface FridgeItemDao {
    // FIX: Nur verfügbare MHD-Artikel laden. Alte Widget-Aktionen nicht erneut verbuchen.
    @Query("SELECT * FROM fridge_items WHERE isDeleted = 0 AND quantity > 0 AND expiry_date IS NOT NULL ORDER BY expiry_date, id LIMIT 3")
    fun urgentWidgetItems(): Flow<List<FridgeItem>>

    @Transaction
    suspend fun consumeFromWidget(id: String, version: Long) {
        val item = getItemById(id) ?: return
        if (item.isDeleted || item.quantity <= 0 || item.expiryDate == null || item.lastModified != version) return

        insertConsumedItem(ConsumedItem(
            name = item.name,
            // FIX: Teilmengen als Double ohne Int-Abschneiden verbuchen
            quantity = item.quantity.coerceAtLeast(0.01),
            unit = item.unit,
            category = item.category,
            kcal = item.kcal
        ))

        try {
            insertLog(HouseholdLog(
                householdId = item.householdId.ifBlank { "default" },
                userId = "widget",
                userName = "Widget-Schnellaktion",
                action = "Verbraucht",
                itemName = "${item.name} (${CurrencyFormatter.formatQuantity(item.quantity)} ${item.unit})"
            ))
        } catch (_: Exception) {}

        deleteItem(item)

        if (item.minStock > 0) {
            addStock(ShoppingItem(
                name = item.name,
                quantity = item.minStock.coerceAtLeast(1),
                unit = item.unit,
                category = item.category,
                urgency = "STOCK",
                note = "Mindestbestand unterschritten (Widget-Verbrauch)"
            ))
        }
    }

    // FIX: Vergleich und Mengenänderung in derselben Room-Transaktion.
    @Query("SELECT * FROM shopping_list WHERE urgency = 'STOCK' AND isChecked = 0 ORDER BY id")
    suspend fun pendingStock(): List<ShoppingItem>

    @Transaction
    suspend fun addStock(item: ShoppingItem) {
        val existing = pendingStock().firstOrNull { sameStockLine(it, item) }
        if (existing == null) insertShoppingItem(item)
        else updateShoppingItem(existing.copy(
            quantity = Math.addExact(existing.quantity, item.quantity),
            priceEstimate = existing.priceEstimate.takeIf { it > 0 } ?: item.priceEstimate
        ))
    }


    @Query("SELECT * FROM fridge_items WHERE isDeleted = 0 ORDER BY expiry_date ASC")
    fun getAllFridgeItems(): Flow<List<FridgeItem>>

    @Query("SELECT * FROM fridge_items WHERE isDeleted = 0 ORDER BY expiry_date ASC")
    fun getAllItems(): Flow<List<FridgeItem>>

    @Query("SELECT * FROM fridge_items WHERE isDeleted = 0 ORDER BY expiry_date ASC")
    suspend fun getAllFridgeItemsSync(): List<FridgeItem>

    @Query("SELECT * FROM fridge_items WHERE isDeleted = 0 AND expiry_date IS NOT NULL AND expiry_date <= :thresholdMillis ORDER BY expiry_date ASC")
    suspend fun getActiveExpiringItemsSync(thresholdMillis: Long): List<FridgeItem>

    @Query("SELECT * FROM fridge_items WHERE isDeleted = 0 AND importHash = :hash")
    suspend fun getItemsByImportHash(hash: String): List<FridgeItem>

    @Query("SELECT * FROM fridge_items WHERE isDeleted = 0 AND householdId = :householdId ORDER BY expiry_date ASC")
    suspend fun getItemsByHouseholdSync(householdId: String): List<FridgeItem>

    @Query("SELECT importHash FROM fridge_items WHERE importHash IS NOT NULL")
    suspend fun getImportHashes(): List<String>

    // FIX: Liefert true zurück, wenn ein Artikel tatsächlich neu eingefügt oder aktualisiert wurde (für exakte Speicher-Meldung).
    @Transaction
    suspend fun insertItemAndReport(item: FridgeItem): Boolean {
        val previous = getItemById(item.id)
        return if (previous != null && !item.isDeleted) {
            updateItemInternal(item.copy(
                lastModified = nextLocalTimestamp(previous.lastModified, item.lastModified)
            ))
            true
        } else if (previous != null) {
            updateItemInternal(item)
            true
        } else {
            val rowId = insertQuickShareItem(item)
            if (rowId == -1L) {
                com.example.myapplication.AppLogger.log("Einfügen übersprungen – Import-ID bereits vergeben")
                false
            } else {
                true
            }
        }
    }

    @Transaction
    suspend fun insertItem(item: FridgeItem) {
        insertItemAndReport(item)
    }

    @Transaction
    suspend fun restoreInventory(items: List<FridgeItem>): Int {
        var restored = 0
        for (item in items) {
            val local = getItemById(item.id)
            if (local == null) {
                if (insertQuickShareItem(item) != -1L) restored++
            } else if (local.householdId == item.householdId) {
                restored += updateQuickShareItem(item.copy(
                    lastModified = nextLocalTimestamp(local.lastModified, item.lastModified)
                ))
            }
        }
        return restored
    }

    @Update
    suspend fun updateItemInternal(item: FridgeItem)

    @Transaction
    suspend fun updateItem(item: FridgeItem) {
        if (item.isDeleted) {
            markItemDeleted(item.id, maxOf(item.lastModified, System.currentTimeMillis()))
        } else {
            val previous = getItemById(item.id) ?: return
            // Eine veraltete Ansicht darf keine Löschmarkierung aufheben.
            // Absichtliches Rückgängigmachen geschieht über insertItem.
            if (previous.isDeleted) return
            updateItemInternal(item.copy(
                lastModified = nextLocalTimestamp(previous.lastModified, item.lastModified)
            ))
        }
    }

    // Ein normaler Verbrauch / eine Bereinigung darf beim nächsten Geräteabgleich
    // nicht als neuer Vorrat wieder auftauchen. Die bestehende Löschmarkierung bleibt
    // auch dann erhalten, wenn ein älterer Artikel auf dem anderen Gerät liegt.
    suspend fun deleteItem(item: FridgeItem) {
        markItemDeleted(item.id, System.currentTimeMillis())
    }

    @Query("""
        UPDATE fridge_items SET isDeleted = 1,
            lastModified = CASE
                WHEN lastModified < :nowMillis THEN :nowMillis
                WHEN lastModified < 9223372036854775807 THEN lastModified + 1
                ELSE lastModified
            END
        WHERE id = :id AND isDeleted = 0
    """)
    suspend fun markItemDeleted(id: String, nowMillis: Long): Int

    // Nur für Quick Share: inklusive Löschmarkierungen. Alle bisherigen
    // Bestandsanzeigen und Backups behalten ihre Abfrage der aktiven Artikel.
    @Query("SELECT * FROM fridge_items ORDER BY id ASC")
    suspend fun getFridgeItemsForQuickShare(): List<FridgeItem>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuickShareItem(item: FridgeItem): Long

    @Update(onConflict = OnConflictStrategy.IGNORE)
    suspend fun updateQuickShareItem(item: FridgeItem): Int

    @Query("""
        UPDATE fridge_items SET isDeleted = 1, lastModified = :modified
        WHERE id = :id AND (lastModified < :modified OR (lastModified = :modified AND isDeleted = 0))
    """)
    suspend fun applyQuickShareDeletion(id: String, modified: Long): Int

    // Die Abfrage nach der ID und die Änderung müssen im selben
    // Datenbankvorgang erfolgen, damit mehrere Sendepakete sicher sind.
    @Transaction
    suspend fun applyQuickShareItems(items: List<FridgeItem>): Int {
        var appliedCount = 0
        for (remote in items) {
            if (remote.id.isBlank() || remote.lastModified < 0L) continue
            val local = getItemById(remote.id)
            if (local == null) {
                val item = if (remote.isDeleted) remote.toQuickShareDeletionMarker() else remote
                // Ein anderer Datensatz mit derselben eindeutigen Import-ID
                // darf nicht durch INSERT OR REPLACE gelöscht werden.
                if (insertQuickShareItem(item) != -1L) appliedCount++ else logSyncConflict("Import-ID")
            } else if (local.householdId != remote.householdId) {
                logSyncConflict("Haushalt")
            } else if (remote.isDeleted) {
                // Bei gleichem Zeitstempel hat die Löschung Vorrang. Bestehende lokale
                // Metadaten bleiben erhalten; nur der Löschstatus ändert sich.
                appliedCount += applyQuickShareDeletion(remote.id, remote.lastModified)
            } else if (remote.lastModified > local.lastModified) {
                val changed = updateQuickShareItem(remote)
                if (changed == 0) logSyncConflict("Import-ID")
                appliedCount += changed
            } else if (remote.lastModified == local.lastModified && remote != local) {
                logSyncConflict("Gleichzeitige Bearbeitung")
            }
            // Der neuere Zeitstempel gewinnt wie bisher. Ein explizit
            // rückgängig gemachter Artikel darf wieder aktiv werden,
            // eine ältere Kopie dagegen nicht.
        }
        return appliedCount
    }

    @Query("DELETE FROM fridge_items")
    suspend fun deleteAll()

    @Query("SELECT * FROM fridge_items WHERE id = :id")
    suspend fun getItemById(id: String): FridgeItem?

    @Query("SELECT * FROM fridge_items WHERE barcode = :barcode AND isDeleted = 0 LIMIT 1")
    suspend fun getItemByBarcode(barcode: String): FridgeItem?

    @Query("SELECT * FROM wasted_items ORDER BY wasteDate DESC")
    fun getAllWastedItems(): Flow<List<WastedItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWastedItem(item: WastedItem)

    @Query("SELECT * FROM consumed_items ORDER BY consumeDate DESC")
    fun getAllConsumedItems(): Flow<List<ConsumedItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConsumedItem(item: ConsumedItem)

    @Query("SELECT * FROM custom_units")
    fun getAllCustomUnits(): Flow<List<CustomUnit>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCustomUnit(unit: CustomUnit)

    @Query("SELECT * FROM favorite_recipes")
    fun getAllFavoriteRecipes(): Flow<List<FavoriteRecipe>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavoriteRecipe(recipe: FavoriteRecipe)

    @Delete
    suspend fun deleteFavoriteRecipe(recipe: FavoriteRecipe)

    @Query("SELECT * FROM price_history ORDER BY date DESC")
    fun getAllPriceHistory(): Flow<List<PriceRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchaseHistoryEntry(entry: PurchaseHistoryEntry)

    @Query("SELECT * FROM purchase_history ORDER BY timestamp DESC")
    suspend fun getAllPurchaseHistorySync(): List<PurchaseHistoryEntry>

    @Query("SELECT * FROM purchase_history WHERE productName = :productName COLLATE NOCASE ORDER BY timestamp DESC")
    fun getPurchaseHistoryForProduct(productName: String): Flow<List<PurchaseHistoryEntry>>

    @Query("SELECT * FROM purchase_history WHERE TRIM(productName) = TRIM(:productName) COLLATE NOCASE AND price > 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestPurchaseHistoryForProduct(productName: String): PurchaseHistoryEntry?

    @Query("SELECT * FROM price_history WHERE itemName LIKE '%' || :name || '%' ORDER BY date DESC")
    suspend fun getHistoryByName(name: String): List<PriceRecord>

    @Query("SELECT * FROM price_history WHERE itemName LIKE '%' || :name || '%' ORDER BY date DESC")
    fun getPriceHistory(name: String): Flow<List<PriceRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceRecord(record: PriceRecord)

    @Query("SELECT * FROM recent_barcodes ORDER BY timestamp DESC LIMIT 20")
    fun getRecentBarcodes(): Flow<List<RecentBarcode>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecentBarcode(barcode: RecentBarcode)

    @Query("SELECT * FROM loyalty_cards")
    fun getAllLoyaltyCards(): Flow<List<LoyaltyCard>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoyaltyCard(card: LoyaltyCard)

    @Delete
    suspend fun deleteLoyaltyCard(card: LoyaltyCard)

    @Query("SELECT * FROM learning_data WHERE rawName = :raw")
    suspend fun getLearningEntry(raw: String): LearningEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLearningEntry(entry: LearningEntry)

    @Query("SELECT * FROM UserCorrections WHERE rawReceiptText = :raw")
    suspend fun getUserCorrection(raw: String): UserCorrection?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserCorrection(correction: UserCorrection)

    @Query("SELECT * FROM UserCorrections")
    fun getAllUserCorrections(): Flow<List<UserCorrection>>

    @Query("SELECT * FROM UserCorrections")
    suspend fun getAllUserCorrectionsSync(): List<UserCorrection>

    @Query("SELECT * FROM UserLearnedCorrections")
    suspend fun getAllUserLearnedCorrectionsSync(): List<UserLearnedCorrection>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserLearnedCorrection(correction: UserLearnedCorrection)

    @Query("DELETE FROM learning_data")
    suspend fun eraseLocalLearning()

    @Query("DELETE FROM UserLearnedCorrections")
    suspend fun eraseLocalCorrections()

    @Transaction
    suspend fun eraseLocalLearningOnly() {
        eraseLocalLearning()
        eraseLocalCorrections()
    }

    @Query("SELECT * FROM learning_data")
    fun getAllLearningData(): Flow<List<LearningEntry>>

    @Query("SELECT * FROM learning_data")
    suspend fun getAllLearningDataSync(): List<LearningEntry>

    @Query("DELETE FROM learning_data WHERE rawName = :raw")
    suspend fun deleteLearningEntryByRawName(raw: String)

    @Query("SELECT * FROM shopping_list ORDER BY name ASC")
    fun getAllShoppingItems(): Flow<List<ShoppingItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShoppingItem(item: ShoppingItem)

    @Update
    suspend fun updateShoppingItem(item: ShoppingItem)

    @Delete
    suspend fun deleteShoppingItem(item: ShoppingItem)

    @Query("DELETE FROM shopping_list WHERE isChecked = 1")
    suspend fun deleteCheckedShoppingItems()

    @Query("SELECT * FROM budget_config WHERE monthYear = :monthYear")
    suspend fun getBudgetConfig(monthYear: String): BudgetConfig?

    @Query("SELECT * FROM budget_config WHERE monthYear = :monthYear")
    fun getBudget(monthYear: String): Flow<BudgetConfig?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setBudgetConfig(config: BudgetConfig)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudget(config: BudgetConfig)

    @Query("SELECT * FROM receipts ORDER BY date DESC")
    fun getAllReceipts(): Flow<List<Receipt>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceipt(receipt: Receipt)

    @Delete
    suspend fun deleteReceipt(receipt: Receipt)

    @Query("SELECT * FROM cached_products WHERE barcode = :barcode")
    suspend fun getCachedProduct(barcode: String): CachedProduct?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCachedProduct(product: CachedProduct)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarketProducts(entries: List<MarketProductEntry>)

    // FIX: Alle Marktartikel in stabilen Seiten, ohne festen Ergebnisschnitt.
    @Query("SELECT * FROM market_dictionary WHERE market = :market OR market = 'general' ORDER BY CASE WHEN market = :market THEN 0 ELSE 1 END, purchase_count DESC, id")
    fun getAllMarketProductsForMarket(market: String): PagingSource<Int, MarketProductEntry>

    @Query("SELECT COUNT(*) FROM market_dictionary")
    suspend fun getMarketProductCount(): Int

    @Query("SELECT * FROM meal_plans ORDER BY date ASC")
    fun getAllMealPlans(): Flow<List<MealPlan>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMealPlan(plan: MealPlan)

    @Query("DELETE FROM meal_plans WHERE id = :id")
    suspend fun deleteMealPlan(id: String)

    @Query("SELECT * FROM consumption_patterns")
    fun getAllConsumptionPatterns(): Flow<List<ConsumptionPattern>>

    @Query("SELECT * FROM consumption_patterns WHERE itemName = :itemName")
    suspend fun getConsumptionPattern(itemName: String): ConsumptionPattern?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConsumptionPattern(pattern: ConsumptionPattern)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHousehold(household: Household)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: HouseholdLog)

    @Query("SELECT * FROM imported_receipts WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun findImportedReceiptByFingerprint(fingerprint: String): ImportedReceiptEntity?

    @Query("SELECT * FROM imported_receipts WHERE UPPER(supermarket) = UPPER(:supermarket) AND (purchaseDate / 86400000) = (:purchaseDate / 86400000) LIMIT 1")
    suspend fun findImportedReceiptByMarketAndDate(supermarket: String, purchaseDate: Long): ImportedReceiptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportedReceipt(receipt: ImportedReceiptEntity)

    @Query("SELECT item_name FROM fridge_items WHERE isDeleted = 0 AND item_name != ''")
    suspend fun getAllFridgeItemNamesSync(): List<String>

    @Query("SELECT itemName FROM price_history")
    suspend fun getAllPriceHistoryNamesSync(): List<String>

    @Query("SELECT itemName FROM consumption_patterns")
    suspend fun getAllConsumptionPatternNamesSync(): List<String>

    // FIX: Atomare Teilmengen-Abbuchung direkt aus dem aktuellen DB-Bestand in einer einzigen Room-Transaktion
    @Transaction
    suspend fun consumePartialQuantityAtomic(
        itemId: String,
        consumedAmount: Double,
        now: Long = System.currentTimeMillis()
    ): PartialConsumeResult? {
        if (!consumedAmount.isFinite() || consumedAmount <= 0.0) return null
        val item = getItemById(itemId) ?: return null
        if (item.isDeleted || item.quantity <= 0.0) return null
        if (consumedAmount > item.quantity + 0.0001) return null

        val currentQty = item.quantity
        val roundedConsumed = kotlin.math.round(consumedAmount * 100.0) / 100.0
        val effectiveConsumed = roundedConsumed.coerceAtMost(currentQty).coerceAtLeast(0.01)
        val remaining = kotlin.math.round((currentQty - effectiveConsumed) * 100.0) / 100.0

        val pattern = getConsumptionPattern(item.name) ?: ConsumptionPattern(itemName = item.name, unit = item.unit)
        val interval = if (pattern.lastConsumedTimestamp > 0) (now - pattern.lastConsumedTimestamp) else 0L
        val newAvg = if (interval > 0) {
            if (pattern.averageIntervalDays > 0) (pattern.averageIntervalDays + (interval / 86400000.0)) / 2.0
            else interval / 86400000.0
        } else pattern.averageIntervalDays

        insertConsumptionPattern(pattern.copy(
            totalConsumed = pattern.totalConsumed + 1,
            lastConsumedTimestamp = now,
            averageIntervalDays = newAvg,
            predictedNextNeed = now + (newAvg * 86400000.0).toLong()
        ))

        insertConsumedItem(ConsumedItem(
            name = item.name,
            quantity = effectiveConsumed,
            unit = item.unit,
            category = item.category,
            kcal = (item.kcal * (effectiveConsumed / currentQty.coerceAtLeast(0.001))).toInt()
        ))

        val deleted = remaining <= 0.001
        if (deleted) {
            deleteItem(item)
        } else {
            updateItem(item.copy(quantity = remaining))
        }

        return PartialConsumeResult(
            item = item,
            consumedAmount = effectiveConsumed,
            remainingQuantity = if (deleted) 0.0 else remaining,
            depleted = deleted
        )
    }
}

data class PartialConsumeResult(
    val item: FridgeItem,
    val consumedAmount: Double,
    val remainingQuantity: Double,
    val depleted: Boolean
)

typealias FridgeDao = FridgeItemDao

/** Für entfernte Artikel sind weder Notizen noch Bilder oder Einkaufsdaten nötig. */
internal fun FridgeItem.toQuickShareDeletionMarker(): FridgeItem = FridgeItem(
    id = id,
    householdId = householdId,
    name = "",
    quantity = 0.0,
    purchaseDate = 0L,
    lastModified = lastModified,
    isDeleted = true
)

private fun logSyncConflict(reason: String) {
    com.example.myapplication.AppLogger.log("Quick Share übersprungen – $reason")
}

private fun nextLocalTimestamp(previous: Long, proposed: Long): Long {
    val next = if (previous == Long.MAX_VALUE) Long.MAX_VALUE else previous + 1L
    return maxOf(next, proposed, System.currentTimeMillis())
}

internal fun sameStockLine(a: ShoppingItem, b: ShoppingItem): Boolean {
    fun key(value: String?) = value.orEmpty().trim().lowercase(java.util.Locale.ROOT).replace(Regex("""\s+"""), " ")
    return !a.isChecked && !b.isChecked && a.urgency == "STOCK" && b.urgency == "STOCK" &&
        key(a.name) == key(b.name) && key(a.unit) == key(b.unit) &&
        key(a.category) == key(b.category) && key(a.store) == key(b.store)
}
