package com.rex.transactions.presentation.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rex.transactions.automation.models.CaptureState
import com.rex.transactions.capture.CaptureManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for capture functionality
 */
@HiltViewModel
class CaptureViewModel @Inject constructor(
    private val captureManager: CaptureManager
) : ViewModel() {
    
    val captureState: StateFlow<CaptureState> = captureManager.captureState
    val transactionCount: StateFlow<Int> = captureManager.transactionCount
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()
    
    /**
     * Start capture process
     */
    fun startCapture() {
        viewModelScope.launch {
            try {
                val success = captureManager.startCapture()
                if (!success) {
                    _errorMessage.value = "Failed to start capture"
                }
            } catch (e: Exception) {
                Timber.e(e, "Error starting capture")
                _errorMessage.value = e.message
            }
        }
    }
    
    /**
     * Stop capture process
     */
    fun stopCapture() {
        viewModelScope.launch {
            try {
                captureManager.stopCapture()
            } catch (e: Exception) {
                Timber.e(e, "Error stopping capture")
                _errorMessage.value = e.message
            }
        }
    }
    
    /**
     * Toggle capture state
     */
    fun toggleCapture() {
        when (captureState.value) {
            CaptureState.IDLE -> startCapture()
            CaptureState.CAPTURING -> captureManager.pauseCapture()
            CaptureState.PAUSED -> captureManager.resumeCapture()
            else -> {
                Timber.w("Cannot toggle capture in state: ${captureState.value}")
            }
        }
    }
    
    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }
}
