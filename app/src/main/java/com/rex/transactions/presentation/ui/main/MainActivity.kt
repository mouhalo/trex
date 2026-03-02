package com.rex.transactions.presentation.ui.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.findNavController
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.rex.transactions.R
import com.rex.transactions.databinding.ActivityMainBinding
import dagger.hilt.android.AndroidEntryPoint

/**
 * Main Activity for TREX - Transaction Register Application
 * Uses Navigation Component with Bottom Navigation
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupNavigation()
    }

    private fun setupNavigation() {
        val navView: BottomNavigationView = binding.navView
        val navController = findNavController(R.id.nav_host_fragment_activity_main)
        
        // Passing each menu ID as a set of Ids because each
        // menu should be considered as top level destinations.
        val appBarConfiguration = AppBarConfiguration(
            setOf(
                R.id.navigation_home,
                R.id.navigation_capture,
                R.id.navigation_transactions,
                R.id.navigation_statistics,
                R.id.navigation_settings
            )
        )
        
        // Removed setupActionBarWithNavController since we're using NoActionBar theme
        // If you need an ActionBar, add a Toolbar to your layout and call setSupportActionBar(toolbar)
        navView.setupWithNavController(navController)
    }

    override fun onResume() {
        super.onResume()
        checkAccessibilityPermissions()
    }

    private fun checkAccessibilityPermissions() {
        if (!com.rex.transactions.utils.AccessibilityUtils.isAccessibilityServiceEnabled(this, packageName)) {
            showAccessibilityDialog()
        }
    }

    private fun showAccessibilityDialog() {
        val tag = com.rex.transactions.presentation.ui.permissions.AccessibilityPermissionDialog.TAG
        if (supportFragmentManager.findFragmentByTag(tag) == null) {
            com.rex.transactions.presentation.ui.permissions.AccessibilityPermissionDialog.newInstance()
                .show(supportFragmentManager, tag)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        val navController = findNavController(R.id.nav_host_fragment_activity_main)
        return navController.navigateUp() || super.onSupportNavigateUp()
    }
}
