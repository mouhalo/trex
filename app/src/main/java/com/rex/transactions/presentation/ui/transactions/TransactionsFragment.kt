package com.rex.transactions.presentation.ui.transactions

import android.app.DatePickerDialog
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import android.widget.Toast
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rex.transactions.R
import com.rex.transactions.databinding.FragmentTransactionsBinding
import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.presentation.common.BaseFragment
import com.rex.transactions.presentation.ui.transactions.adapter.TransactionsAdapter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import java.time.LocalDate
import java.util.Calendar

/**
 * Transactions Fragment - Display and filter all transactions
 */
@AndroidEntryPoint
class TransactionsFragment : BaseFragment<FragmentTransactionsBinding, TransactionsViewModel>() {
    
    override val viewModel: TransactionsViewModel by viewModels()
    
    private var _binding: FragmentTransactionsBinding? = null
    override val binding get() = _binding!!
    
    private lateinit var transactionsAdapter: TransactionsAdapter
    private var searchJob: Job? = null
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionsBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun setupUI() {
        setupRecyclerView()
        setupSearchBar()
        setupFilters()
        setupClickListeners()
    }
    
    private fun setupRecyclerView() {
        transactionsAdapter = TransactionsAdapter { transaction ->
            viewModel.onTransactionClicked(transaction)
        }
        
        binding.rvTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = transactionsAdapter
            // setHasFixedSize(true) would break wrap_content inside the
            // NestedScrollView — the RV wouldn't re-measure when the list
            // grows, clipping extra items out of view.
            setHasFixedSize(false)
            isNestedScrollingEnabled = false
        }
    }
    
    private fun setupSearchBar() {
        binding.etSearch.doAfterTextChanged { text ->
            searchJob?.cancel()
            searchJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(300) // Wait 300ms before searching
                viewModel.onSearchQueryChanged(text?.toString() ?: "")
            }
        }
    }
    
    private fun setupFilters() {
        // Period filters
        binding.chipGroupPeriod.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                when (checkedIds.first()) {
                    R.id.chip_all -> viewModel.onPeriodFilterChanged(PeriodFilter.ALL)
                    R.id.chip_today -> viewModel.onPeriodFilterChanged(PeriodFilter.TODAY)
                    R.id.chip_this_week -> viewModel.onPeriodFilterChanged(PeriodFilter.THIS_WEEK)
                    R.id.chip_custom -> viewModel.onPeriodFilterChanged(PeriodFilter.CUSTOM)
                }
            }
        }

        // Type filter chips
        binding.chipGroupType.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                when (checkedIds.first()) {
                    R.id.chip_all_types -> viewModel.onTypeFilterChanged(TypeFilter.ALL)
                    R.id.chip_entries -> viewModel.onTypeFilterChanged(TypeFilter.ENTREE)
                    R.id.chip_exits -> viewModel.onTypeFilterChanged(TypeFilter.SORTIE)
                }
            }
        }

        // Service + Catégorie dropdown triggers
        binding.chipServiceFilter.setOnClickListener {
            viewModel.onServiceDropdownClicked()
        }
        binding.chipCategoryFilter.setOnClickListener {
            viewModel.onCategoryDropdownClicked()
        }
    }
    
    private fun setupClickListeners() {
        binding.apply {
            tvSort.setOnClickListener {
                viewModel.onSortMenuClicked()
            }
            
            fabPrint.setOnClickListener {
                viewModel.onPrintClicked()
            }
        }
    }
    
    override fun observeStates() {
        viewModel.uiState.observe { uiState ->
            updateUI(uiState)
        }
    }
    
    private fun updateUI(uiState: TransactionsUiState) {
        binding.apply {
            // Handle loading state
            if (uiState.isLoading) {
                loadingContainer.visibility = View.VISIBLE
                rvTransactions.visibility = View.GONE
                emptyContainer.visibility = View.GONE
            } else {
                loadingContainer.visibility = View.GONE
                
                if (uiState.filteredTransactions.isEmpty()) {
                    // Show empty state
                    rvTransactions.visibility = View.GONE
                    emptyContainer.visibility = View.VISIBLE
                } else {
                    // Show transactions
                    rvTransactions.visibility = View.VISIBLE
                    emptyContainer.visibility = View.GONE
                    transactionsAdapter.submitList(uiState.filteredTransactions)
                }
            }
            
            // Update totals
            val decimalFormat = java.text.DecimalFormat("#,##0")
            tvTotalEntrees.text = "+${decimalFormat.format(uiState.totalEntrees.toInt())}"
            tvTotalSorties.text = "-${decimalFormat.format(uiState.totalSorties.toInt())}"
            
            // Calculate and update balance
            val balance = uiState.totalEntrees - uiState.totalSorties
            tvBalance.text = decimalFormat.format(balance.toInt())
            
            // Update balance text color based on value
            tvBalance.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    when {
                        balance > 0 -> R.color.green
                        balance < 0 -> R.color.red
                        else -> R.color.white
                    }
                )
            )
            
            // Show/hide totals based on loading state with animation
            if (!uiState.isLoading && totalsContainer.visibility == View.GONE) {
                // Animate totals container
                totalsContainer.visibility = View.VISIBLE
                totalsContainer.alpha = 0f
                totalsContainer.animate()
                    .alpha(1f)
                    .setDuration(300)
                    .start()
                
                // Animate balance card
                balanceCard.visibility = View.VISIBLE
                balanceCard.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(400)
                    .setStartDelay(150)
                    .start()
            } else if (uiState.isLoading) {
                totalsContainer.visibility = View.GONE
                balanceCard.visibility = View.GONE
            }
            
            // Update transaction count
            tvTransactionCount.text = "${uiState.filteredTransactions.size} trouvées"
            
            // Update type filter counts
            chipAllTypes.text = "Toutes (${uiState.allCount})"
            chipEntries.text = "Entrées (${uiState.entreeCount})"
            chipExits.text = "Sorties (${uiState.sortieCount})"
            
            // Handle dialogs and menus
            if (uiState.showDatePicker) {
                showDateRangePicker()
            }
            
            if (uiState.showServiceDropdown) {
                showServiceDropdown(uiState.availableServices)
            }

            if (uiState.showCategoryDropdown) {
                showCategoryDropdown(uiState.availableCategories)
            }

            if (uiState.showSortMenu) {
                showSortMenu()
            }
            
            if (uiState.showPrintDialog) {
                showPrintDialog()
            }

            // Show transaction detail bottom sheet when an id is set.
            // Guard against reopening if already visible.
            if (uiState.detailTransactionId != null &&
                childFragmentManager.findFragmentByTag(TransactionDetailBottomSheet.TAG) == null
            ) {
                TransactionDetailBottomSheet
                    .newInstance(uiState.detailTransactionId)
                    .show(childFragmentManager, TransactionDetailBottomSheet.TAG)
            }

            uiState.errorMessage?.let { msg ->
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                viewModel.dismissErrorMessage()
            }
        }
    }
    
    private fun showDateRangePicker() {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        
        // Start date picker
        DatePickerDialog(requireContext(), { _, startYear, startMonth, startDay ->
            val startDate = LocalDate.of(startYear, startMonth + 1, startDay)
            
            // End date picker
            DatePickerDialog(requireContext(), { _, endYear, endMonth, endDay ->
                val endDate = LocalDate.of(endYear, endMonth + 1, endDay)
                viewModel.onDateRangeSelected(startDate, endDate)
            }, year, month, day).apply {
                datePicker.minDate = calendar.apply {
                    set(startYear, startMonth, startDay)
                }.timeInMillis
                setTitle("Date de fin")
                show()
            }
        }, year, month, day).apply {
            setTitle("Date de début")
            show()
        }
    }
    
    private fun showServiceDropdown(services: List<String>) {
        val popupMenu = PopupMenu(requireContext(), binding.chipServiceFilter)

        popupMenu.menu.add("Tous").setOnMenuItemClickListener {
            viewModel.onServiceFilterChanged(null)
            binding.tvServiceLabel.text = "Service"
            true
        }

        services.forEach { service ->
            popupMenu.menu.add(service).setOnMenuItemClickListener {
                viewModel.onServiceFilterChanged(service)
                binding.tvServiceLabel.text = service
                true
            }
        }

        popupMenu.setOnDismissListener {
            viewModel.dismissServiceDropdown()
        }
        popupMenu.show()
    }

    private fun showCategoryDropdown(categories: List<String>) {
        val popupMenu = PopupMenu(requireContext(), binding.chipCategoryFilter)

        popupMenu.menu.add("Toutes").setOnMenuItemClickListener {
            viewModel.onCategoryFilterChanged(null)
            binding.tvCategoryLabel.text = "Catégorie"
            true
        }
        popupMenu.menu.add("N/A (sans catégorie)").setOnMenuItemClickListener {
            viewModel.onCategoryFilterChanged(com.rex.transactions.presentation.ui.transactions.UNCATEGORIZED_SENTINEL)
            binding.tvCategoryLabel.text = "N/A"
            true
        }
        categories.forEach { category ->
            popupMenu.menu.add(category).setOnMenuItemClickListener {
                viewModel.onCategoryFilterChanged(category)
                binding.tvCategoryLabel.text = category
                true
            }
        }

        popupMenu.setOnDismissListener {
            viewModel.dismissCategoryDropdown()
        }
        popupMenu.show()
    }

    private fun showSortMenu() {
        val popupMenu = PopupMenu(requireContext(), binding.tvSort)
        
        popupMenu.menu.add("Date").setOnMenuItemClickListener {
            viewModel.onSortOptionChanged(SortOption.DATE)
            true
        }
        
        popupMenu.menu.add("Montant").setOnMenuItemClickListener {
            viewModel.onSortOptionChanged(SortOption.AMOUNT)
            true
        }
        
        popupMenu.menu.add("Service").setOnMenuItemClickListener {
            viewModel.onSortOptionChanged(SortOption.SERVICE)
            true
        }
        
        popupMenu.setOnDismissListener {
            viewModel.dismissSortMenu()
        }
        
        popupMenu.show()
    }
    
    private fun showPrintDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Imprimer les transactions")
            .setMessage("La fonctionnalité d'impression sera disponible prochainement.")
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
                viewModel.dismissPrintDialog()
            }
            .show()
    }
    
    override fun handleLoadingState(isLoading: Boolean) {
        // Loading is now handled in updateUI
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}