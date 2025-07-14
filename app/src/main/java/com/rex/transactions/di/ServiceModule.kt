package com.rex.transactions.di

import android.content.Context
import com.rex.transactions.data.remote.services.OpenAIService
import com.rex.transactions.data.remote.services.SMSService
import com.rex.transactions.services.SettingsService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for Services
 */
@Module
@InstallIn(SingletonComponent::class)
object ServiceModule {
    
    @Provides
    @Singleton
    fun provideSMSService(
        @ApplicationContext context: Context,
        openAIService: OpenAIService
    ): SMSService {
        return SMSService(context, openAIService)
    }
    
    @Provides
    @Singleton
    fun provideSettingsService(
        @ApplicationContext context: Context
    ): SettingsService {
        return SettingsService(context)
    }
}
