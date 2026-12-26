package com.androidwalesir.accuratemoneytracker.ui.feature.insights

import androidx.compose.foundation.layout.FlowRow
import androidx.lifecycle.SavedStateHandle
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.export.sentence
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsFilter
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.domain.InsightsResult
import com.androidwalesir.accuratemoneytracker.export.ReportData
import com.androidwalesir.accuratemoneytracker.export.ReportExport
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.LocalSnackbar
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyText
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.format.FormatStyle
import javax.inject.Inject

enum class ReportKind { WEEK, MONTH }

data class ReportsUi(
    val loading: Boolean = true,
    val kind: ReportKind = ReportKind.MONTH,
    val offset: Int = 0,
    val range: DateRange? = null,
    val base: CurrencyCode? = null,
    val current: InsightsResult = InsightsResult(),
    val change: InsightsCalculator.Change? = null,
    val categories: Map<Long, CategoryEntity> = emptyMap(),
    val summaryEnabled: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportsViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val stats: StatsRepository,
    private val transactions: TransactionRepository,
    categories: CategoryRepository,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
    private val ai: com.androidwalesir.accuratemoneytracker.ai.AiEngine,
) : ViewModel() {
    // Saved: Android may close the app behind the file picker, and November's file must not get this month's report.
    private val weekly = handle.getMutableStateFlow("weekly", false)
    private val offset = handle.getMutableStateFlow("offset", 0)
    private val selection = combine(weekly, offset) { w, o -> (if (w) ReportKind.WEEK else ReportKind.MONTH) to o }

    /** The AI-written summary for one period ([AiSummary.key]); the rules summary shows otherwise. */
    data class AiSummary(val available: Boolean = false, val working: Boolean = false, val key: String? = null, val text: String? = null, val failed: Boolean = false)
    private val _aiSummary = MutableStateFlow(AiSummary())
    val aiSummary: StateFlow<AiSummary> = _aiSummary
    private var aiJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch { _aiSummary.update { it.copy(available = ai.isAvailable()) } }
    }

    /** Only the period's aggregates are sent (totals, change, top categories); never transactions. */
    fun writeSummary(key: String, facts: String) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _aiSummary.update { it.copy(working = true, key = key, text = null, failed = false) }
            val r = ai.run(com.androidwalesir.accuratemoneytracker.ai.AiTasks.monthlySummary(facts))
            _aiSummary.update { it.copy(working = false, text = r?.value, failed = r == null) }
        }
    }

    fun cancelSummary() {
        aiJob?.cancel()
        _aiSummary.update { it.copy(working = false) }
    }

    val state: StateFlow<ReportsUi> = combine(selection, prefs.prefs) { s, p -> s to p }.flatMapLatest { (sel, p) ->
        val (kind, offset) = sel
        val today = LocalDate.now(clock)
        val (range, prev) = ranges(kind, offset, today, p.monthStartDay, BudgetRepository.firstDay(p))
        stats.observe(StatsFilter(DateRange(prev.start, range.endInclusive))).map { rows ->
            ReportsUi(
                loading = false, kind = kind, offset = offset, range = range, base = p.baseCurrency,
                current = InsightsCalculator.compute(rows, range, useBase = true, topMerchants = 5),
                change = InsightsCalculator.change(rows, range, prev, today, useBase = true),
                summaryEnabled = p.reportSummaryEnabled,
            )
        }
    }.combine(categories.observeAll(includeArchived = true)) { s, c -> s.copy(categories = c.associateBy { it.id }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUi())

    fun setKind(k: ReportKind) { offset.value = 0; weekly.value = k == ReportKind.WEEK }
    fun step(by: Int) = offset.update { (it + by).coerceAtMost(0) }
    fun setSummary(on: Boolean) = viewModelScope.launch { prefs.setReportSummary(on) }

    /** Collects everything the export needs for the period on screen. */
    suspend fun reportData(title: String, labels: (CategoryEntity) -> String, uncategorized: String): ReportData? {
        val s = state.first { !it.loading }
        val range = s.range ?: return null
        val base = s.base ?: return null
        val (rows, tags) = transactions.exportRows(range.startKey, range.endKey)
        val names = s.categories.mapValues { labels(it.value) }
        return ReportData(
            title = title, range = range, base = base,
            expenseMinor = s.current.expenseMinor, incomeMinor = s.current.incomeMinor,
            change = s.change, unconverted = s.current.unconverted,
            topCategories = s.current.byCategory.take(8).map { (id, v) -> (id?.let(names::get) ?: uncategorized) to v },
            topMerchants = s.current.topMerchants,
            rows = rows, tags = tags, categoryLabel = names,
        )
    }

    companion object {
        /** The selected period and the one before it. */
        fun ranges(kind: ReportKind, offset: Int, today: LocalDate, monthStartDay: Int, firstDay: java.time.DayOfWeek): Pair<DateRange, DateRange> =
            when (kind) {
                ReportKind.WEEK -> {
                    val r = Periods.weekContaining(today.plusWeeks(offset.toLong()), firstDay)
                    r to DateRange(r.start.minusWeeks(1), r.start.minusDays(1))
                }
                ReportKind.MONTH -> {
                    var r = Periods.monthContaining(today, monthStartDay)
                    repeat(-offset) { r = Periods.monthContaining(r.start.minusDays(1), monthStartDay) }
                    r to Periods.monthContaining(r.start.minusDays(1), monthStartDay)
                }
            }
    }
}

