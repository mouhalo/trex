package com.rex.transactions.capture.local

/**
 * Pure Kotlin parser for Wave modal text nodes extracted via AccessibilityService.
 * No Android dependencies - fully testable with JUnit.
 *
 * Expected text node order in a Wave transaction modal:
 * 1. Amount header: "-15.150F", "100.000F", "50F"
 * 2. Description: "A CHEIKH A K D A 77 447 57 78", "Transfert depuis coffre", etc.
 * 3. Buttons: "Annuler", "Partager" (ignored)
 * 4. Label-value pairs: "Statut" -> "Effectue", "Frais" -> "150F", etc.
 * 5. Footer: "En partenariat avec Wave Digital Finance." (ignored)
 */
class ModalTextParser {

    data class ParsedTransaction(
        val amount: Long,
        val fee: Long?,
        val date: String?,
        val transactionId: String?,
        val type: WaveTransactionType,
        val status: String,
        val counterpart: String?,
        val phone: String?,
        val description: String,
        val balanceAfter: Long?,
        val isInternal: Boolean,
        val bankName: String? = null,
        val merchantName: String? = null,
        val cardNumber: String? = null,
        val meterNumber: String? = null,
        val woyofalCode: String? = null,
        val energyQuantity: String? = null,
        val invoiceNumber: String? = null,
        val clientReference: String? = null,
        val contractNumber: String? = null,
        val agentName: String? = null,
        val cofferBalance: Long? = null,
        val transactionReference: String? = null,
        val prepaidCardBalance: Long? = null,
        val amountReceived: Long? = null
    )

    enum class WaveTransactionType {
        ENVOI_P2P,
        RECEPTION_P2P,
        RECEPTION_MARCHAND,
        PAIEMENT_MARCHAND,
        PAIEMENT_FACTURE,
        CODE_WOYOFAL,
        ACHAT_CREDIT,
        ACHAT_CARTE,
        VIREMENT_BANCAIRE_OUT,
        VIREMENT_BANCAIRE_IN,
        RETRAIT,
        TRANSFERT_CARTE,
        COFFRE,
        CADEAU_WAVE,
        UNKNOWN
    }

    companion object {
        private val AMOUNT_REGEX = Regex("""[+-]?([\d.]+)F""")
        private val PHONE_REGEX = Regex("""(\d[\d\s]{7,})""")
        /**
         * Fallback detector for Wave modal dates. Used when the "Date et heure"
         * label lookup fails (renamed label, split nodes, NBSP whitespace, etc.).
         * Covers all 12 french month abbreviations (with/without trailing dot)
         * and AM/PM markers in either case.
         */
        private val DATE_FALLBACK_REGEX = Regex(
            """\d{1,2}\s+(?:janv\.?|févr\.?|fevr\.?|mars|avr\.?|mai|juin|juil\.?|août|aout|sept\.?|oct\.?|nov\.?|déc\.?|dec\.?)\s+\d{4}\s+\d{1,2}:\d{2}\s*(?:AM|PM|am|pm)""",
            RegexOption.IGNORE_CASE
        )
        private val IGNORED_TEXTS = setOf(
            "Annuler", "Partager", "Appeler le marchand",
            "En partenariat avec Wave Digital Finance."
        )
        private val KNOWN_LABELS = setOf(
            "Statut", "Frais", "Date et heure",
            "Nouveau solde", "Nouveau solde compte principal",
            "ID de transaction", "ID de la Transaction Wave",
            "Montant recu", "Montant retire",
            "Nom de banque", "Nom de l'agent", "Marchand",
            "Numero de carte", "Solde de carte prepayee",
            "Numero de compteur", "Quantite d'energie",
            "Code Woyofal", "Reference client",
            "Numero de facture", "Reference de transaction",
            "Numero de contrat", "Nouveau solde coffre",
            // Accented variants
            "Montant retiré", "Montant reçu",
            "Numéro de carte", "Solde de carte prépayée",
            "Numéro de compteur", "Quantité d'énergie",
            "Référence client", "Numéro de facture",
            "Référence de transaction", "Numéro de contrat"
        )
    }

