package com.rex.transactions.data.remote.services

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import com.rex.transactions.data.remote.dto.ExtractedTransaction
import com.rex.transactions.data.remote.model.SMSMessage
import com.rex.transactions.domain.entities.Settings
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Service for reading and analyzing SMS messages using OpenAI
 */
@Singleton
class SMSService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val openAIService: OpenAIService
) {
    
    companion object {
        private const val SMS_URI = "content://sms/inbox"
        
        private val FINANCIAL_SENDERS = listOf(
            "OrangeMoney",
            "WAVE",
            "Wari",
            "Orange Money",
            "Wave",
            "ORANGE-MONEY",
            "OM",
            "WAVE-SN",
            "FREE-MONEY",
            "WIZALL",
            "FERLO-MOBILE"
        )
    }
    
    /**
     * Read SMS messages from financial services
     */
    fun readFinancialSMS(settings: Settings, scanLimit: Int = 30): List<SMSMessage> {
        val messages = mutableListOf<SMSMessage>()
        
        // Log pour debug
        android.util.Log.d("SMSService", "Debut scan SMS - Expediteurs: ${settings.selectedSenders}")
        android.util.Log.d("SMSService", "Nombre d'expediteurs selectionnes: ${settings.selectedSenders.size}")
        
        if (settings.selectedSenders.isEmpty()) {
            android.util.Log.w("SMSService", "ATTENTION: Aucun expediteur selectionne ! Utilisation des expediteurs par defaut.")
        }
        
        try {
            val selectionClause = buildSelectionClause(settings.selectedSenders)
            android.util.Log.d("SMSService", "Clause SQL: $selectionClause")
            
            val cursor = context.contentResolver.query(
                Uri.parse(SMS_URI),
                arrayOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.TYPE
                ),
                selectionClause,
                null,
                "${Telephony.Sms.DATE} DESC LIMIT $scanLimit"
            )
            
            cursor?.use { c ->
                android.util.Log.d("SMSService", "SMS trouves: ${c.count}")
                while (c.moveToNext()) {
                    val message = parseSMSFromCursor(c)
                    if (message != null && isFinancialMessage(message)) {
                        messages.add(message)
                        android.util.Log.d("SMSService", "SMS financier detecte: ${message.sender} - ${message.body.take(50)}...")
                    }
                }
            }
        } catch (e: Exception) {
            // Handle permission or other errors
            android.util.Log.e("SMSService", "Erreur lors de la lecture SMS", e)
            e.printStackTrace()
        }
        
        android.util.Log.d("SMSService", "Total messages financiers: ${messages.size}")
        return messages
    }
    
    /**
     * Parse transactions from SMS messages using OpenAI BATCH method (MUCH FASTER!)
     */
    suspend fun parseTransactionsFromSMS(
        messages: List<SMSMessage>, 
        onProgress: ((String) -> Unit)? = null
    ): List<Transaction> {
        android.util.Log.d("SMSService", "Debut analyse BATCH de ${messages.size} SMS avec OpenAI")
        
        return withContext(Dispatchers.IO) {
            val transactions = mutableListOf<Transaction>()
            
            try {
                onProgress?.invoke("Preparation de l'analyse BATCH...")
                
                // Utiliser la nouvelle methode BATCH qui traite tous les SMS en une seule requete
                val extractedPairs = openAIService.extractTransactionsFromSMSBatch(
                    smsMessages = messages,
                    onProgress = onProgress
                )
                
                android.util.Log.d("SMSService", "${extractedPairs.size} transactions extraites par BATCH OpenAI")
                onProgress?.invoke("Conversion des ${extractedPairs.size} transactions...")
                
                // Convertir chaque paire (ExtractedTransaction, SMSMessage) en Transaction
                extractedPairs.forEach { (extracted, originalSMS) ->
                    val transaction = convertToTransaction(extracted, originalSMS)
                    if (transaction != null) {
                        transactions.add(transaction)
                        android.util.Log.d("SMSService", "Transaction convertie: ${transaction.amount} F CFA - ${transaction.serviceOrApp}")
                    }
                }
                
                onProgress?.invoke("Finalisation...")
                android.util.Log.d("SMSService", "Total ${transactions.size} transactions converties avec succes")
                
            } catch (e: Exception) {
                android.util.Log.e("SMSService", "Erreur lors de l'analyse BATCH OpenAI", e)
                onProgress?.invoke("Erreur lors de l'analyse: ${e.message}")
            }
            
            android.util.Log.d("SMSService", "Analyse BATCH terminee: ${transactions.size} transactions")
            transactions
        }
    }
    
    /**
     * Convertir une ExtractedTransaction en Transaction
     */
    private fun convertToTransaction(extracted: ExtractedTransaction, originalSMS: SMSMessage): Transaction? {
        return try {
            val amount = extracted.montant
            if (amount <= 0) return null
            
            // Determiner la direction
            // Verifier que sens n'est pas null ou vide
            val sensValue = extracted.sens ?: ""
            val direction = when (sensValue.lowercase()) {
                "entree" -> TransactionDirection.INCOMING
                "sortie" -> TransactionDirection.OUTGOING
                else -> determineDirectionFallback(originalSMS.body)
            }
            
            // Parser la date si fournie, sinon utiliser la date du SMS
            // Verifier que date n'est pas null
            val dateValue = extracted.date ?: ""
            val transactionDate = if (dateValue.isNotBlank()) {
                try {
                    LocalDateTime.parse(dateValue, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                } catch (e: Exception) {
                    LocalDateTime.ofInstant(Instant.ofEpochMilli(originalSMS.timestamp), ZoneId.systemDefault())
                }
            } else {
                LocalDateTime.ofInstant(Instant.ofEpochMilli(originalSMS.timestamp), ZoneId.systemDefault())
            }
            
            Transaction(
                id = "sms_ai_${originalSMS.id}_${System.currentTimeMillis()}",
                serviceOrApp = (extracted.serviceOuApp ?: "").ifEmpty { determineService(originalSMS.sender) },
                amount = amount,
                date = transactionDate,
                recipient = (extracted.destinataire ?: "").ifEmpty { "Inconnu" },
                reference = (extracted.reference ?: "").ifEmpty { "" },
                direction = direction,
                rawText = originalSMS.body,
                confidence = 0.95, // Confiance elevee avec OpenAI
                source = TransactionSource.SMS
            )
            
        } catch (e: Exception) {
            android.util.Log.e("SMSService", "Erreur conversion transaction", e)
            null
        }
    }
    
    /**
     * Fallback pour determiner la direction si OpenAI n'a pas pu
     */
    private fun determineDirectionFallback(text: String): TransactionDirection {
        val body = text.lowercase()
        val incomingKeywords = listOf("recu", "reception", "credit", "depot", "received")
        val outgoingKeywords = listOf("envoi", "envoye", "transfert", "paiement", "retrait", "sent")
        
        return when {
            incomingKeywords.any { body.contains(it) } -> TransactionDirection.INCOMING
            outgoingKeywords.any { body.contains(it) } -> TransactionDirection.OUTGOING
            else -> TransactionDirection.OUTGOING // Default
        }
    }
    
    private fun buildSelectionClause(selectedSenders: List<String>): String {
        if (selectedSenders.isEmpty()) {
            // Si aucun expediteur selectionne, utiliser tous les expediteurs financiers connus
            android.util.Log.d("SMSService", "Aucun expediteur selectionne, utilisation de tous les expediteurs financiers")
            val senderConditions = FINANCIAL_SENDERS.joinToString(" OR ") { sender ->
                "${Telephony.Sms.ADDRESS} LIKE '%$sender%'"
            }
            return "($senderConditions) AND ${Telephony.Sms.TYPE} = ${Telephony.Sms.MESSAGE_TYPE_INBOX}"
        }
        
        val senderConditions = selectedSenders.joinToString(" OR ") { sender ->
            "${Telephony.Sms.ADDRESS} LIKE '%$sender%'"
        }
        return "($senderConditions) AND ${Telephony.Sms.TYPE} = ${Telephony.Sms.MESSAGE_TYPE_INBOX}"
    }
    
    private fun parseSMSFromCursor(cursor: Cursor): SMSMessage? {
        return try {
            SMSMessage(
                id = cursor.getLong(cursor.getColumnIndexOrThrow(Telephony.Sms._ID)),
                sender = cursor.getString(cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)) ?: "",
                body = cursor.getString(cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)) ?: "",
                timestamp = cursor.getLong(cursor.getColumnIndexOrThrow(Telephony.Sms.DATE))
            )
        } catch (e: Exception) {
            null
        }
    }
    
    private fun isFinancialMessage(message: SMSMessage): Boolean {
        val body = message.body.lowercase()
        val financialKeywords = listOf(
            "transaction", "transfert", "envoi", "reception", "recu", "paiement",
            "fcfa", "solde", "depot", "retrait", "mobile money", "argent"
        )
        
        return financialKeywords.any { keyword ->
            body.contains(keyword)
        } || FINANCIAL_SENDERS.any { sender ->
            message.sender.contains(sender, ignoreCase = true)
        }
    }
    
    private fun parseTransactionFromSMS(sms: SMSMessage): Transaction? {
        android.util.Log.d("SMSService", "Analyse SMS de ${sms.sender}: '${sms.body}'")
        
        return try {
            val body = sms.body
            val amount = extractAmount(body)
            
            if (amount <= 0) {
                android.util.Log.d("SMSService", "SMS ignore: montant invalide ($amount)")
                return null
            }
            
            val direction = determineDirection(body)
            val recipient = extractRecipient(body)
            val reference = extractReference(body)
            val service = determineService(sms.sender)
            
            val transaction = Transaction(
                id = "sms_${sms.id}_${System.currentTimeMillis()}",
                serviceOrApp = service,
                amount = amount,
                date = LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(sms.timestamp),
                    ZoneId.systemDefault()
                ),
                recipient = recipient,
                reference = reference,
                direction = direction,
                rawText = body,
                confidence = 0.8, // Lower confidence for simple parsing
                source = TransactionSource.SMS
            )
            
            android.util.Log.d("SMSService", "Transaction creee: ${transaction.amount} F CFA - ${transaction.direction}")
            transaction
            
        } catch (e: Exception) {
            android.util.Log.e("SMSService", "Erreur lors du parsing SMS", e)
            null
        }
    }
    
    private fun extractAmount(text: String): Double {
        android.util.Log.d("SMSService", "Tentative extraction montant de: '$text'")

        // Patterns par ordre de priorite (du plus precis au plus generique)
        val patterns = listOf(
            // "185.000F" / "91.000F" / "1.500.000F" — point = separateur de milliers
            Regex("""(\d{1,3}(?:\.\d{3})+)\s*(?:FCFA|F CFA|CFA|Fcfa|F)\b""", RegexOption.IGNORE_CASE),
            // "5 000 FCFA" — espace = separateur de milliers
            Regex("""(\d{1,3}(?:\s\d{3})*)\s*(?:FCFA|F CFA|CFA|Fcfa|F)\b""", RegexOption.IGNORE_CASE),
            // "5,000 FCFA" — virgule = separateur de milliers
            Regex("""(\d{1,3}(?:,\d{3})*)\s*(?:FCFA|F CFA|CFA|Fcfa|F)\b""", RegexOption.IGNORE_CASE),
            // "170.00FCFA" / "2500.00Fcfa" — deux chiffres apres le point = decimales
            Regex("""(\d+\.\d{1,2})\s*(?:FCFA|Fcfa|F CFA|CFA|F)\b""", RegexOption.IGNORE_CASE),
            // Montant simple colle "2500FCFA"
            Regex("""(\d+)\s*(?:FCFA|F CFA|CFA|Fcfa)\b""", RegexOption.IGNORE_CASE)
        )

        for (pattern in patterns) {
            val match = pattern.find(text) ?: continue
            var amountStr = match.groupValues[1]

            android.util.Log.d("SMSService", "Pattern match: '$amountStr'")

            // Normalisation : detecter le type de separateur et convertir
            val normalizedStr = when {
                // Point suivi de 3 chiffres = separateur de milliers: 185.000 → 185000
                amountStr.matches(Regex("""^\d{1,3}(\.\d{3})+$""")) ->
                    amountStr.replace(".", "")
                // Espaces comme separateur de milliers: 5 000 → 5000
                amountStr.contains(" ") ->
                    amountStr.replace(" ", "")
                // Virgule comme separateur de milliers: 5,000 → 5000
                amountStr.matches(Regex("""^\d{1,3}(,\d{3})+$""")) ->
                    amountStr.replace(",", "")
                // Virgule decimale: 1500,50 → 1500.50
                amountStr.contains(",") ->
                    amountStr.replace(",", ".")
                // Sinon (point decimal ou pas de separateur): garder tel quel
                else -> amountStr
            }

            val amount = normalizedStr.toDoubleOrNull() ?: continue
            if (amount > 0) {
                android.util.Log.d("SMSService", "Montant extrait: $amount F CFA (brut: '$amountStr' -> normalise: '$normalizedStr')")
                return amount
            }
        }

        android.util.Log.d("SMSService", "Aucun montant trouve dans: '${text.take(80)}'")
        return 0.0
    }
    
    private fun determineDirection(text: String): TransactionDirection {
        val body = text.lowercase()
        val incomingKeywords = listOf("recu", "reception", "credit", "depot", "received")
        val outgoingKeywords = listOf("envoi", "envoye", "transfert", "paiement", "retrait", "sent")
        
        return when {
            incomingKeywords.any { body.contains(it) } -> TransactionDirection.INCOMING
            outgoingKeywords.any { body.contains(it) } -> TransactionDirection.OUTGOING
            else -> TransactionDirection.OUTGOING // Default
        }
    }
    
    private fun extractRecipient(text: String): String {
        // Patterns pour extraire le destinataire
        val patterns = listOf(
            Regex("""(?:vers|to|a)\s+([A-Za-z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:de|from|par)\s+([A-Za-z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""([A-Za-z]+\s+[A-Za-z]+)""") // Nom et prenom
        )
        
        for (pattern in patterns) {
            val match = pattern.find(text)
            if (match != null) {
                val recipient = match.groupValues[1].trim()
                if (recipient.length > 2 && !recipient.contains(Regex("""\d"""))) {
                    return recipient
                }
            }
        }
        
        return "Inconnu"
    }
    
    private fun extractReference(text: String): String {
        // Patterns pour extraire la reference
        val patterns = listOf(
            Regex("""(?:ref|reference|id|transaction)\s*:?\s*([A-Z0-9]+)""", RegexOption.IGNORE_CASE),
            Regex("""([A-Z]{2}\d{8,})"""), // Format type TX12345678
            Regex("""(\d{10,})""") // Long number
        )
        
        for (pattern in patterns) {
            val match = pattern.find(text)
            if (match != null) {
                return match.groupValues[1]
            }
        }
        
        return ""
    }
    
    private fun determineService(sender: String): String {
        return when {
            sender.contains("ORANGE", ignoreCase = true) || 
            sender.contains("OM", ignoreCase = true) -> "OrangeMoney"
            sender.contains("WAVE", ignoreCase = true) -> "WAVE"
            sender.contains("WARI", ignoreCase = true) -> "Wari"
            sender.contains("FREE", ignoreCase = true) -> "Free Money"
            sender.contains("WIZALL", ignoreCase = true) -> "Wizall Money"
            else -> sender.ifEmpty { "Service Mobile" }
        }
    }
}
