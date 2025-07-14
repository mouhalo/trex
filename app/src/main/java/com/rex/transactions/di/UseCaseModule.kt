package com.rex.transactions.di

import com.rex.transactions.data.remote.services.SMSService
import com.rex.transactions.domain.repository.TransactionRepository
import com.rex.transactions.domain.usecase.GetSettingsUseCase
import com.rex.transactions.domain.usecases.sms.ScanSMSUseCase
import com.rex.transactions.services.SettingsService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for Use Cases
 */
@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {
    
    @Provides
    @Singleton
    fun provideGetSettingsUseCase(
        settingsService: SettingsService
    ): GetSettingsUseCase {
        return GetSettingsUseCase(settingsService)
    }
    
    @Provides
    @Singleton
    fun provideScanSMSUseCase(
        smsService: SMSService,
        getSettingsUseCase: GetSettingsUseCase,
        transactionRepository: TransactionRepository
    ): ScanSMSUseCase {
        return ScanSMSUseCase(smsService, getSettingsUseCase, transactionRepository)
    }
}
