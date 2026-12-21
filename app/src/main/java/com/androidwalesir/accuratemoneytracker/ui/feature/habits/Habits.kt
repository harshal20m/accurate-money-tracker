package com.androidwalesir.accuratemoneytracker.ui.feature.habits

import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEvaluation
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitResult
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitRuleType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.HabitRepository
import com.androidwalesir.accuratemoneytracker.domain.HabitEvaluator
import com.androidwalesir.accuratemoneytracker.domain.HabitProgress
import com.androidwalesir.accuratemoneytracker.domain.HabitState
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.navigation.HabitEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---------------- List ----------------

data class HabitsUi(
    val loading: Boolean = true,
    val habits: List<HabitProgress> = emptyList(),
    val base: CurrencyCode? = null,
    val categories: Map<Long, CategoryEntity> = emptyMap(),
)

@HiltViewModel
class HabitsViewModel @Inject constructor(
    private val repo: HabitRepository,
    categories: CategoryRepository,
    prefs: UserPrefsRepository,
) : ViewModel() {
    val state: StateFlow<HabitsUi> = combine(repo.observeProgress(), categories.observeAll(includeArchived = true), prefs.prefs) { h, c, p ->
        HabitsUi(false, h, p.baseCurrency, c.associateBy { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitsUi())

    fun checkIn(p: HabitProgress, result: HabitResult?) = viewModelScope.launch {
        repo.checkIn(p.habit.id, p.current.range.start, result)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(onBack: () -> Unit, onEdit: (Long) -> Unit, vm: HabitsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.habits_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { onEdit(0) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(stringResource(R.string.habit_new)) })
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!s.loading && s.habits.isEmpty()) item {
                Text(
                    stringResource(R.string.habits_empty), Modifier.widthIn(max = 720.dp).padding(32.dp),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(s.habits, key = { it.habit.id }) { p -> HabitCard(p, s, { onEdit(p.habit.id) }, { r -> vm.checkIn(p, r) }) }
            item { Box(Modifier.heightIn(min = 88.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitCard(p: HabitProgress, s: HabitsUi, onClick: () -> Unit, onCheckIn: (HabitResult?) -> Unit) {
    val h = p.habit
    AppCard(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clickable(onClick = onClick).testTag("habit_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(h.name, style = MaterialTheme.typography.titleMedium)
                    Text(ruleText(h, s), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (p.streak > 0) Text(
                    "🔥 ${p.streak}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("habit_streak"),
                )
            }
            if (p.streak > 0) {
                val week = HabitEvaluator.effectivePeriod(h) == HabitPeriod.WEEK
                Text(
                    pluralStringResource(if (week) R.plurals.habit_streak_weeks else R.plurals.habit_streak_days, p.streak, p.streak),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Strip(p)
            Text(statusText(p, s), style = MaterialTheme.typography.bodyMedium)
            if (h.ruleType == HabitRuleType.MANUAL) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val cur = p.current.state
                    FilterChip(cur == HabitState.MET, { onCheckIn(if (cur == HabitState.MET) null else HabitResult.MET) }, { Text(stringResource(R.string.habit_done)) }, Modifier.testTag("habit_done"))
                    FilterChip(cur == HabitState.MISSED, { onCheckIn(if (cur == HabitState.MISSED) null else HabitResult.MISSED) }, { Text(stringResource(R.string.habit_missed)) })
                    FilterChip(cur == HabitState.SKIPPED, { onCheckIn(if (cur == HabitState.SKIPPED) null else HabitResult.SKIPPED) }, { Text(stringResource(R.string.habit_skip)) })
                }
            }
        }
    }
}

/** The last few periods as dots: filled = met, red = missed, ring = today/this week, faint = skipped/none. */
@Composable
private fun Strip(p: HabitProgress) {
    val scheme = MaterialTheme.colorScheme
    val shown = p.history.takeLast(HabitEvaluator.STRIP)
    val met = shown.count { it.state == HabitState.MET }
    val spoken = stringResource(R.string.habit_strip_spoken, met, shown.count { it.state != HabitState.NONE && it.state != HabitState.PENDING })
    Row(Modifier.semantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        shown.forEach { st ->
            val color = when (st.state) {
                HabitState.MET -> scheme.primary
                HabitState.MISSED -> scheme.error
                HabitState.SKIPPED -> scheme.outlineVariant
                HabitState.PENDING, HabitState.NONE -> Color.Transparent
            }
            val ring = if (st.state == HabitState.PENDING) scheme.primary else scheme.outlineVariant
            Box(Modifier.size(16.dp).background(color, CircleShape).border(1.dp, if (st.state == HabitState.NONE) scheme.outlineVariant.copy(alpha = 0.5f) else ring, CircleShape))
        }
    }
}

@Composable
private fun ruleText(h: HabitEntity, s: HabitsUi): String {
    val cat = h.categoryId?.let { s.categories[it] }?.let { "${it.icon} ${categoryName(it)}" }
    val week = HabitEvaluator.effectivePeriod(h) == HabitPeriod.WEEK
    val per = stringResource(if (week) R.string.habit_per_week else R.string.habit_per_day)
    val f = LocalFormatting.current.money
    return when (h.ruleType) {
        HabitRuleType.NO_SPEND_CATEGORY -> stringResource(R.string.habit_rule_no_category_text, cat ?: "?", per)
        HabitRuleType.MAX_PER_PERIOD -> {
            val limit = s.base?.let { f.format(Money(h.targetMinor ?: 0, it)) }.orEmpty()
            if (cat != null) stringResource(R.string.habit_rule_max_category_text, limit, cat, per) else stringResource(R.string.habit_rule_max_text, limit, per)
        }
        HabitRuleType.NO_SPEND_DAY -> stringResource(R.string.habit_rule_no_spend_day_text)
        HabitRuleType.LOG_EVERY_DAY -> stringResource(R.string.habit_rule_log_text)
        HabitRuleType.MANUAL -> stringResource(R.string.habit_rule_manual_text, per)
    }
}

@Composable
private fun statusText(p: HabitProgress, s: HabitsUi): String {
    val f = LocalFormatting.current.money
    val week = HabitEvaluator.effectivePeriod(p.habit) == HabitPeriod.WEEK
    return when (p.current.state) {
        HabitState.MET -> stringResource(if (week) R.string.habit_met_week else R.string.habit_met_today)
        HabitState.MISSED -> stringResource(if (week) R.string.habit_missed_week else R.string.habit_missed_today)
        HabitState.SKIPPED -> stringResource(R.string.habit_skipped)
        HabitState.NONE -> ""
        HabitState.PENDING -> when (p.habit.ruleType) {
            HabitRuleType.MAX_PER_PERIOD -> s.base?.let {
                stringResource(R.string.habit_spent_so_far, f.format(Money(p.currentSpentMinor, it)), f.format(Money(p.habit.targetMinor ?: 0, it)))
            }.orEmpty()
            HabitRuleType.LOG_EVERY_DAY -> stringResource(R.string.habit_not_logged_yet)
            HabitRuleType.MANUAL -> stringResource(R.string.habit_check_in)
            else -> stringResource(R.string.habit_on_track)
        }
    }
}

// ---------------- Editor ----------------

data class HabitForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val nameError: Boolean = false,
    val rule: HabitRuleType = HabitRuleType.NO_SPEND_DAY,
    val period: HabitPeriod = HabitPeriod.DAY,
    val categoryId: Long? = null,
    val categoryError: Boolean = false,
    val targetText: String = "",
    val targetError: Boolean = false,
    val createdAt: Long = 0,
    val base: CurrencyCode? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val done: Boolean = false,
)

@HiltViewModel
class HabitEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: HabitRepository,
    private val categories: CategoryRepository,
    private val prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
) : ViewModel() {
    private val id = handle.toRoute<HabitEditRoute>().id
    private val _state = MutableStateFlow(HabitForm())
    val state: StateFlow<HabitForm> = _state

    init {
        viewModelScope.launch {
            val base = prefs.prefs.first().baseCurrency
            val cats = categories.observeAll(includeArchived = false).first().filter { it.type == CategoryType.EXPENSE }
            val tree = cats.filter { it.parentId == null }.sortedBy { it.sortOrder }.flatMap { c -> listOf(c) + cats.filter { it.parentId == c.id }.sortedBy { it.sortOrder } }
            val h = if (id != 0L) repo.get(id) else null
            _state.value = HabitForm(
                loaded = true, id = h?.id ?: 0, name = h?.name.orEmpty(), rule = h?.ruleType ?: HabitRuleType.NO_SPEND_DAY,
                period = h?.period ?: HabitPeriod.DAY, categoryId = h?.categoryId,
                targetText = h?.targetMinor?.let { t -> base?.let { Money(t, it).toMajor().stripTrailingZeros().toPlainString() } }.orEmpty(),
                createdAt = h?.createdAt ?: 0, base = base, categories = tree,
            )
        }
    }

    fun update(f: (HabitForm) -> HabitForm) = _state.update { f(it).copy(nameError = false, categoryError = false, targetError = false) }

    /** Set on the first valid Save, so a double tap can't save twice. */
    private var saving = false

    fun save(decimal: Char) {
        val s = _state.value
        val base = s.base ?: return
        val target = if (s.rule == HabitRuleType.MAX_PER_PERIOD)
            (AmountParser.parse(s.targetText, base, decimal) as? AmountParser.Result.Ok)?.money?.minor?.takeIf { it > 0 } else null
        val categoryMissing = s.rule == HabitRuleType.NO_SPEND_CATEGORY && s.categoryId == null
        val targetMissing = s.rule == HabitRuleType.MAX_PER_PERIOD && target == null
        if (s.name.isBlank() || categoryMissing || targetMissing) {
            _state.update { it.copy(nameError = s.name.isBlank(), categoryError = categoryMissing, targetError = targetMissing) }
            return
        }
        val usesCategory = s.rule == HabitRuleType.NO_SPEND_CATEGORY || s.rule == HabitRuleType.MAX_PER_PERIOD
        if (saving) return
        saving = true
        viewModelScope.launch {
            repo.save(
                HabitEntity(
                    id = s.id, name = s.name.trim(), ruleType = s.rule, targetMinor = target,
                    currency = target?.let { base.code }, categoryId = if (usesCategory) s.categoryId else null,
                    period = if (HabitEvaluator.dailyOnly(s.rule)) HabitPeriod.DAY else s.period,
                    evaluation = if (s.rule == HabitRuleType.MANUAL) HabitEvaluation.MANUAL else HabitEvaluation.AUTO,
                    createdAt = s.createdAt,
                )
            )
            toasts.saved(R.string.toast_habit_saved, s.name.trim())
            _state.update { it.copy(done = true) }
        }
    }

    fun delete() = viewModelScope.launch {
        if (id != 0L) repo.delete(id)
        toasts.deleted(R.string.toast_habit_deleted, _state.value.name)
        _state.update { it.copy(done = true) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitEditScreen(onBack: () -> Unit, vm: HabitEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val decimal = LocalFormatting.current.exact.decimalSeparator
    LaunchedEffect(s.done) { if (s.done) onBack() }
    var dialog by remember { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (s.id == 0L) R.string.habit_new else R.string.habit_edit)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    if (s.id != 0L) TextButton(onClick = { dialog = "delete" }) { Text(stringResource(R.string.action_delete)) }
                    TextButton(onClick = { vm.save(decimal) }, enabled = s.loaded, modifier = Modifier.testTag("save_habit")) { Text(stringResource(R.string.action_save)) }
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
            OutlinedTextField(
                value = s.name,
                onValueChange = { v -> vm.update { it.copy(name = v) } },
                label = { Text(stringResource(R.string.habit_name)) },
                placeholder = { Text(stringResource(R.string.habit_name_hint)) },
                isError = s.nameError,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("habit_name"),
            )
            SectionHeader(stringResource(R.string.habit_rule))
            HabitRuleType.entries.forEach { r ->
                FilterChip(
                    selected = s.rule == r,
                    onClick = { vm.update { it.copy(rule = r) } },
                    label = { Text(stringResource(r.labelRes())) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!HabitEvaluator.dailyOnly(s.rule)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    HabitPeriod.entries.forEachIndexed { i, p ->
                        SegmentedButton(
                            selected = s.period == p,
                            onClick = { vm.update { it.copy(period = p) } },
                            shape = SegmentedButtonDefaults.itemShape(i, HabitPeriod.entries.size),
                        ) { Text(stringResource(if (p == HabitPeriod.DAY) R.string.habit_daily else R.string.habit_weekly)) }
                    }
                }
            }
            if (s.rule == HabitRuleType.NO_SPEND_CATEGORY || s.rule == HabitRuleType.MAX_PER_PERIOD) {
                val cat = s.categories.firstOrNull { it.id == s.categoryId }
                ValueRow(
                    stringResource(R.string.field_category),
                    cat?.let { "${it.icon} ${categoryName(it)}" }
                        ?: stringResource(if (s.rule == HabitRuleType.MAX_PER_PERIOD) R.string.habit_all_spending else R.string.tx_error_category),
                    { dialog = "category" },
                )
                if (s.categoryError) Text(stringResource(R.string.tx_error_category), color = MaterialTheme.colorScheme.error)
            }
            if (s.rule == HabitRuleType.MAX_PER_PERIOD) {
                OutlinedTextField(
                    value = s.targetText,
                    onValueChange = { v -> vm.update { it.copy(targetText = v) } },
                    label = { Text(stringResource(R.string.habit_limit, base.code)) },
                    isError = s.targetError,
                    supportingText = { if (s.targetError) Text(stringResource(R.string.tx_error_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(stringResource(R.string.habit_auto_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    when (dialog) {
        "category" -> OptionDialog(
            stringResource(R.string.field_category),
            (if (s.rule == HabitRuleType.MAX_PER_PERIOD) listOf<CategoryEntity?>(null) else emptyList()) + s.categories,
            s.categories.firstOrNull { it.id == s.categoryId },
            { c -> c?.let { (if (it.parentId != null) "    " else "") + "${it.icon} ${categoryName(it)}" } ?: stringResource(R.string.habit_all_spending) },
            { c -> vm.update { it.copy(categoryId = c?.id) } },
            { dialog = null },
        )
        "delete" -> AskDialog(
            onDismissRequest = { dialog = null },
            emoji = "🗑️", danger = true,
            title = { Text(stringResource(R.string.habit_delete_title)) },
            confirmButton = { AskConfirm(onClick = { dialog = null; vm.delete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { AskDismiss(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

fun HabitRuleType.labelRes() = when (this) {
    HabitRuleType.NO_SPEND_DAY -> R.string.habit_rule_no_spend_day
    HabitRuleType.NO_SPEND_CATEGORY -> R.string.habit_rule_no_category
    HabitRuleType.MAX_PER_PERIOD -> R.string.habit_rule_max
    HabitRuleType.LOG_EVERY_DAY -> R.string.habit_rule_log
    HabitRuleType.MANUAL -> R.string.habit_rule_manual
}
