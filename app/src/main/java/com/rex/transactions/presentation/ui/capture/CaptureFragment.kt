package com.rex.transactions.presentation.ui.capture

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rex.transactions.R
import com.rex.transactions.automation.models.CaptureState
import com.rex.transactions.automation.service.AutomationAccessibilityService
import com.rex.transactions.capture.CaptureManager
import com.rex.transactions.databinding.FragmentCaptureBinding
import com.rex.transactions.overlay.OverlayService
import com.rex.transactions.utils.PermissionStateManager
import com.google.android.material.datepicker.MaterialDatePicker
import com.rex.transactions.domain.entities.CaptureConditions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Fragment for capture functionality
 */
@AndroidEntryPoint
class CaptureFragment : Fragment() {
    
    private var _binding: FragmentCaptureBinding? = null
    private val binding get() = _binding!!
    
    private val viewModel: CaptureViewModel by viewModels()
    
    companion object {
        private const val REQUEST_OVERLAY_PERMISSION = 1001
        private const val REQUEST_ACCESSIBILITY_PERMISSION = 1002
    }
    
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
        
        setupUI()
        observeViewModel()
    }
    
    private fun setupUI() {
        binding.startCaptureButton.setOnClickListener {
            checkAndStartCapture()
        }
        
        binding.openSettingsButton.setOnClickListener {
            openAppSettings()
        }
        
        // Check permissions status
        updatePermissionStatus()
    }
    
    /**
     * Check if accessibility service is enabled
     */
    /**
     * Check if accessibility service is enabled
     */
    private fun isAccessibilityServiceEnabled(): Boolean {
        return com.rex.transactions.utils.AccessibilityUtils.isAccessibilityServiceEnabled(requireContext())
    }
    
    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.captureState.collect { state ->
                        updateCaptureState(state)
                    }
                }
                
                launch {
                    viewModel.transactionCount.collect { count ->
                        binding.transactionCountText.text = "Transactions captured: $count"
                    }
                }
                
                launch {
                    viewModel.errorMessage.collect { error ->
                        error?.let {
                            showError(it)
                        }
                    }
                }
            }
        }
    }
    
    private fun updateCaptureState(state: CaptureState) {
        when (state) {
            CaptureState.IDLE -> {
                binding.captureStatusText.text = "Ready to capture"
                binding.startCaptureButton.isEnabled = true
                binding.startCaptureButton.text = "Start Capture"
            }
            CaptureState.INITIALIZING -> {
                binding.captureStatusText.text = "Initializing..."
                binding.startCaptureButton.isEnabled = false
            }
            CaptureState.CAPTURING -> {
                binding.captureStatusText.text = "Capture in progress"
                binding.startCaptureButton.isEnabled = true
                binding.startCaptureButton.text = "Stop Capture"
            }
            CaptureState.PAUSED -> {
                binding.captureStatusText.text = "Capture paused"
                binding.startCaptureButton.isEnabled = true
                binding.startCaptureButton.text = "Resume Capture"
            }
            CaptureState.STOPPING -> {
                binding.captureStatusText.text = "Stopping..."
                binding.startCaptureButton.isEnabled = false
            }
            CaptureState.ERROR -> {
                binding.captureStatusText.text = "Error occurred"
                binding.startCaptureButton.isEnabled = true
                binding.startCaptureButton.text = "Retry"
            }
        }
    }
    
    private fun checkAndStartCapture() {
        if (viewModel.captureState.value == CaptureState.CAPTURING) {
            // Stop capture
            stopCapture()
        } else {
            // Show conditions dialog instead of starting directly
            showCaptureConditionsDialog()
        }
    }
    
    private fun showCaptureConditionsDialog() {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_capture_conditions, null)

        val selectPeriodButton = dialogView.findViewById<View>(R.id.select_period_button)
        val selectedPeriodText = dialogView.findViewById<TextView>(R.id.selected_period_text)
        val phoneInput = dialogView.findViewById<EditText>(R.id.search_phone_input)
        val nameInput = dialogView.findViewById<EditText>(R.id.search_name_input)

        var selectedStartDate: LocalDate? = null
        var selectedEndDate: LocalDate? = null

        selectPeriodButton.setOnClickListener {
            val datePicker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText("Selectionnez la periode")
                .build()

            datePicker.addOnPositiveButtonClickListener { selection ->
                selectedStartDate = Instant.ofEpochMilli(selection.first)
                    .atZone(ZoneId.of("UTC"))
                    .toLocalDate()
                selectedEndDate = Instant.ofEpochMilli(selection.second)
                    .atZone(ZoneId.of("UTC"))
                    .toLocalDate()

                val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
                selectedPeriodText.text = "${selectedStartDate!!.format(formatter)} - ${selectedEndDate!!.format(formatter)}"
                selectedPeriodText.visibility = View.VISIBLE
            }

            datePicker.show(requireActivity().supportFragmentManager, "DATE_RANGE_PICKER")
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Conditions de capture")
            .setView(dialogView)
            .setPositiveButton("Lancer") { _, _ ->
                val phone = phoneInput.text?.toString()?.trim()
                val name = nameInput.text?.toString()?.trim()

                // Validation telephone : exactement 9 chiffres si fourni
                if (!phone.isNullOrBlank() && !phone.matches(Regex("^\\d{9}$"))) {
                    Toast.makeText(context, "Le telephone doit contenir exactement 9 chiffres", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }

                val hasAnyCondition = selectedStartDate != null || selectedEndDate != null
                    || !phone.isNullOrBlank() || !name.isNullOrBlank()

                val conditions = if (hasAnyCondition) {
                    CaptureConditions(
                        startDate = selectedStartDate,
                        endDate = selectedEndDate,
                        searchPhoneNumber = phone?.takeIf { it.isNotBlank() },
                        searchRecipientName = name?.takeIf { it.isNotBlank() }
                    )
                } else {
                    null
                }

                startCaptureWithConditions(conditions)
            }
            .setNegativeButton("Annuler", null)
            .show()
    }
    
    private fun startCaptureWithConditions(conditions: CaptureConditions?) {
        // Check permissions before starting
        when {
            !OverlayService.checkOverlayPermission(requireContext()) -> {
                requestOverlayPermission()
            }
            !isAccessibilityServiceEnabled() -> {
                requestAccessibilityPermission()
            }
            else -> {
                startCapture(conditions)
            }
        }
    }
    
    private fun startCapture(conditions: CaptureConditions? = null) {
        // Start overlay service
        OverlayService.startService(requireContext(), conditions)
        
        // Update UI
        Toast.makeText(context, "Capture started", Toast.LENGTH_SHORT).show()
        
        // Return to home so user can switch apps
        requireActivity().moveTaskToBack(true)
    }
    
    private fun stopCapture() {
        // Stop overlay service
        OverlayService.stopService(requireContext())
        
        // Update UI
        Toast.makeText(context, "Capture stopped", Toast.LENGTH_SHORT).show()
    }
    
    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Overlay Permission Required")
                .setMessage("TREX needs overlay permission to show the capture widget on top of other apps.")
                .setPositiveButton("Grant Permission") { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${requireContext().packageName}")
                    )
                    startActivityForResult(intent, REQUEST_OVERLAY_PERMISSION)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
    
    private fun requestAccessibilityPermission() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Service d'accessibilité requis")
            .setMessage("TREX a besoin du service d'accessibilité pour capturer automatiquement les transactions depuis vos applications de paiement mobile.")
            .setPositiveButton("Activer") { _, _ ->
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                startActivityForResult(intent, REQUEST_ACCESSIBILITY_PERMISSION)
            }
            .setNegativeButton("Annuler", null)
            .show()
    }
    
    private fun updatePermissionStatus() {
        val hasOverlayPermission = OverlayService.checkOverlayPermission(requireContext())
        val hasAccessibilityPermission = isAccessibilityServiceEnabled()
        
        when {
            !hasOverlayPermission && !hasAccessibilityPermission -> {
                binding.permissionStatusCard.visibility = View.VISIBLE
                binding.permissionStatusText.text = "Permissions requises : Overlay et Accessibilité"
            }
            !hasOverlayPermission -> {
                binding.permissionStatusCard.visibility = View.VISIBLE
                binding.permissionStatusText.text = "Permission overlay non accordée"
            }
            !hasAccessibilityPermission -> {
                binding.permissionStatusCard.visibility = View.VISIBLE
                binding.permissionStatusText.text = "Service d'accessibilité non activé"
            }
            else -> {
                binding.permissionStatusCard.visibility = View.GONE
            }
        }
    }
    
    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${requireContext().packageName}")
        }
        startActivity(intent)
    }
    
    private fun showError(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
    
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        
        when (requestCode) {
            REQUEST_OVERLAY_PERMISSION -> {
                updatePermissionStatus()
                
                if (OverlayService.checkOverlayPermission(requireContext())) {
                    // Check if we also need accessibility permission
                    if (!isAccessibilityServiceEnabled()) {
                        requestAccessibilityPermission()
                    } else {
                        startCapture()
                    }
                }
            }
            REQUEST_ACCESSIBILITY_PERMISSION -> {
                updatePermissionStatus()
                
                if (isAccessibilityServiceEnabled() && OverlayService.checkOverlayPermission(requireContext())) {
                    startCapture()
                }
            }
        }
    }
    
    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
        
        // Update permission states
        PermissionStateManager.updatePermissionStates(requireContext())
        
        // Check if service was previously enabled but got disabled
        val wasAccessibilityEnabled = PermissionStateManager.wasAccessibilityEnabled(requireContext())
        val isCurrentlyEnabled = isAccessibilityServiceEnabled()
        
        if (wasAccessibilityEnabled && !isCurrentlyEnabled) {
            // Service was disabled, show message
            Toast.makeText(
                context, 
                "Le service d'accessibilité a été désactivé. Veuillez le réactiver.", 
                Toast.LENGTH_LONG
            ).show()
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
