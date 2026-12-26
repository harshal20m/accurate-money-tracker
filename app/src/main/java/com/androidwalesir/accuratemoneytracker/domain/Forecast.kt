package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.SpendRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.sqrt

/** How much will be spent by the end of the month: what is spent, the bills still to come, and the everyday things. */
data class Forecast(
    val range: DateRange,
    val today: LocalDate,
    val spentMinor: Long,
    /** Spent up to each day from the first to today. */
    val soFar: List<Long>,
    val bills: List<Bill>,
    /** Days still to come. Today is one of them until about half of a usual day was spent. */
    val days: Int,
    val perDayMinor: Long,
    val lowMinor: Long,
    val highMinor: Long,
    /** All of the month before, if it was written down. */
    val lastMonthMinor: Long?,
) {
    data class Bill(val name: String, val categoryId: Long?, val date: LocalDate, val minor: Long)

    val billsMinor get() = bills.sumOf { it.minor }
    val everydayMinor get() = perDayMinor * days
    val totalMinor get() = spentMinor + billsMinor + everydayMinor
    /** As exact as a guess can be: 35,258 is "about 35,300". */
    val aboutMinor get() = Forecaster.round(totalMinor, 3)
}

object Forecaster {
    /** How far back the entries have to go: enough for a monthly bill to show up three or four times. */
    const val DAYS = 130L
    private const val WINDOW = 60L
    /** With fewer days there is nothing to go by. */
    private const val LEAST_DAYS = 7
    private const val LEAST_ENTRIES = 5
    /** One entry worth more than so many ordinary days (a new phone) says nothing about tomorrow. */
    private const val ONE_OFF = 9.0

    /**
     * [rows]: spending of the last [DAYS]. [reminded]: bills the app asked for ("ruleId:yyyyMMdd"). [hidden]: payments the
     * user said don't repeat. Null when too little is known, or the month is over.
     */
    fun of(rows: List<SpendRow>, rules: List<RecurringRuleEntity>, reminded: Set<String>, hidden: Set<String>, today: LocalDate, range: DateRange, previous: DateRange, base: String, unit: Long): Forecast? {
        val money = rows.filter { it.baseAmountMinor != null }
        val first = money.minOfOrNull { it.localDate }?.let(DayKey::toDate) ?: return null
        val inMonth = money.filter { it.localDate in range.startKey..range.endKey }
        val repeats = Repeats.find(money, today).filter { it.key !in hidden }

        // Everyday spending: neither a bill nor a big one-off.
        val regular = repeats.flatMap { it.ids }.toSet()
        val everyday = money.filter { it.recurringRuleId == null && it.id !in regular }
        val from = maxOf(today.minusDays(WINDOW), first)
        val window = ChronoUnit.DAYS.between(from, today).toInt()
        val seen = everyday.filter { it.localDate in DayKey.of(from)..DayKey.of(today.minusDays(1)) }.toMutableList()
        if (window < LEAST_DAYS || seen.size < LEAST_ENTRIES) return null
        while (true) {
            val big = seen.maxByOrNull { it.baseAmountMinor!! } ?: break
            if (big.baseAmountMinor!! <= ONE_OFF * (seen.sumOf { it.baseAmountMinor!! } - big.baseAmountMinor) / window) break
            seen -= big
        }
        val perDay = seen.sumOf { it.baseAmountMinor!! }.toDouble() / window

        // One cup of tea doesn't make a day: today still counts until about half of the usual was spent.
        val spentToday = everyday.filter { it.localDate == DayKey.of(today) }.sumOf { it.baseAmountMinor!! }
        val days = ChronoUnit.DAYS.between(today, range.endInclusive).toInt() + if (spentToday * 2 >= perDay) 0 else 1
        val bills = bills(money, rules, reminded, repeats, today, range.endInclusive, base)
        if (days <= 0 && bills.isEmpty()) return null

        val spent = inMonth.sumOf { it.baseAmountMinor!! }
        val pace = roundPace(perDay, unit)
        val sure = spent + bills.sumOf { it.minor }
        val total = sure + pace * days
        // Four out of five months should end between these two.
        val byDay = seen.groupBy { it.localDate }.mapValues { (_, l) -> l.sumOf { it.baseAmountMinor!! }.toDouble() }
        val variance = (byDay.values.sumOf { it * it } - window * perDay * perDay).coerceAtLeast(0.0) / (window - 1)
        val spread = 1.28 * sqrt(variance * days * (1 + days.toDouble() / window))

        val soFar = generateSequence(range.start) { it.plusDays(1) }.takeWhile { !it.isAfter(minOf(today, range.endInclusive)) }
            .map { d -> inMonth.filter { it.localDate == DayKey.of(d) }.sumOf { it.baseAmountMinor!! } }.runningFold(0L, Long::plus).drop(1).toList()
        return Forecast(
            range, today, spent, soFar, bills, days, pace, round(maxOf(sure, (total - spread).toLong()), 3), round((total + spread).toLong(), 3),
            money.filter { it.localDate in previous.startKey..previous.endKey }.sumOf { it.baseAmountMinor!! }.takeIf { !first.isAfter(previous.start.plusDays(3)) },
        )
    }

