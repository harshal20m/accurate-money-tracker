package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class BucketSize { DAY, MONTH }

data class Bucket(val start: LocalDate, val expenseMinor: Long, val incomeMinor: Long)

data class PeriodTotal(val range: DateRange, val expenseMinor: Long, val incomeMinor: Long)

data class InsightsResult(
    val expenseMinor: Long = 0,
    val incomeMinor: Long = 0,
    /** Rows left out because they have no value in the chosen currency (base amount missing). */
    val unconverted: Int = 0,
    val count: Int = 0,
    /** Expense by top-level category id (null = uncategorized), largest first. */
    val byCategory: List<Pair<Long?, Long>> = emptyList(),
    val bucketSize: BucketSize = BucketSize.DAY,
    val buckets: List<Bucket> = emptyList(),
    val byAccount: List<Pair<Long, Long>> = emptyList(),
    /** Expense by payment mode key (null = not set), largest first. */
    val byPaymentMode: List<Pair<String?, Long>> = emptyList(),
    /** Top merchants by expense, with the display name of their first occurrence. */
    val topMerchants: List<Pair<String, Long>> = emptyList(),
    /** Expense per weekday over the range. */
    val byWeekday: Map<DayOfWeek, Long> = emptyMap(),
) {
    val netMinor get() = incomeMinor - expenseMinor
}

/**
 * Pure aggregation for Insights, Budgets and Reports. In base mode, rows without a base amount are
 * counted as unconverted and never added 1:1. In currency mode, face values are used.
 */
object InsightsCalculator {
    /** Ranges longer than this are bucketed by month instead of by day. */
    const val MAX_DAILY_BUCKETS = 62

    fun value(row: StatRow, useBase: Boolean): Long? = if (useBase) row.baseAmountMinor else row.amountMinor

    fun compute(rows: List<StatRow>, range: DateRange, useBase: Boolean, topMerchants: Int = 5): InsightsResult {
        var expense = 0L
        var income = 0L
        var unconverted = 0
        val byCategory = HashMap<Long?, Long>()
        val byAccount = HashMap<Long, Long>()
        val byMode = HashMap<String?, Long>()
        val merchants = LinkedHashMap<String, Pair<String, Long>>()
        val weekday = java.util.EnumMap<DayOfWeek, Long>(DayOfWeek::class.java)
        val days = ChronoUnit.DAYS.between(range.start, range.endInclusive) + 1
        val size = if (days <= MAX_DAILY_BUCKETS) BucketSize.DAY else BucketSize.MONTH
        val bucketStarts = bucketStarts(range, size)
        val bucketExpense = LongArray(bucketStarts.size)
        val bucketIncome = LongArray(bucketStarts.size)

        for (r in rows) {
            val date = DayKey.toDate(r.localDate)
            if (date !in range) continue
            val v = value(r, useBase)
            if (v == null) { unconverted++; continue }
            val idx = bucketIndex(range, size, date)
            when (r.type) {
                TransactionType.EXPENSE -> {
                    expense = Math.addExact(expense, v)
                    byCategory.merge(r.topCategoryId, v, Long::plus)
                    byAccount.merge(r.accountId, v, Long::plus)
                    byMode.merge(r.paymentMode, v, Long::plus)
                    weekday.merge(date.dayOfWeek, v, Long::plus)
                    r.merchant?.trim()?.takeIf { it.isNotEmpty() }?.let { m ->
                        val key = merchantKey(m)
                        val prev = merchants[key]
                        merchants[key] = (prev?.first ?: m) to ((prev?.second ?: 0) + v)
                    }
                    bucketExpense[idx] += v
                }
                TransactionType.INCOME -> {
                    income = Math.addExact(income, v)
                    bucketIncome[idx] += v
                }
                TransactionType.TRANSFER -> Unit
            }
        }
        return InsightsResult(
            expenseMinor = expense,
            incomeMinor = income,
            unconverted = unconverted,
            count = rows.size,
            byCategory = byCategory.entries.sortedByDescending { it.value }.map { it.key to it.value },
            bucketSize = size,
            buckets = bucketStarts.mapIndexed { i, d -> Bucket(d, bucketExpense[i], bucketIncome[i]) },
            byAccount = byAccount.entries.sortedByDescending { it.value }.map { it.key to it.value },
            byPaymentMode = byMode.entries.sortedByDescending { it.value }.map { it.key to it.value },
            topMerchants = merchants.values.sortedByDescending { it.second }.take(topMerchants),
            byWeekday = weekday,
        )
    }

    /** Income and expense per period (for month-over-month trends). Periods must not overlap. */
    fun perPeriod(rows: List<StatRow>, periods: List<DateRange>, useBase: Boolean): List<PeriodTotal> =
        periods.map { p ->
            var e = 0L
            var i = 0L
            for (r in rows) {
                if (r.localDate < p.startKey || r.localDate > p.endKey) continue
                val v = value(r, useBase) ?: continue
                when (r.type) {
                    TransactionType.EXPENSE -> e += v
                    TransactionType.INCOME -> i += v
                    TransactionType.TRANSFER -> Unit
                }
            }
            PeriodTotal(p, e, i)
        }

    /** [part] of [total] as "25%". A small share isn't nothing: "<1%" instead of "0%". */
    fun share(part: Long, total: Long): String {
        val percent = if (total > 0) Math.round(part * 100.0 / total) else 0L
        return if (percent == 0L && part > 0) "<1%" else "$percent%"
    }

    /** Spending against the period before. [soFar]: the period isn't over, so only as many days of the one before count. */
    data class Change(val percent: Int?, val previousMinor: Long, val soFar: Boolean)

    fun change(rows: List<StatRow>, current: DateRange, previous: DateRange, today: LocalDate, useBase: Boolean): Change {
        val (now, before) = MoneyMath.sameSpan(current, previous, today)
        val (a, b) = perPeriod(rows, listOf(now, before), useBase)
        return Change(changePercent(a.expenseMinor, b.expenseMinor), b.expenseMinor, soFar = now != current)
    }

    /** Percentage change from [previous] to [current]; null when there is nothing to compare. */
    fun changePercent(current: Long, previous: Long): Int? =
        if (previous <= 0) null else Math.round((current - previous) * 100.0 / previous).toInt()

    /** Normalised merchant key, shared with merchant rules: lowercase, single spaces. */
    fun merchantKey(merchant: String): String = merchant.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun bucketStarts(range: DateRange, size: BucketSize): List<LocalDate> = when (size) {
        BucketSize.DAY -> generateSequence(range.start) { it.plusDays(1) }.takeWhile { !it.isAfter(range.endInclusive) }.toList()
        BucketSize.MONTH -> {
            val first = YearMonth.from(range.start)
            val last = YearMonth.from(range.endInclusive)
            generateSequence(first) { it.plusMonths(1) }.takeWhile { !it.isAfter(last) }.map { it.atDay(1) }.toList()
        }
    }

    private fun bucketIndex(range: DateRange, size: BucketSize, date: LocalDate): Int = when (size) {
        BucketSize.DAY -> ChronoUnit.DAYS.between(range.start, date).toInt()
        BucketSize.MONTH -> ChronoUnit.MONTHS.between(YearMonth.from(range.start), YearMonth.from(date)).toInt()
    }
}
