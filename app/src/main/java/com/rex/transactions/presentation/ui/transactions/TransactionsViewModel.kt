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
    private val _categoryFilter = MutableStateFlow<String?>(null)
    private val _sortOption = MutableStateFlow(SortOption.DATE)
    private val _sortOrder = MutableStateFlow(SortOrder.DESC)

    // Combine filters into a single flow. Grouped via Pair to stay within
    // kotlinx.coroutines `combine` 5-arg ceiling.
    private val filtersFlow = combine(
        _searchQuery,
        _periodFilter,
        _typeFilter,
        combine(_serviceFilter, _categoryFilter) { s, c -> s to c },
        _sortOption
    ) { searchQuery, periodFilter, typeFilter, (serviceFilter, categoryFilter), sortOption ->
        FilterCriteria(searchQuery, periodFilter, typeFilter, serviceFilter, categoryFilter, sortOption)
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

                // Staged pipeline so every filter & derived value honors the
                // currently-active state of every OTHER filter. Each stage
                // feeds counts/dropdown content to the UI BEFORE the filter
                // at that stage is applied, so users see what each choice
                // would yield given the other active filters.

                // Stage 1: search
                val afterSearch = if (filters.searchQuery.isNotEmpty()) {
                    transactions.filter { transaction ->
                        transaction.recipient.contains(filters.searchQuery, ignoreCase = true) ||
                        transaction.reference.contains(filters.searchQuery, ignoreCase = true) ||
                        transaction.amount.toString().contains(filters.searchQuery)
                    }
                } else transactions

                // Stage 2: period
                val afterPeriod = when (filters.periodFilter) {
                    PeriodFilter.ALL -> afterSearch
                    PeriodFilter.TODAY -> afterSearch.filter { it.date.toLocalDate() == LocalDate.now() }
                    PeriodFilter.THIS_WEEK -> afterSearch.filter {
                        !it.date.toLocalDate().isBefore(LocalDate.now().minusDays(6))
                    }
                    PeriodFilter.CUSTOM -> afterSearch // handled by date range
                }

                // Services available in the current (search+period) scope.
                // Service filter hasn't been applied yet -> dropdown reflects
                // what's pickable given the other active filters.
                val services = afterPeriod.map { it.serviceOrApp }.distinct().sorted()

                // Stage 3: service
                val afterService = if (filters.serviceFilter != null) {
                    afterPeriod.filter { it.serviceOrApp == filters.serviceFilter }
                } else afterPeriod

                // Categories available in the current (search+period+service) scope.
                val categories = afterService
                    .mapNotNull { it.category?.trim()?.uppercase() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .sorted()

                // Stage 4: category
                val afterCategory = when (val cf = filters.categoryFilter) {
                    null -> afterService
                    UNCATEGORIZED_SENTINEL -> afterService.filter { it.category.isNullOrBlank() }
                    else -> afterService.filter { it.category?.trim()?.uppercase() == cf }
                }

                // Type counts from the (search+period+service+category) scope.
                // Each radio thus shows how many transactions would appear if
                // that type were selected, given all other active filters.
                val allCount = afterCategory.size
                val entreeCount = afterCategory.count { it.direction == TransactionDirection.INCOMING }
                val sortieCount = afterCategory.count { it.direction == TransactionDirection.OUTGOING }

                // Stage 5: type
                val afterType = when (filters.typeFilter) {
                    TypeFilter.ALL -> afterCategory
                    TypeFilter.ENTREE -> afterCategory.filter { it.direction == TransactionDirection.INCOMING }
                    TypeFilter.SORTIE -> afterCategory.filter { it.direction == TransactionDirection.OUTGOING }
                }

                // Stage 6: sort
                val filteredTransactions = when (filters.sortOption) {
                    SortOption.DATE ->
                        if (sortOrder == SortOrder.DESC) afterType.sortedByDescending { it.date }
                        else afterType.sortedBy { it.date }
                    SortOption.AMOUNT ->
                        if (sortOrder == SortOrder.DESC) afterType.sortedByDescending { it.amount }
                        else afterType.sortedBy { it.amount }
                    SortOption.SERVICE ->
                        if (sortOrder == SortOrder.DESC) afterType.sortedByDescending { it.serviceOrApp }
                        else afterType.sortedBy { it.serviceOrApp }
                }

                // Totals reflect the fully-filtered view the user sees.
                val totalEntrees = filteredTransactions
                    .filter { it.direction == TransactionDirection.INCOMING }
                    .sumOf { it.amount }
                val totalSorties = filteredTransactions
                    .filter { it.direction == TransactionDirection.OUTGOING }
                    .sumOf { it.amount }
                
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
                    availableCategories = categories,
                    categoryFilter = filters.categoryFilter,
                    isLoading = false
                )
            }.collect { newState ->
                // Preserve transient UI state (dialogs, detail sheet, errors)
                // that aren't driven by the data flow.
                val current = _uiState.value
                _uiState.value = newState.copy(
                    showDatePicker = current.showDatePicker,
                    showPrintDialog = current.showPrintDialog,
                    showServiceDropdown = current.showServiceDropdown,
                    showCategoryDropdown = current.showCategoryDropdown,
                    showSortMenu = current.showSortMenu,
                    customStartDate = current.customStartDate,
                    customEndDate = current.customEndDate,
                    detailTransactionId = current.detailTransactionId,
                    errorMessage = current.errorMessage
                )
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
    
    fun onCategoryFilterChanged(category: String?) {
        _uiState.value = _uiState.value.copy(isLoading = true)
        _categoryFilter.value = category
        viewModelScope.launch {
            kotlinx.coroutines.delay(300)
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }

    fun onCategoryDropdownClicked() {
        _uiState.value = _uiState.value.copy(showCategoryDropdown = true)
    }

    fun dismissCategoryDropdown() {
        _uiState.value = _uiState.value.copy(showCategoryDropdown = false)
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
        _uiState.value = _uiState.value.copy(detailTransactionId = transaction.id)
    }

    fun dismissDetail() {
        _uiState.value = _uiState.value.copy(detailTransactionId = null)
    }

    fun updateTransaction(updated: Transaction) {
        viewModelScope.launch {
            val result = transactionRepository.updateTransaction(updated)
            result.fold(
                onSuccess = { _uiState.value = _uiState.value.copy(detailTransactionId = null) },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = error.message ?: "Échec de la sauvegarde"
                    )
                }
            )
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            val result = transactionRepository.deleteTransaction(id)
            result.fold(
                onSuccess = { _uiState.value = _uiState.value.copy(detailTransactionId = null) },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = error.message ?: "Échec de la suppression"
                    )
                }
            )
        }
    }

    fun dismissErrorMessage() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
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
    val categoryFilter: String?,
    val sortOption: SortOption
)

/** Value used in [_categoryFilter] to represent "no category" transactions. */
const val UNCATEGORIZED_SENTINEL: String = "__UNCATEGORIZED__"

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
    val categoryFilter: String? = null,
    val sortOption: SortOption = SortOption.DATE,
    val sortOrder: SortOrder = SortOrder.DESC,
    val allCount: Int = 0,
    val entreeCount: Int = 0,
    val sortieCount: Int = 0,
    val totalEntrees: Double = 0.0,
    val totalSorties: Double = 0.0,
    val availableServices: List<String> = emptyList(),
    val availableCategories: List<String> = emptyList(),
    val isLoading: Boolean = true,
    val showDatePicker: Boolean = false,
    val showPrintDialog: Boolean = false,
    val showServiceDropdown: Boolean = false,
    val showCategoryDropdown: Boolean = false,
    val showSortMenu: Boolean = false,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    val detailTransactionId: String? = null,
    val errorMessage: String? = null
)

enum class PeriodFilter {
    ALL, TODAY, THIS_WEEK, CUSTOM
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