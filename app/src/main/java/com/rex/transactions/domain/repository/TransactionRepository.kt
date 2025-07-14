package com.rex.transactions.domain.repository

import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionStats
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/**
 * Repository interface for Transaction operations
 */
interface TransactionRepository {
    
    /**
     * Get all transactions as Flow
     */
    fun getAllTransactions(): Flow<List<Transaction>>
    
    /**
     * Get transactions by service
     */
    fun getTransactionsByService(service: String): Flow<List<Transaction>>
    
    /**
     * Get transactions by direction
     */
    fun getTransactionsByDirection(direction: TransactionDirection): Flow<List<Transaction>>
    
    /**
     * Get transactions within date range
     */
    fun getTransactionsByDateRange(
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<Transaction>>
    
    /**
     * Search transactions
     */
    fun searchTransactions(query: String): Flow<List<Transaction>>
    
    /**
     * Get transaction by ID
     */
    suspend fun getTransactionById(id: String): Transaction?
    
    /**
     * Get transaction statistics
     */
    suspend fun getTransactionStats(): TransactionStats
    
    /**
     * Get latest transactions
     */
    suspend fun getLatestTransactions(limit: Int): List<Transaction>
    
    /**
     * Add new transaction
     */
    suspend fun addTransaction(transaction: Transaction): Result<Unit>
    
    /**
     * Add multiple transactions
     */
    suspend fun addTransactions(transactions: List<Transaction>): Result<Unit>
    
    /**
     * Update transaction
     */
    suspend fun updateTransaction(transaction: Transaction): Result<Unit>
    
    /**
     * Delete transaction
     */
    suspend fun deleteTransaction(id: String): Result<Unit>
    
    /**
     * Delete all transactions
     */
    suspend fun deleteAllTransactions(): Result<Unit>
    
    /**
     * Get transactions count
     */
    suspend fun getTransactionCount(): Int
    
    /**
     * Export transactions to JSON
     */
    suspend fun exportTransactionsToJson(): Result<String>
    
    /**
     * Export transactions to CSV
     */
    suspend fun exportTransactionsToCSV(): Result<String>
}
