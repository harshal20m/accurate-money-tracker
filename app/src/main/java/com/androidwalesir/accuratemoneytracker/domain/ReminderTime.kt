package com.androidwalesir.accuratemoneytracker.domain

import java.time.DayOfWeek
import java.time.ZonedDateTime

object ReminderTime {
    /** The next time after [now] at [minuteOfDay] on one of [days] (local time, so it follows clock changes). */
    fun next(now: ZonedDateTime, minuteOfDay: Int, days: Set<DayOfWeek>): ZonedDateTime? =
        (0L..7L).map { now.toLocalDate().plusDays(it) }.filter { it.dayOfWeek in days }
            .map { it.atTime(minuteOfDay / 60, minuteOfDay % 60).atZone(now.zone) }
            .firstOrNull { it.isAfter(now) }
}
