package com.example.data.repository

import com.example.data.local.ProductAliasEntity
import com.example.data.local.ReceiptDao
import com.example.data.local.ReceiptEntity
import com.example.data.local.ReceiptItemEntity
import com.example.data.local.ShoppingListItemEntity
import com.example.data.model.ProductSummary
import com.example.data.model.ReceiptWithItems
import com.example.data.model.ShoppingListEntry
import com.example.data.util.Normalization
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class DraftReceiptItemInput(
    val rawText: String,
    val friendlyName: String,
    val priceCents: Long
)

class ReceiptRepository(private val receiptDao: ReceiptDao) {

    val receiptsFlow: Flow<List<ReceiptWithItems>> = receiptDao.observeReceiptsWithItems()

    val allAliasesFlow: Flow<List<ProductAliasEntity>> = receiptDao.observeAllAliases()

    val productCatalogFlow: Flow<List<ProductSummary>> =
        receiptDao.observeItemHistoryOrderedByRecency().map { rows ->
            val grouped = linkedMapOf<String, MutableList<com.example.data.model.ReceiptItemHistoryRow>>()
            for (row in rows) {
                if (row.productKey.isBlank()) continue
                grouped.getOrPut(row.productKey) { mutableListOf() }.add(row)
            }
            grouped.map { (productKey, history) ->
                val latest = history.first()
                ProductSummary(
                    productKey = productKey,
                    friendlyName = latest.friendlyName,
                    latestPriceCents = latest.priceCents,
                    lastStoreName = latest.storeName,
                    lastPurchaseDateMillis = latest.purchaseDateMillis,
                    purchaseCount = history.size
                )
            }.sortedBy { it.friendlyName.lowercase() }
        }

    val shoppingListEntriesFlow: Flow<List<ShoppingListEntry>> = combine(
        receiptDao.observeShoppingListItems(),
        productCatalogFlow
    ) { listItems, catalog ->
        val catalogByKey = catalog.associateBy { it.productKey }
        listItems.map { item ->
            val latestProduct = catalogByKey[item.productKey]
            ShoppingListEntry(
                id = item.id,
                productKey = item.productKey,
                displayName = latestProduct?.friendlyName ?: item.displayName,
                quantity = item.quantity,
                isChecked = item.isChecked,
                unitPriceCents = latestProduct?.latestPriceCents ?: 0L,
                hasLatestPrice = latestProduct != null,
                lastStoreName = latestProduct?.lastStoreName,
                lastPurchaseDateMillis = latestProduct?.lastPurchaseDateMillis
            )
        }
    }

    fun observeReceipt(receiptId: Long): Flow<ReceiptWithItems?> {
        return receiptDao.observeReceiptWithItems(receiptId)
    }

    suspend fun getAliasesForStore(storeName: String): Map<String, String> {
        val normalizedStore = Normalization.normalizeStoreName(storeName)
        if (normalizedStore.isBlank()) return emptyMap()
        return receiptDao.getAliasesForStore(normalizedStore)
            .associate { it.normalizedRawText to it.friendlyName }
    }

