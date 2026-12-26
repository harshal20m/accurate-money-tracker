package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

import com.androidwalesir.accuratemoneytracker.ui.components.AddButton
import com.androidwalesir.accuratemoneytracker.ui.components.mediumDate
import com.androidwalesir.accuratemoneytracker.ui.tour.tourTarget
import com.androidwalesir.accuratemoneytracker.ui.tour.TourTarget
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import com.androidwalesir.accuratemoneytracker.ui.components.IconBadge
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyText
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(onOpen: (Long) -> Unit, onAdd: () -> Unit, onPayCard: (Long) -> Unit, selectedId: Long = 0, vm: AccountsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_accounts)) }) },
        floatingActionButton = {
            AddButton(stringResource(R.string.account_add), onAdd, Modifier.padding(bottom = LocalNavBarSpace.current))
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            if (s.loading) return@LazyColumn
            item {
                HeroCard(Modifier.fillMaxWidth().padding(16.dp).tourTarget(TourTarget.ACCOUNTS), Tone.PRIMARY) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🏦  " + stringResource(R.string.accounts_net_worth), style = MaterialTheme.typography.labelLarge)
                        s.netWorthBase?.let { MoneyText(it, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold)) }
                        val count = s.accounts.count { !it.account.isArchived }
                        Text(pluralStringResource(R.plurals.accounts_count, count, count), style = MaterialTheme.typography.bodyMedium)
                        val f = com.androidwalesir.accuratemoneytracker.ui.LocalFormatting.current.money
                        s.otherCurrencyTotals.forEachIndexed { i, m ->
                            val conv = s.otherConverted.getOrNull(i)
                            Text(
                                f.format(m) + (conv?.let { "  ≈ " + f.format(it) } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        val total = s.netWorthConverted
                        val day = s.fxDate
                        if (total != null && day != null) {
                            Text(
                                stringResource(R.string.accounts_converted_total, f.format(total), mediumDate(day)),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else if (s.otherCurrencyTotals.isNotEmpty()) {
                            Text(stringResource(R.string.accounts_other_currencies_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            val (archived, active) = s.accounts.partition { it.account.isArchived }
            // Cards come first while there is a bill to pay.
            val due = s.bills.values.any { it.leftMinor > 0 }
            active.groupBy { it.account.type }.toSortedMap(compareBy({ !(due && it == AccountType.CREDIT_CARD) }, { it })).forEach { (type, list) ->
                item(key = "g$type") {
                    GroupCard(Modifier.animateItem(), title = stringResource(type.labelRes())) {
                        list.forEachIndexed { i, a ->
                            if (i > 0) GroupDivider()
                            AccountRow(a, a.account.id == selectedId, onOpen)
                            s.bills[a.account.id]?.let { CardBillPanel(it, { onPayCard(a.account.id) }, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) }
                        }
                    }
                }
            }
            if (archived.isNotEmpty()) item {
                FilledTonalButton(onClick = vm::toggleArchived, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("🗄️  " + stringResource(if (s.showArchived) R.string.accounts_hide_archived else R.string.accounts_show_archived))
                }
            }
            if (s.showArchived && archived.isNotEmpty()) {
                item(key = "archived") {
                    GroupCard(title = stringResource(R.string.accounts_archived)) {
                        archived.forEachIndexed { i, a ->
                            if (i > 0) GroupDivider()
                            AccountRow(a, a.account.id == selectedId, onOpen)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(88.dp + LocalNavBarSpace.current)) }
        }
    }
}

@Composable
private fun AccountRow(item: AccountWithBalance, selected: Boolean, onOpen: (Long) -> Unit) {
    val a = item.account
    val currency = CurrencyCode(a.currency)
    val balance = Money(item.balanceMinor, currency)
    ListItem(
        leadingContent = { IconBadge(a.icon, a.color) },
        headlineContent = { Text(a.name, fontWeight = FontWeight.Medium) },
        supportingContent = {
            Column {
                val sub = listOfNotNull(a.institution, a.last4?.let { "•• $it" }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub)
                if (a.type == AccountType.CREDIT_CARD && a.creditLimitMinor != null && a.creditLimitMinor > 0) {
                    // Credit card balance is negative when money is owed.
                    val used = (-item.balanceMinor).coerceAtLeast(0).toFloat() / a.creditLimitMinor
                    LinearProgressIndicator(progress = { used.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    Text(stringResource(R.string.accounts_utilization, (used * 100).toInt()), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        trailingContent = { MoneyText(balance, style = MaterialTheme.typography.titleMedium, color = if (balance.isNegative) expenseColor() else androidx.compose.ui.graphics.Color.Unspecified) },
        colors = if (selected) androidx.compose.material3.ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            else rowColors(),
        modifier = Modifier.clickable { onOpen(a.id) },
    )
}
