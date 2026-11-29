package com.example

import com.example.data.export.BackupPayload
import com.example.data.export.BatchBackupDto
import com.example.data.export.ProductBackupDto
import com.example.data.local.entity.BatchEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.remote.OpenFoodFactsApi
import com.example.domain.BatchWithStatus
import com.example.domain.CurrencyFormatter
import com.example.domain.CurrencyOption
import com.example.domain.ExpiryCalculator
import com.example.domain.ExpiryFilter
import com.example.domain.ExpiryTier
import com.example.domain.ProductWithBatches
import com.example.security.BackupCrypto
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.time.LocalDate

class ExpiryTrackerUnitTest {

    @Test
    fun `expiry calculator treats today as critical not expired until next day`() {
        val today = LocalDate.of(2026, 11, 28)

        val yesterday = ExpiryCalculator.evaluate(today.minusDays(1).toEpochDay(), today)
        assertTrue(yesterday.isExpired)
        assertEquals(ExpiryTier.EXPIRED, yesterday.tier)

        val expiresToday = ExpiryCalculator.evaluate(today.toEpochDay(), today)
        assertFalse(expiresToday.isExpired)
        assertEquals(ExpiryTier.CRITICAL, expiresToday.tier)
        assertTrue(ExpiryCalculator.matchesFilter(expiresToday, ExpiryFilter.EXPIRING_TODAY))
        assertFalse(ExpiryCalculator.matchesFilter(expiresToday, ExpiryFilter.EXPIRED))

        val tomorrow = ExpiryCalculator.evaluate(today.plusDays(1).toEpochDay(), today)
        assertEquals(1L, tomorrow.daysRemaining)
        assertTrue(ExpiryCalculator.matchesFilter(tomorrow, ExpiryFilter.EXPIRING_TOMORROW))

        val day6 = ExpiryCalculator.evaluate(today.plusDays(6).toEpochDay(), today)
        assertEquals(ExpiryTier.WARNING, day6.tier)
        assertTrue(ExpiryCalculator.matchesFilter(day6, ExpiryFilter.EXPIRING_7))

        val day15 = ExpiryCalculator.evaluate(today.plusDays(15).toEpochDay(), today)
        assertEquals(ExpiryTier.UPCOMING, day15.tier)
        assertTrue(ExpiryCalculator.matchesFilter(day15, ExpiryFilter.EXPIRING_15))

        val day30 = ExpiryCalculator.evaluate(today.plusDays(30).toEpochDay(), today)
        assertEquals(ExpiryTier.UPCOMING, day30.tier)
        assertTrue(ExpiryCalculator.matchesFilter(day30, ExpiryFilter.EXPIRING_30))

        val day45 = ExpiryCalculator.evaluate(today.plusDays(45).toEpochDay(), today)
        assertEquals(ExpiryTier.SAFE, day45.tier)
    }

    @Test
    fun `multi-batch valuation calculates totals and profit accurately`() {
        val today = LocalDate.of(2026, 11, 28)
        val product = ProductEntity(
            id = "p1",
            name = "Fresh Milk",
            unit = "LTR",
            lowStockThreshold = 5.0
        )
        val b1 = BatchEntity(
            id = "b1",
            productId = "p1",
            batchNumber = "B1",
            quantity = 10.0,
            purchasePrice = 80.0,
            sellingPrice = 95.0,
            expiryDateEpochDay = today.plusDays(4).toEpochDay(),
            receivedDateEpochDay = today.toEpochDay()
        )
        val b2 = BatchEntity(
            id = "b2",
            productId = "p1",
            batchNumber = "B2",
            quantity = 5.0,
            purchasePrice = 82.0,
            sellingPrice = 95.0,
            expiryDateEpochDay = today.plusDays(18).toEpochDay(),
            receivedDateEpochDay = today.toEpochDay()
        )
        val combined = ProductWithBatches(
            product = product,
            batches = listOf(
                BatchWithStatus(b1, ExpiryCalculator.evaluate(b1.expiryDateEpochDay, today), today.plusDays(4)),
                BatchWithStatus(b2, ExpiryCalculator.evaluate(b2.expiryDateEpochDay, today), today.plusDays(18))
            )
        )

        assertEquals(15.0, combined.totalQuantity, 0.001)
        assertEquals(1210.0, combined.totalPurchaseValue, 0.001)
        assertEquals(1425.0, combined.potentialSellingValue, 0.001)
        assertEquals(215.0, combined.estimatedPotentialProfit, 0.001)
        assertEquals("৳1,425.00", CurrencyFormatter.format(combined.potentialSellingValue, CurrencyOption.BDT))
        assertEquals("$1,425.00", CurrencyFormatter.format(combined.potentialSellingValue, CurrencyOption.USD))
    }

    @Test
    fun `aes-256-gcm backup encryption and payload serialization roundtrip succeeds`() {
        val payload = BackupPayload(
            products = listOf(
                ProductBackupDto(
                    id = "p1",
                    name = "Basmati Rice",
                    barcode = "1234567890123",
                    createdAt = 1000L,
                    updatedAt = 2000L
                )
            ),
            batches = listOf(
                BatchBackupDto(
                    id = "b1",
                    productId = "p1",
                    batchNumber = "R-1",
                    quantity = 20.0,
                    purchasePrice = 100.0,
                    sellingPrice = 120.0,
                    expiryDateEpochDay = 21000L,
                    receivedDateEpochDay = 20900L,
                    createdAt = 1000L,
                    updatedAt = 2000L
                )
            )
        )
        val json = Json { encodeDefaults = true }
        val raw = json.encodeToString(BackupPayload.serializer(), payload).toByteArray(Charsets.UTF_8)

        val encrypted = BackupCrypto.encrypt(raw, "StrongPass2026")
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))

        val decrypted = BackupCrypto.decrypt(encrypted, "StrongPass2026")
        assertArrayEquals(raw, decrypted)

        val decoded = json.decodeFromString(BackupPayload.serializer(), decrypted.toString(Charsets.UTF_8))
        assertEquals("EXPIRY TRACKER PRO", decoded.appName)
        assertEquals("Julhas Miea", decoded.ownerCredit)
        assertEquals(1, decoded.products.size)
        assertEquals(1, decoded.batches.size)
    }

    @Test
    fun `open food facts api deserializes found and unknown barcodes cleanly`() = runTest {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val body = if (url.contains("3017620422003")) {
                    """{"code":"3017620422003","status":1,"product":{"product_name_en":"Nutella","brands":"Ferrero","categories":"Spreads","quantity":"400 g"}}"""
                } else {
                    """{"code":"0000000000000","status":0,"status_verbose":"product not found"}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val api = Retrofit.Builder()
            .baseUrl("https://world.openfoodfacts.org/")
            .client(fakeClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenFoodFactsApi::class.java)

        val found = api.getProductByBarcode("3017620422003")
        assertEquals(1, found.status)
        assertEquals("Nutella", found.product?.productNameEn)
        assertEquals("Ferrero", found.product?.brands)

        val unknown = api.getProductByBarcode("0000000000000")
        assertEquals(0, unknown.status)
    }
}
