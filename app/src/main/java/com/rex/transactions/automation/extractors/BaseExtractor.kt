package com.rex.transactions.automation.extractors

import android.graphics.Bitmap
import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.capture.ScreenshotCapture
import com.rex.transactions.data.local.database.dao.CaptureHistoryDao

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
        onTransactionScanned: suspend (amount: String, date: String) -> Unit = { _, _ -> },
        isTransactionAlreadySaved: (Double, String, String, String) -> Boolean = { _, _, _, _ -> false }
    ): List<ExtractedData>

    /**
     * Extract transactions using Vision API (screenshot-based).
     * Captures modal screenshots and calls onBatchReady every [batchSize] screenshots.
     * The caller processes each batch immediately before capture continues.
     * Returns total number of screenshots captured.
     */
    suspend fun extractTransactionsVision(
        onTransactionScanned: suspend (amount: String, date: String) -> Unit = { _, _ -> },
        captureHistoryDao: CaptureHistoryDao? = null,
        screenshotCapture: ScreenshotCapture? = null,
        batchSize: Int = 15,
        onBatchReady: suspend (List<Pair<Bitmap, Int>>) -> Unit = {}
    ): Int = 0

    /**
     * Extract transactions using local text parsing (no API, no screenshots).
     * Opens each modal, reads AccessibilityService text nodes, and parses locally.
     * Returns total number of transactions extracted.
     */
    suspend fun extractTransactionsLocal(
        localExtractionService: com.rex.transactions.capture.local.LocalExtractionService,
        onTransactionScanned: suspend (amount: String, date: String) -> Unit = { _, _ -> },
        captureHistoryDao: CaptureHistoryDao? = null,
        onTransactionExtracted: suspend (ExtractedData) -> Unit = {}
    ): Int = 0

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
