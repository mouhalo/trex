package com.rex.transactions.presentation.ui.capture

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rex.transactions.R
import com.rex.transactions.databinding.FragmentCaptureBinding
import com.rex.transactions.databinding.DialogCaptureChoiceBinding
import com.rex.transactions.utils.PermissionUtils
import pub.devrel.easypermissions.EasyPermissions
import pub.devrel.easypermissions.AppSettingsDialog

/**
 * Capture Fragment - Shows capture method selection modal
 */
class CaptureFragment : Fragment(), EasyPermissions.PermissionCallbacks {
    
    private var _binding: FragmentCaptureBinding? = null
    private val binding get() = _binding!!
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCaptureBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Afficher automatiquement le modal de choix quand on arrive sur cet écran
        showCaptureChoiceModal()
    }
    
    private fun showCaptureChoiceModal() {
        val dialogBinding = DialogCaptureChoiceBinding.inflate(layoutInflater)
        
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogBinding.root)
            .setCancelable(true)
            .create()
            
        // Option Scanner SMS
        dialogBinding.cardScanSms.setOnClickListener {
            dialog.dismiss()
            handleSMSCaptureChoice()
        }
        
        // Option Capture d'écran
        dialogBinding.cardCaptureScreen.setOnClickListener {
            dialog.dismiss()
            handleScreenCaptureChoice()
        }
        
        // Bouton Annuler
        dialogBinding.btnCancel.setOnClickListener {
            dialog.dismiss()
            // Retourner à l'onglet précédent (Home)
            findNavController().navigate(R.id.navigation_home)
        }
        
        dialog.show()
    }
    
    private fun handleSMSCaptureChoice() {
        if (PermissionUtils.hasSMSPermission(requireContext())) {
            // Permission déjà accordée, naviguer vers l'écran SMS
            navigateToSMSCapture()
        } else {
            // Demander la permission SMS
            PermissionUtils.requestSMSPermissions(
                this,
                getString(R.string.permission_sms_rationale)
            )
        }
    }
    
    private fun handleScreenCaptureChoice() {
        // TODO: Sera implémenté dans le Module 2
        showMessage("Capture d'écran sera implémentée dans le Module 2")
        // Pour l'instant, retourner à l'accueil
        findNavController().navigate(R.id.navigation_home)
    }
    
    private fun navigateToSMSCapture() {
        // Naviguer vers l'écran dédié SMS Scanner
        findNavController().navigate(R.id.navigation_sms_scanner)
    }
    
    private fun showMessage(message: String) {
        // Simple toast ou snackbar
        com.google.android.material.snackbar.Snackbar.make(
            binding.root, 
            message, 
            com.google.android.material.snackbar.Snackbar.LENGTH_LONG
        ).show()
    }
    
    // EasyPermissions callbacks
    override fun onPermissionsGranted(requestCode: Int, perms: MutableList<String>) {
        when (requestCode) {
            PermissionUtils.SMS_PERMISSION_REQUEST_CODE -> {
                // Permission SMS accordée, procéder au scan
                navigateToSMSCapture()
            }
        }
    }
    
    override fun onPermissionsDenied(requestCode: Int, perms: MutableList<String>) {
        when (requestCode) {
            PermissionUtils.SMS_PERMISSION_REQUEST_CODE -> {
                if (EasyPermissions.somePermissionPermanentlyDenied(this, perms)) {
                    // Afficher dialogue des paramètres
                    AppSettingsDialog.Builder(this).build().show()
                } else {
                    showMessage("Permission SMS requise pour scanner les messages")
                }
                // Retourner à l'accueil
                findNavController().navigate(R.id.navigation_home)
            }
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        EasyPermissions.onRequestPermissionsResult(requestCode, permissions, grantResults, this)
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