    fun parse(texts: List<String>): ParsedTransaction? {
        if (texts.isEmpty()) return null

        val filtered = texts.filter { it.isNotBlank() && it !in IGNORED_TEXTS }
        if (filtered.isEmpty()) return null

        // Step 1: Find amount header (first text matching amount pattern)
        val amountIndex = filtered.indexOfFirst { AMOUNT_REGEX.containsMatchIn(it) }
        if (amountIndex < 0) return null

        val amountText = filtered[amountIndex]
        val amount = parseAmount(amountText) ?: return null

        // Step 2: Description is the text right after the amount
        val descriptionIndex = amountIndex + 1
        if (descriptionIndex >= filtered.size) return null
        val description = filtered[descriptionIndex]

        // Step 3: Determine transaction type from description
        val type = classifyType(description)

        // Step 4: Extract label-value pairs from remaining texts
        val pairs = extractLabelValuePairs(filtered, descriptionIndex + 1)

        // Step 5: Extract counterpart and phone from description
        val (counterpart, phone) = extractCounterpartAndPhone(description, type)

        // Step 6: Build parsed transaction
        val status = pairs["Statut"] ?: "Effectue"
        val isInternal = type in setOf(
            WaveTransactionType.COFFRE,
            WaveTransactionType.TRANSFERT_CARTE,
            WaveTransactionType.CADEAU_WAVE
        )

        // Date: prefer label-based value, fall back to regex scan of all texts
        // to guard against NBSP whitespace, renamed labels, split nodes, stray
        // "=" separators, etc.
        val labelDate = pairs["Date et heure"]?.takeIf { it.isNotBlank() && it != "=" }
        val dateValue = labelDate ?: findDateByRegex(filtered)

        return ParsedTransaction(
            amount = amount,
            fee = pairs["Frais"]?.let { parseAmount(it) },
            date = dateValue,
            transactionId = pairs["ID de transaction"]
                ?: pairs["ID de la Transaction Wave"],
            type = type,
            status = normalizeStatus(status),
            counterpart = counterpart,
            phone = phone,
            description = description,
            balanceAfter = (pairs["Nouveau solde"] ?: pairs["Nouveau solde compte principal"])
                ?.let { parseAmount(it) },
            isInternal = isInternal,
            bankName = pairs["Nom de banque"],
            merchantName = pairs["Marchand"],
            cardNumber = pairs["Numero de carte"] ?: pairs["Numéro de carte"],
            meterNumber = pairs["Numero de compteur"] ?: pairs["Numéro de compteur"],
            woyofalCode = pairs["Code Woyofal"],
            energyQuantity = pairs["Quantite d'energie"] ?: pairs["Quantité d'énergie"],
            invoiceNumber = pairs["Numero de facture"] ?: pairs["Numéro de facture"],
            clientReference = pairs["Reference client"] ?: pairs["Référence client"],
            contractNumber = pairs["Numero de contrat"] ?: pairs["Numéro de contrat"],
            agentName = pairs["Nom de l'agent"],
            cofferBalance = pairs["Nouveau solde coffre"]?.let { parseAmount(it) },
            transactionReference = pairs["Reference de transaction"]
                ?: pairs["Référence de transaction"],
            prepaidCardBalance = (pairs["Solde de carte prepayee"]
                ?: pairs["Solde de carte prépayée"])?.let { parseAmount(it) },
            amountReceived = (pairs["Montant recu"] ?: pairs["Montant reçu"]
                ?: pairs["Montant retire"] ?: pairs["Montant retiré"])?.let { parseAmount(it) }
        )
    }

