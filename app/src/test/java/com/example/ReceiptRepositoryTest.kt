package com.example

import com.example.data.local.ProductAliasEntity
import com.example.data.local.ReceiptDao
import com.example.data.local.ReceiptEntity
import com.example.data.local.ReceiptItemEntity
import com.example.data.local.ShoppingListItemEntity
import com.example.data.model.ReceiptItemHistoryRow
import com.example.data.model.ReceiptWithItems
import com.example.data.repository.DraftReceiptItemInput
import com.example.data.repository.ReceiptRepository
import com.example.data.util.Normalization
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class ReceiptRepositoryTest {

    private lateinit var repository: ReceiptRepository

    @Before
    fun setUp() {
        repository = ReceiptRepository(FakeReceiptDao())
    }

    @Test
    fun `saves per-store friendly aliases and uses latest receipt price in shopping list`() = runBlocking {
        // Older receipt from Fresh Mart
        repository.saveReceipt(
            storeName = "Fresh Mart",
            purchaseDateMillis = 1_700_000_000_000L,
            totalAmountCents = 648L,
            items = listOf(
                DraftReceiptItemInput(
                    rawText = "ORG BNN 4011",
                    friendlyName = "Organic Bananas",
                    priceCents = 199L
                ),
                DraftReceiptItemInput(
                    rawText = "WHL MLK 1G",
                    friendlyName = "Whole Milk",
                    priceCents = 449L
                )
            )
        )

        // Verify per-store alias memory
        val aliases = repository.getAliasesForStore("fresh mart")
        assertEquals("Organic Bananas", aliases[Normalization.normalizeRawItemText("ORG BNN 4011")])
        assertEquals("Whole Milk", aliases[Normalization.normalizeRawItemText("WHL MLK 1G")])

        // Newer receipt with updated price for Organic Bananas
        repository.saveReceipt(
            storeName = "City Grocers",
            purchaseDateMillis = 1_750_000_000_000L,
            totalAmountCents = 299L,
            items = listOf(
                DraftReceiptItemInput(
                    rawText = "BANANAS ORG",
                    friendlyName = "Organic Bananas",
                    priceCents = 299L
                )
            )
        )

        val catalog = repository.productCatalogFlow.first()
        val bananas = catalog.find { it.friendlyName == "Organic Bananas" }
        assertNotNull(bananas)
        assertEquals(299L, bananas!!.latestPriceCents)
        assertEquals("City Grocers", bananas.lastStoreName)
        assertEquals(2, bananas.purchaseCount)

        val milk = catalog.find { it.friendlyName == "Whole Milk" }
        assertNotNull(milk)

        // Add 2x Organic Bananas (299 * 2 = 598) and 1x Whole Milk (449) -> Total 1047 cents
        repository.addProductToShoppingList(bananas)
        repository.addProductToShoppingList(bananas)
        repository.addProductToShoppingList(milk!!)

        val listEntries = repository.shoppingListEntriesFlow.first()
        assertEquals(2, listEntries.size)
        val totalCents = listEntries.sumOf { it.lineTotalCents }
        assertEquals(1047L, totalCents)
    }

    private class FakeReceiptDao : ReceiptDao {
        private var nextReceiptId = 1L
        private var nextItemId = 1L
        private var nextListId = 1L

        private val receipts = MutableStateFlow<List<ReceiptEntity>>(emptyList())
        private val items = MutableStateFlow<List<ReceiptItemEntity>>(emptyList())
        private val aliases = MutableStateFlow<List<ProductAliasEntity>>(emptyList())
        private val listItems = MutableStateFlow<List<ShoppingListItemEntity>>(emptyList())

        override fun observeReceiptsWithItems(): Flow<List<ReceiptWithItems>> =
            receipts.map { list ->
                list.sortedByDescending { it.purchaseDateMillis }.map { r ->
                    ReceiptWithItems(r, items.value.filter { it.receiptId == r.id })
                }
            }

        override fun observeReceiptWithItems(receiptId: Long): Flow<ReceiptWithItems?> =
            receipts.map { list ->
                list.find { it.id == receiptId }?.let { r ->
                    ReceiptWithItems(r, items.value.filter { it.receiptId == r.id })
                }
            }

        override fun observeItemHistoryOrderedByRecency(): Flow<List<ReceiptItemHistoryRow>> =
            items.map { allItems ->
                val receiptMap = receipts.value.associateBy { it.id }
                allItems.mapNotNull { item ->
                    val r = receiptMap[item.receiptId] ?: return@mapNotNull null
                    ReceiptItemHistoryRow(
                        productKey = item.productKey,
                        friendlyName = item.friendlyName,
                        priceCents = item.priceCents,
                        storeName = r.storeName,
                        purchaseDateMillis = r.purchaseDateMillis,
                        rawText = item.rawText
                    )
                }.sortedWith(
                    compareByDescending<ReceiptItemHistoryRow> { it.purchaseDateMillis }
                )
            }

        override suspend fun insertReceipt(receipt: ReceiptEntity): Long {
            val id = nextReceiptId++
            receipts.value = receipts.value + receipt.copy(id = id)
            return id
        }

        override suspend fun updateReceipt(receipt: ReceiptEntity) {
            receipts.value = receipts.value.map { if (it.id == receipt.id) receipt else it }
        }

        override suspend fun deleteReceiptById(receiptId: Long) {
            receipts.value = receipts.value.filterNot { it.id == receiptId }
            items.value = items.value.filterNot { it.receiptId == receiptId }
        }

        override suspend fun insertReceiptItems(items: List<ReceiptItemEntity>) {
            val inserted = items.map { it.copy(id = nextItemId++) }
            this.items.value = this.items.value + inserted
        }

        override suspend fun updateReceiptItem(item: ReceiptItemEntity) {
            items.value = items.value.map { if (it.id == item.id) item else it }
        }

        override suspend fun deleteReceiptItemById(itemId: Long) {
            items.value = items.value.filterNot { it.id == itemId }
        }

        override suspend fun getAliasesForStore(normalizedStoreName: String): List<ProductAliasEntity> =
            aliases.value.filter { it.normalizedStoreName == normalizedStoreName }

        override fun observeAllAliases(): Flow<List<ProductAliasEntity>> = aliases

        override suspend fun upsertAlias(alias: ProductAliasEntity) {
            aliases.value = aliases.value.filterNot {
                it.normalizedStoreName == alias.normalizedStoreName &&
                    it.normalizedRawText == alias.normalizedRawText
            } + alias
        }

        override suspend fun upsertAliases(aliases: List<ProductAliasEntity>) {
            aliases.forEach { upsertAlias(it) }
        }

        override fun observeShoppingListItems(): Flow<List<ShoppingListItemEntity>> = listItems

        override suspend fun getShoppingListItemByProductKey(productKey: String): ShoppingListItemEntity? =
            listItems.value.find { it.productKey == productKey }

        override suspend fun getShoppingListItemById(id: Long): ShoppingListItemEntity? =
            listItems.value.find { it.id == id }

        override suspend fun insertShoppingListItem(item: ShoppingListItemEntity): Long {
            val id = nextListId++
            listItems.value = listItems.value.filterNot { it.productKey == item.productKey } + item.copy(id = id)
            return id
        }

        override suspend fun updateShoppingListItem(item: ShoppingListItemEntity) {
            listItems.value = listItems.value.map { if (it.id == item.id) item else it }
        }

        override suspend fun deleteShoppingListItemById(id: Long) {
            listItems.value = listItems.value.filterNot { it.id == id }
        }

        override suspend fun clearCheckedShoppingListItems() {
            listItems.value = listItems.value.filterNot { it.isChecked }
        }

        override suspend fun clearAllShoppingListItems() {
            listItems.value = emptyList()
        }
    }
}
