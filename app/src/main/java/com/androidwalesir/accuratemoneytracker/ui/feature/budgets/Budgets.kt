package com.androidwalesir.accuratemoneytracker.ui.feature.budgets

import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.domain.BudgetMath
import com.androidwalesir.accuratemoneytracker.domain.BudgetStatus
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.navigation.BudgetEditRoute
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import javax.inject.Inject

// ---------------- List ----------------

data class BudgetsUi(
    val loading: Boolean = true,
    val base: CurrencyCode? = null,
    val statuses: List<BudgetStatus> = emptyList(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
)

@HiltViewModel
class BudgetsViewModel @Inject constructor(
    budgets: BudgetRepository,
    categories: CategoryRepository,
    prefs: UserPrefsRepository,
) : ViewModel() {
    val state: StateFlow<BudgetsUi> = combine(budgets.observeStatuses(), categories.observeAll(includeArchived = true), prefs.prefs) { s, c, p ->
        BudgetsUi(false, p.baseCurrency, s, c.associateBy { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsUi())
}

@Composable
fun BudgetsTab(onEdit: (Long) -> Unit, vm: BudgetsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val base = s.base ?: return
    Box(Modifier.fillMaxSize()) {
        if (!s.loading && s.statuses.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.budgets_empty), style = MaterialTheme.typography.bodyLarge)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            items(s.statuses, key = { it.budget.id }) { st ->
                BudgetCard(st, base, s.categories, { onEdit(st.budget.id) })
            }
            item { Box(Modifier.height(96.dp + LocalNavBarSpace.current)) }
        }
        ExtendedFloatingActionButton(
            onClick = { onEdit(0) },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text(stringResource(R.string.budget_add)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).padding(bottom = LocalNavBarSpace.current),
        )
    }
}

@Composable
fun budgetName(b: BudgetEntity, categories: Map<Long, CategoryEntity>): String =
    b.categoryId?.let { categories[it] }?.let { "${it.icon} ${categoryName(it)}" } ?: stringResource(R.string.budget_overall)

@Composable
private fun BudgetCard(st: BudgetStatus, base: CurrencyCode, categories: Map<Long, CategoryEntity>, onClick: () -> Unit) {
    val f = LocalFormatting.current.money
    val df = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalFormatting.current.locale)
    val over = st.remainingMinor < 0
    val name = budgetName(st.budget, categories)
    val spent = Money(st.spentMinor, base)
    val limit = Money(st.limitMinor, base)
    val remainingText = if (over) stringResource(R.string.budget_over_by, f.format(Money(-st.remainingMinor, base)))
    else stringResource(R.string.budget_left, f.format(Money(st.remainingMinor, base)))
    AppCard(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$name. ${f.formatSpoken(spent)} / ${f.formatSpoken(limit)}. $remainingText" },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${st.percent}%", style = MaterialTheme.typography.titleMedium, color = if (over || st.percent >= 80) expenseColor() else MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(
                progress = { st.fraction.coerceIn(0f, 1f) },
                color = if (over || st.percent >= 80) expenseColor() else MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().height(8.dp),
            )
            Row {
                Text("${f.format(spent)} / ${f.format(limit)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(remainingText, style = MaterialTheme.typography.bodyMedium, color = if (over) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val periodText = df.format(st.range.start) + " – " + df.format(st.range.endInclusive)
            Text(
                buildString {
                    append(periodText)
                    if (st.budget.rollover && st.limitMinor != st.budget.amountMinor) {
                        append(" · ")
                        append(
                            if (st.limitMinor > st.budget.amountMinor) "+" + f.format(Money(st.limitMinor - st.budget.amountMinor, base))
                            else "−" + f.format(Money(st.budget.amountMinor - st.limitMinor, base))
                        )
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (st.budget.rollover && st.limitMinor != st.budget.amountMinor) {
                Text(stringResource(R.string.budget_rollover_applied), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (st.unconverted > 0) {
                Text(pluralStringResource(R.plurals.cal_unconverted_note_plural, st.unconverted, st.unconverted), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------- Editor ----------------

data class BudgetForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val categoryId: Long? = null,
    val amountText: String = "",
    val amountError: Boolean = false,
    val period: BudgetPeriod = BudgetPeriod.MONTHLY,
    val custom: DateRange? = null,
    val customError: Boolean = false,
    val rollover: Boolean = false,
    val thresholds: Set<Int> = setOf(80, 100),
    val base: CurrencyCode? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val done: Boolean = false,
)

@HiltViewModel
class BudgetEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: BudgetRepository,
    private val categories: CategoryRepository,
    private val prefs: UserPrefsRepository,
    private val scheduler: WorkScheduler,
    private val toasts: ToastCenter,
) : ViewModel() {
    private val id = handle.toRoute<BudgetEditRoute>().id
    private val _state = MutableStateFlow(BudgetForm())
    val state: StateFlow<BudgetForm> = _state

    init {
        viewModelScope.launch {
            val p = prefs.prefs.first()
            val cats = categories.observeAll(includeArchived = false).first().filter { it.type == CategoryType.EXPENSE }
            val tree = cats.filter { it.parentId == null }.sortedBy { it.sortOrder }.flatMap { c -> listOf(c) + cats.filter { it.parentId == c.id }.sortedBy { it.sortOrder } }
            val b = if (id != 0L) repo.get(id) else null
            val base = p.baseCurrency
            _state.value = BudgetForm(
                loaded = true,
                id = b?.id ?: 0,
                categoryId = b?.categoryId,
                amountText = b?.let { base?.let { c -> Money(it.amountMinor, c).toMajor().stripTrailingZeros().toPlainString() } }.orEmpty(),
                period = b?.period ?: BudgetPeriod.MONTHLY,
                custom = b?.let { e -> if (e.customStart != null && e.customEnd != null) DateRange(DayKey.toDate(e.customStart), DayKey.toDate(e.customEnd)) else null },
                rollover = b?.rollover ?: false,
                thresholds = b?.let { BudgetMath.thresholds(it.alertThresholds).toSet() } ?: setOf(80, 100),
                base = base,
                categories = tree,
            )
        }
    }

    fun update(f: (BudgetForm) -> BudgetForm) = _state.update { f(it).copy(amountError = false, customError = false) }

    /** Set on the first valid Save, so a double tap can't save twice. */
    private var saving = false

    fun save(decimalSeparator: Char) {
        val s = _state.value
        val base = s.base ?: return
        val amount = (AmountParser.parse(s.amountText, base, decimalSeparator) as? AmountParser.Result.Ok)?.money?.minor?.takeIf { it > 0 }
        val customMissing = s.period == BudgetPeriod.CUSTOM && s.custom == null
        if (amount == null || customMissing) {
            _state.update { it.copy(amountError = amount == null, customError = customMissing) }
            return
        }
        if (saving) return
        saving = true
        viewModelScope.launch {
            repo.save(
                BudgetEntity(
                    id = s.id,
                    categoryId = s.categoryId,
                    amountMinor = amount,
                    period = s.period,
                    customStart = s.custom?.startKey?.takeIf { s.period == BudgetPeriod.CUSTOM },
                    customEnd = s.custom?.endKey?.takeIf { s.period == BudgetPeriod.CUSTOM },
                    // Custom ranges don't repeat, so there's nothing to roll over.
                    rollover = s.rollover && s.period != BudgetPeriod.CUSTOM,
                    alertThresholds = s.thresholds.sorted().joinToString(","),
                )
            )
            if (s.categoryId == null && s.period == BudgetPeriod.MONTHLY) prefs.markSetupDone(SetupItem.BUDGET)
            toasts.saved(R.string.toast_budget_saved)
            scheduler.checkBudgetsSoon() // alert right away if this budget is already past a threshold
            _state.update { it.copy(done = true) }
        }
    }

    fun delete() = viewModelScope.launch {
        if (id != 0L) repo.delete(id)
        toasts.deleted(R.string.toast_budget_deleted)
        _state.update { it.copy(done = true) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetEditScreen(onBack: () -> Unit, vm: BudgetEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val decimal = LocalFormatting.current.money.decimalSeparator
    val df = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalFormatting.current.locale)
    LaunchedEffect(s.done) { if (s.done) onBack() }
    var dialog by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (s.id == 0L) R.string.budget_add else R.string.budget_edit)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    if (s.id != 0L) TextButton(onClick = { dialog = "delete" }) { Text(stringResource(R.string.action_delete)) }
                    TextButton(onClick = { vm.save(decimal) }, enabled = s.loaded) { Text(stringResource(R.string.action_save)) }
                },
            )
        },
    ) { padding ->
        if (!s.loaded) return@Scaffold
        val base = s.base ?: return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val cat = s.categories.firstOrNull { it.id == s.categoryId }
            ValueRow(
                stringResource(R.string.budget_for),
                cat?.let { "${it.icon} ${categoryName(it)}" } ?: stringResource(R.string.budget_overall),
                { dialog = "category" },
            )
            OutlinedTextField(
                value = s.amountText,
                onValueChange = { v -> vm.update { it.copy(amountText = v) } },
                label = { Text(stringResource(R.string.budget_amount, base.code)) },
                isError = s.amountError,
                supportingText = { Text(stringResource(if (s.amountError) R.string.tx_error_amount else R.string.budget_amount_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SectionHeader(stringResource(R.string.budget_period))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                BudgetPeriod.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = s.period == p,
                        onClick = { vm.update { it.copy(period = p) }; if (p == BudgetPeriod.CUSTOM && s.custom == null) dialog = "custom" },
                        shape = SegmentedButtonDefaults.itemShape(i, BudgetPeriod.entries.size),
                    ) { Text(stringResource(p.labelRes())) }
                }
            }
            if (s.period == BudgetPeriod.CUSTOM) {
                ValueRow(
                    stringResource(R.string.budget_dates),
                    s.custom?.let { df.format(it.start) + " – " + df.format(it.endInclusive) } ?: stringResource(R.string.budget_choose_dates),
                    { dialog = "custom" },
                )
                if (s.customError) Text(stringResource(R.string.budget_choose_dates), color = MaterialTheme.colorScheme.error)
            } else {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.budget_rollover)) },
                    supportingContent = { Text(stringResource(R.string.budget_rollover_hint)) },
                    trailingContent = { Switch(checked = s.rollover, onCheckedChange = null) },
                    modifier = Modifier.toggleable(s.rollover, role = Role.Switch) { v -> vm.update { it.copy(rollover = v) } },
                )
            }
            SectionHeader(stringResource(R.string.budget_alerts))
            Text(stringResource(R.string.budget_alerts_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(50, 80, 100).forEach { t ->
                    FilterChip(
                        selected = t in s.thresholds,
                        onClick = { vm.update { it.copy(thresholds = if (t in it.thresholds) it.thresholds - t else it.thresholds + t) } },
                        label = { Text("$t%") },
                    )
                }
            }
        }
    }

    when (dialog) {
        "category" -> OptionDialog(
            stringResource(R.string.budget_for),
            listOf<CategoryEntity?>(null) + s.categories,
            s.categories.firstOrNull { it.id == s.categoryId },
            { c -> c?.let { (if (it.parentId != null) "    " else "") + "${it.icon} ${categoryName(it)}" } ?: stringResource(R.string.budget_overall) },
            { c -> vm.update { it.copy(categoryId = c?.id) } },
            { dialog = null },
        )
        "custom" -> {
            val state = rememberDateRangePickerState(
                initialSelectedStartDateMillis = s.custom?.start?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
                initialSelectedEndDateMillis = s.custom?.endInclusive?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            )
            fun day(ms: Long?): LocalDate? = ms?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
            DatePickerDialog(
                onDismissRequest = { dialog = null },
                confirmButton = {
                    TextButton(onClick = {
                        val a = day(state.selectedStartDateMillis)
                        if (a != null) vm.update { it.copy(custom = DateRange(a, day(state.selectedEndDateMillis) ?: a)) }
                        dialog = null
                    }) { Text(stringResource(R.string.action_apply)) }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
            ) { DateRangePicker(state, modifier = Modifier.weight(1f)) }
        }
        "delete" -> AskDialog(
            onDismissRequest = { dialog = null },
            emoji = "🗑️", danger = true,
            title = { Text(stringResource(R.string.budget_delete_title)) },
            confirmButton = { AskConfirm(onClick = { dialog = null; vm.delete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { AskDismiss(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

fun BudgetPeriod.labelRes() = when (this) {
    BudgetPeriod.WEEKLY -> R.string.period_weekly
    BudgetPeriod.MONTHLY -> R.string.period_monthly
    BudgetPeriod.CUSTOM -> R.string.period_custom
}
