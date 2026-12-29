// FIX: Automatisches Produktrückruf-Warnsystem (BVL) mit rotem Warndreieck und Detail-Dialog integriert.
package com.example.myapplication.data

import androidx.annotation.Keep
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Keep
@Entity(tableName = "product_recalls")
data class ProductRecall(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val manufacturer: String = "",
    val reason: String = "",
    val link: String = "",
    val publishDate: Long = System.currentTimeMillis()
)

@Dao
interface ProductRecallDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecalls(recalls: List<ProductRecall>)

    @Query("""
        SELECT * FROM product_recalls 
        WHERE LOWER(title) LIKE '%' || LOWER(:query) || '%' 
           OR LOWER(manufacturer) LIKE '%' || LOWER(:query) || '%'
        LIMIT 1
    """)
    suspend fun findRecallForQuery(query: String): ProductRecall?

    @Query("SELECT * FROM product_recalls ORDER BY publishDate DESC")
    suspend fun getAllRecalls(): List<ProductRecall>

    @Query("SELECT * FROM product_recalls ORDER BY publishDate DESC")
    fun getAllRecallsFlow(): Flow<List<ProductRecall>>

    @Query("DELETE FROM product_recalls WHERE publishDate < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long)

    @Query("DELETE FROM product_recalls")
    suspend fun clearAll()
}
