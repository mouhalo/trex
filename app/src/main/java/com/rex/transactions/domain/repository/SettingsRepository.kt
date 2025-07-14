package com.rex.transactions.domain.repository

import com.rex.transactions.domain.entities.Settings
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for Settings operations
 */
interface SettingsRepository {
    
    /**
     * Get settings as Flow
     */
    fun getSettings(): Flow<Settings>
    
    /**
     * Get settings synchronously
     */
    suspend fun getSettingsSync(): Settings
    
    /**
     * Update settings
     */
    suspend fun updateSettings(settings: Settings): Result<Unit>
    
    /**
     * Update API key
     */
    suspend fun updateApiKey(apiKey: String): Result<Unit>
    
    /**
     * Update capture frequency
     */
    suspend fun updateCaptureFrequency(frequency: Long): Result<Unit>
    
    /**
     * Update selected senders
     */
    suspend fun updateSelectedSenders(senders: List<String>): Result<Unit>
    
    /**
     * Update theme
     */
    suspend fun updateTheme(theme: String): Result<Unit>
    
    /**
     * Update last sync time
     */
    suspend fun updateLastSync(lastSync: String): Result<Unit>
    
    /**
     * Reset settings to defaults
     */
    suspend fun resetSettings(): Result<Unit>
}
