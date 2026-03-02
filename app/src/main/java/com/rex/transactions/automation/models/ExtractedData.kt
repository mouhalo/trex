package com.rex.transactions.automation.models

/**
 * Data class representing extracted transaction data from UI automation
 */
data class ExtractedData(
    val amount: String,
    val recipient: String?,
    val date: String,
    val reference: String?,
    val type: TransactionType,
    val rawData: String = "",
    val confidence: Double = 0.95 // High confidence for UiAutomator2
)

/**
 * Transaction type extracted from UI
 */
enum class TransactionType {
    SENT,
    RECEIVED,
    UNKNOWN
}

/**
 * Automation result wrapper
 */
data class AutomationResult(
    val success: Boolean,
    val extractedData: List<ExtractedData>,
    val error: String? = null,
    val totalProcessed: Int = 0
)

/**
 * Capture state for automation
 */
enum class CaptureState {
    IDLE,
    INITIALIZING,
    CAPTURING,
    PAUSED,
    STOPPING,
    ERROR
}
