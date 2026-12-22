package com.androidwalesir.accuratemoneytracker.ui.feature.goals

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.GoalRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.GoalRepository
import com.androidwalesir.accuratemoneytracker.domain.GoalMath
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.DatePickDialog
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.dateLabel
import com.androidwalesir.accuratemoneytracker.ui.theme.PickerColors
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GoalView(val row: GoalRow, val plan: GoalMath.Plan) {
    val goal get() = row.goal
    val currency get() = CurrencyCode(row.goal.currency)
}

data class GoalsUi(val loading: Boolean = true, val goals: List<GoalView> = emptyList(), val base: CurrencyCode? = null)

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val repo: GoalRepository,
    prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
    private val clock: Clock,
) : ViewModel() {
    val state: StateFlow<GoalsUi> = combine(repo.observeGoals(), prefs.prefs) { rows, p ->
        val today = LocalDate.now(clock)
        GoalsUi(false, rows.map { r -> GoalView(r, GoalMath.plan(r.goal.targetMinor, r.savedMinor, r.goal.deadline?.let(DayKey::toDate), today, unitOf(CurrencyCode(r.goal.currency)))) }, p.baseCurrency)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsUi())

    fun save(g: GoalEntity) = viewModelScope.launch {
        repo.save(g)
        toasts.saved(R.string.toast_goal_saved, g.name)
    }

    /** [minor] > 0 puts money aside, < 0 takes some out. */
    fun deposit(v: GoalView, minor: Long) = viewModelScope.launch {
        val undo = repo.deposit(v.goal.id, minor)
        val reached = minor > 0 && !v.plan.done && v.row.savedMinor + minor >= v.goal.targetMinor
        toasts.show(
            ToastKind.SAVED, if (reached) R.string.toast_goal_reached else if (minor > 0) R.string.toast_goal_added else R.string.toast_goal_taken,
            money = Money(kotlin.math.abs(minor), v.currency), detail = "${v.goal.icon} ${v.goal.name}", onUndo = undo,
        )
    }

    fun delete(g: GoalEntity) = viewModelScope.launch {
        val undo = repo.delete(g.id) ?: return@launch
        toasts.show(ToastKind.DELETED, R.string.toast_goal_deleted, detail = "${g.icon} ${g.name}", onUndo = undo)
    }
}

/** Minor units in one whole unit of [c]: 100 for rupees, 1 for yen. */
private fun unitOf(c: CurrencyCode): Long = (1..c.minorUnits.coerceAtLeast(0)).fold(1L) { a, _ -> a * 10 }

