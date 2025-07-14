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
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
