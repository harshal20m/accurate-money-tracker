package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.ChartSlice.Part
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.donutPart
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartSliceTest {
    private val random = Random(7)
    private val rows = List(600) { i ->
        val top = listOf(null, 1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L).random(random)
        val amount = random.nextLong(1, 90_000)
        StatRow(
            i + 1L, if (random.nextInt(8) == 0) TransactionType.INCOME else TransactionType.EXPENSE, DayKey.of(LocalDate.of(2026, 1, 1).plusDays(random.nextLong(365))), amount, "INR",
            amount.takeIf { random.nextInt(20) > 0 }, top?.let { it * 10 }, top, random.nextLong(1, 4), listOf(null, "UPI", "CASH").random(random), listOf(null, "", "Blue Tokai", "blue  tokai ", "Swiggy").random(random),
        )
    }

    /** What the sheet adds up to is what the chart shows, for every piece of every chart. */
    @Test fun theEntriesAddUpToTheChart() {
        for (range in listOf(DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)), DateRange(LocalDate.of(2026, 2, 10), LocalDate.of(2026, 11, 20)))) for (useBase in listOf(true, false)) {
            val r = InsightsCalculator.compute(rows, range, useBase)
            fun sum(slice: ChartSlice) = slice.of(rows, useBase).sumOf { InsightsCalculator.value(it, useBase)!! }
            fun sum(p: Part) = sum(ChartSlice(range, p))
            assertTrue(r.byCategory.size > 6)
            for ((id, v) in r.byCategory) assertEquals("category $id", v, sum(Part.Category(id)))
            assertEquals("other", r.byCategory.drop(6).sumOf { it.second }, sum(Part.OtherThan(r.byCategory.take(6).map { it.first }.toSet())))
            for ((id, v) in r.byAccount) assertEquals("account $id", v, sum(Part.Account(id)))
            for ((mode, v) in r.byPaymentMode) assertEquals("paid with $mode", v, sum(Part.PaidWith(mode)))
            for ((name, v) in r.topMerchants) assertEquals(name, v, sum(Part.Shop(name)))
            for ((day, v) in r.byWeekday) assertEquals("$day", v, sum(Part.Weekday(day)))
            for (b in r.buckets) {
                assertEquals("${b.start}", b.expenseMinor, sum(ChartSlice.bar(range, r.bucketSize, b.start)))
                assertEquals("${b.start}", b.incomeMinor, sum(ChartSlice.bar(range, r.bucketSize, b.start).copy(type = TransactionType.INCOME)))
            }
            assertEquals(r.expenseMinor, sum(Part.All))
            assertEquals(r.incomeMinor, sum(ChartSlice(range, Part.All, TransactionType.INCOME)))
        }
    }

    @Test fun aMonthsBarStaysInsideTheRange() {
        val range = DateRange(LocalDate.of(2026, 2, 10), LocalDate.of(2026, 11, 20))
        assertEquals(DateRange(LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 28)), ChartSlice.bar(range, BucketSize.MONTH, YearMonth.of(2026, 2).atDay(1)).range)
        assertEquals(DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 20)), ChartSlice.bar(range, BucketSize.MONTH, YearMonth.of(2026, 11).atDay(1)).range)
    }

    @Test fun newestOrBiggestFirst() {
        val slice = ChartSlice(DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)), Part.All)
        val newest = slice.of(rows, true)
        val biggest = slice.of(rows, true, biggest = true)
        assertEquals(newest.toSet(), biggest.toSet())
        assertTrue(newest.zipWithNext().all { (a, b) -> a.localDate >= b.localDate })
        assertTrue(biggest.zipWithNext().all { (a, b) -> a.baseAmountMinor!! >= b.baseAmountMinor!! })
    }

    /** Clockwise from the top: a half, a quarter, a quarter. */
    @Test fun aTapFindsItsPartOfTheRing() {
        val parts = listOf(50L, 25L, 25L)
        for ((dx, dy, part) in listOf(Triple(1f, -60f, 0), Triple(60f, 0f, 0), Triple(1f, 60f, 0), Triple(-1f, 60f, 1), Triple(-60f, 1f, 1), Triple(-60f, -1f, 2), Triple(-1f, -60f, 2))) assertEquals("$dx, $dy", part, donutPart(dx, dy, parts))
        assertNull(donutPart(10f, 10f, emptyList()))
    }
}
