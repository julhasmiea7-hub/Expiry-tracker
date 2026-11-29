package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.BackupRecordEntity
import com.example.data.local.entity.BatchEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockTransactionEntity
import com.example.data.local.entity.UserEntity
import com.example.domain.BatchWithProduct
import com.example.domain.BatchWithStatus
import com.example.domain.CurrencyOption
import com.example.domain.DashboardMetrics
import com.example.domain.ExpiryCalculator
import com.example.domain.ProductWithBatches
import com.example.domain.StockMovementType
import com.example.security.PasswordHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID

class InventoryRepository(private val db: AppDatabase) {

    val activeUser: Flow<UserEntity?> = db.userDao().observeActiveUser()
    val categories: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    val settings: Flow<AppSettingsEntity> = db.appSettingsDao().observeSettings()
        .map { it ?: AppSettingsEntity() }
    val recentTransactions: Flow<List<StockTransactionEntity>> = db.stockTransactionDao().observeRecent()
    val recentActivities: Flow<List<ActivityLogEntity>> = db.activityLogDao().observeRecent()
    val backupRecords: Flow<List<BackupRecordEntity>> = db.backupRecordDao().observeAll()

    val productsWithBatches: Flow<List<ProductWithBatches>> = combine(
        db.productDao().observeAll(),
        db.batchDao().observeAll()
    ) { products, batches ->
        val batchesByProduct = batches.groupBy { it.productId }
        val today = LocalDate.now()
        products.map { product ->
            val mappedBatches = (batchesByProduct[product.id] ?: emptyList())
                .sortedBy { it.expiryDateEpochDay }
                .map { batch ->
                    BatchWithStatus(
                        batch = batch,
                        status = ExpiryCalculator.evaluate(batch.expiryDateEpochDay, today),
                        expiryDate = LocalDate.ofEpochDay(batch.expiryDateEpochDay)
                    )
                }
            ProductWithBatches(product = product, batches = mappedBatches)
        }
    }

    val dashboardMetrics: Flow<DashboardMetrics> = combine(
        productsWithBatches,
        recentActivities
    ) { products, activities ->
        val allBatches = products.flatMap { p ->
            p.batches.map { b ->
                BatchWithProduct(
                    product = p.product,
                    batch = b.batch,
                    status = b.status,
                    expiryDate = b.expiryDate
                )
            }
        }
        val activeNonZero = allBatches.filter { it.batch.quantity > 0.0 }
        val expiringSoon = activeNonZero.filter { !it.status.isExpired && it.status.daysRemaining in 0L..30L }
            .sortedBy { it.batch.expiryDateEpochDay }
        val expiredCount = activeNonZero.count { it.status.isExpired }

        DashboardMetrics(
            totalProducts = products.size,
            totalStockQuantity = products.sumOf { it.totalQuantity },
            expiringSoonCount = expiringSoon.size,
            expiredProductsCount = expiredCount,
            lowStockItemsCount = products.count { it.isLowStock },
            totalPurchaseValue = products.sumOf { it.totalPurchaseValue },
            potentialSellingValue = products.sumOf { it.potentialSellingValue },
            estimatedPotentialProfit = products.sumOf { it.estimatedPotentialProfit },
            upcomingBatches = expiringSoon.take(8),
            recentActivities = activities.take(10)
        )
    }

    fun observeProductDetail(productId: String): Flow<ProductWithBatches?> = combine(
        db.productDao().observeById(productId),
        db.batchDao().observeForProduct(productId)
    ) { product, batches ->
        product ?: return@combine null
        val today = LocalDate.now()
        ProductWithBatches(
            product = product,
            batches = batches.sortedBy { it.expiryDateEpochDay }.map { batch ->
                BatchWithStatus(
                    batch = batch,
                    status = ExpiryCalculator.evaluate(batch.expiryDateEpochDay, today),
                    expiryDate = LocalDate.ofEpochDay(batch.expiryDateEpochDay)
                )
            }
        )
    }

    fun observeTransactionsForProduct(productId: String): Flow<List<StockTransactionEntity>> =
        db.stockTransactionDao().observeForProduct(productId)

    // --- Authentication ---
    suspend fun hasRegisteredUser(): Boolean = db.userDao().countUsers() > 0

