package com.androidwalesir.accuratemoneytracker.core.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class MoneyTest {
    private val inr = CurrencyCode("INR")
    private val usd = CurrencyCode("USD")
    private val jpy = CurrencyCode("JPY")
    private val kwd = CurrencyCode("KWD")

    @Test fun minorUnits() {
        assertEquals(0, jpy.minorUnits)
        assertEquals(2, inr.minorUnits)
        assertEquals(2, usd.minorUnits)
        assertEquals(3, kwd.minorUnits)
        assertEquals(3, CurrencyCode("BHD").minorUnits)
    }

    @Test fun arithmetic() {
        val a = Money(12_345, inr)
        val b = Money(655, inr)
        assertEquals(Money(13_000, inr), a + b)
        assertEquals(Money(11_690, inr), a - b)
        assertEquals(Money(24_690, inr), a * 2)
        assertEquals(Money(-12_345, inr), -a)
        assertTrue(a > b)
    }

    @Test(expected = CurrencyMismatchException::class)
    fun refusesToAddDifferentCurrencies() { Money(1, inr) + Money(1, usd) }

    @Test(expected = CurrencyMismatchException::class)
    fun refusesToCompareDifferentCurrencies() { Money(1, inr) < Money(1, usd) }

    @Test(expected = ArithmeticException::class)
    fun overflowThrows() { Money(Long.MAX_VALUE, usd) + Money(1, usd) }

    @Test fun ofMajorRoundsHalfEvenToMinorUnits() {
        assertEquals(Money(1_234, usd), Money.ofMajor(BigDecimal("12.345"), usd)) // half-even -> .34
        assertEquals(Money(1_236, usd), Money.ofMajor(BigDecimal("12.355"), usd))
        assertEquals(Money(1_234, jpy), Money.ofMajor(BigDecimal("1234.5"), jpy)) // half-even -> 1234
        assertEquals(Money(1_500, kwd), Money.ofMajor(BigDecimal("1.5"), kwd))
    }

    @Test fun toMajorKeepsScale() {
        assertEquals(BigDecimal("123.45"), Money(12_345, inr).toMajor())
        assertEquals(BigDecimal("500"), Money(500, jpy).toMajor())
        assertEquals(BigDecimal("1.250"), Money(1_250, kwd).toMajor())
    }

    @Test fun convertUsesTargetMinorUnits() {
        // 10.00 USD at 83.456 INR/USD = 834.56 INR
        assertEquals(Money(83_456, inr), Money(1_000, usd).convert(BigDecimal("83.456"), inr))
        // 10.00 USD at 151.237 JPY/USD = 1512 JPY (1512.37 rounded)
        assertEquals(Money(1_512, jpy), Money(1_000, usd).convert(BigDecimal("151.237"), jpy))
    }

    @Test fun sum() {
        assertEquals(Money(30, usd), Money.sum(listOf(Money(10, usd), Money(20, usd)), usd))
        assertEquals(Money.zero(usd), Money.sum(emptyList(), usd))
    }

    @Test fun currencyListContainsRealCurrenciesOnly() {
        val all = CurrencyCode.all().map { it.code }
        assertTrue("INR" in all && "JPY" in all && "KWD" in all && "BRL" in all)
        assertFalse("XXX" in all)
        assertFalse("XAU" in all)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidCodeRejected() { CurrencyCode("rupee") }
}
