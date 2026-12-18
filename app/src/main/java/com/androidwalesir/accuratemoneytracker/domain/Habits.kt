package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitCheckinEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitResult
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitRuleType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class HabitState {
    MET, MISSED,
    /** The current period: not decided yet (on track so far). */
    PENDING,
    SKIPPED,
    /** Before the habit existed, or a past manual period without a check-in. */
    NONE,
}

data class HabitPeriodState(val range: DateRange, val state: HabitState)

data class HabitProgress(
    val habit: HabitEntity,
    /** Oldest first; the last one is the current period. */
    val history: List<HabitPeriodState>,
    val streak: Int,
    /** MAX_PER_PERIOD: spent so far in the current period (base currency). */
    val currentSpentMinor: Long = 0,
) {
    val current get() = history.last()
}

/**
 * Evaluates habits from transactions on the fly (nothing cached), so editing an old entry is always
 * reflected. Only MANUAL habits store check-ins. Spending amounts use base-currency values; unconverted
 * foreign entries count as "spent something" for no-spend rules but add nothing to MAX_PER_PERIOD.
 */
object HabitEvaluator {

    /** Rule types that only make sense per day. */
    fun dailyOnly(t: HabitRuleType) = t == HabitRuleType.NO_SPEND_DAY || t == HabitRuleType.LOG_EVERY_DAY

    fun effectivePeriod(h: HabitEntity) = if (dailyOnly(h.ruleType)) HabitPeriod.DAY else h.period

    /** The last [count] periods ending with the one containing [today], oldest first. */
    fun periods(h: HabitEntity, today: LocalDate, firstDay: DayOfWeek, count: Int): List<DateRange> =
        when (effectivePeriod(h)) {
            HabitPeriod.DAY -> (count - 1 downTo 0).map { today.minusDays(it.toLong()).let { d -> DateRange(d, d) } }
            HabitPeriod.WEEK -> {
                val cur = Periods.weekContaining(today, firstDay)
                (count - 1 downTo 0).map { DateRange(cur.start.minusWeeks(it.toLong()), cur.endInclusive.minusWeeks(it.toLong())) }
            }
        }

    private fun matchesCategory(h: HabitEntity, r: StatRow) =
        h.categoryId == null || r.categoryId == h.categoryId || r.topCategoryId == h.categoryId

    fun state(
        h: HabitEntity,
        range: DateRange,
        today: LocalDate,
        createdDay: LocalDate,
        expenses: List<StatRow>,
        loggedDays: Set<Int>,
        checkins: Map<Int, HabitResult>,
    ): HabitState {
        if (range.endInclusive.isBefore(createdDay)) return HabitState.NONE
        val isCurrent = today in range
        val inRange = expenses.filter { it.type == TransactionType.EXPENSE && it.localDate in range.startKey..range.endKey }
        return when (h.ruleType) {
            HabitRuleType.MANUAL -> when (checkins[range.startKey]) {
                HabitResult.MET -> HabitState.MET
                HabitResult.MISSED -> HabitState.MISSED
                HabitResult.SKIPPED -> HabitState.SKIPPED
                null -> if (isCurrent) HabitState.PENDING else HabitState.NONE
            }
            HabitRuleType.NO_SPEND_CATEGORY, HabitRuleType.NO_SPEND_DAY -> {
                val spent = inRange.any { h.ruleType == HabitRuleType.NO_SPEND_DAY || matchesCategory(h, it) }
                when {
                    spent -> HabitState.MISSED
                    isCurrent -> HabitState.PENDING
                    else -> HabitState.MET
                }
            }
            HabitRuleType.MAX_PER_PERIOD -> {
                val total = inRange.filter { matchesCategory(h, it) }.sumOf { it.baseAmountMinor ?: 0 }
                when {
                    total > (h.targetMinor ?: 0) -> HabitState.MISSED
                    isCurrent -> HabitState.PENDING
                    else -> HabitState.MET
                }
            }
            HabitRuleType.LOG_EVERY_DAY -> when {
                range.startKey in loggedDays -> HabitState.MET
                isCurrent -> HabitState.PENDING
                else -> HabitState.MISSED
            }
        }
    }

    /** Consecutive MET periods ending now. A PENDING current period neither adds nor breaks; SKIPPED is neutral. */
    fun streak(states: List<HabitState>): Int {
        var n = 0
        for ((i, s) in states.withIndex().reversed()) {
            when (s) {
                HabitState.MET -> n++
                HabitState.SKIPPED -> Unit
                HabitState.PENDING -> if (i != states.lastIndex) break
                HabitState.MISSED, HabitState.NONE -> break
            }
        }
        return n
    }

    fun progress(
        h: HabitEntity,
        today: LocalDate,
        firstDay: DayOfWeek,
        zone: ZoneId,
        expenses: List<StatRow>,
        loggedDays: Set<Int>,
        checkins: List<HabitCheckinEntity>,
        count: Int = HISTORY,
    ): HabitProgress {
        val created = Instant.ofEpochMilli(h.createdAt).atZone(zone).toLocalDate()
        val mine = checkins.filter { it.habitId == h.id }.associate { it.localDate to it.result }
        val ranges = periods(h, today, firstDay, count)
        val history = ranges.map { HabitPeriodState(it, state(h, it, today, created, expenses, loggedDays, mine)) }
        val cur = ranges.last()
        val spent = if (h.ruleType == HabitRuleType.MAX_PER_PERIOD) expenses
            .filter { it.type == TransactionType.EXPENSE && it.localDate in cur.startKey..cur.endKey && matchesCategory(h, it) }
            .sumOf { it.baseAmountMinor ?: 0 } else 0
        return HabitProgress(h, history, streak(history.map { it.state }), spent)
    }

    /** Whether to nudge today: not logged yet, near the spending limit, or a manual check-in is due. */
    fun needsNudge(p: HabitProgress): Boolean {
        if (p.current.state != HabitState.PENDING) return false
        return when (p.habit.ruleType) {
            HabitRuleType.LOG_EVERY_DAY -> true
            HabitRuleType.MANUAL -> effectivePeriod(p.habit) == HabitPeriod.DAY
            HabitRuleType.MAX_PER_PERIOD -> (p.habit.targetMinor ?: 0) > 0 && p.currentSpentMinor * 100 >= (p.habit.targetMinor ?: 0) * 80
            else -> false
        }
    }

    /** The first day of the history window, for loading data. */
    fun windowStart(today: LocalDate, firstDay: DayOfWeek): LocalDate =
        Periods.weekContaining(today, firstDay).start.minusWeeks((HISTORY - 1).toLong())

    /** Periods evaluated for the streak (the strip shows the last [STRIP]). */
    const val HISTORY = 60
    const val STRIP = 14

    fun dayKey(d: LocalDate) = DayKey.of(d)
}
