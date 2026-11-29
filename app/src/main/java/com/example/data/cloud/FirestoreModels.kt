package com.example.data.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.annotation.Keep
import com.example.data.local.entity.BatchEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockTransactionEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.ByteArrayOutputStream

@Keep
@IgnoreExtraProperties
data class FirestoreCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorHex: String = "#059669",
    val iconName: String = "category",
    val clientUpdatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "name" to name.trim().ifBlank { "Uncategorized" }.take(80),
        "colorHex" to colorHex.ifBlank { "#059669" }.take(20),
        "iconName" to iconName.ifBlank { "category" }.take(40),
        "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().ifBlank { "Uncategorized" }.take(80),
        "colorHex" to colorHex.ifBlank { "#059669" }.take(20),
        "iconName" to iconName.ifBlank { "category" }.take(40),
        "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toRoomEntity(): CategoryEntity = CategoryEntity(
        id = id,
        name = name.ifBlank { "Uncategorized" },
        colorHex = colorHex.ifBlank { "#059669" },
        iconName = iconName.ifBlank { "category" },
        createdAt = createdAt?.toDate()?.time ?: clientUpdatedAt.coerceAtLeast(1L),
        updatedAt = clientUpdatedAt.coerceAtLeast(1L)
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreProduct(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val barcode: String? = null,
    val brand: String? = null,
    val categoryId: String? = null,
    val categoryName: String = "Uncategorized",
    val unit: String = "PCS",
    val lowStockThreshold: Double = 5.0,
    val defaultSupplier: String? = null,
    val defaultLocation: String? = null,
    val notes: String? = null,
    val imageBase64: String? = null,
    val imageStoragePath: String? = null,
    val imageSizeBytes: Long? = null,
    val clientUpdatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", ownerUid)
        put("name", name.trim().ifBlank { "Unnamed Product" }.take(200))
        put("barcode", barcode?.take(64))
        put("brand", brand?.take(100))
        put("categoryId", categoryId?.take(128))
        put("categoryName", categoryName.trim().ifBlank { "Uncategorized" }.take(80))
        put("unit", unit.trim().ifBlank { "PCS" }.take(16))
        put("lowStockThreshold", lowStockThreshold.coerceAtLeast(0.0))
        put("defaultSupplier", defaultSupplier?.take(120))
        put("defaultLocation", defaultLocation?.take(120))
        put("notes", notes?.take(1000))
        put("imageBase64", imageBase64?.takeIf { it.length <= MAX_BASE64_IMAGE_LEN })
        put("imageStoragePath", imageStoragePath?.take(300))
        put("imageSizeBytes", imageSizeBytes?.coerceIn(0L, MAX_STORAGE_IMAGE_BYTES))
        put("clientUpdatedAt", clientUpdatedAt.coerceAtLeast(0L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun toUpdateMap(): Map<String, Any> = buildMap<String, Any?> {
        put("name", name.trim().ifBlank { "Unnamed Product" }.take(200))
        put("barcode", (barcode ?: "").take(64))
        put("brand", (brand ?: "").take(100))
        put("categoryId", (categoryId ?: "").take(128))
        put("categoryName", categoryName.trim().ifBlank { "Uncategorized" }.take(80))
        put("unit", unit.trim().ifBlank { "PCS" }.take(16))
        put("lowStockThreshold", lowStockThreshold.coerceAtLeast(0.0))
        put("defaultSupplier", (defaultSupplier ?: "").take(120))
        put("defaultLocation", (defaultLocation ?: "").take(120))
        put("notes", (notes ?: "").take(1000))
        if (imageBase64 != null && imageBase64.length <= MAX_BASE64_IMAGE_LEN) {
            put("imageBase64", imageBase64)
        } else {
            put("imageBase64", "")
        }
        put("imageStoragePath", (imageStoragePath ?: "").take(300))
        put("imageSizeBytes", (imageSizeBytes ?: 0L).coerceIn(0L, MAX_STORAGE_IMAGE_BYTES))
        put("clientUpdatedAt", clientUpdatedAt.coerceAtLeast(0L))
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun toRoomEntity(downloadedStorageBytes: ByteArray? = null): ProductEntity {
        val decodedImage = downloadedStorageBytes?.takeIf { it.isNotEmpty() }
            ?: imageBase64?.takeIf { it.isNotBlank() }?.let { encoded ->
                runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull()
            }
        return ProductEntity(
            id = id,
            name = name.ifBlank { "Unnamed Product" },
            barcode = barcode?.takeIf { it.isNotBlank() },
            brand = brand.orEmpty(),
            categoryId = categoryId.orEmpty(),
            categoryName = categoryName.ifBlank { "Uncategorized" },
            unit = unit.ifBlank { "PCS" },
            imageData = decodedImage,
            lowStockThreshold = lowStockThreshold.coerceAtLeast(0.0),
            defaultSupplier = defaultSupplier.orEmpty(),
            defaultLocation = defaultLocation.orEmpty(),
            notes = notes.orEmpty(),
            createdAt = createdAt?.toDate()?.time ?: clientUpdatedAt.coerceAtLeast(1L),
            updatedAt = clientUpdatedAt.coerceAtLeast(1L)
        )
    }

    companion object {
        const val MAX_BASE64_IMAGE_LEN = 240_000
        const val MAX_STORAGE_IMAGE_BYTES = 5L * 1024L * 1024L
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreBatch(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val batchNumber: String = "",
    val quantity: Double = 0.0,
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val expiryDateEpochDay: Long = 0L,
    val receivedDateEpochDay: Long = 0L,
    val supplier: String? = null,
    val location: String? = null,
    val notes: String? = null,
    val clientUpdatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", ownerUid)
        put("productId", productId)
        put("batchNumber", batchNumber.trim().ifBlank { "B-001" }.take(80))
        put("quantity", quantity.coerceAtLeast(0.0))
        put("purchasePrice", purchasePrice.coerceAtLeast(0.0))
        put("sellingPrice", sellingPrice.coerceAtLeast(0.0))
        put("expiryDateEpochDay", expiryDateEpochDay)
        put("receivedDateEpochDay", receivedDateEpochDay)
        put("supplier", supplier?.take(120))
        put("location", location?.take(120))
        put("notes", notes?.take(500))
        put("clientUpdatedAt", clientUpdatedAt.coerceAtLeast(0L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    // productId, userId, and createdAt are immutable in firestore.rules
    fun toUpdateMap(): Map<String, Any> = buildMap<String, Any?> {
        put("batchNumber", batchNumber.trim().ifBlank { "B-001" }.take(80))
        put("quantity", quantity.coerceAtLeast(0.0))
        put("purchasePrice", purchasePrice.coerceAtLeast(0.0))
        put("sellingPrice", sellingPrice.coerceAtLeast(0.0))
        put("expiryDateEpochDay", expiryDateEpochDay)
        put("receivedDateEpochDay", receivedDateEpochDay)
        put("supplier", (supplier ?: "").take(120))
        put("location", (location ?: "").take(120))
        put("notes", (notes ?: "").take(500))
        put("clientUpdatedAt", clientUpdatedAt.coerceAtLeast(0L))
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun toRoomEntity(): BatchEntity = BatchEntity(
        id = id,
        productId = productId,
        batchNumber = batchNumber.ifBlank { "B-001" },
        quantity = quantity.coerceAtLeast(0.0),
        purchasePrice = purchasePrice.coerceAtLeast(0.0),
        sellingPrice = sellingPrice.coerceAtLeast(0.0),
        expiryDateEpochDay = expiryDateEpochDay,
        receivedDateEpochDay = receivedDateEpochDay,
        supplier = supplier.orEmpty(),
        location = location.orEmpty(),
        notes = notes.orEmpty(),
        createdAt = createdAt?.toDate()?.time ?: clientUpdatedAt.coerceAtLeast(1L),
        updatedAt = clientUpdatedAt.coerceAtLeast(1L)
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreStockTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val productName: String = "",
    val batchId: String = "",
    val batchNumber: String = "",
    val type: String = "ADD",
    val quantityDelta: Double = 0.0,
    val previousQty: Double = 0.0,
    val newQty: Double = 0.0,
    val fromLocation: String? = null,
    val toLocation: String? = null,
    val unitCost: Double = 0.0,
    val reason: String? = null,
    val performedBy: String = "Local User",
    val clientCreatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", ownerUid)
        put("productId", productId)
        put("productName", productName.trim().ifBlank { "Product" }.take(200))
        put("batchId", batchId)
        put("batchNumber", batchNumber.trim().ifBlank { "B-001" }.take(80))
        put("type", if (type in VALID_TX_TYPES) type else "ADJUST")
        put("quantityDelta", quantityDelta)
        put("previousQty", previousQty.coerceAtLeast(0.0))
        put("newQty", newQty.coerceAtLeast(0.0))
        put("fromLocation", fromLocation?.take(120))
        put("toLocation", toLocation?.take(120))
        put("unitCost", unitCost.coerceAtLeast(0.0))
        put("reason", reason?.take(300))
        put("performedBy", performedBy.trim().ifBlank { "User" }.take(80))
        put("clientCreatedAt", clientCreatedAt.coerceAtLeast(0L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun toRoomEntity(): StockTransactionEntity = StockTransactionEntity(
        id = id,
        productId = productId,
        productName = productName,
        batchId = batchId,
        batchNumber = batchNumber,
        type = type,
        quantityDelta = quantityDelta,
        previousQty = previousQty,
        newQty = newQty,
        fromLocation = fromLocation.orEmpty(),
        toLocation = toLocation.orEmpty(),
        unitCost = unitCost,
        reason = reason.orEmpty(),
        performedBy = performedBy,
        createdAt = clientCreatedAt.coerceAtLeast(1L),
        updatedAt = updatedAt?.toDate()?.time ?: clientCreatedAt.coerceAtLeast(1L)
    )

    companion object {
        val VALID_TX_TYPES = setOf("ADD", "REDUCE", "ADJUST", "TRANSFER", "DAMAGED", "EXPIRED", "SOLD")
    }
}

fun CategoryEntity.toFirestoreModel(userId: String): FirestoreCategory = FirestoreCategory(
    id = id,
    userId = userId,
    name = name,
    colorHex = colorHex,
    iconName = iconName,
    clientUpdatedAt = updatedAt
)

fun ProductEntity.toFirestoreModel(
    userId: String,
    imageStoragePath: String? = null,
    imageSizeBytes: Long? = null
): FirestoreProduct = FirestoreProduct(
    id = id,
    userId = userId,
    name = name,
    barcode = barcode,
    brand = brand.takeIf { it.isNotEmpty() },
    categoryId = categoryId.takeIf { it.isNotEmpty() },
    categoryName = categoryName,
    unit = unit,
    lowStockThreshold = lowStockThreshold,
    defaultSupplier = defaultSupplier.takeIf { it.isNotEmpty() },
    defaultLocation = defaultLocation.takeIf { it.isNotEmpty() },
    notes = notes.takeIf { it.isNotEmpty() },
    imageBase64 = encodeProductThumbnailBase64(imageData),
    imageStoragePath = imageStoragePath?.takeIf { it.isNotBlank() },
    imageSizeBytes = imageSizeBytes?.takeIf { it > 0L },
    clientUpdatedAt = updatedAt
)

fun BatchEntity.toFirestoreModel(userId: String): FirestoreBatch = FirestoreBatch(
    id = id,
    userId = userId,
    productId = productId,
    batchNumber = batchNumber,
    quantity = quantity,
    purchasePrice = purchasePrice,
    sellingPrice = sellingPrice,
    expiryDateEpochDay = expiryDateEpochDay,
    receivedDateEpochDay = receivedDateEpochDay,
    supplier = supplier.takeIf { it.isNotEmpty() },
    location = location.takeIf { it.isNotEmpty() },
    notes = notes.takeIf { it.isNotEmpty() },
    clientUpdatedAt = updatedAt
)

fun StockTransactionEntity.toFirestoreModel(userId: String): FirestoreStockTransaction = FirestoreStockTransaction(
    id = id,
    userId = userId,
    productId = productId,
    productName = productName,
    batchId = batchId,
    batchNumber = batchNumber,
    type = type,
    quantityDelta = quantityDelta,
    previousQty = previousQty,
    newQty = newQty,
    fromLocation = fromLocation.takeIf { it.isNotEmpty() },
    toLocation = toLocation.takeIf { it.isNotEmpty() },
    unitCost = unitCost,
    reason = reason.takeIf { it.isNotEmpty() },
    performedBy = performedBy,
    clientCreatedAt = createdAt
)

private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

fun isValidFirestoreDocId(id: String): Boolean =
    id.length in 1..128 && VALID_DOC_ID_REGEX.matches(id)

private fun encodeProductThumbnailBase64(rawBytes: ByteArray?): String? {
    if (rawBytes == null || rawBytes.isEmpty()) return null
    val direct = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
    if (direct.length <= FirestoreProduct.MAX_BASE64_IMAGE_LEN) return direct

    val bitmap = runCatching { BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) }.getOrNull()
        ?: return null
    val scaled = if (bitmap.width > 480 || bitmap.height > 480) {
        val ratio = 480f / maxOf(bitmap.width, bitmap.height)
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    } else {
        bitmap
    }
    for (quality in listOf(75, 55, 40)) {
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        if (encoded.length <= FirestoreProduct.MAX_BASE64_IMAGE_LEN) {
            return encoded
        }
    }
    return null
}
