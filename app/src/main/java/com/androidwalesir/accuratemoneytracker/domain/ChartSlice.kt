package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.DayOfWeek

/** A piece of a chart that was tapped. Its entries are picked like [InsightsCalculator] counts them, so they add up to what the chart shows. */
data class ChartSlice(val range: DateRange, val part: Part, val type: TransactionType = TransactionType.EXPENSE) {
    sealed interface Part {
        data object All : Part
        /** A main category with its sub-categories; null = without a category. */
        data class Category(val id: Long?) : Part
        /** "Other": everything but the categories shown by name. */
        data class OtherThan(val ids: Set<Long?>) : Part
        data class Account(val id: Long) : Part
        data class PaidWith(val mode: String?) : Part
        data class Shop(val name: String) : Part
        data class Weekday(val day: DayOfWeek) : Part
        /** A bar: the range itself, a day or a [month]. */
        data class Bar(val month: Boolean) : Part
    }

    private fun has(r: StatRow, useBase: Boolean): Boolean =
        r.type == type && r.localDate in range.startKey..range.endKey && InsightsCalculator.value(r, useBase) != null && when (part) {
            Part.All, is Part.Bar -> true
            is Part.Category -> r.topCategoryId == part.id
            is Part.OtherThan -> r.topCategoryId !in part.ids
            is Part.Account -> r.accountId == part.id
            is Part.PaidWith -> r.paymentMode == part.mode
            is Part.Shop -> r.merchant?.let(InsightsCalculator::merchantKey) == InsightsCalculator.merchantKey(part.name)
            is Part.Weekday -> DayKey.toDate(r.localDate).dayOfWeek == part.day
        }

    /** Newest or [biggest] first. */
    fun of(rows: List<StatRow>, useBase: Boolean, biggest: Boolean = false): List<StatRow> {
        val newest = compareByDescending<StatRow> { it.localDate }.thenByDescending { it.id }
        return rows.filter { has(it, useBase) }
            .sortedWith(if (biggest) compareByDescending<StatRow> { InsightsCalculator.value(it, useBase) }.then(newest) else newest)
    }

    companion object {
        /** The bar that starts at [start]; the first and last month may be cut off by [range]. */
        fun bar(range: DateRange, size: BucketSize, start: java.time.LocalDate) = if (size == BucketSize.DAY) ChartSlice(DateRange(start, start), Part.Bar(month = false))
        else ChartSlice(DateRange(maxOf(start, range.start), minOf(start.plusMonths(1).minusDays(1), range.endInclusive)), Part.Bar(month = true))
    }
}
