package com.rex.transactions.data.remote.model

/**
 * Data class representing an SMS message
 */
data class SMSMessage(
    val id: Long,
    val sender: String,
    val body: String,
    val timestamp: Long
)