package com.example.data.model

import androidx.room.Embedded
import androidx.room.Relation
import com.example.data.local.ReceiptEntity
import com.example.data.local.ReceiptItemEntity

data class ReceiptWithItems(
    @Embedded val receipt: ReceiptEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "receiptId"
    )
    val items: List<ReceiptItemEntity>
)

data class ReceiptItemHistoryRow(
    val productKey: String,
    val friendlyName: String,
    val priceCents: Long,
    val storeName: String,
    val purchaseDateMillis: Long,
    val rawText: String
)

data class ProductSummary(
    val productKey: String,
    val friendlyName: String,
    val latestPriceCents: Long,
    val lastStoreName: String,
    val lastPurchaseDateMillis: Long,
    val purchaseCount: Int
)

data class ShoppingListEntry(
    val id: Long,
    val productKey: String,
    val displayName: String,
    val quantity: Int,
    val isChecked: Boolean,
    val unitPriceCents: Long,
    val hasLatestPrice: Boolean,
    val lastStoreName: String?,
    val lastPurchaseDateMillis: Long?
) {
    val lineTotalCents: Long
        get() = unitPriceCents * quantity
}
