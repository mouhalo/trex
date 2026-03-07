package com.rex.transactions.domain.entities

import java.io.Serializable
import java.time.LocalDate

/**
 * Conditions optionnelles pour restreindre la capture intelligente.
 *
 * @param startDate Date de début (inclusive). Si null, pas de limite inférieure.
 * @param endDate Date de fin (inclusive). Si null, pas de limite supérieure.
 */
data class CaptureConditions(
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val searchPhoneNumber: String? = null,
    val searchRecipientName: String? = null
) : Serializable {

    val hasConditions: Boolean
        get() = startDate != null || endDate != null || hasSearchFilter

    val hasSearchFilter: Boolean
        get() = !searchPhoneNumber.isNullOrBlank() || !searchRecipientName.isNullOrBlank()

    val searchQuery: String?
        get() = searchPhoneNumber?.takeIf { it.isNotBlank() }
            ?: searchRecipientName?.takeIf { it.isNotBlank() }

    /**
     * Vérifie si une date donnée est dans la période définie par les conditions.
     */
    fun isDateInRange(date: LocalDate): Boolean {
        if (startDate == null && endDate == null) return true

        val afterStart = startDate?.let { !date.isBefore(it) } ?: true
        val beforeEnd = endDate?.let { !date.isAfter(it) } ?: true

        return afterStart && beforeEnd
    }
}
