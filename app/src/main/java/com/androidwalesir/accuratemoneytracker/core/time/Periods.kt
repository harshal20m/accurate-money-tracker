package com.androidwalesir.accuratemoneytracker.core.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** An inclusive local-date range. */
data class DateRange(val start: LocalDate, val endInclusive: LocalDate) {
    operator fun contains(date: LocalDate) = !date.isBefore(start) && !date.isAfter(endInclusive)
    val startKey get() = DayKey.of(start)
    val endKey get() = DayKey.of(endInclusive)
}

object Periods {
    /** Month start day is limited to 1..28 so every month has that day (simpler than end-of-month rules). */
    const val MAX_MONTH_START_DAY = 28

    /**
     * The budget "month" containing [date] when the user's month starts on [startDay]
     * (e.g. salary on the 25th: 25 Nov – 24 Dec).
     */
    fun monthContaining(date: LocalDate, startDay: Int): DateRange {
        val s = startDay.coerceIn(1, MAX_MONTH_START_DAY)
        val start = if (date.dayOfMonth >= s) date.withDayOfMonth(s) else date.minusMonths(1).withDayOfMonth(s)
        return DateRange(start, start.plusMonths(1).minusDays(1))
    }

    /** The latest [month] (1-12) that has begun by [today]. */
    fun namedMonth(month: Int, today: LocalDate, startDay: Int): DateRange {
        val s = startDay.coerceIn(1, MAX_MONTH_START_DAY)
        val start = LocalDate.of(today.year, month, s)
        return monthContaining(if (start.isAfter(today)) start.minusYears(1) else start, s)
    }

    fun weekContaining(date: LocalDate, firstDayOfWeek: DayOfWeek): DateRange {
        val start = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
        return DateRange(start, start.plusDays(6))
    }
}
