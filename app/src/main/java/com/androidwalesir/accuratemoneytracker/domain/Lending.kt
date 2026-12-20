package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.dao.LoanRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType

/** What one person and you owe each other, per currency. Positive = they owe you. */
data class PersonBalance(val personId: Long, val name: String, val byCurrency: Map<String, Long>, val openLoans: Int)

/**
 * Loans are money moving between you and a person, not income or spending. The amount paid back is
 * always derived from linked transactions (never stored twice):
 *  - LENT: the loan itself left your account (EXPENSE), repayments come in (INCOME).
 *  - BORROWED: the loan came in (INCOME), repayments go out (EXPENSE).
 */
object LoanMath {
    /** The type of the transaction that records the loan being given/received. */
    fun openingType(d: LendDirection) = if (d == LendDirection.LENT) TransactionType.EXPENSE else TransactionType.INCOME

    /** The type of a repayment ("settle up") transaction. */
    fun settlementType(d: LendDirection) = if (d == LendDirection.LENT) TransactionType.INCOME else TransactionType.EXPENSE

    fun outstanding(amountMinor: Long, settledMinor: Long) = (amountMinor - settledMinor).coerceAtLeast(0)

    fun status(amountMinor: Long, settledMinor: Long): LendStatus = when {
        settledMinor <= 0 -> LendStatus.OPEN
        settledMinor >= amountMinor -> LendStatus.SETTLED
        else -> LendStatus.PARTIAL
    }

    fun outstanding(row: LoanRow) = outstanding(row.loan.amountMinor, row.settledMinor)

    /** Signed outstanding: + when they owe you, − when you owe them. */
    fun signed(row: LoanRow) = if (row.loan.direction == LendDirection.LENT) outstanding(row) else -outstanding(row)

    /** Per-person net balances. People with only settled loans have empty maps (all zero). */
    fun balances(rows: List<LoanRow>): List<PersonBalance> =
        rows.groupBy { it.loan.personId }.map { (id, loans) ->
            val by = loans.groupBy { it.loan.currency }
                .mapValues { (_, l) -> l.sumOf(::signed) }
                .filterValues { it != 0L }
            PersonBalance(id, loans.first().personName, by, loans.count { outstanding(it) > 0 })
        }.sortedWith(compareByDescending<PersonBalance> { it.openLoans > 0 }.thenBy { it.name.lowercase() })

    /** Everything still open with one person in one currency. [net]: + they owe you, − you owe them. */
    data class Open(val personId: Long, val name: String, val currency: String, val loans: List<LoanRow>) {
        val net: Long = loans.sumOf(::signed)
        /** Loans in both directions: then only everything at once can be settled, by paying the difference. */
        val mixed: Boolean = loans.map { it.loan.direction }.distinct().size > 1
        fun overdue(today: Int) = loans.any { (it.loan.dueDate ?: Int.MAX_VALUE) < today }
    }

    /** Settled loans by person, the latest first, without the ones the user took off the list. */
    fun settled(rows: List<LoanRow>): List<Pair<String, List<LoanRow>>> = rows.filter { outstanding(it) == 0L && !it.loan.isRemoved }
        .sortedWith(compareByDescending<LoanRow> { it.loan.localDate }.thenByDescending { it.loan.id })
        .groupBy { it.loan.personId }.values.map { l -> l.first().personName to l }

    /** Open loans by person, in the order of [rows] (the earliest due first). */
    fun open(rows: List<LoanRow>): List<Open> = rows.filter { outstanding(it) > 0 }
        .groupBy { it.loan.personId to it.loan.currency }
        .map { (k, l) -> Open(k.first, l.first().personName, k.second, l) }

    /**
     * How [amountMinor] pays back [open], by loan id: the oldest loans first. With loans in both directions everything is
     * settled, whatever the amount: the payments then add up to the difference. Null when it's more than is owed.
     */
    fun allocate(open: Open, amountMinor: Long): List<Pair<Long, Long>>? {
        if (open.mixed) return open.loans.map { it.loan.id to outstanding(it) }
        if (amountMinor <= 0 || amountMinor > kotlin.math.abs(open.net)) return null
        var left = amountMinor
        return open.loans.sortedWith(compareBy({ it.loan.localDate }, { it.loan.id })).mapNotNull { r ->
            minOf(left, outstanding(r)).takeIf { it > 0 }?.let { left -= it; r.loan.id to it }
        }
    }

    /** Totals across everyone, per currency: (owed to you, you owe). */
    fun totals(rows: List<LoanRow>): Map<String, Pair<Long, Long>> =
        rows.groupBy { it.loan.currency }.mapValues { (_, l) ->
            l.filter { it.loan.direction == LendDirection.LENT }.sumOf(::outstanding) to
                l.filter { it.loan.direction == LendDirection.BORROWED }.sumOf(::outstanding)
        }.filterValues { it.first != 0L || it.second != 0L }
}
