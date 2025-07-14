package com.rex.transactions.presentation.ui.sms

import com.rex.transactions.domain.usecase.GetSettingsUseCase
import com.rex.transactions.domain.repository.TransactionRepository
import com.rex.transactions.domain.usecases.sms.ScanSMSUseCase
import com.rex.transactions.domain.usecases.sms.ScanSMSResult
import com.rex.transactions.presentation.common.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * ViewModel for SMS Scanner with real SMS scanning logic
 */
@HiltViewModel
class SMSScannerViewModel @Inject constructor(
    private val scanSMSUseCase: ScanSMSUseCase,
    private val getSettingsUseCase: GetSettingsUseCase,
    private val transactionRepository: TransactionRepository
) : BaseViewModel() {
    
    private val _uiState = MutableStateFlow(SMSScannerUiState())
    val uiState: StateFlow<SMSScannerUiState> = _uiState.asStateFlow()
    
    init {
        loadSettings()
    }
    
    private fun loadSettings() {
        android.util.Log.d("SMSScannerViewModel", "Chargement des paramètres...")
        
        launchWithErrorHandling {
            // Charger les wallets préférés depuis les paramètres
            val preferredWallets = getSettingsUseCase.getPreferredWallets()
            android.util.Log.d("SMSScannerViewModel", "Wallets préférés: $preferredWallets")
            
            _uiState.value = _uiState.value.copy(
                selectedSenders = preferredWallets
            )
            
            android.util.Log.d("SMSScannerViewModel", "UI State mis à jour avec ${preferredWallets.size} wallets")
        }
    }
    
    fun updateSelectedSenders(senders: List<String>) {
        android.util.Log.d("SMSScannerViewModel", "Mise à jour des expéditeurs: $senders")
        
        // NOTE: Les expéditeurs sélectionnés temporairement ne modifient pas les paramètres
        // Ils sont utilisés uniquement pour le scan en cours
        _uiState.value = _uiState.value.copy(
            selectedSenders = senders
        )
        
        android.util.Log.d("SMSScannerViewModel", "Expéditeurs temporaires mis à jour")
    }
    
    fun startRealSMSScan() {
        launchWithErrorHandling {
            // Vérifier qu'au moins un expéditeur est sélectionné
            val currentSenders = _uiState.value.selectedSenders
            android.util.Log.d("SMSScannerViewModel", "Démarrage scan BATCH avec expéditeurs: $currentSenders")
            
            if (currentSenders.isEmpty()) {
                android.util.Log.w("SMSScannerViewModel", "Aucun expéditeur sélectionné, utilisation des expéditeurs par défaut")
                
                // Utiliser les wallets préférés depuis les paramètres
                val preferredWallets = getSettingsUseCase.getPreferredWallets()
                updateSelectedSenders(preferredWallets)
                
                // Attendre un peu que la mise à jour soit prise en compte
                kotlinx.coroutines.delay(500)
            }
            
            // Démarrer le scan avec progression détaillée
            _uiState.value = _uiState.value.copy(
                isScanning = true,
                scanProgress = "Démarrage du scan...",
                scanCompleted = false,
                scanResult = null
            )
            
            // Effectuer le vrai scan SMS avec callback de progression
            val result = scanSMSUseCase { progressMessage ->
                // Mise à jour en temps réel de la progression
                _uiState.value = _uiState.value.copy(
                    scanProgress = progressMessage
                )
            }
            
            result.fold(
                onSuccess = { scanResult ->
                    _uiState.value = _uiState.value.copy(
                        isScanning = false,
                        scanCompleted = true,
                        scanResult = scanResult,
                        scanProgress = "✅ Scan BATCH terminé: ${scanResult.totalSms} SMS, ${scanResult.parsedTransactions.size} transactions !"
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isScanning = false,
                        scanProgress = "❌ Erreur lors du scan BATCH"
                    )
                    handleError(error)
                }
            )
        }
    }
    
    fun resetScan() {
        _uiState.value = _uiState.value.copy(
            isScanning = false,
            scanCompleted = false,
            scanResult = null,
            scanProgress = ""
        )
    }
    
    fun onScanResultAcknowledged() {
        _uiState.value = _uiState.value.copy(
            scanCompleted = false,
            scanResult = null
        )
    }
}

/**
 * UI State for SMS Scanner Screen
 */
data class SMSScannerUiState(
    val selectedSenders: List<String> = listOf("OrangeMoney", "WAVE", "Wari"),
    val isScanning: Boolean = false,
    val scanProgress: String = "",
    val scanCompleted: Boolean = false,
    val scanResult: ScanSMSResult? = null
)