private val ICONS = listOf("🎯", "📱", "💻", "🏍️", "🚗", "✈️", "🏠", "💍", "🎓", "🎁", "🩺", "🐷")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(onBack: () -> Unit, vm: GoalsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }   // 0 = new
    var money by rememberSaveable { mutableStateOf<Pair<Long, Boolean>?>(null) }   // goal id, taking out
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.goals_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
        floatingActionButton = {
            if (s.base != null) ExtendedFloatingActionButton(
                onClick = { editing = 0 }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(stringResource(R.string.goal_new)) },
                modifier = Modifier.testTag("goal_new"),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!s.loading && s.goals.isEmpty()) item {
                Column(Modifier.widthIn(max = 720.dp).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🐷", fontSize = 56.sp)
                    Spacer(Modifier.size(12.dp))
                    Text(stringResource(R.string.goals_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(s.goals, key = { it.goal.id }) { v ->
                GoalCard(v, onEdit = { editing = v.goal.id }, onAdd = { money = v.goal.id to false }, onTake = { money = v.goal.id to true })
            }
            if (s.goals.isNotEmpty()) item {
                Text(
                    stringResource(R.string.goal_note), Modifier.widthIn(max = 720.dp).padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { Box(Modifier.heightIn(min = 88.dp)) }
        }
    }
    editing?.let { id ->
        val base = s.base ?: return@let
        GoalSheet(s.goals.firstOrNull { it.goal.id == id }?.goal, base, onSave = { vm.save(it); editing = null }, onDelete = { vm.delete(it); editing = null }, onClose = { editing = null })
    }
    money?.let { (id, out) ->
        val v = s.goals.firstOrNull { it.goal.id == id } ?: return@let
        MoneyDialog(v, out, onDone = { minor -> vm.deposit(v, if (out) -minor else minor); money = null }, onClose = { money = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalCard(v: GoalView, onEdit: () -> Unit, onAdd: () -> Unit, onTake: () -> Unit) {
    val f = LocalFormatting.current.money
    val p = v.plan
    AppCard(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clickable(onClick = onEdit).testTag("goal_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Ring(p.fraction, v.goal.icon, PickerColors.getOrNull(PickerColors.indexOf(v.goal.color))?.let { androidx.compose.ui.graphics.Color(it) } ?: MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(v.goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(R.string.goal_of, f.format(Money(p.savedMinor.coerceAtLeast(0), v.currency)), f.format(Money(p.targetMinor, v.currency))),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("goal_saved"),
                    )
                    Text(statusText(v), style = MaterialTheme.typography.bodySmall, color = if (p.late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${(p.fraction * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onAdd, modifier = Modifier.testTag("goal_add")) { Text("➕ " + stringResource(R.string.goal_add)) }
                if (p.savedMinor > 0) TextButton(onClick = onTake, modifier = Modifier.testTag("goal_take")) { Text(stringResource(R.string.goal_take)) }
            }
        }
    }
}

@Composable
private fun statusText(v: GoalView): String {
    val f = LocalFormatting.current.money
    val p = v.plan
    val left = f.format(Money(p.leftMinor, v.currency))
    return when {
        p.done -> stringResource(R.string.goal_reached)
        p.late -> stringResource(R.string.goal_late, left)
        p.perMonthMinor != null -> stringResource(
            R.string.goal_per_month, f.format(Money(p.perMonthMinor, v.currency)),
            DateTimeFormatter.ofPattern("MMM yyyy", LocalFormatting.current.locale).format(DayKey.toDate(v.goal.deadline!!)),
        )
        else -> stringResource(R.string.goal_left, left)
    }
}

/** The progress ring with the goal's emoji in the middle. */
@Composable
private fun Ring(fraction: Float, icon: String, color: androidx.compose.ui.graphics.Color) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 7.dp.toPx()
            val inset = w / 2
            val sz = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            if (fraction > 0f) drawArc(color, -90f, 360f * fraction, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(icon, fontSize = 24.sp)
    }
}

/** New goal (goal == null) or changes to one. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GoalSheet(goal: GoalEntity?, base: CurrencyCode, onSave: (GoalEntity) -> Unit, onDelete: (GoalEntity) -> Unit, onClose: () -> Unit) {
    val currency = goal?.currency?.let(::CurrencyCode) ?: base
    val exact = LocalFormatting.current.exact
    var name by rememberSaveable { mutableStateOf(goal?.name ?: "") }
    var icon by rememberSaveable { mutableStateOf(goal?.icon ?: ICONS.first()) }
    var target by rememberSaveable { mutableStateOf(goal?.let { exact.formatPlain(Money(it.targetMinor, currency)) } ?: "") }
    var deadline by rememberSaveable { mutableStateOf(goal?.deadline) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val parsed = AmountParser.parse(target, currency, exact.decimalSeparator)
    val amount = (parsed as? AmountParser.Result.Ok)?.money?.minor?.takeIf { it > 0 }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = state, containerColor = sheetColor()) {
        Column(
            Modifier.semantics { testTagsAsResourceId = true }.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding().testTag("goal_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(if (goal == null) R.string.goal_new else R.string.goal_edit), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ICONS.forEach { e -> FilterChip(icon == e, { icon = e }, { Text(e, fontSize = 20.sp) }) }
            }
            OutlinedTextField(
                name, { name = it.take(40) }, label = { Text(stringResource(R.string.goal_name)) }, singleLine = true,
                isError = tried && name.isBlank(), supportingText = if (tried && name.isBlank()) ({ Text(stringResource(R.string.goal_name_needed)) }) else null,
                modifier = Modifier.fillMaxWidth().testTag("goal_name"),
            )
            OutlinedTextField(
                target, { target = it }, label = { Text(stringResource(R.string.goal_target)) }, singleLine = true,
                suffix = { Text(currency.code) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = tried && amount == null, supportingText = if (tried && amount == null) ({ Text(stringResource(R.string.goal_target_needed)) }) else null,
                modifier = Modifier.fillMaxWidth().testTag("goal_target"),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.goal_by), style = MaterialTheme.typography.titleSmall)
                    Text(deadline?.let { dateLabel(DayKey.toDate(it)) } ?: stringResource(R.string.goal_no_date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.testTag("goal_date")) { Text("📅 " + stringResource(R.string.goal_pick_date)) }
            }
            Button(
                onClick = {
                    tried = true
                    if (name.isNotBlank() && amount != null) onSave(
                        (goal ?: GoalEntity(name = "", icon = icon, color = PickerColors[(name.lowercase().hashCode() and 0x7fffffff) % PickerColors.size], targetMinor = 0, currency = currency.code, createdAt = 0))
                            .copy(name = name.trim(), icon = icon, targetMinor = amount, deadline = deadline),
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("goal_save"),
            ) { Text(stringResource(R.string.goal_save)) }
            if (goal != null) TextButton(onClick = { asking = true }, modifier = Modifier.fillMaxWidth().testTag("goal_delete")) {
                Text(stringResource(R.string.goal_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (picking) DatePickDialog(
        deadline?.let(DayKey::toDate) ?: LocalDate.now().plusMonths(6), onPick = { deadline = DayKey.of(it) }, onDismiss = { picking = false },
        onClear = { deadline = null; picking = false },
    )
    if (asking && goal != null) AskDialog(
        onDismissRequest = { asking = false }, emoji = "🗑️", danger = true,
        title = { Text(stringResource(R.string.goal_delete_ask, goal.name)) },
        text = { Text(stringResource(R.string.goal_delete_text)) },
        dismissButton = { AskDismiss({ asking = false }) { Text(stringResource(R.string.action_cancel)) } },
        confirmButton = { AskConfirm({ asking = false; onDelete(goal) }, Modifier.testTag("goal_delete_confirm")) { Text(stringResource(R.string.goal_delete)) } },
    )
}

/** Putting money aside, or taking some out ([out]); never more than what's there. */
@Composable
private fun MoneyDialog(v: GoalView, out: Boolean, onDone: (Long) -> Unit, onClose: () -> Unit) {
    val exact = LocalFormatting.current.exact
    var text by rememberSaveable { mutableStateOf(if (!out && v.plan.perMonthMinor != null) exact.formatPlain(Money(v.plan.perMonthMinor, v.currency)) else "") }
    val minor = (AmountParser.parse(text, v.currency, exact.decimalSeparator) as? AmountParser.Result.Ok)?.money?.minor?.takeIf { it > 0 && (!out || it <= v.row.savedMinor) }
    AskDialog(
        onDismissRequest = onClose, emoji = if (out) "💸" else v.goal.icon,
        title = { Text(stringResource(if (out) R.string.goal_take else R.string.goal_add)) },
        text = {
            OutlinedTextField(
                text, { text = it }, label = { Text(stringResource(R.string.goal_amount)) }, singleLine = true,
                suffix = { Text(v.currency.code) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("goal_amount"),
            )
        },
        dismissButton = { AskDismiss(onClose) { Text(stringResource(R.string.action_cancel)) } },
        confirmButton = { AskConfirm({ minor?.let(onDone) }, Modifier.testTag("goal_amount_done"), enabled = minor != null) { Text(stringResource(if (out) R.string.goal_take else R.string.goal_add)) } },
    )
}
