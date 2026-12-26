package com.androidwalesir.accuratemoneytracker.ui.feature.lending

import com.androidwalesir.accuratemoneytracker.ui.components.AddButton
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.theme.solidCard
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.loanRemindLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.LoanReminderDialog
import com.androidwalesir.accuratemoneytracker.data.prefs.LOAN_DAYS
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyStatTile
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.draw.clip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.androidwalesir.accuratemoneytracker.data.db.dao.LoanRow
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.PersonEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.domain.LoanMath
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.CurrencyPickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.DatePickDialog
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionItem
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.mediumDate
import com.androidwalesir.accuratemoneytracker.ui.navigation.LoanDetailRoute
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

// ---------------- Overview ----------------

data class LendingUi(
    val loading: Boolean = true,
    val totals: Map<String, Pair<Long, Long>> = emptyMap(),
    val open: List<LoanMath.Open> = emptyList(),
    /** By person. */
    val settled: List<Pair<String, List<LoanRow>>> = emptyList(),
    val showSettled: Boolean = false,
    val accounts: List<AccountEntity> = emptyList(),
    val loanDays: Int = LOAN_DAYS,
)

@HiltViewModel
class LendingViewModel @Inject constructor(
    private val repo: LendRepository,
    accounts: AccountRepository,
    private val prefs: UserPrefsRepository,
    private val scheduler: WorkScheduler,
    private val toasts: ToastCenter,
) : ViewModel() {
    val state: StateFlow<LendingUi> = combine(repo.observeLoans(), accounts.observeActive(), prefs.prefs) { loans, accs, p ->
        LendingUi(false, LoanMath.totals(loans), LoanMath.open(loans), LoanMath.settled(loans), p.showSettled, accs, p.loanDays)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LendingUi())

    init {
        viewModelScope.launch { repo.syncAll() }
    }

    fun setShowSettled(on: Boolean) = viewModelScope.launch { prefs.setShowSettled(on) }

    fun setLoanDays(days: Int) = viewModelScope.launch { prefs.setLoanDays(days) }

    /** Off the list, with Undo. */
    fun remove(rows: List<LoanRow>) = viewModelScope.launch {
        val ids = rows.map { it.loan.id }
        repo.setRemoved(ids, true)
        toasts.show(ToastKind.DELETED, R.string.toast_loan_removed, detail = rows.first().personName, onUndo = { repo.setRemoved(ids, false) })
    }

    fun settle(open: LoanMath.Open, amount: Money, accountId: Long, date: LocalDate) = viewModelScope.launch {
        val parts = LoanMath.allocate(open, amount.minor) ?: return@launch
        val undo = repo.settleAll(parts, amount.currency, accountId, date)
        scheduler.refreshWidgets()
        toasts.show(ToastKind.SAVED, R.string.toast_payment_saved, amount, detail = open.name, onUndo = { undo(); scheduler.refreshWidgets() })
    }
}

/** For the corner of the Lending card under More: how many people something is open with, and whether it's late. */
@HiltViewModel
class LendingBadgeViewModel @Inject constructor(repo: LendRepository) : ViewModel() {
    data class Badge(val people: Int = 0, val overdue: Boolean = false)

