package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionSource
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Room entity for Transaction table
 */
@Entity(
    tableName = "transactions",
    indices = [Index(value = ["dedup_key"], unique = true)]
)
data class TransactionEntity(
    @PrimaryKey
    val id: String,
    
    @ColumnInfo(name = "service_or_app")
    val serviceOrApp: String,
    
    @ColumnInfo(name = "amount")
    val amount: Double,
    
    @ColumnInfo(name = "date")
    val date: String, // Stored as ISO string
    
    @ColumnInfo(name = "recipient")
    val recipient: String,
    
    @ColumnInfo(name = "reference")
    val reference: String,
    
    @ColumnInfo(name = "direction")
    val direction: String, // INCOMING or OUTGOING
    
    @ColumnInfo(name = "raw_text")
    val rawText: String,
    
    @ColumnInfo(name = "confidence")
    val confidence: Double,
    
    @ColumnInfo(name = "source")
    val source: String, // SMS, SCREEN_CAPTURE, or MANUAL
    
    @ColumnInfo(name = "category")
    val category: String? = null,
    
    @ColumnInfo(name = "description")
    val description: String? = null,
    
    @ColumnInfo(name = "created_at")
    val createdAt: String = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
    
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),

    /**
     * Clé de déduplication : SHA-256(service + recipient_normalized + date_heure + montant_arrondi).
     * Permet d'éviter les doublons entre capture SMS et capture écran pour la même transaction.
     */
    @ColumnInfo(name = "dedup_key")
    val dedupKey: String = ""
) {
    companion object {
        /**
         * Génère la clé de déduplication à partir des champs stables d'une transaction.
         * - service  : normalisé en minuscules ("wave", "orange money")
         * - recipient: normalisé (on garde seulement les chiffres si numéro de tél)
         * - date     : tronquée à la minute près (format "yyyy-MM-dd HH:mm")
         * - amount   : arrondi à l'entier le plus proche (pour ignorer les différences de centimes)
         */
        fun buildDedupKey(service: String, recipient: String, date: LocalDateTime, amount: Double): String {
            val normalizedService = service.trim().lowercase()
            // Garder uniquement les chiffres si le recipient ressemble à un numéro de tél
            val normalizedRecipient = if (recipient.replace(Regex("[^\\d]"), "").length >= 8) {
                recipient.replace(Regex("[^\\d]"), "")
            } else {
                recipient.trim().lowercase()
            }
            val normalizedDate = date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            val normalizedAmount = amount.toLong().toString()
            val raw = "$normalizedService|$normalizedRecipient|$normalizedDate|$normalizedAmount"
            return sha256(raw).take(32) // 32 hex chars suffisent pour l'unicité
        }

        private fun sha256(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}

/**
 * Extension function to convert TransactionEntity to Domain Transaction
 */
fun TransactionEntity.toDomain(): Transaction {
    return Transaction(
        id = id,
        serviceOrApp = serviceOrApp,
        amount = amount,
        date = LocalDateTime.parse(date, DateTimeFormatter.ISO_LOCAL_DATE_TIME),
        recipient = recipient,
        reference = reference,
        direction = TransactionDirection.valueOf(direction),
        rawText = rawText,
        confidence = confidence,
        source = TransactionSource.valueOf(source),
        category = category,
        description = description
    )
}

/**
 * Extension function to convert Domain Transaction to TransactionEntity
 */
fun Transaction.toEntity(): TransactionEntity {
    return TransactionEntity(
        id = id,
        serviceOrApp = serviceOrApp,
        amount = amount,
        date = date.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
        recipient = recipient,
        reference = reference,
        direction = direction.name,
        rawText = rawText,
        confidence = confidence,
        source = source.name,
        category = category,
        description = description,
        updatedAt = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
        dedupKey = TransactionEntity.buildDedupKey(serviceOrApp, recipient, date, amount)
    )
}
