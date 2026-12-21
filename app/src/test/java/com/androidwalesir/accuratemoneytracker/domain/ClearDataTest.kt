package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.ClearData.Entry
import com.androidwalesir.accuratemoneytracker.domain.ClearData.Loan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClearDataTest {
    private val old = 20250110
    private val new = 20261210
    private var next = 1L
    private fun e(day: Int, amount: Long, type: TransactionType = TransactionType.EXPENSE, loan: Long? = null, to: Long? = null, toAmount: Long? = null, deleted: Boolean = false) =
        Entry(next++, day, type, amount, toAmount, 1, to, loan, deleted)
    private fun lent(id: Long, day: Int) = Loan(id, day, 500, LendDirection.LENT)

    @Test fun onlyTheChosenDaysGoAndTheBalanceIsKept() {
        val rows = listOf(e(old, 100), e(old, 900, TransactionType.INCOME), e(old, 50, TransactionType.TRANSFER, to = 2, toAmount = 4), e(new, 7), e(old, 999, deleted = true))
        val p = ClearData.plan(rows, emptyList(), setOf(old), false)
        assertEquals("the trash goes too", listOf(1L, 2L, 3L, 5L), p.entryIds)
        assertEquals("but isn't counted", 3, p.entries)
        assertEquals("900 in, 100 and 50 out; 4 arrived in the other currency", mapOf(1L to 750L, 2L to 4L), p.moved)
        assertTrue(ClearData.plan(rows, emptyList(), emptySet(), true).isEmpty)
    }

    @Test fun loansGoWholeOrNotAtAll() {
        val rows = listOf(
            e(old, 500, loan = 1), e(old, 500, TransactionType.INCOME, loan = 1), // settled then
            e(old, 500, loan = 2), e(new, 500, TransactionType.INCOME, loan = 2), // paid back later
            e(old, 500, loan = 3), e(old, 200, TransactionType.INCOME, loan = 3), // still open
        )
        val loans = listOf(lent(1, old), lent(2, old), lent(3, old), lent(4, new))
        val p = ClearData.plan(rows, loans, setOf(old), openLoansToo = false)
        assertEquals(listOf(1L), p.loanIds)
        assertEquals(listOf(1L, 2L), p.entryIds)
        assertEquals(listOf(1, 0, 1, 1, 3), listOf(p.settledGone, p.openGone, p.openStay, p.settledStay, p.entriesStay))

        val all = ClearData.plan(rows, loans, setOf(old), openLoansToo = true)
        assertEquals("the one paid back later still stays: its repayment would become income", listOf(1L, 3L), all.loanIds)
        assertEquals(1, all.openGone)
        assertEquals("a loan from another day isn't touched", listOf(1L, 3L), ClearData.plan(rows, loans, setOf(old, 20260101), true).loanIds)
    }

    @Test fun debtsWithoutPaymentsAndHiddenSharesAreLoansToo() {
        val loans = listOf(lent(1, old), Loan(2, old, 300, LendDirection.BORROWED, hidden = true))
        assertEquals("open, so it stays; the deleted split's share goes", listOf(2L), ClearData.plan(emptyList(), loans, setOf(old), false).loanIds)
        assertEquals(1, ClearData.plan(emptyList(), loans, setOf(old), false).openStay)
    }
}
