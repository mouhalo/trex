package com.rex.transactions.data.local.database.dao

import androidx.room.*
import com.rex.transactions.data.local.database.entities.TransactionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Transaction operations
 */
@Dao
interface TransactionDao {
    
    /**
     * Get all transactions ordered by date (newest first)
     */
    @Query("SELECT * FROM transactions ORDER BY date DESC")
    fun getAllTransactions(): Flow<List<TransactionEntity>>
    
    /**
     * Get transactions by service/app
     */
    @Query("SELECT * FROM transactions WHERE service_or_app = :service ORDER BY date DESC")
    fun getTransactionsByService(service: String): Flow<List<TransactionEntity>>
    
    /**
     * Get transactions by direction (INCOMING/OUTGOING)
     */
    @Query("SELECT * FROM transactions WHERE direction = :direction ORDER BY date DESC")
    fun getTransactionsByDirection(direction: String): Flow<List<TransactionEntity>>
    
    /**
     * Get transactions within date range
     */
    @Query("SELECT * FROM transactions WHERE date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    fun getTransactionsByDateRange(startDate: String, endDate: String): Flow<List<TransactionEntity>>
    
    /**
     * Search transactions by recipient or reference
     */
    @Query("SELECT * FROM transactions WHERE recipient LIKE :query OR reference LIKE :query ORDER BY date DESC")
    fun searchTransactions(query: String): Flow<List<TransactionEntity>>
    
    /**
     * Get transaction by ID
     */
    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getTransactionById(id: String): TransactionEntity?
    
    /**
     * Get total count of transactions
     */
    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getTransactionCount(): Int
    
    /**
     * Get sum of incoming transactions
     */
    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM transactions WHERE direction = 'INCOMING'")
    suspend fun getTotalIncoming(): Double
    
    /**
     * Get sum of outgoing transactions
     */
    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM transactions WHERE direction = 'OUTGOING'")
    suspend fun getTotalOutgoing(): Double
    
    /**
     * Get transactions grouped by service with totals
     */
    @Query("SELECT service_or_app, COUNT(*) as count, SUM(amount) as total FROM transactions GROUP BY service_or_app")
    suspend fun getTransactionStatsByService(): List<ServiceStats>
    
    /**
     * Get transactions for current month
     */
    @Query("SELECT * FROM transactions WHERE date LIKE :monthPattern ORDER BY date DESC")
    fun getTransactionsForMonth(monthPattern: String): Flow<List<TransactionEntity>>
    
    /**
     * Insert new transaction — silently ignored if dedup_key already exists
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransaction(transaction: TransactionEntity)
    
    /**
     * Insert multiple transactions — duplicates silently ignored via dedup_key
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    /**
     * Vérifie si une transaction avec cette clé de déduplication existe déjà
     */
    @Query("SELECT COUNT(*) FROM transactions WHERE dedup_key = :dedupKey AND dedup_key != ''")
    suspend fun existsByDedupKey(dedupKey: String): Int
    
    /**
     * Update transaction
     */
    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)
    
    /**
     * Delete transaction
     */
    @Delete
    suspend fun deleteTransaction(transaction: TransactionEntity)
    
    /**
     * Delete transaction by ID
     */
    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: String)
    
    /**
     * Delete all transactions
     */
    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()
    
    /**
     * Get latest transactions with limit
     */
    @Query("SELECT * FROM transactions ORDER BY date DESC LIMIT :limit")
    suspend fun getLatestTransactions(limit: Int): List<TransactionEntity>
}

/**
 * Data class for service statistics
 */
data class ServiceStats(
    val service_or_app: String,
    val count: Int,
    val total: Double
)
