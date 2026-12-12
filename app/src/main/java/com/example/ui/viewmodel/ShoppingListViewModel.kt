package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ProductSummary
import com.example.data.model.ShoppingListEntry
import com.example.data.repository.ReceiptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ShoppingListUiState(
    val entries: List<ShoppingListEntry> = emptyList(),
    val availableProducts: List<ProductSummary> = emptyList(),
    val searchQuery: String = "",
    val totalEstimatedCents: Long = 0L,
    val remainingEstimatedCents: Long = 0L,
    val checkedEstimatedCents: Long = 0L,
    val totalItemCount: Int = 0,
    val checkedItemCount: Int = 0,
    val isLoading: Boolean = true
) {
    val filteredProducts: List<ProductSummary>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return availableProducts
            return availableProducts.filter {
                it.friendlyName.contains(q, ignoreCase = true) ||
                    it.lastStoreName.contains(q, ignoreCase = true)
            }
        }
}

class ShoppingListViewModel(
    private val repository: ReceiptRepository
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")

    val uiState: StateFlow<ShoppingListUiState> = combine(
        repository.shoppingListEntriesFlow,
        repository.productCatalogFlow,
        searchQueryFlow
    ) { entries, products, query ->
        val totalCents = entries.sumOf { it.lineTotalCents }
        val checkedCents = entries.filter { it.isChecked }.sumOf { it.lineTotalCents }
        val remainingCents = totalCents - checkedCents
        ShoppingListUiState(
            entries = entries,
            availableProducts = products,
            searchQuery = query,
            totalEstimatedCents = totalCents,
            remainingEstimatedCents = remainingCents,
            checkedEstimatedCents = checkedCents,
            totalItemCount = entries.sumOf { it.quantity },
            checkedItemCount = entries.filter { it.isChecked }.sumOf { it.quantity },
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ShoppingListUiState()
    )

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun addProduct(product: ProductSummary) {
        viewModelScope.launch {
            repository.addProductToShoppingList(product)
        }
    }

    fun toggleChecked(entry: ShoppingListEntry) {
        viewModelScope.launch {
            repository.toggleShoppingListItem(entry.id, !entry.isChecked)
        }
    }

    fun incrementQuantity(entry: ShoppingListEntry) {
        viewModelScope.launch {
            repository.updateShoppingListQuantity(entry.id, entry.quantity + 1)
        }
    }

    fun decrementQuantity(entry: ShoppingListEntry) {
        viewModelScope.launch {
            repository.updateShoppingListQuantity(entry.id, entry.quantity - 1)
        }
    }

    fun removeEntry(entry: ShoppingListEntry) {
        viewModelScope.launch {
            repository.removeShoppingListItem(entry.id)
        }
    }

    fun clearChecked() {
        viewModelScope.launch {
            repository.clearCheckedShoppingListItems()
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repository.clearAllShoppingListItems()
        }
    }
}
