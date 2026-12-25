package com.androidwalesir.accuratemoneytracker.ui.feature.recurring

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.androidwalesir.accuratemoneytracker.ui.components.AddButton
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import com.androidwalesir.accuratemoneytracker.ui.components.IconBadge
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.input.KeyboardType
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
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.moneyFormatter
import com.androidwalesir.accuratemoneytracker.ui.navigation.RecurringEditRoute
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.work.BackgroundTasks
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

// ---------------- List ----------------

data class RecurringListUi(
    val loading: Boolean = true,
    val rules: List<RecurringRuleEntity> = emptyList(),
    val accounts: Map<Long, AccountEntity> = emptyMap(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
)

@HiltViewModel
class RecurringListViewModel @Inject constructor(
    private val repo: RecurringRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
) : ViewModel() {
    val state: StateFlow<RecurringListUi> = combine(
        repo.observeAll(), accounts.observeWithBalances(includeArchived = true), categories.observeAll(includeArchived = true),
    ) { r, a, c -> RecurringListUi(false, r, a.associate { it.account.id to it.account }, c.associateBy { it.id }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecurringListUi())

    fun setActive(rule: RecurringRuleEntity, on: Boolean) = viewModelScope.launch { repo.setActive(rule, on) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringListScreen(onBack: () -> Unit, onEdit: (Long) -> Unit, vm: RecurringListViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val f = LocalFormatting.current.money
    val df = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalFormatting.current.locale)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.recurring_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
        floatingActionButton = {
            AddButton(stringResource(R.string.recurring_add), { onEdit(0) })
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!s.loading && s.rules.isEmpty()) item { EmptyState("🔁", stringResource(R.string.recurring_empty)) }
            items(s.rules, key = { it.id }) { r ->
                val title = r.merchant ?: r.note ?: r.categoryId?.let { s.categories[it] }?.let { categoryName(it) } ?: stringResource(BackgroundTasks.kindLabel(r.kind))
                val income = r.type == TransactionType.INCOME
                val amount = f.format(Money(r.amountMinor, CurrencyCode(r.currency)), signed = income)
                val category = r.categoryId?.let { s.categories[it] }
                AppCard({ onEdit(r.id) }, Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag("recurring_card")) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(category?.icon ?: kindIcon(r.kind), category?.color ?: 0xFF90A4AE.toInt())
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            Text(amount, style = MaterialTheme.typography.titleMedium, color = if (income) incomeColor() else MaterialTheme.colorScheme.onSurface)
                            Text(
                                frequencyText(r.frequency, r.interval) + " · " +
                                    (if (r.isActive) stringResource(R.string.recurring_next, df.format(DayKey.toDate(r.nextDueLocalDate))) else stringResource(R.string.recurring_paused)) +
                                    " · " + stringResource(if (r.mode == RecurringMode.AUTO_CREATE) R.string.recurring_mode_auto_short else R.string.recurring_mode_remind_short),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = r.isActive, onCheckedChange = { vm.setActive(r, it) }, modifier = Modifier.semantics { contentDescription = title })
                    }
                }
            }
            item { Box(Modifier.height(96.dp)) }
        }
    }
}

private fun kindIcon(k: RecurringKind) = when (k) {
    RecurringKind.SUBSCRIPTION -> "📺"
    RecurringKind.RENT -> "🏠"
    RecurringKind.EMI -> "🏦"
    RecurringKind.SALARY -> "💼"
    RecurringKind.OTHER -> "🔁"
}

@Composable
fun frequencyText(f: Frequency, interval: Int): String = when (f) {
    Frequency.DAILY -> pluralStringResource(R.plurals.every_n_days, interval, interval)
    Frequency.WEEKLY -> pluralStringResource(R.plurals.every_n_weeks, interval, interval)
    Frequency.MONTHLY -> pluralStringResource(R.plurals.every_n_months, interval, interval)
    Frequency.YEARLY -> pluralStringResource(R.plurals.every_n_years, interval, interval)
}

// ---------------- Editor ----------------

enum class EndKind { NEVER, ON_DATE, AFTER_COUNT }

