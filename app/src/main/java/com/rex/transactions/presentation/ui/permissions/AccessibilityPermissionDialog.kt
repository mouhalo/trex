package com.rex.transactions.presentation.ui.permissions

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rex.transactions.R
// Data binding not used in this dialog
import com.rex.transactions.utils.AccessibilityUtils

/**
 * Dialog to request accessibility permissions
 */
class AccessibilityPermissionDialog : DialogFragment() {
    
    override fun onCreateDialog(savedInstanceState: Bundle?): android.app.Dialog {
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle("Permissions requises")
            .setMessage("TREX nécessite les permissions suivantes pour fonctionner correctement:\n\n" +
                    "• Service d'accessibilité : Pour capturer automatiquement les transactions\n" +
                    "• Affichage sur d'autres apps : Pour afficher le widget flottant")
            .setPositiveButton("Configurer") { _, _ ->
                // Open accessibility settings first
                AccessibilityUtils.openAccessibilitySettings(requireContext())
            }
            .setNegativeButton("Plus tard", null)
            .create()
    }
    
    override fun onResume() {
        super.onResume()
        // Check if permissions are now granted
        val context = requireContext()
        if (AccessibilityUtils.isAccessibilityServiceEnabled(context, context.packageName) &&
            AccessibilityUtils.isOverlayPermissionGranted(context)) {
            dismiss()
        }
    }
    
    companion object {
        const val TAG = "AccessibilityPermissionDialog"
        
        fun newInstance(): AccessibilityPermissionDialog {
            return AccessibilityPermissionDialog()
        }
    }
}
