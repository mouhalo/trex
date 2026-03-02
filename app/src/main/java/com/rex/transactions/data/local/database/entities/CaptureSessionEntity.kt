package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "capture_sessions")
data class CaptureSessionEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "started_at")
    val startedAt: String,
    @ColumnInfo(name = "ended_at")
    val endedAt: String? = null,
    @ColumnInfo(name = "first_transaction_date")
    val firstTransactionDate: String? = null,
    @ColumnInfo(name = "last_transaction_date")
    val lastTransactionDate: String? = null,
    @ColumnInfo(name = "transactions_found")
    val transactionsFound: Int = 0,
    @ColumnInfo(name = "transactions_new")
    val transactionsNew: Int = 0,
    @ColumnInfo(name = "transactions_skipped")
    val transactionsSkipped: Int = 0,
    @ColumnInfo(name = "pages_scrolled")
    val pagesScrolled: Int = 0,
    @ColumnInfo(name = "status")
    val status: String = "IN_PROGRESS"
)
