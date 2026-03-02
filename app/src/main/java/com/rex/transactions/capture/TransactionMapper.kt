package com.rex.transactions.capture

import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType as AutomationTransactionType
import com.rex.transactions.data.local.database.entities.TransactionEntity
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionSource
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.*

/**
 * Mapper for converting extracted data to transaction entities
 */
object TransactionMapper {
    
    /**
     * Map extracted data to transaction entity
     */
    fun mapToEntity(
        extracted: ExtractedData,
        source: String
    ): TransactionEntity {
        val amount = parseAmount(extracted.amount)
        val direction = mapDirection(extracted.type)
        val date = parseDate(extracted.date)
        
        return TransactionEntity(
            id = generateTransactionId(extracted),
            serviceOrApp = source,
            amount = amount,
            date = date,
            recipient = extracted.recipient ?: "Unknown",
            reference = extracted.reference ?: "",
            direction = direction.name,
            rawText = extracted.rawData,
            confidence = extracted.confidence,
            source = TransactionSource.SCREEN_CAPTURE.name,
            category = null,
            description = null,
            createdAt = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            updatedAt = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        )
    }
    
    /**
     * Parse amount string to double
     */
    private fun parseAmount(amountStr: String): Double {
        return try {
            // Remove all non-numeric characters except dots and commas
            val cleanAmount = amountStr
                .replace(Regex("[^0-9.,]"), "")
                .replace(",", ".")
            
            cleanAmount.toDoubleOrNull() ?: 0.0
        } catch (e: Exception) {
            0.0
        }
    }
    
    /**
     * Map automation transaction type to domain direction
     */
    private fun mapDirection(type: AutomationTransactionType): TransactionDirection {
        return when (type) {
            AutomationTransactionType.SENT -> TransactionDirection.OUTGOING
            AutomationTransactionType.RECEIVED -> TransactionDirection.INCOMING
            AutomationTransactionType.UNKNOWN -> TransactionDirection.OUTGOING
        }
    }
    
    /**
     * Parse date string to ISO format
     */
    private fun parseDate(dateStr: String): String {
        val formats = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "dd/MM/yyyy HH:mm",
            "dd-MM-yyyy HH:mm",
            "yyyy-MM-dd HH:mm",
            "dd MMM yyyy HH:mm",
            "dd/MM/yyyy",
            "dd-MM-yyyy"
        )
        
        for (format in formats) {
            try {
                val formatter = DateTimeFormatter.ofPattern(format)
                val dateTime = if (format.contains("HH:mm")) {
                    LocalDateTime.parse(dateStr, formatter)
                } else {
                    LocalDateTime.parse("$dateStr 00:00", DateTimeFormatter.ofPattern("$format HH:mm"))
                }
                return dateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            } catch (e: Exception) {
                // Try next format
            }
        }
        
        // If no format matches, return current time
        return LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    }
    
    /**
     * Generate unique transaction ID
     */
    private fun generateTransactionId(extracted: ExtractedData): String {
        val data = "${extracted.amount}_${extracted.date}_${extracted.recipient}_${extracted.reference}"
        return UUID.nameUUIDFromBytes(data.toByteArray()).toString()
    }
}
