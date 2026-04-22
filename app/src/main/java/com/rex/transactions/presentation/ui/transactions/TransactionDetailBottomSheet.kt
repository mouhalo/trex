package com.rex.transactions.presentation.ui.transactions

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import android.os.Bundle
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rex.transactions.R
import com.rex.transactions.databinding.BottomSheetTransactionDetailBinding
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import dagger.hilt.android.AndroidEntryPoint
import java.text.DecimalFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Bottom sheet allowing the user to view and edit a transaction (all fields
 * except amount). Offers a delete action with confirmation.
 */
@AndroidEntryPoint
class TransactionDetailBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetTransactionDetailBinding? = null
    private val binding get() = _binding!!

    // Share the parent fragment's ViewModel so we see the same data & can
    // push updates/deletes back. activityViewModels() would create a
    // separate instance with no loaded transactions.
    private val viewModel: TransactionsViewModel by viewModels(
        ownerProducer = { requireParentFragment() }
    )

    private lateinit var original: Transaction
    private var editedDate: LocalDateTime = LocalDateTime.now()

    companion object {
        const val TAG = "TransactionDetailBottomSheet"
        private const val ARG_TRANSACTION_ID = "transaction_id"
        private const val NEW_SERVICE_SENTINEL = "Nouveau..."

        private val PRESET_SERVICES = listOf("WAVE", "OrangeMoney", "FreeMoney", "Wari")

        fun newInstance(transactionId: String) = TransactionDetailBottomSheet().apply {
            arguments = Bundle().apply { putString(ARG_TRANSACTION_ID, transactionId) }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetTransactionDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val id = arguments?.getString(ARG_TRANSACTION_ID) ?: run { dismiss(); return }
        val tx = viewModel.uiState.value.allTransactions.firstOrNull { it.id == id } ?: run {
            dismiss(); return
        }
        original = tx
        editedDate = tx.date

        bindTransaction(tx)
        setupServiceDropdown(tx.serviceOrApp)
        setupCategoryDropdown(tx.category)
        setupDateTimePickers()
        setupDirectionToggle(tx.direction)
        setupActions()
    }

    private fun bindTransaction(tx: Transaction) {
        val formatter = DecimalFormat("#,##0")
        val sign = if (tx.direction == TransactionDirection.OUTGOING) "-" else "+"
        binding.tvAmount.text = "$sign${formatter.format(tx.amount)} F CFA"

        binding.etRecipient.setText(tx.recipient)
        binding.etReference.setText(tx.reference)
        // Category is handled by setupCategoryDropdown() to support the
        // dropdown + "Nouveau..." flow, consistent with the Service field.
        binding.etDescription.setText(tx.description ?: "")

        updateDateTimeButtons()

        binding.tvMetaId.text = "ID: ${tx.id}"
        val confPct = (tx.confidence * 100).toInt()
        binding.tvMetaSource.text = "Source: ${tx.source.name} • Confiance: $confPct%"
        val raw = tx.rawText.takeIf { it.isNotBlank() } ?: "—"
        binding.tvMetaRaw.text = "Raw: $raw"
    }

    private fun setupServiceDropdown(currentService: String) {
        val items = PRESET_SERVICES + NEW_SERVICE_SENTINEL
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, items)
        binding.actvService.setAdapter(adapter)

        val matchesPreset = PRESET_SERVICES.any { it.equals(currentService, ignoreCase = true) }
        if (matchesPreset) {
            binding.actvService.setText(
                PRESET_SERVICES.first { it.equals(currentService, ignoreCase = true) },
                false
            )
            binding.tilServiceCustom.visibility = View.GONE
        } else {
            // Existing service not in preset list: default to "Nouveau..." with prefill
            binding.actvService.setText(NEW_SERVICE_SENTINEL, false)
            binding.tilServiceCustom.visibility = View.VISIBLE
            binding.etServiceCustom.setText(currentService)
        }

        binding.actvService.setOnItemClickListener { _, _, position, _ ->
            val selected = items[position]
            if (selected == NEW_SERVICE_SENTINEL) {
                binding.tilServiceCustom.visibility = View.VISIBLE
                binding.etServiceCustom.requestFocus()
            } else {
                binding.tilServiceCustom.visibility = View.GONE
                binding.etServiceCustom.setText("")
            }
        }
    }

    private fun setupCategoryDropdown(currentCategory: String?) {
        // Force uppercase entry in both the dropdown text field and the
        // "Nouveau..." free-entry field. Existing legacy categories loaded
        // from DB are also normalized to uppercase for display consistency.
        binding.actvCategory.filters = arrayOf(InputFilter.AllCaps())
        binding.etCategoryCustom.filters = arrayOf(InputFilter.AllCaps())

        // Build list from categories already used in the DB (normalized to
        // uppercase, distinct, sorted), plus a trailing "Nouveau..." item.
        val existing = viewModel.uiState.value.allTransactions
            .mapNotNull { it.category?.trim()?.uppercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

        val items = existing + NEW_SERVICE_SENTINEL
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, items)
        binding.actvCategory.setAdapter(adapter)

        val matchesExisting = currentCategory != null && existing.any {
            it.equals(currentCategory, ignoreCase = true)
        }
        when {
            currentCategory.isNullOrBlank() -> {
                binding.actvCategory.setText("", false)
                binding.tilCategoryCustom.visibility = View.GONE
            }
            matchesExisting -> {
                binding.actvCategory.setText(
                    existing.first { it.equals(currentCategory, ignoreCase = true) },
                    false
                )
                binding.tilCategoryCustom.visibility = View.GONE
            }
            else -> {
                // Category not in existing list: treat as "Nouveau..." with prefill
                binding.actvCategory.setText(NEW_SERVICE_SENTINEL, false)
                binding.tilCategoryCustom.visibility = View.VISIBLE
                binding.etCategoryCustom.setText(currentCategory)
            }
        }

        binding.actvCategory.setOnItemClickListener { _, _, position, _ ->
            val selected = items[position]
            if (selected == NEW_SERVICE_SENTINEL) {
                binding.tilCategoryCustom.visibility = View.VISIBLE
                binding.etCategoryCustom.requestFocus()
            } else {
                binding.tilCategoryCustom.visibility = View.GONE
                binding.etCategoryCustom.setText("")
            }
        }
    }

    private fun setupDateTimePickers() {
        binding.btnDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, y, m, d ->
                    editedDate = editedDate.withYear(y).withMonth(m + 1).withDayOfMonth(d)
                    updateDateTimeButtons()
                },
                editedDate.year, editedDate.monthValue - 1, editedDate.dayOfMonth
            ).show()
        }

        binding.btnTime.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, h, min ->
                    editedDate = editedDate.withHour(h).withMinute(min).withSecond(0).withNano(0)
                    updateDateTimeButtons()
                },
                editedDate.hour, editedDate.minute, true
            ).show()
        }
    }

    private fun updateDateTimeButtons() {
        binding.btnDate.text = editedDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        binding.btnTime.text = editedDate.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    private fun setupDirectionToggle(current: TransactionDirection) {
        val id = if (current == TransactionDirection.INCOMING) R.id.btn_direction_in else R.id.btn_direction_out
        binding.toggleDirection.check(id)
    }

    private fun setupActions() {
        binding.btnClose.setOnClickListener { dismiss() }

        binding.btnSave.setOnClickListener { onSave() }

        binding.btnDelete.setOnClickListener { confirmDelete() }
    }

    private fun onSave() {
        val service = resolveService() ?: run {
            binding.tilServiceCustom.error = "Nom de service requis"
            return
        }
        binding.tilServiceCustom.error = null

        val direction = when (binding.toggleDirection.checkedButtonId) {
            R.id.btn_direction_in -> TransactionDirection.INCOMING
            else -> TransactionDirection.OUTGOING
        }

        val updated = original.copy(
            serviceOrApp = service,
            date = editedDate,
            recipient = binding.etRecipient.text?.toString()?.trim().orEmpty().ifEmpty { "Unknown" },
            reference = binding.etReference.text?.toString()?.trim().orEmpty(),
            direction = direction,
            category = resolveCategory(),
            description = binding.etDescription.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        )

        viewModel.updateTransaction(updated)
        dismiss()
    }

    private fun resolveCategory(): String? {
        val dropdownValue = binding.actvCategory.text?.toString()?.trim().orEmpty()
        val effective = if (dropdownValue == NEW_SERVICE_SENTINEL || binding.tilCategoryCustom.visibility == View.VISIBLE) {
            binding.etCategoryCustom.text?.toString()?.trim().orEmpty()
        } else {
            dropdownValue
        }
        // Always persist categories in uppercase so filtering/dedup is stable
        // regardless of any legacy mixed-case values.
        return effective.uppercase().takeIf { it.isNotEmpty() }
    }

    private fun resolveService(): String? {
        val dropdownValue = binding.actvService.text?.toString()?.trim().orEmpty()
        return if (dropdownValue == NEW_SERVICE_SENTINEL || binding.tilServiceCustom.visibility == View.VISIBLE) {
            binding.etServiceCustom.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            dropdownValue.takeIf { it.isNotEmpty() }
        }
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Supprimer la transaction ?")
            .setMessage("Cette action est irréversible.")
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Supprimer") { _, _ ->
                viewModel.deleteTransaction(original.id)
                dismiss()
            }
            .show()
    }

    override fun onDismiss(dialog: DialogInterface) {
        // Clear the detail id in the VM so tapping the same row again reopens
        // the sheet (StateFlow wouldn't emit without a value change).
        viewModel.dismissDetail()
        super.onDismiss(dialog)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
