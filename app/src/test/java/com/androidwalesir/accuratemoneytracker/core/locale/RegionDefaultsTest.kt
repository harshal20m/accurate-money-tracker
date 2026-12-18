package com.androidwalesir.accuratemoneytracker.core.locale

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class RegionDefaultsTest {
    @Test fun currencies() {
        assertEquals(CurrencyCode("INR"), RegionDefaults.currencyFor("IN"))
        assertEquals(CurrencyCode("EUR"), RegionDefaults.currencyFor("DE"))
        assertEquals(CurrencyCode("JPY"), RegionDefaults.currencyFor("JP"))
        assertEquals(CurrencyCode("BRL"), RegionDefaults.currencyFor("BR"))
        assertEquals(CurrencyCode("USD"), RegionDefaults.currencyFor("AQ")) // Antarctica has none -> fallback
    }

    @Test fun firstDayOfWeek() {
        assertEquals(DayOfWeek.SUNDAY, RegionDefaults.firstDayOfWeekFor("US"))
        assertEquals(DayOfWeek.MONDAY, RegionDefaults.firstDayOfWeekFor("DE"))
    }

    @Test fun localPaymentRailsOnlyInTheirRegion() {
        assertTrue(RegionDefaults.UPI in RegionDefaults.paymentModesFor("IN"))
        assertFalse(RegionDefaults.UPI in RegionDefaults.paymentModesFor("US"))
        assertTrue(RegionDefaults.PIX in RegionDefaults.paymentModesFor("BR"))
        assertEquals(RegionDefaults.UPI, RegionDefaults.paymentModesFor("IN").first())
    }

    @Test fun defaultCategoriesHaveUniqueKeysAndRegionalExtras() {
        val keys = DefaultCategories.forRegion("IN").flatMap { listOf(it.key) + it.children.map { c -> c.key } }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue("emi_loans" in keys)
        assertFalse("emi_loans" in DefaultCategories.forRegion("DE").map { it.key })
    }
}
