package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionSource
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Room entity for Transaction table
 */
@Entity(tableName = "transactions")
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
    val updatedAt: String = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
)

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
        updatedAt = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    )
}
