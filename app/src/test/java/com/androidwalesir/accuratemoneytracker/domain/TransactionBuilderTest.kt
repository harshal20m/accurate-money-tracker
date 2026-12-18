package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class TransactionBuilderTest {
    private val inr = CurrencyCode("INR")
    private val usd = CurrencyCode("USD")
    private val jpy = CurrencyCode("JPY")
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = ZonedDateTime.of(2026, 12, 18, 23, 45, 0, 0, zone)

    private fun ok(i: TransactionInput) = (TransactionBuilder.build(i, inr, zone, now) as BuildResult.Ok).entity
    private fun expense(amount: Money, rate: BigDecimal? = null, date: LocalDate = now.toLocalDate()) =
        TransactionInput(type = TransactionType.EXPENSE, amount = amount, accountId = 1, categoryId = 5, rateToBase = rate, date = date)

    @Test fun baseCurrencyExpense() {
        val e = ok(expense(Money(25_000, inr)))
        assertEquals(25_000L, e.baseAmountMinor)
        assertEquals(20261218, e.localDate)
        assertNull(e.fxRate)
    }

    @Test fun localDateIsThePickedDayNotUtc() {
        // 23:45 IST is 18:15 UTC the same day; a past day gets noon.
        assertEquals(20261218, ok(expense(Money(100, inr))).localDate)
        assertEquals(20261210, ok(expense(Money(100, inr), date = LocalDate.of(2026, 12, 10))).localDate)
    }

    @Test fun foreignExpenseWithRateIsConverted() {
        val e = ok(expense(Money(1_000, usd), rate = BigDecimal("83.456")))
        assertEquals(83_456L, e.baseAmountMinor)
        assertEquals("83.456", e.fxRate)
    }

    @Test fun foreignExpenseWithoutRateStaysUnconverted() {
        assertNull(ok(expense(Money(1_000, usd))).baseAmountMinor)
    }

    @Test fun crossCurrencyTransferStoresDerivedRate() {
        val e = ok(TransactionInput(
            type = TransactionType.TRANSFER, amount = Money(830_000, inr), accountId = 1, toAccountId = 2,
            toAmount = Money(10_000, usd), date = now.toLocalDate(),
        ))
        assertEquals(10_000L, e.toAmountMinor)
        assertEquals("0.01204819", e.fxRate)
        assertEquals(830_000L, e.baseAmountMinor)
        assertNull(e.categoryId)
    }

    @Test fun transferIntoYen() {
        val e = ok(TransactionInput(
            type = TransactionType.TRANSFER, amount = Money(10_000, usd), accountId = 1, toAccountId = 2,
            toAmount = Money(15_123, jpy), date = now.toLocalDate(),
        ))
        assertEquals("151.23", e.fxRate)
        assertNull(e.baseAmountMinor) // neither side is INR
    }

    @Test fun validation() {
        fun err(i: TransactionInput) = TransactionBuilder.build(i, inr, zone, now)
        assertEquals(BuildResult.Error.AMOUNT_REQUIRED, err(expense(Money(0, inr))))
        assertEquals(BuildResult.Error.CATEGORY_REQUIRED, err(expense(Money(1, inr)).copy(categoryId = null)))
        val t = TransactionInput(type = TransactionType.TRANSFER, amount = Money(100, inr), accountId = 1, toAccountId = 1, date = now.toLocalDate())
        assertEquals(BuildResult.Error.SAME_ACCOUNT, err(t))
        assertEquals(BuildResult.Error.TO_AMOUNT_REQUIRED, err(t.copy(toAccountId = 2, toAmount = Money(0, usd))))
    }
}
