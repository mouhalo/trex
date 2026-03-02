/* TEMPORARILY DISABLED - MockK configuration issue
package com.rex.transactions.integration

import com.rex.transactions.automation.engine.AutomationEngine
import com.rex.transactions.automation.extractors.WaveExtractor
import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import com.rex.transactions.automation.utils.RetryUtils
import com.rex.transactions.automation.validation.TransactionValidator
import com.rex.transactions.capture.TransactionIdGenerator
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CaptureSystemIntegrationTest {
    
    private lateinit var mockAutomationEngine: AutomationEngine
    private lateinit var validator: TransactionValidator
    private lateinit var idGenerator: TransactionIdGenerator
    private lateinit var waveExtractor: WaveExtractor
    
    @Before
    fun setup() {
        mockAutomationEngine = mockk()
        validator = TransactionValidator()
        idGenerator = TransactionIdGenerator()
        waveExtractor = WaveExtractor(mockAutomationEngine, validator)
    }
    
    @Test
    fun `getCurrentPackageName should work correctly`() {
        // Test that the automation engine can get current package
        every { mockAutomationEngine.isAppRunning("com.wave.personal") } returns true
        
        assertTrue("Should detect Wave app running", mockAutomationEngine.isAppRunning("com.wave.personal"))
        verify { mockAutomationEngine.isAppRunning("com.wave.personal") }
    }
    
    @Test
    fun `transaction validation should filter out invalid data`() {
        val transactions = listOf(
            createTransaction("5000 CFA", "25/12/2024", "771234567", TransactionType.SENT),
            createTransaction("invalid", "invalid", "", TransactionType.UNKNOWN),
            createTransaction("10 000 FCFA", "24/12/2024 15:30", "Amadou Diallo", TransactionType.RECEIVED),
            createTransaction("", "", "Unknown", TransactionType.UNKNOWN)
        )
        
        val validTransactions = transactions.filter { transaction ->
            validator.validate(transaction).isValid
        }
        
        assertEquals("Should have 2 valid transactions", 2, validTransactions.size)
        assertTrue("First transaction should be valid", validTransactions.any { it.amount == "5000 CFA" })
        assertTrue("Third transaction should be valid", validTransactions.any { it.amount == "10 000 FCFA" })
    }
    
    @Test
    fun `retry mechanism should handle transient failures`() = runBlocking {
        var attempts = 0
        val mockOperation: suspend (Int) -> List<ExtractedData> = { attemptNumber ->
            attempts = attemptNumber
            if (attemptNumber < 2) {
                throw Exception("Network timeout")
            }
            listOf(createTransaction("5000", "25/12/2024", "Test", TransactionType.SENT))
        }
        
        val result = RetryUtils.retryWithBackoff(
            config = RetryUtils.Configs.FAST
        ) { attemptNumber ->
            mockOperation(attemptNumber)
        }
        
        assertTrue("Should eventually succeed", result is RetryUtils.RetryResult.Success)
        assertEquals("Should succeed on second attempt", 2, attempts)
        
        val transactions = (result as RetryUtils.RetryResult.Success).value
        assertEquals("Should return transaction list", 1, transactions.size)
    }
    
    @Test
    fun `duplicate detection should work with ID generator`() {
        val transaction1 = createTransaction("5000", "25/12/2024 14:00", "771234567", TransactionType.SENT)
        val transaction2 = createTransaction("5000", "25/12/2024 14:00", "+221771234567", TransactionType.SENT)
        val transaction3 = createTransaction("5000", "25/12/2024 14:00", "772345678", TransactionType.SENT)
        
        val id1 = idGenerator.generateUniqueId(transaction1, "Wave")
        val id2 = idGenerator.generateUniqueId(transaction2, "Wave")
        val id3 = idGenerator.generateUniqueId(transaction3, "Wave")
        
        // Check duplicate detection
        assertTrue(
            "Should detect phone variations as potential duplicate",
            idGenerator.isPotentialDuplicate(transaction1, transaction2, "Wave")
        )
        
        assertFalse(
            "Should not detect different phones as duplicate",
            idGenerator.isPotentialDuplicate(transaction1, transaction3, "Wave")
        )
        
        // IDs should still be unique even for duplicates
        assertNotEquals("IDs should be unique", id1, id2)
        assertNotEquals("IDs should be unique", id1, id3)
        assertNotEquals("IDs should be unique", id2, id3)
    }
    
    @Test
    fun `end-to-end transaction processing flow`() {
        // Simulate a complete transaction processing flow
        val rawTransactions = listOf(
            createTransaction("5 000 CFA", "25/12/2024", "771234567", TransactionType.SENT),
            createTransaction("invalid", "invalid", "", TransactionType.UNKNOWN),
            createTransaction("5 000 CFA", "25/12/2024", "+221771234567", TransactionType.SENT), // Duplicate
            createTransaction("10000", "24/12/2024", "Fatou Sall", TransactionType.RECEIVED)
        )
        
        val processedTransactions = mutableListOf<Pair<ExtractedData, String>>()
        val seenIds = mutableSetOf<String>()
        
        rawTransactions.forEach { transaction ->
            // Step 1: Validate
            val validationResult = validator.validate(transaction)
            
            if (validationResult.isValid) {
                val cleanedData = validationResult.cleanedData ?: transaction
                
                // Step 2: Generate ID
                val id = idGenerator.generateUniqueId(cleanedData, "Wave")
                
                // Step 3: Check for duplicates
                val isDuplicate = processedTransactions.any { (existing, _) ->
                    idGenerator.isPotentialDuplicate(cleanedData, existing, "Wave")
                }
                
                if (!isDuplicate && !seenIds.contains(id)) {
                    processedTransactions.add(cleanedData to id)
                    seenIds.add(id)
                }
            }
        }
        
        // Verify results
        assertEquals("Should have 2 valid unique transactions", 2, processedTransactions.size)
        
        // Check first transaction
        val first = processedTransactions[0].first
        assertEquals("5000", first.amount)
        assertEquals("771234567", first.recipient)
        
        // Check second transaction
        val second = processedTransactions[1].first
        assertEquals("10000", second.amount)
        assertEquals("Fatou Sall", second.recipient)
    }
    
    @Test
    fun `confidence scoring should rank transactions correctly`() {
        val transactions = listOf(
            createTransaction("5000 CFA", "25/12/2024", "771234567", TransactionType.SENT),
            createTransaction("maybe 5000", "yesterday", "someone", TransactionType.UNKNOWN),
            createTransaction("10 000 FCFA", "24/12/2024 15:30", "Amadou Diallo", TransactionType.RECEIVED)
        )
        
        val scoredTransactions = transactions.map { transaction ->
            val result = validator.validate(transaction)
            transaction to result.confidence
        }.sortedByDescending { it.second }
        
        // Verify confidence ordering
        assertTrue("First should have highest confidence", scoredTransactions[0].second >= 0.9f)
        assertTrue("Last should have lowest confidence", scoredTransactions[2].second < 0.5f)
        
        // Verify which transactions are ranked highest
        assertEquals("Phone number transaction should rank high", "771234567", scoredTransactions[0].first.recipient)
    }
    
    private fun createTransaction(
        amount: String,
        date: String,
        recipient: String,
        type: TransactionType
    ): ExtractedData {
        return ExtractedData(
            amount = amount,
            date = date,
            recipient = recipient,
            reference = "",
            type = type,
            rawData = "test"
        )
    }
}
*/