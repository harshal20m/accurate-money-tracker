package com.androidwalesir.accuratemoneytracker.ui.feature.home

import com.androidwalesir.accuratemoneytracker.data.db.dao.MonthTotal
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.DayTotal
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.domain.BudgetStatus
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.domain.Forecast
import com.androidwalesir.accuratemoneytracker.domain.Forecaster

/** [known] is false until the first read, here and in [HeaderBudget]. */
data class CalendarSettings(
    val known: Boolean = false,
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val baseCurrency: CurrencyCode? = null,
    val weekMode: Boolean = false,
    /** Entries in other currencies are converted by themselves. */
    val converts: Boolean = false,
)

/** The overall monthly budget for the current period, if one is set (header ring). */
data class HeaderBudget(val known: Boolean = false, val status: BudgetStatus? = null)

/** What the running month will come to; null when too little is known. */
data class HeaderForecast(val known: Boolean = false, val forecast: Forecast? = null, val categories: List<CategoryEntity> = emptyList())

/** Totals for a range, keyed by day, plus the range sums (base currency). */
data class RangeTotals(
    val byDay: Map<LocalDate, DayTotal> = emptyMap(),
    val expenseMinor: Long = 0,
    val incomeMinor: Long = 0,
    val unconverted: Int = 0,
) {
    val maxExpense: Long get() = byDay.values.maxOfOrNull { it.expenseMinor } ?: 0
}

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repo: TransactionRepository,
    private val prefs: UserPrefsRepository,
    budgets: BudgetRepository,
    stats: StatsRepository,
    recurring: RecurringRepository,
    categories: CategoryRepository,
    private val clock: Clock,
) : ViewModel() {
    private val weekMode = MutableStateFlow(false)

    val budget: StateFlow<HeaderBudget> = budgets.observeStatuses()
        .map { list -> HeaderBudget(true, list.firstOrNull { it.budget.categoryId == null && it.budget.period == BudgetPeriod.MONTHLY }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HeaderBudget())

    val forecast: StateFlow<HeaderForecast> = combine(
        flow { emitAll(stats.observeSpending(LocalDate.now(clock).minusDays(Forecaster.DAYS))) }, recurring.observeAll(), prefs.prefs, prefs.noticeState, categories.observeAll(includeArchived = true),
    ) { rows, rules, p, notices, c ->
        val today = LocalDate.now(clock)
        val month = Periods.monthContaining(today, p.monthStartDay)
        val base = p.baseCurrency ?: return@combine HeaderForecast(true)
        val f = Forecaster.of(rows, rules, notices.bills, p.notSubscriptions, today, month, Periods.monthContaining(month.start.minusDays(1), p.monthStartDay), base.code, Money.ofMajor(BigDecimal.ONE, base).minor)
        HeaderForecast(true, f, c)
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HeaderForecast())

    /** What each range showed last: coming back to the calendar starts with that, not with zeros. */
    private val lastTotals = HashMap<Pair<LocalDate, LocalDate>, RangeTotals>()
    fun lastTotals(from: LocalDate, to: LocalDate): RangeTotals? = lastTotals[from to to]

    val settings: StateFlow<CalendarSettings> = combine(prefs.prefs, weekMode) { p, w ->
        CalendarSettings(
            known = true,
            firstDayOfWeek = p.firstDayOfWeek ?: RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" }),
            baseCurrency = p.baseCurrency,
            weekMode = w,
            converts = p.fxOnlineEnabled,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CalendarSettings())

    fun convertCurrencies() = viewModelScope.launch { prefs.setFxOnline(true) }

    fun toggleWeekMode() = weekMode.update { !it }

    /** One aggregated query per visible month/week. */
    fun totals(from: LocalDate, to: LocalDate): Flow<RangeTotals> =
        repo.observeDayTotals(DayKey.of(from), DayKey.of(to)).map { list ->
            RangeTotals(
                byDay = list.associateBy { DayKey.toDate(it.localDate) },
                expenseMinor = list.sumOf { it.expenseMinor },
                incomeMinor = list.sumOf { it.incomeMinor },
                unconverted = list.sumOf { it.unconverted },
            ).also { lastTotals[from to to] = it }
        }

    fun monthTotals(month: YearMonth) = totals(month.atDay(1), month.atEndOfMonth())

    /** Every month with entries, for the month picker. */
    fun months(): Flow<Map<YearMonth, MonthTotal>> = repo.observeMonthTotals().map { l -> l.associateBy { YearMonth.of(it.month / 100, it.month % 100) } }

    fun monthSwiped() = viewModelScope.launch { prefs.setMonthSwipeSeen() }

    fun day(date: LocalDate): Flow<List<TransactionRow>> = repo.observeDay(DayKey.of(date))

    fun markSetupDone(item: SetupItem) = viewModelScope.launch { prefs.markSetupDone(item) }
    fun dismissChecklist() = viewModelScope.launch { prefs.dismissChecklist() }
}
