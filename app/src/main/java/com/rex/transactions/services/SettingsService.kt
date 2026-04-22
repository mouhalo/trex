package com.rex.transactions.services

import android.content.Context
import com.google.gson.Gson
import com.rex.transactions.data.models.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileReader
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsService @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val gson = Gson()
    private val paramFileName = "param_app.json"
    private var parameters: ParametersType? = null
    
    companion object {
        const val DEMO_SMS_LIMIT = 30
        const val MAX_SMS_LIMIT = 2700
        private const val CODE_LENGTH = 7
        private const val VALIDATION_URL = "https://api.icelabsoft.com/validate-code" // URL du serveur
    }
    
    init {
        loadParametersFromAssets()
    }
    
    private fun loadParametersFromAssets() {
        try {
            // Charger depuis assets au premier lancement
            val inputStream = context.assets.open(paramFileName)
            val jsonString = inputStream.bufferedReader().use { it.readText() }
            parameters = gson.fromJson(jsonString, ParametersType::class.java)
            
            // Copier vers le stockage interne si n'existe pas
            val internalFile = File(context.filesDir, paramFileName)
            if (!internalFile.exists()) {
                // Sauvegarder de manière synchrone au démarrage
                saveParametersSync()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // Utiliser les valeurs par défaut
            parameters = ParametersType()
        }
    }
    
    suspend fun loadParameters(): ParametersType = withContext(Dispatchers.IO) {
        try {
            val file = File(context.filesDir, paramFileName)
            if (file.exists()) {
                val jsonString = file.readText()
                parameters = gson.fromJson(jsonString, ParametersType::class.java)
            } else {
                loadParametersFromAssets()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            parameters = ParametersType()
        }
        parameters ?: ParametersType()
    }
    
    suspend fun saveParameters() = withContext(Dispatchers.IO) {
        saveParametersSync()
    }
    
    private fun saveParametersSync() {
        try {
            val file = File(context.filesDir, paramFileName)
            val jsonString = gson.toJson(parameters)
            file.writeText(jsonString)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    suspend fun validateActivationCode(code: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            // Validation du format du code
            if (code.length != CODE_LENGTH || !code.matches(Regex("^[A-Z0-9]{7}$"))) {
                return@withContext Result.failure(Exception("Format de code invalide"))
            }
            
            // TODO: Appel au serveur pour valider le code
            // Pour le moment, on simule avec des codes de test
            val testCodes = mapOf(
                "TEST123" to "12-2025",  // Expire en décembre 2025
                "DEMO456" to "06-2025",  // Expire en juin 2025
                "FULL789" to "12-2026"   // Expire en décembre 2026
            )
            
            if (testCodes.containsKey(code)) {
                val expirationDate = testCodes[code]!!
                val dateTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                val newActivation = ActivationType(
                    dateTime = dateTime,
                    code = code,
                    status = "Actif",
                    expirationDate = expirationDate
                )
                
                // Mettre à jour les paramètres
                parameters = parameters?.copy(
                    activation = parameters!!.activation.copy(
                        currentCode = code,
                        expirationDate = expirationDate,
                        isDemo = false,
                        history = parameters!!.activation.history + newActivation
                    )
                )
                
                saveParameters()
                return@withContext Result.success(true)
            } else {
                return@withContext Result.failure(Exception("Code invalide"))
            }
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
    }
    
    suspend fun updateConfiguration(
        preferredWallets: List<String>,
        scanLimit: Int
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            // Vérifier si l'utilisateur peut accéder à la configuration
            if (isInDemoMode()) {
                return@withContext Result.failure(Exception("Configuration verrouillée en mode démo"))
            }
            
            // Valider les données
            if (preferredWallets.size != 3) {
                return@withContext Result.failure(Exception("Exactement 3 wallets requis"))
            }
            
            if (scanLimit !in listOf(30, 300, 600, 2700)) {
                return@withContext Result.failure(Exception("Limite de scan invalide"))
            }
            
            // Mettre à jour (préserver les autres champs de configuration
            // comme captureMaxPages/captureMaxConsecutiveEmpty).
            val current = parameters?.configuration ?: ConfigurationConfig()
            parameters = parameters?.copy(
                configuration = current.copy(
                    preferredWallets = preferredWallets,
                    scanLimit = scanLimit
                )
            )

            saveParameters()
            return@withContext Result.success(true)
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
    }

    /**
     * Met à jour uniquement les limites de capture (pages max et pages vides
     * consécutives avant arrêt). Les autres champs de configuration sont
     * préservés.
     */
    suspend fun updateCaptureLimits(
        maxPages: Int,
        maxConsecutiveEmpty: Int
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (maxPages !in 10..5000) {
                return@withContext Result.failure(Exception("Pages max doit être entre 10 et 5000"))
            }
            if (maxConsecutiveEmpty !in 1..50) {
                return@withContext Result.failure(Exception("Pages vides doit être entre 1 et 50"))
            }
            val current = parameters?.configuration ?: ConfigurationConfig()
            parameters = parameters?.copy(
                configuration = current.copy(
                    captureMaxPages = maxPages,
                    captureMaxConsecutiveEmpty = maxConsecutiveEmpty
                )
            )
            saveParameters()
            return@withContext Result.success(true)
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
    }

    fun isInDemoMode(): Boolean {
        return parameters?.activation?.isDemo ?: true
    }
    
    fun isActivationExpired(): Boolean {
        val expirationDate = parameters?.activation?.expirationDate ?: return true
        
        try {
            val format = SimpleDateFormat("MM-yyyy", Locale.getDefault())
            val expDate = format.parse(expirationDate)
            val currentDate = Date()
            
            return currentDate.after(expDate)
        } catch (e: Exception) {
            return true
        }
    }
    
    fun getPreferredWallets(): List<String> {
        return parameters?.configuration?.preferredWallets ?: listOf("OrangeMoney", "WAVE", "FreeMoney")
    }
    
    fun getScanLimit(): Int {
        return if (isInDemoMode()) {
            DEMO_SMS_LIMIT
        } else {
            parameters?.configuration?.scanLimit ?: DEMO_SMS_LIMIT
        }
    }
    
    fun getActivationHistory(): List<ActivationType> {
        return parameters?.activation?.history ?: emptyList()
    }
    
    fun getParameters(): ParametersType {
        return parameters ?: ParametersType()
    }
}
