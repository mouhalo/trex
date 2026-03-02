package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.rex.transactions.domain.entities.AppTheme
import com.rex.transactions.domain.entities.ExportFormat
import com.rex.transactions.domain.entities.Settings
import com.rex.transactions.domain.entities.WalletConfig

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
    val exportFormat: String,
    
    @ColumnInfo(name = "wallet_packages")
    val walletPackages: String = "{\"Wave\":\"com.wave.personal\",\"OrangeMoney\":\"com.orange.money.android\",\"Wari\":\"com.attijari.wari\"}" // JSON map: {"Wave": "com.wave.personal", ...}
)

/**
 * Extension function to convert SettingsEntity to Domain Settings
 */
fun SettingsEntity.toDomain(): Settings {
    val gson = com.google.gson.Gson()
    val sendersList = try {
        gson.fromJson(selectedSenders, Array<String>::class.java).toList()
    } catch (e: Exception) {
        listOf("Orange Money", "Wave", "Wari")
    }
    
    val walletConfigsList = try {
        val walletMap = gson.fromJson(walletPackages, Map::class.java) as Map<String, String>
        walletMap.map { (name, packageName) ->
            WalletConfig(name, packageName, true)
        }
    } catch (e: Exception) {
        listOf(
            WalletConfig("Wave", "com.wave.personal", true),
            WalletConfig("Orange Money", "com.orange.money.android", true),
            WalletConfig("Wari", "com.attijari.wari", true)
        )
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
        exportFormat = ExportFormat.valueOf(exportFormat),
        walletConfigs = walletConfigsList
    )
}

/**
 * Extension function to convert Domain Settings to SettingsEntity
 */
fun Settings.toEntity(): SettingsEntity {
    val gson = com.google.gson.Gson()
    val sendersJson = gson.toJson(selectedSenders)
    
    val walletPackagesMap = walletConfigs.associate { config ->
        config.name to config.packageName
    }
    val walletPackagesJson = gson.toJson(walletPackagesMap)
    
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
        exportFormat = exportFormat.name,
        walletPackages = walletPackagesJson
    )
}