    val badge: StateFlow<Badge> = repo.observeLoans().map { loans ->
        val open = LoanMath.open(loans)
        Badge(open.map { it.personId }.distinct().size, open.any { it.overdue(DayKey.of(LocalDate.now())) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Badge())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LendingScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, onAdd: () -> Unit, onAsk: (AskFor) -> Unit, vm: LendingViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var settling by remember { mutableStateOf<LoanMath.Open?>(null) }
    var reminders by rememberSaveable { mutableStateOf(false) }
    if (reminders) LoanReminderDialog(s.loanDays, { vm.setLoanDays(it) }) { reminders = false }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lending_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
        floatingActionButton = {
            AddButton(stringResource(R.string.loan_new), onAdd, Modifier.testTag("loan_add"))
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            if (!s.loading && s.open.isEmpty()) item {
                EmptyState(if (s.settled.isEmpty()) "🤝" else "🎉", stringResource(if (s.settled.isEmpty()) R.string.lending_empty else R.string.lending_all_settled))
            }
            items(s.totals.entries.toList(), key = { "t${it.key}" }) { (code, t) ->
                val c = CurrencyCode(code)
                Row(width.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoneyStatTile("📥", stringResource(R.string.lending_tile_in), Money(t.first, c), incomeColor(), Modifier.weight(1f))
                    MoneyStatTile("📤", stringResource(R.string.lending_tile_out), Money(t.second, c), expenseColor(), Modifier.weight(1f))
                }
            }
            if (s.open.isNotEmpty()) item(key = "people") {
                val n = s.open.map { it.personId }.distinct().size
                SectionHeader(pluralStringResource(R.plurals.lending_people_count, n, n), width)
            }
            items(s.open, key = { "o${it.personId}${it.currency}" }) { o ->
                PersonCard(o, onOpen, onSettle = { settling = o }, onAsk = onAsk, modifier = width.padding(horizontal = 16.dp, vertical = 4.dp).animateItem())
            }
            // How the user learns that nobody is forgotten, and where to change it.
            if (s.open.isNotEmpty()) item(key = "remind") {
                TextButton(onClick = { reminders = true }, modifier = Modifier.padding(top = 4.dp).testTag("lending_remind")) { Text("🔔 " + stringResource(R.string.loan_remind_me, loanRemindLabel(s.loanDays))) }
            }
            if (s.settled.isNotEmpty()) item(key = "toggle") {
                TextButton(onClick = { vm.setShowSettled(!s.showSettled) }, modifier = Modifier.padding(top = 8.dp).testTag("lending_show_settled")) {
                    Text(if (s.showSettled) stringResource(R.string.lending_hide_settled) else s.settled.sumOf { it.second.size }.let { n -> pluralStringResource(R.plurals.lending_show_settled, n, n) })
                }
            }
            if (s.showSettled && s.settled.isNotEmpty()) {
                item(key = "hint") { Text(stringResource(R.string.lending_swipe_hint), width.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(s.settled, key = { (_, l) -> "s${l.first().loan.personId}" }) { (name, loans) ->
                    SettledCard(name, loans, onOpen, vm::remove, width.padding(horizontal = 16.dp, vertical = 4.dp).animateItem())
                }
            }
            item { Box(Modifier.heightIn(min = 88.dp)) }
        }
    }
    settling?.let { o ->
        val c = CurrencyCode(o.currency)
        SettleDialog(Money(kotlin.math.abs(o.net), c), o.name, s.accounts.filter { it.currency == o.currency }, fixed = o.mixed, { m, acc, d -> vm.settle(o, m, acc, d) }, { settling = null })
    }
}

/** The person's initial on a colour of their own, the same everywhere. */
@Composable
private fun PersonAvatar(name: String) {
    val hue = (name.lowercase().hashCode() and 0x7fffffff) % 360
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.hsl(hue.toFloat(), 0.45f, 0.42f)), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** One person in two lines, with "Settle up" in view. A tap opens what it is made of. */
@Composable
private fun PersonCard(o: LoanMath.Open, onOpen: (Long) -> Unit, onSettle: () -> Unit, onAsk: (AskFor) -> Unit, modifier: Modifier) {
    val f = LocalFormatting.current.money
    val c = CurrencyCode(o.currency)
    val owed = o.net > 0
    var expanded by rememberSaveable { mutableStateOf(false) }
    val late = o.overdue(DayKey.of(LocalToday.current))
    AppCard(modifier.testTag("person_card")) {
        Column(Modifier.animateContentSize()) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.loan_details)) { expanded = !expanded }.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PersonAvatar(o.name)
                Column(Modifier.weight(1f)) {
                    Text(o.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        f.format(Money(kotlin.math.abs(o.net), c)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        color = if (o.net == 0L) MaterialTheme.colorScheme.onSurface else if (owed) incomeColor() else expenseColor(), maxLines = 1,
                    )
                    Text(
                        if (late) stringResource(R.string.lending_late)
                        else stringResource(if (o.net == 0L) R.string.lending_even else if (owed) R.string.lending_owes_label else R.string.lending_you_owe_label) +
                            " · " + (o.loans.singleOrNull()?.loan?.note ?: pluralStringResource(R.plurals.lending_loans_count, o.loans.size, o.loans.size)),
                        style = MaterialTheme.typography.bodySmall, color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!owed) FilledTonalButton(onClick = onSettle, contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.testTag("person_settle")) { Text(stringResource(R.string.loan_settle_up)) }
                Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (owed) Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSettle, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).testTag("person_settle")) { Text(stringResource(R.string.loan_settle_up), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                AskButton(o.asking(), Modifier.weight(1f), onAsk)
            }
            if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                o.loans.forEach { row -> LoanLine(row, showSign = o.mixed) { onOpen(row.loan.id) } }
            }
        }
    }
}

