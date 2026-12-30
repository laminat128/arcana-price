package com.example.arcanaprice

import android.content.Context

internal object L10n {
    fun t(context: Context, ru: String, en: String): String =
        if (PriceStore.language(context) == "ru") ru else en

    fun money(value: Double, currency: String = ""): String {
        val decimals = if (currency == "RUB" || currency == "₽") 0 else 2
        val text = if (decimals == 0) {
            String.format(java.util.Locale.US, "%,.0f", value).replace(',', ' ')
        } else {
            String.format(java.util.Locale.US, "%,.2f", value).replace(',', ' ')
        }
        return if (currency.isEmpty()) text else "$text $currency"
    }
}
