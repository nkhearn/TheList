package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object ShoppingListRoute

@Serializable
data object ReceiptsRoute

@Serializable
data object ProductsRoute

@Serializable
data object ScanReceiptRoute

@Serializable
data class ReceiptDetailRoute(val receiptId: Long)
