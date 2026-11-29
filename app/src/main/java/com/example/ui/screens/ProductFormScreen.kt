package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.entity.CategoryEntity
import com.example.domain.CurrencyFormatter
import com.example.domain.CurrencyOption
import com.example.domain.ExpiryCalculator
import com.example.domain.OpenFoodFactsMatch
import com.example.domain.ProductWithBatches
import com.example.domain.UnitType
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusCritical
import com.example.util.ImageUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductFormScreen(
    existingProduct: ProductWithBatches?,
    prefillBarcode: String?,
    onlineMatch: OpenFoodFactsMatch?,
    categories: List<CategoryEntity>,
    currency: CurrencyOption,
    onBack: () -> Unit,
    onSave: (
        existingProductId: String?,
        name: String,
        barcode: String?,
        brand: String,
        categoryName: String,
        unit: String,
        imageData: ByteArray?,
        lowStockThreshold: Double,
        supplier: String,
        location: String,
        notes: String,
        batchNumber: String,
        batchQuantity: Double,
        purchasePrice: Double,
        sellingPrice: Double,
        expiryDateEpochDay: Long
    ) -> Unit
) {
    val context = LocalContext.current
    val isEditing = existingProduct != null

    var name by remember(existingProduct, onlineMatch) {
        mutableStateOf(existingProduct?.product?.name ?: onlineMatch?.name.orEmpty())
    }
    var barcode by remember(existingProduct, prefillBarcode, onlineMatch) {
        mutableStateOf(existingProduct?.product?.barcode ?: onlineMatch?.barcode ?: prefillBarcode.orEmpty())
    }
    var brand by remember(existingProduct, onlineMatch) {
        mutableStateOf(existingProduct?.product?.brand ?: onlineMatch?.brand.orEmpty())
    }
    var categoryName by remember(existingProduct, onlineMatch, categories) {
        mutableStateOf(
            existingProduct?.product?.categoryName
                ?: onlineMatch?.category?.takeIf { it.isNotBlank() }
                ?: categories.firstOrNull()?.name
                ?: "Pantry & Staples"
        )
    }
    var unit by remember(existingProduct) {
        mutableStateOf(UnitType.fromString(existingProduct?.product?.unit ?: "PCS"))
    }
    var imageBytes by remember(existingProduct, onlineMatch) {
        mutableStateOf(existingProduct?.product?.imageData ?: onlineMatch?.downloadedImageBytes)
    }
    var lowStockThreshold by remember(existingProduct) {
        mutableStateOf(existingProduct?.product?.lowStockThreshold?.toString() ?: "5")
    }
    var supplier by remember(existingProduct) {
        mutableStateOf(existingProduct?.product?.defaultSupplier.orEmpty())
    }
    var location by remember(existingProduct) {
        mutableStateOf(existingProduct?.product?.defaultLocation.orEmpty())
    }
    var notes by remember(existingProduct, onlineMatch) {
        mutableStateOf(
            existingProduct?.product?.notes
                ?: onlineMatch?.quantityText?.takeIf { it.isNotBlank() }?.let { "Pack size: $it" }.orEmpty()
        )
    }

    // Initial batch fields (when creating new product)
    var batchNumber by remember { mutableStateOf("") }
    var batchQuantity by remember { mutableStateOf("1") }
    var purchasePrice by remember { mutableStateOf("0") }
    var sellingPrice by remember { mutableStateOf("0") }
    var expiryDate by remember { mutableStateOf(LocalDate.now().plusDays(30)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Zero-permission Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            imageBytes = ImageUtils.uriToCompressedJpeg(context, it, centerCropSquare = false)
        }
    }

    // Camera capture via FileProvider
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingCameraUri?.let { uri ->
                imageBytes = ImageUtils.uriToCompressedJpeg(context, uri, centerCropSquare = false)
            }
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = ImageUtils.createTempCameraImageUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = { Text(if (isEditing) "Edit Product" else "Add Product") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Product Photo Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Product Image", style = MaterialTheme.typography.titleMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ProductThumbnail(
                            imageData = imageBytes,
                            productName = name.ifBlank { "Product" },
                            modifier = Modifier.size(84.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("form_gallery_button")
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Gallery", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) {
                                            val uri = ImageUtils.createTempCameraImageUri(context)
                                            pendingCameraUri = uri
                                            takePictureLauncher.launch(uri)
                                        } else {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("form_camera_button")
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Camera", maxLines = 1)
                                }
                            }
                            if (imageBytes != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = {
                                        imageBytes = imageBytes?.let { ImageUtils.bytesToCompressedJpeg(it, centerCropSquare = true) }
                                    }) {
                                        Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Square Crop")
                                    }
                                    TextButton(onClick = {
                                        imageBytes = imageBytes?.let { ImageUtils.rotateJpeg90(it) }
                                    }) {
                                        Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Rotate")
                                    }
                                    IconButton(onClick = { imageBytes = null }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove image", tint = StatusCritical)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Core Product Fields
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Product Information", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorMessage = null
                        },
                        label = { Text("Product Name*") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("form_product_name_input")
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("form_barcode_input")
                    )
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Brand") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = categoryName,
                        onValueChange = { categoryName = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = categoryName.equals(cat.name, ignoreCase = true),
                                onClick = { categoryName = cat.name },
                                label = { Text(cat.name) }
                            )
                        }
                    }

                    Text("Unit", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UnitType.entries.forEach { u ->
                            FilterChip(
                                selected = unit == u,
                                onClick = { unit = u },
                                label = { Text(u.label) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lowStockThreshold,
                            onValueChange = { lowStockThreshold = it },
                            label = { Text("Low Stock Alert") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = location,
                            onValueChange = { location = it },
                            label = { Text("Storage Location") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = supplier,
                        onValueChange = { supplier = it },
                        label = { Text("Supplier") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!isEditing) {
                val buyVal = purchasePrice.toDoubleOrNull() ?: 0.0
                val sellVal = sellingPrice.toDoubleOrNull() ?: 0.0
                val profitPerUnit = sellVal - buyVal

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSilver)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Initial Batch & Pricing", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = batchNumber,
                                onValueChange = { batchNumber = it },
                                label = { Text("Batch # (auto)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = batchQuantity,
                                onValueChange = { batchQuantity = it },
                                label = { Text("Quantity (${unit.label})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("form_quantity_input")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = purchasePrice,
                                onValueChange = { purchasePrice = it },
                                label = { Text("Buy Price (${currency.symbol})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = sellingPrice,
                                onValueChange = { sellingPrice = it },
                                label = { Text("Sell Price (${currency.symbol})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Profit per Unit", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = CurrencyFormatter.format(profitPerUnit, currency),
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("form_expiry_date_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Expiry Date: ${ExpiryCalculator.formatDate(expiryDate)}")
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = StatusCritical,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    val qty = batchQuantity.toDoubleOrNull()
                    val buy = purchasePrice.toDoubleOrNull() ?: 0.0
                    val sell = sellingPrice.toDoubleOrNull() ?: 0.0
                    val low = lowStockThreshold.toDoubleOrNull() ?: 5.0
                    when {
                        name.isBlank() -> errorMessage = "Product name is required."
                        !isEditing && (qty == null || qty < 0.0) -> errorMessage = "Enter a valid non-negative quantity."
                        buy < 0.0 || sell < 0.0 -> errorMessage = "Prices cannot be negative."
                        else -> onSave(
                            existingProduct?.product?.id,
                            name,
                            barcode.takeIf { it.isNotBlank() },
                            brand,
                            categoryName,
                            unit.label,
                            imageBytes,
                            low,
                            supplier,
                            location,
                            notes,
                            batchNumber,
                            qty ?: 0.0,
                            buy,
                            sell,
                            expiryDate.toEpochDay()
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("form_save_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (isEditing) "Update Product" else "Save Product")
            }

            Spacer(Modifier.height(24.dp))
        }
    }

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
