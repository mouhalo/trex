package com.rex.transactions.data.local.database.dao

import androidx.room.*
import com.rex.transactions.data.local.database.entities.SettingsEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Settings operations
 */
@Dao
interface SettingsDao {
    
    /**
     * Get settings as Flow (reactive)
     */
    @Query("SELECT * FROM settings WHERE id = 1")
    fun getSettings(): Flow<SettingsEntity?>
    
    /**
     * Get settings synchronously
     */
    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun getSettingsSync(): SettingsEntity?
    
    /**
     * Insert or update settings
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettings(settings: SettingsEntity)
    
    /**
     * Update settings
     */
    @Update
    suspend fun updateSettings(settings: SettingsEntity)
    
    /**
     * Update OpenAI API key
     */
    @Query("UPDATE settings SET openai_api_key = :apiKey WHERE id = 1")
    suspend fun updateApiKey(apiKey: String)
    
    /**
     * Update capture frequency
     */
    @Query("UPDATE settings SET capture_frequency = :frequency WHERE id = 1")
    suspend fun updateCaptureFrequency(frequency: Long)
    
    /**
     * Update selected senders
     */
    @Query("UPDATE settings SET selected_senders = :senders WHERE id = 1")
    suspend fun updateSelectedSenders(senders: String)
    
    /**
     * Update theme
     */
    @Query("UPDATE settings SET theme = :theme WHERE id = 1")
    suspend fun updateTheme(theme: String)
    
    /**
     * Update last sync time
     */
    @Query("UPDATE settings SET last_sync = :lastSync WHERE id = 1")
    suspend fun updateLastSync(lastSync: String)
    
    /**
     * Delete all settings (reset to defaults)
     */
    @Query("DELETE FROM settings")
    suspend fun deleteAllSettings()
}