    /**
     * Parse a Wave amount string. The "." is a THOUSANDS separator.
     * Examples: "15.150F" -> 15150, "100.000F" -> 100000, "50F" -> 50, "-5.000F" -> 5000
     * Always returns absolute value.
     */
    internal fun parseAmount(text: String): Long? {
        val match = AMOUNT_REGEX.find(text) ?: return null
        val digits = match.groupValues[1].replace(".", "")
        return digits.toLongOrNull()
    }

    /**
     * Classify the transaction type based on the description text.
     */
    internal fun classifyType(description: String): WaveTransactionType {
        val desc = description.trim()

        return when {
            // P2P send: "A [Nom] [Tel]" or "À [Nom] [Tel]"
            desc.startsWith("A ") || desc.startsWith("À ") -> {
                if (hasPhoneNumber(desc)) WaveTransactionType.ENVOI_P2P
                else WaveTransactionType.ENVOI_P2P // "A" without phone is still P2P send
            }
            // P2P receive: "De [Nom] [Tel]"
            desc.startsWith("De ") -> {
                if (hasPhoneNumber(desc)) WaveTransactionType.RECEPTION_P2P
                else WaveTransactionType.RECEPTION_MARCHAND
            }
            // Merchant payment: "Paiement [Nom]"
            desc.startsWith("Paiement ") -> WaveTransactionType.PAIEMENT_MARCHAND
            // Bill payment: "Paye SEN'EAU/Senelec/Rapido"
            desc.startsWith("Payé ") || desc.startsWith("Paye ") -> {
                if (desc.contains("Woyofal", ignoreCase = true)) WaveTransactionType.CODE_WOYOFAL
                else WaveTransactionType.PAIEMENT_FACTURE
            }
            // Woyofal code
            desc.startsWith("Code Woyofal") -> WaveTransactionType.CODE_WOYOFAL
            // Airtime purchase: "Achat credit pour le [Tel]"
            desc.startsWith("Achat credit") || desc.startsWith("Achat crédit") ->
                WaveTransactionType.ACHAT_CREDIT
            // Card/merchant purchase: "Achat chez [Marchand]" or "🔲 Achat chez [Marchand]"
            desc.contains("Achat chez") -> WaveTransactionType.ACHAT_CARTE
            // Bank transfer out: "Virement bancaire vers"
            desc.contains("Virement bancaire vers") -> WaveTransactionType.VIREMENT_BANCAIRE_OUT
            // Bank transfer in: "Virement bancaire du"
            desc.contains("Virement bancaire du") -> WaveTransactionType.VIREMENT_BANCAIRE_IN
            // Withdrawal
            desc == "Retrait" || desc.startsWith("Retrait ") -> WaveTransactionType.RETRAIT
            // Prepaid card transfer (internal)
            desc.contains("Transfert vers carte") -> WaveTransactionType.TRANSFERT_CARTE
            // Coffer (internal)
            desc.contains("Transfert depuis coffre") || desc.contains("Transfert vers coffre") ->
                WaveTransactionType.COFFRE
            // Wave gift (internal)
            desc.contains("Cadeau Wave") -> WaveTransactionType.CADEAU_WAVE

            else -> WaveTransactionType.UNKNOWN
        }
    }

    /**
     * Extract label-value pairs from the text list starting at the given index.
     * Labels are known keys; the value is the next text node — OR the one after
     * if an "=" separator node sits between them (real Wave UI pattern).
     * Normalizes NBSP (U+00A0) and collapses whitespace so real Wave text nodes
     * match the KNOWN_LABELS set (which uses plain ASCII spaces).
     */
    private fun extractLabelValuePairs(texts: List<String>, startIndex: Int): Map<String, String> {
        val pairs = mutableMapOf<String, String>()
        var i = startIndex
        while (i < texts.size) {
            val text = normalizeLabel(texts[i])
            if (text in KNOWN_LABELS) {
                // Skip a potential "=" separator node between label and value.
                var valueIndex = i + 1
                if (valueIndex < texts.size && texts[valueIndex].trim() == "=") {
                    valueIndex++
                }
                if (valueIndex < texts.size) {
                    val value = texts[valueIndex].trim()
                    val normalizedValue = normalizeLabel(texts[valueIndex])
                    // Don't use a known label as value (it means value is missing)
                    if (normalizedValue !in KNOWN_LABELS && value != "=") {
                        pairs[text] = value
                        i = valueIndex + 1
                        continue
                    }
                }
            }
            i++
        }
        return pairs
    }

