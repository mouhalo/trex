package com.rex.transactions.di

import android.content.Context
import com.rex.transactions.automation.engine.AutomationEngine
import com.rex.transactions.automation.engine.UiAutomatorConfig
import com.rex.transactions.automation.extractors.BaseExtractor
import com.rex.transactions.automation.extractors.WaveExtractor
import com.rex.transactions.automation.validation.TransactionConformityChecker
import com.rex.transactions.automation.validation.TransactionValidator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for automation dependencies
 */
@Module
@InstallIn(SingletonComponent::class)
object AutomationModule {
    
    @Provides
    @Singleton
    fun provideUiAutomatorConfig(): UiAutomatorConfig {
        return UiAutomatorConfig(
            waitTimeout = 5000L,
            scrollTimeout = 2000L,
            scrollDistance = 300,
            maxScrollAttempts = 15,
            captureDelay = 500L,
            elementWaitTime = 1000L,
            retryCount = 3,
            debugMode = true
        )
    }
    
    @Provides
    @Singleton
    fun provideAutomationEngine(
        @ApplicationContext context: Context,
        config: UiAutomatorConfig
    ): AutomationEngine {
        return AutomationEngine(context, config)
    }
    
    @Provides
    @Singleton
    fun provideTransactionValidator(): TransactionValidator {
        return TransactionValidator()
    }
    
    @Provides
    fun provideWaveExtractor(
        automationEngine: AutomationEngine,
        validator: TransactionValidator
    ): BaseExtractor {
        return WaveExtractor(automationEngine, validator)
    }
    
    @Provides
    @Singleton
    fun provideTransactionConformityChecker(): TransactionConformityChecker =
        TransactionConformityChecker()

    @Provides
    @Singleton
    fun provideExtractorsMap(
        automationEngine: AutomationEngine,
        validator: TransactionValidator
    ): Map<String, @JvmSuppressWildcards BaseExtractor> {
        return mapOf(
            "Wave" to WaveExtractor(automationEngine, validator)
        )
    }
}
