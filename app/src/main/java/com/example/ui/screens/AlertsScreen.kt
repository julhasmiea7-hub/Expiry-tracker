package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BatchWithProduct
import com.example.domain.CurrencyFormatter
import com.example.domain.ExpiryCalculator
import com.example.domain.ExpiryFilter
import com.example.domain.ProductWithBatches
import com.example.domain.StockMovementType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpiryStatusBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.BorderSilver

@Composable
fun AlertsScreen(
    products: List<ProductWithBatches>,
    onOpenProduct: (String) -> Unit,
    onMarkExpired: (BatchWithProduct) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(ExpiryFilter.EXPIRING_30) }

    val matchingBatches = remember(products, selectedFilter) {
        products.flatMap { p ->
            p.batches.filter { it.batch.quantity > 0.0 && ExpiryCalculator.matchesFilter(it.status, selectedFilter) }
                .map { b -> BatchWithProduct(p.product, b.batch, b.status, b.expiryDate) }
        }.sortedBy { it.batch.expiryDateEpochDay }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)) {
            Text("Expiry Alerts", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Local date-accurate expiry monitoring across all batches",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpiryFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("alert_filter_${filter.name}")
                )
            }
        }

        if (matchingBatches.isEmpty()) {
            EmptyStateCard(
                title = "No Alerts for ${selectedFilter.label}",
                subtitle = "All active batches in this timeframe are clear.",
                modifier = Modifier.padding(top = 16.dp)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(matchingBatches, key = { it.batch.id }) { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onOpenProduct(item.product.id) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, BorderSilver)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProductThumbnail(
                                    imageData = item.product.imageData,
                                    productName = item.product.name,
                                    modifier = Modifier.size(56.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = item.product.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Batch ${item.batch.batchNumber} • ${CurrencyFormatter.formatQuantity(item.batch.quantity, item.product.unit)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Exp: ${ExpiryCalculator.formatDate(item.expiryDate)}" +
                                            if (item.batch.location.isNotBlank()) " • ${item.batch.location}" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ExpiryStatusBadge(status = item.status)
                            }
                            if (item.status.isExpired && item.batch.quantity > 0.0) {
                                OutlinedButton(
                                    onClick = { onMarkExpired(item) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Write Off Expired Stock (${CurrencyFormatter.formatQuantity(item.batch.quantity, item.product.unit)})")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
