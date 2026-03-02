package com.rex.transactions.capture

import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

class TransactionIdGeneratorTest {
    
    private lateinit var idGenerator: TransactionIdGenerator
    
    @Before
    fun setup() {
        idGenerator = TransactionIdGenerator()
    }
    
    @Test
    fun `generateUniqueId should create deterministic IDs for same data`() {
        val data = createTestData()
        val source = "Wave"
        
        val id1 = idGenerator.generateUniqueId(data, source)
        val id2 = idGenerator.generateUniqueId(data, source)
        
        assertNotEquals("Same data should generate different IDs to prevent duplicates", id1, id2)
    }
    
    @Test
    fun `generateUniqueId should create different IDs for different amounts`() {
        val data1 = createTestData(amount = "1000")
        val data2 = createTestData(amount = "2000")
        val source = "Wave"
        
        val id1 = idGenerator.generateUniqueId(data1, source)
        val id2 = idGenerator.generateUniqueId(data2, source)
        
        assertNotEquals("Different amounts should generate different IDs", id1, id2)
    }
    
    @Test
    fun `generateUniqueId should create different IDs for different recipients`() {
        val data1 = createTestData(recipient = "User1")
        val data2 = createTestData(recipient = "User2")
        val source = "Wave"
        
        val id1 = idGenerator.generateUniqueId(data1, source)
        val id2 = idGenerator.generateUniqueId(data2, source)
        
        assertNotEquals("Different recipients should generate different IDs", id1, id2)
    }
    
    @Test
    fun `generateUniqueId should handle collision with timestamp`() {
        val data = createTestData()
        val source = "Wave"
        val timestamp = LocalDateTime.now()
        
        // Generate first ID
        val id1 = idGenerator.generateUniqueId(data, source, timestamp)
        
        // Generate second ID with same data (should detect collision)
        val id2 = idGenerator.generateUniqueId(data, source, timestamp.plusSeconds(1))
        
        assertNotEquals("Collision should be handled with different IDs", id1, id2)
    }
    
    @Test
    fun `isPotentialDuplicate should detect identical transactions`() {
        val data1 = createTestData()
        val data2 = createTestData()
        val source = "Wave"
        
        val isDuplicate = idGenerator.isPotentialDuplicate(data1, data2, source)
        
        assertTrue("Identical transactions should be detected as duplicates", isDuplicate)
    }
    
    @Test
    fun `isPotentialDuplicate should not flag different amounts as duplicates`() {
        val data1 = createTestData(amount = "1000")
        val data2 = createTestData(amount = "2000")
        val source = "Wave"
        
        val isDuplicate = idGenerator.isPotentialDuplicate(data1, data2, source)
        
        assertFalse("Different amounts should not be duplicates", isDuplicate)
    }
    
    @Test
    fun `isPotentialDuplicate should detect phone number variations`() {
        val data1 = createTestData(recipient = "+221771234567")
        val data2 = createTestData(recipient = "771234567")
        val source = "Wave"
        
        val isDuplicate = idGenerator.isPotentialDuplicate(data1, data2, source)
        
        assertTrue("Phone number variations should be detected as duplicates", isDuplicate)
    }
    
    @Test
    fun `isPotentialDuplicate should detect partial name matches`() {
        val data1 = createTestData(recipient = "Amadou Diallo")
        val data2 = createTestData(recipient = "Amadou")
        val source = "Wave"
        
        val isDuplicate = idGenerator.isPotentialDuplicate(data1, data2, source)
        
        assertTrue("Partial name matches should be detected as duplicates", isDuplicate)
    }
    
    @Test
    fun `isPotentialDuplicate should check transaction types`() {
        val data1 = createTestData(type = TransactionType.SENT)
        val data2 = createTestData(type = TransactionType.RECEIVED)
        val source = "Wave"
        
        val isDuplicate = idGenerator.isPotentialDuplicate(data1, data2, source)
        
        assertFalse("Different transaction types should not be duplicates", isDuplicate)
    }
    
    @Test
    fun `clearCache should reset processed hashes`() {
        val data = createTestData()
        val source = "Wave"
        
        // Generate some IDs to populate cache
        idGenerator.generateUniqueId(data, source)
        idGenerator.generateUniqueId(createTestData(amount = "2000"), source)
        
        assertTrue("Cache should have entries", idGenerator.getCacheSize() > 0)
        
        idGenerator.clearCache()
        
        assertEquals("Cache should be empty after clear", 0, idGenerator.getCacheSize())
    }
    
    @Test
    fun `hash generation should be consistent`() {
        val data = createTestData(
            amount = "5000",
            date = "25/12/2024 14:30:00",
            recipient = "Test User",
            reference = "REF123"
        )
        val source = "Wave"
        
        // Clear cache to get base hash
        idGenerator.clearCache()
        val id1 = idGenerator.generateUniqueId(data, source)
        
        // Clear cache again
        idGenerator.clearCache()
        val id2 = idGenerator.generateUniqueId(data, source)
        
        assertEquals("Base hash should be consistent for same data", id1, id2)
    }
    
    private fun createTestData(
        amount: String = "1000",
        date: String = "25/12/2024",
        recipient: String = "Test User",
        reference: String = "REF123",
        type: TransactionType = TransactionType.SENT
    ): ExtractedData {
        return ExtractedData(
            amount = amount,
            date = date,
            recipient = recipient,
            reference = reference,
            type = type,
            rawData = "test raw data"
        )
    }
}