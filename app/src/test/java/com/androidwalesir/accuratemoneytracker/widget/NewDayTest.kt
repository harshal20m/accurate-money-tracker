package com.androidwalesir.accuratemoneytracker.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class NewDayTest {
    private fun next(now: String) = NewDayReceiver.nextDay(ZonedDateTime.parse(now)).toString()

    @Test fun theNextMidnight() {
        assertEquals("2026-12-26T00:00+05:30[Asia/Kolkata]", next("2026-12-25T23:59:59+05:30[Asia/Kolkata]"))
        // Right after midnight it's the one after, or the alarm would go off again and again.
        assertEquals("2026-12-27T00:00+05:30[Asia/Kolkata]", next("2026-12-26T00:00:00+05:30[Asia/Kolkata]"))
        assertEquals("2027-01-01T00:00+05:30[Asia/Kolkata]", next("2026-12-31T08:00+05:30[Asia/Kolkata]"))
    }

    @Test fun aDayThatStartsAtOne() {
        // Lebanon moves its clocks forward at midnight.
        assertEquals("2026-03-29T01:00+03:00[Asia/Beirut]", next("2026-03-28T20:00+02:00[Asia/Beirut]"))
    }
}
