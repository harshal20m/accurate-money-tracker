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
    /** "Hide amounts" is on: texts that hold figures of their own mustn't be shown either. */
    val hidesAmounts: Boolean get() = hidden

    private val spokenLocale = ULocale.forLocale(locale)
    /** Marathi with the digits 0-9 has no lakh grouping in ICU ("1,234,567"); Hindi writes amounts the same way and has it. */
    private val uLocale = if (locale.language == "mr") ULocale("hi", locale.country) else spokenLocale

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

    /** What an amount field starts with when something is edited, e.g. "1234.5". With the user's decimal sign, or 1.234 dinars would be read back as 1234. */
    fun forEditing(money: Money): String = money.toMajor().stripTrailingZeros().toPlainString().replace('.', decimalSeparator)

    /** Short form without symbol for small spaces, e.g. "1.2K" (en-US) or "1.2L" (en-IN). */
    fun formatCompact(money: Money): String {
        if (hidden) return MASK
        val major = money.toMajor()
        if (major.abs() < java.math.BigDecimal(1000)) {
            val nf = NumberFormat.getNumberInstance(uLocale)
            nf.maximumFractionDigits = 0
            return nf.format(major)
        }
        return compactNumber(major, 1)
    }

    /** Without decimals, for places too tight for anything else: "₹976". */
    fun formatWhole(money: Money): String =
        if (hidden) MASK else currencyFormat(money.currency).apply { minimumFractionDigits = 0; maximumFractionDigits = 0 }.format(money.toMajor())

    /**
     * Short form with the currency symbol, using the region's own units: "$1.5M", "$2.3B" (en-US),
     * "₹1.5L", "₹2.3Cr" (en-IN), "1,5 Mio. €" (de-DE). Under 1,000 the full amount is shown.
     * [maxFractionDigits] lets tight spaces drop decimals ("$55.57M" -> "$55.6M" -> "$56M").
     * Built from the compact number plus the currency pattern, because ICU's compact currency
     * formatter (android.icu.number) needs API 30 and minSdk is 29.
     */
    fun formatCompactCurrency(money: Money, maxFractionDigits: Int = 2): String {
        if (hidden) return MASK
        val major = money.toMajor()
        if (major.abs() < java.math.BigDecimal(1000)) return format(money)
        val number = compactNumber(major.abs(), maxFractionDigits)
        // The currency pattern for 1 shows where the symbol and the minus sign go ("-₹1", "-1 €").
        val nf = currencyFormat(money.currency).apply { minimumFractionDigits = 0; maximumFractionDigits = 0 }
        val one = nf.format(if (money.isNegative) -1 else 1)
        val digitOne = android.icu.text.DecimalFormatSymbols.getInstance(uLocale).digits[1]
        val at = one.indexOf(digitOne)
        return if (at < 0) compactNumber(major, maxFractionDigits) else one.substring(0, at) + number + one.substring(at + 1)
    }

    /**
     * ICU's short compact number, except English in lakh/crore regions: Android before 12 ships CLDR
     * data without them for en-IN (it says "5.6M"), so those use K / L / Cr here on every version.
     */
    private fun compactNumber(value: java.math.BigDecimal, maxFractionDigits: Int): String {
        if (locale.language in LAKH_CRORE_LANGUAGES && locale.country in LAKH_CRORE_REGIONS) {
            val abs = value.abs()
            val (divisor, unit) = when {
                abs >= CRORE -> CRORE to "Cr"
                abs >= LAKH -> LAKH to "L"
                else -> java.math.BigDecimal(1000) to "K"
            }
            val nf = NumberFormat.getNumberInstance(uLocale).apply {
                minimumFractionDigits = 0
                maximumFractionDigits = maxFractionDigits
                roundingMode = java.math.RoundingMode.HALF_EVEN.ordinal
            }
            return nf.format(value.divide(divisor)) + unit
        }
        val cf = android.icu.text.CompactDecimalFormat.getInstance(uLocale, android.icu.text.CompactDecimalFormat.CompactStyle.SHORT)
        cf.minimumFractionDigits = 0
        cf.maximumFractionDigits = maxFractionDigits
        return cf.format(value)
    }

    /** Words for screen readers, e.g. "250.00 Indian rupees". */
    fun formatSpoken(money: Money): String = if (hidden) MASK else
        MeasureFormat.getInstance(spokenLocale, MeasureFormat.FormatWidth.WIDE)
            .format(CurrencyAmount(money.toMajor(), IcuCurrency.getInstance(money.currency.code)))

    /** The decimal separator users of this locale expect ("." or ","). */
    val decimalSeparator: Char
        get() = android.icu.text.DecimalFormatSymbols.getInstance(uLocale).decimalSeparator

    companion object {
        /** Shown instead of amounts when "hide amounts" is on. */
        const val MASK = "•••"
        private val LAKH = java.math.BigDecimal(100_000)
        private val CRORE = java.math.BigDecimal(10_000_000)
        /** "14.4 \u0939\u091C\u093C\u093E\u0930" is too wide for a day in the calendar; K, L and Cr are what payment apps show in Hindi and Marathi too. */
        private val LAKH_CRORE_LANGUAGES = setOf("en", "hi", "mr")
        /** Regions that count in lakh and crore. */
        private val LAKH_CRORE_REGIONS = setOf("IN", "PK", "BD", "NP", "LK")
    }

    private fun currencyFormat(currency: CurrencyCode): NumberFormat =
        NumberFormat.getCurrencyInstance(uLocale).apply {
            this.currency = IcuCurrency.getInstance(currency.code)
            minimumFractionDigits = currency.minorUnits
            maximumFractionDigits = currency.minorUnits
        }
}
