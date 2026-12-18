package com.androidwalesir.accuratemoneytracker.core.money

import java.util.Currency
import java.util.Locale

/** ISO 4217 alphabetic code, e.g. "INR". Validated against the platform currency table. */
@JvmInline
value class CurrencyCode(val code: String) {
    init {
        require(code.length == 3 && code.all { it in 'A'..'Z' }) { "Not an ISO 4217 code: $code" }
    }

    /** Number of minor-unit digits (JPY = 0, INR = 2, KWD = 3). Pseudo-currencies (XAU, XXX) map to 0. */
    val minorUnits: Int
        get() = runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrDefault(2).coerceAtLeast(0)

    fun displayName(locale: Locale): String =
        runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrDefault(code)

    fun symbol(locale: Locale): String =
        runCatching { Currency.getInstance(code).getSymbol(locale) }.getOrDefault(code)

    override fun toString(): String = code

    companion object {
        fun isValid(code: String): Boolean =
            code.length == 3 && runCatching { Currency.getInstance(code) }.isSuccess

        /** All real ISO 4217 currencies known to the platform, sorted by code. Excludes test/metal codes. */
        fun all(): List<CurrencyCode> =
            Currency.getAvailableCurrencies()
                .map { it.currencyCode }
                .filterNot { it in NON_CURRENCIES }
                .sorted()
                .map(::CurrencyCode)

        private val NON_CURRENCIES = setOf(
            "XAG", "XAU", "XBA", "XBB", "XBC", "XBD", "XDR", "XPD", "XPT", "XSU", "XTS", "XUA", "XXX",
        )
    }
}
