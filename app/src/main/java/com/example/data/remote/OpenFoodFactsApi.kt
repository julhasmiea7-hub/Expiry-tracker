package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OpenFoodFactsResponse(
    val code: String? = null,
    val status: Int? = null,
    @Json(name = "status_verbose") val statusVerbose: String? = null,
    val product: OffProductDto? = null
)

@JsonClass(generateAdapter = true)
data class OffProductDto(
    @Json(name = "product_name") val productName: String? = null,
    @Json(name = "product_name_en") val productNameEn: String? = null,
    val brands: String? = null,
    val categories: String? = null,
    @Json(name = "categories_tags") val categoriesTags: List<String>? = null,
    val quantity: String? = null,
    @Json(name = "image_front_url") val imageFrontUrl: String? = null,
    @Json(name = "image_url") val imageUrl: String? = null,
    @Json(name = "image_front_small_url") val imageFrontSmallUrl: String? = null
)

interface OpenFoodFactsApi {
    @GET("api/v2/product/{barcode}.json")
    suspend fun getProductByBarcode(
        @Path("barcode") barcode: String,
        @Header("User-Agent") userAgent: String = "ExpiryTrackerPro-Android/1.0"
    ): OpenFoodFactsResponse

    companion object {
        private const val BASE_URL = "https://world.openfoodfacts.org/"

        fun createClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
        }

        fun create(client: OkHttpClient = createClient()): OpenFoodFactsApi {
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(OpenFoodFactsApi::class.java)
        }

        fun downloadImageBytes(client: OkHttpClient, imageUrl: String): ByteArray? {
            if (!imageUrl.startsWith("https://") && !imageUrl.startsWith("http://")) return null
            return try {
                val req = Request.Builder()
                    .url(imageUrl)
                    .header("User-Agent", "ExpiryTrackerPro-Android/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    val bytes = resp.body?.bytes() ?: return null
                    if (bytes.size in 100..(4 * 1024 * 1024)) bytes else null
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
