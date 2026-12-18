package com.androidwalesir.accuratemoneytracker.core.money

import java.math.BigDecimal
import java.math.RoundingMode

class CurrencyMismatchException(a: CurrencyCode, b: CurrencyCode) :
    IllegalArgumentException("Cannot combine $a with $b")

/**
 * An amount of money in minor units (paise, cents, fils...). Never use Double/Float for money.
 * Arithmetic refuses to mix currencies and throws on Long overflow.
 */
data class Money(val minor: Long, val currency: CurrencyCode) : Comparable<Money> {

    operator fun plus(other: Money): Money = Money(Math.addExact(minor, sameCurrency(other).minor), currency)
    operator fun minus(other: Money): Money = Money(Math.subtractExact(minor, sameCurrency(other).minor), currency)
    operator fun times(factor: Int): Money = Money(Math.multiplyExact(minor, factor.toLong()), currency)
    operator fun unaryMinus(): Money = Money(Math.negateExact(minor), currency)

    override fun compareTo(other: Money): Int = minor.compareTo(sameCurrency(other).minor)

    val isZero get() = minor == 0L
    val isNegative get() = minor < 0L
    fun abs(): Money = if (minor < 0) -this else this

    /** Value in major units with the currency's exact scale, e.g. 12345 INR -> 123.45 */
    fun toMajor(): BigDecimal = BigDecimal.valueOf(minor, currency.minorUnits)

    /**
     * Converts with an exchange rate (1 unit of this = [rate] units of [target]).
     * Rounds half-even to the target's minor units.
     */
    fun convert(rate: BigDecimal, target: CurrencyCode): Money =
        ofMajor(toMajor().multiply(rate), target)

    private fun sameCurrency(other: Money): Money {
        if (other.currency != currency) throw CurrencyMismatchException(currency, other.currency)
        return other
    }

    companion object {
        fun zero(currency: CurrencyCode) = Money(0, currency)

        /** From a major-unit decimal, rounding half-even to the currency's minor units. */
        fun ofMajor(major: BigDecimal, currency: CurrencyCode): Money =
            Money(
                major.setScale(currency.minorUnits, RoundingMode.HALF_EVEN).unscaledValue().longValueExact(),
                currency,
            )

        /** Sums same-currency amounts; throws on mixed currencies. */
        fun sum(items: Iterable<Money>, currency: CurrencyCode): Money =
            items.fold(zero(currency)) { acc, m -> acc + m }
    }
}
