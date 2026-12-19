package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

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
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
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
    val rows: List<TransactionRow> = emptyList(),
    val baseCurrency: CurrencyCode? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AccountDetailViewModel @Inject constructor(
    accounts: AccountRepository,
    txRepo: TransactionRepository,
    prefs: UserPrefsRepository,
) : ViewModel() {
    private val id = MutableStateFlow(0L)
    fun select(accountId: Long) { id.value = accountId }

    val state = id.flatMapLatest { aid ->
        if (aid == 0L) flowOf(AccountDetailState())
        else combine(
            accounts.observeWithBalances(includeArchived = true).map { l -> l.firstOrNull { it.account.id == aid } },
            txRepo.observeByAccount(aid),
            prefs.prefs,
        ) { a, rows, p -> AccountDetailState(a, rows, p.baseCurrency) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountDetailState())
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
                    }
                }
            }
            if (s.rows.isEmpty()) {
                item { Text(stringResource(R.string.account_no_transactions), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            s.rows.groupBy { it.tx.localDate }.forEach { (day, rows) ->
                item(key = "d$day") { DateHeader(day) }
                items(rows, key = { it.tx.id }) { row ->
                    SwipeableRow(row, s.baseCurrency, onOpenTx, onDuplicateTx, onDeleteTx, perspectiveAccountId = accountId)
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}
