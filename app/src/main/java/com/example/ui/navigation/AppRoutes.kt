package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable data object Dashboard : AppRoute
    @Serializable data object Products : AppRoute
    @Serializable data object Scanner : AppRoute
    @Serializable data object Alerts : AppRoute
    @Serializable data object Reports : AppRoute
    @Serializable data object Settings : AppRoute

    @Serializable data class ProductDetail(val productId: String) : AppRoute
    @Serializable data class ProductForm(
        val productId: String? = null,
        val prefillBarcode: String? = null,
        val usePendingOnlineMatch: Boolean = false
    ) : AppRoute
    @Serializable data object BackupRestore : AppRoute
    @Serializable data object About : AppRoute
}