data class RecurringForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val kind: RecurringKind = RecurringKind.SUBSCRIPTION,
    val type: TransactionType = TransactionType.EXPENSE,
    val amountText: String = "",
    val amountError: Boolean = false,
    val accountId: Long = 0,
    val categoryId: Long? = null,
    val categoryError: Boolean = false,
    val merchant: String = "",
    val note: String = "",
    val frequency: Frequency = Frequency.MONTHLY,
    val intervalText: String = "1",
    val start: LocalDate = LocalDate.now(),
    val endKind: EndKind = EndKind.NEVER,
    val endDate: LocalDate? = null,
    val countText: String = "12",
    val mode: RecurringMode = RecurringMode.REMIND,
    val isActive: Boolean = true,
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val done: Boolean = false,
) {
    val account get() = accounts.firstOrNull { it.id == accountId }
}

@HiltViewModel
class RecurringEditViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
    prefs: com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository,
    handle: SavedStateHandle,
    private val repo: RecurringRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val scheduler: WorkScheduler,
    private val clock: Clock,
    private val toasts: ToastCenter,
) : ViewModel() {
    private val id = handle.toRoute<RecurringEditRoute>().id
    private val _state = MutableStateFlow(RecurringForm())
    val state: StateFlow<RecurringForm> = _state

    init {
        viewModelScope.launch {
            val accs = accounts.observeWithBalances(includeArchived = false).first().map { it.account }
            val cats = categories.observeAll(includeArchived = false).first()
            val r = if (id != 0L) repo.get(id) else null
            val today = LocalDate.now(clock)
            _state.value = if (r == null) RecurringForm(loaded = true, start = today, accountId = accs.firstOrNull()?.id ?: 0, accounts = accs, categories = cats)
            else RecurringForm(
                loaded = true, id = r.id, kind = r.kind, type = r.type,
                amountText = context.moneyFormatter(prefs.prefs.first().region).forEditing(Money(r.amountMinor, CurrencyCode(r.currency))),
                accountId = r.accountId, categoryId = r.categoryId, merchant = r.merchant.orEmpty(), note = r.note.orEmpty(),
                frequency = r.frequency, intervalText = r.interval.toString(), start = DayKey.toDate(r.startDate),
                endKind = when { r.endDate != null -> EndKind.ON_DATE; r.occurrencesLeft != null -> EndKind.AFTER_COUNT; else -> EndKind.NEVER },
                endDate = r.endDate?.let(DayKey::toDate), countText = (r.occurrencesLeft ?: 12).toString(),
                mode = r.mode, isActive = r.isActive, accounts = (accs + listOfNotNull(accounts.get(r.accountId))).distinctBy { it.id }, categories = cats,
            )
        }
    }

    fun update(f: (RecurringForm) -> RecurringForm) = _state.update { f(it).copy(amountError = false, categoryError = false) }

    fun setKind(k: RecurringKind) = update {
        it.copy(kind = k, type = if (k == RecurringKind.SALARY) TransactionType.INCOME else if (it.kind == RecurringKind.SALARY) TransactionType.EXPENSE else it.type, categoryId = null)
    }

    /** Set on the first valid Save, so a double tap can't save twice. */
    private var saving = false

    fun save(decimalSeparator: Char) {
        val s = _state.value
        val account = s.account ?: return
        val currency = CurrencyCode(account.currency)
        val amount = (AmountParser.parse(s.amountText, currency, decimalSeparator) as? AmountParser.Result.Ok)?.money?.minor?.takeIf { it > 0 }
        // Like any transaction, an auto-created entry needs a category.
        if (amount == null || s.categoryId == null) {
            _state.update { it.copy(amountError = amount == null, categoryError = s.categoryId == null) }
            return
        }
        val interval = s.intervalText.toIntOrNull()?.coerceIn(1, 99) ?: 1
        val rule = RecurringRuleEntity(
            id = s.id, kind = s.kind, type = s.type, amountMinor = amount, currency = account.currency, accountId = account.id,
            categoryId = s.categoryId, note = s.note.trim().ifEmpty { null }, merchant = s.merchant.trim().ifEmpty { null },
            frequency = s.frequency, interval = interval, dayOfPeriod = RecurringRepository.anchorFor(s.frequency, s.start),
            startDate = DayKey.of(s.start),
            endDate = s.endDate?.takeIf { s.endKind == EndKind.ON_DATE }?.let { DayKey.of(maxOf(it, s.start)) },
            occurrencesLeft = s.countText.toIntOrNull()?.coerceIn(1, 999)?.takeIf { s.endKind == EndKind.AFTER_COUNT },
            mode = s.mode, nextDueLocalDate = DayKey.of(s.start), isActive = s.isActive,
        )
        if (saving) return
        saving = true
        viewModelScope.launch {
            repo.save(rule)
            toasts.saved(R.string.toast_recurring_saved, rule.merchant ?: rule.note)
            scheduler.catchUp() // creates today's entry right away if one is due
            _state.update { it.copy(done = true) }
        }
    }

    fun delete() = viewModelScope.launch {
        repo.get(id)?.let { repo.delete(it); toasts.deleted(R.string.toast_recurring_deleted, it.merchant ?: it.note) }
        _state.update { it.copy(done = true) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringEditScreen(onBack: () -> Unit, vm: RecurringEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val decimal = LocalFormatting.current.money.decimalSeparator
    val df = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalFormatting.current.locale)
    LaunchedEffect(s.done) { if (s.done) onBack() }
    var dialog by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (s.id == 0L) R.string.recurring_add else R.string.recurring_edit)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    if (s.id != 0L) TextButton(onClick = { dialog = "delete" }) { Text(stringResource(R.string.action_delete)) }
                    TextButton(onClick = { vm.save(decimal) }, enabled = s.loaded && s.account != null) { Text(stringResource(R.string.action_save)) }
                },
            )
        },
    ) { padding ->
        if (!s.loaded) return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecurringKind.entries.forEach { k ->
                    FilterChip(s.kind == k, { vm.setKind(k) }, { Text(kindIcon(k) + " " + stringResource(BackgroundTasks.kindLabel(k))) })
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEachIndexed { i, t ->
                    SegmentedButton(s.type == t, { vm.update { it.copy(type = t, categoryId = null) } }, SegmentedButtonDefaults.itemShape(i, 2)) {
                        Text(stringResource(if (t == TransactionType.EXPENSE) R.string.type_expense else R.string.type_income))
                    }
                }
            }
            OutlinedTextField(
                value = s.amountText,
                onValueChange = { v -> vm.update { it.copy(amountText = v) } },
                label = { Text(stringResource(R.string.recurring_amount, s.account?.currency.orEmpty())) },
                isError = s.amountError,
                supportingText = if (s.amountError) ({ Text(stringResource(R.string.tx_error_amount)) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ValueRow(stringResource(R.string.field_account), s.account?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.tx_choose_account), { dialog = "account" })
            val cat = s.categories.firstOrNull { it.id == s.categoryId }
            ValueRow(stringResource(R.string.field_category), cat?.let { "${it.icon} ${categoryName(it)}" } ?: stringResource(R.string.tx_error_category), { dialog = "category" })
            if (s.categoryError) Text(stringResource(R.string.tx_error_category), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(s.merchant, { v -> vm.update { it.copy(merchant = v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tx_merchant)) }, singleLine = true)
            OutlinedTextField(s.note, { v -> vm.update { it.copy(note = v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tx_note)) }, singleLine = true)

            SectionHeader(stringResource(R.string.recurring_repeat))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    s.intervalText, { v -> vm.update { it.copy(intervalText = v.filter(Char::isDigit).take(2)) } },
                    Modifier.width(96.dp), label = { Text(stringResource(R.string.recurring_every)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Frequency.entries.forEach { fr ->
                        FilterChip(s.frequency == fr, { vm.update { it.copy(frequency = fr) } }, { Text(stringResource(fr.unitRes())) })
                    }
                }
            }
            Text(frequencyText(s.frequency, s.intervalText.toIntOrNull()?.coerceAtLeast(1) ?: 1), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ValueRow(stringResource(R.string.recurring_start), df.format(s.start), { dialog = "start" })
            ValueRow(
                stringResource(R.string.recurring_ends),
                when (s.endKind) {
                    EndKind.NEVER -> stringResource(R.string.recurring_end_never)
                    EndKind.ON_DATE -> s.endDate?.let(df::format) ?: stringResource(R.string.recurring_end_on_date)
                    EndKind.AFTER_COUNT -> pluralStringResource(R.plurals.recurring_end_after, s.countText.toIntOrNull() ?: 1, s.countText.toIntOrNull() ?: 1)
                },
                { dialog = "ends" },
            )
            if (s.endKind == EndKind.AFTER_COUNT) {
                OutlinedTextField(
                    s.countText, { v -> vm.update { it.copy(countText = v.filter(Char::isDigit).take(3)) } },
                    Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.recurring_times)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                )
            }

            SectionHeader(stringResource(R.string.recurring_when_due))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                RecurringMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(s.mode == m, { vm.update { it.copy(mode = m) } }, SegmentedButtonDefaults.itemShape(i, RecurringMode.entries.size)) {
                        Text(stringResource(if (m == RecurringMode.AUTO_CREATE) R.string.recurring_mode_auto else R.string.recurring_mode_remind))
                    }
                }
            }
            Text(
                stringResource(if (s.mode == RecurringMode.AUTO_CREATE) R.string.recurring_mode_auto_hint else R.string.recurring_mode_remind_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.recurring_active)) },
                trailingContent = { Switch(checked = s.isActive, onCheckedChange = null) },
                modifier = Modifier.toggleable(s.isActive, role = Role.Switch) { v -> vm.update { it.copy(isActive = v) } },
            )
        }
    }

    when (dialog) {
        "account" -> OptionDialog(
            stringResource(R.string.field_account), s.accounts, s.account,
            { a: AccountEntity -> "${a.icon} ${a.name} (${a.currency})" },
            { a -> vm.update { it.copy(accountId = a.id) } }, { dialog = null },
        )
        "category" -> {
            val want = if (s.type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
            val list = s.categories.filter { it.type == want }
            val tree = list.filter { it.parentId == null }.sortedBy { it.sortOrder }.flatMap { p -> listOf(p) + list.filter { it.parentId == p.id }.sortedBy { it.sortOrder } }
            OptionDialog(
                stringResource(R.string.field_category), tree, s.categories.firstOrNull { it.id == s.categoryId },
                { c: CategoryEntity -> (if (c.parentId != null) "    " else "") + "${c.icon} ${categoryName(c)}" },
                { c -> vm.update { it.copy(categoryId = c.id) } }, { dialog = null },
            )
        }
        "ends" -> OptionDialog(
            stringResource(R.string.recurring_ends), EndKind.entries, s.endKind,
            { k: EndKind ->
                stringResource(
                    when (k) { EndKind.NEVER -> R.string.recurring_end_never; EndKind.ON_DATE -> R.string.recurring_end_on_date; EndKind.AFTER_COUNT -> R.string.recurring_end_after_count }
                )
            },
            { k -> vm.update { it.copy(endKind = k) }; if (k == EndKind.ON_DATE) dialog = "endDate" },
            { if (dialog == "ends") dialog = null },
        )
        "start", "endDate" -> {
            val isStart = dialog == "start"
            val initial = (if (isStart) s.start else s.endDate ?: s.start.plusYears(1))
            val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { dialog = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { ms ->
                            val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            vm.update { if (isStart) it.copy(start = d) else it.copy(endDate = d) }
                        }
                        dialog = null
                    }) { Text(stringResource(R.string.action_apply)) }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
            ) { DatePicker(state) }
        }
        "delete" -> AskDialog(
            onDismissRequest = { dialog = null },
            emoji = "🗑️", danger = true,
            title = { Text(stringResource(R.string.recurring_delete_title)) },
            text = { Text(stringResource(R.string.recurring_delete_body), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { dialog = null; vm.delete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { AskDismiss(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun Frequency.unitRes() = when (this) {
    Frequency.DAILY -> R.string.unit_days
    Frequency.WEEKLY -> R.string.unit_weeks
    Frequency.MONTHLY -> R.string.unit_months
    Frequency.YEARLY -> R.string.unit_years
}
