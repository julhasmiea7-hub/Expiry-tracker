package com.example.domain

import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.entity.BatchEntity
import com.example.data.local.entity.ProductEntity
import java.time.LocalDate

enum class UnitType(val label: String) {
    PCS("PCS"),
    BOX("BOX"),
    PACK("PACK"),
    KG("KG"),
    GM("GM"),
    LTR("LTR"),
    ML("ML");

    companion object {
        fun fromString(value: String): UnitType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PCS
    }
}

enum class CurrencyOption(val code: String, val symbol: String, val displayName: String) {
    BDT("BDT", "৳", "Bangladeshi Taka (৳)"),
    USD("USD", "$", "US Dollar ($)");

    companion object {
        fun fromCode(code: String): CurrencyOption =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: BDT
    }
}

enum class ExpiryTier(val label: String) {
    SAFE("Safe"),
    UPCOMING("Upcoming"),
    WARNING("Warning"),
    CRITICAL("Critical"),
    EXPIRED("Expired")
}

data class ExpiryStatusInfo(
    val daysRemaining: Long,
    val tier: ExpiryTier,
    val badgeText: String,
    val isExpired: Boolean
)

enum class ExpiryFilter(val label: String) {
    ALL("All Products"),
    EXPIRING_30("30 Days"),
    EXPIRING_15("15 Days"),
    EXPIRING_7("7 Days"),
    EXPIRING_TOMORROW("Tomorrow"),
    EXPIRING_TODAY("Today"),
    EXPIRED("Expired")
}

enum class ProductSort(val label: String) {
    EXPIRY_ASC("Expiry Date (Soonest)"),
    QUANTITY_ASC("Quantity (Low to High)"),
    QUANTITY_DESC("Quantity (High to Low)"),
    NAME_ASC("Product Name (A–Z)")
}

enum class StockMovementType(val label: String, val reducesStock: Boolean) {
    ADD("Stock Added", false),
    REDUCE("Stock Reduced", true),
    ADJUST("Manual Adjustment", false),
    TRANSFER("Location Transfer", false),
    DAMAGED("Damaged Write-Off", true),
    EXPIRED("Expired Write-Off", true),
    SOLD("Sold / Dispatched", true);

    companion object {
        fun fromString(value: String): StockMovementType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ADJUST
    }
}

data class BatchWithStatus(
    val batch: BatchEntity,
    val status: ExpiryStatusInfo,
    val expiryDate: LocalDate
)

data class ProductWithBatches(
    val product: ProductEntity,
    val batches: List<BatchWithStatus>
) {
    val totalQuantity: Double
        get() = batches.sumOf { it.batch.quantity }

    val activeBatches: List<BatchWithStatus>
        get() = batches.filter { it.batch.quantity > 0.0 }

    val nextExpiringBatch: BatchWithStatus?
        get() = (activeBatches.ifEmpty { batches }).minByOrNull { it.batch.expiryDateEpochDay }

    val totalPurchaseValue: Double
        get() = batches.sumOf { it.batch.quantity * it.batch.purchasePrice }

    val potentialSellingValue: Double
        get() = batches.sumOf { it.batch.quantity * it.batch.sellingPrice }

    val estimatedPotentialProfit: Double
        get() = potentialSellingValue - totalPurchaseValue

    val isLowStock: Boolean
        get() = totalQuantity <= product.lowStockThreshold
}

data class DashboardMetrics(
    val totalProducts: Int = 0,
    val totalStockQuantity: Double = 0.0,
    val expiringSoonCount: Int = 0,
    val expiredProductsCount: Int = 0,
    val lowStockItemsCount: Int = 0,
    val totalPurchaseValue: Double = 0.0,
    val potentialSellingValue: Double = 0.0,
    val estimatedPotentialProfit: Double = 0.0,
    val upcomingBatches: List<BatchWithProduct> = emptyList(),
    val recentActivities: List<ActivityLogEntity> = emptyList()
)

data class BatchWithProduct(
    val product: ProductEntity,
    val batch: BatchEntity,
    val status: ExpiryStatusInfo,
    val expiryDate: LocalDate
)

sealed interface BarcodeLookupState {
    data object Idle : BarcodeLookupState
    data class Loading(val barcode: String) : BarcodeLookupState
    data class FoundLocal(val barcode: String, val productId: String, val productName: String) : BarcodeLookupState
    data class FoundOnline(val match: OpenFoodFactsMatch) : BarcodeLookupState
    data class NotFound(val barcode: String, val offline: Boolean) : BarcodeLookupState
}

data class OpenFoodFactsMatch(
    val barcode: String,
    val name: String,
    val brand: String,
    val category: String,
    val quantityText: String,
    val imageUrl: String?,
    val downloadedImageBytes: ByteArray?
)

data class BackupImportPreview(
    val fileName: String,
    val exportedAt: Long,
    val appVersion: String,
    val ownerCredit: String,
    val encrypted: Boolean,
    val categoryCount: Int,
    val productCount: Int,
    val batchCount: Int,
    val transactionCount: Int,
    val imageCount: Int,
    val duplicateProductCount: Int,
    val rawPayloadJson: String,
    val imagesByProductId: Map<String, ByteArray>
)
