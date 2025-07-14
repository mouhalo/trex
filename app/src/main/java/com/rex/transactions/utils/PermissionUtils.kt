package com.rex.transactions.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import pub.devrel.easypermissions.EasyPermissions

/**
 * Utility class for handling permissions
 */
object PermissionUtils {
    
    const val SMS_PERMISSION_REQUEST_CODE = 100
    const val STORAGE_PERMISSION_REQUEST_CODE = 101
    const val SYSTEM_ALERT_WINDOW_REQUEST_CODE = 102
    
    /**
     * Check if SMS permission is granted
     */
    fun hasSMSPermission(context: Context): Boolean {
        return EasyPermissions.hasPermissions(
            context,
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS
        )
    }
    
    /**
     * Check if storage permission is granted
     */
    fun hasStoragePermission(context: Context): Boolean {
        return EasyPermissions.hasPermissions(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }
    
    /**
     * Request SMS permissions
     */
    fun requestSMSPermissions(fragment: Fragment, rationale: String) {
        EasyPermissions.requestPermissions(
            fragment,
            rationale,
            SMS_PERMISSION_REQUEST_CODE,
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS
        )
    }
    
    /**
     * Request storage permissions
     */
    fun requestStoragePermissions(fragment: Fragment, rationale: String) {
        EasyPermissions.requestPermissions(
            fragment,
            rationale,
            STORAGE_PERMISSION_REQUEST_CODE,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }
    
    /**
     * Check if all required permissions are granted
     */
    fun hasAllRequiredPermissions(context: Context): Boolean {
        return hasSMSPermission(context) && hasStoragePermission(context)
    }
    
    /**
     * Get list of missing permissions
     */
    fun getMissingPermissions(context: Context): List<String> {
        val missingPermissions = mutableListOf<String>()
        
        if (!hasSMSPermission(context)) {
            missingPermissions.addAll(listOf(
                Manifest.permission.READ_SMS,
                Manifest.permission.RECEIVE_SMS
            ))
        }
        
        if (!hasStoragePermission(context)) {
            missingPermissions.addAll(listOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ))
        }
        
        return missingPermissions
    }
}
