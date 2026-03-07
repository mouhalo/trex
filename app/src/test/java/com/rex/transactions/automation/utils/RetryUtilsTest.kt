package com.rex.transactions.automation.utils

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class RetryUtilsTest {
    
    @Test
    fun `retryWithBackoff should succeed on first attempt`() = runBlocking {
        var attempts = 0
        
        val result = RetryUtils.retryWithBackoff {
            attempts++
            "success"
        }
        
        assertTrue("Should succeed", result is RetryUtils.RetryResult.Success)
        assertEquals("Should return correct value", "success", (result as RetryUtils.RetryResult.Success).value)
        assertEquals("Should only try once", 1, attempts)
    }
    
    @Test
    fun `retryWithBackoff should retry on failure and eventually succeed`() = runBlocking {
        val attempts = AtomicInteger(0)
        
        val result = RetryUtils.retryWithBackoff(
            config = RetryUtils.RetryConfig(maxAttempts = 3, initialDelayMs = 10)
        ) {
            val attempt = attempts.incrementAndGet()
            if (attempt < 3) {
                throw Exception("Attempt $attempt failed")
            }
            "success on attempt $attempt"
        }
        
        assertTrue("Should succeed", result is RetryUtils.RetryResult.Success)
        assertEquals("Should succeed on third attempt", 3, (result as RetryUtils.RetryResult.Success).attemptNumber)
        assertEquals("Should have tried 3 times", 3, attempts.get())
    }
    
    @Test
    fun `retryWithBackoff should fail after max attempts`() = runBlocking {
        val attempts = AtomicInteger(0)
        
        val result = RetryUtils.retryWithBackoff(
            config = RetryUtils.RetryConfig(maxAttempts = 3, initialDelayMs = 10)
        ) {
            attempts.incrementAndGet()
            throw Exception("Always fails")
        }
        
        assertTrue("Should fail", result is RetryUtils.RetryResult.Failure)
        assertEquals("Should have tried max attempts", 3, (result as RetryUtils.RetryResult.Failure).totalAttempts)
        assertEquals("Should have tried 3 times", 3, attempts.get())
    }
    
    @Test
    fun `retryWithBackoff should respect shouldRetry predicate`() = runBlocking {
        val attempts = AtomicInteger(0)
        
        val result = RetryUtils.retryWithBackoff(
            config = RetryUtils.RetryConfig(
                maxAttempts = 5,
                initialDelayMs = 10,
                shouldRetry = { e -> e.message?.contains("fatal") == false }
            )
        ) {
            val attempt = attempts.incrementAndGet()
            if (attempt == 2) {
                throw Exception("fatal error")
            }
            throw Exception("retryable error")
        }
        
        assertTrue("Should fail", result is RetryUtils.RetryResult.Failure)
        assertEquals("Should stop at fatal error", 2, (result as RetryUtils.RetryResult.Failure).totalAttempts)
        assertEquals("Should have tried 2 times", 2, attempts.get())
    }
    
    @Test
    fun `retryOrThrow should return value on success`() = runBlocking {
        val result = RetryUtils.retryOrThrow {
            "success"
        }
        
        assertEquals("Should return success value", "success", result)
    }
    
    @Test(expected = Exception::class)
    fun `retryOrThrow should throw on failure`(): Nothing = runBlocking {
        RetryUtils.retryOrThrow(
            config = RetryUtils.RetryConfig(maxAttempts = 2, initialDelayMs = 10)
        ) {
            throw Exception("Alwùays fails")
        }
    }
    
    @Test
    fun `retryWithCustomDelays should use provided delays`() = runBlocking {
        val attempts = AtomicInteger(0)
        val delays = listOf(10L, 20L, 30L)
        val startTime = System.currentTimeMillis()
        
        val result = RetryUtils.retryWithCustomDelays(delays) {
            val attempt = attempts.incrementAndGet()
            if (attempt <= 3) {
                throw Exception("Attempt $attempt failed")
            }
            "success"
        }
        
        val totalTime = System.currentTimeMillis() - startTime
        
        assertTrue("Should succeed", result is RetryUtils.RetryResult.Success)
        assertEquals("Should succeed on fourth attempt", 4, (result as RetryUtils.RetryResult.Success).attemptNumber)
        assertTrue("Should have taken at least sum of delays", totalTime >= 60) // 10+20+30
    }
    
    @Test
    fun `isRetryableException should identify network errors`() {
        val networkErrors = listOf(
            Exception("Network timeout"),
            Exception("Connection refused"),
            Exception("Network is unreachable")
        )
        
        networkErrors.forEach { error ->
            assertTrue(
                "Should identify '${error.message}' as retryable",
                RetryUtils.isRetryableException(error)
            )
        }
    }
    
    @Test
    fun `isRetryableException should not retry illegal arguments`() {
        val nonRetryableErrors = listOf(
            IllegalArgumentException("Invalid input"),
            IllegalStateException("Invalid state"),
            SecurityException("Access denied")
        )
        
        nonRetryableErrors.forEach { error ->
            assertFalse(
                "Should not retry ${error::class.simpleName}",
                RetryUtils.isRetryableException(error)
            )
        }
    }
    
    @Test
    fun `predefined configs should have expected values`() {
        // Test FAST config
        assertEquals(3, RetryUtils.Configs.FAST.maxAttempts)
        assertEquals(500L, RetryUtils.Configs.FAST.initialDelayMs)
        assertEquals(2000L, RetryUtils.Configs.FAST.maxDelayMs)
        
        // Test STANDARD config
        assertEquals(3, RetryUtils.Configs.STANDARD.maxAttempts)
        assertEquals(1000L, RetryUtils.Configs.STANDARD.initialDelayMs)
        assertEquals(5000L, RetryUtils.Configs.STANDARD.maxDelayMs)
        
        // Test AGGRESSIVE config
        assertEquals(5, RetryUtils.Configs.AGGRESSIVE.maxAttempts)
        assertEquals(1000L, RetryUtils.Configs.AGGRESSIVE.initialDelayMs)
        assertEquals(30000L, RetryUtils.Configs.AGGRESSIVE.maxDelayMs)
    }
    
    @Test
    fun `exponential backoff should increase delays`() = runBlocking {
        val delays = mutableListOf<Long>()
        var lastAttemptTime = System.currentTimeMillis()
        
        RetryUtils.retryWithBackoff(
            config = RetryUtils.RetryConfig(
                maxAttempts = 4,
                initialDelayMs = 100,
                backoffMultiplier = 2.0,
                maxDelayMs = 1000
            )
        ) { attemptNumber ->
            if (attemptNumber > 1) {
                val delay = System.currentTimeMillis() - lastAttemptTime
                delays.add(delay)
            }
            lastAttemptTime = System.currentTimeMillis()
            
            if (attemptNumber < 4) {
                throw Exception("Retry")
            }
            "success"
        }
        
        // Verify delays are increasing (with some tolerance for timing)
        assertTrue("First delay should be around 100ms", delays[0] >= 90)
        assertTrue("Second delay should be around 200ms", delays[1] >= 190)
        assertTrue("Third delay should be around 400ms", delays[2] >= 390)
    }
}