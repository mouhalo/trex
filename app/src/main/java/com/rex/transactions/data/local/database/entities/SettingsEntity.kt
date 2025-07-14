package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.rex.transactions.domain.entities.AppTheme
import com.rex.transactions.domain.entities.ExportFormat
import com.rex.transactions.domain.entities.Settings

/**
 * Room entity for Settings table
 */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey
    val id: Long = 1L,
    
    @ColumnInfo(name = "capture_frequency")
    val captureFrequency: Long,
    
    @ColumnInfo(name = "auto_scroll_delay")
    val autoScrollDelay: Long,
    
    @ColumnInfo(name = "selected_senders")
    val selectedSenders: String, // JSON string of list
    
    @ColumnInfo(name = "openai_api_key")
    val openaiApiKey: String,
    
    @ColumnInfo(name = "last_sync")
    val lastSync: String?,
    
    @ColumnInfo(name = "theme")
    val theme: String,
    
    @ColumnInfo(name = "language")
    val language: String,
    
    @ColumnInfo(name = "notifications_enabled")
    val notificationsEnabled: Boolean,
    
    @ColumnInfo(name = "auto_backup_enabled")
    val autoBackupEnabled: Boolean,
    
    @ColumnInfo(name = "export_format")
    val exportFormat: String
)

/**
 * Extension function to convert SettingsEntity to Domain Settings
 */
fun SettingsEntity.toDomain(): Settings {
    val sendersList = try {
        com.google.gson.Gson().fromJson(selectedSenders, Array<String>::class.java).toList()
    } catch (e: Exception) {
        listOf("Orange Money", "Wave", "Wari")
    }
    
    return Settings(
        id = id,
        captureFrequency = captureFrequency,
        autoScrollDelay = autoScrollDelay,
        selectedSenders = sendersList,
        openaiApiKey = openaiApiKey,
        lastSync = lastSync,
        theme = AppTheme.valueOf(theme),
        language = language,
        notificationsEnabled = notificationsEnabled,
        autoBackupEnabled = autoBackupEnabled,
        exportFormat = ExportFormat.valueOf(exportFormat)
    )
}

/**
 * Extension function to convert Domain Settings to SettingsEntity
 */
fun Settings.toEntity(): SettingsEntity {
    val sendersJson = com.google.gson.Gson().toJson(selectedSenders)
    
    return SettingsEntity(
        id = id,
        captureFrequency = captureFrequency,
        autoScrollDelay = autoScrollDelay,
        selectedSenders = sendersJson,
        openaiApiKey = openaiApiKey,
        lastSync = lastSync,
        theme = theme.name,
        language = language,
        notificationsEnabled = notificationsEnabled,
        autoBackupEnabled = autoBackupEnabled,
        exportFormat = exportFormat.name
    )
}
