package com.rex.transactions.automation.utils

import kotlinx.coroutines.delay
import timber.log.Timber
import kotlin.math.min
import kotlin.math.pow

/**
 * Utility class for retry operations with exponential backoff
 */
object RetryUtils {
    
    /**
     * Configuration for retry operations
     */
    data class RetryConfig(
        val maxAttempts: Int = 3,
        val initialDelayMs: Long = 1000,
        val maxDelayMs: Long = 10000,
        val backoffMultiplier: Double = 2.0,
        val shouldRetry: (Exception) -> Boolean = { true }
    )
    
    /**
     * Result of a retry operation
     */
    sealed class RetryResult<T> {
        data class Success<T>(val value: T, val attemptNumber: Int) : RetryResult<T>()
        data class Failure<T>(val lastException: Exception, val totalAttempts: Int) : RetryResult<T>()
    }
    
    /**
     * Execute a suspending function with retry logic and exponential backoff
     */
    suspend fun <T> retryWithBackoff(
        config: RetryConfig = RetryConfig(),
        operation: suspend (attemptNumber: Int) -> T
    ): RetryResult<T> {
        var lastException: Exception? = null
        var currentDelay = config.initialDelayMs
        
        repeat(config.maxAttempts) { attemptIndex ->
            val attemptNumber = attemptIndex + 1
            
            try {
                Timber.d("Retry attempt $attemptNumber of ${config.maxAttempts}")
                val result = operation(attemptNumber)
                
                if (attemptNumber > 1) {
                    Timber.d("Operation succeeded on attempt $attemptNumber")
                }
                
                return RetryResult.Success(result, attemptNumber)
                
            } catch (e: Exception) {
                lastException = e
                Timber.w(e, "Attempt $attemptNumber failed")
                
                // Check if we should retry
                if (!config.shouldRetry(e)) {
                    Timber.e("Exception is not retryable, stopping retry attempts")
                    return RetryResult.Failure(e, attemptNumber)
                }
                
                // Don't delay after the last attempt
                if (attemptNumber < config.maxAttempts) {
                    Timber.d("Waiting ${currentDelay}ms before next attempt")
                    delay(currentDelay)
                    
                    // Calculate next delay with exponential backoff
                    currentDelay = min(
                        (currentDelay * config.backoffMultiplier).toLong(),
                        config.maxDelayMs
                    )
                }
            }
        }
        
        return RetryResult.Failure(
            lastException ?: Exception("All retry attempts failed"),
            config.maxAttempts
        )
    }
    
    /**
     * Simple retry helper that throws on failure
     */
    suspend fun <T> retryOrThrow(
        config: RetryConfig = RetryConfig(),
        operation: suspend (attemptNumber: Int) -> T
    ): T {
        return when (val result = retryWithBackoff(config, operation)) {
            is RetryResult.Success -> result.value
            is RetryResult.Failure -> throw result.lastException
        }
    }
    
    /**
     * Retry with custom delay pattern
     */
    suspend fun <T> retryWithCustomDelays(
        delays: List<Long>,
        operation: suspend (attemptNumber: Int) -> T
    ): RetryResult<T> {
        var lastException: Exception? = null
        
        delays.forEachIndexed { index, delayMs ->
            val attemptNumber = index + 1
            
            try {
                val result = operation(attemptNumber)
                return RetryResult.Success(result, attemptNumber)
            } catch (e: Exception) {
                lastException = e
                Timber.w(e, "Attempt $attemptNumber failed")
                
                if (index < delays.size - 1) {
                    delay(delayMs)
                }
            }
        }
        
        // Try one more time without delay
        try {
            val result = operation(delays.size + 1)
            return RetryResult.Success(result, delays.size + 1)
        } catch (e: Exception) {
            return RetryResult.Failure(e, delays.size + 1)
        }
    }
    
    /**
     * Common retry configurations
     */
    object Configs {
        val FAST = RetryConfig(
            maxAttempts = 3,
            initialDelayMs = 500,
            maxDelayMs = 2000,
            backoffMultiplier = 2.0
        )
        
        val STANDARD = RetryConfig(
            maxAttempts = 3,
            initialDelayMs = 1000,
            maxDelayMs = 5000,
            backoffMultiplier = 2.0
        )
        
        val AGGRESSIVE = RetryConfig(
            maxAttempts = 5,
            initialDelayMs = 1000,
            maxDelayMs = 30000,
            backoffMultiplier = 3.0
        )
        
        val NETWORK = RetryConfig(
            maxAttempts = 4,
            initialDelayMs = 2000,
            maxDelayMs = 15000,
            backoffMultiplier = 2.5,
            shouldRetry = { e ->
                // Retry on network-related exceptions
                e.message?.contains("network", ignoreCase = true) == true ||
                e.message?.contains("timeout", ignoreCase = true) == true ||
                e.message?.contains("connection", ignoreCase = true) == true
            }
        )
    }
    
    /**
     * Check if an exception is retryable based on common patterns
     */
    fun isRetryableException(e: Exception): Boolean {
        return when {
            // Network errors
            e.message?.contains("network", ignoreCase = true) == true -> true
            e.message?.contains("timeout", ignoreCase = true) == true -> true
            e.message?.contains("connection", ignoreCase = true) == true -> true
            
            // Temporary failures
            e.message?.contains("temporary", ignoreCase = true) == true -> true
            e.message?.contains("unavailable", ignoreCase = true) == true -> true
            
            // Specific exception types that shouldn't be retried
            e is IllegalArgumentException -> false
            e is IllegalStateException -> false
            e is SecurityException -> false
            
            // Default: retry
            else -> true
        }
    }
}