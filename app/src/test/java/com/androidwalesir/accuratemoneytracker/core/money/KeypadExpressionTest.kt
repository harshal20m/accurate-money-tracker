package com.androidwalesir.accuratemoneytracker.core.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeypadExpressionTest {
    private val inr = CurrencyCode("INR")
    private val jpy = CurrencyCode("JPY")
    private fun eval(s: String, c: CurrencyCode = inr) = KeypadExpression.evaluate(s, c)

    @Test fun singleNumber() = assertEquals(Money(25_050, inr), eval("250.5"))
    @Test fun addSubtract() = assertEquals(Money(15_000, inr), eval("100+80−30"))
    @Test fun timesBindsTighter() = assertEquals(Money(15_000, inr), eval("100+2×25"))
    @Test fun asciiOperators() = assertEquals(Money(15_000, inr), eval("100+2*25"))
    @Test fun roundsToMinorUnits() = assertEquals(Money(333, inr), eval("1.11×3"))
    @Test fun yenRoundsToWholeUnits() = assertEquals(Money(334, jpy), eval("111.3×3", jpy))
    @Test fun trailingOperatorIsIncomplete() = assertNull(eval("100+"))
    @Test fun leadingOperatorInvalid() = assertNull(eval("+100"))
    @Test fun negativeTotalRejected() = assertNull(eval("10−20"))
    @Test fun emptyIsNull() = assertNull(eval(""))
    @Test fun detectsOperator() = assertTrue(KeypadExpression.hasOperator("1+2"))
}
