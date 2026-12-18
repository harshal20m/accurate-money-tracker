package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.data.db.dao.BudgetDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.domain.BudgetMath
import com.androidwalesir.accuratemoneytracker.domain.BudgetStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class BudgetRepository @Inject constructor(
    private val dao: BudgetDao,
    private val stats: StatsRepository,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
) {
    fun observeAll(): Flow<List<BudgetEntity>> = dao.observeAll()
    suspend fun get(id: Long) = dao.get(id)
    suspend fun save(b: BudgetEntity): Long = dao.upsert(b).let { if (b.id != 0L) b.id else it }
    suspend fun delete(id: Long) = dao.delete(id)

    /** Live status of every active budget for the period containing today (one stats query). */
    fun observeStatuses(): Flow<List<BudgetStatus>> =
        combine(dao.observeAll(), prefs.prefs) { b, p -> b.filter { it.isActive } to p }
            .flatMapLatest { (budgets, p) ->
                val today = LocalDate.now(clock)
                val range = widest(budgets, today, p) ?: return@flatMapLatest flowOf(emptyList())
                stats.observe(StatsFilter(range)).map { rows ->
                    budgets.mapNotNull { BudgetMath.evaluate(it, rows, today, p.monthStartDay, firstDay(p)) }
                }
            }

    suspend fun statusesNow(): List<BudgetStatus> {
        val p = prefs.prefs.first()
        val today = LocalDate.now(clock)
        val budgets = dao.active()
        val range = widest(budgets, today, p) ?: return emptyList()
        val rows = stats.get(StatsFilter(range))
        return budgets.mapNotNull { BudgetMath.evaluate(it, rows, today, p.monthStartDay, firstDay(p)) }
    }

    private fun widest(budgets: List<BudgetEntity>, today: LocalDate, p: UserPrefs): DateRange? {
        val ranges = budgets.mapNotNull { BudgetMath.queryRange(it, today, p.monthStartDay, firstDay(p)) }
        if (ranges.isEmpty()) return null
        return DateRange(ranges.minOf { it.start }, ranges.maxOf { it.endInclusive })
    }

    companion object {
        fun firstDay(p: UserPrefs): DayOfWeek = p.firstDayOfWeek ?: RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" })
    }
}
