package com.rex.transactions.presentation.ui.sms

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rex.transactions.R
import com.rex.transactions.databinding.FragmentSmsScannerBinding
import com.rex.transactions.domain.usecases.sms.ScanSMSResult
import com.rex.transactions.presentation.common.BaseFragment
import com.rex.transactions.utils.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import pub.devrel.easypermissions.AppSettingsDialog
import pub.devrel.easypermissions.EasyPermissions

/**
 * SMS Scanner Fragment - Avec vraie logique de scan SMS
 */
@AndroidEntryPoint
class SMSScannerFragment : BaseFragment<FragmentSmsScannerBinding, SMSScannerViewModel>(), 
    EasyPermissions.PermissionCallbacks {
    
    override val viewModel: SMSScannerViewModel by viewModels()
    
    private var _binding: FragmentSmsScannerBinding? = null
    override val binding get() = _binding!!
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSmsScannerBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun setupUI() {
        // Vérifier les permissions dès l'ouverture
        checkSMSPermissions()
        
        setupClickListeners()
        setupChips()
    }
    
    private fun checkSMSPermissions() {
        if (!PermissionUtils.hasSMSPermission(requireContext())) {
            // Demander les permissions immédiatement
            PermissionUtils.requestSMSPermissions(
                this,
                getString(R.string.permission_sms_rationale)
            )
        } else {
            // Permissions déjà accordées
            showMessage("✅ Permissions SMS accordées. Prêt à scanner !")
        }
    }
    
    private fun setupClickListeners() {
        binding.apply {
            btnStartScan.setOnClickListener {
                if (PermissionUtils.hasSMSPermission(requireContext())) {
                    // Utiliser la vraie logique de scan
                    viewModel.startRealSMSScan()
                } else {
                    showMessage("❌ Permissions SMS requises")
                    checkSMSPermissions()
                }
            }
            
            btnViewResults.setOnClickListener {
                findNavController().navigate(R.id.navigation_home)
            }
        }
    }
    
    private fun setupChips() {
        // Les chips seront mis à jour dynamiquement selon les wallets préférés
        binding.apply {
            // Setup chip listeners pour sélection d'expéditeurs
            chipOrange.setOnCheckedChangeListener { _, _ -> updateSelectedSenders() }
            chipWave.setOnCheckedChangeListener { _, _ -> updateSelectedSenders() }
            chipWari.setOnCheckedChangeListener { _, _ -> updateSelectedSenders() }
            
            // Setup listener pour le champ personnalisé
            etCustomSender.setOnEditorActionListener { _, _, _ ->
                val customSender = etCustomSender.text.toString().trim()
                if (customSender.isNotEmpty()) {
                    addCustomSender(customSender)
                }
                false
            }
        }
    }
    
    private fun updateSelectedSenders() {
        val selectedSenders = mutableListOf<String>()
        
        binding.apply {
            // Récupérer les noms actuels des chips
            if (chipOrange.isChecked) selectedSenders.add(chipOrange.text.toString())
            if (chipWave.isChecked) selectedSenders.add(chipWave.text.toString())
            if (chipWari.isChecked) selectedSenders.add(chipWari.text.toString())
            
            // Ajouter l'expéditeur personnalisé s'il est renseigné
            val customSender = etCustomSender.text.toString().trim()
            if (customSender.isNotEmpty()) {
                selectedSenders.add(customSender)
            }
        }
        
        // Mettre à jour via le ViewModel
        viewModel.updateSelectedSenders(selectedSenders)
        
        val message = if (selectedSenders.isNotEmpty()) {
            "📱 Expéditeurs: ${selectedSenders.joinToString(", ")}"
        } else {
            "⚠️ Aucun expéditeur sélectionné"
        }
        showMessage(message)
    }
    
    private fun addCustomSender(senderName: String) {
        // Ajouter l'expéditeur personnalisé et mettre à jour la sélection
        updateSelectedSenders()
        showMessage("✅ Expéditeur ajouté: $senderName")
    }
    
    override fun observeStates() {
        viewModel.uiState.observe { uiState ->
            updateUI(uiState)
        }
    }
    
    private fun updateUI(uiState: SMSScannerUiState) {
        binding.apply {
            // Adapter les chips aux wallets préférés (3 exactement)
            val preferredWallets = uiState.selectedSenders
            if (preferredWallets.size >= 3) {
                // Mettre à jour le texte et l'état des chips
                chipOrange.text = preferredWallets[0]
                chipOrange.isChecked = true
                
                chipWave.text = preferredWallets[1]
                chipWave.isChecked = true
                
                chipWari.text = preferredWallets[2]
                chipWari.isChecked = true
                
                // Masquer le 4ème chip si présent
                chipFreeMoney.visibility = View.GONE
            } else {
                // Comportement par défaut si moins de 3 wallets
                chipOrange.isChecked = uiState.selectedSenders.contains("OrangeMoney")
                chipWave.isChecked = uiState.selectedSenders.contains("WAVE")
                chipWari.isChecked = uiState.selectedSenders.contains("Wari")
                chipFreeMoney.visibility = View.GONE
            }
            
            // Gérer l'état de scan
            if (uiState.isScanning) {
                // Scan en cours - afficher progression
                cardScanStatus.visibility = View.VISIBLE
                tvScanProgress.text = uiState.scanProgress
                progressScan.visibility = View.VISIBLE
                btnStartScan.text = "⏳ Analyse BATCH en cours..."
                btnStartScan.isEnabled = false
                
                // Masquer les résultats pendant le scan
                cardScanResults.visibility = View.GONE
                btnViewResults.visibility = View.GONE
            } else if (uiState.scanCompleted && uiState.scanResult != null) {
                // Scan terminé avec résultats
                cardScanStatus.visibility = View.GONE
                showRealScanResults(uiState.scanResult!!)
                btnStartScan.text = "🔄 Nouveau scan BATCH"
                btnStartScan.isEnabled = true
            } else {
                // État initial
                cardScanStatus.visibility = View.GONE
                cardScanResults.visibility = View.GONE
                btnViewResults.visibility = View.GONE
                btnStartScan.text = "▶ Démarrer le scan BATCH"
                btnStartScan.isEnabled = true
            }
        }
    }
    
    private fun showRealScanResults(result: ScanSMSResult) {
        binding.apply {
            // Afficher les résultats réels
            cardScanResults.visibility = View.VISIBLE
            btnViewResults.visibility = View.VISIBLE
            
            // Calculer les totaux réels
            val incomingTotal = result.parsedTransactions
                .filter { it.direction.name == "INCOMING" }
                .sumOf { it.amount }
            
            val outgoingTotal = result.parsedTransactions
                .filter { it.direction.name == "OUTGOING" }
                .sumOf { it.amount }
            
            tvResultIncoming.text = "🟢 Reçu: ${incomingTotal.toInt()} F CFA"
            tvResultOutgoing.text = "🔴 Envoyé: ${outgoingTotal.toInt()} F CFA"
        }
        
        // Afficher dialogue avec vraies données
        showRealDetailedResult(result)
    }
    
    private fun showRealDetailedResult(result: ScanSMSResult) {
        val incomingTotal = result.parsedTransactions
            .filter { it.direction.name == "INCOMING" }
            .sumOf { it.amount }
        
        val outgoingTotal = result.parsedTransactions
            .filter { it.direction.name == "OUTGOING" }
            .sumOf { it.amount }
        
        val balance = incomingTotal - outgoingTotal
        
        val message = buildString {
            appendLine("🎉 Scan SMS BATCH terminé avec succès !")
            appendLine()
            appendLine("📧 SMS analysés: ${result.totalSms}")
            appendLine("💰 Transactions trouvées: ${result.parsedTransactions.size}")
            appendLine("✅ Nouvelles transactions: ${result.newTransactions}")
            if (result.duplicates > 0) {
                appendLine("⚠️ Doublons ignorés: ${result.duplicates}")
            }
            appendLine()
            appendLine("💵 Total reçu: ${incomingTotal.toInt()} F CFA")
            appendLine("💸 Total envoyé: ${outgoingTotal.toInt()} F CFA")
            appendLine("📊 Solde net: ${if (balance >= 0) "+" else ""}${balance.toInt()} F CFA")
            
            if (result.parsedTransactions.isNotEmpty()) {
                appendLine()
                appendLine("📱 Services détectés:")
                result.parsedTransactions
                    .groupBy { it.serviceOrApp }
                    .forEach { (service, transactions) ->
                        appendLine("  • $service: ${transactions.size} transaction(s)")
                    }
            }
            
            appendLine()
            appendLine("🤖 Analyse réalisée par OpenAI en mode BATCH")
            appendLine("⚡ Temps de traitement réduit de 90% vs méthode individuelle")
        }
        
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("🎯 Résultat du scan")
            .setMessage(message)
            .setPositiveButton("📊 Voir dans l'accueil") { dialog, _ ->
                dialog.dismiss()
                viewModel.onScanResultAcknowledged()
                findNavController().navigate(R.id.navigation_home)
            }
            .setNegativeButton("🔄 Nouveau scan") { dialog, _ ->
                dialog.dismiss()
                viewModel.resetScan()
            }
            .setCancelable(false)
            .show()
    }
    
    // EasyPermissions callbacks
    override fun onPermissionsGranted(requestCode: Int, perms: MutableList<String>) {
        when (requestCode) {
            PermissionUtils.SMS_PERMISSION_REQUEST_CODE -> {
                showMessage("✅ Permissions SMS accordées ! Prêt à scanner.")
            }
        }
    }
    
    override fun onPermissionsDenied(requestCode: Int, perms: MutableList<String>) {
        when (requestCode) {
            PermissionUtils.SMS_PERMISSION_REQUEST_CODE -> {
                if (EasyPermissions.somePermissionPermanentlyDenied(this, perms)) {
                    AppSettingsDialog.Builder(this).build().show()
                } else {
                    showMessage("❌ Permission SMS requise pour scanner les messages")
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
