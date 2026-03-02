package com.rex.transactions.data.local.database.dao

import androidx.room.*
import com.rex.transactions.data.local.database.entities.CaptureHistoryEntity

@Dao
interface CaptureHistoryDao {
    @Query("""
        SELECT COUNT(*) FROM capture_history
        WHERE amount = :amount
        AND transaction_date LIKE :datePrefix || '%'
    """)
    suspend fun countByAmountAndDate(amount: Double, datePrefix: String): Int

    @Query("SELECT * FROM capture_history WHERE transaction_reference = :reference LIMIT 1")
    suspend fun getByReference(reference: String): CaptureHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: CaptureHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entities: List<CaptureHistoryEntity>)

    @Query("SELECT * FROM capture_history ORDER BY transaction_date DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 500): List<CaptureHistoryEntity>

    @Query("DELETE FROM capture_history WHERE captured_at < :beforeDate")
    suspend fun deleteOlderThan(beforeDate: String): Int
}
