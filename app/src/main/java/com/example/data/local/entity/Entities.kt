package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val username: String,
    val passwordHash: String,
    val salt: String,
    val iterations: Int,
    val biometricEnabled: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class CategoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorHex: String = "#059669",
    val iconName: String = "category",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["barcode"]),
        Index(value = ["categoryId"]),
        Index(value = ["name"])
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val barcode: String? = null,
    val brand: String = "",
    val categoryId: String = "",
    val categoryName: String = "Uncategorized",
    val unit: String = "PCS",
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val imageData: ByteArray? = null,
    val lowStockThreshold: Double = 5.0,
    val defaultSupplier: String = "",
    val defaultLocation: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProductEntity) return false
        return id == other.id &&
            name == other.name &&
            barcode == other.barcode &&
            brand == other.brand &&
            categoryId == other.categoryId &&
            categoryName == other.categoryName &&
            unit == other.unit &&
            imageData.contentEquals(other.imageData) &&
            lowStockThreshold == other.lowStockThreshold &&
            defaultSupplier == other.defaultSupplier &&
            defaultLocation == other.defaultLocation &&
            notes == other.notes &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + (barcode?.hashCode() ?: 0)
        result = 31 * result + brand.hashCode()
        result = 31 * result + categoryId.hashCode()
        result = 31 * result + categoryName.hashCode()
        result = 31 * result + unit.hashCode()
        result = 31 * result + (imageData?.contentHashCode() ?: 0)
        result = 31 * result + lowStockThreshold.hashCode()
        result = 31 * result + defaultSupplier.hashCode()
        result = 31 * result + defaultLocation.hashCode()
        result = 31 * result + notes.hashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        return result
    }
}

@Entity(
    tableName = "batches",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["expiryDateEpochDay"])
    ]
)
data class BatchEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val productId: String,
    val batchNumber: String,
    val quantity: Double,
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val expiryDateEpochDay: Long,
    val receivedDateEpochDay: Long,
    val supplier: String = "",
    val location: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "stock_transactions",
    indices = [
        Index(value = ["productId"]),
        Index(value = ["batchId"]),
        Index(value = ["createdAt"])
    ]
)
data class StockTransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val productId: String,
    val productName: String,
    val batchId: String,
    val batchNumber: String,
    val type: String,
    val quantityDelta: Double,
    val previousQty: Double,
    val newQty: Double,
    val fromLocation: String = "",
    val toLocation: String = "",
    val unitCost: Double = 0.0,
    val reason: String = "",
    val performedBy: String = "Local User",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "activity_logs",
    indices = [Index(value = ["createdAt"])]
)
data class ActivityLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val action: String,
    val entityType: String,
    val entityId: String,
    val details: String,
    val username: String = "Local User",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: String = "default",
    val currencyCode: String = "BDT",
    val alertDaysWarning: Int = 30,
    val lowStockThresholdDefault: Double = 5.0,
    val requireAuthOnLaunch: Boolean = true,
    val biometricEnabled: Boolean = false,
    val continuousScanEnabled: Boolean = false,
    val scannerBeepEnabled: Boolean = true,
    val scannerVibrationEnabled: Boolean = true,
    val firebaseSyncEnabled: Boolean = false,
    val firebaseProjectHint: String = "",
    val lastCloudSyncAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "backup_records",
    indices = [Index(value = ["createdAt"])]
)
data class BackupRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val format: String,
    val encrypted: Boolean = false,
    val productCount: Int = 0,
    val batchCount: Int = 0,
    val imageCount: Int = 0,
    val fileSizeBytes: Long = 0L,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
