package com.rex.transactions.di

import com.rex.transactions.automation.engine.AutomationEngine
import com.rex.transactions.automation.extractors.BaseExtractor
import com.rex.transactions.automation.validation.TransactionConformityChecker
import com.rex.transactions.capture.CaptureManager
import com.rex.transactions.capture.ScreenshotCapture
import com.rex.transactions.capture.TransactionIdGenerator
import com.rex.transactions.capture.local.LocalExtractionService
import com.rex.transactions.data.local.database.dao.CaptureHistoryDao
import com.rex.transactions.data.local.database.dao.CaptureSessionDao
import com.rex.transactions.data.remote.services.VisionExtractionService
import com.rex.transactions.domain.repository.SettingsRepository
import com.rex.transactions.domain.repository.TransactionRepository
import com.rex.transactions.services.SettingsService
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
        idGenerator: TransactionIdGenerator,
        visionExtractionService: VisionExtractionService,
        conformityChecker: TransactionConformityChecker,
        captureHistoryDao: CaptureHistoryDao,
        captureSessionDao: CaptureSessionDao,
        screenshotCapture: ScreenshotCapture,
        localExtractionService: LocalExtractionService,
        settingsService: SettingsService
    ): CaptureManager {
        return CaptureManager(
            automationEngine,
            transactionRepository,
            settingsRepository,
            extractors,
            idGenerator,
            visionExtractionService,
            conformityChecker,
            captureHistoryDao,
            captureSessionDao,
            screenshotCapture,
            localExtractionService,
            settingsService
        )
    }

    @Provides
    @Singleton
    fun provideScreenshotCapture(): ScreenshotCapture = ScreenshotCapture()
}
