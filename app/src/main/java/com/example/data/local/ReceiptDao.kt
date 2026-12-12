package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ReceiptItemHistoryRow
import com.example.data.model.ReceiptWithItems
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceiptDao {

    @Transaction
    @Query("SELECT * FROM receipts ORDER BY purchaseDateMillis DESC, createdAtMillis DESC")
    fun observeReceiptsWithItems(): Flow<List<ReceiptWithItems>>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :receiptId LIMIT 1")
    fun observeReceiptWithItems(receiptId: Long): Flow<ReceiptWithItems?>

    @Query(
        """
        SELECT ri.productKey AS productKey,
               ri.friendlyName AS friendlyName,
               ri.priceCents AS priceCents,
               r.storeName AS storeName,
               r.purchaseDateMillis AS purchaseDateMillis,
               ri.rawText AS rawText
        FROM receipt_items ri
        INNER JOIN receipts r ON r.id = ri.receiptId
        ORDER BY r.purchaseDateMillis DESC, r.createdAtMillis DESC, ri.id DESC
        """
    )
    fun observeItemHistoryOrderedByRecency(): Flow<List<ReceiptItemHistoryRow>>

    @Insert
    suspend fun insertReceipt(receipt: ReceiptEntity): Long

    @Update
    suspend fun updateReceipt(receipt: ReceiptEntity)

    @Query("DELETE FROM receipts WHERE id = :receiptId")
    suspend fun deleteReceiptById(receiptId: Long)

    @Insert
    suspend fun insertReceiptItems(items: List<ReceiptItemEntity>)

    @Update
    suspend fun updateReceiptItem(item: ReceiptItemEntity)

    @Query("DELETE FROM receipt_items WHERE id = :itemId")
    suspend fun deleteReceiptItemById(itemId: Long)

    @Query("SELECT * FROM product_aliases WHERE normalizedStoreName = :normalizedStoreName")
    suspend fun getAliasesForStore(normalizedStoreName: String): List<ProductAliasEntity>

    @Query("SELECT * FROM product_aliases ORDER BY updatedAtMillis DESC")
    fun observeAllAliases(): Flow<List<ProductAliasEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlias(alias: ProductAliasEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAliases(aliases: List<ProductAliasEntity>)

    @Query("SELECT * FROM shopping_list_items ORDER BY isChecked ASC, addedAtMillis DESC")
    fun observeShoppingListItems(): Flow<List<ShoppingListItemEntity>>

    @Query("SELECT * FROM shopping_list_items WHERE productKey = :productKey LIMIT 1")
    suspend fun getShoppingListItemByProductKey(productKey: String): ShoppingListItemEntity?

    @Query("SELECT * FROM shopping_list_items WHERE id = :id LIMIT 1")
    suspend fun getShoppingListItemById(id: Long): ShoppingListItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShoppingListItem(item: ShoppingListItemEntity): Long

    @Update
    suspend fun updateShoppingListItem(item: ShoppingListItemEntity)

    @Query("DELETE FROM shopping_list_items WHERE id = :id")
    suspend fun deleteShoppingListItemById(id: Long)

    @Query("DELETE FROM shopping_list_items WHERE isChecked = 1")
    suspend fun clearCheckedShoppingListItems()

    @Query("DELETE FROM shopping_list_items")
    suspend fun clearAllShoppingListItems()

    @Transaction
    suspend fun saveReceiptAndAliases(
        receipt: ReceiptEntity,
        items: List<ReceiptItemEntity>,
        aliases: List<ProductAliasEntity>
    ): Long {
        val receiptId = insertReceipt(receipt)
        val itemsWithReceiptId = items.map { it.copy(receiptId = receiptId) }
        if (itemsWithReceiptId.isNotEmpty()) {
            insertReceiptItems(itemsWithReceiptId)
        }
        if (aliases.isNotEmpty()) {
            upsertAliases(aliases)
        }
        return receiptId
    }
}
