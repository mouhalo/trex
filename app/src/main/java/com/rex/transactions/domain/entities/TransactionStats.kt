package com.rex.transactions.domain.entities

import java.time.LocalDateTime

/**
 * Transaction statistics domain entity
 */
data class TransactionStats(
    val totalTransactions: Int,
    val totalIncoming: Double,              // Total money received
    val totalOutgoing: Double,              // Total money sent
    val balance: Double,                    // Current balance (incoming - outgoing)
    val lastUpdate: LocalDateTime,          // Last statistics update
    val monthlyStats: Map<String, Double>,  // Monthly statistics (YYYY-MM -> amount)
    val serviceStats: Map<String, Double>,  // Statistics per service
    val weeklyStats: Map<String, Double>,   // Weekly statistics
    val categoryStats: Map<String, Double>, // Statistics per category
    val averageTransactionAmount: Double,   // Average transaction amount
    val mostUsedService: String,           // Most frequently used service
    val transactionTrend: TrendDirection   // Transaction trend (up/down/stable)
)

/**
 * Trend direction enum
 */
enum class TrendDirection {
    UP,
    DOWN,
    STABLE
}

/**
 * Period type for statistics
 */
enum class StatsPeriod {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY,
    ALL_TIME
}
