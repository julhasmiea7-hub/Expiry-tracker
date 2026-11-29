package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.dao.ProductDao
import com.example.domain.BarcodeLookupState
import com.example.domain.OpenFoodFactsMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class ProductLookupRepository(
    private val context: Context,
    private val productDao: ProductDao,
    private val okHttpClient: OkHttpClient = OpenFoodFactsApi.createClient(),
    private val api: OpenFoodFactsApi = OpenFoodFactsApi.create(okHttpClient)
) {
    suspend fun lookupBarcode(rawBarcode: String): BarcodeLookupState = withContext(Dispatchers.IO) {
        val barcode = rawBarcode.trim()
        if (barcode.isEmpty()) {
            return@withContext BarcodeLookupState.NotFound(barcode = "", offline = !isNetworkAvailable())
        }

        // 1. Check local inventory first (instant & offline)
        val localProduct = productDao.findByBarcode(barcode)
        if (localProduct != null) {
            return@withContext BarcodeLookupState.FoundLocal(
                barcode = barcode,
                productId = localProduct.id,
                productName = localProduct.name
            )
        }

        // 2. If offline, fail gracefully without inventing product info
        if (!isNetworkAvailable()) {
            return@withContext BarcodeLookupState.NotFound(barcode = barcode, offline = true)
        }

        // 3. Query Open Food Facts API
        return@withContext try {
            val response = api.getProductByBarcode(barcode)
            val dto = response.product
            val resolvedName = dto?.productNameEn?.takeIf { it.isNotBlank() }
                ?: dto?.productName?.takeIf { it.isNotBlank() }

            if (response.status != 1 || dto == null || resolvedName == null) {
                BarcodeLookupState.NotFound(barcode = barcode, offline = false)
            } else {
                val rawCategory = dto.categories
                    ?.split(",")
                    ?.firstOrNull { it.isNotBlank() }
                    ?.trim()
                    ?.removePrefix("en:")
                    ?.replace("-", " ")
                    ?: "Pantry & Staples"

                val imageUrl = dto.imageFrontUrl?.takeIf { it.isNotBlank() }
                    ?: dto.imageUrl?.takeIf { it.isNotBlank() }
                    ?: dto.imageFrontSmallUrl?.takeIf { it.isNotBlank() }

                val downloadedImage = imageUrl?.let { url ->
                    OpenFoodFactsApi.downloadImageBytes(okHttpClient, url)
                }

                BarcodeLookupState.FoundOnline(
                    OpenFoodFactsMatch(
                        barcode = barcode,
                        name = resolvedName.trim(),
                        brand = dto.brands?.split(",")?.firstOrNull()?.trim().orEmpty(),
                        category = rawCategory,
                        quantityText = dto.quantity?.trim().orEmpty(),
                        imageUrl = imageUrl,
                        downloadedImageBytes = downloadedImage
                    )
                )
            }
        } catch (_: Exception) {
            BarcodeLookupState.NotFound(barcode = barcode, offline = !isNetworkAvailable())
        }
    }

    private fun isNetworkAvailable(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }
}