/** Everything settled with one person; a tap opens the single loans. Swiping takes one, or all of them, off the list. */
@Composable
private fun SettledCard(name: String, loans: List<LoanRow>, onOpen: (Long) -> Unit, onRemove: (List<LoanRow>) -> Unit, modifier: Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val f = LocalFormatting.current.money
    val sums = loans.groupBy { it.loan.currency }.map { (code, l) -> f.format(Money(l.sumOf { it.loan.amountMinor }, CurrencyCode(code))) }.joinToString(" + ")
    AppCard(modifier.testTag("settled_card")) {
        Column(Modifier.animateContentSize()) {
            SwipeToRemove(onRemove = { onRemove(loans) }, Modifier.testTag("settled_person")) {
                Row(
                    Modifier.fillMaxWidth().background(solidCard()).clickable(onClickLabel = stringResource(R.string.loan_details)) { expanded = !expanded }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PersonAvatar(name)
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("✅ " + pluralStringResource(R.plurals.lending_settled_count, loans.size, loans.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(sums, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (expanded) loans.forEach { row ->
                androidx.compose.runtime.key(row.loan.id) {
                    SwipeToRemove(onRemove = { onRemove(listOf(row)) }, Modifier.testTag("loan_settled_row")) { SettledLine(row) { onOpen(row.loan.id) } }
                }
            }
        }
    }
}

/** Swipe either way; the same as an action for screen readers. The row comes back in place after Undo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToRemove(onRemove: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.action_delete)
    SwipeToDismissBox(
        state = state,
        onDismiss = { if (it != SwipeToDismissBoxValue.Settled) { onRemove(); scope.launch { state.snapTo(SwipeToDismissBoxValue.Settled) } } },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
        modifier = modifier.semantics { customActions = listOf(CustomAccessibilityAction(label) { onRemove(); true }) },
    ) { content() }
}

/** What one loan was for and when; opens its details. */
@Composable
private fun LoanLine(row: LoanRow, showSign: Boolean, onClick: () -> Unit) {
    val f = LocalFormatting.current.money
    val c = CurrencyCode(row.loan.currency)
    val lent = row.loan.direction == LendDirection.LENT
    val due = row.loan.dueDate?.let { DayKey.toDate(it) }
    val late = due != null && due.isBefore(LocalToday.current)
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClickLabel = stringResource(R.string.loan_details), onClick = onClick).padding(vertical = 8.dp).testTag("loan_row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(row.loan.note ?: stringResource(if (lent) R.string.loan_i_lent else R.string.loan_i_borrowed), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    late -> stringResource(R.string.loan_overdue, mediumDate(due))
                    due != null -> stringResource(R.string.loan_due, mediumDate(due))
                    else -> stringResource(R.string.loan_since, mediumDate(DayKey.toDate(row.loan.localDate)))
                },
                style = MaterialTheme.typography.bodySmall, color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            val left = LoanMath.outstanding(row)
            Text((if (!showSign) "" else if (lent) "+" else "−") + f.format(Money(left, c)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (left != row.loan.amountMinor) Text(stringResource(R.string.loan_of, f.format(Money(row.loan.amountMinor, c))), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Paid back in full: with the amount it was about, not a zero. */
@Composable
private fun SettledLine(row: LoanRow, onClick: () -> Unit) {
    val lent = row.loan.direction == LendDirection.LENT
    val direction = stringResource(if (lent) R.string.loan_i_lent else R.string.loan_i_borrowed)
    Row(
        Modifier.fillMaxWidth().background(solidCard()).clickable(onClickLabel = stringResource(R.string.loan_details), onClick = onClick).padding(start = 64.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(row.loan.note ?: direction, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(direction.takeIf { row.loan.note != null }, mediumDate(DayKey.toDate(row.loan.localDate))).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(LocalFormatting.current.money.format(Money(row.loan.amountMinor, CurrencyCode(row.loan.currency))), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Opens the sheet with a ready message; nothing is sent by itself. */
@Composable
private fun AskButton(ask: AskFor, modifier: Modifier, onAsk: (AskFor) -> Unit) =
    FilledTonalButton(onClick = { onAsk(ask) }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = modifier.testTag("loan_ask")) { Text("💬 " + stringResource(R.string.loan_ask_button), maxLines = 1, overflow = TextOverflow.Ellipsis) }

private fun LoanMath.Open.asking(): AskFor {
    val lent = loans.filter { it.loan.direction == LendDirection.LENT }
    return AskFor(name, net, currency, lent.mapNotNull { it.loan.note }.distinct().take(3).joinToString(", ").ifEmpty { null }, lent.singleOrNull()?.loan?.localDate)
}

// ---------------- New loan ----------------

data class LoanForm(
    val loaded: Boolean = false,
    val person: String = "",
    val personError: Boolean = false,
    val direction: LendDirection = LendDirection.LENT,
    val currency: CurrencyCode? = null,
    val amountText: String = "",
    val amountError: Boolean = false,
    val date: LocalDate = LocalDate.now(),
    val due: LocalDate? = null,
    val note: String = "",
    val record: Boolean = true,
    val accountId: Long? = null,
    val accountError: Boolean = false,
    val people: List<PersonEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val savedId: Long? = null,
) {
    val accountsInCurrency get() = accounts.filter { it.currency == currency?.code }
}

@HiltViewModel
class LoanEditViewModel @Inject constructor(
    private val repo: LendRepository,
    private val accounts: AccountRepository,
    private val prefs: UserPrefsRepository,
    private val scheduler: WorkScheduler,
    private val toasts: ToastCenter,
) : ViewModel() {
    private val _state = MutableStateFlow(LoanForm())
    val state: StateFlow<LoanForm> = _state

    init {
        viewModelScope.launch {
            val p = prefs.prefs.first()
            val accs = accounts.observeActive().first()
            val currency = p.baseCurrency
            _state.value = LoanForm(
                loaded = true, currency = currency, people = repo.observePeople().first(), accounts = accs,
                accountId = (p.lastUsedAccountId?.let { id -> accs.firstOrNull { it.id == id } } ?: accs.firstOrNull())
                    ?.takeIf { it.currency == currency?.code }?.id
                    ?: accs.firstOrNull { it.currency == currency?.code }?.id,
            )
        }
    }

    fun update(f: (LoanForm) -> LoanForm) = _state.update { f(it).copy(personError = false, amountError = false, accountError = false) }

    fun setCurrency(c: CurrencyCode) = update { s ->
        s.copy(currency = c, accountId = s.accounts.firstOrNull { it.currency == c.code }?.id)
    }

    /** Set on the first valid Save, so a double tap can't save twice. */
    private var saving = false

    fun save(decimal: Char) {
        val s = _state.value
        val c = s.currency ?: return
        val amount = (AmountParser.parse(s.amountText, c, decimal) as? AmountParser.Result.Ok)?.money?.takeIf { it.minor > 0 }
        val account = if (s.record) s.accountId?.takeIf { id -> s.accountsInCurrency.any { it.id == id } } else null
        if (s.person.isBlank() || amount == null || (s.record && account == null)) {
            _state.update { it.copy(personError = s.person.isBlank(), amountError = amount == null, accountError = s.record && account == null) }
            return
        }
        if (saving) return
        saving = true
        viewModelScope.launch {
            val id = repo.createLoan(s.person, s.direction, amount, s.date, s.due, s.note, account)
            scheduler.refreshWidgets()
            toasts.show(ToastKind.SAVED, R.string.toast_loan_saved, amount, detail = s.person.trim())
            _state.update { it.copy(savedId = id) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LoanEditScreen(onBack: () -> Unit, onSaved: (Long) -> Unit, vm: LoanEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val decimal = LocalFormatting.current.exact.decimalSeparator
    LaunchedEffect(s.savedId) { s.savedId?.let(onSaved) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.loan_new)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = { TextButton(onClick = { vm.save(decimal) }, enabled = s.loaded, modifier = Modifier.testTag("save_loan")) { Text(stringResource(R.string.action_save)) } },
            )
        },
    ) { padding ->
        if (!s.loaded) return@Scaffold
        val currency = s.currency ?: return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                LendDirection.entries.forEachIndexed { i, d ->
                    SegmentedButton(
                        selected = s.direction == d,
                        onClick = { vm.update { it.copy(direction = d) } },
                        shape = SegmentedButtonDefaults.itemShape(i, LendDirection.entries.size),
                    ) { Text(stringResource(if (d == LendDirection.LENT) R.string.loan_i_lent else R.string.loan_i_borrowed)) }
                }
            }
            OutlinedTextField(
                value = s.person,
                onValueChange = { v -> vm.update { it.copy(person = v) } },
                label = { Text(stringResource(R.string.loan_person)) },
                isError = s.personError,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("loan_person"),
            )
            val matches = s.people.filter { s.person.isBlank() || it.name.contains(s.person.trim(), ignoreCase = true) }
                .filterNot { it.name.equals(s.person.trim(), ignoreCase = true) }.take(6)
            if (matches.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                matches.forEach { p -> SuggestionChip(onClick = { vm.update { it.copy(person = p.name) } }, label = { Text(p.name) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = s.amountText,
                    onValueChange = { v -> vm.update { it.copy(amountText = v) } },
                    label = { Text(stringResource(R.string.loan_amount)) },
                    isError = s.amountError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("loan_amount"),
                )
                AssistChip(onClick = { dialog = "currency" }, label = { Text(currency.code) })
            }
            ValueRow(stringResource(R.string.loan_date), mediumDate(s.date), { dialog = "date" })
            ValueRow(stringResource(R.string.loan_due_date), s.due?.let { mediumDate(it) } ?: stringResource(R.string.date_none), { dialog = "due" })
            OutlinedTextField(
                value = s.note,
                onValueChange = { v -> vm.update { it.copy(note = v) } },
                label = { Text(stringResource(R.string.tx_note)) },
                modifier = Modifier.fillMaxWidth(),
            )
            ListItem(
                headlineContent = { Text(stringResource(if (s.direction == LendDirection.LENT) R.string.loan_record_out else R.string.loan_record_in)) },
                supportingContent = { Text(stringResource(R.string.loan_record_hint)) },
                trailingContent = { Switch(checked = s.record, onCheckedChange = null) },
                modifier = Modifier.toggleable(s.record, role = Role.Switch) { v -> vm.update { it.copy(record = v) } },
            )
            if (s.record) {
                val acc = s.accountsInCurrency.firstOrNull { it.id == s.accountId }
                ValueRow(
                    stringResource(R.string.field_account),
                    acc?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.loan_no_account, currency.code),
                    { dialog = "account" },
                    enabled = s.accountsInCurrency.isNotEmpty(),
                )
                if (s.accountError) Text(stringResource(R.string.loan_no_account, currency.code), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    when (dialog) {
        "currency" -> CurrencyPickerDialog(currency(s), s.accounts.map { CurrencyCode(it.currency) }, vm::setCurrency) { dialog = null }
        "date" -> DatePickDialog(s.date, { d -> vm.update { it.copy(date = d) } }, { dialog = null })
        "due" -> DatePickDialog(s.due ?: s.date.plusMonths(1), { d -> vm.update { it.copy(due = d) } }, { dialog = null }, onClear = { vm.update { it.copy(due = null) } })
        "account" -> OptionDialog(
            stringResource(R.string.field_account), s.accountsInCurrency, s.accountsInCurrency.firstOrNull { it.id == s.accountId },
            { a: AccountEntity -> "${a.icon} ${a.name}" }, { a -> vm.update { it.copy(accountId = a.id) } }, { dialog = null },
        )
    }
}

private fun currency(s: LoanForm) = s.currency

// ---------------- Detail ----------------

data class LoanDetailUi(
    val loading: Boolean = true,
    val row: LoanRow? = null,
    val payments: List<TransactionRow> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val base: CurrencyCode? = null,
)

@HiltViewModel
class LoanDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: LendRepository,
    accounts: AccountRepository,
    prefs: UserPrefsRepository,
    private val scheduler: WorkScheduler,
    private val toasts: ToastCenter,
) : ViewModel() {
    val id = handle.toRoute<LoanDetailRoute>().id

    val state: StateFlow<LoanDetailUi> = combine(
        repo.observeLoans(), repo.observePayments(id), accounts.observeActive(), prefs.prefs,
    ) { loans, payments, accs, p ->
        val row = loans.firstOrNull { it.loan.id == id }
        LoanDetailUi(false, row, payments, accs.filter { it.currency == row?.loan?.currency }, p.baseCurrency)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoanDetailUi())

    fun settle(amount: Money, accountId: Long, date: LocalDate) = viewModelScope.launch {
        val undo = repo.settleAll(listOf(id to amount.minor), amount.currency, accountId, date)
        toasts.show(ToastKind.SAVED, R.string.toast_payment_saved, amount, onUndo = { undo(); scheduler.refreshWidgets() })
        scheduler.refreshWidgets()
    }

    fun setDue(due: LocalDate?) = viewModelScope.launch {
        val l = state.value.row?.loan ?: return@launch
        repo.updateLoan(l.copy(dueDate = due?.let(DayKey::of)))
    }

    fun delete(done: () -> Unit) = viewModelScope.launch {
        repo.deleteLoan(id)
        toasts.deleted(R.string.toast_loan_deleted)
        scheduler.refreshWidgets()
        done()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(onBack: () -> Unit, onOpenTx: (Long) -> Unit, onAsk: (AskFor) -> Unit, vm: LoanDetailViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val f = LocalFormatting.current.money
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val row = s.row
    LaunchedEffect(s.loading, row) { if (!s.loading && row == null) onBack() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(row?.personName.orEmpty()) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = { if (row != null) TextButton(onClick = { dialog = "delete" }) { Text(stringResource(R.string.action_delete)) } },
            )
        },
    ) { padding ->
        if (row == null) return@Scaffold
        val c = CurrencyCode(row.loan.currency)
        val left = LoanMath.outstanding(row)
        val lent = row.loan.direction == LendDirection.LENT
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            item {
                AppCard(width.padding(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(if (lent) R.string.loan_lent_to else R.string.loan_borrowed_from, row.personName) +
                                " · " + mediumDate(DayKey.toDate(row.loan.localDate)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (left == 0L) stringResource(R.string.lending_settled)
                            else stringResource(if (lent) R.string.lending_they_owe else R.string.lending_you_owe_them, f.format(Money(left, c))),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        LinearProgressIndicator(
                            progress = { if (row.loan.amountMinor == 0L) 1f else (row.settledMinor.toFloat() / row.loan.amountMinor).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(stringResource(R.string.loan_paid_back, f.format(Money(row.settledMinor, c)), f.format(Money(row.loan.amountMinor, c))))
                        row.loan.note?.let { Text(it) }
                        if (left > 0) Button(
                            onClick = { dialog = "settle" },
                            modifier = Modifier.fillMaxWidth().testTag("settle_up"),
                        ) { Text(stringResource(R.string.loan_settle_up)) }
                        if (left > 0 && lent) AskButton(AskFor(row.personName, left, row.loan.currency, row.loan.note, row.loan.localDate), Modifier.fillMaxWidth(), onAsk)
                    }
                }
            }
            item {
                ValueRow(
                    stringResource(R.string.loan_due_date),
                    row.loan.dueDate?.let { mediumDate(DayKey.toDate(it)) } ?: stringResource(R.string.date_none),
                    { dialog = "due" },
                    width,
                )
            }
            if (s.payments.isNotEmpty()) item { SectionHeader(stringResource(R.string.loan_payments), width) }
            items(s.payments, key = { it.tx.id }) { p ->
                TransactionItem(p, s.base, onClick = { onOpenTx(p.tx.id) }, modifier = Modifier.widthIn(max = 720.dp))
            }
        }
    }
    when (dialog) {
        "settle" -> if (row != null) SettleDialog(Money(LoanMath.outstanding(row), CurrencyCode(row.loan.currency)), row.personName, s.accounts, fixed = false, { a, acc, d -> vm.settle(a, acc, d) }, { dialog = null })
        "due" -> DatePickDialog(
            row?.loan?.dueDate?.let(DayKey::toDate), { vm.setDue(it) }, { dialog = null }, onClear = { vm.setDue(null) },
        )
        "delete" -> AskDialog(
            onDismissRequest = { dialog = null },
            emoji = "🗑️", danger = true,
            title = { Text(stringResource(R.string.loan_delete_title)) },
            text = { Text(stringResource(R.string.loan_delete_text), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { dialog = null; vm.delete(onBack) }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { AskDismiss(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** "Settle up": records a repayment (full by default, or part of it) in an account of the loan's currency. */
@Composable
private fun SettleDialog(owed: Money, name: String, accounts: List<AccountEntity>, fixed: Boolean, onSettle: (Money, Long, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val c = owed.currency
    val left = owed.minor
    val exact = LocalFormatting.current.exact
    val decimal = exact.decimalSeparator
    var text by rememberSaveable { mutableStateOf(exact.forEditing(owed)) }
    var accountId by rememberSaveable { mutableStateOf(accounts.firstOrNull()?.id) }
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var error by remember { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    AskDialog(
        onDismissRequest = onDismiss,
        emoji = "🤝",
        title = { Text(stringResource(R.string.loan_settle_with, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Owed both ways: the difference settles everything, so there is nothing to type.
                if (fixed) Text(stringResource(R.string.loan_settle_mixed, LocalFormatting.current.exact.format(owed)))
                else OutlinedTextField(
                    value = text, onValueChange = { text = it; error = false },
                    label = { Text(stringResource(R.string.loan_amount) + " (${c.code})") },
                    isError = error,
                    supportingText = { if (error) Text(stringResource(R.string.loan_settle_error)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                    modifier = Modifier.testTag("settle_amount"),
                )
                val acc = accounts.firstOrNull { it.id == accountId }
                if (accounts.isEmpty()) Text(stringResource(R.string.loan_no_account, c.code), color = MaterialTheme.colorScheme.error)
                else AssistChip(onClick = { picking = "account" }, label = { Text(acc?.let { "${it.icon} ${it.name}" } ?: "") })
                AssistChip(onClick = { picking = "date" }, label = { Text(mediumDate(date)) })
            }
        },
        confirmButton = {
            AskConfirm(
                onClick = {
                    val m = (AmountParser.parse(text, c, decimal) as? AmountParser.Result.Ok)?.money
                    val acc = accountId
                    if (fixed && acc != null) { onSettle(owed, acc, date); onDismiss(); return@AskConfirm }
                    if (m == null || m.minor <= 0 || m.minor > left || acc == null) { error = true; return@AskConfirm }
                    onSettle(m, acc, date); onDismiss()
                },
                enabled = accounts.isNotEmpty(),
                modifier = Modifier.testTag("settle_confirm"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { AskDismiss(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    when (picking) {
        "account" -> OptionDialog(
            stringResource(R.string.field_account), accounts, accounts.firstOrNull { it.id == accountId },
            { a: AccountEntity -> "${a.icon} ${a.name}" }, { accountId = it.id }, { picking = null },
        )
        "date" -> DatePickDialog(date, { date = it }, { picking = null })
    }
}
