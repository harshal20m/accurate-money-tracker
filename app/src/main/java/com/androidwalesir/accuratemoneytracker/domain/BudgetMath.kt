package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.DayOfWeek
import java.time.LocalDate

/** A budget evaluated for the period containing "today". All amounts are base-currency minor units. */
data class BudgetStatus(
    val budget: BudgetEntity,
    val range: DateRange,
    /** Budget amount, plus the previous period's leftover (or minus its overspend) when rollover is on. */
    val limitMinor: Long,
    val spentMinor: Long,
    /** Expenses in this budget without a base amount (not counted). */
    val unconverted: Int,
    /** The part of [spentMinor] that was spent today. */
    val todayMinor: Long = 0,
) {
    val remainingMinor get() = limitMinor - spentMinor
    val fraction: Float get() = if (limitMinor <= 0) (if (spentMinor > 0) 1f else 0f) else spentMinor.toFloat() / limitMinor
    val percent: Int get() = if (limitMinor <= 0) (if (spentMinor > 0) 100 else 0) else (spentMinor * 100 / limitMinor).toInt()

    /**
     * What can still be spent [today] so that the budget lasts: every day that's left, today included, gets the same share of
     * what was there this morning. Negative once today took more than its share, or the budget is used up.
     */
    fun leftToday(today: LocalDate): Long {
        val morning = remainingMinor + todayMinor
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, range.endInclusive) + 1
        return if (remainingMinor < 0 || days <= 0) remainingMinor else morning / days - todayMinor
    }
}

object BudgetMath {
    /** The budget period containing [today], or null for a custom budget that has no dates. */
    fun period(b: BudgetEntity, today: LocalDate, monthStartDay: Int, firstDay: DayOfWeek): DateRange? = when (b.period) {
        BudgetPeriod.WEEKLY -> Periods.weekContaining(today, firstDay)
        BudgetPeriod.MONTHLY -> Periods.monthContaining(today, monthStartDay)
        BudgetPeriod.CUSTOM -> {
            val s = b.customStart ?: return null
            val e = b.customEnd ?: return null
            DateRange(DayKey.toDate(minOf(s, e)), DayKey.toDate(maxOf(s, e)))
        }
    }

    /** The period before [current]; custom budgets have none, so they never roll over. */
    fun previous(b: BudgetEntity, current: DateRange, monthStartDay: Int): DateRange? = when (b.period) {
        BudgetPeriod.WEEKLY -> DateRange(current.start.minusWeeks(1), current.start.minusDays(1))
        BudgetPeriod.MONTHLY -> Periods.monthContaining(current.start.minusDays(1), monthStartDay)
        BudgetPeriod.CUSTOM -> null
    }

    /** True when an expense row counts towards [b] (overall, or the category and its subcategories). */
    fun matches(b: BudgetEntity, row: StatRow): Boolean =
        row.type == TransactionType.EXPENSE && (b.categoryId == null || row.categoryId == b.categoryId || row.topCategoryId == b.categoryId)

    /** Base-currency spend in [range] and the number of unconverted rows. */
    fun spent(b: BudgetEntity, rows: List<StatRow>, range: DateRange): Pair<Long, Int> {
        var sum = 0L
        var unconverted = 0
        for (r in rows) {
            if (r.localDate < range.startKey || r.localDate > range.endKey || !matches(b, r)) continue
            val v = r.baseAmountMinor
            if (v == null) unconverted++ else sum = Math.addExact(sum, v)
        }
        return sum to unconverted
    }

    /**
     * Evaluates [b] for today's period. [rows] must cover the previous period too when rollover is on.
     * Rollover carries one period: last period's leftover is added, an overspend is subtracted.
     */
    fun evaluate(b: BudgetEntity, rows: List<StatRow>, today: LocalDate, monthStartDay: Int, firstDay: DayOfWeek): BudgetStatus? {
        val range = period(b, today, monthStartDay, firstDay) ?: return null
        val (spent, unconverted) = spent(b, rows, range)
        val carry = if (b.rollover) previous(b, range, monthStartDay)?.let { b.amountMinor - spent(b, rows, it).first } ?: 0 else 0
        return BudgetStatus(b, range, b.amountMinor + carry, spent, unconverted, spent(b, rows, DateRange(today, today)).first)
    }

    /** The full date range evaluation needs (current period, plus the previous one for rollover). */
    fun queryRange(b: BudgetEntity, today: LocalDate, monthStartDay: Int, firstDay: DayOfWeek): DateRange? {
        val cur = period(b, today, monthStartDay, firstDay) ?: return null
        val prev = if (b.rollover) previous(b, cur, monthStartDay) else null
        return DateRange(prev?.start ?: cur.start, cur.endInclusive)
    }

    fun thresholds(s: String): List<Int> =
        s.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..500 }.distinct().sorted()

    /**
     * The highest threshold reached above every threshold already alerted this period, or null.
     * Crossing 50% and 80% at once sends one alert (80%), and 50% never follows it.
     */
    fun alertFor(status: BudgetStatus, alreadySent: Set<Int>): Int? {
        val floor = alreadySent.maxOrNull() ?: 0
        return thresholds(status.budget.alertThresholds).filter { status.percent >= it && it > floor }.maxOrNull()
    }

    /** Key stored once an alert fires, so each threshold alerts once per period. */
    fun alertKey(status: BudgetStatus, threshold: Int) = "${status.budget.id}:${status.range.startKey}:$threshold"
}
