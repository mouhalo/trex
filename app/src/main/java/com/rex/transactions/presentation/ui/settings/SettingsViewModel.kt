package com.rex.transactions.presentation.ui.settings

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rex.transactions.data.models.ActivationType
import com.rex.transactions.data.models.ParametersType
import com.rex.transactions.services.SettingsService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsService: SettingsService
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
}
