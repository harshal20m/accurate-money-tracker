package com.androidwalesir.accuratemoneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZonedDateTime

class ReminderTimeTest {
    private val all = DayOfWeek.entries.toSet()
    private val nine = 21 * 60
    private fun at(s: String) = ZonedDateTime.parse(s)

    @Test fun todayOrTomorrow() {
        assertEquals(at("2026-12-19T21:00+05:30[Asia/Kolkata]"), ReminderTime.next(at("2026-12-19T13:00+05:30[Asia/Kolkata]"), nine, all))
        // Just fired: the next one is tomorrow, not now again.
        assertEquals(at("2026-12-20T21:00+05:30[Asia/Kolkata]"), ReminderTime.next(at("2026-12-19T21:00+05:30[Asia/Kolkata]"), nine, all))
    }

    @Test fun onlyChosenDays() {
        // 19 December 2026 is a Saturday.
        assertEquals(at("2026-12-21T07:30Z[UTC]"), ReminderTime.next(at("2026-12-19T08:00Z[UTC]"), 450, setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)))
        assertEquals("a week later", at("2026-12-26T07:30Z[UTC]"), ReminderTime.next(at("2026-12-19T08:00Z[UTC]"), 450, setOf(DayOfWeek.SATURDAY)))
        assertNull(ReminderTime.next(at("2026-12-19T08:00Z[UTC]"), 450, emptySet()))
    }

    @Test fun staysAtNineWhenTheClocksChange() {
        assertEquals(at("2026-03-29T21:00+02:00[Europe/Berlin]"), ReminderTime.next(at("2026-03-28T22:00+01:00[Europe/Berlin]"), nine, all))
    }
}
