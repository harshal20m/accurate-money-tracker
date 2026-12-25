package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.RecurringDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.domain.Recurrence
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** A REMIND rule that came due; the caller shows a notification for it. */
data class Reminder(val rule: RecurringRuleEntity, val date: LocalDate)

@Singleton
class RecurringRepository @Inject constructor(
    private val dao: RecurringDao,
    private val transactions: TransactionRepository,
    private val clock: Clock,
) {
    /** The daily job and the one at app start can run together: only one may create entries at a time. */
    private val dueLock = Mutex()

    fun observeAll(): Flow<List<RecurringRuleEntity>> = dao.observeAll()
    suspend fun get(id: Long) = dao.get(id)
    suspend fun delete(rule: RecurringRuleEntity) = dao.delete(rule)
    suspend fun setActive(rule: RecurringRuleEntity, active: Boolean) =
        dao.update(rule.copy(isActive = active, nextDueLocalDate = if (active) firstOnOrAfter(rule, today()) else rule.nextDueLocalDate))

    /**
     * Saves a rule. The schedule starts at the first occurrence on or after today: a start date in the
     * past does not back-fill old entries (simpler and never surprising; past entries can be added by hand).
     */
    suspend fun save(rule: RecurringRuleEntity): Long {
        val r = rule.copy(nextDueLocalDate = firstOnOrAfter(rule, today()))
        return if (r.id == 0L) dao.insert(r) else { dao.update(r); r.id }
    }

    private fun today() = LocalDate.now(clock)

    private fun firstOnOrAfter(rule: RecurringRuleEntity, day: LocalDate): Int {
        var d = DayKey.toDate(rule.startDate)
        var guard = 0
        while (d.isBefore(day) && guard++ < 100_000) d = Recurrence.next(d, rule.frequency, rule.interval, rule.dayOfPeriod)
        return DayKey.of(d)
    }

    /**
     * Creates due AUTO_CREATE occurrences and collects due REMIND ones, then moves every rule on.
     * An occurrence already created for a day (by an earlier run) is never created again.
     */
    suspend fun processDue(base: CurrencyCode, zone: ZoneId = clock.zone): List<Reminder> = dueLock.withLock {
        val now = ZonedDateTime.now(clock.withZone(zone))
        val today = now.toLocalDate()
        val reminders = mutableListOf<Reminder>()
        for (rule in dao.due(DayKey.of(today))) {
            val due = Recurrence.due(rule, today)
            when (rule.mode) {
                // A rule that lost its category can't make an entry: ask for it instead of skipping it silently.
                RecurringMode.AUTO_CREATE -> due.dates.filterNot { create(rule, it, base, zone, now) }.lastOrNull()?.let { reminders += Reminder(rule, it) }
                // One reminder for the latest due date is enough after a gap.
                RecurringMode.REMIND -> due.dates.lastOrNull()?.let { reminders += Reminder(rule, it) }
            }
            dao.update(
                rule.copy(
                    nextDueLocalDate = due.nextDue?.let(DayKey::of) ?: rule.nextDueLocalDate,
                    occurrencesLeft = due.occurrencesLeft,
                    isActive = due.nextDue != null,
                )
            )
        }
        reminders
    }

    /** True when the day has its entry, new or from before. */
    private suspend fun create(rule: RecurringRuleEntity, date: LocalDate, base: CurrencyCode, zone: ZoneId, now: ZonedDateTime): Boolean {
        if (transactions.countForRule(rule.id, DayKey.of(date)) > 0) return true
        val input = TransactionInput(
            type = rule.type,
            amount = Money(rule.amountMinor, CurrencyCode(rule.currency)),
            accountId = rule.accountId,
            categoryId = rule.categoryId,
            note = rule.note,
            merchant = rule.merchant,
            date = date,
            source = TransactionSource.RECURRING,
        )
        val built = TransactionBuilder.build(input, base, zone, now) as? BuildResult.Ok ?: return false
        // The bank message or the user may have been first: link that entry instead of adding a second one.
        // A daily rule needs the exact day, or yesterday's entry would stand in for today's.
        if (transactions.adoptForRule(built.entity, rule.id, slackDays = if (rule.frequency == Frequency.DAILY) 0 else 1)) return true
        transactions.save(built.entity.copy(recurringRuleId = rule.id))
        return true
    }

    companion object {
        /** Anchor day for monthly/yearly rules: the start date's day of month. */
        fun anchorFor(frequency: Frequency, start: LocalDate): Int? = when (frequency) {
            Frequency.MONTHLY, Frequency.YEARLY -> start.dayOfMonth
            else -> null
        }
    }
}
