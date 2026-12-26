package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** What went onto a card (payments, refunds) and off it (purchases) on one day. */
data class CardMove(val accountId: Long, val day: Int, val inMinor: Long, val outMinor: Long)

/** The latest bill of a credit card, worked out from its statement day. Amounts are what's owed, so above zero. */
data class CardBill(
    val account: AccountEntity,
    /** The statement day: everything up to it is on this bill. */
    val date: LocalDate,
    val due: LocalDate?,
    val totalMinor: Long,
    val paidMinor: Long,
    /** Everything owed on the card now, also what comes on the next bill. */
    val owedMinor: Long,
) {
    val leftMinor get() = (totalMinor - paidMinor).coerceAtLeast(0)
    val nextMinor get() = (owedMinor - leftMinor).coerceAtLeast(0)
    fun daysLeft(today: LocalDate): Long? = due?.let { ChronoUnit.DAYS.between(today, it) }
}

object CardBills {
    /** Days before the due day that the reminder comes. */
    const val REMIND_DAYS = 3L

    private fun day(month: YearMonth, day: Int) = month.atDay(day.coerceIn(1, month.lengthOfMonth()))

    /** The last statement day up to [today]; the 31st is the last day in shorter months. */
    fun statement(day: Int, today: LocalDate): LocalDate = YearMonth.from(today).let { m -> day(m, day).takeIf { !it.isAfter(today) } ?: day(m.minusMonths(1), day) }

    fun due(day: Int, statement: LocalDate): LocalDate = YearMonth.from(statement).let { m -> day(m, day).takeIf { it.isAfter(statement) } ?: day(m.plusMonths(1), day) }

    /** Null without a statement day, or when nothing was owed on it. Money that came onto the card since then pays this bill first; so do refunds. */
    fun of(card: AccountWithBalance, moves: List<CardMove>, today: LocalDate): CardBill? {
        val a = card.account
        if (a.type != AccountType.CREDIT_CARD || a.isArchived) return null
        val date = statement(a.statementDay ?: return null, today)
        val since = moves.filter { it.accountId == a.id && it.day > DayKey.of(date) }
        val paid = since.sumOf { it.inMinor }
        val total = -(card.balanceMinor - paid + since.sumOf { it.outMinor })
        if (total <= 0) return null
        return CardBill(a, date, a.dueDay?.let { due(it, date) }, total, paid, (-card.balanceMinor).coerceAtLeast(0))
    }

    /** 0 = nothing to say yet, 1 = due in the next days, 2 = due today, 3 = late. */
    fun step(bill: CardBill, today: LocalDate): Int {
        val days = bill.daysLeft(today) ?: return 0
        return when {
            bill.leftMinor <= 0 || days > REMIND_DAYS -> 0
            days > 0 -> 1
            days == 0L -> 2
            else -> 3
        }
    }

    fun key(bill: CardBill, step: Int) = "C:${bill.account.id}:${DayKey.of(bill.date)}:$step"
}
