package com.rex.transactions.presentation.ui.transactions.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rex.transactions.R
import com.rex.transactions.databinding.ItemTransactionBinding
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import java.text.DecimalFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Adapter for displaying transactions in a RecyclerView
 */
class TransactionsAdapter(
    private val onTransactionClick: (Transaction) -> Unit
) : ListAdapter<Transaction, TransactionsAdapter.TransactionViewHolder>(TransactionDiffCallback()) {
    
    private val decimalFormat = DecimalFormat("#,##0")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)
    
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val binding = ItemTransactionBinding.inflate(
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
        private val binding: ItemTransactionBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        
        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onTransactionClick(getItem(position))
                }
            }
        }
        
        fun bind(transaction: Transaction) {
            with(binding) {
                // Service icon and color
                val (icon, color) = getServiceIconAndColor(transaction.serviceOrApp)
                tvServiceIcon.text = icon
                tvServiceIcon.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(root.context, color)
                )
                
                // Service name
                tvServiceName.text = transaction.serviceOrApp
                
                // Transaction type badge (tinted pill, matches premium palette)
                val ctx = root.context
                if (transaction.direction == TransactionDirection.INCOMING) {
                    tvTransactionType.text = "ENTRÉE"
                    tvTransactionType.setTextColor(ContextCompat.getColor(ctx, R.color.premium_secondary))
                    tvTransactionType.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.premium_green_badge_bg)
                    )
                    tvAmount.text = "+${decimalFormat.format(transaction.amount.toInt())}"
                    tvAmount.setTextColor(ContextCompat.getColor(ctx, R.color.premium_secondary))
                } else {
                    tvTransactionType.text = "SORTIE"
                    tvTransactionType.setTextColor(ContextCompat.getColor(ctx, R.color.premium_tertiary))
                    tvTransactionType.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.premium_red_badge_bg)
                    )
                    tvAmount.text = "-${decimalFormat.format(transaction.amount.toInt())}"
                    tvAmount.setTextColor(ContextCompat.getColor(ctx, R.color.premium_tertiary))
                }

                // Recipient
                val recipientPrefix = if (transaction.direction == TransactionDirection.INCOMING) "De: " else "Vers: "
                tvRecipient.text = "$recipientPrefix${transaction.recipient}"

                // Reference: just the transaction ID (no source suffix)
                tvReference.text = "Réf: ${transaction.reference}"

                // Category badge: category if set, otherwise "N/A" in muted color
                val category = transaction.category?.trim()?.takeIf { it.isNotEmpty() }
                tvSource.text = category ?: "N/A"
                tvSource.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (category != null) R.color.premium_on_surface else R.color.premium_outline
                    )
                )
                
                // Date
                tvDate.text = transaction.date.format(dateTimeFormatter)
            }
        }
        
        private fun getServiceIconAndColor(service: String): Pair<String, Int> {
            return when (service.lowercase()) {
                "orange money", "orangemoney" -> "OM" to R.color.orange
                "wave" -> "W" to R.color.wave_blue
                "wari" -> "W" to R.color.wari_green
                "free money", "freemoney" -> "FM" to R.color.free_money_red
                "joni joni", "jonijoni" -> "JJ" to R.color.joni_joni_purple
                else -> service.take(2).uppercase() to R.color.gray
            }
        }
    }
    
    private class TransactionDiffCallback : DiffUtil.ItemCallback<Transaction>() {
        override fun areItemsTheSame(oldItem: Transaction, newItem: Transaction): Boolean {
            return oldItem.id == newItem.id
        }
        
        override fun areContentsTheSame(oldItem: Transaction, newItem: Transaction): Boolean {
            return oldItem == newItem
        }
    }
}