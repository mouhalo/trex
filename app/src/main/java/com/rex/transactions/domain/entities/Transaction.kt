package com.rex.transactions.domain.entities

import java.time.LocalDateTime

/**
 * Transaction domain entity representing a financial transaction
 */
data class Transaction(
    val id: String,
    val serviceOrApp: String,           // Orange Money, Wave, Wari, etc.
    val amount: Double,                 // Amount in FCFA
    val date: LocalDateTime,            // Transaction date and time
    val recipient: String,              // Recipient name or identifier
    val reference: String,              // Transaction reference/ID
    val direction: TransactionDirection, // Incoming or outgoing
    val rawText: String,                // Original SMS or captured text
    val confidence: Double,             // AI confidence score (0.0 to 1.0)
    val source: TransactionSource,      // Source of the transaction data
    val category: String? = null,       // Optional category
    val description: String? = null     // Optional description
)

/**
 * Transaction direction enum
 */
enum class TransactionDirection {
    INCOMING,  // Money received
    OUTGOING   // Money sent
}

/**
 * Transaction source enum
 */
enum class TransactionSource {
    SMS,            // From SMS analysis
    SCREEN_CAPTURE, // From screen capture OCR
    MANUAL          // Manually entered
}
