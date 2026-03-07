package com.rex.transactions.automation.selectors

/**
 * UI selectors for Wave app
 * These selectors are based on Wave app version 6.x
 * May need updates for different versions
 */
object WaveSelectors {
    
    // Package name
    const val PACKAGE_NAME = "com.wave.personal"
    
    // Main navigation
    const val BOTTOM_NAV_HOME = "com.wave.personal:id/navigation_home"
    const val BOTTOM_NAV_HISTORY = "com.wave.personal:id/navigation_history"
    const val BOTTOM_NAV_CARDS = "com.wave.personal:id/navigation_cards"
    const val BOTTOM_NAV_MORE = "com.wave.personal:id/navigation_more"
    
    // Transaction list
    const val TRANSACTION_LIST = "com.wave.personal:id/transaction_list"
    const val TRANSACTION_ITEM = "com.wave.personal:id/transaction_item"
    const val TRANSACTION_AMOUNT = "com.wave.personal:id/transaction_amount"
    const val TRANSACTION_RECIPIENT = "com.wave.personal:id/transaction_recipient"
    const val TRANSACTION_DATE = "com.wave.personal:id/transaction_date"
    const val TRANSACTION_REFERENCE = "com.wave.personal:id/transaction_reference"
    const val TRANSACTION_TYPE_ICON = "com.wave.personal:id/transaction_type_icon"
    
    // Text patterns
    const val SENT_PATTERN = "Envoyé"
    const val RECEIVED_PATTERN = "Reçu"
    const val AMOUNT_PATTERN = "F CFA"
    
    // Alternative selectors (text-based)
    const val HISTORY_TEXT = "Historique"
    const val TRANSACTIONS_TEXT = "Transactions"
    
    // Loading indicators
    const val PROGRESS_BAR = "android:id/progress"
    const val LOADING_SPINNER = "com.wave.personal:id/loading_spinner"
    
    // Error messages
    const val ERROR_MESSAGE = "com.wave.personal:id/error_message"
    const val RETRY_BUTTON = "com.wave.personal:id/retry_button"
    
    // Scroll indicators
    const val RECYCLER_VIEW = "androidx.recyclerview.widget.RecyclerView"
    const val SCROLL_VIEW = "android.widget.ScrollView"

    // Search
    const val SEARCH_EDITTEXT_CLASS = "android.widget.EditText"
}

/**
 * Selector utilities for Wave
 */
object WaveSelectorUtils {
    
    /**
     * Get transaction amount selector based on version
     */
    fun getAmountSelector(): String {
        // Can be extended to support multiple versions
        return WaveSelectors.TRANSACTION_AMOUNT
    }
    
    /**
     * Get recipient selector based on version
     */
    fun getRecipientSelector(): String {
        return WaveSelectors.TRANSACTION_RECIPIENT
    }
    
    /**
     * Check if text indicates sent transaction
     */
    fun isSentTransaction(text: String): Boolean {
        return text.contains(WaveSelectors.SENT_PATTERN, ignoreCase = true) ||
               text.contains("Envoi", ignoreCase = true) ||
               text.contains("Sent", ignoreCase = true)
    }
    
    /**
     * Check if text indicates received transaction
     */
    fun isReceivedTransaction(text: String): Boolean {
        return text.contains(WaveSelectors.RECEIVED_PATTERN, ignoreCase = true) ||
               text.contains("Réception", ignoreCase = true) ||
               text.contains("Received", ignoreCase = true)
    }
    
    /**
     * Extract amount from text
     */
    fun extractAmount(text: String): String {
        // Remove currency and format
        return text.replace(WaveSelectors.AMOUNT_PATTERN, "")
                  .replace(",", "")
                  .replace(".", "")
                  .trim()
    }
}
