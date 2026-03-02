package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "capture_history",
    indices = [
        Index(value = ["amount", "transaction_date"], name = "idx_capture_quick_match"),
        Index(value = ["capture_session_id"], name = "idx_capture_session"),
        Index(value = ["transaction_date"], name = "idx_capture_date_range"),
        Index(value = ["transaction_reference"], unique = true)
    ]
)
data class CaptureHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "transaction_reference")
    val transactionReference: String,
    @ColumnInfo(name = "amount")
    val amount: Double,
    @ColumnInfo(name = "transaction_date")
    val transactionDate: String,
    @ColumnInfo(name = "direction")
    val direction: String,
    @ColumnInfo(name = "recipient")
    val recipient: String? = null,
    @ColumnInfo(name = "capture_session_id")
    val captureSessionId: String,
    @ColumnInfo(name = "captured_at")
    val capturedAt: String,
    @ColumnInfo(name = "page_index")
    val pageIndex: Int
)
