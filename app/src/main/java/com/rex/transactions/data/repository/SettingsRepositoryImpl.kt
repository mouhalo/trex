package com.rex.transactions.data.repository

import com.rex.transactions.data.local.database.dao.SettingsDao
import com.rex.transactions.data.local.database.entities.toDomain
import com.rex.transactions.data.local.database.entities.toEntity
import com.rex.transactions.domain.entities.AppTheme
import com.rex.transactions.domain.entities.ExportFormat
import com.rex.transactions.domain.entities.Settings
import com.rex.transactions.domain.entities.WalletConfig
import com.rex.transactions.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import com.google.gson.Gson

/**
 * Implementation of SettingsRepository
 */
@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDao: SettingsDao,
    private val gson: Gson
) : SettingsRepository {
    
    override fun getSettings(): Flow<Settings> {
        return settingsDao.getSettings().map { entity ->
            entity?.toDomain() ?: getDefaultSettings()
        }
    }
    
    override suspend fun getSettingsSync(): Settings {
        return settingsDao.getSettingsSync()?.toDomain() ?: getDefaultSettings()
    }
    
    override suspend fun updateSettings(settings: Settings): Result<Unit> {
        return try {
            settingsDao.insertSettings(settings.toEntity())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateApiKey(apiKey: String): Result<Unit> {
        return try {
            settingsDao.updateApiKey(apiKey)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateCaptureFrequency(frequency: Long): Result<Unit> {
        return try {
            settingsDao.updateCaptureFrequency(frequency)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateSelectedSenders(senders: List<String>): Result<Unit> {
        return try {
            val sendersJson = gson.toJson(senders)
            settingsDao.updateSelectedSenders(sendersJson)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateTheme(theme: String): Result<Unit> {
        return try {
            settingsDao.updateTheme(theme)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateLastSync(lastSync: String): Result<Unit> {
        return try {
            settingsDao.updateLastSync(lastSync)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun resetSettings(): Result<Unit> {
        return try {
            settingsDao.deleteAllSettings()
            settingsDao.insertSettings(getDefaultSettings().toEntity())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    private fun getDefaultSettings(): Settings {
        return Settings(
            id = 1L,
            captureFrequency = 300L,
            autoScrollDelay = 1350L,
            selectedSenders = listOf("Orange Money", "Wave", "Wari"),
            openaiApiKey = "",
            lastSync = null,
            theme = AppTheme.LIGHT,
            language = "fr",
            notificationsEnabled = true,
            autoBackupEnabled = false,
            exportFormat = ExportFormat.JSON,
            walletConfigs = listOf(
                WalletConfig("Wave", "com.wave.personal", true),
                WalletConfig("Orange Money", "com.orange.money.android", true),
                WalletConfig("Wari", "com.attijari.wari", true)
            )
        )
    }
}
