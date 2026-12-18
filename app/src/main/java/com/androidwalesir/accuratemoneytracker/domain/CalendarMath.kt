package com.androidwalesir.accuratemoneytracker.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.sqrt

object CalendarMath {
    /** Cells for a month grid: leading/trailing nulls so rows are full weeks starting on [firstDay]. */
    fun monthCells(month: YearMonth, firstDay: DayOfWeek): List<LocalDate?> {
        val first = month.atDay(1)
        val lead = (first.dayOfWeek.value - firstDay.value + 7) % 7
        val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
        val cells = List<LocalDate?>(lead) { null } + days
        val trail = (7 - cells.size % 7) % 7
        return cells + List(trail) { null }
    }

    fun weekStart(date: LocalDate, firstDay: DayOfWeek): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(firstDay))

    /** Weekday headers in display order. */
    fun weekdays(firstDay: DayOfWeek): List<DayOfWeek> = (0..6).map { firstDay.plus(it.toLong()) }

    /**
     * Heat level 0..4 for a day's spending relative to the month's biggest day.
     * Square-root scale so small days are still visible next to one huge day.
     */
    fun heatLevel(amount: Long, max: Long): Int {
        if (amount <= 0 || max <= 0) return 0
        return ceil(4 * sqrt(amount.toDouble() / max)).toInt().coerceIn(1, 4)
    }
}
