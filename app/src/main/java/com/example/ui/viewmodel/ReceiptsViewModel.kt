package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ReceiptEntity
import com.example.data.local.ReceiptItemEntity
import com.example.data.model.ProductSummary
import com.example.data.model.ReceiptWithItems
import com.example.data.repository.ReceiptRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReceiptsViewModel(
    private val repository: ReceiptRepository
) : ViewModel() {

    val receipts: StateFlow<List<ReceiptWithItems>> = repository.receiptsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val productSearchFlow = MutableStateFlow("")
    val productSearchQuery: StateFlow<String> = productSearchFlow

    val products: StateFlow<List<ProductSummary>> = combine(
        repository.productCatalogFlow,
        productSearchFlow
    ) { allProducts, query ->
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            allProducts
        } else {
            allProducts.filter {
                it.friendlyName.contains(trimmed, ignoreCase = true) ||
                    it.lastStoreName.contains(trimmed, ignoreCase = true)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun observeReceipt(receiptId: Long): Flow<ReceiptWithItems?> {
        return repository.observeReceipt(receiptId)
    }

    fun updateProductSearch(query: String) {
        productSearchFlow.value = query
    }

    fun updateReceiptMetadata(
        receipt: ReceiptEntity,
        storeName: String,
        purchaseDateMillis: Long,
        totalAmountCents: Long
    ) {
        viewModelScope.launch {
            repository.updateReceiptMetadata(receipt, storeName, purchaseDateMillis, totalAmountCents)
        }
    }

    fun updateReceiptItem(
        item: ReceiptItemEntity,
        storeName: String,
        newFriendlyName: String,
        newPriceCents: Long
    ) {
        viewModelScope.launch {
            repository.updateReceiptItem(item, storeName, newFriendlyName, newPriceCents)
        }
    }

    fun addItemToReceipt(
        receiptId: Long,
        storeName: String,
        rawText: String,
        friendlyName: String,
        priceCents: Long,
        lineOrder: Int
    ) {
        viewModelScope.launch {
            repository.addItemToReceipt(
                receiptId = receiptId,
                storeName = storeName,
                rawText = rawText,
                friendlyName = friendlyName,
                priceCents = priceCents,
                lineOrder = lineOrder
            )
        }
    }

    fun deleteReceiptItem(itemId: Long) {
        viewModelScope.launch {
            repository.deleteReceiptItem(itemId)
        }
    }

    fun deleteReceipt(receiptId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteReceipt(receiptId)
            onDeleted()
        }
    }

    fun addProductToShoppingList(product: ProductSummary) {
        viewModelScope.launch {
            repository.addProductToShoppingList(product)
        }
    }
}
