package com.rex.transactions.di

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt module for overlay dependencies
 * Note: OverlayManager is provided via constructor injection (@Inject constructor)
 * so no @Provides method is needed here.
 */
@Module
@InstallIn(SingletonComponent::class)
object OverlayModule {
    // OverlayManager is automatically provided by Hilt via its @Inject constructor
    // No need for explicit @Provides method
}