    private fun bills(rows: List<SpendRow>, rules: List<RecurringRuleEntity>, reminded: Set<String>, repeats: List<Repeat>, today: LocalDate, end: LocalDate, base: String): List<Forecast.Bill> {
        val spending = rules.filter { it.type == TransactionType.EXPENSE }
        val lastFor = rows.filter { it.recurringRuleId != null }.associate { it.recurringRuleId!! to it.baseAmountMinor }
        val paid = rows.filter { it.recurringRuleId != null }.groupBy { it.recurringRuleId!! }.mapValues { (_, l) -> l.maxOf { it.localDate } }
        val found = mutableListOf<Forecast.Bill>()
        fun add(r: RecurringRuleEntity, date: LocalDate) {
            // In another currency: what it came to last time. Without that it can't be told.
            val minor = if (r.currency == base) r.amountMinor else lastFor[r.id] ?: return
            found += Forecast.Bill(r.merchant ?: r.note ?: "", r.categoryId, date, minor)
        }
        for (r in spending.filter { it.isActive }) {
            var d = DayKey.toDate(r.nextDueLocalDate)
            var left = r.occurrencesLeft ?: Int.MAX_VALUE
            val stop = minOf(end, r.endDate?.let(DayKey::toDate) ?: end)
            while (!d.isAfter(stop) && left-- > 0) {
                if (!d.isBefore(today) && !entered(rows, r, d)) add(r, d)
                d = Recurrence.next(d, r.frequency, r.interval, r.dayOfPeriod)
            }
        }
        // Asked for, but not entered yet.
        for (b in Notices.bills(spending, reminded, paid, today)) if (b.date.isBefore(today) && !entered(rows, b.rule, b.date)) add(b.rule, today)
        for (r in repeats) if (!r.stopped && Repeats.ruleFor(r, rules) == null) {
            var d = r.next
            while (!d.isAfter(end)) {
                found += Forecast.Bill(r.name, r.categoryId, maxOf(d, today), r.baseMinor ?: break)
                d = Recurrence.next(d, r.every.frequency, r.every.interval, if (r.every == Every.WEEK) null else r.next.dayOfMonth)
            }
        }
        return found.sortedBy { it.date }
    }

    /** The user, or a bank message, was faster than the rule: there is an entry with its name around that day. */
    private fun entered(rows: List<SpendRow>, r: RecurringRuleEntity, date: LocalDate): Boolean {
        val near = DayKey.of(date.minusDays(3))..DayKey.of(date.plusDays(14))
        val name = (r.merchant ?: r.note)?.let(Repeats::key)
        return rows.any { it.localDate in near && (it.recurringRuleId == r.id || name != null && it.recurringRuleId == null && (it.merchant ?: it.note)?.let(Repeats::key) == name) }
    }

    /** To [digits] figures: 35,258 with 3 is 35,300. */
    fun round(minor: Long, digits: Int): Long = BigDecimal(minor).round(MathContext(digits, RoundingMode.HALF_UP)).toLong()

    /** "About 620 a day": two figures, but never finer than one whole [unit]. */
    private fun roundPace(perDay: Double, unit: Long): Long {
        val two = round(perDay.toLong(), 2)
        return if (two >= 10 * unit) two else (perDay / unit).let { Math.round(it) * unit }.takeIf { it > 0 } ?: perDay.toLong()
    }
}
