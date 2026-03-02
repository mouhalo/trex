package com.rex.transactions.automation.validation

import com.rex.transactions.automation.models.ExtractedData
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Validates extracted transaction data with confidence scoring
 */
@Singleton
class TransactionValidator @Inject constructor() {
    
    companion object {
        // Amount patterns for CFA Franc
        private val AMOUNT_REGEX = Regex("""[\+\-]?\s*(\d[\d\s.,]*)\s*(?:CFA|FCFA|F)?""")
        
        // Date patterns
        private val DATE_PATTERNS = listOf(
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "dd/MM/yyyy HH:mm",
            "dd-MM-yyyy HH:mm",
            "dd MMM yyyy",
            "dd MMMM yyyy",
            "yyyy-MM-dd",
            "yyyy/MM/dd"
        )
        
        // Phone number pattern for West Africa
        private val PHONE_REGEX = Regex("""(?:\+221|221|0)?[7][0-9]{8}""")
        
        // Reference patterns
        private val REFERENCE_REGEX = Regex("""[A-Z0-9]{6,20}""")
        
        // Name validation
        private val NAME_REGEX = Regex("""[A-Za-zÀ-ÿ\s\-']{3,50}""")
    }
    
    data class ValidationResult(
        val isValid: Boolean,
        val confidence: Float,
        val errors: List<String> = emptyList(),
        val cleanedData: ExtractedData? = null
    )
    
    data class FieldScore(
        val field: String,
        val value: String,
        val confidence: Float,
        val cleanedValue: String? = null
    )
    
    /**
     * Validate extracted transaction data
     */
    fun validate(data: ExtractedData): ValidationResult {
        val errors = mutableListOf<String>()
        val scores = mutableListOf<FieldScore>()
        
        // Validate amount
        val amountScore = validateAmount(data.amount)
        scores.add(amountScore)
        if (amountScore.confidence < 0.5f) {
            errors.add("Invalid amount format: ${data.amount}")
        }
        
        // Validate date
        val dateScore = validateDate(data.date)
        scores.add(dateScore)
        if (dateScore.confidence < 0.5f) {
            errors.add("Invalid date format: ${data.date}")
        }
        
        // Validate recipient
        val recipientScore = validateRecipient(data.recipient ?: "")
        scores.add(recipientScore)
        if (recipientScore.confidence < 0.3f) {
            errors.add("Invalid recipient: ${data.recipient ?: "Unknown"}")
        }
        
        // Validate reference if present
        if (!data.reference.isNullOrEmpty()) {
            val referenceScore = validateReference(data.reference)
            scores.add(referenceScore)
            if (referenceScore.confidence < 0.5f) {
                errors.add("Invalid reference format: ${data.reference}")
            }
        }
        
        // Calculate overall confidence
        val overallConfidence = scores.map { it.confidence }.average().toFloat()
        
        // Create cleaned data if validation passes
        val cleanedData = if (errors.isEmpty()) {
            ExtractedData(
                amount = amountScore.cleanedValue ?: data.amount,
                date = dateScore.cleanedValue ?: data.date,
                recipient = recipientScore.cleanedValue ?: data.recipient,
                reference = data.reference,
                type = data.type,
                rawData = data.rawData
            )
        } else null
        
        return ValidationResult(
            isValid = errors.isEmpty() && overallConfidence >= 0.4f, // Relaxed confidence requirement
            confidence = overallConfidence,
            errors = errors,
            cleanedData = cleanedData
        )
    }
    
    /**
     * Validate and clean amount
     */
    private fun validateAmount(amount: String): FieldScore {
        if (amount.isEmpty()) {
            return FieldScore("amount", amount, 0f)
        }
        
        val match = AMOUNT_REGEX.find(amount.trim())
        if (match != null) {
            val cleanAmount = match.groupValues[1]
                .replace(Regex("[^\\d]"), "")
            
            return try {
                val value = BigDecimal(cleanAmount)
                if (value > BigDecimal.ZERO) {
                    FieldScore("amount", amount, 1.0f, cleanAmount)
                } else {
                    FieldScore("amount", amount, 0.7f, cleanAmount)
                }
            } catch (e: NumberFormatException) {
                FieldScore("amount", amount, 0.3f)
            }
        }
        
        // Try basic number extraction
        val numbers = amount.filter { it.isDigit() || it == '.' || it == ',' }
        return if (numbers.isNotEmpty()) {
            FieldScore("amount", amount, 0.5f, numbers)
        } else {
            FieldScore("amount", amount, 0f)
        }
    }
    
