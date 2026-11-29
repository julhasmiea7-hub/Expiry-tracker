package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.StockTransactionEntity
import com.example.domain.BatchWithStatus
import com.example.domain.CurrencyFormatter
import com.example.domain.CurrencyOption
import com.example.domain.ExpiryCalculator
import com.example.domain.ProductWithBatches
import com.example.domain.StockMovementType
import com.example.ui.components.ExpiryStatusBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.StatusCritical
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    detail: ProductWithBatches?,
    transactions: List<StockTransactionEntity>,
    currency: CurrencyOption,
    onBack: () -> Unit,
    onEditProduct: (String) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onAddBatch: (
        productId: String,
        batchNumber: String,
        quantity: Double,
        purchasePrice: Double,
        sellingPrice: Double,
        expiryEpochDay: Long,
        supplier: String,
        location: String,
        notes: String
    ) -> Unit,
    onAdjustStock: (
        batchId: String,
        type: StockMovementType,
        amount: Double,
        newLocation: String,
        reason: String
    ) -> Unit,
    onDeleteBatch: (String) -> Unit
) {
    var showDeleteProductConfirm by remember { mutableStateOf(false) }
    var showAddBatchDialog by remember { mutableStateOf(false) }
    var stockActionBatch by remember { mutableStateOf<BatchWithStatus?>(null) }
    var batchToDelete by remember { mutableStateOf<BatchWithStatus?>(null) }

    val txDateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = { Text(detail?.product?.name ?: "Product Details", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (detail != null) {
                        IconButton(
                            onClick = { onEditProduct(detail.product.id) },
                            modifier = Modifier.testTag("detail_edit_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit product")
                        }
                        IconButton(
                            onClick = { showDeleteProductConfirm = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete product", tint = StatusCritical)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (detail == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Product not found.", style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSilver)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProductThumbnail(
                                imageData = detail.product.imageData,
                                productName = detail.product.name,
                                modifier = Modifier.size(84.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(detail.product.name, style = MaterialTheme.typography.titleLarge)
                                if (detail.product.brand.isNotBlank()) {
                                    Text(
                                        "Brand: ${detail.product.brand}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "Category: ${detail.product.categoryName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!detail.product.barcode.isNullOrBlank()) {
                                    Text(
                                        "Barcode: ${detail.product.barcode}",
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryPill(
                                label = "Total Stock",
                                value = CurrencyFormatter.formatQuantity(detail.totalQuantity, detail.product.unit),
                                modifier = Modifier.weight(1f)
                            )
                            SummaryPill(
                                label = "Purchase Val",
                                value = CurrencyFormatter.format(detail.totalPurchaseValue, currency),
                                modifier = Modifier.weight(1f)
                            )
                            SummaryPill(
                                label = "Est. Profit",
                                value = CurrencyFormatter.format(detail.estimatedPotentialProfit, currency),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (detail.product.notes.isNotBlank()) {
                            Text(
                                text = "Notes: ${detail.product.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Batches (${detail.batches.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Button(
                        onClick = { showAddBatchDialog = true },
                        modifier = Modifier.testTag("detail_add_batch_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Batch")
                    }
                }
            }

            items(detail.batches, key = { it.batch.id }) { batchItem ->
                val b = batchItem.batch
                val profitPerUnit = b.sellingPrice - b.purchasePrice
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSilver)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Batch ${b.batchNumber}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Exp: ${ExpiryCalculator.formatDate(batchItem.expiryDate)} • Rec: ${ExpiryCalculator.formatDate(b.receivedDateEpochDay)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ExpiryStatusBadge(status = batchItem.status)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Qty: ${CurrencyFormatter.formatQuantity(b.quantity, detail.product.unit)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Buy: ${CurrencyFormatter.format(b.purchasePrice, currency)} • Sell: ${CurrencyFormatter.format(b.sellingPrice, currency)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Profit/unit: ${CurrencyFormatter.format(profitPerUnit, currency)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = listOfNotNull(
                                    b.location.takeIf { it.isNotBlank() }?.let { "Loc: $it" },
                                    b.supplier.takeIf { it.isNotBlank() }?.let { "Sup: $it" }
                                ).joinToString(" • ").ifBlank { "No location/supplier" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { stockActionBatch = batchItem },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("batch_adjust_button_${b.id}")
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Manage Stock")
                            }
                            IconButton(onClick = { batchToDelete = batchItem }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete batch", tint = StatusCritical)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Stock Movement History",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            if (transactions.isEmpty()) {
                item {
                    Text(
                        text = "No stock movements logged yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(transactions, key = { it.id }) { tx ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, BorderSilver)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${tx.type} • Batch ${tx.batchNumber}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "${if (tx.quantityDelta >= 0) "+" else ""}${CurrencyFormatter.formatQuantity(tx.quantityDelta)} -> ${CurrencyFormatter.formatQuantity(tx.newQty)}",
                                    style = MonoCodeStyle
                                )
                            }
                            Text(
                                text = "${tx.reason} • ${txDateFormat.format(Date(tx.createdAt))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteProductConfirm && detail != null) {
        AlertDialog(
            onDismissRequest = { showDeleteProductConfirm = false },
            title = { Text("Delete Product?") },
            text = { Text("Delete '${detail.product.name}' and all ${detail.batches.size} batches? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteProductConfirm = false
                        onDeleteProduct(detail.product.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCritical)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteProductConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (batchToDelete != null) {
        val target = batchToDelete!!
        AlertDialog(
            onDismissRequest = { batchToDelete = null },
            title = { Text("Delete Batch?") },
            text = { Text("Remove batch '${target.batch.batchNumber}' (${target.batch.quantity} units)?") },
            confirmButton = {
                Button(
                    onClick = {
                        batchToDelete = null
                        onDeleteBatch(target.batch.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCritical)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { batchToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddBatchDialog && detail != null) {
        AddBatchDialog(
            defaultSupplier = detail.product.defaultSupplier,
            defaultLocation = detail.product.defaultLocation,
            onDismiss = { showAddBatchDialog = false },
            onSave = { batchNo, qty, buy, sell, expDay, sup, loc, note ->
                onAddBatch(detail.product.id, batchNo, qty, buy, sell, expDay, sup, loc, note)
                showAddBatchDialog = false
            }
        )
    }

    if (stockActionBatch != null && detail != null) {
        StockMovementDialog(
            batch = stockActionBatch!!,
            unit = detail.product.unit,
            onDismiss = { stockActionBatch = null },
            onConfirm = { type, amount, newLoc, reason ->
                onAdjustStock(stockActionBatch!!.batch.id, type, amount, newLoc, reason)
                stockActionBatch = null
            }
        )
    }
}

@Composable
private fun SummaryPill(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddBatchDialog(
    defaultSupplier: String,
    defaultLocation: String,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double, Double, Long, String, String, String) -> Unit
) {
    var batchNumber by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("10") }
    var purchasePrice by remember { mutableStateOf("0") }
    var sellingPrice by remember { mutableStateOf("0") }
    var supplier by remember { mutableStateOf(defaultSupplier) }
    var location by remember { mutableStateOf(defaultLocation) }
    var notes by remember { mutableStateOf("") }
    var expiryDate by remember { mutableStateOf(LocalDate.now().plusDays(30)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Batch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = batchNumber,
                    onValueChange = { batchNumber = it },
                    label = { Text("Batch Number (auto if blank)") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text("Quantity*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .weight(1.2f)
                            .height(56.dp)
                    ) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(ExpiryCalculator.formatDate(expiryDate), maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it },
                        label = { Text("Buy Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it },
                        label = { Text("Sell Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Storage Location") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = supplier,
                    onValueChange = { supplier = it },
                    label = { Text("Supplier") },
                    singleLine = true
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = StatusCritical, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val qty = quantity.toDoubleOrNull()
                val buy = purchasePrice.toDoubleOrNull() ?: 0.0
                val sell = sellingPrice.toDoubleOrNull() ?: 0.0
                if (qty == null || qty <= 0.0) {
                    errorMsg = "Enter a valid positive quantity."
                } else if (buy < 0.0 || sell < 0.0) {
                    errorMsg = "Prices cannot be negative."
                } else {
                    onSave(batchNumber, qty, buy, sell, expiryDate.toEpochDay(), supplier, location, notes)
                }
            }) {
                Text("Save Batch")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = expiryDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        expiryDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun StockMovementDialog(
    batch: BatchWithStatus,
    unit: String,
    onDismiss: () -> Unit,
    onConfirm: (StockMovementType, Double, String, String) -> Unit
) {
    var selectedType by remember { mutableStateOf(StockMovementType.SOLD) }
    var amountText by remember { mutableStateOf("1") }
    var newLocation by remember { mutableStateOf(batch.batch.location) }
    var reason by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage Batch ${batch.batch.batchNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Current Qty: ${CurrencyFormatter.formatQuantity(batch.batch.quantity, unit)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockMovementType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                errorMsg = null
                                if (type == StockMovementType.ADJUST) {
                                    amountText = batch.batch.quantity.toString()
                                }
                            },
                            label = { Text(type.label) }
                        )
                    }
                }
                if (selectedType == StockMovementType.TRANSFER) {
                    OutlinedTextField(
                        value = newLocation,
                        onValueChange = { newLocation = it },
                        label = { Text("Destination Location*") },
                        singleLine = true
                    )
                } else {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = {
                            amountText = it
                            errorMsg = null
                        },
                        label = {
                            Text(if (selectedType == StockMovementType.ADJUST) "New Total Quantity" else "Quantity ($unit)")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Notes / Reason (optional)") },
                    singleLine = true
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = StatusCritical, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (selectedType == StockMovementType.TRANSFER) {
                    if (newLocation.isBlank()) {
                        errorMsg = "Enter destination location."
                    } else {
                        onConfirm(selectedType, 0.0, newLocation, reason)
                    }
                } else {
                    val qty = amountText.toDoubleOrNull()
                    if (qty == null || qty < 0.0) {
                        errorMsg = "Enter a valid non-negative quantity."
                    } else if (selectedType.reducesStock && qty > batch.batch.quantity) {
                        errorMsg = "Cannot exceed available stock (${batch.batch.quantity})."
                    } else {
                        onConfirm(selectedType, qty, newLocation, reason)
                    }
                }
            }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
