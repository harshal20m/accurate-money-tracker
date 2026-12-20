package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser.AccountItem
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser.NamedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class CalendarAndQuickEntryTest {
    @Test fun pickerOffersAllMonthsWithEntries() {
        val now = java.time.YearMonth.of(2026, 12)
        val few = CalendarMath.pickerMonths(emptyList(), now, now)
        assertEquals("a year back, three to come", java.time.YearMonth.of(2026, 1) to java.time.YearMonth.of(2027, 3), few.first() to few.last())
        assertEquals(15, few.size)
        val old = java.time.YearMonth.of(2024, 5)
        assertEquals("no gaps", 35, CalendarMath.pickerMonths(listOf(old, now), now, now).size)
        assertEquals(java.time.YearMonth.of(2028, 1), CalendarMath.pickerMonths(listOf(now), now, java.time.YearMonth.of(2028, 1)).last())
    }

    @Test fun monthGridMondayFirst() {
        // Dec 2026 starts on a Tuesday.
        val cells = CalendarMath.monthCells(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertNull(cells[0])
        assertEquals(LocalDate.of(2026, 12, 1), cells[1])
        assertEquals(0, cells.size % 7)
        assertEquals(31, cells.count { it != null })
    }

    @Test fun monthGridSundayFirst() {
        val cells = CalendarMath.monthCells(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 12, 1), cells[2])
        // Feb 2026 starts on Sunday: no leading blanks, exactly 4 rows.
        assertEquals(28, CalendarMath.monthCells(YearMonth.of(2026, 2), DayOfWeek.SUNDAY).size)
    }

    @Test fun heat() {
        assertEquals(0, CalendarMath.heatLevel(0, 100))
        assertEquals(4, CalendarMath.heatLevel(100, 100))
        assertEquals(1, CalendarMath.heatLevel(1, 10_000))
        assertEquals(2, CalendarMath.heatLevel(25, 100))
    }

    private val today = LocalDate.of(2026, 12, 18) // Friday
    private val cats = listOf(NamedItem(1, listOf("Coffee")), NamedItem(2, listOf("Groceries")), NamedItem(3, listOf("Food & drink")))
    private val accts = listOf(AccountItem(10, "Cash", AccountType.CASH), AccountItem(11, "HDFC Card", AccountType.CREDIT_CARD))
    private fun p(s: String) = QuickEntryParser.parse(s, today, cats, accts)

    @Test fun fullSentence() {
        val r = p("250 coffee yesterday card")
        assertEquals(BigDecimal("250"), r.amount)
        assertEquals(1L, r.categoryId)
        assertEquals(today.minusDays(1), r.date)
        assertEquals(11L, r.accountId)
        assertNull(r.note)
    }

    @Test fun groupingDecimalsPrefixesAndNote() {
        val r = p("₹1,200.50 groc monday at big bazaar hdfc")
        assertEquals(BigDecimal("1200.50"), r.amount)
        assertEquals(2L, r.categoryId)
        assertEquals(LocalDate.of(2026, 12, 14), r.date)
        assertEquals(11L, r.accountId)
        assertEquals("at big bazaar", r.note)
        assertEquals(BigDecimal("12.5"), p("12,5 food").amount)
        assertEquals(3L, p("12,5 food").categoryId)
    }

    @Test fun nothingRecognised() {
        val r = p("hello world")
        assertNull(r.amount); assertNull(r.categoryId); assertNull(r.date)
        assertEquals("hello world", r.note)
    }
}
