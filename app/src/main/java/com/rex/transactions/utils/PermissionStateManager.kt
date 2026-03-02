package com.rex.transactions.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Manager for permission states
 */
object PermissionStateManager {
    private const val PREFS_NAME = "trex_permissions"
    private const val KEY_ACCESSIBILITY_ENABLED = "accessibility_enabled"
    private const val KEY_OVERLAY_ENABLED = "overlay_enabled"
    private const val KEY_LAST_CHECK = "last_permission_check"
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Save accessibility permission state
     */
    fun setAccessibilityEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit {
            putBoolean(KEY_ACCESSIBILITY_ENABLED, enabled)
            putLong(KEY_LAST_CHECK, System.currentTimeMillis())
        }
    }
    
    /**
     * Save overlay permission state
     */
    fun setOverlayEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit {
            putBoolean(KEY_OVERLAY_ENABLED, enabled)
            putLong(KEY_LAST_CHECK, System.currentTimeMillis())
        }
    }
    
    /**
     * Get last known accessibility state
     */
    fun wasAccessibilityEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_ACCESSIBILITY_ENABLED, false)
    }
    
    /**
     * Get last known overlay state
     */
    fun wasOverlayEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_OVERLAY_ENABLED, false)
    }
    
    /**
     * Check if permissions need to be re-checked
     */
    fun shouldCheckPermissions(context: Context): Boolean {
        val lastCheck = getPrefs(context).getLong(KEY_LAST_CHECK, 0)
        val timeSinceLastCheck = System.currentTimeMillis() - lastCheck
        // Re-check every hour
        return timeSinceLastCheck > 3600000
    }
    
    /**
     * Update permission states
     */
    fun updatePermissionStates(context: Context) {
        val accessibilityEnabled = AccessibilityUtils.isAccessibilityServiceEnabled(context, context.packageName)
        val overlayEnabled = AccessibilityUtils.isOverlayPermissionGranted(context)
        
        setAccessibilityEnabled(context, accessibilityEnabled)
        setOverlayEnabled(context, overlayEnabled)
    }
}
