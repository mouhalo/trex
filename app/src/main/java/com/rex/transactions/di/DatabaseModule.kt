package com.rex.transactions.di

import android.content.Context
import androidx.room.Room
import com.rex.transactions.data.local.database.RexDatabase
import com.rex.transactions.data.local.database.dao.CaptureHistoryDao
import com.rex.transactions.data.local.database.dao.CaptureSessionDao
import com.rex.transactions.data.local.database.dao.SettingsDao
import com.rex.transactions.data.local.database.dao.TransactionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for database dependencies
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    
    @Provides
    @Singleton
    fun provideRexDatabase(@ApplicationContext context: Context): RexDatabase {
        return RexDatabase.getDatabase(context)
    }
    
    @Provides
    fun provideTransactionDao(database: RexDatabase): TransactionDao {
        return database.transactionDao()
    }
    
    @Provides
    fun provideSettingsDao(database: RexDatabase): SettingsDao {
        return database.settingsDao()
    }

    @Provides
    fun provideCaptureHistoryDao(database: RexDatabase): CaptureHistoryDao {
        return database.captureHistoryDao()
    }

    @Provides
    fun provideCaptureSessionDao(database: RexDatabase): CaptureSessionDao {
        return database.captureSessionDao()
    }
}
