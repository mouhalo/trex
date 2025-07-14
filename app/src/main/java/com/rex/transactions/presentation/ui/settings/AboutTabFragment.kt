package com.rex.transactions.presentation.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.rex.transactions.databinding.FragmentAboutTabBinding

class AboutTabFragment : Fragment() {
    
    private var _binding: FragmentAboutTabBinding? = null
    private val binding get() = _binding!!
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAboutTabBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupUI()
    }
    
    private fun setupUI() {
        // Titre et version
        binding.textViewAppName.text = "R_X - Registre des Transactions"
        binding.textViewVersion.text = "Version 1.0.0"
        
        // Description de l'application
        binding.textViewDescription.text = """
            📱 À propos de R_X
            
            R_X est une application innovante conçue pour révolutionner la gestion des transactions financières mobiles au Sénégal et en Afrique de l'Ouest.
            
            🎯 Notre Mission
            Simplifier et automatiser le suivi des transactions financières pour les PME et les particuliers, en offrant une solution complète de capture, d'analyse et de gestion des paiements mobiles.
            
            ✨ Fonctionnalités Clés
            • Capture automatique d'écran avec défilement intelligent
            • Analyse OCR avancée des transactions via IA
            • Scan et extraction automatique des SMS bancaires
            • Tableau de bord avec statistiques détaillées
            • Export des données en JSON et CSV
            • Filtrage avancé multi-critères
            • Interface moderne Material Design
            
            💼 Avantages pour les PME
            • Gain de temps considérable (jusqu'à 90%)
            • Élimination des erreurs de saisie manuelle
            • Suivi en temps réel de la trésorerie
            • Rapports financiers automatisés
            • Conformité comptable facilitée
            • Détection des anomalies et fraudes
            
            👤 Avantages pour les Particuliers
            • Contrôle total sur vos dépenses
            • Historique complet des transactions
            • Analyse de vos habitudes financières
            • Budgétisation simplifiée
            • Sécurité et confidentialité garanties
            • Interface intuitive et facile d'utilisation
            
            🔐 Sécurité et Confidentialité
            Toutes vos données sont stockées localement sur votre appareil. Aucune information n'est partagée sans votre consentement explicite.
            
            🚀 Innovation Technologique
            R_X utilise l'intelligence artificielle de pointe pour analyser et extraire automatiquement les informations de vos transactions, vous faisant gagner un temps précieux.
            
            Développé avec ❤️ par IceLab Software
            © 2025 IceLab Software. Tous droits réservés.
        """.trimIndent()
        
        // Email de contact cliquable
        binding.textViewContact.text = "✉️ Contact: info@icelabsoft.com"
        binding.textViewContact.setOnClickListener {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:info@icelabsoft.com")
                putExtra(Intent.EXTRA_SUBJECT, "R_X - Demande d'information")
            }
            if (intent.resolveActivity(requireActivity().packageManager) != null) {
                startActivity(intent)
            }
        }
        
        // Site web cliquable
        binding.textViewWebsite.text = "🌐 Site web: https://icelabsoft.com"
        binding.textViewWebsite.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://icelabsoft.com"))
            if (intent.resolveActivity(requireActivity().packageManager) != null) {
                startActivity(intent)
            }
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
