package com.example.data.export

import android.content.Context
import android.util.Base64
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.BackupRecordEntity
import com.example.data.local.entity.BatchEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockTransactionEntity
import com.example.domain.BackupImportPreview
import com.example.security.BackupCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 1,
    val appName: String = "EXPIRY TRACKER PRO",
    val appVersion: String = "1.0.0",
    val ownerCredit: String = "Julhas Miea",
    val exportedAt: Long = System.currentTimeMillis(),
    val categories: List<CategoryBackupDto> = emptyList(),
    val products: List<ProductBackupDto> = emptyList(),
    val batches: List<BatchBackupDto> = emptyList(),
    val stockTransactions: List<StockTransactionBackupDto> = emptyList(),
    val activityLogs: List<ActivityLogBackupDto> = emptyList(),
    val settings: AppSettingsBackupDto? = null
)

@Serializable
data class CategoryBackupDto(
    val id: String,
    val name: String,
    val colorHex: String,
    val iconName: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class ProductBackupDto(
    val id: String,
    val name: String,
    val barcode: String? = null,
    val brand: String = "",
    val categoryId: String = "",
    val categoryName: String = "Uncategorized",
    val unit: String = "PCS",
    val imageBase64: String? = null,
    val hasImageFile: Boolean = false,
    val lowStockThreshold: Double = 5.0,
    val defaultSupplier: String = "",
    val defaultLocation: String = "",
    val notes: String = "",
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BatchBackupDto(
    val id: String,
    val productId: String,
    val batchNumber: String,
    val quantity: Double,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val expiryDateEpochDay: Long,
    val receivedDateEpochDay: Long,
    val supplier: String = "",
    val location: String = "",
    val notes: String = "",
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class StockTransactionBackupDto(
    val id: String,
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
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class ActivityLogBackupDto(
    val id: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val details: String,
    val username: String = "Local User",
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class AppSettingsBackupDto(
    val currencyCode: String,
    val alertDaysWarning: Int,
    val lowStockThresholdDefault: Double,
    val requireAuthOnLaunch: Boolean,
    val biometricEnabled: Boolean,
    val continuousScanEnabled: Boolean,
    val scannerBeepEnabled: Boolean,
    val scannerVibrationEnabled: Boolean
)

enum class RestoreMode {
    MERGE_SKIP_DUPLICATES,
    REPLACE_ALL
}

data class ExportedBackupFile(
    val file: File,
    val record: BackupRecordEntity
)

class BackupManager(
    private val context: Context,
    private val db: AppDatabase
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val fileStampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    suspend fun exportJsonBackup(): ExportedBackupFile = withContext(Dispatchers.IO) {
        val payload = buildSnapshot(embedImagesInJson = true)
        val rawJson = json.encodeToString(BackupPayload.serializer(), payload)
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val fileName = "ExpiryTrackerPro_Backup_${fileStampFormat.format(Date())}.json"
        val outFile = File(dir, fileName)
        outFile.writeText(rawJson, Charsets.UTF_8)

        val imageCount = payload.products.count { !it.imageBase64.isNullOrEmpty() }
        val record = BackupRecordEntity(
            fileName = fileName,
            format = "JSON",
            encrypted = false,
            productCount = payload.products.size,
            batchCount = payload.batches.size,
            imageCount = imageCount,
            fileSizeBytes = outFile.length(),
            notes = "Full JSON backup"
        )
        db.backupRecordDao().insert(record)
        ExportedBackupFile(outFile, record)
    }

    suspend fun exportZipBackup(encryptionPassword: String? = null): ExportedBackupFile =
        withContext(Dispatchers.IO) {
            val products = db.productDao().getAll()
            val payload = buildSnapshot(embedImagesInJson = false, rawProducts = products)
            val payloadJson = json.encodeToString(BackupPayload.serializer(), payload)

            val zipBuffer = ByteArrayOutputStream()
            var imageCount = 0
            ZipOutputStream(zipBuffer).use { zos ->
                zos.putNextEntry(ZipEntry("database.json"))
                zos.write(payloadJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                products.forEach { product ->
                    val img = product.imageData
                    if (img != null && img.isNotEmpty()) {
                        zos.putNextEntry(ZipEntry("images/${product.id}.jpg"))
                        zos.write(img)
                        zos.closeEntry()
                        imageCount++
                    }
                }
            }

            val rawZipBytes = zipBuffer.toByteArray()
            val isEncrypted = !encryptionPassword.isNullOrBlank()
            val finalBytes = if (isEncrypted) {
                BackupCrypto.encrypt(rawZipBytes, encryptionPassword!!)
            } else {
                rawZipBytes
            }

            val dir = File(context.filesDir, "backups").apply { mkdirs() }
            val ext = if (isEncrypted) "etp" else "zip"
            val fileName = "ExpiryTrackerPro_Backup_${fileStampFormat.format(Date())}.$ext"
            val outFile = File(dir, fileName)
            outFile.writeBytes(finalBytes)

            val record = BackupRecordEntity(
                fileName = fileName,
                format = if (isEncrypted) "ENCRYPTED_ZIP" else "ZIP",
                encrypted = isEncrypted,
                productCount = payload.products.size,
                batchCount = payload.batches.size,
                imageCount = imageCount,
                fileSizeBytes = outFile.length(),
                notes = if (isEncrypted) "AES-256 Encrypted ZIP + images" else "Full ZIP + images"
            )
            db.backupRecordDao().insert(record)
            ExportedBackupFile(outFile, record)
        }

    suspend fun inspectBackupBytes(
        fileName: String,
        rawBytes: ByteArray,
        decryptionPassword: String? = null
    ): BackupImportPreview = withContext(Dispatchers.IO) {
        val isEncrypted = BackupCrypto.isEncryptedBackup(rawBytes)
        val workingBytes = if (isEncrypted) {
            require(!decryptionPassword.isNullOrBlank()) {
                "ENCRYPTED_BACKUP_PASSWORD_REQUIRED"
            }
            BackupCrypto.decrypt(rawBytes, decryptionPassword!!)
        } else {
            rawBytes
        }

        val imagesMap = mutableMapOf<String, ByteArray>()
        val payloadJson: String

        if (isZipStream(workingBytes)) {
            var foundDbJson: String? = null
            ZipInputStream(ByteArrayInputStream(workingBytes)).use { zis ->
                var entry = zis.nextEntry
                var totalUncompressed = 0L
                val maxTotalBytes = 64L * 1024L * 1024L
                while (entry != null) {
                    val safeName = sanitizeZipEntryName(entry.name)
                    if (!entry.isDirectory && safeName != null) {
                        val content = readLimitedEntry(zis, maxTotalBytes - totalUncompressed)
                        totalUncompressed += content.size
                        if (safeName == "database.json") {
                            foundDbJson = content.toString(Charsets.UTF_8)
                        } else if (safeName.startsWith("images/") && safeName.endsWith(".jpg")) {
                            val productId = safeName.removePrefix("images/").removeSuffix(".jpg")
                            if (productId.isNotBlank() && !productId.contains("/")) {
                                imagesMap[productId] = content
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            payloadJson = foundDbJson
                ?: throw IllegalArgumentException("Backup archive does not contain database.json.")
        } else {
            payloadJson = workingBytes.toString(Charsets.UTF_8)
        }

        val payload = json.decodeFromString(BackupPayload.serializer(), payloadJson)
        if (payload.appName != "EXPIRY TRACKER PRO") {
            throw IllegalArgumentException("Unrecognized backup file header.")
        }

        // Extract inline base64 images if JSON backup
        payload.products.forEach { dto ->
            if (!dto.imageBase64.isNullOrBlank() && !imagesMap.containsKey(dto.id)) {
                runCatching {
                    imagesMap[dto.id] = Base64.decode(dto.imageBase64, Base64.DEFAULT)
                }
            }
        }

        val existingProducts = db.productDao().getAll()
        val existingIds = existingProducts.map { it.id }.toSet()
        val existingBarcodes = existingProducts.mapNotNull { it.barcode?.trim()?.takeIf(String::isNotBlank) }.toSet()
        val existingNames = existingProducts.map { it.name.trim().lowercase() }.toSet()

        val duplicateCount = payload.products.count { dto ->
            dto.id in existingIds ||
                (!dto.barcode.isNullOrBlank() && dto.barcode.trim() in existingBarcodes) ||
                dto.name.trim().lowercase() in existingNames
        }

        BackupImportPreview(
            fileName = fileName,
            exportedAt = payload.exportedAt,
            appVersion = payload.appVersion,
            ownerCredit = payload.ownerCredit,
            encrypted = isEncrypted,
            categoryCount = payload.categories.size,
            productCount = payload.products.size,
            batchCount = payload.batches.size,
            transactionCount = payload.stockTransactions.size,
            imageCount = imagesMap.size,
            duplicateProductCount = duplicateCount,
            rawPayloadJson = payloadJson,
            imagesByProductId = imagesMap
        )
    }

    suspend fun restoreFromPreview(
        preview: BackupImportPreview,
        mode: RestoreMode,
        performedBy: String
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val payload = json.decodeFromString(BackupPayload.serializer(), preview.rawPayloadJson)
        var restoredProducts = 0
        var restoredBatches = 0

        db.withTransaction {
            if (mode == RestoreMode.REPLACE_ALL) {
                db.batchDao().deleteAll()
                db.productDao().deleteAll()
                db.stockTransactionDao().deleteAll()
                db.activityLogDao().deleteAll()
                db.categoryDao().deleteAll()
            }

            val existingCategories = db.categoryDao().getAll().associateBy { it.name.lowercase() }
            val categoriesToInsert = payload.categories.filter {
                mode == RestoreMode.REPLACE_ALL || !existingCategories.containsKey(it.name.lowercase())
            }.map {
                CategoryEntity(
                    id = it.id,
                    name = it.name,
                    colorHex = it.colorHex,
                    iconName = it.iconName,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            }
            if (categoriesToInsert.isNotEmpty()) {
                db.categoryDao().insertAll(categoriesToInsert)
            }

            val existingProducts = db.productDao().getAll()
            val existingIds = existingProducts.map { it.id }.toSet()
            val existingBarcodes = existingProducts.mapNotNull { it.barcode?.trim()?.takeIf(String::isNotBlank) }.toSet()

            val skippedProductIds = mutableSetOf<String>()
            val productsToInsert = mutableListOf<ProductEntity>()

            payload.products.forEach { dto ->
                val isDuplicate = mode == RestoreMode.MERGE_SKIP_DUPLICATES && (
                    dto.id in existingIds ||
                        (!dto.barcode.isNullOrBlank() && dto.barcode.trim() in existingBarcodes)
                    )
                if (isDuplicate) {
                    skippedProductIds.add(dto.id)
                } else {
                    val imgBytes = preview.imagesByProductId[dto.id]
                        ?: dto.imageBase64?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
                    productsToInsert.add(
                        ProductEntity(
                            id = dto.id,
                            name = dto.name,
                            barcode = dto.barcode,
                            brand = dto.brand,
                            categoryId = dto.categoryId,
                            categoryName = dto.categoryName,
                            unit = dto.unit,
                            imageData = imgBytes,
                            lowStockThreshold = dto.lowStockThreshold,
                            defaultSupplier = dto.defaultSupplier,
                            defaultLocation = dto.defaultLocation,
                            notes = dto.notes,
                            createdAt = dto.createdAt,
                            updatedAt = dto.updatedAt
                        )
                    )
                }
            }
            if (productsToInsert.isNotEmpty()) {
                db.productDao().upsertAll(productsToInsert)
                restoredProducts = productsToInsert.size
            }

            val existingBatchIds = db.batchDao().getAll().map { it.id }.toSet()
            val batchesToInsert = payload.batches.filter { dto ->
                dto.productId !in skippedProductIds &&
                    (mode == RestoreMode.REPLACE_ALL || dto.id !in existingBatchIds)
            }.map { dto ->
                BatchEntity(
                    id = dto.id,
                    productId = dto.productId,
                    batchNumber = dto.batchNumber,
                    quantity = dto.quantity.coerceAtLeast(0.0),
                    purchasePrice = dto.purchasePrice,
                    sellingPrice = dto.sellingPrice,
                    expiryDateEpochDay = dto.expiryDateEpochDay,
                    receivedDateEpochDay = dto.receivedDateEpochDay,
                    supplier = dto.supplier,
                    location = dto.location,
                    notes = dto.notes,
                    createdAt = dto.createdAt,
                    updatedAt = dto.updatedAt
                )
            }
            if (batchesToInsert.isNotEmpty()) {
                db.batchDao().upsertAll(batchesToInsert)
                restoredBatches = batchesToInsert.size
            }

            val existingTxIds = db.stockTransactionDao().getAll().map { it.id }.toSet()
            val txToInsert = payload.stockTransactions.filter { dto ->
                mode == RestoreMode.REPLACE_ALL || dto.id !in existingTxIds
            }.map { dto ->
                StockTransactionEntity(
                    id = dto.id,
                    productId = dto.productId,
                    productName = dto.productName,
                    batchId = dto.batchId,
                    batchNumber = dto.batchNumber,
                    type = dto.type,
                    quantityDelta = dto.quantityDelta,
                    previousQty = dto.previousQty,
                    newQty = dto.newQty,
                    fromLocation = dto.fromLocation,
                    toLocation = dto.toLocation,
                    unitCost = dto.unitCost,
                    reason = dto.reason,
                    performedBy = dto.performedBy,
                    createdAt = dto.createdAt,
                    updatedAt = dto.updatedAt
                )
            }
            if (txToInsert.isNotEmpty()) {
                db.stockTransactionDao().insertAll(txToInsert)
            }

            if (mode == RestoreMode.REPLACE_ALL && payload.settings != null) {
                val current = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
                db.appSettingsDao().upsert(
                    current.copy(
                        currencyCode = payload.settings.currencyCode,
                        alertDaysWarning = payload.settings.alertDaysWarning,
                        lowStockThresholdDefault = payload.settings.lowStockThresholdDefault,
                        continuousScanEnabled = payload.settings.continuousScanEnabled,
                        scannerBeepEnabled = payload.settings.scannerBeepEnabled,
                        scannerVibrationEnabled = payload.settings.scannerVibrationEnabled,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }

            db.activityLogDao().insert(
                ActivityLogEntity(
                    action = "RESTORE_BACKUP",
                    entityType = "BACKUP",
                    entityId = UUID.randomUUID().toString(),
                    details = "Restored ${preview.fileName} (${mode.name}): $restoredProducts products, $restoredBatches batches",
                    username = performedBy
                )
            )
            db.backupRecordDao().insert(
                BackupRecordEntity(
                    fileName = preview.fileName,
                    format = "RESTORED_${if (preview.encrypted) "ENC_ZIP" else "ARCHIVE"}",
                    encrypted = preview.encrypted,
                    productCount = restoredProducts,
                    batchCount = restoredBatches,
                    imageCount = preview.imageCount,
                    notes = "Imported via ${mode.name}"
                )
            )
        }

        restoredProducts to restoredBatches
    }

    private suspend fun buildSnapshot(
        embedImagesInJson: Boolean,
        rawProducts: List<ProductEntity>? = null
    ): BackupPayload {
        val categories = db.categoryDao().getAll()
        val products = rawProducts ?: db.productDao().getAll()
        val batches = db.batchDao().getAll()
        val txs = db.stockTransactionDao().getAll()
        val logs = db.activityLogDao().getAll()
        val settings = db.appSettingsDao().getSettings() ?: AppSettingsEntity()

        return BackupPayload(
            exportedAt = System.currentTimeMillis(),
            categories = categories.map {
                CategoryBackupDto(it.id, it.name, it.colorHex, it.iconName, it.createdAt, it.updatedAt)
            },
            products = products.map { p ->
                val hasImg = p.imageData != null && p.imageData.isNotEmpty()
                ProductBackupDto(
                    id = p.id,
                    name = p.name,
                    barcode = p.barcode,
                    brand = p.brand,
                    categoryId = p.categoryId,
                    categoryName = p.categoryName,
                    unit = p.unit,
                    imageBase64 = if (embedImagesInJson && hasImg) {
                        Base64.encodeToString(p.imageData, Base64.NO_WRAP)
                    } else null,
                    hasImageFile = hasImg,
                    lowStockThreshold = p.lowStockThreshold,
                    defaultSupplier = p.defaultSupplier,
                    defaultLocation = p.defaultLocation,
                    notes = p.notes,
                    createdAt = p.createdAt,
                    updatedAt = p.updatedAt
                )
            },
            batches = batches.map { b ->
                BatchBackupDto(
                    id = b.id,
                    productId = b.productId,
                    batchNumber = b.batchNumber,
                    quantity = b.quantity,
                    purchasePrice = b.purchasePrice,
                    sellingPrice = b.sellingPrice,
                    expiryDateEpochDay = b.expiryDateEpochDay,
                    receivedDateEpochDay = b.receivedDateEpochDay,
                    supplier = b.supplier,
                    location = b.location,
                    notes = b.notes,
                    createdAt = b.createdAt,
                    updatedAt = b.updatedAt
                )
            },
            stockTransactions = txs.map { t ->
                StockTransactionBackupDto(
                    id = t.id,
                    productId = t.productId,
                    productName = t.productName,
                    batchId = t.batchId,
                    batchNumber = t.batchNumber,
                    type = t.type,
                    quantityDelta = t.quantityDelta,
                    previousQty = t.previousQty,
                    newQty = t.newQty,
                    fromLocation = t.fromLocation,
                    toLocation = t.toLocation,
                    unitCost = t.unitCost,
                    reason = t.reason,
                    performedBy = t.performedBy,
                    createdAt = t.createdAt,
                    updatedAt = t.updatedAt
                )
            },
            activityLogs = logs.map { l ->
                ActivityLogBackupDto(
                    id = l.id,
                    action = l.action,
                    entityType = l.entityType,
                    entityId = l.entityId,
                    details = l.details,
                    username = l.username,
                    createdAt = l.createdAt,
                    updatedAt = l.updatedAt
                )
            },
            settings = AppSettingsBackupDto(
                currencyCode = settings.currencyCode,
                alertDaysWarning = settings.alertDaysWarning,
                lowStockThresholdDefault = settings.lowStockThresholdDefault,
                requireAuthOnLaunch = settings.requireAuthOnLaunch,
                biometricEnabled = settings.biometricEnabled,
                continuousScanEnabled = settings.continuousScanEnabled,
                scannerBeepEnabled = settings.scannerBeepEnabled,
                scannerVibrationEnabled = settings.scannerVibrationEnabled
            )
        )
    }

    private fun isZipStream(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    private fun sanitizeZipEntryName(name: String): String? {
        val normalized = name.replace('\\', '/').trimStart('/')
        if (normalized.contains("..") || normalized.isEmpty()) return null
        return normalized
    }

    private fun readLimitedEntry(zis: ZipInputStream, maxRemaining: Long): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var read: Int
        var total = 0L
        while (zis.read(chunk).also { read = it } != -1) {
            total += read
            if (total > maxRemaining) {
                throw SecurityException("Backup archive exceeds safe size limits.")
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }
}
