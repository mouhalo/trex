package com.rex.transactions.data.repository

import com.rex.transactions.data.local.database.dao.TransactionDao
import com.rex.transactions.data.local.database.dao.ServiceStats
import com.rex.transactions.data.local.database.entities.toDomain
import com.rex.transactions.data.local.database.entities.toEntity
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionStats
import com.rex.transactions.domain.entities.TrendDirection
import com.rex.transactions.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import com.google.gson.Gson

/**
 * Implementation of TransactionRepository
 */
@Singleton
class TransactionRepositoryImpl @Inject constructor(
    private val transactionDao: TransactionDao,
    private val gson: Gson
) : TransactionRepository {
    
    override fun getAllTransactions(): Flow<List<Transaction>> {
        return transactionDao.getAllTransactions().map { entities ->
            entities.map { it.toDomain() }
        }
    }
    
    override fun getTransactionsByService(service: String): Flow<List<Transaction>> {
        return transactionDao.getTransactionsByService(service).map { entities ->
            entities.map { it.toDomain() }
        }
    }
    
    override fun getTransactionsByDirection(direction: TransactionDirection): Flow<List<Transaction>> {
        return transactionDao.getTransactionsByDirection(direction.name).map { entities ->
            entities.map { it.toDomain() }
        }
    }
    
    override fun getTransactionsByDateRange(
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<Transaction>> {
        val startStr = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val endStr = endDate.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        return transactionDao.getTransactionsByDateRange(startStr, endStr).map { entities ->
            entities.map { it.toDomain() }
        }
    }
    
    override fun searchTransactions(query: String): Flow<List<Transaction>> {
        val searchQuery = "%$query%"
        return transactionDao.searchTransactions(searchQuery).map { entities ->
            entities.map { it.toDomain() }
        }
    }
    
    override suspend fun getTransactionById(id: String): Transaction? {
        return transactionDao.getTransactionById(id)?.toDomain()
    }
    
    override suspend fun getTransactionStats(): TransactionStats {
        return try {
            val totalCount = transactionDao.getTransactionCount()
            val totalIncoming = transactionDao.getTotalIncoming()
            val totalOutgoing = transactionDao.getTotalOutgoing()
            val balance = totalIncoming - totalOutgoing
            
            val serviceStats = transactionDao.getTransactionStatsByService()
                .associate { it.service_or_app to it.total }
            
            val mostUsedService = serviceStats.maxByOrNull { it.value }?.key ?: "N/A"
            val averageAmount = if (totalCount > 0) (totalIncoming + totalOutgoing) / totalCount else 0.0
            
            TransactionStats(
                totalTransactions = totalCount,
                totalIncoming = totalIncoming,
                totalOutgoing = totalOutgoing,
                balance = balance,
                lastUpdate = LocalDateTime.now(),
                monthlyStats = calculateMonthlyStats(),
                serviceStats = serviceStats,
                weeklyStats = calculateWeeklyStats(),
                categoryStats = emptyMap(), // TODO: Implement categories
                averageTransactionAmount = averageAmount,
                mostUsedService = mostUsedService,
                transactionTrend = calculateTrend()
            )
        } catch (e: Exception) {
            // Return empty stats in case of error
            TransactionStats(
                totalTransactions = 0,
                totalIncoming = 0.0,
                totalOutgoing = 0.0,
                balance = 0.0,
                lastUpdate = LocalDateTime.now(),
                monthlyStats = emptyMap(),
                serviceStats = emptyMap(),
                weeklyStats = emptyMap(),
                categoryStats = emptyMap(),
                averageTransactionAmount = 0.0,
                mostUsedService = "N/A",
                transactionTrend = TrendDirection.STABLE
            )
        }
    }
    
    override suspend fun getLatestTransactions(limit: Int): List<Transaction> {
        return transactionDao.getLatestTransactions(limit).map { it.toDomain() }
    }
    
    override suspend fun addTransaction(transaction: Transaction): Result<Unit> {
        return try {
            transactionDao.insertTransaction(transaction.toEntity())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun addTransactions(transactions: List<Transaction>): Result<Unit> {
        return try {
            val entities = transactions.map { it.toEntity() }
            transactionDao.insertTransactions(entities)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateTransaction(transaction: Transaction): Result<Unit> {
        return try {
            transactionDao.updateTransaction(transaction.toEntity())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun deleteTransaction(id: String): Result<Unit> {
        return try {
            transactionDao.deleteTransactionById(id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun deleteAllTransactions(): Result<Unit> {
        return try {
            transactionDao.deleteAllTransactions()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun getTransactionCount(): Int {
        return transactionDao.getTransactionCount()
    }
    
    override suspend fun exportTransactionsToJson(): Result<String> {
        return try {
            val transactions = transactionDao.getAllTransactions()
            // This is a simplified version - in real implementation, collect from Flow
            val json = gson.toJson(emptyList<Transaction>()) // Placeholder
            Result.success(json)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun exportTransactionsToCSV(): Result<String> {
        return try {
            // TODO: Implement CSV export
            val csv = "id,service,amount,date,recipient,reference,direction\n" // Header placeholder
            Result.success(csv)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    private suspend fun calculateMonthlyStats(): Map<String, Double> {
        // TODO: Implement monthly statistics calculation
        return emptyMap()
    }
    
    private suspend fun calculateWeeklyStats(): Map<String, Double> {
        // TODO: Implement weekly statistics calculation
        return emptyMap()
    }
    
    private suspend fun calculateTrend(): TrendDirection {
        // TODO: Implement trend calculation logic
        return TrendDirection.STABLE
    }
}
