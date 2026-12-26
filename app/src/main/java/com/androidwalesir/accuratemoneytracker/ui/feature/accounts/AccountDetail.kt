package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import java.time.format.DateTimeFormatter
import java.time.YearMonth
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.distinctUntilChanged
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountMonth
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import com.androidwalesir.accuratemoneytracker.domain.CardBill
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.ui.components.IconBadge
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyText
import com.androidwalesir.accuratemoneytracker.ui.feature.home.SwipeableRow
import com.androidwalesir.accuratemoneytracker.ui.feature.search.DateHeader
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AccountDetailState(
    val account: AccountWithBalance? = null,
    val months: List<AccountMonth> = emptyList(),
    /** The entries of the opened months, as far as they are loaded. */
    val open: Map<Int, List<TransactionRow>> = emptyMap(),
    val loading: Boolean = true,
    val baseCurrency: CurrencyCode? = null,
    val bill: CardBill? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AccountDetailViewModel @Inject constructor(
    accounts: AccountRepository,
    txRepo: TransactionRepository,
    prefs: UserPrefsRepository,
) : ViewModel() {
    private val id = MutableStateFlow(0L)
    /** How many entries of which month; null = the newest month, until the user opens or closes one. */
    private val opened = MutableStateFlow<Map<Int, Int>?>(null)

    fun select(accountId: Long) {
        if (id.value == accountId) return
        opened.value = null
        id.value = accountId
    }

    // Only the opened months are read, a page at a time, so thousands of entries cost no more than a few.
    val state = id.flatMapLatest { aid ->
        if (aid == 0L) return@flatMapLatest flowOf(AccountDetailState())
        val months = txRepo.observeAccountMonths(aid)
        val rows = combine(months, opened) { m, o -> (o ?: newest(m)).filterKeys { k -> m.any { it.month == k } } }.distinctUntilChanged().flatMapLatest { want ->
            if (want.isEmpty()) flowOf(emptyMap())
            else combine(want.map { (month, limit) -> txRepo.observeAccountMonth(aid, month, limit).map { month to it } }) { it.toMap() }
        }
        combine(
            accounts.observeWithBalances(includeArchived = true).map { l -> l.firstOrNull { it.account.id == aid } },
            months, rows, prefs.prefs, accounts.observeCardBills(),
        ) { a, m, r, p, bills -> AccountDetailState(a, m, r, loading = false, p.baseCurrency, bills[aid]) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountDetailState())

    private fun newest(m: List<AccountMonth>): Map<Int, Int> = m.firstOrNull()?.let { mapOf(it.month to PAGE) }.orEmpty()

    fun toggle(month: Int) = opened.update { o -> (o ?: newest(state.value.months)).let { if (month in it) it - month else it + (month to PAGE) } }
    fun more(month: Int) = opened.update { o -> (o ?: newest(state.value.months)).let { it + (month to (it[month] ?: 0) + PAGE) } }

    companion object { const val PAGE = 30 }
}

/** Balance and transactions of one account. Used as a full screen on phones and as the detail pane on wide screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    accountId: Long,
    vm: AccountDetailViewModel,
    onBack: (() -> Unit)?,
    onEdit: (Long) -> Unit,
    onAddTx: (accountId: Long, type: TransactionType) -> Unit,
    onOpenTx: (Long) -> Unit,
    onDuplicateTx: (Long) -> Unit,
    onDeleteTx: (Long) -> Unit,
    onPayCard: (Long) -> Unit,
    onCorrect: (Long) -> Unit,
) {
    LaunchedEffect(accountId) { vm.select(accountId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val a = s.account?.takeIf { it.account.id == accountId }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(a?.account?.name.orEmpty()) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    IconButton(onClick = { onEdit(accountId) }) { Icon(Icons.Filled.Edit, stringResource(R.string.action_edit)) }
                },
            )
        },
    ) { padding ->
        if (a == null) return@Scaffold
        val currency = CurrencyCode(a.account.currency)
        val balance = Money(a.balanceMinor, currency)
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                AppCard(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconBadge(a.account.icon, a.account.color)
                            Column {
                                Text(stringResource(R.string.account_balance), style = MaterialTheme.typography.labelLarge)
                                MoneyText(balance, style = MaterialTheme.typography.headlineMedium, color = if (balance.isNegative) expenseColor() else androidx.compose.ui.graphics.Color.Unspecified)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { onAddTx(accountId, TransactionType.EXPENSE) }) {
                                Icon(Icons.Filled.Add, null); Text(stringResource(R.string.tx_add))
                            }
                            OutlinedButton(onClick = { onAddTx(accountId, TransactionType.TRANSFER) }) { Text(stringResource(R.string.type_transfer)) }
                        }
                        s.bill?.let { CardBillPanel(it, { onPayCard(accountId) }) }
                        if (a.account.type == AccountType.CREDIT_CARD && a.account.statementDay == null) TextButton(onClick = { onEdit(accountId) }, modifier = Modifier.testTag("card_set_days")) { Text("📅  " + stringResource(R.string.card_set_days)) }
                        TextButton(onClick = { onCorrect(accountId) }, modifier = Modifier.testTag("account_correct")) { Text("⚖️  " + stringResource(R.string.balance_correct)) }
                    }
                }
            }
            if (!s.loading && s.months.isEmpty()) {
                item { EmptyState("🧾", stringResource(R.string.account_no_transactions)) }
            }
            s.months.forEach { m ->
                val rows = s.open[m.month]
                item(key = "m${m.month}") { MonthCard(m, currency, open = rows != null, onClick = { vm.toggle(m.month) }, Modifier.animateItem()) }
                rows?.groupBy { it.tx.localDate }?.forEach { (day, list) ->
                    item(key = "d$day") { DateHeader(day) }
                    items(list, key = { it.tx.id }) { row ->
                        SwipeableRow(row, s.baseCurrency, onOpenTx, onDuplicateTx, onDeleteTx, perspectiveAccountId = accountId)
                    }
                }
                val left = m.count - (rows?.size ?: m.count)
                if (left > 0) item(key = "more${m.month}") {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        FilledTonalButton(onClick = { vm.more(m.month) }, modifier = Modifier.testTag("account_more")) {
                            Text(stringResource(R.string.totals_load_more, minOf(AccountDetailViewModel.PAGE, left)))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

/** One month of an account in two lines: what came in and went out. A tap opens its entries below. */
@Composable
private fun MonthCard(m: AccountMonth, currency: CurrencyCode, open: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val f = LocalFormatting.current
    val month = YearMonth.of(m.month / 100, m.month % 100)
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
    AppCard(
        onClick, modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("account_month_${m.month}"),
        colors = CardDefaults.cardColors(containerColor = if (open) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(DateTimeFormatter.ofPattern("LLLL yyyy", f.locale).format(month), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pluralStringResource(R.plurals.account_month_entries, m.count, m.count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (m.inMinor > 0) Text("+" + f.money.format(Money(m.inMinor, currency)), style = MaterialTheme.typography.labelLarge, color = incomeColor(), maxLines = 1)
                if (m.outMinor > 0) Text("−" + f.money.format(Money(m.outMinor, currency)), style = MaterialTheme.typography.labelLarge, color = expenseColor(), maxLines = 1)
            }
            Icon(Icons.Filled.KeyboardArrowDown, stringResource(if (open) R.string.cd_collapse else R.string.cd_expand), Modifier.graphicsLayer { rotationZ = turn }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