    suspend fun registerLocalUser(username: String, pinOrPassword: String, biometricEnabled: Boolean): UserEntity {
        val cleanName = username.trim()
        require(cleanName.length >= 2) { "Username must be at least 2 characters." }
        require(pinOrPassword.length >= 4) { "PIN or password must be at least 4 characters." }

        val hashed = PasswordHasher.hash(pinOrPassword)
        val user = UserEntity(
            username = cleanName,
            passwordHash = hashed.hashBase64,
            salt = hashed.saltBase64,
            iterations = hashed.iterations,
            biometricEnabled = biometricEnabled,
            isActive = true
        )
        db.withTransaction {
            db.userDao().upsertUser(user)
            val currentSettings = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
            db.appSettingsDao().upsert(
                currentSettings.copy(
                    biometricEnabled = biometricEnabled,
                    requireAuthOnLaunch = true,
                    updatedAt = System.currentTimeMillis()
                )
            )
            db.activityLogDao().insert(
                ActivityLogEntity(
                    action = "AUTH_SETUP",
                    entityType = "USER",
                    entityId = user.id,
                    details = "Created local profile '$cleanName'",
                    username = cleanName
                )
            )
        }
        return user
    }

    suspend fun verifyCredentials(username: String, secret: String): Boolean {
        val user = db.userDao().getActiveUser() ?: return false
        if (!user.username.equals(username.trim(), ignoreCase = true)) return false
        return PasswordHasher.verify(secret, user.passwordHash, user.salt, user.iterations)
    }

    suspend fun changePinOrPassword(currentSecret: String, newSecret: String): Result<Unit> {
        val user = db.userDao().getActiveUser()
            ?: return Result.failure(IllegalStateException("No local user profile found."))
        if (!PasswordHasher.verify(currentSecret, user.passwordHash, user.salt, user.iterations)) {
            return Result.failure(IllegalArgumentException("Current PIN/password is incorrect."))
        }
        if (newSecret.length < 4) {
            return Result.failure(IllegalArgumentException("New PIN/password must be at least 4 characters."))
        }
        val hashed = PasswordHasher.hash(newSecret)
        db.withTransaction {
            db.userDao().updateUser(
                user.copy(
                    passwordHash = hashed.hashBase64,
                    salt = hashed.saltBase64,
                    iterations = hashed.iterations,
                    updatedAt = System.currentTimeMillis()
                )
            )
            db.activityLogDao().insert(
                ActivityLogEntity(
                    action = "PIN_CHANGED",
                    entityType = "USER",
                    entityId = user.id,
                    details = "Updated local login PIN/password",
                    username = user.username
                )
            )
        }
        return Result.success(Unit)
    }

    // --- Categories ---
    suspend fun ensureCategory(name: String): CategoryEntity {
        val trimmed = name.trim().ifBlank { "Uncategorized" }
        val existing = db.categoryDao().findByName(trimmed)
        if (existing != null) return existing
        val created = CategoryEntity(name = trimmed)
        db.categoryDao().upsert(created)
        return created
    }

