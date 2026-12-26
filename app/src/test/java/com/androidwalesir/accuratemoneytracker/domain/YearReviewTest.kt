package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.ui.feature.year.Fall
import java.time.LocalDate
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YearReviewTest {
    private val today = LocalDate.of(2026, 12, 26)
    private fun row(day: Int, minor: Long?, cat: Long? = 1, shop: String? = null, type: TransactionType = TransactionType.EXPENSE) =
        StatRow(day.toLong(), type, day, minor ?: 500, "INR", minor, cat, cat, 1, null, shop)
    private val salary = (3..12).map { row(20260001 + it * 100, 50_000, null, null, TransactionType.INCOME) }
    private val year = salary + listOf(
        row(20260310, 10_000), row(20260710, 45_000, 2), row(20261108, 20_000, 3, "Sharma Store"), row(20261108, 5_000, 1, "sharma  store"), row(20261120, 9_000, 1, "Sharma Store"), row(20261121, 100, 1, "Other"),
    )

    @Test fun tellsTheYear() {
        val r = YearReview.of(year, 2026, today)!!
        assertEquals(16, r.entries)
        assertEquals((3..12).toList(), r.months.map { it.month })
        assertEquals(89_100L, r.spentMinor); assertEquals(500_000L, r.earnedMinor); assertEquals(410_900L, r.keptMinor)
        assertEquals(listOf(2L to 45_000L, 1L to 24_100L, 3L to 20_000L), r.categories)
        assertEquals(7, r.dearest!!.month)
        assertEquals(YearReview.Day(LocalDate.of(2026, 7, 10), 45_000, 2), r.biggestDay)
        assertEquals(YearReview.Shop("Sharma Store", 3), r.shop)
        assertEquals(50_000L, r.bestMonth!!.keptMinor)
    }

    @Test fun onlyTheYearAndOnlyWhatHasHappened() {
        val r = YearReview.of(year + row(20250505, 99_999) + row(20261230, 99_999), 2026, today)!!
        assertEquals(89_100L, r.spentMinor)
        // A year that's over has all months up to December.
        assertEquals(12, YearReview.of(year, 2026, LocalDate.of(2027, 1, 5))!!.months.last().month)
    }

    @Test fun otherCurrenciesAreCountedNotAdded() {
        val r = YearReview.of(year + row(20261001, null), 2026, today)!!
        assertEquals(1, r.unconverted); assertEquals(89_100L, r.spentMinor)
    }

    @Test fun noStoryWithoutEntries() {
        assertNull(YearReview.of(year.take(9), 2026, today))
        assertNull(YearReview.of(List(20) { row(20260101 + it, 100, null, null, TransactionType.INCOME) }, 2026, today))
    }

    @Test fun noShopAndNoBestMonthWithoutReason() {
        val r = YearReview.of(List(20) { row(20260301 + it, 1_000, 1, "Shop $it") }, 2026, today)!!
        assertNull(r.shop); assertNull(r.bestMonth); assertTrue(r.keptMinor < 0)
    }

    @Test fun offeredAroundNewYear() {
        assertNull(YearReview.offered(LocalDate.of(2026, 12, 19)))
        assertEquals(2026, YearReview.offered(LocalDate.of(2026, 12, 20)))
        assertEquals(2026, YearReview.offered(LocalDate.of(2027, 1, 31)))
        assertNull(YearReview.offered(LocalDate.of(2027, 2, 1)))
    }

    /** Whatever the shares are, the balls come to rest inside the screen, below the title and beside each other. */
    @Test fun ballsLieStill() {
        for (shares in listOf(listOf(1f), listOf(.01f, .99f), listOf(.05f, .06f, .08f, .09f, .12f, .15f, .18f, .27f), List(8) { .125f }, List(7) { .01f } + .93f)) {
            val f = Fall(shares)
            for (i in shares.indices) {
                assertTrue("$shares ball $i", f.x(7f, i) in f.radius[i]..(400 - f.radius[i]) && f.y(7f, i) + f.radius[i] <= 868 && f.y(7f, i) - f.radius[i] > 235)
                assertTrue(hypot(f.x(7.5f, i) - f.x(7f, i), f.y(7.5f, i) - f.y(7f, i)) < 12)
                for (j in 0 until i) assertTrue("$shares $i on $j", hypot(f.x(7f, i) - f.x(7f, j), f.y(7f, i) - f.y(7f, j)) > (f.radius[i] + f.radius[j]) * .93)
            }
        }
    }
}
