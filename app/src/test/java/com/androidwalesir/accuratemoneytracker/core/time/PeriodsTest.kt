package com.androidwalesir.accuratemoneytracker.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class PeriodsTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun dayKeyRoundTrip() {
        assertEquals(20261218, DayKey.of(d("2026-12-18")))
        assertEquals(d("2026-02-03"), DayKey.toDate(20260203))
    }

    @Test fun sameInstantIsDifferentLocalDayAcrossZones() {
        // 2026-12-18 20:00 UTC = 19 Dec 01:30 in India, 18 Dec 12:00 in Los Angeles.
        val instant = ZonedDateTime.of(2026, 12, 18, 20, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertEquals(20261219, DayKey.of(instant, ZoneId.of("Asia/Kolkata")))
        assertEquals(20261218, DayKey.of(instant, ZoneId.of("America/Los_Angeles")))
    }

    @Test fun dstTransitionDayStaysOnSameDay() {
        // US DST starts 2026-03-08 02:00; 00:30 and 23:30 that day are both on the 8th.
        val zone = ZoneId.of("America/New_York")
        val early = ZonedDateTime.of(2026, 3, 8, 0, 30, 0, 0, zone).toInstant().toEpochMilli()
        val late = ZonedDateTime.of(2026, 3, 8, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(20260308, DayKey.of(early, zone))
        assertEquals(20260308, DayKey.of(late, zone))
    }

    @Test fun calendarMonth() {
        val r = Periods.monthContaining(d("2026-02-14"), 1)
        assertEquals(d("2026-02-01"), r.start)
        assertEquals(d("2026-02-28"), r.endInclusive)
    }

    @Test fun salaryMonthStartingOn25th() {
        assertEquals(DateRange(d("2026-11-25"), d("2026-12-24")), Periods.monthContaining(d("2026-12-18"), 25))
        assertEquals(DateRange(d("2026-12-25"), d("2027-01-24")), Periods.monthContaining(d("2026-12-25"), 25))
    }

    @Test fun monthStartAcrossYearAndLeapFebruary() {
        assertEquals(DateRange(d("2028-01-28"), d("2028-02-27")), Periods.monthContaining(d("2028-02-10"), 28))
        assertEquals(DateRange(d("2028-02-28"), d("2028-03-27")), Periods.monthContaining(d("2028-02-29"), 28))
    }

    @Test fun startDayClamped() {
        assertEquals(28, Periods.monthContaining(d("2026-05-30"), 31).start.dayOfMonth)
    }

    @Test fun weeks() {
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), Periods.weekContaining(d("2026-12-18"), DayOfWeek.MONDAY))
        assertEquals(DateRange(d("2026-12-13"), d("2026-12-19")), Periods.weekContaining(d("2026-12-18"), DayOfWeek.SUNDAY))
        assertTrue(d("2026-12-19") in Periods.weekContaining(d("2026-12-13"), DayOfWeek.SUNDAY))
    }
}
