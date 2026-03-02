package com.rex.transactions.automation.extractors

import com.rex.transactions.automation.models.ExtractedData

/**
 * Base interface for all transaction extractors
 */
interface BaseExtractor {
    
    /**
     * Extract transactions from the current app
     * @param onTransactionScanned Callback invoked when a transaction line is read
     * @return List of extracted transaction data
     */
    suspend fun extractTransactions(
        onTransactionScanned: suspend () -> Unit = {},
        isTransactionAlreadySaved: (Double, String, String, String) -> Boolean = { _, _, _, _ -> false }
    ): List<ExtractedData>
    
    /**
     * Check if the target app is running
     * @return true if app is in foreground
     */
    suspend fun isAppRunning(): Boolean
    
    /**
     * Launch the target app
     * @return true if launch successful
     */
    suspend fun launchApp(): Boolean
    
    /**
     * Navigate to transaction history
     * @return true if navigation successful
     */
    suspend fun navigateToTransactions(): Boolean
    
    /**
     * Get the package name of the target app
     */
    fun getPackageName(): String
    
    /**
     * Clean up resources
     */
    fun cleanup()
}
