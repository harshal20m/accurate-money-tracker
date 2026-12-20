package com.androidwalesir.accuratemoneytracker.ui.feature.lending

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import com.androidwalesir.accuratemoneytracker.domain.PersonBalance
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
    val balances: List<PersonBalance> = emptyList(),
    val totals: Map<String, Pair<Long, Long>> = emptyMap(),
    val loans: List<LoanRow> = emptyList(),
)

@HiltViewModel
class LendingViewModel @Inject constructor(repo: LendRepository) : ViewModel() {
    val state: StateFlow<LendingUi> = repo.observeLoans().map { loans ->
        LendingUi(false, LoanMath.balances(loans), LoanMath.totals(loans), loans)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LendingUi())

    init {
        viewModelScope.launch { repo.syncAll() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LendingScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, onAdd: () -> Unit, vm: LendingViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val f = LocalFormatting.current.money
    val res = androidx.compose.ui.platform.LocalResources.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lending_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(stringResource(R.string.loan_new)) }, modifier = Modifier.testTag("loan_add"))
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            if (!s.loading && s.loans.isEmpty()) item {
                Text(stringResource(R.string.lending_empty), width.padding(32.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (s.totals.isNotEmpty()) item {
                AppCard(width.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        s.totals.forEach { (code, t) ->
                            val c = CurrencyCode(code)
                            Text(stringResource(R.string.lending_owed_to_you, f.format(Money(t.first, c))), color = incomeColor())
                            Text(stringResource(R.string.lending_you_owe, f.format(Money(t.second, c))), color = expenseColor())
                        }
                    }
                }
            }
            if (s.balances.isNotEmpty()) item { SectionHeader(stringResource(R.string.lending_people), width) }
            items(s.balances, key = { "p${it.personId}" }) { b ->
                ListItem(
                    headlineContent = { Text(b.name) },
                    supportingContent = {
                        Text(
                            if (b.byCurrency.isEmpty()) stringResource(R.string.lending_settled)
                            else b.byCurrency.entries.joinToString("\n") { (code, v) ->
                                val m = f.format(Money(kotlin.math.abs(v), CurrencyCode(code)))
                                res.getString(if (v > 0) R.string.lending_they_owe else R.string.lending_you_owe_them, m)
                            },
                        )
                    },
                    modifier = width,
                )
            }
            if (s.loans.isNotEmpty()) item { SectionHeader(stringResource(R.string.lending_loans), width) }
            items(s.loans, key = { it.loan.id }) { row -> LoanItem(row, width.clickable { onOpen(row.loan.id) }.testTag("loan_row")) }
            item { Box(Modifier.heightIn(min = 88.dp)) }
        }
    }
}

@Composable
private fun LoanItem(row: LoanRow, modifier: Modifier) {
    val f = LocalFormatting.current.money
    val c = CurrencyCode(row.loan.currency)
    val left = LoanMath.outstanding(row)
    val lent = row.loan.direction == LendDirection.LENT
    ListItem(
        leadingContent = { Text(if (lent) "↗" else "↙", style = MaterialTheme.typography.titleLarge) },
        headlineContent = {
            Text(stringResource(if (lent) R.string.loan_lent_to else R.string.loan_borrowed_from, row.personName))
        },
        supportingContent = {
            val due = row.loan.dueDate?.let { DayKey.toDate(it) }
            Text(
                row.loan.note?.let { "$it · " }.orEmpty() + when {
                    left == 0L -> stringResource(R.string.lending_settled)
                    due != null && due.isBefore(LocalDate.now()) -> stringResource(R.string.loan_overdue, mediumDate(due))
                    due != null -> stringResource(R.string.loan_due, mediumDate(due))
                    else -> stringResource(R.string.loan_since, mediumDate(DayKey.toDate(row.loan.localDate)))
                },
                color = if (left > 0 && row.loan.dueDate?.let { DayKey.toDate(it).isBefore(LocalDate.now()) } == true) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(f.format(Money(left, c)), style = MaterialTheme.typography.titleSmall, color = if (lent) incomeColor() else expenseColor())
                if (left != row.loan.amountMinor) {
                    Text(stringResource(R.string.loan_of, f.format(Money(row.loan.amountMinor, c))), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        modifier = modifier,
    )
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
    var dialog by remember { mutableStateOf<String?>(null) }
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
        repo.settle(id, amount, accountId, date)
        toasts.show(ToastKind.SAVED, R.string.toast_payment_saved, amount)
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
fun LoanDetailScreen(onBack: () -> Unit, onOpenTx: (Long) -> Unit, vm: LoanDetailViewModel = hiltViewModel()) {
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
                        if (left > 0 && lent) {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            val exact = LocalFormatting.current.exact.format(Money(left, c))
                            val ask = row.loan.note?.let { stringResource(R.string.loan_ask_for, row.personName, exact, it) } ?: stringResource(R.string.loan_ask, row.personName, exact)
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, ask)
                                    runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("loan_ask"),
                            ) { Text("💬 " + stringResource(R.string.loan_ask_button)) }
                        }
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
        "settle" -> if (row != null) SettleDialog(row, s.accounts, { a, acc, d -> vm.settle(a, acc, d) }, { dialog = null })
        "due" -> DatePickDialog(
            row?.loan?.dueDate?.let(DayKey::toDate), { vm.setDue(it) }, { dialog = null }, onClear = { vm.setDue(null) },
        )
        "delete" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.loan_delete_title)) },
            text = { Text(stringResource(R.string.loan_delete_text)) },
            confirmButton = { TextButton(onClick = { dialog = null; vm.delete(onBack) }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** "Settle up": records a repayment (full by default, or part of it) in an account of the loan's currency. */
@Composable
private fun SettleDialog(row: LoanRow, accounts: List<AccountEntity>, onSettle: (Money, Long, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val c = CurrencyCode(row.loan.currency)
    val left = LoanMath.outstanding(row)
    val decimal = LocalFormatting.current.exact.decimalSeparator
    var text by rememberSaveable { mutableStateOf(Money(left, c).toMajor().stripTrailingZeros().toPlainString()) }
    var accountId by rememberSaveable { mutableStateOf(accounts.firstOrNull()?.id) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var error by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.loan_settle_up)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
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
            TextButton(
                onClick = {
                    val m = (AmountParser.parse(text, c, decimal) as? AmountParser.Result.Ok)?.money
                    val acc = accountId
                    if (m == null || m.minor <= 0 || m.minor > left || acc == null) { error = true; return@TextButton }
                    onSettle(m, acc, date); onDismiss()
                },
                enabled = accounts.isNotEmpty(),
                modifier = Modifier.testTag("settle_confirm"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    when (picking) {
        "account" -> OptionDialog(
            stringResource(R.string.field_account), accounts, accounts.firstOrNull { it.id == accountId },
            { a: AccountEntity -> "${a.icon} ${a.name}" }, { accountId = it.id }, { picking = null },
        )
        "date" -> DatePickDialog(date, { date = it }, { picking = null })
    }
}
