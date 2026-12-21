package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.domain.FxRates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.MathContext
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gives entries in another currency their value in the base currency, with the official rate of the entry's own day,
 * wherever they came from. Only while exchange rates are on; a rate the user typed is never touched.
 */
@Singleton
class FxFiller @Inject constructor(
    private val dao: TransactionDao,
    private val fx: FxRepository,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    /** Returns how many were converted. Throws IOException when rates are needed and can't be fetched; the rest is done by then. */
    suspend fun fill(): Int = mutex.withLock {
        val p = prefs.prefs.first()
        val base = p.baseCurrency?.takeIf { p.fxOnlineEnabled } ?: return 0
        val open = dao.observeUnconverted(base.code).first()
        if (open.isEmpty()) return 0
        val today = LocalDate.now(clock)
        // Rates come on working days; after a long weekend the newest ones are up to five days old.
        val latest = fx.latestNow()?.takeIf { ChronoUnit.DAYS.between(it.date, today) <= FRESH_DAYS } ?: fx.refresh()
        val covered = open.filter { latest.rate(CurrencyCode(it.currency), base) != null }
        val (recent, older) = covered.partition { !DayKey.toDate(it.localDate).isBefore(latest.date) }
        var done = recent.count { convert(it, latest, base) }
        // A few months at a time, the newest first: the service is free and sometimes slow, and what is done stays done.
        var rest = older.sortedByDescending { it.localDate }
        while (rest.isNotEmpty()) {
            val to = DayKey.toDate(rest.first().localDate)
            val (now, later) = rest.partition { ChronoUnit.DAYS.between(DayKey.toDate(it.localDate), to) < CHUNK_DAYS }
            val history = fx.history(DayKey.toDate(now.last().localDate), to)
            done += now.count { tx ->
                val day = DayKey.toDate(tx.localDate)
                history.lastOrNull { !it.date.isAfter(day) }?.let { convert(tx, it, base) } == true
            }
            rest = later
        }
        done
    }

    private suspend fun convert(tx: TransactionEntity, rates: FxRates, base: CurrencyCode): Boolean {
        val rate = rates.rate(CurrencyCode(tx.currency), base)?.round(MathContext(6))?.stripTrailingZeros() ?: return false
        val value = Money(tx.amountMinor, CurrencyCode(tx.currency)).convert(rate, base)
        dao.setConverted(tx.id, tx.amountMinor, tx.currency, tx.localDate, rate.toPlainString(), value.minor)
        return true
    }

    private companion object { const val FRESH_DAYS = 5; const val CHUNK_DAYS = 90 }
}