    suspend fun saveReceipt(
        storeName: String,
        purchaseDateMillis: Long,
        totalAmountCents: Long,
        items: List<DraftReceiptItemInput>
    ): Long {
        val trimmedStore = storeName.trim().ifBlank { "Unknown Store" }
        val normalizedStore = Normalization.normalizeStoreName(trimmedStore)
        val now = System.currentTimeMillis()
        val receipt = ReceiptEntity(
            storeName = trimmedStore,
            normalizedStoreName = normalizedStore,
            purchaseDateMillis = purchaseDateMillis,
            totalAmountCents = totalAmountCents,
            createdAtMillis = now
        )
        val itemEntities = items.mapIndexedNotNull { index, item ->
            val cleanRaw = item.rawText.trim().ifBlank { item.friendlyName.trim() }
            val cleanFriendly = item.friendlyName.trim().ifBlank { cleanRaw }
            if (cleanFriendly.isBlank()) return@mapIndexedNotNull null
            ReceiptItemEntity(
                receiptId = 0L,
                rawText = cleanRaw,
                normalizedRawText = Normalization.normalizeRawItemText(cleanRaw),
                friendlyName = cleanFriendly,
                productKey = Normalization.normalizeProductKey(cleanFriendly),
                priceCents = item.priceCents,
                lineOrder = index
            )
        }
        val aliases = if (normalizedStore.isNotBlank()) {
            itemEntities.mapNotNull { entity ->
                val normRaw = entity.normalizedRawText
                val friendly = entity.friendlyName.trim()
                if (normRaw.isNotBlank() &&
                    friendly.isNotBlank() &&
                    !friendly.equals(entity.rawText.trim(), ignoreCase = true)
                ) {
                    ProductAliasEntity(
                        normalizedStoreName = normalizedStore,
                        normalizedRawText = normRaw,
                        friendlyName = friendly,
                        updatedAtMillis = now
                    )
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }
        return receiptDao.saveReceiptAndAliases(receipt, itemEntities, aliases)
    }

    suspend fun updateReceiptMetadata(
        receipt: ReceiptEntity,
        storeName: String,
        purchaseDateMillis: Long,
        totalAmountCents: Long
    ) {
        val trimmedStore = storeName.trim().ifBlank { "Unknown Store" }
        receiptDao.updateReceipt(
            receipt.copy(
                storeName = trimmedStore,
                normalizedStoreName = Normalization.normalizeStoreName(trimmedStore),
                purchaseDateMillis = purchaseDateMillis,
                totalAmountCents = totalAmountCents
            )
        )
    }

    suspend fun updateReceiptItem(
        item: ReceiptItemEntity,
        storeName: String,
        newFriendlyName: String,
        newPriceCents: Long
    ) {
        val cleanFriendly = newFriendlyName.trim().ifBlank { item.rawText }
        val updatedItem = item.copy(
            friendlyName = cleanFriendly,
            productKey = Normalization.normalizeProductKey(cleanFriendly),
            priceCents = newPriceCents
        )
        receiptDao.updateReceiptItem(updatedItem)

        val normalizedStore = Normalization.normalizeStoreName(storeName)
        if (normalizedStore.isNotBlank() &&
            item.normalizedRawText.isNotBlank() &&
            !cleanFriendly.equals(item.rawText.trim(), ignoreCase = true)
        ) {
            receiptDao.upsertAlias(
                ProductAliasEntity(
                    normalizedStoreName = normalizedStore,
                    normalizedRawText = item.normalizedRawText,
                    friendlyName = cleanFriendly,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun addItemToReceipt(
        receiptId: Long,
        storeName: String,
        rawText: String,
        friendlyName: String,
        priceCents: Long,
        lineOrder: Int
    ) {
        val cleanRaw = rawText.trim().ifBlank { friendlyName.trim() }
        val cleanFriendly = friendlyName.trim().ifBlank { cleanRaw }
        if (cleanFriendly.isBlank()) return
        val entity = ReceiptItemEntity(
            receiptId = receiptId,
            rawText = cleanRaw,
            normalizedRawText = Normalization.normalizeRawItemText(cleanRaw),
            friendlyName = cleanFriendly,
            productKey = Normalization.normalizeProductKey(cleanFriendly),
            priceCents = priceCents,
            lineOrder = lineOrder
        )
        receiptDao.insertReceiptItems(listOf(entity))

        val normalizedStore = Normalization.normalizeStoreName(storeName)
        if (normalizedStore.isNotBlank() &&
            entity.normalizedRawText.isNotBlank() &&
            !cleanFriendly.equals(cleanRaw, ignoreCase = true)
        ) {
            receiptDao.upsertAlias(
                ProductAliasEntity(
                    normalizedStoreName = normalizedStore,
                    normalizedRawText = entity.normalizedRawText,
                    friendlyName = cleanFriendly,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteReceiptItem(itemId: Long) {
        receiptDao.deleteReceiptItemById(itemId)
    }

    suspend fun deleteReceipt(receiptId: Long) {
        receiptDao.deleteReceiptById(receiptId)
    }

    suspend fun addProductToShoppingList(product: ProductSummary) {
        val existing = receiptDao.getShoppingListItemByProductKey(product.productKey)
        if (existing != null) {
            receiptDao.updateShoppingListItem(
                existing.copy(
                    displayName = product.friendlyName,
                    quantity = existing.quantity + 1,
                    isChecked = false
                )
            )
        } else {
            receiptDao.insertShoppingListItem(
                ShoppingListItemEntity(
                    productKey = product.productKey,
                    displayName = product.friendlyName,
                    quantity = 1,
                    isChecked = false
                )
            )
        }
    }

    suspend fun toggleShoppingListItem(id: Long, isChecked: Boolean) {
        val existing = receiptDao.getShoppingListItemById(id) ?: return
        receiptDao.updateShoppingListItem(existing.copy(isChecked = isChecked))
    }

    suspend fun updateShoppingListQuantity(id: Long, newQuantity: Int) {
        if (newQuantity <= 0) {
            receiptDao.deleteShoppingListItemById(id)
        } else {
            val existing = receiptDao.getShoppingListItemById(id) ?: return
            receiptDao.updateShoppingListItem(existing.copy(quantity = newQuantity))
        }
    }

    suspend fun removeShoppingListItem(id: Long) {
        receiptDao.deleteShoppingListItemById(id)
    }

    suspend fun clearCheckedShoppingListItems() {
        receiptDao.clearCheckedShoppingListItems()
    }

    suspend fun clearAllShoppingListItems() {
        receiptDao.clearAllShoppingListItems()
    }
}