    private fun normalizeLabel(text: String): String =
        text.replace(' ', ' ').replace(Regex("\\s+"), " ").trim()

    /**
     * Scan the filtered text list for the first entry matching the Wave date
     * pattern. Used as a label-independent fallback.
     */
    private fun findDateByRegex(texts: List<String>): String? {
        for (t in texts) {
            val normalized = t.replace(' ', ' ')
            val match = DATE_FALLBACK_REGEX.find(normalized)
            if (match != null) return match.value
        }
        return null
    }

    /**
     * Extract counterpart name and phone number from the description.
     */
    private fun extractCounterpartAndPhone(
        description: String,
        type: WaveTransactionType
    ): Pair<String?, String?> {
        val desc = description.trim()

        return when (type) {
            WaveTransactionType.ENVOI_P2P -> {
                // "A CHEIKH A K D A 77 447 57 78" or "À CHEIKH A K D A 77 447 57 78"
                val content = desc.removePrefix("À ").removePrefix("A ").trim()
                extractNameAndPhone(content)
            }
            WaveTransactionType.RECEPTION_P2P -> {
                // "De CHEIKH A K D A 77 447 57 78"
                val content = desc.removePrefix("De ").trim()
                extractNameAndPhone(content)
            }
            WaveTransactionType.RECEPTION_MARCHAND -> {
                // "De [Marchand]" (no phone)
                val content = desc.removePrefix("De ").trim()
                Pair(content, null)
            }
            WaveTransactionType.PAIEMENT_MARCHAND -> {
                val content = desc.removePrefix("Paiement ").trim()
                Pair(content, null)
            }
            WaveTransactionType.ACHAT_CREDIT -> {
                // "Achat credit pour le 77 123 45 67"
                val phoneMatch = PHONE_REGEX.find(desc)
                Pair(null, phoneMatch?.value?.trim())
            }
            WaveTransactionType.ACHAT_CARTE -> {
                val idx = desc.indexOf("Achat chez ")
                val content = if (idx >= 0) desc.substring(idx + "Achat chez ".length).trim() else desc
                Pair(content, null)
            }
            WaveTransactionType.RETRAIT -> {
                Pair(null, null)
            }
            else -> Pair(null, null)
        }
    }

    /**
     * From a string like "CHEIKH A K D A 77 447 57 78", extract:
     * - name: "CHEIKH A K D A"
     * - phone: "77 447 57 78"
     *
     * The phone is the trailing group of spaced digits (at least 8 digits).
     */
    private fun extractNameAndPhone(content: String): Pair<String?, String?> {
        // Match trailing phone pattern: digits and spaces at the end, at least 8 digit chars
        val phonePattern = Regex("""(\d[\d\s]{7,}\d)\s*$""")
        val phoneMatch = phonePattern.find(content)

        return if (phoneMatch != null) {
            val phone = phoneMatch.value.trim()
            val name = content.substring(0, phoneMatch.range.first).trim()
            Pair(name.ifEmpty { null }, phone)
        } else {
            Pair(content.ifEmpty { null }, null)
        }
    }

    private fun hasPhoneNumber(text: String): Boolean {
        val digitCount = text.count { it.isDigit() }
        return digitCount >= 8
    }

    private fun normalizeStatus(status: String): String {
        return when {
            status.contains("Effectu", ignoreCase = true) -> "EFFECTUE"
            status.contains("Annul", ignoreCase = true) -> "ANNULE"
            else -> status.uppercase()
        }
    }
}
