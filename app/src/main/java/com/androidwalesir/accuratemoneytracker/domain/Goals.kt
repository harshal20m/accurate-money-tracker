package com.androidwalesir.accuratemoneytracker.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Where a savings goal stands, and what it still takes. Pure, so it can be tested. */
object GoalMath {
    data class Plan(
        val savedMinor: Long,
        val targetMinor: Long,
        /** Still to save; 0 once reached. */
        val leftMinor: Long,
        /** 0..1 for the ring. */
        val fraction: Float,
        val done: Boolean,
        /** Calendar months until the date, counting this one; null without a date, or once it has passed. */
        val monthsLeft: Int?,
        /** What to put aside each month to make it in time (rounded up); null when there's no date or nothing left. */
        val perMonthMinor: Long?,
        /** The date has passed and the goal isn't reached. */
        val late: Boolean,
    )

    /** [unit]: minor units in one whole unit (100 for rupees): the monthly amount is rounded up to whole ones. */
    fun plan(targetMinor: Long, savedMinor: Long, deadline: LocalDate?, today: LocalDate, unit: Long = 1): Plan {
        val left = (targetMinor - savedMinor).coerceAtLeast(0)
        val done = targetMinor > 0 && left == 0L
        val fraction = if (targetMinor <= 0) 0f else (savedMinor.coerceAtLeast(0).toDouble() / targetMinor).coerceIn(0.0, 1.0).toFloat()
        val late = deadline != null && !done && deadline.isBefore(today)
        val months = deadline?.takeIf { !late }?.let { (ChronoUnit.MONTHS.between(today.withDayOfMonth(1), it.withDayOfMonth(1)) + 1).toInt() }
        val perMonth = months?.takeIf { left > 0 }?.let { (left + it - 1) / it }?.let { m -> (m + unit - 1) / unit * unit }
        return Plan(savedMinor, targetMinor, left, fraction, done, months, perMonth, late)
    }
}
