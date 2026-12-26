package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.LocalDate

/** A calendar year told as a story ("Your year in money"). All sums are in the base currency. */
data class YearReview(
    val year: Int,
    val entries: Int,
    /** From the first month with an entry to the last one that has begun; months in between without any are zero. */
    val months: List<Month>,
    val spentMinor: Long,
    val earnedMinor: Long,
    /** Spending by top-level category (null = without one), largest first. */
    val categories: List<Pair<Long?, Long>>,
    val biggestDay: Day?,
    val shop: Shop?,
    /** Entries in other currencies without a rate: not part of any sum. */
    val unconverted: Int,
) {
    data class Month(val month: Int, val spentMinor: Long, val earnedMinor: Long) { val keptMinor get() = earnedMinor - spentMinor }
    data class Day(val date: LocalDate, val minor: Long, val categoryId: Long?)
    data class Shop(val name: String, val visits: Int)

    val keptMinor: Long get() = earnedMinor - spentMinor
    /** The month that cost most; the later one of two equal ones. */
    val dearest: Month? get() = months.filter { it.spentMinor > 0 }.maxByOrNull { it.spentMinor }
    /** The month most was left of; only one with an income, and only if something was left. */
    val bestMonth: Month? get() = months.filter { it.earnedMinor > 0 && it.keptMinor > 0 }.maxByOrNull { it.keptMinor }

    companion object {
        /** With fewer entries there is no story to tell. */
        const val MIN_ENTRIES = 15
        /** A shop is a favourite from this many visits. */
        const val MIN_VISITS = 3
        /** The calendar offers the review from this day in December until the end of January. */
        private const val FROM_DAY = 20

        fun of(rows: List<StatRow>, year: Int, today: LocalDate): YearReview? {
            val own = rows.filter { it.localDate / 10_000 == year && it.type != TransactionType.TRANSFER && !DayKey.toDate(it.localDate).isAfter(today) }
            val known = own.filter { it.baseAmountMinor != null }
            val spent = known.filter { it.type == TransactionType.EXPENSE }
            if (known.size < MIN_ENTRIES || spent.sumOf { it.baseAmountMinor!! } <= 0) return null
            val byMonth = known.groupBy { it.localDate / 100 % 100 }
            val last = if (year == today.year) today.monthValue else 12
            val months = (byMonth.keys.min()..last).map { m ->
                val l = byMonth[m].orEmpty()
                Month(m, l.total(TransactionType.EXPENSE), l.total(TransactionType.INCOME))
            }
            val day = spent.groupBy { it.localDate }.maxByOrNull { (_, l) -> l.sumOf { it.baseAmountMinor!! } }
            val shop = spent.mapNotNull { r -> r.merchant?.trim()?.takeIf { it.isNotEmpty() }?.let { it to r } }
                .groupBy { InsightsCalculator.merchantKey(it.first) }.values
                .maxWithOrNull(compareBy({ it.size }, { l -> l.sumOf { it.second.baseAmountMinor!! } }))
            return YearReview(
                year = year,
                entries = own.size,
                months = months,
                spentMinor = known.total(TransactionType.EXPENSE),
                earnedMinor = known.total(TransactionType.INCOME),
                categories = byCategory(spent),
                biggestDay = day?.let { (d, l) -> Day(DayKey.toDate(d), l.sumOf { it.baseAmountMinor!! }, byCategory(l).first().first) },
                shop = shop?.takeIf { it.size >= MIN_VISITS }?.let { l -> Shop(l.groupingBy { it.first }.eachCount().maxBy { it.value }.key, l.size) },
                unconverted = own.size - known.size,
            )
        }

        /** The year the calendar should offer now, or null outside the turn of the year. */
        fun offered(today: LocalDate): Int? = when {
            today.monthValue == 12 && today.dayOfMonth >= FROM_DAY -> today.year
            today.monthValue == 1 -> today.year - 1
            else -> null
        }

        private fun byCategory(l: List<StatRow>) = l.groupBy { it.topCategoryId }.map { (id, r) -> id to r.sumOf { it.baseAmountMinor!! } }.sortedByDescending { it.second }
        private fun List<StatRow>.total(type: TransactionType) = filter { it.type == type }.sumOf { it.baseAmountMinor!! }
    }
}
