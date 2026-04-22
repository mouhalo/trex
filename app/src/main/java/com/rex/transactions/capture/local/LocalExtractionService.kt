package com.rex.transactions.capture.local

import android.view.accessibility.AccessibilityNodeInfo
import com.rex.transactions.automation.engine.AutomationEngine
import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Service that extracts transaction data from the current Wave modal
 * using AccessibilityService text nodes instead of Vision API (GPT-4o).
 *
 * This is the zero-cost alternative: no screenshots, no API calls.
 */
@Singleton
class LocalExtractionService @Inject constructor(
    private val automationEngine: AutomationEngine
) {
    private val parser = ModalTextParser()

    /**
     * Extract transaction data from the currently displayed Wave modal.
     * Returns null if no modal is visible or parsing fails.
     */
    fun extractFromCurrentModal(): ModalTextParser.ParsedTransaction? {
        val rootNode = automationEngine.getRootNode() ?: run {
            Timber.w("LocalExtraction: no root node available")
            return null
        }

        return try {
            val texts = extractAllTexts(rootNode)
            Timber.d("Modal texts (${texts.size}): ${texts.take(10)}")

            if (texts.size < 3) {
                Timber.w("LocalExtraction: too few text nodes (${texts.size})")
                return null
            }

            val parsed = parser.parse(texts)
            if (parsed != null) {
                Timber.d("LocalExtraction: parsed ${parsed.type} amount=${parsed.amount} id=${parsed.transactionId} date='${parsed.date}'")
                if (parsed.date.isNullOrBlank()) {
                    // Dump ALL texts so we can see where the date sits in real Wave UI
                    Timber.w("LocalExtraction: date MISSING from modal. Full texts (${texts.size}): $texts")
                }
            } else {
                Timber.w("LocalExtraction: parsing failed. Full texts (${texts.size}): $texts")
            }
            parsed
        } catch (e: Exception) {
            Timber.e(e, "LocalExtraction: error extracting from modal")
            null
        }
    }

    /**
     * Convert a ParsedTransaction to ExtractedData for compatibility
     * with the existing capture pipeline.
     */
    fun toExtractedData(parsed: ModalTextParser.ParsedTransaction): ExtractedData {
        val txType = when (parsed.type) {
            ModalTextParser.WaveTransactionType.ENVOI_P2P,
            ModalTextParser.WaveTransactionType.PAIEMENT_MARCHAND,
            ModalTextParser.WaveTransactionType.PAIEMENT_FACTURE,
            ModalTextParser.WaveTransactionType.ACHAT_CREDIT,
            ModalTextParser.WaveTransactionType.ACHAT_CARTE,
            ModalTextParser.WaveTransactionType.VIREMENT_BANCAIRE_OUT,
            ModalTextParser.WaveTransactionType.TRANSFERT_CARTE,
            ModalTextParser.WaveTransactionType.COFFRE -> TransactionType.SENT

            ModalTextParser.WaveTransactionType.RECEPTION_P2P,
            ModalTextParser.WaveTransactionType.RECEPTION_MARCHAND,
            ModalTextParser.WaveTransactionType.VIREMENT_BANCAIRE_IN,
            ModalTextParser.WaveTransactionType.CADEAU_WAVE -> TransactionType.RECEIVED

            ModalTextParser.WaveTransactionType.RETRAIT,
            ModalTextParser.WaveTransactionType.CODE_WOYOFAL -> TransactionType.SENT

            ModalTextParser.WaveTransactionType.UNKNOWN -> TransactionType.UNKNOWN
        }

        return ExtractedData(
            amount = parsed.amount.toString(),
            recipient = parsed.counterpart ?: parsed.phone,
            date = parsed.date ?: "",
            reference = parsed.transactionId,
            type = txType,
            rawData = parsed.description,
            confidence = 1.0 // Local extraction is deterministic
        )
    }

    /**
     * Recursively extract all text content from an accessibility node tree.
     * Traverses depth-first to maintain the visual order of text nodes.
     */
    private fun extractAllTexts(node: AccessibilityNodeInfo): List<String> {
        val texts = mutableListOf<String>()
        node.text?.toString()?.let { if (it.isNotBlank()) texts.add(it) }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { child ->
                texts.addAll(extractAllTexts(child))
                child.recycle()
            }
        }
        return texts
    }
}
