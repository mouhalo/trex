package com.rex.transactions.presentation.ui.home

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rex.transactions.R
import com.rex.transactions.databinding.FragmentHomeBinding
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.presentation.common.BaseFragment
import com.rex.transactions.presentation.ui.home.adapter.RecentTransactionsAdapter
import com.rex.transactions.utils.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import com.google.android.material.datepicker.MaterialDatePicker
import com.rex.transactions.domain.entities.CaptureConditions
import pub.devrel.easypermissions.AppSettingsDialog
import pub.devrel.easypermissions.EasyPermissions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Home Fragment - Main screen of the application
 */
@AndroidEntryPoint
class HomeFragment : BaseFragment<FragmentHomeBinding, HomeViewModel>(), 
    EasyPermissions.PermissionCallbacks {
    
    override val viewModel: HomeViewModel by viewModels()
    
    private var _binding: FragmentHomeBinding? = null
    override val binding get() = _binding!!
    
    private lateinit var recentTransactionsAdapter: RecentTransactionsAdapter

    /** Dialog de progression du scan SMS (null quand fermé) */
    private var smsProgressDialog: Dialog? = null
    /** Log de progression accumulé pour l'affichage dans le dialog */
    private val progressLogBuilder = StringBuilder()
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun setupUI() {
        setupRecyclerView()
        setupClickListeners()
    }
    
    private fun setupRecyclerView() {
        recentTransactionsAdapter = RecentTransactionsAdapter { transaction ->
            viewModel.onTransactionClicked(transaction)
        }
        
        binding.recyclerRecentTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = recentTransactionsAdapter
        }
    }
    
    private fun setupClickListeners() {
        binding.apply {
            btnStartCapture.setOnClickListener {
                showCaptureConditionsDialog()
            }
            
            btnScanSms.setOnClickListener {
                handleScanSmsClick()
            }
            
            btnViewAllTransactions.setOnClickListener {
                // Navigate to transactions screen
                findNavController().navigate(R.id.action_home_to_transactions)
            }
            
            swipeRefresh.setOnRefreshListener {
                viewModel.refreshData()
            }
        }
    }
    
    private fun handleScanSmsClick() {
        if (!PermissionUtils.hasSMSPermission(requireContext())) {
            PermissionUtils.requestSMSPermissions(
                this,
                getString(R.string.permission_sms_rationale)
            )
            return
        }
        // Étape 1 : dialogue de confirmation OUI / NON
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("📱 Scanner les SMS ?")
            .setMessage(
                "Cette action va analyser vos SMS financiers (Wave, Orange Money, Wari) " +
                "et en extraire les transactions.\n\n" +
                "⏳ L'opération peut prendre entre 15 et 45 secondes.\n\n" +
                "Voulez-vous continuer ?"
            )
            .setPositiveButton("✅ OUI, scanner") { _, _ ->
                progressLogBuilder.clear()
                viewModel.onScanSmsClicked()   // lance le scan dans le ViewModel
            }
            .setNegativeButton("NON, annuler", null)
            .show()
    }

    /** Ouvre (ou crée) le dialogue de progression et met à jour son contenu */
    private fun showOrUpdateSmsProgressDialog(progressMessage: String) {
        if (smsProgressDialog == null || !smsProgressDialog!!.isShowing) {
            // Création du dialog
            val dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_sms_scan_progress, null)

            smsProgressDialog = MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .setCancelable(false)   // empêche la fermeture pendant le scan
                .create()
            smsProgressDialog!!.show()
        }

        // Mise à jour du log
        val dialogView = smsProgressDialog!!.findViewById<View>(android.R.id.content)
            ?.findViewWithTag<View>("root") ?: smsProgressDialog!!.window?.decorView

        // Détail du message
        progressLogBuilder.appendLine(progressMessage)
        smsProgressDialog?.let { dlg ->
            dlg.findViewById<TextView>(R.id.tvProgressLog)?.text = progressLogBuilder.toString()
            dlg.findViewById<TextView>(R.id.tvStatusMessage)?.text = progressMessage
            // Auto-scroll vers le bas
            dlg.findViewById<ScrollView>(R.id.scrollViewLog)?.post {
                dlg.findViewById<ScrollView>(R.id.scrollViewLog)?.fullScroll(View.FOCUS_DOWN)
            }
        }
    }

    /** Ferme le dialogue de progression */
    private fun closeSmsProgressDialog() {
        smsProgressDialog?.dismiss()
        smsProgressDialog = null
        progressLogBuilder.clear()
    }
    
    /**
     * Affiche le modal unifié de paramétrage de capture (période + téléphone + nom),
     * identique à celui de la page Capture (`CaptureFragment.showCaptureConditionsDialog`).
     */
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
                .setTitleText("Sélectionnez la période")
                .build()

            datePicker.addOnPositiveButtonClickListener { selection ->
                selectedStartDate = Instant.ofEpochMilli(selection.first)
                    .atZone(ZoneId.of("UTC"))
                    .toLocalDate()
                selectedEndDate = Instant.ofEpochMilli(selection.second)
                    .atZone(ZoneId.of("UTC"))
                    .toLocalDate()

                val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
                selectedPeriodText.text =
                    "${selectedStartDate!!.format(formatter)} - ${selectedEndDate!!.format(formatter)}"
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

                // Validation téléphone : exactement 9 chiffres si fourni
                if (!phone.isNullOrBlank() && !phone.matches(Regex("^\\d{9}$"))) {
                    Toast.makeText(
                        context,
                        "Le téléphone doit contenir exactement 9 chiffres",
                        Toast.LENGTH_LONG
                    ).show()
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
        // Redirection vers le service de capture
        if (com.rex.transactions.overlay.OverlayService.checkOverlayPermission(requireContext())) {
            com.rex.transactions.overlay.OverlayService.startService(requireContext(), conditions)
            requireActivity().moveTaskToBack(true)
        } else {
            // Demander permission
            startActivity(android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${requireContext().packageName}")
            ))
            showMessage("Autorisez la superposition, puis réessayez.")
        }
    }
    
    override fun observeStates() {
        viewModel.uiState.observe { uiState ->
            // Afficher / mettre à jour la jauge de progression si scan en cours
            if (uiState.isSmsScanRunning && uiState.smsScanProgress.isNotBlank()) {
                showOrUpdateSmsProgressDialog(uiState.smsScanProgress)
            }
            // Fermer le dialog quand le scan est terminé
            if (!uiState.isSmsScanRunning && smsProgressDialog?.isShowing == true) {
                closeSmsProgressDialog()
            }
            updateUI(uiState)
        }
    }
    
    private fun updateUI(uiState: HomeUiState) {
        binding.apply {
            // Update loading state
            swipeRefresh.isRefreshing = uiState.isLoading
            
            // Update statistics
            uiState.stats?.let { stats ->
                tvTotalTransactions.text = stats.totalTransactions.toString()
                tvTotalIncoming.text = "${stats.totalIncoming.toInt()} FCFA"
                tvTotalOutgoing.text = "${stats.totalOutgoing.toInt()} FCFA"
                tvCurrentBalance.text = "${stats.balance.toInt()} FCFA"
                
                // Update balance color based on value
                tvCurrentBalance.setTextColor(
                    if (stats.balance >= 0) {
                        requireContext().getColor(R.color.green_500)
                    } else {
                        requireContext().getColor(R.color.red_500)
                    }
                )
            }
            
            // Update recent transactions
            recentTransactionsAdapter.submitList(uiState.recentTransactions)
            
            // Show/hide empty state
            if (uiState.recentTransactions.isEmpty()) {
                tvEmptyState.visibility = View.VISIBLE
                recyclerRecentTransactions.visibility = View.GONE
            } else {
                tvEmptyState.visibility = View.GONE
                recyclerRecentTransactions.visibility = View.VISIBLE
            }
            
            // Capture is always available: the Local pipeline doesn't require
            // the OpenAI API key. The key is only used for the (optional) Vision
            // fallback and for SMS scanning, configurable from Settings.
            btnStartCapture.isEnabled = true

            // Navigation flag still acknowledged but no API-key gating.
            if (uiState.shouldNavigateToCapture) {
                viewModel.onNavigationHandled()
            }
            
            // Show SMS scan result or error
            if (uiState.smsScanned) {
                if (uiState.scanErrorMessage != null) {
                    showScanError(uiState.scanErrorMessage!!)
                    viewModel.onScanResultShown()
                } else if (uiState.lastScanResult != null) {
                    showScanResult(uiState.lastScanResult!!)
                    viewModel.onScanResultShown()
                }
            }
        }
    }
    
    private fun showScanResult(result: com.rex.transactions.domain.usecases.sms.ScanSMSResult) {
        val message = buildString {
            appendLine("Scan SMS terminé !")
            appendLine()
            appendLine("📧 SMS analysés: ${result.totalSms}")
            appendLine("💰 Transactions trouvées: ${result.parsedTransactions.size}")
            appendLine("✅ Nouvelles transactions: ${result.newTransactions}")
            if (result.duplicates > 0) {
                appendLine("⚠️ Doublons ignorés: ${result.duplicates}")
            }
        }
        
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Résultat du scan")
            .setMessage(message)
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }
    
    private fun showScanError(errorMessage: String) {
        val message = buildString {
            appendLine("❌ Erreur lors du scan SMS")
            appendLine()
            appendLine(errorMessage)
            appendLine()
            appendLine("💡 Vérifiez votre clé API OpenAI dans les paramètres ou sur platform.openai.com")
        }
        
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Erreur du scan")
            .setMessage(message)
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }
    
    override fun handleLoadingState(isLoading: Boolean) {
        binding.swipeRefresh.isRefreshing = isLoading
    }
    
    // EasyPermissions callbacks
    override fun onPermissionsGranted(requestCode: Int, perms: MutableList<String>) {
        when (requestCode) {
            PermissionUtils.SMS_PERMISSION_REQUEST_CODE -> {
                // SMS permission granted, proceed with scan
                viewModel.onScanSmsClicked()
            }
        }
    }
    
    override fun onPermissionsDenied(requestCode: Int, perms: MutableList<String>) {
        when (requestCode) {
            PermissionUtils.SMS_PERMISSION_REQUEST_CODE -> {
                if (EasyPermissions.somePermissionPermanentlyDenied(this, perms)) {
                    // Show settings dialog
                    AppSettingsDialog.Builder(this).build().show()
                } else {
                    showError("Permission SMS requise pour scanner les messages")
                }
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
