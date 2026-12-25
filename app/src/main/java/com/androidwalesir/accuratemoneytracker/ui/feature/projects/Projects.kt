package com.androidwalesir.accuratemoneytracker.ui.feature.projects

import com.androidwalesir.accuratemoneytracker.ui.components.AddButton
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import androidx.compose.foundation.layout.width
import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.moneyFormatter
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AssistChip
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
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
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.ProjectSummary
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ProjectRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsFilter
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BucketSize
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.domain.InsightsResult
import com.androidwalesir.accuratemoneytracker.export.ReportData
import com.androidwalesir.accuratemoneytracker.export.ReportExport
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.ColorPicker
import com.androidwalesir.accuratemoneytracker.ui.components.DatePickDialog
import com.androidwalesir.accuratemoneytracker.ui.components.EmojiField
import com.androidwalesir.accuratemoneytracker.ui.components.IconBadge
import com.androidwalesir.accuratemoneytracker.ui.components.LocalSnackbar
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionItem
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.mediumDate
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.paymentModeLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.Donut
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.MoneyColumnChart
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.ShareRow
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.chartPalette
import com.androidwalesir.accuratemoneytracker.ui.navigation.ProjectDetailRoute
import com.androidwalesir.accuratemoneytracker.ui.navigation.ProjectEditRoute
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import javax.inject.Inject

// ---------------- List ----------------

data class ProjectsUi(val loading: Boolean = true, val base: CurrencyCode? = null, val projects: List<ProjectSummary> = emptyList())

@HiltViewModel
class ProjectsViewModel @Inject constructor(repo: ProjectRepository, prefs: UserPrefsRepository) : ViewModel() {
    val state: StateFlow<ProjectsUi> = combine(repo.observeSummaries(), prefs.prefs) { list, p -> ProjectsUi(false, p.baseCurrency, list) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProjectsUi())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(onBack: (() -> Unit)?, onOpen: (Long) -> Unit, onAdd: () -> Unit, vm: ProjectsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.projects_title)) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
        floatingActionButton = {
            AddButton(stringResource(R.string.project_new), onAdd, Modifier.padding(bottom = LocalNavBarSpace.current))
        },
    ) { padding ->
        val base = s.base
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!s.loading && s.projects.isEmpty()) item { EmptyState("🧳", stringResource(R.string.projects_empty)) }
            items(s.projects, key = { it.project.id }) { p ->
                if (base != null) ProjectCard(p, base, { onOpen(p.project.id) })
            }
            item { Box(Modifier.heightIn(min = 88.dp + LocalNavBarSpace.current)) }
        }
    }
}

