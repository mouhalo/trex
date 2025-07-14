package com.rex.transactions.presentation.ui.home.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rex.transactions.R
import com.rex.transactions.databinding.ItemRecentTransactionBinding
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import java.time.format.DateTimeFormatter

/**
 * Adapter for recent transactions in Home screen
 */
class RecentTransactionsAdapter(
    private val onTransactionClick: (Transaction) -> Unit
) : ListAdapter<Transaction, RecentTransactionsAdapter.TransactionViewHolder>(DiffCallback) {
    
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val binding = ItemRecentTransactionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TransactionViewHolder(binding)
    }
    
    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
    
    inner class TransactionViewHolder(
        private val binding: ItemRecentTransactionBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        
        fun bind(transaction: Transaction) {
            binding.apply {
                // Service name and recipient
                tvServiceName.text = transaction.serviceOrApp
                tvRecipient.text = transaction.recipient
                
                // Amount with sign and color
                val amountText = when (transaction.direction) {
                    TransactionDirection.INCOMING -> "+${transaction.amount}"
                    TransactionDirection.OUTGOING -> "-${transaction.amount}"
                }
                tvAmount.text = "$amountText FCFA"
                
                // Set color based on direction
                val colorRes = when (transaction.direction) {
                    TransactionDirection.INCOMING -> R.color.green_500
                    TransactionDirection.OUTGOING -> R.color.red_500
                }
                tvAmount.setTextColor(itemView.context.getColor(colorRes))
                
                // Date
                val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                tvDate.text = transaction.date.format(formatter)
                
                // Reference (if available)
                if (transaction.reference.isNotEmpty()) {
                    tvReference.text = "Réf: ${transaction.reference}"
                    tvReference.visibility = ViewGroup.VISIBLE
                } else {
                    tvReference.visibility = ViewGroup.GONE
                }
                
                // Confidence indicator (if from OCR)
                val confidenceText = "${(transaction.confidence * 100).toInt()}%"
                tvConfidence.text = confidenceText
                
                // Set confidence color
                val confidenceColor = when {
                    transaction.confidence >= 0.9 -> R.color.green_500
                    transaction.confidence >= 0.7 -> R.color.orange_500
                    else -> R.color.red_500
                }
                tvConfidence.setTextColor(itemView.context.getColor(confidenceColor))
                
                // Click listener
                root.setOnClickListener {
                    onTransactionClick(transaction)
                }
            }
        }
    }
    
    companion object DiffCallback : DiffUtil.ItemCallback<Transaction>() {
        override fun areItemsTheSame(oldItem: Transaction, newItem: Transaction): Boolean {
            return oldItem.id == newItem.id
        }
        
        override fun areContentsTheSame(oldItem: Transaction, newItem: Transaction): Boolean {
            return oldItem == newItem
        }
    }
}
