package com.rex.transactions.domain.usecases.sms

import com.rex.transactions.data.remote.services.SMSService
import com.rex.transactions.domain.entities.Settings
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.usecase.GetSettingsUseCase
import com.rex.transactions.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Use case for scanning SMS messages and extracting transactions
 */
class ScanSMSUseCase @Inject constructor(
    private val smsService: SMSService,
    private val getSettingsUseCase: GetSettingsUseCase,
    private val transactionRepository: TransactionRepository
) {
    
    suspend operator fun invoke(
        onProgress: ((String) -> Unit)? = null
    ): Result<ScanSMSResult> {
        return try {
            // Get current settings  
            val parameters = getSettingsUseCase.execute()
            
            // Créer un objet Settings temporaire à partir des paramètres
            val scanLimit = getSettingsUseCase.getScanLimit()
            val preferredWallets = getSettingsUseCase.getPreferredWallets()
            
            android.util.Log.d("ScanSMSUseCase", "Limite de scan: $scanLimit SMS")
            android.util.Log.d("ScanSMSUseCase", "Wallets préférés: $preferredWallets")
            
            // Créer un objet Settings pour maintenir la compatibilité
            val settings = Settings(
                id = 1,
                captureFrequency = 300,
                autoScrollDelay = 1350,
                selectedSenders = preferredWallets,
                openaiApiKey = "" // Pas utilisé ici
            )
            
            android.util.Log.d("ScanSMSUseCase", "Demarrage scan SMS BATCH avec OpenAI")
            onProgress?.invoke("Demarrage du scan SMS...")
            
            // Read SMS messages
            onProgress?.invoke("Lecture des SMS (max: $scanLimit)...")
            val smsMessages = smsService.readFinancialSMS(settings, scanLimit)
            
            if (smsMessages.isEmpty()) {
                android.util.Log.d("ScanSMSUseCase", "Aucun SMS financier trouve")
                onProgress?.invoke("Aucun SMS financier trouve")
                return Result.success(
                    ScanSMSResult(
                        totalSms = 0,
                        parsedTransactions = emptyList(),
                        newTransactions = 0,
                        duplicates = 0
                    )
                )
            }
            
            android.util.Log.d("ScanSMSUseCase", "${smsMessages.size} SMS trouves, envoi a OpenAI BATCH...")
            onProgress?.invoke("${smsMessages.size} SMS trouves")
            
            // Parse transactions from SMS using OpenAI BATCH (1 seule requete pour tous les SMS!)
            val parsedTransactions = smsService.parseTransactionsFromSMS(smsMessages) { progress ->
                onProgress?.invoke(progress)
            }
            
            android.util.Log.d("ScanSMSUseCase", "OpenAI a extrait ${parsedTransactions.size} transactions")
            onProgress?.invoke("${parsedTransactions.size} transactions extraites")
            
            // Get existing transactions to avoid duplicates
            onProgress?.invoke("Verification des doublons...")
            android.util.Log.d("ScanSMSUseCase", "Debut verification doublons")
            
            val existingRefs = mutableSetOf<String>()
            
            try {
                // Use first() to get only the first emission from the Flow
                val existingTransactionsList = transactionRepository.getAllTransactions().first()
                android.util.Log.d("ScanSMSUseCase", "${existingTransactionsList.size} transactions existantes trouvees")
                
                existingTransactionsList.forEach { transaction ->
                    if (transaction.reference.isNotEmpty()) {
                        existingRefs.add(transaction.reference)
                    }
                    // Also use raw text as fallback for duplicate detection
                    existingRefs.add(transaction.rawText.hashCode().toString())
                }
                android.util.Log.d("ScanSMSUseCase", "${existingRefs.size} references existantes collectees")
            } catch (e: Exception) {
                android.util.Log.e("ScanSMSUseCase", "Erreur lors de la recuperation des transactions existantes", e)
                // Continue without duplicate check if there's an error
            }
            
            // Filter out duplicates
            val newTransactions = parsedTransactions.filter { transaction ->
                val isNotDuplicate = when {
                    transaction.reference.isNotEmpty() -> !existingRefs.contains(transaction.reference)
                    else -> !existingRefs.contains(transaction.rawText.hashCode().toString())
                }
                isNotDuplicate
            }
            
            // Save new transactions
            if (newTransactions.isNotEmpty()) {
                onProgress?.invoke("Sauvegarde de ${newTransactions.size} nouvelles transactions...")
                transactionRepository.addTransactions(newTransactions)
                android.util.Log.d("ScanSMSUseCase", "${newTransactions.size} nouvelles transactions sauvegardees")
            }
            
            val duplicates = parsedTransactions.size - newTransactions.size
            if (duplicates > 0) {
                android.util.Log.d("ScanSMSUseCase", "$duplicates doublons ignores")
            }
            
            onProgress?.invoke("Scan termine avec succes !")
            
            Result.success(
                ScanSMSResult(
                    totalSms = smsMessages.size,
                    parsedTransactions = parsedTransactions,
                    newTransactions = newTransactions.size,
                    duplicates = duplicates
                )
            )
            
        } catch (e: Exception) {
            android.util.Log.e("ScanSMSUseCase", "Erreur lors du scan SMS", e)
            onProgress?.invoke("Erreur: ${e.message}")
            Result.failure(e)
        }
    }
}

/**
 * Result of SMS scanning operation
 */
data class ScanSMSResult(
    val totalSms: Int,
    val parsedTransactions: List<Transaction>,
    val newTransactions: Int,
    val duplicates: Int
)
