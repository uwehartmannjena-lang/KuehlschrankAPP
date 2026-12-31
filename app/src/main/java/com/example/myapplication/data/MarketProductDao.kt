// FIX: Room createFromAsset für market_products.db implementiert, Suchlogik für große Datenmengen optimiert.
package com.example.myapplication.data

import androidx.room.*
import androidx.paging.PagingSource

data class DictionaryRow(val position: Long, @Embedded val item: MarketProductEntry)

@Dao
interface MarketProductDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarketProducts(entries: List<MarketProductEntry>)

    @Query("SELECT COUNT(*) FROM market_dictionary")
    suspend fun getMarketProductCount(): Int

    // FIX: COLLATE NOCASE statt LOWER() für konsistente Suche
    @Query("""
        SELECT * FROM market_dictionary 
        WHERE receiptPattern LIKE :prefix || '%' COLLATE NOCASE
           OR cleanName LIKE :prefix || '%' COLLATE NOCASE
        ORDER BY purchase_count DESC, id
    """)
    fun getMarketProductsByPrefix(prefix: String): PagingSource<Int, MarketProductEntry>

    @Query("""
        SELECT m.* FROM market_dictionary m
        JOIN market_dictionary_fts fts ON m.rowid = fts.docid
        WHERE market_dictionary_fts MATCH :query
        ORDER BY m.purchase_count DESC
        LIMIT 50
    """)
    suspend fun searchMarketProductsFts(query: String): List<MarketProductEntry>

    @Query("""
        SELECT m.* FROM market_dictionary m
        JOIN market_dictionary_fts fts ON m.rowid = fts.docid
        WHERE market_dictionary_fts MATCH :query
        AND (:marketId IS NULL OR m.market_id = :marketId)
        ORDER BY m.purchase_count DESC
        LIMIT 50
    """)
    suspend fun searchMarketProductsFtsOptionalMarket(query: String, marketId: String?): List<MarketProductEntry>

    @Query("SELECT * FROM market_dictionary WHERE receiptPattern LIKE '%' || :query || '%' OR cleanName LIKE '%' || :query || '%' ORDER BY purchase_count DESC LIMIT 100")
    suspend fun searchMarketProductsLike(query: String): List<MarketProductEntry>

    @Query("SELECT * FROM market_dictionary WHERE receiptPattern LIKE '%' || :query || '%' OR cleanName LIKE '%' || :query || '%' ORDER BY purchase_count DESC LIMIT 5")
    suspend fun searchTop5MarketProductsLike(query: String): List<MarketProductEntry>

    // FIX: Alle Marktartikel in stabilen Seiten, ohne festen Ergebnisschnitt.
    @Query("SELECT * FROM market_dictionary WHERE market = :market OR market = 'general' ORDER BY CASE WHEN market = :market THEN 0 ELSE 1 END, purchase_count DESC, id")
    fun getAllMarketProductsForMarket(market: String): PagingSource<Int, MarketProductEntry>

    @Query("SELECT * FROM market_dictionary WHERE market = :market ORDER BY purchase_count DESC, id")
    fun getProductsByMarket(market: String): PagingSource<Int, MarketProductEntry>

    @Query("SELECT * FROM market_dictionary WHERE market = 'general' ORDER BY purchase_count DESC, id")
    fun getGeneralProducts(): PagingSource<Int, MarketProductEntry>

    @Query("SELECT * FROM market_dictionary ORDER BY purchase_count DESC, id")
    fun getAllMarketProducts(): PagingSource<Int, MarketProductEntry>

    // FIX: Fortsetzung über den Marktindex und die SQLite-Zeilennummer statt wiederholter Sortierung aller vorherigen Seiten.
    @Query("SELECT rowid AS position, * FROM market_dictionary WHERE market = :market AND rowid >= :start ORDER BY rowid LIMIT 129")
    suspend fun dictionaryWindow(market: String, start: Long): List<DictionaryRow>

    @Query("SELECT * FROM market_dictionary WHERE (receiptPattern = :pattern COLLATE NOCASE OR cleanName = :pattern COLLATE NOCASE) AND market = :market ORDER BY purchase_count DESC, id LIMIT 1")
    suspend fun findExactMatchByMarket(pattern: String, market: String): MarketProductEntry?

    @Query("SELECT * FROM market_dictionary WHERE receiptPattern = :pattern COLLATE NOCASE OR cleanName = :pattern COLLATE NOCASE LIMIT 1")
    suspend fun findExactMatchGeneral(pattern: String): MarketProductEntry?
}
