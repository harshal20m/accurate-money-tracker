package com.androidwalesir.accuratemoneytracker.core.locale

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Currency
import java.util.Locale

/** Defaults derived from the user's region. Everything here is only a starting point and is editable. */
object RegionDefaults {

    fun currencyFor(region: String): CurrencyCode =
        runCatching { Currency.getInstance(Locale("", region)).currencyCode }
            .getOrNull()
            ?.takeIf { CurrencyCode.isValid(it) }
            ?.let(::CurrencyCode)
            ?: CurrencyCode("USD")

    fun firstDayOfWeekFor(region: String): DayOfWeek =
        WeekFields.of(Locale.Builder().setLanguage("und").setRegion(region).build()).firstDayOfWeek

    /** Payment-mode keys; UI maps them to strings. Local rails only appear in their region. */
    fun paymentModesFor(region: String): List<String> {
        val local = when (region) {
            "IN" -> listOf(UPI)
            "BR" -> listOf(PIX)
            "NL" -> listOf(IDEAL)
            "KE", "TZ" -> listOf(MOBILE_MONEY)
            "CN" -> listOf(ALIPAY_WECHAT)
            else -> emptyList()
        }
        return local + listOf(CASH, CARD, BANK_TRANSFER, WALLET, OTHER)
    }

    /** All ISO regions, sorted by display name in [displayLocale]. */
    fun allRegions(displayLocale: Locale): List<String> =
        Locale.getISOCountries().sortedBy { Locale("", it).getDisplayCountry(displayLocale) }

    fun regionName(region: String, displayLocale: Locale): String =
        Locale("", region).getDisplayCountry(displayLocale).ifEmpty { region }

    const val UPI = "UPI"
    const val PIX = "PIX"
    const val IDEAL = "IDEAL"
    const val MOBILE_MONEY = "MOBILE_MONEY"
    const val ALIPAY_WECHAT = "ALIPAY_WECHAT"
    const val CASH = "CASH"
    const val CARD = "CARD"
    const val BANK_TRANSFER = "BANK_TRANSFER"
    const val WALLET = "WALLET"
    const val OTHER = "OTHER"
}
