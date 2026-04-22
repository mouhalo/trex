package com.rex.transactions.capture

import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType as AutomationTransactionType
import com.rex.transactions.data.local.database.entities.TransactionEntity
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionSource
import timber.log.Timber
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import java.util.UUID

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
     * Wave modal date format, e.g. "6 mars 2026 8:00 PM", "25 févr. 2026 4:24 PM".
     * parseCaseInsensitive covers "AM"/"am" differences between CLDR versions.
     */
    private val WAVE_FR_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("d MMM yyyy h:mm a")
        .toFormatter(Locale.FRENCH)

    /**
     * Sentinel used when the date cannot be parsed. Chosen to be clearly
     * distinguishable from any real transaction date so anomalies are visible.
     */
    private val EPOCH_SENTINEL: String =
        LocalDateTime.of(1970, 1, 1, 0, 0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    /**
     * Parse date string to ISO format. Returns EPOCH_SENTINEL (1970-01-01T00:00:00)
     * when parsing fails, so callers/UI can detect the anomaly instead of silently
     * storing "now" and corrupting history.
     */
    private fun parseDate(dateStr: String): String {
        val trimmed = dateStr.trim()
        if (trimmed.isEmpty()) {
            Timber.w("TransactionMapper: empty date string, using epoch sentinel")
            return EPOCH_SENTINEL
        }

        // Primary: Wave French modal format
        try {
            return LocalDateTime.parse(trimmed, WAVE_FR_FORMATTER)
                .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        } catch (_: Exception) {
            // fall through to legacy fallbacks (used by Vision/GPT-4o path)
        }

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
                    LocalDateTime.parse(trimmed, formatter)
                } else {
                    LocalDateTime.parse("$trimmed 00:00", DateTimeFormatter.ofPattern("$format HH:mm"))
                }
                return dateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            } catch (_: Exception) {
                // try next
            }
        }

        Timber.e("TransactionMapper: failed to parse date '$trimmed', using epoch sentinel")
        return EPOCH_SENTINEL
    }
    
    /**
     * Generate unique transaction ID
     */
    private fun generateTransactionId(extracted: ExtractedData): String {
        val data = "${extracted.amount}_${extracted.date}_${extracted.recipient}_${extracted.reference}"
        return UUID.nameUUIDFromBytes(data.toByteArray()).toString()
    }
}
