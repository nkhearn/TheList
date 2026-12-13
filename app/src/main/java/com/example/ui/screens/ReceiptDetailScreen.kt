package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ReceiptEntity
import com.example.data.local.ReceiptItemEntity
import com.example.data.model.ReceiptWithItems
import com.example.data.util.Formatters
import com.example.ui.theme.RawReceiptTextStyle
import com.example.ui.theme.TabularPriceStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailScreen(
    receiptWithItems: ReceiptWithItems?,
    onBack: () -> Unit,
    onUpdateMetadata: (ReceiptEntity, String, Long, Long) -> Unit,
    onUpdateItem: (ReceiptItemEntity, String, String, Long) -> Unit,
    onAddItem: (Long, String, String, String, Long, Int) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onDeleteReceipt: (Long) -> Unit
) {
    var editingItem by remember { mutableStateOf<ReceiptItemEntity?>(null) }
    var showEditHeaderDialog by remember { mutableStateOf(false) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var showDeleteReceiptDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = receiptWithItems?.receipt?.storeName ?: "Receipt",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (receiptWithItems != null) {
                        IconButton(
                            onClick = { showEditHeaderDialog = true },
                            modifier = Modifier.testTag("detail_edit_header_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit receipt details"
                            )
                        }
                        IconButton(
                            onClick = { showDeleteReceiptDialog = true },
                            modifier = Modifier.testTag("detail_delete_receipt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete receipt",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (receiptWithItems == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Receipt not found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val receipt = receiptWithItems.receipt
                val items = receiptWithItems.items.sortedBy { it.lineOrder }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = receipt.storeName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = Formatters.formatDate(receipt.purchaseDateMillis),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = stringResource(R.string.label_receipt_total),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatCents(receipt.totalAmountCents),
                                        style = TabularPriceStyle.copy(fontSize = 24.sp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Items (${items.size}) · Tap an item to rename",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    items(items, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_item_${item.id}"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingItem = item }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.friendlyName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (!item.rawText.equals(item.friendlyName, ignoreCase = true)) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Receipt: ${item.rawText}",
                                            style = RawReceiptTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = Formatters.formatCents(item.priceCents),
                                    style = TabularPriceStyle.copy(fontSize = 16.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = { editingItem = item },
                                    modifier = Modifier.testTag("detail_edit_item_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit ${item.friendlyName}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { showAddItemDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("detail_add_item_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Item to Receipt")
                        }
                    }
                }
            }
        }
    }

    if (editingItem != null && receiptWithItems != null) {
        val currentItem = editingItem!!
        EditReceiptItemDialog(
            item = currentItem,
            onDismiss = { editingItem = null },
            onSave = { friendly, priceCents ->
                onUpdateItem(currentItem, receiptWithItems.receipt.storeName, friendly, priceCents)
                editingItem = null
            },
            onDelete = {
                onDeleteItem(currentItem.id)
                editingItem = null
            }
        )
    }

    if (showEditHeaderDialog && receiptWithItems != null) {
        EditReceiptMetadataDialog(
            receipt = receiptWithItems.receipt,
            onDismiss = { showEditHeaderDialog = false },
            onSave = { store, dateMillis, totalCents ->
                onUpdateMetadata(receiptWithItems.receipt, store, dateMillis, totalCents)
                showEditHeaderDialog = false
            }
        )
    }

    if (showAddItemDialog && receiptWithItems != null) {
        AddReceiptItemDialog(
            onDismiss = { showAddItemDialog = false },
            onAdd = { rawText, friendlyName, priceCents ->
                onAddItem(
                    receiptWithItems.receipt.id,
                    receiptWithItems.receipt.storeName,
                    rawText,
                    friendlyName,
                    priceCents,
                    (receiptWithItems.items.maxOfOrNull { it.lineOrder } ?: 0) + 1
                )
                showAddItemDialog = false
            }
        )
    }

    if (showDeleteReceiptDialog && receiptWithItems != null) {
        AlertDialog(
            onDismissRequest = { showDeleteReceiptDialog = false },
            title = { Text("Delete Receipt?") },
            text = {
                Text("This removes the receipt and its items from your history. Remembered per-store friendly names stay saved.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteReceiptDialog = false
                        onDeleteReceipt(receiptWithItems.receipt.id)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteReceiptDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EditReceiptItemDialog(
    item: ReceiptItemEntity,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit,
    onDelete: () -> Unit
) {
    var friendlyName by remember(item.id) { mutableStateOf(item.friendlyName) }
    var priceInput by remember(item.id) { mutableStateOf(Formatters.formatDecimalCents(item.priceCents)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Receipt Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Receipt Text: ${item.rawText}",
                    style = RawReceiptTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = friendlyName,
                    onValueChange = { friendlyName = it },
                    label = { Text(stringResource(R.string.label_friendly_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val currencySymbol = remember { Formatters.currencySymbol() }
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = it },
                    label = { Text(stringResource(R.string.label_price)) },
                    prefix = { Text(currencySymbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = onDelete) {
                    Text("Remove Item From Receipt", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cents = Formatters.parsePriceToCents(priceInput) ?: item.priceCents
                    onSave(friendlyName, cents)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditReceiptMetadataDialog(
    receipt: ReceiptEntity,
    onDismiss: () -> Unit,
    onSave: (String, Long, Long) -> Unit
) {
    var storeName by remember(receipt.id) { mutableStateOf(receipt.storeName) }
    var dateMillis by remember(receipt.id) { mutableStateOf(receipt.purchaseDateMillis) }
    var totalInput by remember(receipt.id) { mutableStateOf(Formatters.formatDecimalCents(receipt.totalAmountCents)) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Receipt Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text(stringResource(R.string.label_store_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = Formatters.formatDate(dateMillis),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.label_purchase_date)) },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(imageVector = Icons.Filled.CalendarToday, contentDescription = "Pick date")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                )
                val currencySymbol = remember { Formatters.currencySymbol() }
                OutlinedTextField(
                    value = totalInput,
                    onValueChange = { totalInput = it },
                    label = { Text(stringResource(R.string.label_receipt_total)) },
                    prefix = { Text(currencySymbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cents = Formatters.parsePriceToCents(totalInput) ?: receipt.totalAmountCents
                    onSave(storeName, dateMillis, cents)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { dateMillis = it }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun AddReceiptItemDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, Long) -> Unit
) {
    var friendlyName by remember { mutableStateOf("") }
    var rawText by remember { mutableStateOf("") }
    var priceInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Item to Receipt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = friendlyName,
                    onValueChange = { friendlyName = it },
                    label = { Text(stringResource(R.string.label_friendly_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Receipt Code (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val currencySymbol = remember { Formatters.currencySymbol() }
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = it },
                    label = { Text(stringResource(R.string.label_price)) },
                    prefix = { Text(currencySymbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanFriendly = friendlyName.trim()
                    if (cleanFriendly.isNotEmpty()) {
                        val cents = Formatters.parsePriceToCents(priceInput) ?: 0L
                        onAdd(rawText.ifBlank { cleanFriendly }, cleanFriendly, cents)
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
