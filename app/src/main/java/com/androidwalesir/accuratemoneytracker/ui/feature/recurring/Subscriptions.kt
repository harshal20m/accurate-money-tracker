package com.androidwalesir.accuratemoneytracker.ui.feature.recurring

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.Favourites
import com.androidwalesir.accuratemoneytracker.domain.Repeat
import com.androidwalesir.accuratemoneytracker.domain.Repeats
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionItem
import com.androidwalesir.accuratemoneytracker.ui.components.mediumDate
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.SheetFrame
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.dayAndMonth
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.format.TextStyle
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubscriptionsUi(
    val loading: Boolean = true,
    val subscriptions: List<Repeat> = emptyList(),
    /** Rent, power, phone: they come as regularly, but aren't counted above. */
    val bills: List<Repeat> = emptyList(),
    val stopped: List<Repeat> = emptyList(),
    val hidden: List<Repeat> = emptyList(),
    /** By [Repeat.key]: rules that already look after one. */
    val rules: Map<String, RecurringRuleEntity> = emptyMap(),
    val base: CurrencyCode? = null,
    val categories: Map<Long, CategoryEntity> = emptyMap(),
    val accounts: Map<Long, AccountEntity> = emptyMap(),
) {
    val yearMinor get() = subscriptions.sumOf { it.yearMinor ?: 0 }
    val all get() = subscriptions + bills + stopped + hidden
}

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    stats: StatsRepository,
    private val recurring: RecurringRepository,
    categories: CategoryRepository,
    accounts: AccountRepository,
    private val prefs: UserPrefsRepository,
    private val tx: TransactionRepository,
    private val toasts: ToastCenter,
    private val clock: Clock,
) : ViewModel() {
    val state: StateFlow<SubscriptionsUi> = combine(
        flow { emitAll(stats.observeSpending(LocalDate.now(clock).minusDays(Repeats.DAYS))) }, recurring.observeAll(), prefs.prefs, categories.observeAll(includeArchived = true), accounts.observeActive(),
    ) { rows, rules, p, c, a ->
        val today = LocalDate.now(clock)
        val (hidden, found) = Repeats.find(rows, today).partition { it.key in p.notSubscriptions }
        // Something stopped a year ago is no news.
        val (stopped, live) = found.partition { it.stopped }
        SubscriptionsUi(
            false, live.filterNot { it.bill }, live.filter { it.bill }, stopped.filter { !it.bill && it.next.isAfter(today.minusDays(180)) }, hidden,
            found.mapNotNull { r -> Repeats.ruleFor(r, rules)?.let { r.key to it } }.toMap(), p.baseCurrency, c.associateBy { it.id }, a.associateBy { it.id },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionsUi())

    fun entries(ids: List<Long>): Flow<List<TransactionRow>> = tx.observeRows(ids)

    fun hide(r: Repeat, name: String) = viewModelScope.launch {
        prefs.setNotSubscription(r.key, true)
        toasts.show(ToastKind.DELETED, R.string.subs_hidden, detail = name, onUndo = { prefs.setNotSubscription(r.key, false) })
    }

    fun show(r: Repeat) = viewModelScope.launch { prefs.setNotSubscription(r.key, false) }

    /** A reminder rule from the next payment on, with a notification the day before. */
    fun remind(r: Repeat, name: String) = viewModelScope.launch {
        val id = recurring.save(
            RecurringRuleEntity(
                kind = if (r.bill) RecurringKind.OTHER else RecurringKind.SUBSCRIPTION, type = TransactionType.EXPENSE, amountMinor = r.amountMinor, currency = r.currency, accountId = r.accountId, categoryId = r.categoryId,
                note = r.name.takeIf { !r.shop && it.isNotEmpty() }, merchant = r.name.takeIf { r.shop }, frequency = r.every.frequency, interval = r.every.interval,
                dayOfPeriod = RecurringRepository.anchorFor(r.every.frequency, r.next), startDate = DayKey.of(r.next), mode = RecurringMode.REMIND, nextDueLocalDate = DayKey.of(r.next),
            ),
        )
        prefs.setRemindBefore(id, true)
        toasts.show(ToastKind.SAVED, R.string.subs_reminder_set, detail = name, onUndo = { recurring.get(id)?.let { recurring.delete(it) }; prefs.setRemindBefore(id, false) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(onBack: () -> Unit, onOpenTx: (Long) -> Unit, onOpenRule: (Long) -> Unit, onReminder: () -> Unit, vm: SubscriptionsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    val money = LocalFormatting.current.money
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.subs_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        val base = s.base
        if (s.loading || base == null) return@Scaffold
        LazyColumn(Modifier.padding(padding).fillMaxSize().testTag("subs_list"), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            if (s.subscriptions.isEmpty()) item { EmptyState("🔎", stringResource(R.string.subs_none)) }
            else item {
                HeroCard(width.padding(horizontal = 16.dp, vertical = 8.dp).testTag("subs_total"), Tone.PRIMARY) {
                    Text(pluralStringResource(R.plurals.subs_found, s.subscriptions.size, s.subscriptions.size), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.subs_month, money.formatWhole(Money(s.yearMinor / 12, base))), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.subs_year, money.formatWhole(Money(s.yearMinor, base))), style = MaterialTheme.typography.bodyMedium)
                }
            }
            fun group(tag: String, title: Int?, list: List<Repeat>) {
                if (list.isNotEmpty()) item(key = tag) { GroupCard(width.padding(top = 4.dp).testTag(tag), title?.let { stringResource(it) }) { list.forEachIndexed { i, r -> if (i > 0) GroupDivider(); SubscriptionRow(r, s) { open = r.key } } } }
            }
            group("subs_live", null, s.subscriptions)
            group("subs_stopped", R.string.subs_stopped, s.stopped)
            group("subs_bills", R.string.subs_bills, s.bills)
            if (s.hidden.isNotEmpty()) item {
                TextButton({ showHidden = !showHidden }, Modifier.testTag("subs_show_hidden")) { Text(pluralStringResource(R.plurals.subs_show_hidden, s.hidden.size, s.hidden.size)) }
            }
            if (showHidden) group("subs_hidden", null, s.hidden)
            item { Text(stringResource(R.string.subs_note), width.padding(horizontal = 28.dp, vertical = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    val r = open?.let { k -> s.all.firstOrNull { it.key == k } }
    // Its last entry was deleted meanwhile.
    LaunchedEffect(open, r, s.loading) { if (open != null && r == null && !s.loading) open = null }
    if (r != null) SubscriptionSheet(r, s, vm, onOpenTx, onOpenRule, onReminder) { open = null }
}

@Composable
private fun nameOf(r: Repeat, s: SubscriptionsUi): String = r.name.ifEmpty { s.categories[r.categoryId]?.let { categoryName(it) } ?: stringResource(R.string.forecast_bill) }

private fun iconOf(r: Repeat, s: SubscriptionsUi) = Repeats.iconFor(r.name).ifEmpty { Favourites.iconFor(r.name) }.ifEmpty { s.categories[r.categoryId]?.icon ?: "🔁" }

@Composable
private fun priceOf(r: Repeat): String = LocalFormatting.current.money.let { f -> Money(r.amountMinor, CurrencyCode(r.currency)).let { if (it.toMajor().stripTrailingZeros().scale() <= 0) f.formatWhole(it) else f.format(it) } }

/** "Was ₹99 until October". */
@Composable
private fun raised(r: Repeat): String? = r.before?.let { (minor, day) ->
    stringResource(R.string.subs_raised, LocalFormatting.current.money.formatWhole(Money(minor, CurrencyCode(r.currency))), day.month.getDisplayName(TextStyle.FULL_STANDALONE, LocalFormatting.current.locale))
}

@Composable
private fun SubscriptionRow(r: Repeat, s: SubscriptionsUi, onClick: () -> Unit) {
    val locale = LocalFormatting.current.locale
    val today = LocalToday.current
    /** "2 Jan"; with the year only when it is far away. */
    @Composable fun day(d: LocalDate) = if (kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(d, today)) > 300) mediumDate(d) else dayAndMonth(d, locale)
    val often = frequencyText(r.every.frequency, r.every.interval)
    val late = r.next.isBefore(today)
    ListItem(
        leadingContent = { RowIcon(iconOf(r, s)) },
        headlineContent = { Text(nameOf(r, s), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                Text(if (r.stopped) stringResource(R.string.subs_last, day(r.last)) else if (late) stringResource(R.string.subs_due, often, day(r.next)) else stringResource(R.string.subs_next, often, day(r.next)))
                if (!r.stopped) raised(r)?.let { Text("📈 $it", color = MaterialTheme.colorScheme.error) }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r.key in s.rules) Text("🔔")
                Text(priceOf(r), style = MaterialTheme.typography.titleSmall)
            }
        },
        colors = rowColors(), modifier = Modifier.clickable(onClick = onClick).testTag("sub_row"),
    )
}

@Composable
private fun SubscriptionSheet(r: Repeat, s: SubscriptionsUi, vm: SubscriptionsViewModel, onOpenTx: (Long) -> Unit, onOpenRule: (Long) -> Unit, onReminder: () -> Unit, onClose: () -> Unit) {
    val name = nameOf(r, s)
    var all by rememberSaveable { mutableStateOf(false) }
    val rows by androidx.compose.runtime.remember(r.ids) { vm.entries(r.ids) }.collectAsStateWithLifecycle(emptyList())
    val f = LocalFormatting.current.money
    val rule = s.rules[r.key]
    val hidden = s.hidden.any { it.key == r.key }
    SheetFrame("sub_sheet", "${iconOf(r, s)} $name", onClose) {
        Text("${priceOf(r)} · ${frequencyText(r.every.frequency, r.every.interval)}", style = MaterialTheme.typography.titleMedium)
        raised(r)?.let { Text("📈 $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        if (rows.isNotEmpty()) Text(
            pluralStringResource(R.plurals.subs_paid, rows.size, rows.size, f.formatWhole(Money(rows.sumOf { it.tx.amountMinor }, CurrencyCode(r.currency))), mediumDate(DayKey.toDate(rows.minOf { it.tx.localDate }))),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GroupCard(edge = 0.dp) {
            if (rule != null) NavRow("🔔", stringResource(R.string.subs_has_reminder), { onClose(); onOpenRule(rule.id) }, Modifier.testTag("sub_rule"), subtitle = stringResource(R.string.subs_has_reminder_hint))
            else if (!r.stopped && !hidden) NavRow("🔔", stringResource(R.string.subs_remind), { onReminder(); vm.remind(r, name); onClose() }, Modifier.testTag("sub_remind"), subtitle = stringResource(R.string.subs_remind_hint))
            if (rule != null || !r.stopped && !hidden) GroupDivider()
            NavRow("📋", stringResource(R.string.subs_payments), { all = !all }, Modifier.testTag("sub_payments"))
            if (all) rows.sortedByDescending { it.tx.localDate }.forEach { TransactionItem(it, s.base, onClick = { onOpenTx(it.tx.id) }, day = mediumDate(DayKey.toDate(it.tx.localDate))) }
            GroupDivider()
            if (hidden) NavRow("↩️", stringResource(R.string.subs_put_back), { vm.show(r); onClose() }, Modifier.testTag("sub_show"))
            else NavRow("✖️", stringResource(if (r.bill) R.string.subs_no_bill else R.string.subs_no), { vm.hide(r, name); onClose() }, Modifier.testTag("sub_hide"))
        }
    }
}
