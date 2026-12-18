package com.androidwalesir.accuratemoneytracker.core.money

import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.CurrencyAmount
import android.icu.util.ULocale
import java.util.Locale
import android.icu.util.Currency as IcuCurrency

/**
 * Formats money with ICU so grouping, symbol position and digits follow the user's locale
 * (en-IN -> ₹1,00,000.00, de-DE -> 1.000,00 €). Never hand-build currency strings.
 */
class MoneyFormatter(private val locale: Locale, private val hidden: Boolean = false) {

    private val uLocale = ULocale.forLocale(locale)

    fun format(money: Money, signed: Boolean = false): String {
        if (hidden) return MASK
        val nf = currencyFormat(money.currency)
        val text = nf.format(money.toMajor())
        return if (signed && money.minor > 0) "+$text" else text
    }

    /** Number only, without symbol, e.g. "1,00,000.50" for an amount field. */
    fun formatPlain(money: Money): String {
        val nf = NumberFormat.getNumberInstance(uLocale)
        nf.minimumFractionDigits = money.currency.minorUnits
        nf.maximumFractionDigits = money.currency.minorUnits
        return nf.format(money.toMajor())
    }

    /** Short form without symbol for small spaces, e.g. "1.2K" (en-US) or "1.2L" (en-IN). */
    fun formatCompact(money: Money): String {
        if (hidden) return MASK
        val major = money.toMajor()
        if (major.abs() < java.math.BigDecimal(1000)) {
            val nf = NumberFormat.getNumberInstance(uLocale)
            nf.maximumFractionDigits = 0
            return nf.format(major)
        }
        val cf = android.icu.text.CompactDecimalFormat.getInstance(uLocale, android.icu.text.CompactDecimalFormat.CompactStyle.SHORT)
        cf.maximumFractionDigits = 1
        return cf.format(major)
    }

    /** Words for screen readers, e.g. "250.00 Indian rupees". */
    fun formatSpoken(money: Money): String = if (hidden) MASK else
        MeasureFormat.getInstance(uLocale, MeasureFormat.FormatWidth.WIDE)
            .format(CurrencyAmount(money.toMajor(), IcuCurrency.getInstance(money.currency.code)))

    /** The decimal separator users of this locale expect ("." or ","). */
    val decimalSeparator: Char
        get() = android.icu.text.DecimalFormatSymbols.getInstance(uLocale).decimalSeparator

    companion object {
        /** Shown instead of amounts when "hide amounts" is on. */
        const val MASK = "•••"
    }

    private fun currencyFormat(currency: CurrencyCode): NumberFormat =
        NumberFormat.getCurrencyInstance(uLocale).apply {
            this.currency = IcuCurrency.getInstance(currency.code)
            minimumFractionDigits = currency.minorUnits
            maximumFractionDigits = currency.minorUnits
        }
}
