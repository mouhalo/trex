package com.rex.transactions.overlay

import com.rex.transactions.automation.models.CaptureState
import com.rex.transactions.capture.CaptureManager
import com.rex.transactions.capture.TransactionInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manager for overlay service operations
 * This is not a ViewModel, it's a regular class that can be injected into Services
 */
@Singleton
class OverlayManager @Inject constructor(
    private val captureManager: CaptureManager
) {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private val _captureState = MutableStateFlow(CaptureState.IDLE)
    val captureState: StateFlow<CaptureState> = _captureState.asStateFlow()
    
    private val _transactionCount = MutableStateFlow(0)
    val transactionCount: StateFlow<Int> = _transactionCount.asStateFlow()
    
    private val _linesReadCount = MutableStateFlow(0)
    val linesReadCount: StateFlow<Int> = _linesReadCount.asStateFlow()

    private val _lastReadInfo = MutableStateFlow<TransactionInfo?>(null)
    val lastReadInfo: StateFlow<TransactionInfo?> = _lastReadInfo.asStateFlow()

    private val _lastSavedInfo = MutableStateFlow<TransactionInfo?>(null)
    val lastSavedInfo: StateFlow<TransactionInfo?> = _lastSavedInfo.asStateFlow()

    private var autoPauseJob: Job? = null
    private val AUTO_PAUSE_DURATION = 120_000L // 2 minutes
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()
    
    init {
        observeCaptureManager()
    }
    
    /**
     * Observe capture manager state
     */
    private fun observeCaptureManager() {
        scope.launch {
            captureManager.captureState.collect { state ->
                _captureState.value = state
                if (state == CaptureState.CAPTURING) {
                    startAutoPauseTimer()
                } else {
                    stopAutoPauseTimer()
                }
            }
        }
        
        scope.launch {
            captureManager.transactionCount.collect { count ->
                _transactionCount.value = count
            }
        }
        
        scope.launch {
            captureManager.linesReadCount.collect { count ->
                _linesReadCount.value = count
            }
        }

        scope.launch {
            captureManager.lastReadInfo.collect { info ->
                _lastReadInfo.value = info
            }
        }

        scope.launch {
            captureManager.lastSavedInfo.collect { info ->
                _lastSavedInfo.value = info
            }
        }
    }
    
    private fun startAutoPauseTimer() {
        autoPauseJob?.cancel()
        autoPauseJob = scope.launch {
            delay(AUTO_PAUSE_DURATION)
            if (_captureState.value == CaptureState.CAPTURING) {
                Timber.w("Auto-pausing capture after 2 minutes limit")
                pauseCapture()
            }
        }
    }

    private fun stopAutoPauseTimer() {
        autoPauseJob?.cancel()
        autoPauseJob = null
    }
    
    /**
     * Toggle capture (play/pause)
     */
    fun toggleCapture() {
        scope.launch {
            try {
                when (_captureState.value) {
                    CaptureState.IDLE -> startCapture()
                    CaptureState.CAPTURING -> pauseCapture()
                    CaptureState.PAUSED -> resumeCapture()
                    else -> {
                        Timber.w("Cannot toggle capture in state: ${_captureState.value}")
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Error toggling capture")
                _errorMessage.value = "Failed to toggle capture: ${e.message}"
            }
        }
    }
    
    /**
     * Start capture process
     */
    private suspend fun startCapture() {
        _captureState.value = CaptureState.INITIALIZING
        
        val success = captureManager.startCapture()
        if (!success) {
            _captureState.value = CaptureState.ERROR
            _errorMessage.value = "Failed to start capture"
        }
    }
    
    /**
     * Pause capture
     */
    private fun pauseCapture() {
        captureManager.pauseCapture()
    }
    
    /**
     * Resume capture
     */
    private fun resumeCapture() {
        captureManager.resumeCapture()
    }
    
    /**
     * Stop capture completely
     */
    fun stopCapture() {
        scope.launch {
            _captureState.value = CaptureState.STOPPING
            captureManager.stopCapture()
            _transactionCount.value = 0
        }
    }
    
    /**
     * Cleanup resources
     */
    fun cleanup() {
        stopCapture()
    }
}