@Composable
private fun ProjectCard(s: ProjectSummary, base: CurrencyCode, onClick: () -> Unit) {
    val p = s.project
    val f = LocalFormatting.current.money
    AppCard(onClick, Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag("project_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(p.icon, p.color)
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                    Text(dates(p), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (p.status != ProjectStatus.ACTIVE) Text(stringResource(p.status.labelRes()), style = MaterialTheme.typography.labelMedium)
            }
            val budget = p.budgetMinor
            Text(
                if (budget != null) stringResource(R.string.project_spent_of, f.format(Money(s.spentMinor, base)), f.format(Money(budget, base)))
                else stringResource(R.string.project_spent, f.format(Money(s.spentMinor, base))),
            )
            if (budget != null && budget > 0) {
                LinearProgressIndicator(
                    progress = { (s.spentMinor.toFloat() / budget).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (s.spentMinor > budget) expenseColor() else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun dates(p: ProjectEntity): String {
    val start = mediumDate(DayKey.toDate(p.startDate))
    return p.endDate?.let { "$start – ${mediumDate(DayKey.toDate(it))}" } ?: stringResource(R.string.project_from, start)
}

// ---------------- Editor ----------------

data class ProjectForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val nameError: Boolean = false,
    val type: ProjectType = ProjectType.TRIP,
    val icon: String = "🧳",
    val color: Int = 0xFF4DB6AC.toInt(), // one of PickerColors, so the form shows it as chosen
    val start: LocalDate = LocalDate.now(),
    val end: LocalDate? = null,
    val budgetText: String = "",
    val budgetError: Boolean = false,
    val exclude: Boolean = false,
    val notes: String = "",
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val createdAt: Long = 0,
    val base: CurrencyCode? = null,
    val savedId: Long? = null,
)

@HiltViewModel
class ProjectEditViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
    handle: SavedStateHandle,
    private val repo: ProjectRepository,
    private val prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
) : ViewModel() {
    private val id = handle.toRoute<ProjectEditRoute>().id
    private val _state = MutableStateFlow(ProjectForm())
    val state: StateFlow<ProjectForm> = _state

    init {
        viewModelScope.launch {
            val user = prefs.prefs.first()
            val base = user.baseCurrency
            val p = if (id != 0L) repo.get(id) else null
            _state.value = if (p == null) ProjectForm(loaded = true, base = base) else ProjectForm(
                loaded = true, id = p.id, name = p.name, type = p.type, icon = p.icon, color = p.color,
                start = DayKey.toDate(p.startDate), end = p.endDate?.let(DayKey::toDate),
                budgetText = p.budgetMinor?.let { b -> base?.let { context.moneyFormatter(user.region).forEditing(Money(b, it)) } }.orEmpty(),
                exclude = p.excludeFromMonthlyStats, notes = p.notes.orEmpty(), status = p.status, createdAt = p.createdAt, base = base,
            )
        }
    }

    fun update(f: (ProjectForm) -> ProjectForm) = _state.update { f(it).copy(nameError = false, budgetError = false) }

    fun setType(t: ProjectType) = update { it.copy(type = t, icon = if (it.icon == defaultIcon(it.type)) defaultIcon(t) else it.icon) }

    /** Set on the first valid Save, so a double tap can't save twice. */
    private var saving = false

    fun save(decimal: Char) {
        val s = _state.value
        val base = s.base ?: return
        val budget = if (s.budgetText.isBlank()) null
        else (AmountParser.parse(s.budgetText, base, decimal) as? AmountParser.Result.Ok)?.money?.minor?.takeIf { it > 0 } ?: -1
        if (s.name.isBlank() || budget == -1L) {
            _state.update { it.copy(nameError = s.name.isBlank(), budgetError = budget == -1L) }
            return
        }
        val end = s.end?.takeIf { !it.isBefore(s.start) }
        if (saving) return
        saving = true
        viewModelScope.launch {
            val saved = repo.save(
                ProjectEntity(
                    id = s.id, name = s.name.trim(), type = s.type, icon = s.icon.ifBlank { defaultIcon(s.type) }, color = s.color,
                    startDate = DayKey.of(s.start), endDate = end?.let(DayKey::of),
                    budgetMinor = budget, budgetCurrency = budget?.let { base.code },
                    excludeFromMonthlyStats = s.exclude, notes = s.notes.trim().ifEmpty { null }, status = s.status,
                    createdAt = s.createdAt, updatedAt = 0,
                )
            )
            toasts.saved(R.string.toast_project_saved, s.name.trim())
            _state.update { it.copy(savedId = saved) }
        }
    }

    companion object {
        fun defaultIcon(t: ProjectType) = when (t) {
            ProjectType.TRIP -> "🧳"
            ProjectType.EVENT -> "🎉"
            ProjectType.HOME -> "🏠"
            ProjectType.OTHER -> "📁"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectEditScreen(onBack: () -> Unit, onSaved: (Long, Boolean) -> Unit, vm: ProjectEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val decimal = LocalFormatting.current.exact.decimalSeparator
    LaunchedEffect(s.savedId) { s.savedId?.let { onSaved(it, s.id == 0L) } }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (s.id == 0L) R.string.project_new else R.string.project_edit)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = { TextButton(onClick = { vm.save(decimal) }, enabled = s.loaded, modifier = Modifier.testTag("save_project")) { Text(stringResource(R.string.action_save)) } },
            )
        },
    ) { padding ->
        if (!s.loaded) return@Scaffold
        val base = s.base ?: return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                EmojiField(s.icon, { v -> vm.update { it.copy(icon = v) } }, Modifier.width(88.dp), stringResource(R.string.field_icon_short))
                OutlinedTextField(
                    value = s.name,
                    onValueChange = { v -> vm.update { it.copy(name = v) } },
                    label = { Text(stringResource(R.string.project_name)) },
                    placeholder = { Text(stringResource(R.string.project_name_hint)) },
                    isError = s.nameError,
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("project_name"),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProjectType.entries.forEach { t ->
                    FilterChip(selected = s.type == t, onClick = { vm.setType(t) }, label = { Text(stringResource(t.labelRes())) })
                }
            }
            ColorPicker(s.color, { c -> vm.update { it.copy(color = c) } })
            ValueRow(stringResource(R.string.project_start), mediumDate(s.start), { dialog = "start" })
            ValueRow(stringResource(R.string.project_end), s.end?.let { mediumDate(it) } ?: stringResource(R.string.project_open_ended), { dialog = "end" })
            OutlinedTextField(
                value = s.budgetText,
                onValueChange = { v -> vm.update { it.copy(budgetText = v) } },
                label = { Text(stringResource(R.string.project_budget, base.code)) },
                supportingText = { Text(stringResource(if (s.budgetError) R.string.tx_error_amount else R.string.project_budget_hint)) },
                isError = s.budgetError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.project_exclude)) },
                supportingContent = { Text(stringResource(R.string.project_exclude_hint)) },
                trailingContent = { Switch(checked = s.exclude, onCheckedChange = null) },
                modifier = Modifier.toggleable(s.exclude, role = Role.Switch) { v -> vm.update { it.copy(exclude = v) } },
            )
            OutlinedTextField(
                value = s.notes,
                onValueChange = { v -> vm.update { it.copy(notes = v) } },
                label = { Text(stringResource(R.string.project_notes)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    when (dialog) {
        "start" -> DatePickDialog(s.start, { d -> vm.update { it.copy(start = d) } }, { dialog = null })
        "end" -> DatePickDialog(s.end ?: s.start, { d -> vm.update { it.copy(end = d) } }, { dialog = null }, onClear = { vm.update { it.copy(end = null) } })
    }
}

// ---------------- Detail ----------------

data class ProjectDetailUi(
    val loading: Boolean = true,
    val project: ProjectEntity? = null,
    val base: CurrencyCode? = null,
    val result: InsightsResult = InsightsResult(),
    val transactions: List<TransactionRow> = emptyList(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
    val accounts: Map<Long, AccountEntity> = emptyMap(),
    val deleted: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProjectDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: ProjectRepository,
    stats: StatsRepository,
    categories: CategoryRepository,
    accounts: AccountRepository,
    private val transactions: TransactionRepository,
    prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
) : ViewModel() {
    val id = handle.toRoute<ProjectDetailRoute>().id
    private val deleted = MutableStateFlow(false)

    val state: StateFlow<ProjectDetailUi> = repo.observe(id).flatMapLatest { p ->
        if (p == null) return@flatMapLatest flowOf(ProjectDetailUi(loading = false, deleted = deleted.value))
        combine(
            repo.observeTransactions(id),
            stats.observe(StatsFilter(WIDE, projectId = id)),
            categories.observeAll(includeArchived = true),
            accounts.observeWithBalances(includeArchived = true),
            prefs.prefs,
        ) { txs, rows, cats, accs, pr ->
            val range = rangeFor(p, rows.map { it.localDate })
            ProjectDetailUi(
                loading = false, project = p, base = pr.baseCurrency,
                result = InsightsCalculator.compute(rows, range, useBase = true, topMerchants = 8),
                transactions = txs,
                categories = cats.associateBy { it.id },
                accounts = accs.associate { it.account.id to it.account },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProjectDetailUi())

    /** Charts cover the project's dates, widened to any assigned entries outside them. */
    private fun rangeFor(p: ProjectEntity, days: List<Int>): DateRange {
        val start = (days + p.startDate).min()
        val end = (days + (p.endDate ?: DayKey.of(LocalDate.now()))).max()
        return DateRange(DayKey.toDate(start), DayKey.toDate(maxOf(start, end)))
    }

    fun setStatus(s: ProjectStatus) = viewModelScope.launch { repo.setStatus(id, s) }
    fun delete(done: () -> Unit) = viewModelScope.launch {
        val name = repo.get(id)?.name
        deleted.value = true
        repo.delete(id)
        toasts.deleted(R.string.toast_project_deleted, name)
        done()
    }
    fun duplicate(name: String, start: LocalDate, done: (Long) -> Unit) = viewModelScope.launch { repo.duplicate(id, name, start)?.let(done) }
    fun remove(txId: Long) = viewModelScope.launch {
        repo.assign(listOf(txId), null)
        toasts.show(ToastKind.DELETED, R.string.toast_project_entry_removed, onUndo = { repo.assign(listOf(txId), id) })
    }

    /** Income/expense entries in the project's dates that aren't in it yet. */
    suspend fun candidates(): List<TransactionRow> {
        val p = repo.get(id) ?: return emptyList()
        val end = p.endDate?.let(DayKey::toDate) ?: LocalDate.now()
        val start = DayKey.toDate(p.startDate)
        return repo.candidates(id, DateRange(start, maxOf(start, end)))
    }

    fun assign(ids: List<Long>) = viewModelScope.launch { repo.assign(ids, id) }

    suspend fun reportData(labels: (CategoryEntity) -> String, uncategorized: String): ReportData? {
        val s = state.first { !it.loading }
        val p = s.project ?: return null
        val base = s.base ?: return null
        val rows = repo.rows(id)
        val days = rows.map { it.tx.localDate }
        val range = rangeFor(p, days)
        val tags = transactions.exportRows(range.startKey, range.endKey).second
        val names = s.categories.mapValues { labels(it.value) }
        return ReportData(
            title = p.name, range = range, base = base,
            expenseMinor = s.result.expenseMinor, incomeMinor = s.result.incomeMinor, change = null,
            unconverted = s.result.unconverted,
            topCategories = s.result.byCategory.take(8).map { (cid, v) -> (cid?.let(names::get) ?: uncategorized) to v },
            topMerchants = s.result.topMerchants, rows = rows, tags = tags.filterKeys { k -> rows.any { it.tx.id == k } },
            categoryLabel = names,
        )
    }

    private companion object {
        val WIDE = DateRange(LocalDate.of(1900, 1, 1), LocalDate.of(2999, 12, 31))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenProject: (Long) -> Unit,
    onOpenTx: (Long) -> Unit,
    onAddTx: () -> Unit,
    vm: ProjectDetailViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val res = LocalResources.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val formatting = LocalFormatting.current
    var menu by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val uncategorized = stringResource(R.string.tx_uncategorized)

    fun export(uri: android.net.Uri?, pdf: Boolean) {
        uri ?: return
        scope.launch {
            val ok = runCatching {
                val data = vm.reportData({ categoryName(it, res) }, uncategorized) ?: return@launch
                if (pdf) ReportExport.writePdf(context, uri, data, formatting.locale) else ReportExport.writeCsv(context, uri, data)
            }.isSuccess
            snackbar.showSnackbar(res.getString(if (ok) R.string.report_exported else R.string.report_export_failed))
        }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { export(it, false) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { export(it, true) }

    val p = s.project
    LaunchedEffect(s.loading, p) { if (!s.loading && p == null && !s.deleted) onBack() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(p?.let { "${it.icon} ${it.name}" }.orEmpty()) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    if (p != null) {
                        IconButton(onClick = { onEdit(p.id) }) { Icon(Icons.Filled.Edit, stringResource(R.string.project_edit)) }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more)) }
                        DropdownMenu(menu, { menu = false }) {
                            if (p.status == ProjectStatus.ACTIVE) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.project_complete)) }, onClick = { menu = false; vm.setStatus(ProjectStatus.COMPLETED) })
                            } else {
                                DropdownMenuItem(text = { Text(stringResource(R.string.project_reactivate)) }, onClick = { menu = false; vm.setStatus(ProjectStatus.ACTIVE) })
                            }
                            if (p.status != ProjectStatus.ARCHIVED) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_archive)) }, onClick = { menu = false; vm.setStatus(ProjectStatus.ARCHIVED) })
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.project_duplicate)) }, onClick = { menu = false; dialog = "duplicate" })
                            DropdownMenuItem(text = { Text(stringResource(R.string.report_export_csv)) }, onClick = { menu = false; csv.launch("project-${p.name}.csv") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.report_export_pdf)) }, onClick = { menu = false; pdf.launch("project-${p.name}.pdf") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menu = false; dialog = "delete" })
                        }
                    }
                },
            )
        },
    ) { padding ->
        val base = s.base
        if (p == null || base == null) return@Scaffold
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            item { SummaryCard(p, s, base, width) }
            if (s.result.expenseMinor > 0) {
                item { AppCard(width) { Column(Modifier.padding(16.dp)) { CategoryShares(s, base) } } }
                item {
                    AppCard(width) {
                        Column(Modifier.padding(16.dp)) {
                            val daily = s.result.bucketSize == BucketSize.DAY
                            val locale = formatting.locale
                            Text(stringResource(if (daily) R.string.insights_daily else R.string.insights_monthly), style = MaterialTheme.typography.titleMedium)
                            val labels = s.result.buckets.map {
                                if (daily) it.start.dayOfMonth.toString() else it.start.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
                            }
                            MoneyColumnChart(listOf(s.result.buckets.map { it.expenseMinor }), listOf(expenseColor()), base, { labels.getOrElse(it) { "" } }, "")
                        }
                    }
                }
                item {
                    AppCard(width) {
                        Column(Modifier.padding(16.dp)) {
                            Shares(stringResource(R.string.insights_by_account), s.result.byAccount.map { (id, v) -> (s.accounts[id]?.name ?: "?") to v }, s.result.expenseMinor, base)
                            val unknown = stringResource(R.string.insights_not_set)
                            Shares(
                                stringResource(R.string.insights_by_payment_mode),
                                s.result.byPaymentMode.map { (m, v) -> (m?.let { paymentModeLabel(it) } ?: unknown) to v },
                                s.result.expenseMinor, base,
                            )
                        }
                    }
                }
            }
            item {
                Row(width, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pluralStringResource(R.plurals.project_entries, s.transactions.size, s.transactions.size),
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { dialog = "assign" }, modifier = Modifier.testTag("project_assign")) { Text(stringResource(R.string.project_add_existing)) }
                    TextButton(onClick = onAddTx) { Text(stringResource(R.string.project_add_new)) }
                }
            }
            items(s.transactions, key = { it.tx.id }) { row ->
                TransactionItem(
                    row, base, onClick = { onOpenTx(row.tx.id) }, onLongClick = { vm.remove(row.tx.id) },
                    longClickLabel = stringResource(R.string.project_remove_from), modifier = Modifier.widthIn(max = 720.dp), showProject = false,
                )
            }
            if (s.transactions.isEmpty()) item { EmptyState("🧾", stringResource(R.string.project_no_entries)) }
            else item {
                Text(
                    stringResource(R.string.project_long_press_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = width,
                )
            }
            item { Box(Modifier.heightIn(min = 32.dp)) }
        }
    }

    when (dialog) {
        "delete" -> AskDialog(
            onDismissRequest = { dialog = null },
            emoji = "🗑️", danger = true,
            title = { Text(stringResource(R.string.project_delete_title)) },
            text = { Text(stringResource(R.string.project_delete_text), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { dialog = null; vm.delete(onBack) }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { AskDismiss(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
        "duplicate" -> DuplicateDialog(p?.name.orEmpty(), { name, start -> dialog = null; vm.duplicate(name, start, onOpenProject) }, { dialog = null })
        "assign" -> AssignDialog(vm, s.base, { dialog = null })
    }
}

@Composable
private fun SummaryCard(p: ProjectEntity, s: ProjectDetailUi, base: CurrencyCode, modifier: Modifier) {
    val f = LocalFormatting.current.money
    val r = s.result
    AppCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(dates(p), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(f.format(Money(r.expenseMinor, base)), style = MaterialTheme.typography.headlineMedium)
            val budget = p.budgetMinor
            if (budget != null && budget > 0) {
                val left = budget - r.expenseMinor
                LinearProgressIndicator(
                    progress = { (r.expenseMinor.toFloat() / budget).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (left < 0) expenseColor() else MaterialTheme.colorScheme.primary,
                )
                Text(
                    if (left >= 0) stringResource(R.string.widget_left_of, f.format(Money(left, base)), f.format(Money(budget, base)))
                    else stringResource(R.string.budget_over_by, f.format(Money(-left, base))),
                    color = if (left < 0) expenseColor() else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (r.incomeMinor > 0) Text(stringResource(R.string.project_income, f.format(Money(r.incomeMinor, base))))
            if (r.unconverted > 0) {
                Text(pluralStringResource(R.plurals.cal_unconverted_note_plural, r.unconverted, r.unconverted), style = MaterialTheme.typography.bodySmall)
            }
            if (p.excludeFromMonthlyStats) {
                Text(stringResource(R.string.project_excluded_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            p.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun CategoryShares(s: ProjectDetailUi, base: CurrencyCode) {
    val scheme = MaterialTheme.colorScheme
    val palette = chartPalette(scheme.primary, scheme.secondary, scheme.tertiary)
    val uncategorized = stringResource(R.string.tx_uncategorized)
    val items = s.result.byCategory.take(8).mapIndexed { i, (id, v) ->
        Triple(id?.let { s.categories[it] }?.let { "${it.icon} ${categoryName(it)}" } ?: uncategorized, v, palette[i % palette.size])
    }
    Text(stringResource(R.string.insights_by_category), style = MaterialTheme.typography.titleMedium)
    Donut(items.map { it.second }, items.map { it.third }, Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(LocalFormatting.current.money.formatCompact(Money(s.result.expenseMinor, base)), style = MaterialTheme.typography.titleMedium)
    }
    items.forEach { (label, v, c) -> ShareRow(label, v, s.result.expenseMinor, base, c) }
}

@Composable
private fun Shares(title: String, items: List<Pair<String, Long>>, total: Long, base: CurrencyCode) {
    if (items.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val palette = chartPalette(scheme.primary, scheme.secondary, scheme.tertiary)
    SectionHeader(title, Modifier.padding(0.dp))
    items.take(6).forEachIndexed { i, (label, v) -> ShareRow(label, v, total, base, palette[i % palette.size]) }
}

@Composable
private fun DuplicateDialog(name: String, onConfirm: (String, LocalDate) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    var start by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    AskDialog(
        onDismissRequest = onDismiss,
        emoji = "🧳",
        title = { Text(stringResource(R.string.project_duplicate)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.project_duplicate_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.project_name)) }, singleLine = true)
                AssistChip(onClick = { picking = true }, label = { Text(stringResource(R.string.project_start) + ": " + mediumDate(start)) })
            }
        },
        confirmButton = { AskConfirm(onClick = { onConfirm(text.ifBlank { name }, start) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { AskDismiss(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (picking) DatePickDialog(start, { start = it }, { picking = false })
}

/** Pick existing entries from the project's dates and add them in one go (they are moved, not copied). */
@Composable
private fun AssignDialog(vm: ProjectDetailViewModel, base: CurrencyCode?, onDismiss: () -> Unit) {
    var rows by remember { mutableStateOf<List<TransactionRow>?>(null) }
    val selected = remember { mutableStateListOf<Long>() }
    LaunchedEffect(Unit) { rows = vm.candidates() }
    AskDialog(
        onDismissRequest = onDismiss,
        emoji = "🧳",
        title = { Text(stringResource(R.string.project_add_existing)) },
        text = {
            val list = rows
            when {
                list == null -> Unit
                list.isEmpty() -> Text(stringResource(R.string.project_no_candidates))
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        TextButton(onClick = { if (selected.size == list.size) selected.clear() else { selected.clear(); selected.addAll(list.map { it.tx.id }) } }) {
                            Text(stringResource(R.string.action_select_all))
                        }
                    }
                    items(list, key = { it.tx.id }) { row ->
                        val on = row.tx.id in selected
                        Row(
                            Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { if (it) selected.add(row.tx.id) else selected.remove(row.tx.id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = null)
                            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                                TransactionItem(row, base, onClick = { if (on) selected.remove(row.tx.id) else selected.add(row.tx.id) })
                                Text(mediumDate(DayKey.toDate(row.tx.localDate)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AskConfirm(onClick = { vm.assign(selected.toList()); onDismiss() }, enabled = selected.isNotEmpty(), modifier = Modifier.testTag("assign_confirm")) {
                Text(pluralStringResource(R.plurals.project_add_n, selected.size, selected.size))
            }
        },
        dismissButton = { AskDismiss(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

fun ProjectType.labelRes() = when (this) {
    ProjectType.TRIP -> R.string.project_type_trip
    ProjectType.EVENT -> R.string.project_type_event
    ProjectType.HOME -> R.string.project_type_home
    ProjectType.OTHER -> R.string.project_type_other
}

fun ProjectStatus.labelRes() = when (this) {
    ProjectStatus.ACTIVE -> R.string.project_status_active
    ProjectStatus.COMPLETED -> R.string.project_status_completed
    ProjectStatus.ARCHIVED -> R.string.project_status_archived
}
