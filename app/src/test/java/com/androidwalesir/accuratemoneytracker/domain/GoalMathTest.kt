package com.androidwalesir.accuratemoneytracker.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalMathTest {
    private val today = LocalDate.of(2026, 12, 23)

    @Test fun halfWayWithoutADate() {
        val p = GoalMath.plan(3_000_000, 1_500_000, null, today)
        assertEquals(1_500_000L, p.leftMinor); assertEquals(0.5f, p.fraction); assertFalse(p.done)
        assertNull(p.monthsLeft); assertNull(p.perMonthMinor); assertFalse(p.late)
    }

    @Test fun perMonthCountsThisMonthAndRoundsUp() {
        // December to March: Dec, Jan, Feb, Mar.
        val p = GoalMath.plan(1_000_001, 1, LocalDate.of(2027, 3, 10), today)
        assertEquals(4, p.monthsLeft); assertEquals(250_000L, p.perMonthMinor)
        // Due this month: all of it now.
        assertEquals(400L, GoalMath.plan(500, 100, LocalDate.of(2026, 12, 31), today).perMonthMinor)
        // ₹18,000 over 7 months is ₹2,571.43: shown as whole rupees, rounded up.
        assertEquals(257_200L, GoalMath.plan(3_000_000, 1_200_000, LocalDate.of(2027, 6, 23), today, unit = 100).perMonthMinor)
    }

    @Test fun reachedAndOverReached() {
        val p = GoalMath.plan(1000, 1200, LocalDate.of(2026, 1, 1), today)
        assertTrue(p.done); assertEquals(0L, p.leftMinor); assertEquals(1f, p.fraction)
        assertFalse("a reached goal is never late", p.late); assertNull(p.perMonthMinor)
    }

    @Test fun lateAndTakenOut() {
        val late = GoalMath.plan(1000, 200, LocalDate.of(2026, 12, 1), today)
        assertTrue(late.late); assertNull(late.monthsLeft); assertNull(late.perMonthMinor)
        assertEquals("more taken out than put in shows an empty ring", 0f, GoalMath.plan(1000, -50, null, today).fraction)
    }
}
