// FIX: Room-DB für Offline-Sync vorbereitet (UUIDs, Soft Deletes, Timestamps)
package com.example.myapplication.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface ProductDao {
    @Query("SELECT COUNT(*) FROM market_products WHERE isDeleted = 0")
    fun observeAvailableCount(): kotlinx.coroutines.flow.Flow<Int>


    @Query("SELECT * FROM market_products WHERE receiptPattern = :pattern AND isDeleted = 0 LIMIT 1")
    suspend fun findByReceiptPattern(pattern: String): ProductEntity?

    @Query("""
        SELECT * FROM market_products 
        WHERE (cleanName = :cleanName 
           OR cleanName LIKE '%' || :cleanName || '%' 
           OR :cleanName LIKE '%' || cleanName || '%'
           OR receiptPattern LIKE '%' || :cleanName || '%')
          AND isDeleted = 0
        ORDER BY 
           CASE 
               WHEN cleanName = :cleanName THEN 1 
               WHEN cleanName LIKE :cleanName || '%' THEN 2 
               WHEN :cleanName LIKE cleanName || '%' THEN 3
               ELSE 4 
           END, 
           purchase_count DESC 
        LIMIT 1
    """)
    suspend fun findByCleanName(cleanName: String): ProductEntity?

    @Query("SELECT * FROM market_products WHERE receiptPattern = :pattern AND market = :market AND isDeleted = 0 LIMIT 1")
    suspend fun findByReceiptPatternAndMarket(pattern: String, market: String): ProductEntity?

    @Query("""
        SELECT * FROM market_products 
        WHERE (cleanName = :cleanName 
           OR cleanName LIKE '%' || :cleanName || '%' 
           OR :cleanName LIKE '%' || cleanName || '%'
           OR receiptPattern LIKE '%' || :cleanName || '%')
          AND market = :market
          AND isDeleted = 0
        ORDER BY 
           CASE 
               WHEN cleanName = :cleanName THEN 1 
               WHEN cleanName LIKE :cleanName || '%' THEN 2 
               ELSE 3 
           END, 
           purchase_count DESC 
        LIMIT 1
    """)
    suspend fun findByCleanNameAndMarket(cleanName: String, market: String): ProductEntity?

    @Query("SELECT * FROM market_products WHERE (cleanName LIKE '%' || :query || '%' OR receiptPattern LIKE '%' || :query || '%') AND isDeleted = 0 ORDER BY purchase_count DESC LIMIT :limit")
    suspend fun searchProductsFast(query: String, limit: Int = 50): List<ProductEntity>

    @Query("""
        SELECT * FROM market_products 
        WHERE (cleanName LIKE '%' || :query || '%' 
           OR receiptPattern LIKE '%' || :query || '%')
          AND isDeleted = 0
        ORDER BY 
           CASE 
               WHEN cleanName LIKE :query || '%' THEN 1 
               WHEN receiptPattern LIKE :query || '%' THEN 2 
               ELSE 3 
           END, 
           purchase_count DESC, id
    """)
    fun searchProducts(query: String): PagingSource<Int, ProductEntity>

    @Query("SELECT COUNT(*) FROM market_products WHERE isDeleted = 0")
    suspend fun getProductCount(): Int

    @Query("""
        SELECT * FROM market_products 
        WHERE (receiptPattern = :pattern 
           OR cleanName = :pattern 
           OR :pattern LIKE '%' || receiptPattern || '%' 
           OR :pattern LIKE '%' || cleanName || '%')
          AND isDeleted = 0
        ORDER BY 
           CASE 
               WHEN receiptPattern = :pattern THEN 1 
               WHEN cleanName = :pattern THEN 2 
               ELSE 3 
           END, 
           purchase_count DESC 
        LIMIT 1
    """)
    suspend fun matchOcrText(pattern: String): ProductEntity?

    @Query("""
        SELECT * FROM market_products 
        WHERE (cleanName LIKE '%' || :query || '%' 
           OR receiptPattern LIKE '%' || :query || '%')
          AND isDeleted = 0
        ORDER BY 
           CASE 
               WHEN cleanName LIKE :query || '%' THEN 1 
               WHEN receiptPattern LIKE :query || '%' THEN 2 
               ELSE 3 
           END, 
           purchase_count DESC 
        LIMIT :limit
    """)
    suspend fun searchAutocomplete(query: String, limit: Int = 10): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductEntity)

    /**
     * Aktualisiert ein Produkt (z. B. für Last-Write-Wins Synchronisation).
     */
    @Update
    suspend fun updateProduct(product: ProductEntity)

    /**
     * Soft Delete via @Update: Setzt isDeleted auf true und aktualisiert updatedAt.
     */
    @Update
    suspend fun delete(product: ProductEntity)

    /**
     * Soft Delete per ID mit Aktualisierung des updatedAt Zeitstempels.
     */
    @Query("UPDATE market_products SET isDeleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDeleteById(id: String, updatedAt: Long = System.currentTimeMillis())

    /**
     * Holt alle geänderten oder gelöschten Produkte seit einem Zeitstempel für P2P-Sync.
     */
    @Query("SELECT * FROM market_products WHERE updatedAt > :sinceTimestamp ORDER BY updatedAt ASC")
    suspend fun getProductsChangedSince(sinceTimestamp: Long): List<ProductEntity>

    /**
     * Lädt ein aktives Produkt per UUID (filtert Soft Deletes heraus).
     */
    @Query("SELECT * FROM market_products WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    /**
     * Lädt ein Produkt per UUID unabhängig vom Soft-Delete-Status für Last-Write-Wins Konfliktauflösung.
     */
    @Query("SELECT * FROM market_products WHERE id = :id LIMIT 1")
    suspend fun getProductByIdForSync(id: String): ProductEntity?
}
