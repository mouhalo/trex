package com.rex.transactions.presentation.ui.settings

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rex.transactions.data.models.ActivationType
import com.rex.transactions.databinding.ItemActivationHistoryBinding

class ActivationHistoryAdapter : 
    ListAdapter<ActivationType, ActivationHistoryAdapter.ViewHolder>(ActivationDiffCallback()) {
    
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemActivationHistoryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }
    
    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
    
    inner class ViewHolder(
        private val binding: ItemActivationHistoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        
        fun bind(activation: ActivationType) {
            binding.apply {
                textViewDateTime.text = activation.dateTime
                textViewCode.text = activation.code
                textViewStatus.text = activation.status
                
                // Couleur selon le statut
                val color = if (activation.status == "Actif") {
                    itemView.context.getColor(android.R.color.holo_green_dark)
                } else {
                    itemView.context.getColor(android.R.color.holo_red_dark)
                }
                textViewStatus.setTextColor(color)
                
                // Date d'expiration
                textViewExpiration.text = "Expire: ${activation.expirationDate}"
            }
        }
    }
    
    class ActivationDiffCallback : DiffUtil.ItemCallback<ActivationType>() {
        override fun areItemsTheSame(oldItem: ActivationType, newItem: ActivationType): Boolean {
            return oldItem.code == newItem.code && oldItem.dateTime == newItem.dateTime
        }
        
        override fun areContentsTheSame(oldItem: ActivationType, newItem: ActivationType): Boolean {
            return oldItem == newItem
        }
    }
}
