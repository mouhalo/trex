package com.rex.transactions.di

import com.rex.transactions.automation.engine.AutomationEngine
import com.rex.transactions.automation.extractors.BaseExtractor
import com.rex.transactions.capture.CaptureManager
import com.rex.transactions.capture.TransactionIdGenerator
import com.rex.transactions.domain.repository.SettingsRepository
import com.rex.transactions.domain.repository.TransactionRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for capture dependencies
 */
@Module
@InstallIn(SingletonComponent::class)
object CaptureModule {
    
    @Provides
    @Singleton
    fun provideTransactionIdGenerator(): TransactionIdGenerator {
        return TransactionIdGenerator()
    }
    
    @Provides
    @Singleton
    fun provideCaptureManager(
        automationEngine: AutomationEngine,
        transactionRepository: TransactionRepository,
        settingsRepository: SettingsRepository,
        extractors: Map<String, @JvmSuppressWildcards BaseExtractor>,
        idGenerator: TransactionIdGenerator
    ): CaptureManager {
        return CaptureManager(
            automationEngine,
            transactionRepository,
            settingsRepository,
            extractors,
            idGenerator
        )
    }
}
