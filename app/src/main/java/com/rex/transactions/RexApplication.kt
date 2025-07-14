package com.rex.transactions

import android.app.Application
import com.jakewharton.threetenabp.AndroidThreeTen
import dagger.hilt.android.HiltAndroidApp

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
        // TODO: Initialize other libraries like Glide, etc.
    }
}
