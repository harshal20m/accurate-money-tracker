package com.androidwalesir.accuratemoneytracker.ui.feature.home

import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.IconBadge
import com.androidwalesir.accuratemoneytracker.ui.components.LabeledDivider
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyStatTile
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyText
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionItem
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountsViewModel
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

/** Which header total was tapped. */
enum class TotalKind { SPENT, INCOME, NET }

private data class TotalsQuery(val type: TransactionType, val from: Int, val to: Int, val limit: Int)

data class TotalsListUi(
    val rows: List<TransactionRow> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = true,
) {
    val hasMore get() = rows.size < total
}

/** The entries behind a header total, loaded [PAGE] at a time (a growing LIMIT, so edits and deletes show live). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TotalsSheetViewModel @Inject constructor(private val repo: TransactionRepository) : ViewModel() {
    private val query = MutableStateFlow<TotalsQuery?>(null)

    val list: StateFlow<TotalsListUi> = query.flatMapLatest { q ->
        if (q == null) flowOf(TotalsListUi())
        else combine(
            repo.observeTypeBetween(q.type, q.from, q.to, q.limit),
            repo.countTypeBetween(q.type, q.from, q.to),
        ) { rows, count -> TotalsListUi(rows, count, loading = false) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TotalsListUi())

    fun show(type: TransactionType, from: LocalDate, to: LocalDate) {
        val q = TotalsQuery(type, DayKey.of(from), DayKey.of(to), PAGE)
        query.update { old -> if (old?.copy(limit = PAGE) == q) old else q }
    }

    fun loadMore() = query.update { it?.copy(limit = it.limit + PAGE) }

    companion object {
        const val PAGE = 20
    }
}

/**
 * Details for a tapped header total: every expense or income entry in the period (20 per page,
 * "Load more"), or for Net the period's income minus spending and every account with its balance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TotalsSheet(
    kind: TotalKind,
    from: LocalDate,
    to: LocalDate,
    totals: RangeTotals,
    base: CurrencyCode,
    onDismiss: () -> Unit,
    onOpenTx: (Long) -> Unit,
    onOpenAccounts: () -> Unit,
) {
    val f = LocalFormatting.current
    val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(f.locale)
    val period = "${dates.format(from)} – ${dates.format(to)}"
    ModalBottomSheet(
        containerColor = sheetColor(),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = kind != TotalKind.NET),
        modifier = Modifier.testTag("totals_sheet"),
    ) {
        Column(Modifier.semantics { testTagsAsResourceId = true }.navigationBarsPadding()) {
            when (kind) {
                TotalKind.SPENT, TotalKind.INCOME -> EntriesContent(
                    kind, from, to, period, base,
                    amount = Money(if (kind == TotalKind.SPENT) totals.expenseMinor else totals.incomeMinor, base),
                    onOpenTx = { onDismiss(); onOpenTx(it) },
                )
                TotalKind.NET -> NetContent(period, totals, base, onOpenAccounts = { onDismiss(); onOpenAccounts() })
            }
        }
    }
}

@Composable
private fun SheetHeader(icon: String, title: String, period: String, amount: Money, color: Color, extra: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text("$icon  $title", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Text(period, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(amount, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold), color = color, modifier = Modifier.padding(top = 8.dp))
        if (extra != null) Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EntriesContent(
    kind: TotalKind, from: LocalDate, to: LocalDate, period: String, base: CurrencyCode, amount: Money,
    onOpenTx: (Long) -> Unit,
    vm: TotalsSheetViewModel = hiltViewModel(),
) {
    val type = if (kind == TotalKind.SPENT) TransactionType.EXPENSE else TransactionType.INCOME
    LaunchedEffect(type, from, to) { vm.show(type, from, to) }
    val s by vm.list.collectAsStateWithLifecycle()
    val f = LocalFormatting.current
    val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(f.locale)
    val byDay = s.rows.groupBy { it.tx.localDate }

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            SheetHeader(
                if (kind == TotalKind.SPENT) "💸" else "💰",
                stringResource(if (kind == TotalKind.SPENT) R.string.cal_spent else R.string.cal_income),
                period, amount,
                if (kind == TotalKind.SPENT) expenseColor() else incomeColor(),
                if (s.loading) null else pluralStringResource(R.plurals.totals_count, s.total, s.total),
            )
        }
        if (s.loading) item {
            Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
        } else if (s.rows.isEmpty()) item {
            Text(
                stringResource(if (kind == TotalKind.SPENT) R.string.totals_empty_spent else R.string.totals_empty_income),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        byDay.forEach { (day, rows) ->
            item(key = "d$day") { LabeledDivider(dayFormat.format(DayKey.toDate(day))) }
            items(rows, key = { it.tx.id }) { row ->
                TransactionItem(row, base, onClick = { onOpenTx(row.tx.id) }, modifier = Modifier.testTag("totals_row"))
            }
        }
        if (s.hasMore) item {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.totals_showing, s.rows.size, s.total),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(onClick = vm::loadMore, modifier = Modifier.padding(top = 8.dp).testTag("totals_more")) {
                    Text(stringResource(R.string.totals_load_more, minOf(TotalsSheetViewModel.PAGE, s.total - s.rows.size)))
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun NetContent(
    period: String, totals: RangeTotals, base: CurrencyCode, onOpenAccounts: () -> Unit,
    vm: AccountsViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val net = Money(totals.incomeMinor - totals.expenseMinor, base)
    val active = s.accounts.filterNot { it.account.isArchived }
    val money = LocalFormatting.current.money
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            SheetHeader("⚖️", stringResource(R.string.cal_net), period, net,
                if (net.isNegative) expenseColor() else incomeColor(), stringResource(R.string.totals_net_explained))
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyStatTile("💰", stringResource(R.string.cal_income), Money(totals.incomeMinor, base), incomeColor(), Modifier.weight(1f))
                MoneyStatTile("💸", stringResource(R.string.cal_spent), Money(totals.expenseMinor, base), expenseColor(), Modifier.weight(1f))
            }
        }
        item {
            GroupCard(Modifier.padding(top = 8.dp), title = stringResource(R.string.totals_accounts)) {
                active.forEachIndexed { i, item ->
                    if (i > 0) GroupDivider()
                    val balance = Money(item.balanceMinor, CurrencyCode(item.account.currency))
                    ListItem(
                        leadingContent = { IconBadge(item.account.icon, item.account.color) },
                        headlineContent = { Text(item.account.name, fontWeight = FontWeight.Medium) },
                        supportingContent = item.account.last4?.let { { Text("•• $it") } },
                        trailingContent = { MoneyText(balance, style = MaterialTheme.typography.titleSmall, color = if (balance.isNegative) expenseColor() else Color.Unspecified) },
                        colors = rowColors(),
                    )
                }
                GroupDivider(inset = false)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.accounts_net_worth), fontWeight = FontWeight.SemiBold) },
                    supportingContent = if (s.otherCurrencyTotals.isNotEmpty()) {
                        { Text(s.otherCurrencyTotals.joinToString(" · ") { money.format(it) }) }
                    } else null,
                    trailingContent = {
                        (s.netWorthConverted ?: s.netWorthBase)?.let {
                            MoneyText(it, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                    },
                    colors = rowColors(),
                    modifier = Modifier.testTag("totals_net_worth"),
                )
            }
        }
        item {
            OutlinedButton(onClick = onOpenAccounts, modifier = Modifier.padding(16.dp)) { Text(stringResource(R.string.totals_open_accounts)) }
        }
    }
}
