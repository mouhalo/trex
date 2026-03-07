package com.rex.transactions.presentation.ui.home

import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionStats
import com.rex.transactions.domain.repository.SettingsRepository
import com.rex.transactions.domain.repository.TransactionRepository
import com.rex.transactions.domain.usecases.sms.ScanSMSUseCase
import com.rex.transactions.domain.usecases.sms.ScanSMSResult
import com.rex.transactions.presentation.common.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * ViewModel for Home Screen
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val scanSMSUseCase: ScanSMSUseCase
) : BaseViewModel() {
    
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    
    init {
        loadHomeData()
    }
    
    fun loadHomeData() {
        launchWithErrorHandling {
            // Combine multiple data sources
            combine(
                transactionRepository.getAllTransactions(),
                settingsRepository.getSettings()
            ) { transactions, settings ->
                val recentTransactions = transactions.take(5)
                val stats = transactionRepository.getTransactionStats()
                
                HomeUiState(
                    recentTransactions = recentTransactions,
                    stats = stats,
                    hasApiKey = settings.openaiApiKey.isNotEmpty(),
                    isLoading = false
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }
    
    fun refreshData() {
        loadHomeData()
    }
    
    fun onStartCaptureClicked() {
        // Navigate to capture screen logic will be handled in fragment
        _uiState.value = _uiState.value.copy(
            shouldNavigateToCapture = true
        )
    }
    
    fun onScanSmsClicked() {
        launchWithErrorHandling {
            _uiState.value = _uiState.value.copy(
                isSmsScanRunning = true,
                smsScanProgress = "Démarrage du scan...",
                smsScanStep = 0
            )

            val result = scanSMSUseCase { progressMessage ->
                _uiState.value = _uiState.value.copy(
                    smsScanProgress = progressMessage,
                    smsScanStep = _uiState.value.smsScanStep + 1
                )
            }

            result.fold(
                onSuccess = { scanResult ->
                    _uiState.value = _uiState.value.copy(
                        isSmsScanRunning = false,
                        smsScanned = true,
                        lastScanResult = scanResult,
                        scanErrorMessage = null,
                        smsScanProgress = "✅ Scan terminé !"
                    )
                    // Refresh data to show new transactions
                    loadHomeData()
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isSmsScanRunning = false,
                        smsScanned = true,
                        lastScanResult = null,
                        scanErrorMessage = error.message ?: "Erreur inconnue lors du scan",
                        smsScanProgress = "❌ Erreur lors du scan"
                    )
                    handleError(error)
                }
            )
        }
    }
    
    fun onNavigationHandled() {
        _uiState.value = _uiState.value.copy(
            shouldNavigateToCapture = false,
            shouldNavigateToSmsScanner = false
        )
    }
    
    fun onScanResultShown() {
        _uiState.value = _uiState.value.copy(
            smsScanned = false,
            lastScanResult = null,
            scanErrorMessage = null
        )
    }
    
    fun onTransactionClicked(transaction: Transaction) {
        // Handle transaction click - could navigate to detail screen
    }
}

/**
 * UI State for Home Screen
 */
data class HomeUiState(
    val recentTransactions: List<Transaction> = emptyList(),
    val stats: TransactionStats? = null,
    val hasApiKey: Boolean = false,
    val isLoading: Boolean = true,
    val shouldNavigateToCapture: Boolean = false,
    val shouldNavigateToSmsScanner: Boolean = false,
    val smsScanned: Boolean = false,
    val lastScanResult: ScanSMSResult? = null,
    val scanErrorMessage: String? = null,
    // Progression du scan SMS en temps réel
    val isSmsScanRunning: Boolean = false,
    val smsScanProgress: String = "",
    val smsScanStep: Int = 0
)
