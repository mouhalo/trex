package com.rex.transactions.presentation.ui.transactions

import com.rex.transactions.domain.entities.Transaction
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionSource
import com.rex.transactions.domain.repository.TransactionRepository
import com.rex.transactions.presentation.common.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * ViewModel for Transactions Screen
 */
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository
) : BaseViewModel() {
    
    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()
    
    private val _searchQuery = MutableStateFlow("")
    private val _periodFilter = MutableStateFlow(PeriodFilter.TODAY) // Changed from ALL to TODAY
    private val _typeFilter = MutableStateFlow(TypeFilter.ALL)
    private val _serviceFilter = MutableStateFlow<String?>(null)
    private val _sortOption = MutableStateFlow(SortOption.DATE)
    private val _sortOrder = MutableStateFlow(SortOrder.DESC)
    
    // Combine filters into a single flow
    private val filtersFlow = combine(
        _searchQuery,
        _periodFilter,
        _typeFilter,
        _serviceFilter,
        _sortOption
    ) { searchQuery, periodFilter, typeFilter, serviceFilter, sortOption ->
        FilterCriteria(searchQuery, periodFilter, typeFilter, serviceFilter, sortOption)
    }
    
    init {
        loadTransactions()
        setupFiltersAndSearch()
    }
    
    private fun setupFiltersAndSearch() {
        launchWithErrorHandling(loading = false) {
            // Combine filters with transactions and sort order
            combine(
                transactionRepository.getAllTransactions(),
                filtersFlow,
                _sortOrder
            ) { transactions, filters, sortOrder ->
                
                // Apply filters
                var filteredTransactions = transactions
                
                // Search filter
                if (filters.searchQuery.isNotEmpty()) {
                    filteredTransactions = filteredTransactions.filter { transaction ->
                        transaction.recipient.contains(filters.searchQuery, ignoreCase = true) ||
                        transaction.reference.contains(filters.searchQuery, ignoreCase = true) ||
                        transaction.amount.toString().contains(filters.searchQuery)
                    }
                }
                
                // Period filter
                filteredTransactions = when (filters.periodFilter) {
                    PeriodFilter.ALL -> filteredTransactions
                    PeriodFilter.TODAY -> filteredTransactions.filter { 
                        it.date.toLocalDate() == LocalDate.now()
                    }
                    PeriodFilter.SEVEN_DAYS -> filteredTransactions.filter {
                        it.date.toLocalDate().isAfter(LocalDate.now().minusDays(7))
                    }
                    PeriodFilter.THIRTY_DAYS -> filteredTransactions.filter {
                        it.date.toLocalDate().isAfter(LocalDate.now().minusDays(30))
                    }
                    PeriodFilter.CUSTOM -> filteredTransactions // Will be handled by date range
                }
                
                // Type filter
                filteredTransactions = when (filters.typeFilter) {
                    TypeFilter.ALL -> filteredTransactions
                    TypeFilter.ENTREE -> filteredTransactions.filter { it.direction == TransactionDirection.INCOMING }
                    TypeFilter.SORTIE -> filteredTransactions.filter { it.direction == TransactionDirection.OUTGOING }
                }
                
                // Service filter
                if (filters.serviceFilter != null) {
                    filteredTransactions = filteredTransactions.filter { 
                        it.serviceOrApp == filters.serviceFilter 
                    }
                }
                
                // Sort transactions
                filteredTransactions = when (filters.sortOption) {
                    SortOption.DATE -> {
                        if (sortOrder == SortOrder.DESC) {
                            filteredTransactions.sortedByDescending { it.date }
                        } else {
                            filteredTransactions.sortedBy { it.date }
                        }
                    }
                    SortOption.AMOUNT -> {
                        if (sortOrder == SortOrder.DESC) {
                            filteredTransactions.sortedByDescending { it.amount }
                        } else {
                            filteredTransactions.sortedBy { it.amount }
                        }
                    }
                    SortOption.SERVICE -> {
                        if (sortOrder == SortOrder.DESC) {
                            filteredTransactions.sortedByDescending { it.serviceOrApp }
                        } else {
                            filteredTransactions.sortedBy { it.serviceOrApp }
                        }
                    }
                }
                
                // Count by type
                val allCount = transactions.size
                val entreeCount = transactions.count { it.direction == TransactionDirection.INCOMING }
                val sortieCount = transactions.count { it.direction == TransactionDirection.OUTGOING }
                
                // Calculate totals for filtered transactions
                val totalEntrees = filteredTransactions
                    .filter { it.direction == TransactionDirection.INCOMING }
                    .sumOf { it.amount }
                val totalSorties = filteredTransactions
                    .filter { it.direction == TransactionDirection.OUTGOING }
                    .sumOf { it.amount }
                
                // Get unique services
                val services = transactions.map { it.serviceOrApp }.distinct().sorted()
                
                TransactionsUiState(
                    allTransactions = transactions,
                    filteredTransactions = filteredTransactions,
                    searchQuery = filters.searchQuery,
                    periodFilter = filters.periodFilter,
                    typeFilter = filters.typeFilter,
                    serviceFilter = filters.serviceFilter,
                    sortOption = filters.sortOption,
                    sortOrder = sortOrder,
                    allCount = allCount,
                    entreeCount = entreeCount,
                    sortieCount = sortieCount,
                    totalEntrees = totalEntrees,
                    totalSorties = totalSorties,
                    availableServices = services,
                    isLoading = false
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }
    
    fun loadTransactions() {
        launchWithErrorHandling {
            // Data loading is handled by the combine flow
        }
    }
    
    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }
    
    fun onPeriodFilterChanged(filter: PeriodFilter) {
        // Show loading state briefly when changing filters
        _uiState.value = _uiState.value.copy(isLoading = true)
        
        _periodFilter.value = filter
        if (filter == PeriodFilter.CUSTOM) {
            _uiState.value = _uiState.value.copy(showDatePicker = true)
        }
        
        // Remove loading state after a brief delay
        viewModelScope.launch {
            kotlinx.coroutines.delay(300) // Brief loading animation
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }
    
    fun onTypeFilterChanged(filter: TypeFilter) {
        // Show loading state briefly when changing filters
        _uiState.value = _uiState.value.copy(isLoading = true)
        
        _typeFilter.value = filter
        
        // Remove loading state after a brief delay
        viewModelScope.launch {
            kotlinx.coroutines.delay(300) // Brief loading animation
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }
    
    fun onServiceFilterChanged(service: String?) {
        // Show loading state briefly when changing filters
        _uiState.value = _uiState.value.copy(isLoading = true)
        
        _serviceFilter.value = service
        
        // Remove loading state after a brief delay
        viewModelScope.launch {
            kotlinx.coroutines.delay(300) // Brief loading animation
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }
    
    fun onSortOptionChanged(option: SortOption) {
        if (_sortOption.value == option) {
            // Toggle sort order if same option selected
            _sortOrder.value = if (_sortOrder.value == SortOrder.ASC) SortOrder.DESC else SortOrder.ASC
        } else {
            _sortOption.value = option
            _sortOrder.value = SortOrder.DESC // Default to descending
        }
    }
    
    fun onDateRangeSelected(startDate: LocalDate, endDate: LocalDate) {
        _uiState.value = _uiState.value.copy(
            customStartDate = startDate,
            customEndDate = endDate,
            showDatePicker = false
        )
        // Apply custom date filter
        launchWithErrorHandling(loading = false) {
            val filteredTransactions = _uiState.value.allTransactions.filter { transaction ->
                val transactionDate = transaction.date.toLocalDate()
                transactionDate in startDate..endDate
            }
            _uiState.value = _uiState.value.copy(
                filteredTransactions = filteredTransactions
            )
        }
    }
    
    fun dismissDatePicker() {
        _uiState.value = _uiState.value.copy(showDatePicker = false)
    }
    
    fun onPrintClicked() {
        // TODO: Implement print functionality
        _uiState.value = _uiState.value.copy(showPrintDialog = true)
    }
    
    fun dismissPrintDialog() {
        _uiState.value = _uiState.value.copy(showPrintDialog = false)
    }
    
    fun onTransactionClicked(transaction: Transaction) {
        // TODO: Navigate to transaction detail or show detail dialog
    }
    
    fun onServiceDropdownClicked() {
        _uiState.value = _uiState.value.copy(showServiceDropdown = true)
    }
    
    fun dismissServiceDropdown() {
        _uiState.value = _uiState.value.copy(showServiceDropdown = false)
    }
    
    fun onSortMenuClicked() {
        _uiState.value = _uiState.value.copy(showSortMenu = true)
    }
    
    fun dismissSortMenu() {
        _uiState.value = _uiState.value.copy(showSortMenu = false)
    }
}

/**
 * Data class to hold filter criteria
 */
private data class FilterCriteria(
    val searchQuery: String,
    val periodFilter: PeriodFilter,
    val typeFilter: TypeFilter,
    val serviceFilter: String?,
    val sortOption: SortOption
)

/**
 * UI State for Transactions Screen
 */
data class TransactionsUiState(
    val allTransactions: List<Transaction> = emptyList(),
    val filteredTransactions: List<Transaction> = emptyList(),
    val searchQuery: String = "",
    val periodFilter: PeriodFilter = PeriodFilter.TODAY,
    val typeFilter: TypeFilter = TypeFilter.ALL,
    val serviceFilter: String? = null,
    val sortOption: SortOption = SortOption.DATE,
    val sortOrder: SortOrder = SortOrder.DESC,
    val allCount: Int = 0,
    val entreeCount: Int = 0,
    val sortieCount: Int = 0,
    val totalEntrees: Double = 0.0,
    val totalSorties: Double = 0.0,
    val availableServices: List<String> = emptyList(),
    val isLoading: Boolean = true,
    val showDatePicker: Boolean = false,
    val showPrintDialog: Boolean = false,
    val showServiceDropdown: Boolean = false,
    val showSortMenu: Boolean = false,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null
)

enum class PeriodFilter {
    ALL, TODAY, SEVEN_DAYS, THIRTY_DAYS, CUSTOM
}

enum class TypeFilter {
    ALL, ENTREE, SORTIE
}

enum class SortOption {
    DATE, AMOUNT, SERVICE
}

enum class SortOrder {
    ASC, DESC
}