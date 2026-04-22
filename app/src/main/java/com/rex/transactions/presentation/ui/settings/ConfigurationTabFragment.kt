package com.rex.transactions.presentation.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.rex.transactions.databinding.FragmentConfigurationTabBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ConfigurationTabFragment : Fragment() {
    
    private var _binding: FragmentConfigurationTabBinding? = null
    private val binding get() = _binding!!
    
    private val settingsViewModel: SettingsViewModel by activityViewModels()
    
    // Déclaration du lanceur d'activité pour sélectionner la base de données
    private val importDbLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            settingsViewModel.importDatabase(
                uri = uri,
                onSuccess = { newSize ->
                    android.app.AlertDialog.Builder(requireContext())
                        .setTitle("Félicitations")
                        .setMessage("La base de données a été chargée avec succès !\n\nNouvelle taille : $newSize\n\nPour que les changements prennent effet proprement, l'application va être redémarrée.")
                        .setPositiveButton("Redémarrer") { _, _ ->
                            requireActivity().finishAffinity()
                            System.exit(0)
                        }
                        .setCancelable(false)
                        .show()
                },
                onError = { error ->
                    android.widget.Toast.makeText(requireContext(), "Erreur : $error", android.widget.Toast.LENGTH_LONG).show()
                }
            )
        }
    }
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentConfigurationTabBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupUI()
        observeViewModel()
    }
    
    private fun setupUI() {
        // Bouton Valider
        binding.buttonValidate.setOnClickListener {
            // Récupérer les valeurs
            val wallet1 = binding.editTextWallet1.text.toString()
            val wallet2 = binding.editTextWallet2.text.toString()
            val wallet3 = binding.editTextWallet3.text.toString()

            // Mettre à jour dans le ViewModel
            settingsViewModel.updateWallet1(wallet1)
            settingsViewModel.updateWallet2(wallet2)
            settingsViewModel.updateWallet3(wallet3)

            // Capture limits (valides si parsables, sinon on garde les valeurs courantes)
            val maxPages = binding.editTextMaxPages.text?.toString()?.toIntOrNull()
            val maxEmpty = binding.editTextMaxEmpty.text?.toString()?.toIntOrNull()
            if (maxPages != null && maxEmpty != null) {
                settingsViewModel.updateCaptureLimits(maxPages, maxEmpty)
            }

            // Sauvegarder
            settingsViewModel.saveConfiguration()
        }
        
        // Radio buttons pour le nombre de SMS
        binding.radioGroupSmsLimit.setOnCheckedChangeListener { _, checkedId ->
            val limit = when (checkedId) {
                binding.radioButton30.id -> 30
                binding.radioButton300.id -> 300
                binding.radioButton600.id -> 600
                binding.radioButtonAll.id -> 2700
                else -> 30
            }
            settingsViewModel.updateScanLimit(limit)
        }
        
        // Actions stockage
        binding.buttonResetDb.setOnClickListener {
            // Afficher une boîte de dialogue de confirmation avant
            android.app.AlertDialog.Builder(requireContext())
                .setTitle("Réinitialiser la base")
                .setMessage("Êtes-vous sûr de vouloir supprimer toutes les transactions extraites ? Cette action est irréversible.")
                .setPositiveButton("Oui") { _, _ -> 
                    settingsViewModel.resetDatabase(
                        onSuccess = {
                            // Afficher une boîte de dialogue de confirmation APRÈS succès
                            android.app.AlertDialog.Builder(requireContext())
                                .setTitle("Félicitations")
                                .setMessage("La base de données a été réinitialisée avec succès !")
                                .setPositiveButton("OK", null)
                                .show()
                        },
                        onError = { error ->
                            android.widget.Toast.makeText(requireContext(), "Erreur : $error", android.widget.Toast.LENGTH_LONG).show()
                        }
                    ) 
                }
                .setNegativeButton("Annuler", null)
                .show()
        }
        
        binding.buttonMoveDb.setOnClickListener {
            // Afficher une boîte de dialogue de confirmation
            android.app.AlertDialog.Builder(requireContext())
                .setTitle("Sauvegarde Base")
                .setMessage("Voulez-vous copier la base de données vers le dossier Téléchargements (Downloads) ?")
                .setPositiveButton("Oui") { _, _ -> 
                    settingsViewModel.exportDatabase(
                        onSuccess = { path ->
                            android.app.AlertDialog.Builder(requireContext())
                                .setTitle("Base exportée")
                                .setMessage("La base de données a été sauvegardée avec succès.\n\nVous la trouverez dans :\n$path")
                                .setPositiveButton("OK", null)
                                .show()
                        },
                        onError = { error ->
                            android.app.AlertDialog.Builder(requireContext())
                                .setTitle("Erreur de sauvegarde")
                                .setMessage("Impossible de sauvegarder : $error")
                                .setPositiveButton("OK", null)
                                .show()
                        }
                    ) 
                }
                .setNegativeButton("Annuler", null)
                .show()
        }
        
        binding.buttonImportDb.setOnClickListener {
            // Avertir l'utilisateur avant d'écraser la base
            android.app.AlertDialog.Builder(requireContext())
                .setTitle("Importer une sauvegarde")
                .setMessage("La restauration remplacera toutes vos transactions actuelles et effacera l'historique.\n\nContinuer ?")
                .setPositiveButton("Oui") { _, _ -> 
                    // Lance le sélecteur de fichier (MIME générique pour attraper les .db)
                    importDbLauncher.launch("*/*") 
                }
                .setNegativeButton("Annuler", null)
                .show()
        }
    }
    
    private fun observeViewModel() {
        // Observer les wallets
        settingsViewModel.tempWallet1.observe(viewLifecycleOwner) { wallet ->
            if (binding.editTextWallet1.text.toString() != wallet) {
                binding.editTextWallet1.setText(wallet)
            }
        }
        
        settingsViewModel.tempWallet2.observe(viewLifecycleOwner) { wallet ->
            if (binding.editTextWallet2.text.toString() != wallet) {
                binding.editTextWallet2.setText(wallet)
            }
        }
        
        settingsViewModel.tempWallet3.observe(viewLifecycleOwner) { wallet ->
            if (binding.editTextWallet3.text.toString() != wallet) {
                binding.editTextWallet3.setText(wallet)
            }
        }
        
        // Observer la limite de scan
        settingsViewModel.tempScanLimit.observe(viewLifecycleOwner) { limit ->
            val radioButtonId = when (limit) {
                30 -> binding.radioButton30.id
                300 -> binding.radioButton300.id
                600 -> binding.radioButton600.id
                2700 -> binding.radioButtonAll.id
                else -> binding.radioButton30.id
            }
            binding.radioGroupSmsLimit.check(radioButtonId)
        }

        // Observer les limites de capture Wave
        settingsViewModel.tempCaptureMaxPages.observe(viewLifecycleOwner) { value ->
            if (binding.editTextMaxPages.text?.toString() != value.toString()) {
                binding.editTextMaxPages.setText(value.toString())
            }
        }
        settingsViewModel.tempCaptureMaxEmpty.observe(viewLifecycleOwner) { value ->
            if (binding.editTextMaxEmpty.text?.toString() != value.toString()) {
                binding.editTextMaxEmpty.setText(value.toString())
            }
        }
        
        // Observer l'état de verrouillage
        settingsViewModel.isConfigurationLocked.observe(viewLifecycleOwner) { isLocked ->
            if (isLocked) {
                // Désactiver tous les champs en mode démo
                binding.apply {
                    editTextWallet1.isEnabled = false
                    editTextWallet2.isEnabled = false
                    editTextWallet3.isEnabled = false
                    radioButton30.isEnabled = false
                    radioButton300.isEnabled = false
                    radioButton600.isEnabled = false
                    radioButtonAll.isEnabled = false
                    buttonValidate.isEnabled = false
                    
                    textViewLockMessage.visibility = View.VISIBLE
                    textViewLockMessage.text = "🔒 Configuration verrouillée en mode démo\nActivez l'application pour débloquer cette fonctionnalité"
                }
            } else {
                // Activer tous les champs
                binding.apply {
                    editTextWallet1.isEnabled = true
                    editTextWallet2.isEnabled = true
                    editTextWallet3.isEnabled = true
                    radioButton30.isEnabled = true
                    radioButton300.isEnabled = true
                    radioButton600.isEnabled = true
                    radioButtonAll.isEnabled = true
                    buttonValidate.isEnabled = true
                    
                    textViewLockMessage.visibility = View.GONE
                }
            }
        }
        
        // Observer le chargement
        settingsViewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
            binding.buttonValidate.isEnabled = !isLoading && !settingsViewModel.isInDemoMode()
            binding.buttonResetDb.isEnabled = !isLoading && !settingsViewModel.isInDemoMode()
            binding.buttonMoveDb.isEnabled = !isLoading && !settingsViewModel.isInDemoMode()
            binding.buttonImportDb.isEnabled = !isLoading && !settingsViewModel.isInDemoMode()
        }
        
        // Observer la taille de la base
        settingsViewModel.dbSize.observe(viewLifecycleOwner) { size ->
            binding.textViewDbSize.text = "Taille : $size"
        }
        
        // Calcul initial
        settingsViewModel.calculateDbSize()
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
