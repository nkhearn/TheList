package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "receipts")
data class ReceiptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeName: String,
    val normalizedStoreName: String,
    val purchaseDateMillis: Long,
    val totalAmountCents: Long,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "receipt_items",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receiptId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["receiptId"]),
        Index(value = ["productKey"])
    ]
)
data class ReceiptItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiptId: Long,
    val rawText: String,
    val normalizedRawText: String,
    val friendlyName: String,
    val productKey: String,
    val priceCents: Long,
    val lineOrder: Int
)

@Entity(
    tableName = "product_aliases",
    primaryKeys = ["normalizedStoreName", "normalizedRawText"]
)
data class ProductAliasEntity(
    val normalizedStoreName: String,
    val normalizedRawText: String,
    val friendlyName: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "shopping_list_items",
    indices = [Index(value = ["productKey"], unique = true)]
)
data class ShoppingListItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productKey: String,
    val displayName: String,
    val quantity: Int = 1,
    val isChecked: Boolean = false,
    val addedAtMillis: Long = System.currentTimeMillis()
)