@Composable
fun ReportsTab(onRequestNotifications: () -> Unit, onOpenYear: (Int) -> Unit = {}, vm: ReportsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val base = s.base ?: return
    val range = s.range ?: return
    val context = LocalContext.current
    val res = LocalResources.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val formatting = LocalFormatting.current
    val df = localizedDate(FormatStyle.MEDIUM, formatting.locale)
    val title = stringResource(if (s.kind == ReportKind.WEEK) R.string.report_weekly else R.string.report_monthly)
    val uncategorized = stringResource(R.string.tx_uncategorized)

    fun export(uri: Uri?, pdf: Boolean) {
        uri ?: return
        scope.launch {
            val ok = runCatching {
                val data = vm.reportData(title, { categoryName(it, res) }, uncategorized) ?: return@launch
                if (pdf) ReportExport.writePdf(context, uri, data, formatting.locale) else ReportExport.writeCsv(context, uri, data)
            }.isSuccess
            snackbar.showSnackbar(res.getString(if (ok) R.string.report_exported else R.string.report_export_failed))
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { export(it, pdf = false) }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { export(it, pdf = true) }
    val fileName = "report-${range.start}-${range.endInclusive}"

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp).padding(bottom = LocalNavBarSpace.current),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
        SingleChoiceSegmentedButtonRow(width) {
            ReportKind.entries.forEachIndexed { i, k ->
                SegmentedButton(s.kind == k, { vm.setKind(k) }, SegmentedButtonDefaults.itemShape(i, ReportKind.entries.size)) {
                    Text(stringResource(if (k == ReportKind.WEEK) R.string.report_week else R.string.report_month))
                }
            }
        }
        Row(width, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.cal_previous)) }
            Text(
                df.format(range.start) + " – " + df.format(range.endInclusive),
                Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = { vm.step(1) }, enabled = s.offset < 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.cal_next)) }
        }
        AppCard(width) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportStat(stringResource(R.string.cal_spent), Money(s.current.expenseMinor, base), expenseColor())
                    ReportStat(stringResource(R.string.cal_income), Money(s.current.incomeMinor, base), incomeColor())
                    ReportStat(stringResource(R.string.cal_net), Money(s.current.netMinor, base), MaterialTheme.colorScheme.onSurface)
                }
                s.change?.let { c ->
                    val percent = c.percent
                    val before = formatting.money.format(Money(c.previousMinor, base))
                    Text(
                        when {
                            percent == null -> stringResource(if (c.soFar) R.string.report_no_previous_days else R.string.report_no_previous)
                            c.soFar -> stringResource(if (percent >= 0) R.string.report_vs_days_up else R.string.report_vs_days_down, kotlin.math.abs(percent), before)
                            else -> stringResource(if (percent >= 0) R.string.report_vs_previous_up else R.string.report_vs_previous_down, kotlin.math.abs(percent), before)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (s.current.unconverted > 0) {
                    Text(pluralStringResource(R.plurals.cal_unconverted_note_plural, s.current.unconverted, s.current.unconverted), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SummaryCard(s, base, width, uncategorized, vm)
        val scheme = MaterialTheme.colorScheme
        val palette = chartPalette(scheme.primary, scheme.secondary, scheme.tertiary)
        if (s.current.byCategory.isNotEmpty()) {
            AppCard(width) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.report_top_categories), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    s.current.byCategory.take(5).forEachIndexed { i, (id, v) ->
                        val c = id?.let { s.categories[it] }
                        ShareRow(c?.let { "${it.icon} ${categoryName(it)}" } ?: uncategorized, v, s.current.expenseMinor, base, palette[i % palette.size])
                    }
                }
            }
        }
        if (s.current.topMerchants.isNotEmpty()) {
            AppCard(width) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.insights_top_merchants), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    s.current.topMerchants.forEachIndexed { i, (name, v) -> ShareRow(name, v, s.current.expenseMinor, base, palette[i % palette.size]) }
                }
            }
        }
        com.androidwalesir.accuratemoneytracker.ui.feature.year.YearRows(onOpenYear, width)
        Row(width, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { csvLauncher.launch("$fileName.csv") }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.report_export_csv)) }
            FilledTonalButton(onClick = { pdfLauncher.launch("$fileName.pdf") }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.report_export_pdf)) }
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.report_summary_notification)) },
            supportingContent = { Text(stringResource(R.string.report_summary_notification_hint)) },
            trailingContent = { Switch(checked = s.summaryEnabled, onCheckedChange = null) },
            modifier = width.toggleable(s.summaryEnabled, role = Role.Switch) { on ->
                vm.setSummary(on)
                if (on) onRequestNotifications()
            },
        )
    }
}

