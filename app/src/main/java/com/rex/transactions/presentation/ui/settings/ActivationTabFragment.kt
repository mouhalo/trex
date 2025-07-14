package com.rex.transactions.presentation.ui.settings

import android.os.Bundle
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.rex.transactions.databinding.FragmentActivationTabBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ActivationTabFragment : Fragment() {
    
    private var _binding: FragmentActivationTabBinding? = null
    private val binding get() = _binding!!
    
    private val settingsViewModel: SettingsViewModel by activityViewModels()
    private lateinit var activationAdapter: ActivationHistoryAdapter
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentActivationTabBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupUI()
        observeViewModel()
    }
    
    private fun setupUI() {
        // Limiter le champ à 7 caractères alphanumériques en majuscules
        binding.editTextCode.filters = arrayOf(
            InputFilter.AllCaps(),
            InputFilter.LengthFilter(7),
            InputFilter { source, _, _, _, _, _ ->
                source.toString().filter { it.isLetterOrDigit() }
            }
        )
        
        // Setup RecyclerView pour l'historique
        activationAdapter = ActivationHistoryAdapter()
        binding.recyclerViewHistory.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = activationAdapter
        }
        
        // Bouton Activer
        binding.buttonActivate.setOnClickListener {
            val code = binding.editTextCode.text.toString()
            settingsViewModel.activateCode(code)
            binding.editTextCode.text?.clear()
        }
    }
    
    private fun observeViewModel() {
        settingsViewModel.activationHistory.observe(viewLifecycleOwner) { history ->
            activationAdapter.submitList(history)
            
            // Afficher/masquer le message "Aucun historique"
            if (history.isEmpty()) {
                binding.textViewNoHistory.visibility = View.VISIBLE
                binding.recyclerViewHistory.visibility = View.GONE
            } else {
                binding.textViewNoHistory.visibility = View.GONE
                binding.recyclerViewHistory.visibility = View.VISIBLE
            }
        }
        
        settingsViewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
            binding.buttonActivate.isEnabled = !isLoading
        }
        
        settingsViewModel.parameters.observe(viewLifecycleOwner) { params ->
            // Afficher le statut actuel
            if (params.activation.isDemo) {
                binding.textViewCurrentStatus.text = "📍 Mode Démo - 30 SMS maximum"
                binding.textViewCurrentStatus.setTextColor(requireContext().getColor(android.R.color.holo_orange_dark))
            } else {
                val status = if (settingsViewModel.isInDemoMode()) "Expiré" else "Actif"
                binding.textViewCurrentStatus.text = "📍 Statut: $status jusqu'en ${params.activation.expirationDate}"
                binding.textViewCurrentStatus.setTextColor(
                    requireContext().getColor(
                        if (status == "Actif") android.R.color.holo_green_dark 
                        else android.R.color.holo_red_dark
                    )
                )
            }
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
