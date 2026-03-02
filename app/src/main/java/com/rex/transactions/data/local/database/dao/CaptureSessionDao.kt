package com.rex.transactions.data.local.database.dao

import androidx.room.*
import com.rex.transactions.data.local.database.entities.CaptureSessionEntity

@Dao
interface CaptureSessionDao {
    @Insert
    suspend fun insert(session: CaptureSessionEntity)

    @Update
    suspend fun update(session: CaptureSessionEntity)

    @Query("""
        SELECT * FROM capture_sessions
        WHERE status = 'COMPLETED'
        ORDER BY ended_at DESC LIMIT 1
    """)
    suspend fun getLastCompleted(): CaptureSessionEntity?

    @Query("SELECT * FROM capture_sessions WHERE id = :id")
    suspend fun getById(id: String): CaptureSessionEntity?
}
