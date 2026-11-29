package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object CurrencyFormatter {
    private val decimalFormat = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
    private val qtyFormat = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    fun format(amount: Double, currency: CurrencyOption): String {
        val sign = if (amount < 0) "-" else ""
        return "$sign${currency.symbol}${decimalFormat.format(kotlin.math.abs(amount))}"
    }

    fun formatQuantity(qty: Double, unit: String = ""): String {
        val formatted = qtyFormat.format(qty)
        return if (unit.isBlank()) formatted else "$formatted $unit"
    }
}
