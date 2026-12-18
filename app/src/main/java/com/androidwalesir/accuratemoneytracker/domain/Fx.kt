package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Reference rates from one source, all quoted against [base] (ECB: 1 EUR = rate × quote).
 * Used only to show converted values and to suggest a rate; never written into a transaction silently.
 */
data class FxRates(val base: String, val date: LocalDate, val rates: Map<String, BigDecimal>) {

    private fun perBase(code: String): BigDecimal? = if (code == base) BigDecimal.ONE else rates[code]

    /** 1 [from] = this many [to], or null when either currency is not covered. */
    fun rate(from: CurrencyCode, to: CurrencyCode): BigDecimal? {
        if (from == to) return BigDecimal.ONE
        val f = perBase(from.code) ?: return null
        val t = perBase(to.code) ?: return null
        if (f.signum() <= 0) return null
        return t.divide(f, MathContext.DECIMAL64).setScale(SCALE, RoundingMode.HALF_EVEN).stripTrailingZeros()
    }

    fun convert(money: Money, to: CurrencyCode): Money? =
        if (money.currency == to) money else rate(money.currency, to)?.let { money.convert(it, to) }

    companion object {
        const val SCALE = 8
        const val ECB_URL = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"

        private val timeRe = Regex("""time=['"](\d{4}-\d{2}-\d{2})['"]""")
        private val rateRe = Regex("""currency=['"]([A-Z]{3})['"]\s+rate=['"]([0-9.]+)['"]""")

        /** Parses the ECB daily reference-rate XML. Returns null when it doesn't look like that file. */
        fun parseEcb(xml: String): FxRates? {
            val date = timeRe.find(xml)?.groupValues?.get(1)?.let(LocalDate::parse) ?: return null
            val rates = rateRe.findAll(xml).associate { it.groupValues[1] to BigDecimal(it.groupValues[2]) }
                .filterValues { it.signum() > 0 }
            return if (rates.isEmpty()) null else FxRates("EUR", date, rates)
        }
    }
}
