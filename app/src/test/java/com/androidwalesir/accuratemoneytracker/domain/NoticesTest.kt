package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.dao.LoanRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendBorrowEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticesTest {
    private val today = LocalDate.of(2026, 12, 20)
    private fun loan(id: Long, day: Int, due: Int? = null, settled: Long = 0, person: Long = 1) =
        LoanRow(LendBorrowEntity(id = id, personId = person, direction = LendDirection.LENT, amountMinor = 50_000, currency = "INR", localDate = day, dueDate = due), "Raj", settled)

    private fun rule(id: Long, next: Int, mode: RecurringMode = RecurringMode.REMIND) = RecurringRuleEntity(
        id = id, kind = RecurringKind.RENT, type = TransactionType.EXPENSE, amountMinor = 1, currency = "INR", accountId = 1, frequency = Frequency.MONTHLY, startDate = 20260101, mode = mode, nextDueLocalDate = next,
    )

    @Test fun loansAreAskedAboutEveryFewDays() {
        fun step(r: LoanRow, every: Int = 7) = LoanReminders.step(r, today, every)
        assertEquals("not yet", 0, step(loan(1, 20261214)))
        assertEquals("a week later", 1, step(loan(1, 20261213)))
        assertEquals("two weeks later", 2, step(loan(1, 20261206)))
        assertEquals("only on due dates", 0, step(loan(1, 20261101), every = 0))
        assertEquals("a due date comes first", 0, step(loan(1, 20261101, due = 20261225)))
        assertEquals(1, step(loan(1, 20261101, due = 20261220)))
        assertEquals("again a week after it", 2, step(loan(1, 20261101, due = 20261213)))
        assertEquals("paid back", 0, step(loan(1, 20261101, settled = 50_000)))
    }

    @Test fun aClearedLoanComesBackWithTheNextReminder() {
        val rows = listOf(loan(1, 20261210), loan(2, 20261219))
        val n = Notices.loans(rows, today, 7).single()
        assertEquals("one line for a person, with everything open", 100_000, n.open.net)
        assertEquals(10, n.days)
        assertEquals("the same until the next reminder", n.key, Notices.loans(rows, today.plusDays(3), 7).single().key)
        assertNotEquals(n.key, Notices.loans(rows, today.plusDays(4), 7).single().key)
        assertTrue(Notices.loans(listOf(loan(1, 20261201, due = 20261219)), today, 7).single().urgent)
    }

    @Test fun billsStayUntilTheyAreEntered() {
        val rules = listOf(rule(1, 20270115), rule(2, 20261222), rule(3, 20261230), rule(4, 20261221, RecurringMode.AUTO_CREATE))
        fun ids(reminded: Set<String>, paid: Map<Long, Int> = emptyMap(), on: LocalDate = today) = Notices.bills(rules, reminded, paid, on).map { it.rule.id to it.urgent }
        assertEquals("overdue, then the one in two days", listOf(1L to true, 2L to false), ids(setOf("1:20261215")))
        assertEquals("paid, even a little early", listOf(2L to false), ids(setOf("1:20261215"), mapOf(1L to 20261213)))
        assertEquals("last month's payment doesn't count", listOf(1L to true, 2L to false), ids(setOf("1:20261215"), mapOf(1L to 20261115)))
        assertEquals("not forever", listOf(2L to false), ids(setOf("1:20261201")))
        assertEquals("the rule is gone", listOf(2L to false), ids(setOf("9:20261215", "rubbish")))
    }
}
