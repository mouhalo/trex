package com.rex.transactions.data.remote.services

import android.util.Log
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.rex.transactions.data.remote.api.OpenAIApi
import com.rex.transactions.data.remote.dto.ExtractedTransaction
import com.rex.transactions.data.remote.dto.OpenAIRequest
import com.rex.transactions.data.remote.dto.OpenAIRequestMessage
import com.rex.transactions.data.remote.model.SMSMessage
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay

/**
 * Résultat de la validation de la clé API
 */
enum class ApiKeyStatus {
    VALID,
    INVALID_FORMAT,
    EXPIRED_OR_INVALID,
    QUOTA_EXCEEDED,
    NETWORK_ERROR
}

/**
 * OpenAI Service for extracting transactions from SMS using AI
 */
@Singleton
class OpenAIService @Inject constructor(
    private val openAIApi: OpenAIApi,
    private val gson: Gson
) {
    
    companion object {
        private const val TAG = "OpenAIService"
        // Clé API OpenAI
        private const val OPENAI_API_KEY = "YOUR_OPENAI_API_KEY_HERE"
    }
    
    /**
     * Valide le format et la validité de la clé API OpenAI.
     * Retourne un ApiKeyStatus indiquant l'état de la clé.
     */
    suspend fun validateApiKey(): ApiKeyStatus {
        // 1. Vérification du format
        if (!OPENAI_API_KEY.startsWith("sk-")) {
            Log.e(TAG, "Clé API invalide: ne commence pas par 'sk-'. Début: ${OPENAI_API_KEY.take(5)}...")
            return ApiKeyStatus.INVALID_FORMAT
        }
        if (OPENAI_API_KEY.length < 30) {
            Log.e(TAG, "Clé API invalide: trop courte (${OPENAI_API_KEY.length} caractères)")
            return ApiKeyStatus.INVALID_FORMAT
        }
        
        // 2. Test réel avec un appel minimal à OpenAI
        return try {
            val testRequest = OpenAIRequest(
                model = "gpt-3.5-turbo",
                messages = listOf(
                    OpenAIRequestMessage(role = "user", content = "test")
                ),
                maxTokens = 1
            )
            
            val response = openAIApi.createChatCompletion(
                authorization = "Bearer $OPENAI_API_KEY",
                request = testRequest
            )
            
            when (response.code()) {
                200 -> {
                    Log.d(TAG, "✅ Clé API valide et fonctionnelle")
                    ApiKeyStatus.VALID
                }
                401 -> {
                    Log.e(TAG, "❌ Clé API expirée ou invalide (HTTP 401)")
                    ApiKeyStatus.EXPIRED_OR_INVALID
                }
                429 -> {
                    Log.w(TAG, "⚠️ Quota API dépassé (HTTP 429)")
                    ApiKeyStatus.QUOTA_EXCEEDED
                }
                else -> {
                    Log.e(TAG, "❌ Erreur API inattendue: ${response.code()} - ${response.message()}")
                    ApiKeyStatus.EXPIRED_OR_INVALID
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erreur réseau lors de la validation de la clé API", e)
            ApiKeyStatus.NETWORK_ERROR
        }
    }
    
    /**
     * Retourne un message utilisateur lisible pour un ApiKeyStatus donné
     */
    fun getApiKeyStatusMessage(status: ApiKeyStatus): String {
        return when (status) {
            ApiKeyStatus.VALID -> "Clé API OpenAI valide ✅"
            ApiKeyStatus.INVALID_FORMAT -> "Format de clé API invalide. La clé doit commencer par 'sk-'."
            ApiKeyStatus.EXPIRED_OR_INVALID -> "Clé API expirée ou invalide. Veuillez la renouveler sur platform.openai.com."
            ApiKeyStatus.QUOTA_EXCEEDED -> "Quota API dépassé. Vérifiez votre solde sur platform.openai.com."
            ApiKeyStatus.NETWORK_ERROR -> "Erreur réseau. Vérifiez votre connexion internet."
        }
    }
    
    /**
     * Extract transaction from SMS text using OpenAI (single SMS)
     */
    suspend fun extractTransactionFromSMS(smsText: String): ExtractedTransaction? {
        Log.d(TAG, "Analyse OpenAI du SMS: ${smsText.take(100)}...")
        
        try {
            val prompt = """Analyse ce SMS de service mobile money africain et extrais les informations de transaction.

IMPORTANT sur les montants CFA : le point (.) est un separateur de MILLIERS, pas de decimales.
Exemples : "70.000F" = 70000, "1.500F" = 1500, "125.000F" = 125000, "200F" = 200.
Retourne TOUJOURS le montant en nombre entier (sans decimales ni separateurs).

Retourne UNIQUEMENT un JSON valide avec cette structure exacte :
{
  "montant": entier_sans_devise,
  "date": "YYYY-MM-DD HH:mm",
  "destinataire": "nom_ou_telephone",
  "reference": "code_reference",
  "sens": "entree|sortie",
  "service_ou_app": "Wave|OrangeMoney|Wari"
}

Si aucune transaction n'est detectee, retourne : {"error": "no_transaction"}

SMS a analyser : $smsText"""
            
            val request = OpenAIRequest(
                model = "gpt-3.5-turbo",
                messages = listOf(
                    OpenAIRequestMessage(
                        role = "user",
                        content = prompt
                    )
                ),
                maxTokens = 200
            )
            
            val response = openAIApi.createChatCompletion(
                authorization = "Bearer $OPENAI_API_KEY",
                request = request
            )
            
            if (response.isSuccessful) {
                val openAIResponse = response.body()
                val content = openAIResponse?.choices?.firstOrNull()?.message?.content
                
                if (content != null) {
                    Log.d(TAG, "Réponse brute OpenAI: $content")
                    
                    try {
                        val transaction = gson.fromJson(content, ExtractedTransaction::class.java)
                        
                        if (transaction.error != null) {
                            Log.d(TAG, "Aucune transaction détectée par OpenAI: ${transaction.error}")
                            return null
                        }
                        
                        // Validation basique
                        if (transaction.montant > 0) {
                            Log.d(TAG, "Transaction extraite par OpenAI: ${transaction.montant} F CFA - ${transaction.sens}")
                            return transaction
                        } else {
                            Log.d(TAG, "Montant invalide: ${transaction.montant}")
                            return null
                        }
                        
                    } catch (e: Exception) {
                        Log.e(TAG, "Erreur parsing JSON OpenAI: $content", e)
                        return null
                    }
                } else {
                    Log.e(TAG, "Réponse OpenAI vide")
                    return null
                }
            } else {
                Log.e(TAG, "Erreur API OpenAI: ${response.code()} - ${response.message()}")
                return null
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Exception lors de l'appel OpenAI", e)
            return null
        }
    }
    
    /**
     * Extract transactions from multiple SMS in a single batch request (MUCH FASTER!)
     * Now with intelligent token optimization and chunking
     */
    suspend fun extractTransactionsFromSMSBatch(
        smsMessages: List<SMSMessage>,
        onProgress: ((String) -> Unit)? = null
    ): List<Pair<ExtractedTransaction, SMSMessage>> {
        Log.d(TAG, "Analyse BATCH OPTIMISÉE de ${smsMessages.size} SMS")
        onProgress?.invoke("Optimisation des SMS pour l'analyse BATCH...")
        
        if (smsMessages.isEmpty()) {
            return emptyList()
        }
        
        // Validation de la clé API avant de commencer
        onProgress?.invoke("Vérification de la clé API OpenAI...")
        val keyStatus = validateApiKey()
        if (keyStatus != ApiKeyStatus.VALID) {
            val message = getApiKeyStatusMessage(keyStatus)
            Log.e(TAG, "Clé API non valide: $message")
            onProgress?.invoke("❌ $message")
            throw IllegalStateException(message)
        }
        onProgress?.invoke("Clé API valide ✅")
        
        // Paramètres d'optimisation
        val MAX_TOKENS_PER_REQUEST = 10000 // Réduit pour éviter les réponses tronquées
        val ESTIMATED_TOKENS_PER_SMS = 100 // Augmenté car les réponses sont plus longues
        val MAX_SMS_PER_BATCH = 80 // Réduit à 80 SMS par lot
        
        // Diviser les SMS en lots optimaux
        val chunks = smsMessages.chunked(MAX_SMS_PER_BATCH)
        Log.d(TAG, "Division en ${chunks.size} lot(s) de max $MAX_SMS_PER_BATCH SMS chacun")
        
        val allTransactions = mutableListOf<Pair<ExtractedTransaction, SMSMessage>>()
        
        chunks.forEachIndexed { chunkIndex, chunk ->
            val chunkNumber = chunkIndex + 1
            onProgress?.invoke("Traitement du lot $chunkNumber/${chunks.size} (${chunk.size} SMS)...")
            
            try {
                // Préparer le contenu optimisé (format plus compact)
                val smsContent = chunk.joinToString("\n---\n") { sms ->
                    "ID:${sms.id}|${sms.sender}|${sms.body.take(200)}" // Limite le body à 200 chars
                }
                
                // Prompt optimisé et plus court
                val prompt = """Extrais les transactions de ces SMS mobile money.
Format JSON requis:
[{"sms_id":id,"montant":entier,"date":"YYYY-MM-DD HH:mm","destinataire":"nom","reference":"ref","sens":"entree|sortie","service_ou_app":"service"}]
Regles:
- montant = entier SANS decimales ni separateurs (70.000F -> 70000, 1.500F -> 1500, 20.000F -> 20000)
- Le point dans les montants CFA est un separateur de MILLIERS (pas decimal)
- sens = entree (argent recu) ou sortie (argent envoye)
- Ignorer les SMS sans transaction financiere
SMS:
$smsContent"""
                
                Log.d(TAG, "Envoi du lot $chunkNumber (${prompt.length} caractères)")
                
                val request = OpenAIRequest(
                    model = "gpt-3.5-turbo",
                    messages = listOf(
                        OpenAIRequestMessage(
                            role = "system",
                            content = """Tu es un extracteur de transactions financieres pour services mobile money africains (Wave, Orange Money, Wari).
Regle CRITIQUE sur les montants CFA : le point (.) est un separateur de MILLIERS, jamais de decimales.
Exemples absolus : 70.000F = 70000, 1.500F = 1500, 125.000F = 125000, 20.000F = 20000, 1.000F = 1000.
Retourne TOUJOURS montant comme entier (ex: 70000, pas 70.0 ni 70000.0).
Reponds uniquement en JSON valide, sans texte supplementaire."""
                        ),
                        OpenAIRequestMessage(
                            role = "user",
                            content = prompt
                        )
                    ),
                    maxTokens = 3000, // Augmenté pour éviter les réponses tronquées
                    temperature = 0.1 // Plus déterministe
                )
                
                val response = openAIApi.createChatCompletion(
                    authorization = "Bearer $OPENAI_API_KEY",
                    request = request
                )
                
                if (response.isSuccessful) {
                    val openAIResponse = response.body()
                    val content = openAIResponse?.choices?.firstOrNull()?.message?.content
                    val finishReason = openAIResponse?.choices?.firstOrNull()?.finishReason
                    
                    if (content != null) {
                        Log.d(TAG, "Réponse lot $chunkNumber reçue (finish_reason: $finishReason)")
                        
                        // Si la réponse a été tronquée, réduire la taille du lot
                        if (finishReason == "length" && chunk.size > 50) {
                            Log.w(TAG, "Réponse tronquée, subdivision du lot en cours...")
                            val subChunks = chunk.chunked(chunk.size / 2)
                            subChunks.forEach { subChunk ->
                                val subResults = extractTransactionsFromSMSBatch(subChunk, onProgress)
                                allTransactions.addAll(subResults)
                            }
                        } else {
                            try {
                                // Nettoyer la réponse (enlever les backticks markdown si présents)
                                val cleanedContent = cleanJsonResponse(content)
                                Log.d(TAG, "JSON nettoyé (${cleanedContent.length} chars)")
                                
                                // Parser le JSON
                                val typeToken = object : TypeToken<List<ExtractedTransactionBatch>>() {}.type
                                val batchTransactions: List<ExtractedTransactionBatch> = gson.fromJson(cleanedContent, typeToken)
                                
                                Log.d(TAG, "Lot $chunkNumber: ${batchTransactions.size} transactions extraites")
                                
                                // Mapper les transactions
                                batchTransactions.forEach { batchTx ->
                                    val originalSMS = chunk.find { it.id == batchTx.smsId }
                                    if (originalSMS != null && batchTx.montant > 0) {
                                        val extracted = ExtractedTransaction(
                                            montant = batchTx.montant,
                                            date = batchTx.date ?: "",
                                            destinataire = batchTx.destinataire ?: "",
                                            reference = batchTx.reference ?: "",
                                            sens = batchTx.sens ?: "sortie",
                                            serviceOuApp = batchTx.serviceOuApp ?: "",
                                            error = null
                                        )
                                        allTransactions.add(extracted to originalSMS)
                                    }
                                }
                                
                            } catch (e: Exception) {
                                Log.e(TAG, "Erreur parsing lot $chunkNumber", e)
                                // Essayer de récupérer les transactions même si le JSON est partiel
                                tryRecoverPartialJson(content, chunk)?.let { recoveredTransactions ->
                                    allTransactions.addAll(recoveredTransactions)
                                    Log.d(TAG, "${recoveredTransactions.size} transactions récupérées du JSON partiel")
                                }
                            }
                        }
                    }
                } else {
                    Log.e(TAG, "Erreur API lot $chunkNumber: ${response.code()}")
                    
                    // Si erreur de tokens, diviser encore plus
                    if (response.code() == 400 && chunk.size > 10) {
                        Log.d(TAG, "Lot trop grand, subdivision en cours...")
                        val subChunks = chunk.chunked(chunk.size / 2)
                        subChunks.forEach { subChunk ->
                            val subResults = extractTransactionsFromSMSBatch(subChunk, onProgress)
                            allTransactions.addAll(subResults)
                        }
                    }
                }
                
                // Pause entre les lots pour éviter le rate limiting
                if (chunkIndex < chunks.size - 1) {
                    kotlinx.coroutines.delay(500)
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Exception lot $chunkNumber", e)
                onProgress?.invoke("Erreur lot $chunkNumber: ${e.message}")
            }
        }
        
        onProgress?.invoke("Analyse terminée: ${allTransactions.size} transactions extraites")
        Log.d(TAG, "Total final: ${allTransactions.size} transactions sur ${smsMessages.size} SMS")
        
        return allTransactions
    }
    
    /**
     * Nettoie la réponse JSON en enlevant les backticks markdown et autres artefacts
     */
    private fun cleanJsonResponse(response: String): String {
        // Enlever les backticks markdown
        var cleaned = response.trim()
        
        // Si la réponse commence par ```json ou ```
        if (cleaned.startsWith("```json")) {
            cleaned = cleaned.removePrefix("```json").trim()
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.removePrefix("```").trim()
        }
        
        // Si la réponse se termine par ```
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.removeSuffix("```").trim()
        }
        
        // S'assurer que c'est bien un tableau JSON
        if (!cleaned.startsWith("[")) {
            // Chercher le début du tableau
            val arrayStart = cleaned.indexOf("[")
            if (arrayStart > 0) {
                cleaned = cleaned.substring(arrayStart)
            }
        }
        
        // Si le JSON est tronqué, essayer de le fermer proprement
        if (!cleaned.endsWith("]")) {
            Log.w(TAG, "JSON incomplet détecté, tentative de réparation...")
            // Chercher la dernière accolade fermée complète
            val lastCompleteObject = cleaned.lastIndexOf("}")
            if (lastCompleteObject > 0) {
                // Couper après le dernier objet complet et fermer le tableau
                cleaned = cleaned.substring(0, lastCompleteObject + 1) + "]"
                Log.d(TAG, "JSON réparé, longueur finale: ${cleaned.length}")
            }
        }
        
        return cleaned
    }
    
    /**
     * Essaie de récupérer les transactions depuis un JSON partiel ou mal formé
     */
    private fun tryRecoverPartialJson(
        content: String, 
        smsMessages: List<SMSMessage>
    ): List<Pair<ExtractedTransaction, SMSMessage>>? {
        try {
            // Nettoyer d'abord
            val cleaned = cleanJsonResponse(content)
            
            // Extraire tous les objets JSON valides un par un
            val transactions = mutableListOf<Pair<ExtractedTransaction, SMSMessage>>()
            val objectPattern = Regex("""\{\s*"sms_id"\s*:\s*(\d+)[^}]+\}""", RegexOption.MULTILINE)
            
            objectPattern.findAll(cleaned).forEach { match ->
                try {
                    val objectJson = match.value
                    val batchTx = gson.fromJson(objectJson, ExtractedTransactionBatch::class.java)
                    
                    val originalSMS = smsMessages.find { it.id == batchTx.smsId }
                    if (originalSMS != null && batchTx.montant > 0) {
                        val extracted = ExtractedTransaction(
                            montant = batchTx.montant,
                            date = batchTx.date ?: "",
                            destinataire = batchTx.destinataire ?: "",
                            reference = batchTx.reference ?: "",
                            sens = batchTx.sens ?: "sortie",
                            serviceOuApp = batchTx.serviceOuApp ?: "",
                            error = null
                        )
                        transactions.add(extracted to originalSMS)
                    }
                } catch (e: Exception) {
                    // Ignorer les objets mal formés
                }
            }
            
            return if (transactions.isNotEmpty()) transactions else null
            
        } catch (e: Exception) {
            Log.e(TAG, "Impossible de récupérer le JSON partiel", e)
            return null
        }
    }
}

/**
 * Data class for batch transaction extraction with SMS ID
 */
data class ExtractedTransactionBatch(
    @SerializedName("sms_id")
    val smsId: Long,
    
    @SerializedName("montant")
    val montant: Double,
    
    @SerializedName("date")
    val date: String?,
    
    @SerializedName("destinataire")
    val destinataire: String?,
    
    @SerializedName("reference")
    val reference: String?,
    
    @SerializedName("sens")
    val sens: String?,
    
    @SerializedName("service_ou_app")
    val serviceOuApp: String?
)