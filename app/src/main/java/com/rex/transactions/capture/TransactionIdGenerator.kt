package com.rex.transactions.capture

import com.rex.transactions.automation.models.ExtractedData
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Generates unique transaction IDs with collision prevention
 * Note: This class is provided by CaptureModule, not constructor injection
 */
class TransactionIdGenerator {
    
    private val processedHashes = mutableSetOf<String>()
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
    
    /**
     * Generate a unique transaction ID that prevents duplicates
     */
    fun generateUniqueId(
        extracted: ExtractedData,
        source: String,
        timestamp: LocalDateTime = LocalDateTime.now()
    ): String {
        // Create base hash from transaction data
        val baseHash = createBaseHash(extracted, source)
        
        // If we've seen this exact transaction before, add timestamp precision
        if (processedHashes.contains(baseHash)) {
            val timestampHash = createTimestampHash(baseHash, timestamp)
            processedHashes.add(timestampHash)
            return timestampHash
        }
        
        processedHashes.add(baseHash)
        return baseHash
    }
    
    /**
     * Create base hash from transaction data
     */
    private fun createBaseHash(extracted: ExtractedData, source: String): String {
        // Include more fields to reduce collision probability
        val dataString = buildString {
            append(source)
            append("|")
            append(extracted.amount.trim())
            append("|")
            append(normalizeDate(extracted.date))
            append("|")
            append(extracted.recipient?.trim() ?: "")
            append("|")
            append(extracted.reference?.trim() ?: "")
            append("|")
            append(extracted.type.name)
            
            // Include partial raw data hash for extra uniqueness
            if (!extracted.rawData.isNullOrEmpty()) {
                append("|")
                append(extracted.rawData.take(100).hashCode())
            }
        }
        
        return sha256(dataString)
    }
    
    /**
     * Create timestamp-based hash for collision resolution
     */
    private fun createTimestampHash(baseHash: String, timestamp: LocalDateTime): String {
        val timestampString = timestamp.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"))
        val combined = "$baseHash|$timestampString|${UUID.randomUUID()}"
        return sha256(combined)
    }
    
    /**
     * Normalize date string for consistent hashing
     */
    private fun normalizeDate(dateStr: String): String {
        // Remove time component variations that might cause false duplicates
        return dateStr
            .replace(Regex("\\d{2}:\\d{2}:\\d{2}"), "00:00:00")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
    
    /**
     * Generate SHA-256 hash
     */
    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
    
    /**
     * Check if a transaction might be a duplicate based on similarity
     */
    fun isPotentialDuplicate(
        extracted: ExtractedData,
        existing: ExtractedData,
        source: String,
        timeWindowMinutes: Int = 5
    ): Boolean {
        // Check if amounts match
        if (extracted.amount != existing.amount) {
            return false
        }
        
        // Check if recipients match (with fuzzy matching)
        if (!recipientsMatch(extracted.recipient, existing.recipient)) {
            return false
        }
        
        // Check if transaction types match
        if (extracted.type != existing.type) {
            return false
        }
        
        // Check if dates are within time window
        return datesWithinWindow(extracted.date, existing.date, timeWindowMinutes)
    }
    
    /**
     * Check if two recipients match (handles variations)
     */
    private fun recipientsMatch(recipient1: String?, recipient2: String?): Boolean {
        if (recipient1 == null || recipient2 == null) {
            return recipient1 == recipient2
        }
        
        val normalized1 = recipient1.trim().lowercase()
        val normalized2 = recipient2.trim().lowercase()
        
        // Exact match
        if (normalized1 == normalized2) {
            return true
        }
        
        // Phone number normalization (remove country codes, spaces, etc.)
        val phone1 = normalized1.replace(Regex("[^0-9]"), "").takeLast(9)
        val phone2 = normalized2.replace(Regex("[^0-9]"), "").takeLast(9)
        
        if (phone1.length >= 8 && phone1 == phone2) {
            return true
        }
        
        // Partial name match (for cases like "John Doe" vs "John")
        if (normalized1.contains(normalized2) || normalized2.contains(normalized1)) {
            return true
        }
        
        return false
    }
    
    /**
     * Check if two date strings are within a time window
     */
    private fun datesWithinWindow(date1: String, date2: String, windowMinutes: Int): Boolean {
        // This is a simplified check - in production, parse dates properly
        return try {
            // Extract just the date part for comparison
            val dateOnly1 = date1.substringBefore(" ").trim()
            val dateOnly2 = date2.substringBefore(" ").trim()
            
            dateOnly1 == dateOnly2
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Clear processed hashes (call periodically to prevent memory growth)
     */
    fun clearCache() {
        processedHashes.clear()
    }
    
    /**
     * Get cache size
     */
    fun getCacheSize(): Int = processedHashes.size
}