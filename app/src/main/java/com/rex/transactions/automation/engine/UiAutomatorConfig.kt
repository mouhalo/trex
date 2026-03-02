package com.rex.transactions.automation.engine

/**
 * Configuration for UiAutomator2 engine
 */
data class UiAutomatorConfig(
    val waitTimeout: Long = 5000L,              // Default wait timeout in ms
    val scrollTimeout: Long = 2000L,            // Scroll animation timeout
    val scrollDistance: Int = 200,              // Scroll distance in pixels
    val maxScrollAttempts: Int = 10,            // Maximum scroll attempts
    val captureDelay: Long = 500L,              // Delay between captures
    val elementWaitTime: Long = 1000L,          // Wait time for element to appear
    val retryCount: Int = 3,                    // Retry count for failed operations
    val debugMode: Boolean = false              // Enable debug logging
)

/**
 * Scroll direction for automation
 */
enum class ScrollDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}

/**
 * UI element selector strategies
 */
enum class SelectorStrategy {
    RESOURCE_ID,
    TEXT,
    TEXT_CONTAINS,
    CONTENT_DESC,
    CLASS_NAME,
    XPATH
}
