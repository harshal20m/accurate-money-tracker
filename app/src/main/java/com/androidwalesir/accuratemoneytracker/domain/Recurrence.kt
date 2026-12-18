package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import java.time.LocalDate

data class DueResult(
    /** Occurrence dates that are due (oldest first). */
    val dates: List<LocalDate>,
    /** The next occurrence after the due ones; null when the rule has ended. */
    val nextDue: LocalDate?,
    val occurrencesLeft: Int?,
)

object Recurrence {
    /** Most catch-up occurrences created in one run (e.g. after the phone was off for months). */
    const val MAX_CATCH_UP = 60

    /**
     * The occurrence after [date]. Monthly and yearly rules keep their [anchorDay] (day of month),
     * clamped to short months: a rule on the 31st falls on 30 Apr and 28/29 Feb, then back to the 31st.
     */
    fun next(date: LocalDate, frequency: Frequency, interval: Int, anchorDay: Int?): LocalDate {
        val n = interval.coerceAtLeast(1).toLong()
        return when (frequency) {
            Frequency.DAILY -> date.plusDays(n)
            Frequency.WEEKLY -> date.plusWeeks(n)
            Frequency.MONTHLY -> clamp(date.plusMonths(n), anchorDay ?: date.dayOfMonth)
            Frequency.YEARLY -> clamp(date.plusYears(n), anchorDay ?: date.dayOfMonth)
        }
    }

    private fun clamp(d: LocalDate, day: Int) = d.withDayOfMonth(day.coerceIn(1, d.lengthOfMonth()))

    /** The occurrences of [rule] due on or before [today], and where the rule continues from. */
    fun due(rule: RecurringRuleEntity, today: LocalDate): DueResult {
        val end = rule.endDate?.let(DayKey::toDate)
        var left = rule.occurrencesLeft
        var d: LocalDate? = DayKey.toDate(rule.nextDueLocalDate)
        val dates = mutableListOf<LocalDate>()
        while (d != null && !d.isAfter(today) && dates.size < MAX_CATCH_UP) {
            if ((end != null && d.isAfter(end)) || (left != null && left <= 0)) { d = null; break }
            dates += d
            left = left?.minus(1)
            d = next(d, rule.frequency, rule.interval, rule.dayOfPeriod)
        }
        if (d != null && ((end != null && d.isAfter(end)) || (left != null && left <= 0))) d = null
        return DueResult(dates, d, left)
    }
}
