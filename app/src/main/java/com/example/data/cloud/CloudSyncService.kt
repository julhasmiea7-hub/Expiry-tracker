package com.example.data.cloud

import android.util.Log
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.ProductEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CloudVaultSummary(
    val cloudProductCount: Int = 0,
    val cloudBatchCount: Int = 0,
    val cloudImageCount: Int = 0,
    val isPendingWrites: Boolean = false,
    val isFromCache: Boolean = false,
    val errorMessage: String? = null
)

data class CloudSyncStatus(
    val isConfigured: Boolean,
    val isEnabled: Boolean,
    val signedInAccount: String?,
    val lastSyncTimestamp: Long?,
    val statusMessage: String,
    val cloudProductCount: Int = 0,
    val cloudBatchCount: Int = 0,
    val cloudImageCount: Int = 0
)

sealed interface CloudSyncResult {
    data class NotConfigured(val reason: String) : CloudSyncResult
    data class Success(val syncedRecords: Int, val serverTimestamp: Long, val message: String = "") : CloudSyncResult
    data class ConflictDetected(
        val direction: SyncDirection,
        val conflictingItems: List<String>
    ) : CloudSyncResult
    data class Error(val message: String) : CloudSyncResult
}

enum class SyncDirection {
    PUSH_TO_CLOUD,
    PULL_FROM_CLOUD
}

interface CloudSyncService {
    fun getStatus(
        enabledInSettings: Boolean,
        lastSyncAt: Long?,
        summary: CloudVaultSummary = CloudVaultSummary()
    ): CloudSyncStatus

    fun observeCloudSummary(userId: String): Flow<CloudVaultSummary>
    suspend fun testConnection(): Result<CloudSyncResult>
    suspend fun pushBackupSnapshot(forceOverwriteConflicts: Boolean = false): Result<CloudSyncResult>
    suspend fun pullFromCloud(overwriteNewerLocal: Boolean = false): Result<CloudSyncResult>
    suspend fun deleteProductFromCloud(productId: String)
}

private data class ImageUploadOutcome(
    val storagePath: String?,
    val sizeBytes: Long?,
    val uploaded: Boolean = false,
    val warning: Boolean = false
)

