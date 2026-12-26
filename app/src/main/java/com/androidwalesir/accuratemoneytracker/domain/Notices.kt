package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.LoanRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Something waiting for the user, shown behind the bell on the calendar. [key] changes when the matter does (the next
 * loan reminder, the next budget step), so clearing one hides it only until then.
 */
sealed interface Notice {
    val key: String
    /** Late or over: shown first and in red. */
    val urgent: Boolean

    data class Loan(override val key: String, val open: LoanMath.Open, val days: Long, override val urgent: Boolean) : Notice
    data class Bill(override val key: String, val rule: RecurringRuleEntity, val date: LocalDate, override val urgent: Boolean) : Notice
    data class Card(override val key: String, val bill: CardBill, val step: Int) : Notice { override val urgent get() = step >= 2 }
    data class Budget(override val key: String, val status: BudgetStatus) : Notice { override val urgent get() = status.percent >= 100 }
    data class Review(override val key: String, val count: Int) : Notice { override val urgent get() = false }
    data class Habits(override val key: String, val names: List<String>) : Notice { override val urgent get() = false }
}

/** When to ask about a loan again: on its due date, and every few days as long as it's open. */
object LoanReminders {
    /**
     * How many reminders for this loan should have come by [today]; 0 = none yet. With a due date the first one comes
     * that day, without one after [every] days. [every] = 0: only on due dates.
     */
    fun step(row: LoanRow, today: LocalDate, every: Int): Int {
        if (LoanMath.outstanding(row) <= 0) return 0
        val due = row.loan.dueDate?.let(DayKey::toDate)
        val days = ChronoUnit.DAYS.between(due ?: DayKey.toDate(row.loan.localDate), today)
        return when {
            days < 0 -> 0
            every <= 0 -> if (due != null) 1 else 0
            else -> (days / every).toInt() + if (due != null) 1 else 0
        }
    }

    /** Remembers what was sent. The first one on a due date keeps the key older versions used, so it doesn't come twice. */
    fun key(row: LoanRow, step: Int): String = if (row.loan.dueDate != null && step == 1) "${row.loan.id}:${row.loan.dueDate}" else "${row.loan.id}:${row.loan.dueDate ?: 0}:$step"
}

object Notices {
    /** Days a bill stays on the list after it was due, unless it's entered or cleared. */
    const val BILL_DAYS = 14L
    private const val SOON_DAYS = 2L
    private const val BUDGET_LOW = 80

    fun loans(rows: List<LoanRow>, today: LocalDate, every: Int): List<Notice.Loan> = LoanMath.open(rows).mapNotNull { o ->
        val steps = o.loans.map { it to LoanReminders.step(it, today, every) }.filter { it.second > 0 }
        if (steps.isEmpty()) return@mapNotNull null
        val since = steps.minOf { (r, _) -> r.loan.dueDate ?: r.loan.localDate }
        Notice.Loan("L:${o.personId}:${o.currency}:" + steps.joinToString(",") { (r, n) -> "${r.loan.id}.$n" }, o, ChronoUnit.DAYS.between(DayKey.toDate(since), today), o.overdue(DayKey.of(today)))
    }

    /**
     * Bills the user pays themselves: the ones due in the next days, and the [reminded] ones ("ruleId:yyyyMMdd") until
     * they're entered. [paid]: the latest entry for each rule. Paying up to three days early counts.
     */
    fun bills(rules: List<RecurringRuleEntity>, reminded: Set<String>, paid: Map<Long, Int>, today: LocalDate): List<Notice.Bill> {
        val byId = rules.associateBy { it.id }
        fun open(id: Long, date: LocalDate) = (paid[id] ?: 0) < DayKey.of(date.minusDays(3))
        val late = reminded.mapNotNull { k ->
            val (id, day) = k.split(':').mapNotNull(String::toLongOrNull).takeIf { it.size == 2 } ?: return@mapNotNull null
            val rule = byId[id] ?: return@mapNotNull null
            rule to DayKey.toDate(day.toInt())
        }.filter { (_, d) -> !d.isAfter(today) && ChronoUnit.DAYS.between(d, today) <= BILL_DAYS }
        val soon = rules.filter { it.isActive && it.mode == RecurringMode.REMIND }.map { it to DayKey.toDate(it.nextDueLocalDate) }.filter { (_, d) -> !d.isAfter(today.plusDays(SOON_DAYS)) }
        return (late + soon).distinct().filter { (r, d) -> open(r.id, d) }.sortedBy { it.second }
            .map { (r, d) -> Notice.Bill("B:${r.id}:${DayKey.of(d)}", r, d, d.isBefore(today)) }
    }

    /** Card bills due in the next days or late, the earliest first. */
    fun cards(bills: Collection<CardBill>, today: LocalDate): List<Notice.Card> = bills.sortedBy { it.due }.mapNotNull { b ->
        CardBills.step(b, today).takeIf { it > 0 }?.let { Notice.Card(CardBills.key(b, it), b, it) }
    }

    /** Budgets running low; the steps below [BUDGET_LOW] percent only send a notification. */
    fun budgets(statuses: List<BudgetStatus>): List<Notice.Budget> = statuses.filter { it.percent >= BUDGET_LOW }.mapNotNull { s ->
        val step = BudgetMath.alertFor(s, emptySet()) ?: return@mapNotNull null
        Notice.Budget("G:${BudgetMath.alertKey(s, step)}", s)
    }

    /** Urgent ones first, otherwise in the given order. */
    fun sorted(all: List<Notice>): List<Notice> = all.sortedBy { !it.urgent }
}
