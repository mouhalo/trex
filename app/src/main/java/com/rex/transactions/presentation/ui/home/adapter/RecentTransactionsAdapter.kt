package com.rex.transactions.presentation.ui.home.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rex.transactions.R
import com.rex.transactions.databinding.ItemRecentTransactionBinding
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import java.text.DecimalFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Adapter for recent transactions in Home screen.
 * Mirrors the TransactionsAdapter styling for visual consistency (premium
 * palette, circle avatar, type + category badges).
 */
class RecentTransactionsAdapter(
    private val onTransactionClick: (Transaction) -> Unit
) : ListAdapter<Transaction, RecentTransactionsAdapter.TransactionViewHolder>(DiffCallback) {

    private val decimalFormat = DecimalFormat("#,##0")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val binding = ItemRecentTransactionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TransactionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TransactionViewHolder(
        private val binding: ItemRecentTransactionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onTransactionClick(getItem(position))
                }
            }
        }

        fun bind(transaction: Transaction) = with(binding) {
            val ctx = root.context

            // Service avatar (letter + color)
            val (icon, color) = getServiceIconAndColor(transaction.serviceOrApp)
            tvServiceIcon.text = icon
            tvServiceIcon.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(ctx, color)
            )

            tvServiceName.text = transaction.serviceOrApp

            // Amount + type badge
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

            // Reference
            tvReference.text = if (transaction.reference.isNotEmpty()) {
                "Réf: ${transaction.reference}"
            } else {
                ""
            }

            // Date
            tvDate.text = transaction.date.format(dateTimeFormatter)

            // Category badge (reuses the existing tv_confidence slot: N/A if none).
            val category = transaction.category?.trim()?.takeIf { it.isNotEmpty() }
            tvConfidence.text = category ?: "N/A"
            tvConfidence.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (category != null) R.color.premium_on_surface else R.color.premium_outline
                )
            )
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

    companion object DiffCallback : DiffUtil.ItemCallback<Transaction>() {
        override fun areItemsTheSame(oldItem: Transaction, newItem: Transaction): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Transaction, newItem: Transaction): Boolean =
            oldItem == newItem
    }
}
