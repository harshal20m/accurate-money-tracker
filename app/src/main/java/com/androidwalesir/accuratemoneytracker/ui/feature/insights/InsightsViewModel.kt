package com.androidwalesir.accuratemoneytracker.ui.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TagEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsFilter
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.domain.InsightsResult
import com.androidwalesir.accuratemoneytracker.domain.PeriodTotal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

enum class RangePreset { THIS_MONTH, LAST_MONTH, LAST_3_MONTHS, THIS_YEAR, CUSTOM }

/** Everything except the date range; the range comes from [RangePreset] (or the custom dates). */
data class ChartFilter(
    val preset: RangePreset = RangePreset.THIS_MONTH,
    val custom: DateRange? = null,
    val accountIds: Set<Long> = emptySet(),
    val categoryIds: Set<Long> = emptySet(),
    val tag: String = "",
    /** null = all currencies in the base currency. */
    val currency: String? = null,
) {
    val isFiltered get() = accountIds.isNotEmpty() || categoryIds.isNotEmpty() || tag.isNotBlank() || currency != null
}

data class InsightsUi(
    val loading: Boolean = true,
    val filter: ChartFilter = ChartFilter(),
    val range: DateRange? = null,
    /** The currency amounts are shown in: the filter's currency, or the base currency. */
    val currency: CurrencyCode? = null,
    val result: InsightsResult = InsightsResult(),
    /** Six budget months ending with the current one (same filters). */
    val trend: List<PeriodTotal> = emptyList(),
    /** This month against the last one. */
    val change: InsightsCalculator.Change? = null,
    val accounts: Map<Long, AccountEntity> = emptyMap(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
    val tags: List<TagEntity> = emptyList(),
    val currencies: List<String> = emptyList(),
    val firstDay: DayOfWeek = DayOfWeek.MONDAY,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val stats: StatsRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    prefs: UserPrefsRepository,
    private val clock: Clock,
) : ViewModel() {
    private val filter = MutableStateFlow(ChartFilter())

    private val data = combine(filter, prefs.prefs) { f, p -> f to p }.flatMapLatest { (f, p) ->
        val today = LocalDate.now(clock)
        val range = rangeFor(f, today, p.monthStartDay)
        val current = Periods.monthContaining(today, p.monthStartDay)
        val trend = (5 downTo 0).map { back ->
            var r = current
            repeat(back) { r = Periods.monthContaining(r.start.minusDays(1), p.monthStartDay) }
            r
        }
        val query = StatsFilter(
            range = DateRange(minOf(range.start, trend.first().start), maxOf(range.endInclusive, trend.last().endInclusive)),
            accountIds = f.accountIds, categoryIds = f.categoryIds, tag = f.tag, currency = f.currency,
        )
        val useBase = f.currency == null
        stats.observe(query).map { rows ->
            InsightsUi(
                loading = false,
                filter = f,
                range = range,
                currency = f.currency?.let(::CurrencyCode) ?: p.baseCurrency,
                result = InsightsCalculator.compute(rows, range, useBase),
                trend = InsightsCalculator.perPeriod(rows, trend, useBase),
                change = InsightsCalculator.change(rows, trend[5], trend[4], today, useBase),
                firstDay = BudgetRepository.firstDay(p),
            )
        }
    }

    val state: StateFlow<InsightsUi> = combine(
        data,
        accounts.observeWithBalances(includeArchived = true),
        categories.observeAll(includeArchived = true),
        stats.observeTags(),
        stats.observeCurrencies(),
    ) { d, a, c, t, cur ->
        d.copy(accounts = a.associate { it.account.id to it.account }, categories = c.associateBy { it.id }, tags = t, currencies = cur)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUi())

    fun update(f: (ChartFilter) -> ChartFilter) = filter.update(f)

    companion object {
        fun rangeFor(f: ChartFilter, today: LocalDate, monthStartDay: Int): DateRange {
            val month = Periods.monthContaining(today, monthStartDay)
            return when (f.preset) {
                RangePreset.THIS_MONTH -> month
                RangePreset.LAST_MONTH -> Periods.monthContaining(month.start.minusDays(1), monthStartDay)
                RangePreset.LAST_3_MONTHS -> {
                    val first = Periods.monthContaining(Periods.monthContaining(month.start.minusDays(1), monthStartDay).start.minusDays(1), monthStartDay)
                    DateRange(first.start, month.endInclusive)
                }
                RangePreset.THIS_YEAR -> DateRange(today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear()))
                RangePreset.CUSTOM -> f.custom ?: month
            }
        }
    }
}
