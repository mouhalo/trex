package com.rex.transactions.automation.validation

import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import com.rex.transactions.data.remote.dto.VisionTransaction
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class RejectedTransaction(
    val visionTransaction: VisionTransaction,
    val reason: String
)

data class ConformityResult(
    val conforme: List<VisionTransaction>,
    val rejected: List<RejectedTransaction>
)

@Singleton
class TransactionConformityChecker @Inject constructor() {

    private val validTypes = setOf(
        "ENVOI_P2P", "RECEPTION_P2P", "PAIEMENT_MARCHAND", "PAIEMENT_FACTURE",
        "ACHAT_CREDIT", "ACHAT_CARTE", "VIREMENT_BANCAIRE", "CODE_WOYOFAL",
        "COFFRE_DEPOT", "COFFRE_RETRAIT"
    )

    fun check(
        transactions: List<VisionTransaction>,
        alreadyCapturedIds: Set<String>
    ): ConformityResult {
        val conforme = mutableListOf<VisionTransaction>()
        val rejected = mutableListOf<RejectedTransaction>()

        transactions.forEach { tx ->
            val rejection = validate(tx, alreadyCapturedIds)
            if (rejection != null) {
                rejected.add(RejectedTransaction(tx, rejection))
                Timber.d("Rejected tx #${tx.imageIndex}: $rejection")
            } else {
                conforme.add(tx)
            }
        }

        return ConformityResult(conforme, rejected)
    }

    private fun validate(tx: VisionTransaction, alreadyCapturedIds: Set<String>): String? {
        if (tx.isInternal || tx.type.startsWith("COFFRE")) {
            return "Transaction interne (coffre) - ignoree"
        }
        if (tx.status.equals("ANNULE", ignoreCase = true)) {
            return "Transaction annulee - ignoree"
        }
        if (tx.transactionId.isNullOrBlank()) {
            return "ID de transaction manquant"
        }
        if (alreadyCapturedIds.contains(tx.transactionId)) {
            return "Transaction deja capturee (${tx.transactionId})"
        }
        if (tx.amount <= 0) {
            return "Montant invalide: ${tx.amount}"
        }
        if (tx.date.isNullOrBlank()) {
            return "Date manquante"
        }
        if (tx.type !in validTypes) {
            return "Type inconnu: ${tx.type}"
        }
        return null
    }

    fun toExtractedData(tx: VisionTransaction): ExtractedData {
        val direction = when (tx.type) {
            "RECEPTION_P2P" -> TransactionType.RECEIVED
            "ENVOI_P2P", "PAIEMENT_MARCHAND", "PAIEMENT_FACTURE",
            "ACHAT_CREDIT", "ACHAT_CARTE", "VIREMENT_BANCAIRE",
            "CODE_WOYOFAL" -> TransactionType.SENT
            else -> TransactionType.UNKNOWN
        }
        return ExtractedData(
            amount = tx.amount.toLong().toString(),
            recipient = tx.counterpart ?: tx.phone,
            date = tx.date ?: "",
            reference = tx.transactionId,
            type = direction,
            rawData = tx.description ?: "",
            confidence = 0.97
        )
    }
}