    // --- Products & Multi-Batch Creation ---
    suspend fun saveProductWithInitialBatch(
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
        // Initial batch fields (used on creation or if batchQuantity > 0)
        batchNumber: String,
        batchQuantity: Double,
        purchasePrice: Double,
        sellingPrice: Double,
        expiryDateEpochDay: Long,
        performedBy: String
    ): String {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Product name is required." }
        require(batchQuantity >= 0.0) { "Quantity cannot be negative." }
        require(purchasePrice >= 0.0 && sellingPrice >= 0.0) { "Prices cannot be negative." }

        val cleanBarcode = barcode?.trim()?.takeIf { it.isNotEmpty() }
        val category = ensureCategory(categoryName)
        val now = System.currentTimeMillis()
        val productId = existingProductId ?: UUID.randomUUID().toString()

        db.withTransaction {
            val existing = existingProductId?.let { db.productDao().getById(it) }
            val product = ProductEntity(
                id = productId,
                name = cleanName,
                barcode = cleanBarcode,
                brand = brand.trim(),
                categoryId = category.id,
                categoryName = category.name,
                unit = unit.trim().uppercase().ifBlank { "PCS" },
                imageData = imageData ?: existing?.imageData,
                lowStockThreshold = lowStockThreshold.coerceAtLeast(0.0),
                defaultSupplier = supplier.trim(),
                defaultLocation = location.trim(),
                notes = notes.trim(),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            db.productDao().upsert(product)

            if (existing == null) {
                val safeBatchNo = batchNumber.trim().ifBlank {
                    "B-${LocalDate.now().toString().replace("-", "")}"
                }
                val batch = BatchEntity(
                    productId = productId,
                    batchNumber = safeBatchNo,
                    quantity = batchQuantity,
                    purchasePrice = purchasePrice,
                    sellingPrice = sellingPrice,
                    expiryDateEpochDay = expiryDateEpochDay,
                    receivedDateEpochDay = LocalDate.now().toEpochDay(),
                    supplier = supplier.trim(),
                    location = location.trim(),
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now
                )
                db.batchDao().upsert(batch)

                if (batchQuantity > 0.0) {
                    db.stockTransactionDao().insert(
                        StockTransactionEntity(
                            productId = productId,
                            productName = cleanName,
                            batchId = batch.id,
                            batchNumber = safeBatchNo,
                            type = StockMovementType.ADD.name,
                            quantityDelta = batchQuantity,
                            previousQty = 0.0,
                            newQty = batchQuantity,
                            toLocation = location.trim(),
                            unitCost = purchasePrice,
                            reason = "Initial batch stock",
                            performedBy = performedBy
                        )
                    )
                }

                db.activityLogDao().insert(
                    ActivityLogEntity(
                        action = "CREATE_PRODUCT",
                        entityType = "PRODUCT",
                        entityId = productId,
                        details = "Added '$cleanName' (${batchQuantity} ${product.unit}, batch $safeBatchNo)",
                        username = performedBy
                    )
                )
            } else {
                db.activityLogDao().insert(
                    ActivityLogEntity(
                        action = "UPDATE_PRODUCT",
                        entityType = "PRODUCT",
                        entityId = productId,
                        details = "Updated product details for '$cleanName'",
                        username = performedBy
                    )
                )
            }
        }
        return productId
    }

    suspend fun addBatchToProduct(
        productId: String,
        batchNumber: String,
        quantity: Double,
        purchasePrice: Double,
        sellingPrice: Double,
        expiryDateEpochDay: Long,
        supplier: String,
        location: String,
        notes: String,
        performedBy: String
    ) {
        require(quantity > 0.0) { "Batch quantity must be greater than zero." }
        require(purchasePrice >= 0.0 && sellingPrice >= 0.0) { "Prices cannot be negative." }

        val product = db.productDao().getById(productId)
            ?: throw IllegalStateException("Product not found.")

        val now = System.currentTimeMillis()
        val safeBatchNo = batchNumber.trim().ifBlank {
            "B-${LocalDate.now().toString().replace("-", "")}-${(100..999).random()}"
        }

        // Never merge different expiry dates into one batch; always insert distinct batch record.
        val batch = BatchEntity(
            productId = productId,
            batchNumber = safeBatchNo,
            quantity = quantity,
            purchasePrice = purchasePrice,
            sellingPrice = sellingPrice,
            expiryDateEpochDay = expiryDateEpochDay,
            receivedDateEpochDay = LocalDate.now().toEpochDay(),
            supplier = supplier.trim(),
            location = location.trim(),
            notes = notes.trim(),
            createdAt = now,
            updatedAt = now
        )

        db.withTransaction {
            db.batchDao().upsert(batch)
            db.productDao().upsert(product.copy(updatedAt = now))
            db.stockTransactionDao().insert(
                StockTransactionEntity(
                    productId = productId,
                    productName = product.name,
                    batchId = batch.id,
                    batchNumber = safeBatchNo,
                    type = StockMovementType.ADD.name,
                    quantityDelta = quantity,
                    previousQty = 0.0,
                    newQty = quantity,
                    toLocation = location.trim(),
                    unitCost = purchasePrice,
                    reason = "New batch received (Exp ${ExpiryCalculator.formatDate(expiryDateEpochDay)})",
                    performedBy = performedBy
                )
            )
            db.activityLogDao().insert(
                ActivityLogEntity(
                    action = "ADD_BATCH",
                    entityType = "BATCH",
                    entityId = batch.id,
                    details = "Added batch $safeBatchNo (+$quantity ${product.unit}) to '${product.name}'",
                    username = performedBy
                )
            )
        }
    }

    suspend fun adjustBatchStock(
        batchId: String,
        movementType: StockMovementType,
        amount: Double,
        newLocation: String = "",
        reason: String = "",
        performedBy: String
    ): Result<Unit> {
        val batch = db.batchDao().getById(batchId)
            ?: return Result.failure(IllegalStateException("Batch not found."))
        val product = db.productDao().getById(batch.productId)
            ?: return Result.failure(IllegalStateException("Product not found."))

        val previousQty = batch.quantity
        var newQty = previousQty
        var delta = 0.0
        var updatedLocation = batch.location

        when (movementType) {
            StockMovementType.ADD -> {
                if (amount <= 0.0) return Result.failure(IllegalArgumentException("Enter a positive quantity."))
                delta = amount
                newQty = previousQty + amount
            }
            StockMovementType.REDUCE,
            StockMovementType.DAMAGED,
            StockMovementType.EXPIRED,
            StockMovementType.SOLD -> {
                if (amount <= 0.0) return Result.failure(IllegalArgumentException("Enter a positive quantity."))
                if (amount > previousQty) {
                    return Result.failure(IllegalArgumentException("Cannot reduce below 0. Available: $previousQty"))
                }
                delta = -amount
                newQty = previousQty - amount
            }
            StockMovementType.ADJUST -> {
                if (amount < 0.0) return Result.failure(IllegalArgumentException("Stock quantity cannot be negative."))
                delta = amount - previousQty
                newQty = amount
            }
            StockMovementType.TRANSFER -> {
                val targetLoc = newLocation.trim()
                if (targetLoc.isBlank()) return Result.failure(IllegalArgumentException("Destination location is required."))
                updatedLocation = targetLoc
                delta = 0.0
                newQty = previousQty
            }
        }

        val now = System.currentTimeMillis()
        db.withTransaction {
            db.batchDao().upsert(
                batch.copy(
                    quantity = newQty,
                    location = updatedLocation,
                    updatedAt = now
                )
            )
            db.productDao().upsert(product.copy(updatedAt = now))
            db.stockTransactionDao().insert(
                StockTransactionEntity(
                    productId = product.id,
                    productName = product.name,
                    batchId = batch.id,
                    batchNumber = batch.batchNumber,
                    type = movementType.name,
                    quantityDelta = delta,
                    previousQty = previousQty,
                    newQty = newQty,
                    fromLocation = if (movementType == StockMovementType.TRANSFER) batch.location else "",
                    toLocation = if (movementType == StockMovementType.TRANSFER) updatedLocation else batch.location,
                    unitCost = batch.purchasePrice,
                    reason = reason.trim().ifBlank { movementType.label },
                    performedBy = performedBy
                )
            )
            db.activityLogDao().insert(
                ActivityLogEntity(
                    action = movementType.name,
                    entityType = "BATCH",
                    entityId = batch.id,
                    details = "${movementType.label} on '${product.name}' (${batch.batchNumber}): $previousQty -> $newQty",
                    username = performedBy
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun deleteBatch(batchId: String, performedBy: String) {
        val batch = db.batchDao().getById(batchId) ?: return
        val product = db.productDao().getById(batch.productId)
        db.withTransaction {
            db.batchDao().deleteById(batchId)
            db.activityLogDao().insert(
                ActivityLogEntity(
                    action = "DELETE_BATCH",
                    entityType = "BATCH",
                    entityId = batchId,
                    details = "Deleted batch ${batch.batchNumber} of '${product?.name ?: "Product"}'",
                    username = performedBy
                )
            )
        }
    }

    suspend fun deleteProduct(productId: String, performedBy: String) {
        val product = db.productDao().getById(productId) ?: return
        db.withTransaction {
            db.productDao().deleteById(productId)
            db.activityLogDao().insert(
                ActivityLogEntity(
                    action = "DELETE_PRODUCT",
                    entityType = "PRODUCT",
                    entityId = productId,
                    details = "Deleted product '${product.name}' and all associated batches",
                    username = performedBy
                )
            )
        }
    }

    // --- Settings ---
    suspend fun updateCurrency(currency: CurrencyOption) {
        val current = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
        db.appSettingsDao().upsert(current.copy(currencyCode = currency.code, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        val current = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
        db.appSettingsDao().upsert(transform(current).copy(updatedAt = System.currentTimeMillis()))
    }
}
