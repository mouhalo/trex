package com.rex.transactions.presentation.ui.settings

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rex.transactions.data.models.ActivationType
import com.rex.transactions.data.models.ParametersType
import com.rex.transactions.services.SettingsService
import dagger.hilt.android.lifecycle.HiltViewModel
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.launch
import com.rex.transactions.data.local.database.dao.TransactionDao

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsService: SettingsService,
    private val transactionDao: TransactionDao,
    @ApplicationContext private val context: Context
) : ViewModel() {
    
    private val _parameters = MutableLiveData<ParametersType>()
    val parameters: LiveData<ParametersType> = _parameters
    
    private val _activationHistory = MutableLiveData<List<ActivationType>>()
    val activationHistory: LiveData<List<ActivationType>> = _activationHistory
    
    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading
    
    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message
    
    private val _isConfigurationLocked = MutableLiveData<Boolean>()
    val isConfigurationLocked: LiveData<Boolean> = _isConfigurationLocked
    
    // Configuration temporaire
    private val _tempWallet1 = MutableLiveData<String>()
    val tempWallet1: LiveData<String> = _tempWallet1
    
    private val _tempWallet2 = MutableLiveData<String>()
    val tempWallet2: LiveData<String> = _tempWallet2
    
    private val _tempWallet3 = MutableLiveData<String>()
    val tempWallet3: LiveData<String> = _tempWallet3
    
    private val _tempScanLimit = MutableLiveData<Int>()
    val tempScanLimit: LiveData<Int> = _tempScanLimit

    private val _tempCaptureMaxPages = MutableLiveData<Int>()
    val tempCaptureMaxPages: LiveData<Int> = _tempCaptureMaxPages

    private val _tempCaptureMaxEmpty = MutableLiveData<Int>()
    val tempCaptureMaxEmpty: LiveData<Int> = _tempCaptureMaxEmpty

    private val _dbSize = MutableLiveData<String>()
    val dbSize: LiveData<String> = _dbSize
    
    init {
        loadParameters()
    }
    
    fun loadParameters() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val params = settingsService.loadParameters()
                _parameters.value = params
                _activationHistory.value = params.activation.history
                _isConfigurationLocked.value = settingsService.isInDemoMode()
                
                // Charger les valeurs actuelles dans les champs temporaires
                val wallets = params.configuration.preferredWallets
                _tempWallet1.value = wallets.getOrNull(0) ?: "OrangeMoney"
                _tempWallet2.value = wallets.getOrNull(1) ?: "WAVE"
                _tempWallet3.value = wallets.getOrNull(2) ?: "FreeMoney"
                _tempScanLimit.value = params.configuration.scanLimit
                _tempCaptureMaxPages.value = params.configuration.captureMaxPages
                _tempCaptureMaxEmpty.value = params.configuration.captureMaxConsecutiveEmpty

            } catch (e: Exception) {
                _message.value = "Erreur lors du chargement des paramètres"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun activateCode(code: String) {
        if (code.isBlank()) {
            _message.value = "Veuillez saisir un code d'activation"
            return
        }
        
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = settingsService.validateActivationCode(code.uppercase())
                result.fold(
                    onSuccess = {
                        _message.value = "✅ Code activé avec succès!"
                        loadParameters() // Recharger pour mettre à jour l'UI
                    },
                    onFailure = { error ->
                        _message.value = "❌ ${error.message}"
                    }
                )
            } catch (e: Exception) {
                _message.value = "❌ Erreur lors de l'activation"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun updateWallet1(value: String) {
        _tempWallet1.value = value
    }
    
    fun updateWallet2(value: String) {
        _tempWallet2.value = value
    }
    
    fun updateWallet3(value: String) {
        _tempWallet3.value = value
    }
    
    fun updateScanLimit(limit: Int) {
        _tempScanLimit.value = limit
    }

    /**
     * Updates the Wave capture limits in storage (no-op if values are invalid).
     * Called from the Configuration tab when the user clicks Validate.
     */
    fun updateCaptureLimits(maxPages: Int, maxConsecutiveEmpty: Int) {
        _tempCaptureMaxPages.value = maxPages
        _tempCaptureMaxEmpty.value = maxConsecutiveEmpty
        viewModelScope.launch {
            val result = settingsService.updateCaptureLimits(maxPages, maxConsecutiveEmpty)
            result.fold(
                onSuccess = { /* silent, saveConfiguration() will toast */ },
                onFailure = { e -> _message.value = "❌ ${e.message}" }
            )
        }
    }
    
    fun saveConfiguration() {
        val wallet1 = _tempWallet1.value ?: return
        val wallet2 = _tempWallet2.value ?: return
        val wallet3 = _tempWallet3.value ?: return
        val scanLimit = _tempScanLimit.value ?: return
        
        // Vérifier que les wallets ne sont pas vides
        if (wallet1.isBlank() || wallet2.isBlank() || wallet3.isBlank()) {
            _message.value = "⚠️ Les noms des wallets ne peuvent pas être vides"
            return
        }
        
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = settingsService.updateConfiguration(
                    preferredWallets = listOf(wallet1, wallet2, wallet3),
                    scanLimit = scanLimit
                )
                
                result.fold(
                    onSuccess = {
                        _message.value = "✅ Configuration sauvegardée!"
                        loadParameters()
                    },
                    onFailure = { error ->
                        _message.value = "❌ ${error.message}"
                    }
                )
            } catch (e: Exception) {
                _message.value = "❌ Erreur lors de la sauvegarde"
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun isInDemoMode(): Boolean = settingsService.isInDemoMode()
    
    fun getCurrentScanLimit(): Int = settingsService.getScanLimit()
    
    fun calculateDbSize() {
        viewModelScope.launch {
            try {
                val dbFile = context.getDatabasePath("rex_database")
                if (dbFile.exists()) {
                    val sizeInBytes = dbFile.length()
                    // Add sizes of WAL and SHM files if they exist
                    val walFile = File("${dbFile.absolutePath}-wal")
                    val shmFile = File("${dbFile.absolutePath}-shm")
                    var totalSize = sizeInBytes
                    if (walFile.exists()) totalSize += walFile.length()
                    if (shmFile.exists()) totalSize += shmFile.length()
                    
                    val sizeInKb = totalSize / 1024.0
                    if (sizeInKb > 1024) {
                        val sizeInMb = sizeInKb / 1024.0
                        _dbSize.value = String.format("%.2f Mo", sizeInMb)
                    } else {
                        _dbSize.value = String.format("%.2f Ko", sizeInKb)
                    }
                } else {
                    _dbSize.value = "Inconnu"
                }
            } catch (e: Exception) {
                _dbSize.value = "Erreur de calcul"
            }
        }
    }
    
    fun resetDatabase(onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                transactionDao.deleteAllTransactions()
                calculateDbSize()
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "Erreur inconnue")
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun exportDatabase(onSuccess: (String) -> Unit = {}, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val dbFile = context.getDatabasePath("rex_database")
                if (!dbFile.exists()) {
                    onError("Base de données introuvable.")
                    return@launch
                }
                
                val downloadsFolder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val exportDir = File(downloadsFolder, "TREX_Backups")
                if (!exportDir.exists()) exportDir.mkdirs()
                
                val newDbFile = File(exportDir, "rex_database_$timestamp.db")
                
                // Copy main db
                copyFile(dbFile, newDbFile)
                
                // Copy WAL if exists
                val walFile = File("${dbFile.absolutePath}-wal")
                val finalWalFile = File(exportDir, "rex_database_${timestamp}.db-wal")
                if (walFile.exists()) {
                    copyFile(walFile, finalWalFile)
                }
                
                // Copy SHM if exists
                val shmFile = File("${dbFile.absolutePath}-shm")
                val finalShmFile = File(exportDir, "rex_database_${timestamp}.db-shm")
                if (shmFile.exists()) {
                    copyFile(shmFile, finalShmFile)
                }
                
                // Scan the files so they appear in the system file picker immediately
                val pathsToScan = mutableListOf(newDbFile.absolutePath)
                if (walFile.exists()) pathsToScan.add(finalWalFile.absolutePath)
                if (shmFile.exists()) pathsToScan.add(finalShmFile.absolutePath)
                
                MediaScannerConnection.scanFile(
                    context,
                    pathsToScan.toTypedArray(),
                    null
                ) { _, _ -> }
                
                onSuccess(exportDir.absolutePath)
            } catch (e: Exception) {
                onError(e.message ?: "Erreur inconnue")
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun importDatabase(uri: android.net.Uri, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val dbFile = context.getDatabasePath("rex_database")
                
                // Ensure directory exists
                dbFile.parentFile?.mkdirs()

                // Supprime les fichiers temporaires de SQLite (`-wal` et `-shm`)
                // pour forcer la lecture propre du nouveau fichier.
                val walFile = File("${dbFile.absolutePath}-wal")
                val shmFile = File("${dbFile.absolutePath}-shm")
                if (walFile.exists()) walFile.delete()
                if (shmFile.exists()) shmFile.delete()

                // Copie depuis l'URI (via ContentResolver) vers la base locale
                context.contentResolver.openInputStream(uri)?.use { inStream ->
                    FileOutputStream(dbFile).use { outStream ->
                        inStream.copyTo(outStream)
                    }
                } ?: throw Exception("Impossible d'ouvrir le fichier sélectionné.")
                
                // Mettre à jour la taille
                calculateDbSize()
                onSuccess(_dbSize.value ?: "Calculée")
            } catch (e: Exception) {
                onError(e.message ?: "Erreur inconnue lors de l'importation.")
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun copyFile(source: File, dest: File) {
        FileInputStream(source).use { inStream ->
            FileOutputStream(dest).use { outStream ->
                inStream.copyTo(outStream)
            }
        }
    }
}
