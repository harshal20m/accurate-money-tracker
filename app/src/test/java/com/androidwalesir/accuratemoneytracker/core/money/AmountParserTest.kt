package com.androidwalesir.accuratemoneytracker.core.money

import com.androidwalesir.accuratemoneytracker.core.money.AmountParser.Result
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountParserTest {
    private val inr = CurrencyCode("INR")
    private val eur = CurrencyCode("EUR")
    private val jpy = CurrencyCode("JPY")
    private val kwd = CurrencyCode("KWD")

    private fun ok(minor: Long, c: CurrencyCode) = Result.Ok(Money(minor, c))

    @Test fun basics() {
        assertEquals(Result.Empty, AmountParser.parse("  ", inr))
        assertEquals(ok(25_000, inr), AmountParser.parse("250", inr))
        assertEquals(ok(25_050, inr), AmountParser.parse("250.5", inr))
        assertEquals(ok(25_050, inr), AmountParser.parse("250.50", inr))
        assertEquals(ok(50, inr), AmountParser.parse(".5", inr))
        assertEquals(ok(-1_000, inr), AmountParser.parse("-10", inr))
    }

    @Test fun groupingIgnored() {
        assertEquals(ok(10_000_000, inr), AmountParser.parse("1,00,000", inr))
        assertEquals(ok(123_456, eur), AmountParser.parse("1.234,56", eur, decimalSeparator = ','))
        assertEquals(ok(123_456, eur), AmountParser.parse("1 234,56", eur, decimalSeparator = ','))
    }

    @Test fun commaDecimalTypedInDotLocale() {
        assertEquals(ok(1_250, inr), AmountParser.parse("12,5", inr))
        assertEquals(ok(1_250, inr), AmountParser.parse("12,50", inr))
        // three digits after a comma is grouping, not a decimal
        assertEquals(ok(123_400, inr), AmountParser.parse("1,234", inr))
    }

    @Test fun minorUnitsEnforced() {
        assertEquals(Result.TooManyDecimals(2), AmountParser.parse("1.234", inr))
        assertEquals(Result.TooManyDecimals(0), AmountParser.parse("10.5", jpy))
        assertEquals(ok(1_234, kwd), AmountParser.parse("1.234", kwd))
        assertEquals(ok(500, jpy), AmountParser.parse("500", jpy))
    }

    @Test fun invalid() {
        assertEquals(Result.Invalid, AmountParser.parse("abc", inr))
        assertEquals(Result.Invalid, AmountParser.parse("1.2.3", inr))
        assertEquals(Result.Invalid, AmountParser.parse("-", inr))
        assertEquals(Result.Invalid, AmountParser.parse(".", inr))
    }
}