    /**
     * Validate and parse date
     */
    private fun validateDate(date: String): FieldScore {
        if (date.isEmpty()) {
            return FieldScore("date", date, 0f)
        }
        
        // Mobile money apps often use relative or short dates: "28 févr.", "Hier", "10:30", etc.
        val lowerDate = date.lowercase(Locale.ROOT)
        val hasMonth = lowerDate.contains(Regex("janv|févr|mars|avr|mai|juin|juil|août|sept|oct|nov|déc"))
        val hasTime = lowerDate.contains(":")
        val hasRelative = lowerDate.contains(Regex("hier|aujourd'hui|demain|lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|dim\\.|lun\\."))
        
        if (hasMonth || hasTime || hasRelative || date.contains("/") || date.contains("-") || date.matches(Regex(".*\\d{1,4}.*"))) {
            return FieldScore("date", date, 1.0f, date) // Valid UI date
        }
        
        return FieldScore("date", date, 0.3f)
    }
    
    /**
     * Check if date is reasonable
     */
    private fun isReasonableDate(date: Date): Boolean {
        val now = Date()
        val oneYearAgo = Date(now.time - 365L * 24 * 60 * 60 * 1000)
        return date.before(now) && date.after(oneYearAgo)
    }
    
    /**
     * Validate recipient (name or phone number)
     */
    private fun validateRecipient(recipient: String): FieldScore {
        if (recipient.isEmpty() || recipient == "Unknown") {
            return FieldScore("recipient", recipient, 0f)
        }
        
        val cleaned = recipient.trim()
        
        // Check if it's a phone number
        if (PHONE_REGEX.matches(cleaned)) {
            return FieldScore("recipient", recipient, 1.0f, cleaned)
        }
        
        // Check if it's a valid name
        if (NAME_REGEX.matches(cleaned)) {
            return FieldScore("recipient", recipient, 0.9f, cleaned)
        }
        
        // Check if it contains some valid characters
        val validChars = cleaned.count { it.isLetter() || it.isWhitespace() }
        val confidence = validChars.toFloat() / cleaned.length
        
        return FieldScore("recipient", recipient, confidence, cleaned)
    }
    
    /**
     * Validate transaction reference
     */
    private fun validateReference(reference: String): FieldScore {
        if (reference.isEmpty()) {
            return FieldScore("reference", reference, 1.0f) // Empty is valid
        }
        
        val cleaned = reference.trim().uppercase()
        
        return if (REFERENCE_REGEX.matches(cleaned)) {
            FieldScore("reference", reference, 1.0f, cleaned)
        } else if (cleaned.length >= 4 && cleaned.any { it.isLetterOrDigit() }) {
            FieldScore("reference", reference, 0.7f, cleaned)
        } else {
            FieldScore("reference", reference, 0.3f)
        }
    }
    
    fun extractAmount(text: String): String? {
        val match = Regex("""[\+\-]?\s*([\d\s.,]+)\s*(?:CFA|FCFA|F)""").find(text)
        return match?.groupValues?.get(1)?.replace(Regex("[^\\d]"), "")
    }
    
    /**
     * Extract date from text
     */
    fun extractDate(text: String): String? {
        val lowerText = text.lowercase(Locale.ROOT)
        val hasUIFormat = lowerText.contains(Regex("janv|févr|mars|avr|mai|juin|juil|août|sept|oct|nov|déc|hier|aujourd'hui|dim\\.|lun\\."))
        if (hasUIFormat || text.contains(":")) {
            return text.trim()
        }
        // Try to find standard date patterns
        val standardRegex = Regex("""(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})""")
        val match = standardRegex.find(text)
        return match?.value
    }
}