class FirebaseCloudSyncService(
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val roomDb: AppDatabase
) : CloudSyncService {

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In required for Firebase cloud sync.")

    private fun productImageStoragePath(userId: String, productId: String): String =
        "users/$userId/product_images/$productId.jpg"

    override fun getStatus(
        enabledInSettings: Boolean,
        lastSyncAt: Long?,
        summary: CloudVaultSummary
    ): CloudSyncStatus {
        val currentUser = Firebase.auth.currentUser
        val emailOrUid = currentUser?.email?.takeIf { it.isNotBlank() } ?: currentUser?.uid
        val message = when {
            currentUser == null -> "Sign in with Google to activate Cloud Firestore & Firebase Storage image sync."
            summary.errorMessage != null -> "Cloud listener warning: ${summary.errorMessage}"
            else -> buildString {
                append(
                    "Connected (${summary.cloudProductCount} products, ${summary.cloudBatchCount} batches, " +
                        "${summary.cloudImageCount} cloud photos)"
                )
                if (summary.isPendingWrites) append(" • Syncing pending changes...")
            }
        }
        return CloudSyncStatus(
            isConfigured = true,
            isEnabled = enabledInSettings && currentUser != null,
            signedInAccount = emailOrUid,
            lastSyncTimestamp = lastSyncAt,
            statusMessage = message,
            cloudProductCount = summary.cloudProductCount,
            cloudBatchCount = summary.cloudBatchCount,
            cloudImageCount = summary.cloudImageCount
        )
    }

    override fun observeCloudSummary(userId: String): Flow<CloudVaultSummary> {
        val productsRef = firestore.collection("users/$userId/products")
        val batchesRef = firestore.collection("users/$userId/batches")

        val productsFlow = productsRef.snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val docs = snapshot.documents.mapNotNull {
                    it.toObject(FirestoreProduct::class.java, ServerTimestampBehavior.ESTIMATE)
                }
                val photoCount = docs.count { !it.imageStoragePath.isNullOrBlank() || !it.imageBase64.isNullOrBlank() }
                Quad(docs.size, photoCount, snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val json = buildFirestoreErrorJson(e, OperationType.LIST, "users/$userId/products")
                throw RuntimeException(json.toString(), e)
            }

        val batchesFlow = batchesRef.snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val count = snapshot.documents.count {
                    it.toObject(FirestoreBatch::class.java, ServerTimestampBehavior.ESTIMATE) != null
                }
                Triple(count, snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val json = buildFirestoreErrorJson(e, OperationType.LIST, "users/$userId/batches")
                throw RuntimeException(json.toString(), e)
            }

        return combine(productsFlow, batchesFlow) { p, b ->
            CloudVaultSummary(
                cloudProductCount = p.first,
                cloudBatchCount = b.first,
                cloudImageCount = p.second,
                isPendingWrites = p.third || b.second,
                isFromCache = p.fourth && b.third
            )
        }.catch { e ->
            if (e is CancellationException) throw e
            emit(CloudVaultSummary(errorMessage = e.message ?: "Unable to reach Cloud Firestore."))
        }
    }

    override suspend fun testConnection(): Result<CloudSyncResult> {
        val uid = runCatching { requireUserId() }.getOrElse {
            return Result.success(CloudSyncResult.NotConfigured(it.message ?: "Sign in required."))
        }
        val path = "users/$uid/products"
        return try {
            val snap = firestore.collection(path).get().await()
            val batchesSnap = firestore.collection("users/$uid/batches").get().await()
            val photoCount = snap.documents.mapNotNull {
                it.toObject(FirestoreProduct::class.java, ServerTimestampBehavior.ESTIMATE)
            }.count { !it.imageStoragePath.isNullOrBlank() || !it.imageBase64.isNullOrBlank() }
            Result.success(
                CloudSyncResult.Success(
                    syncedRecords = snap.size() + batchesSnap.size(),
                    serverTimestamp = System.currentTimeMillis(),
                    message = "Cloud connected (${snap.size()} products, ${batchesSnap.size()} batches, $photoCount cloud photos)."
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val json = buildFirestoreErrorJson(e, OperationType.LIST, path)
            Result.failure(RuntimeException("Firestore Error: $json", e))
        }
    }

    override suspend fun pushBackupSnapshot(forceOverwriteConflicts: Boolean): Result<CloudSyncResult> {
        val uid = runCatching { requireUserId() }.getOrElse {
            return Result.success(CloudSyncResult.NotConfigured(it.message ?: "Sign in required."))
        }
        val basePath = "users/$uid"
        return try {
            val localCategories = roomDb.categoryDao().getAll().filter { isValidFirestoreDocId(it.id) }
            val localProducts = roomDb.productDao().getAll().filter { isValidFirestoreDocId(it.id) }
            val localBatches = roomDb.batchDao().getAll().filter {
                isValidFirestoreDocId(it.id) && isValidFirestoreDocId(it.productId)
            }
            val localTxs = roomDb.stockTransactionDao().getAll().filter {
                isValidFirestoreDocId(it.id) && isValidFirestoreDocId(it.productId) && isValidFirestoreDocId(it.batchId)
            }

            val remoteCategories = firestore.collection("$basePath/categories").get().await()
                .documents.mapNotNull { it.toObject(FirestoreCategory::class.java, ServerTimestampBehavior.ESTIMATE) }
                .associateBy { it.id }
            val remoteProducts = firestore.collection("$basePath/products").get().await()
                .documents.mapNotNull { it.toObject(FirestoreProduct::class.java, ServerTimestampBehavior.ESTIMATE) }
                .associateBy { it.id }
            val remoteBatches = firestore.collection("$basePath/batches").get().await()
                .documents.mapNotNull { it.toObject(FirestoreBatch::class.java, ServerTimestampBehavior.ESTIMATE) }
                .associateBy { it.id }
            val remoteTxIds = firestore.collection("$basePath/stockTransactions").get().await()
                .documents.map { it.id }.toSet()

            if (!forceOverwriteConflicts) {
                val conflicts = mutableListOf<String>()
                localProducts.forEach { lp ->
                    val rp = remoteProducts[lp.id]
                    if (rp != null && rp.clientUpdatedAt > lp.updatedAt) {
                        conflicts += "Product: ${lp.name}"
                    }
                }
                localBatches.forEach { lb ->
                    val rb = remoteBatches[lb.id]
                    if (rb != null && rb.clientUpdatedAt > lb.updatedAt) {
                        conflicts += "Batch: ${lb.batchNumber}"
                    }
                }
                if (conflicts.isNotEmpty()) {
                    return Result.success(
                        CloudSyncResult.ConflictDetected(
                            direction = SyncDirection.PUSH_TO_CLOUD,
                            conflictingItems = conflicts
                        )
                    )
                }
            }

            var syncedCount = 0
            var syncedPhotoCount = 0
            var storageWarnings = 0

            for (cat in localCategories) {
                val docRef = firestore.collection("$basePath/categories").document(cat.id)
                val model = cat.toFirestoreModel(uid)
                val existing = remoteCategories[cat.id]
                if (existing == null) {
                    docRef.set(model.toCreateMap(uid)).await()
                    syncedCount++
                } else if (forceOverwriteConflicts || cat.updatedAt > existing.clientUpdatedAt) {
                    docRef.update(model.toUpdateMap()).await()
                    syncedCount++
                }
            }

            for (prod in localProducts) {
                val docRef = firestore.collection("$basePath/products").document(prod.id)
                val existing = remoteProducts[prod.id]
                val imageOutcome = syncProductImageToStorage(uid, prod, existing, forceOverwriteConflicts)
                if (imageOutcome.uploaded) syncedPhotoCount++
                if (imageOutcome.warning) storageWarnings++

                val model = prod.toFirestoreModel(
                    userId = uid,
                    imageStoragePath = imageOutcome.storagePath,
                    imageSizeBytes = imageOutcome.sizeBytes
                )
                val needsStorageBackfill = existing != null &&
                    !imageOutcome.storagePath.isNullOrBlank() &&
                    existing.imageStoragePath != imageOutcome.storagePath

                if (existing == null) {
                    docRef.set(model.toCreateMap(uid)).await()
                    syncedCount++
                } else if (forceOverwriteConflicts || prod.updatedAt > existing.clientUpdatedAt || needsStorageBackfill) {
                    docRef.update(model.toUpdateMap()).await()
                    syncedCount++
                }
            }

            for (batch in localBatches) {
                val docRef = firestore.collection("$basePath/batches").document(batch.id)
                val model = batch.toFirestoreModel(uid)
                val existing = remoteBatches[batch.id]
                if (existing == null) {
                    docRef.set(model.toCreateMap(uid)).await()
                    syncedCount++
                } else if (forceOverwriteConflicts || batch.updatedAt > existing.clientUpdatedAt) {
                    docRef.update(model.toUpdateMap()).await()
                    syncedCount++
                }
            }

            for (tx in localTxs) {
                if (tx.id !in remoteTxIds) {
                    val docRef = firestore.collection("$basePath/stockTransactions").document(tx.id)
                    docRef.set(tx.toFirestoreModel(uid).toCreateMap(uid)).await()
                    syncedCount++
                }
            }

            val now = System.currentTimeMillis()
            val settings = roomDb.appSettingsDao().getSettings() ?: AppSettingsEntity()
            roomDb.appSettingsDao().upsert(
                settings.copy(
                    firebaseSyncEnabled = true,
                    lastCloudSyncAt = now,
                    updatedAt = now
                )
            )
            roomDb.activityLogDao().insert(
                ActivityLogEntity(
                    action = "CLOUD_SYNC_PUSH",
                    entityType = "CLOUD",
                    entityId = uid,
                    details = "Synced $syncedCount record(s) & $syncedPhotoCount photo(s) to Firebase cloud",
                    username = Firebase.auth.currentUser?.email ?: "Cloud User"
                )
            )

            val summaryMsg = buildString {
                if (syncedCount == 0 && syncedPhotoCount == 0) {
                    append("Cloud inventory & photos are already up to date.")
                } else {
                    append("Synced $syncedCount record(s)")
                    if (syncedPhotoCount > 0) append(" and $syncedPhotoCount photo(s)")
                    append(" to Firebase.")
                }
                if (storageWarnings > 0) {
                    append(" ($storageWarnings photo(s) kept inline/local — enable Firebase Storage & apply storage.rules in Firebase Console.)")
                }
            }

            Result.success(
                CloudSyncResult.Success(
                    syncedRecords = syncedCount + syncedPhotoCount,
                    serverTimestamp = now,
                    message = summaryMsg
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val json = buildFirestoreErrorJson(e, OperationType.WRITE, basePath)
            Result.failure(RuntimeException("Firestore Error: $json", e))
        }
    }

    override suspend fun pullFromCloud(overwriteNewerLocal: Boolean): Result<CloudSyncResult> {
        val uid = runCatching { requireUserId() }.getOrElse {
            return Result.success(CloudSyncResult.NotConfigured(it.message ?: "Sign in required."))
        }
        val basePath = "users/$uid"
        return try {
            val remoteCategories = firestore.collection("$basePath/categories").get().await()
                .documents.mapNotNull { it.toObject(FirestoreCategory::class.java, ServerTimestampBehavior.ESTIMATE) }
            val remoteProducts = firestore.collection("$basePath/products").get().await()
                .documents.mapNotNull { it.toObject(FirestoreProduct::class.java, ServerTimestampBehavior.ESTIMATE) }
            val remoteBatches = firestore.collection("$basePath/batches").get().await()
                .documents.mapNotNull { it.toObject(FirestoreBatch::class.java, ServerTimestampBehavior.ESTIMATE) }
            val remoteTxs = firestore.collection("$basePath/stockTransactions").get().await()
                .documents.mapNotNull { it.toObject(FirestoreStockTransaction::class.java, ServerTimestampBehavior.ESTIMATE) }

            val localProductsById = roomDb.productDao().getAll().associateBy { it.id }
            val localBatchesById = roomDb.batchDao().getAll().associateBy { it.id }
            val localCategoriesById = roomDb.categoryDao().getAll().associateBy { it.id }
            val localTxIds = roomDb.stockTransactionDao().getAll().map { it.id }.toSet()

            if (!overwriteNewerLocal) {
                val conflicts = mutableListOf<String>()
                remoteProducts.forEach { rp ->
                    val lp = localProductsById[rp.id]
                    if (lp != null && lp.updatedAt > rp.clientUpdatedAt) {
                        conflicts += "Product: ${lp.name}"
                    }
                }
                remoteBatches.forEach { rb ->
                    val lb = localBatchesById[rb.id]
                    if (lb != null && lb.updatedAt > rb.clientUpdatedAt) {
                        conflicts += "Batch: ${lb.batchNumber}"
                    }
                }
                if (conflicts.isNotEmpty()) {
                    return Result.success(
                        CloudSyncResult.ConflictDetected(
                            direction = SyncDirection.PULL_FROM_CLOUD,
                            conflictingItems = conflicts
                        )
                    )
                }
            }

            // Download product photos from Firebase Storage before starting Room transaction
            val downloadedPhotos = mutableMapOf<String, ByteArray>()
            var restoredPhotoCount = 0
            for (rp in remoteProducts) {
                val lp = localProductsById[rp.id]
                val shouldApplyProduct = lp == null || overwriteNewerLocal || rp.clientUpdatedAt >= lp.updatedAt
                val missingLocalBlob = lp != null && (lp.imageData == null || lp.imageData.isEmpty())
                if ((shouldApplyProduct || missingLocalBlob) && !rp.imageStoragePath.isNullOrBlank()) {
                    val bytes = downloadProductImageFromStorage(rp.imageStoragePath)
                    if (bytes != null && bytes.isNotEmpty()) {
                        downloadedPhotos[rp.id] = bytes
                        restoredPhotoCount++
                    }
                }
            }

            var appliedCount = 0
            roomDb.withTransaction {
                remoteCategories.forEach { rc ->
                    val lc = localCategoriesById[rc.id]
                    if (lc == null || overwriteNewerLocal || rc.clientUpdatedAt >= lc.updatedAt) {
                        val existingByName = roomDb.categoryDao().findByName(rc.name)
                        if (existingByName == null || existingByName.id == rc.id) {
                            roomDb.categoryDao().upsert(rc.toRoomEntity())
                            appliedCount++
                        }
                    }
                }

                val restoredProductIds = localProductsById.keys.toMutableSet()
                remoteProducts.forEach { rp ->
                    val lp = localProductsById[rp.id]
                    val downloaded = downloadedPhotos[rp.id]
                    val shouldApply = lp == null || overwriteNewerLocal || rp.clientUpdatedAt >= lp.updatedAt
                    if (shouldApply) {
                        val entity = rp.toRoomEntity(downloadedStorageBytes = downloaded)
                        val merged = if (entity.imageData == null && lp?.imageData != null) {
                            entity.copy(imageData = lp.imageData)
                        } else {
                            entity
                        }
                        roomDb.productDao().upsert(merged)
                        restoredProductIds.add(merged.id)
                        appliedCount++
                    } else if (downloaded != null && lp != null && (lp.imageData == null || lp.imageData.isEmpty())) {
                        roomDb.productDao().upsert(lp.copy(imageData = downloaded))
                        appliedCount++
                    }
                }

                remoteBatches.forEach { rb ->
                    if (rb.productId in restoredProductIds) {
                        val lb = localBatchesById[rb.id]
                        if (lb == null || overwriteNewerLocal || rb.clientUpdatedAt >= lb.updatedAt) {
                            roomDb.batchDao().upsert(rb.toRoomEntity())
                            appliedCount++
                        }
                    }
                }

                remoteTxs.forEach { rtx ->
                    if (rtx.id !in localTxIds) {
                        roomDb.stockTransactionDao().insert(rtx.toRoomEntity())
                        appliedCount++
                    }
                }

                val now = System.currentTimeMillis()
                val settings = roomDb.appSettingsDao().getSettings() ?: AppSettingsEntity()
                roomDb.appSettingsDao().upsert(
                    settings.copy(
                        firebaseSyncEnabled = true,
                        lastCloudSyncAt = now,
                        updatedAt = now
                    )
                )
                roomDb.activityLogDao().insert(
                    ActivityLogEntity(
                        action = "CLOUD_SYNC_PULL",
                        entityType = "CLOUD",
                        entityId = uid,
                        details = "Restored $appliedCount record(s) & $restoredPhotoCount photo(s) into offline BLOB vault",
                        username = Firebase.auth.currentUser?.email ?: "Cloud User"
                    )
                )
            }

            Result.success(
                CloudSyncResult.Success(
                    syncedRecords = appliedCount,
                    serverTimestamp = System.currentTimeMillis(),
                    message = if (restoredPhotoCount > 0) {
                        "Restored $appliedCount record(s) and $restoredPhotoCount photo(s) for offline access."
                    } else {
                        "Restored $appliedCount record(s) from Cloud Firestore."
                    }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val json = buildFirestoreErrorJson(e, OperationType.LIST, basePath)
            Result.failure(RuntimeException("Firestore Error: $json", e))
        }
    }

    override suspend fun deleteProductFromCloud(productId: String) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        if (!isValidFirestoreDocId(productId)) return
        try {
            val storagePath = productImageStoragePath(uid, productId)
            runCatching { storage.reference.child(storagePath).delete().await() }
            val batchesSnap = firestore.collection("users/$uid/batches")
                .whereEqualTo("productId", productId)
                .get()
                .await()
            batchesSnap.documents.forEach { doc ->
                runCatching { doc.reference.delete().await() }
            }
            firestore.collection("users/$uid/products").document(productId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CloudStorage", "Best-effort cloud delete failed for product $productId", e)
        }
    }

    private suspend fun syncProductImageToStorage(
        uid: String,
        prod: ProductEntity,
        existingRemote: FirestoreProduct?,
        forceOverwrite: Boolean
    ): ImageUploadOutcome {
        val rawImage = prod.imageData
        val targetPath = productImageStoragePath(uid, prod.id)

        if (rawImage == null || rawImage.isEmpty()) {
            val prevPath = existingRemote?.imageStoragePath
            if (!prevPath.isNullOrBlank()) {
                try {
                    storage.reference.child(prevPath).delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("CloudStorage", "Could not delete remote product photo $prevPath", e)
                }
            }
            return ImageUploadOutcome(storagePath = null, sizeBytes = null, uploaded = false, warning = false)
        }

        val byteSize = rawImage.size.toLong().coerceAtMost(FirestoreProduct.MAX_STORAGE_IMAGE_BYTES)
        val alreadySyncedSameSize = !forceOverwrite &&
            existingRemote != null &&
            existingRemote.imageStoragePath == targetPath &&
            existingRemote.imageSizeBytes == byteSize &&
            prod.updatedAt <= existingRemote.clientUpdatedAt

        if (alreadySyncedSameSize) {
            return ImageUploadOutcome(storagePath = targetPath, sizeBytes = byteSize, uploaded = false, warning = false)
        }

        return try {
            val metadata = StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .build()
            storage.reference.child(targetPath).putBytes(rawImage, metadata).await()
            ImageUploadOutcome(storagePath = targetPath, sizeBytes = byteSize, uploaded = true, warning = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CloudStorage", "Firebase Storage upload failed for $targetPath", e)
            ImageUploadOutcome(
                storagePath = existingRemote?.imageStoragePath,
                sizeBytes = existingRemote?.imageSizeBytes,
                uploaded = false,
                warning = true
            )
        }
    }

    private suspend fun downloadProductImageFromStorage(storagePath: String): ByteArray? {
        return try {
            storage.reference.child(storagePath)
                .getBytes(FirestoreProduct.MAX_STORAGE_IMAGE_BYTES)
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CloudStorage", "Could not download image from Firebase Storage ($storagePath)", e)
            null
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
