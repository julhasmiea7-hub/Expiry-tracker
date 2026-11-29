package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CategoryEntity
import com.example.domain.CurrencyFormatter
import com.example.domain.CurrencyOption
import com.example.domain.ExpiryCalculator
import com.example.domain.ProductSort
import com.example.domain.ProductWithBatches
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpiryStatusBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.StatusUpcomingBg
import com.example.ui.theme.StatusUpcomingText

@Composable
fun ProductsScreen(
    products: List<ProductWithBatches>,
    categories: List<CategoryEntity>,
    currency: CurrencyOption,
    initialQuery: String = "",
    onOpenProduct: (String) -> Unit,
    onAddProduct: () -> Unit
) {
    var searchQuery by remember(initialQuery) { mutableStateOf(initialQuery) }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedSort by remember { mutableStateOf(ProductSort.EXPIRY_ASC) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val filteredProducts = remember(products, searchQuery, selectedCategory, selectedSort) {
        val q = searchQuery.trim().lowercase()
        val filtered = products.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.product.name.lowercase().contains(q) ||
                (item.product.barcode?.lowercase()?.contains(q) == true) ||
                item.product.brand.lowercase().contains(q)
            val matchesCategory = selectedCategory == "All" ||
                item.product.categoryName.equals(selectedCategory, ignoreCase = true)
            matchesQuery && matchesCategory
        }
        when (selectedSort) {
            ProductSort.EXPIRY_ASC -> filtered.sortedBy {
                it.nextExpiringBatch?.batch?.expiryDateEpochDay ?: Long.MAX_VALUE
            }
            ProductSort.QUANTITY_ASC -> filtered.sortedBy { it.totalQuantity }
            ProductSort.QUANTITY_DESC -> filtered.sortedByDescending { it.totalQuantity }
            ProductSort.NAME_ASC -> filtered.sortedBy { it.product.name.lowercase() }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddProduct,
                containerColor = EmeraldPrimary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("products_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add product")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Products",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${filteredProducts.size} of ${products.size} items",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    OutlinedButton(
                        onClick = { sortMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("products_sort_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sort")
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        ProductSort.entries.forEach { sortOption ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = sortOption.label,
                                        fontWeight = if (selectedSort == sortOption) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    selectedSort = sortOption
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, brand, or barcode...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("products_search_input")
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == "All",
                    onClick = { selectedCategory = "All" },
                    label = { Text("All") }
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.name,
                        onClick = { selectedCategory = cat.name },
                        label = { Text(cat.name) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (filteredProducts.isEmpty()) {
                EmptyStateCard(
                    title = if (products.isEmpty()) "Your Inventory Is Empty" else "No Matching Products",
                    subtitle = if (products.isEmpty()) {
                        "Tap the + button to add your first product manually or scan a barcode."
                    } else {
                        "Try clearing your search or category filter."
                    },
                    actionLabel = if (products.isEmpty()) "Add Product" else "Clear Filters",
                    onAction = {
                        if (products.isEmpty()) onAddProduct()
                        else {
                            searchQuery = ""
                            selectedCategory = "All"
                        }
                    }
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(filteredProducts, key = { it.product.id }) { item ->
                        ProductListCard(
                            item = item,
                            currency = currency,
                            onClick = { onOpenProduct(item.product.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductListCard(
    item: ProductWithBatches,
    currency: CurrencyOption,
    onClick: () -> Unit
) {
    val nextBatch = item.nextExpiringBatch
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("product_card_${item.product.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BorderSilver)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProductThumbnail(
                imageData = item.product.imageData,
                productName = item.product.name,
                modifier = Modifier.size(66.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.product.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (item.isLowStock) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StatusUpcomingBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.WarningAmber,
                                    contentDescription = "Low stock",
                                    tint = StatusUpcomingText,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    "Low",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusUpcomingText
                                )
                            }
                        }
                    }
                }

                Text(
                    text = listOfNotNull(
                        item.product.brand.takeIf { it.isNotBlank() },
                        item.product.categoryName
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!item.product.barcode.isNullOrBlank()) {
                    Text(
                        text = item.product.barcode,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${CurrencyFormatter.formatQuantity(item.totalQuantity, item.product.unit)} • ${item.batches.size} batch${if (item.batches.size == 1) "" else "es"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (nextBatch != null) {
                        ExpiryStatusBadge(status = nextBatch.status)
                    }
                }

                if (nextBatch != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Next exp: ${ExpiryCalculator.formatDate(nextBatch.expiryDate)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Value: ${CurrencyFormatter.format(item.potentialSellingValue, currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
