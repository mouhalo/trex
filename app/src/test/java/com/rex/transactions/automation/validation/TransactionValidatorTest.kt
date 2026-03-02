package com.rex.transactions.automation.validation

import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TransactionValidatorTest {
    
    private lateinit var validator: TransactionValidator
    
    @Before
    fun setup() {
        validator = TransactionValidator()
    }
    
    @Test
    fun `validate should accept valid CFA amount formats`() {
        val testCases = listOf(
            "1 000 CFA" to "1000",
            "25 000 FCFA" to "25000",
            "100,50 F" to "100.50",
            "+5000" to "5000",
            "-3 500 CFA" to "3500",
            "12345" to "12345"
        )
        
        testCases.forEach { (input, expected) ->
            val data = createTestData(amount = input)
            val result = validator.validate(data)
            
            assertTrue("Amount '$input' should be valid", result.isValid)
            assertEquals("Cleaned amount should be '$expected'", expected, result.cleanedData?.amount)
        }
    }
    
    @Test
    fun `validate should reject invalid amount formats`() {
        val invalidAmounts = listOf("", "abc", "CFA", "---", "12.34.56")
        
        invalidAmounts.forEach { amount ->
            val data = createTestData(amount = amount)
            val result = validator.validate(data)
            
            assertFalse("Amount '$amount' should be invalid", result.isValid)
            assertTrue("Should have error for invalid amount", result.errors.any { it.contains("amount") })
        }
    }
    
    @Test
    fun `validate should accept various date formats`() {
        val validDates = listOf(
            "25/12/2024",
            "25-12-2024",
            "25/12/2024 14:30",
            "25-12-2024 14:30",
            "25 Dec 2024",
            "2024-12-25",
            "2024/12/25"
        )
        
        validDates.forEach { date ->
            val data = createTestData(date = date)
            val result = validator.validate(data)
            
            assertTrue("Date '$date' should be valid", result.isValid)
            assertNotNull("Should have cleaned date", result.cleanedData?.date)
        }
    }
    
    @Test
    fun `validate should reject future dates`() {
        val futureDate = "01/01/2030"
        val data = createTestData(date = futureDate)
        val result = validator.validate(data)
        
        assertFalse("Future date should be invalid", result.isValid)
    }
    
    @Test
    fun `validate should accept West African phone numbers`() {
        val validPhones = listOf(
            "+221771234567",
            "221771234567",
            "0771234567",
            "771234567"
        )
        
        validPhones.forEach { phone ->
            val data = createTestData(recipient = phone)
            val result = validator.validate(data)
            
            assertTrue("Phone '$phone' should be valid", result.isValid)
            assertEquals("Should have perfect confidence for phone", 1.0f, result.confidence)
        }
    }
    
    @Test
    fun `validate should accept valid names`() {
        val validNames = listOf(
            "Amadou Diallo",
            "Fatou N'Diaye",
            "Jean-Pierre Sarr",
            "Aïssatou Fall"
        )
        
        validNames.forEach { name ->
            val data = createTestData(recipient = name)
            val result = validator.validate(data)
            
            assertTrue("Name '$name' should be valid", result.isValid)
            assertTrue("Should have high confidence for name", result.confidence >= 0.9f)
        }
    }
    
    @Test
    fun `validate should calculate overall confidence correctly`() {
        val data = ExtractedData(
            amount = "5000 CFA",
            date = "25/12/2024",
            recipient = "771234567",
            reference = "ABC123",
            type = TransactionType.SENT,
            rawData = "test"
        )
        
        val result = validator.validate(data)
        
        assertTrue("Should be valid", result.isValid)
        assertTrue("Confidence should be high", result.confidence >= 0.8f)
    }
    
    @Test
    fun `extractAmount should extract amounts from text`() {
        val testCases = mapOf(
            "Montant: 5 000 CFA" to "5000",
            "Vous avez reçu 12500 FCFA" to "12500",
            "Transfert de 1000F effectué" to "1000",
            "Total: 25,50 CFA" to "25.50"
        )
        
        testCases.forEach { (text, expected) ->
            val extracted = validator.extractAmount(text)
            assertEquals("Should extract $expected from '$text'", expected, extracted)
        }
    }
    
    @Test
    fun `extractDate should extract dates from text`() {
        val testCases = listOf(
            "Transaction du 25/12/2024" to "25/12/2024",
            "Effectué le 25-12-2024" to "25-12-2024",
            "Date: 2024-12-25" to "2024-12-25"
        )
        
        testCases.forEach { (text, expected) ->
            val extracted = validator.extractDate(text)
            assertEquals("Should extract $expected from '$text'", expected, extracted)
        }
    }
    
    private fun createTestData(
        amount: String = "1000",
        date: String = "25/12/2024",
        recipient: String = "Test User",
        reference: String = "",
        type: TransactionType = TransactionType.SENT
    ): ExtractedData {
        return ExtractedData(
            amount = amount,
            date = date,
            recipient = recipient,
            reference = reference,
            type = type,
            rawData = "test data"
        )
    }
}