@Composable
private fun ReportStat(label: String, value: Money, color: androidx.compose.ui.graphics.Color) {
    Column(Modifier.padding(end = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(value, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

/**
 * Plain-language summary of the period. The rules version is always there; "Write with AI" rewrites it
 * from the same facts, and an answer with numbers that aren't in the facts is rejected.
 */
@Composable
private fun SummaryCard(s: ReportsUi, base: CurrencyCode, width: Modifier, uncategorized: String, vm: ReportsViewModel) {
    if (s.current.expenseMinor == 0L && s.current.incomeMinor == 0L) return
    val f = LocalFormatting.current
    val ai by vm.aiSummary.collectAsStateWithLifecycle()
    val range = s.range ?: return
    val key = "${s.kind}:${range.start}"
    val top = s.current.byCategory.take(3).map { (id, v) ->
        (id?.let { s.categories[it] }?.let { categoryName(it) } ?: uncategorized) to f.money.format(Money(v, base))
    }
    val spent = f.money.format(Money(s.current.expenseMinor, base))
    val income = f.money.format(Money(s.current.incomeMinor, base))
    val change = s.change?.percent
    val rules = buildString {
        append(stringResource(R.string.ai_summary_rules, spent, income))
        if (change != null) append(" ").append(stringResource(s.change.sentence(), kotlin.math.abs(change)))
        if (top.isNotEmpty()) append(" ").append(stringResource(R.string.ai_summary_top, top.joinToString(", ") { "${it.first} (${it.second})" }))
    }
    val facts = com.androidwalesir.accuratemoneytracker.ai.RulesProvider.MonthFacts(
        month = "${range.start} to ${range.endInclusive}", spent = spent, income = income,
        previousSpent = if (change != null) f.money.format(Money(s.change.previousMinor, base)) else null,
        changePercent = change, soFar = s.change?.soFar == true, topCategories = top,
    ).asText()
    AppCard(width.testTag("report_summary")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ai_summary_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            val aiText = ai.text?.takeIf { ai.key == key }
            Text(if (aiText != null) "✨ $aiText" else rules)
            if (ai.failed && ai.key == key) Text(stringResource(R.string.ai_summary_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ai.available) {
                if (ai.working && ai.key == key) {
                    androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                    androidx.compose.material3.TextButton(onClick = vm::cancelSummary) { Text(stringResource(R.string.action_cancel)) }
                } else if (aiText == null) {
                    androidx.compose.material3.TextButton(onClick = { vm.writeSummary(key, facts) }, modifier = Modifier.testTag("report_ai_summary")) { Text("✨ " + stringResource(R.string.ai_summary_write)) }
                }
            }
        }
    }
}
