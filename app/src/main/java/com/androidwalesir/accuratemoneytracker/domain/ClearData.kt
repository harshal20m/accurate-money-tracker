package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType

/**
 * Works out what goes when the user clears some days for good. Two things must stay right without the entries:
 * the balances (an account is its opening balance plus every entry) and the loans (deleting a repayment would make
 * a settled loan look open again). Pure; `ClearDataRepository` carries it out.
 */
object ClearData {
    data class Entry(
        val id: Long, val day: Int, val type: TransactionType, val amountMinor: Long, val toAmountMinor: Long?,
        val accountId: Long, val toAccountId: Long?, val loanId: Long?, val isDeleted: Boolean,
    )

    /** [hidden]: its split bill was deleted, so the user doesn't see it any more. */
    data class Loan(val id: Long, val day: Int, val amountMinor: Long, val direction: LendDirection, val hidden: Boolean = false)

    data class Plan(
        /** Every row to delete, including what was in the trash. */
        val entryIds: List<Long>,
        val loanIds: List<Long>,
        /** Entries the user can see that go. */
        val entries: Int,
        val settledGone: Int,
        val openGone: Int,
        /** Loans from these days that stay: still open, or with payments on other days. */
        val openStay: Int,
        val settledStay: Int,
        /** Payments from these days that stay with those loans. */
        val entriesStay: Int,
        /** What the deleted entries did to each account: added to the opening balance, the balance stays the same. */
        val moved: Map<Long, Long>,
    ) {
        val isEmpty get() = entryIds.isEmpty() && loanIds.isEmpty()
    }

    fun plan(entries: List<Entry>, loans: List<Loan>, days: Set<Int>, openLoansToo: Boolean): Plan {
        val payments = entries.filter { it.loanId != null && !it.isDeleted }.groupBy { it.loanId }
        val gone = mutableSetOf<Long>()
        var settledGone = 0; var openGone = 0; var openStay = 0; var settledStay = 0
        for (l in loans) {
            val paid = payments[l.id].orEmpty()
            if (l.day !in days && paid.none { it.day in days }) continue
            if (l.hidden) { if (l.day in days) gone += l.id; continue }
            val settled = paid.filter { it.type == LoanMath.settlementType(l.direction) }.sumOf { it.amountMinor } >= l.amountMinor
            // All or nothing: half a loan would show a wrong amount.
            val whole = l.day in days && paid.all { it.day in days }
            when {
                whole && settled -> { gone += l.id; settledGone++ }
                whole && openLoansToo -> { gone += l.id; openGone++ }
                settled -> settledStay++
                else -> openStay++
            }
        }
        val (go, stay) = entries.filter { it.day in days }.partition { it.isDeleted || it.loanId == null || it.loanId in gone }
        val seen = go.filterNot { it.isDeleted }
        val moved = mutableMapOf<Long, Long>()
        fun move(account: Long, minor: Long) { moved[account] = Math.addExact(moved[account] ?: 0, minor) }
        for (e in seen) {
            move(e.accountId, if (e.type == TransactionType.INCOME) e.amountMinor else -e.amountMinor)
            if (e.type == TransactionType.TRANSFER && e.toAccountId != null) move(e.toAccountId, e.toAmountMinor ?: e.amountMinor)
        }
        return Plan(go.map { it.id }, gone.toList(), seen.size, settledGone, openGone, openStay, settledStay, stay.size, moved.filterValues { it != 0L })
    }
}
