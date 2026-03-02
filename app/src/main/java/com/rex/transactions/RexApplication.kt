package com.rex.transactions

import android.app.Application
import com.jakewharton.threetenabp.AndroidThreeTen
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber

/**
 * Application Class for TREX - Transaction Register Application
 * Initializes Hilt dependency injection and other global configurations
 */
@HiltAndroidApp
class RexApplication : Application() {
    
    override fun onCreate() {
        super.onCreate()
        
        // Initialize ThreeTenABP for better date/time handling
        AndroidThreeTen.init(this)
        
        // Initialize other libraries if needed
        initializeLibraries()
    }
    
    private fun initializeLibraries() {
        // Initialize Timber for logging
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        
        // TODO: Initialize other libraries like Glide, etc.
    }
}
