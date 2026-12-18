package com.androidwalesir.accuratemoneytracker.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A local calendar day encoded as yyyyMMdd (e.g. 20261218). Stored on every transaction when saved,
 * so the calendar groups by an indexed Int and a transaction never moves day when the user travels.
 */
object DayKey {
    fun of(date: LocalDate): Int = date.year * 10000 + date.monthValue * 100 + date.dayOfMonth

    fun of(epochMillis: Long, zone: ZoneId): Int =
        of(Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate())

    fun toDate(key: Int): LocalDate = LocalDate.of(key / 10000, (key / 100) % 100, key % 100)
}
