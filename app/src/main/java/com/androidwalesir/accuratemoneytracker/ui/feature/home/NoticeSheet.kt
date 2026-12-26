package com.androidwalesir.accuratemoneytracker.ui.feature.home

import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import androidx.compose.material3.CardDefaults
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.loanRemindLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.LoanReminderDialog
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.BuildConfig
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.HabitRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.detection.DetectionRepository
import com.androidwalesir.accuratemoneytracker.domain.HabitEvaluator
import com.androidwalesir.accuratemoneytracker.domain.Notice
import com.androidwalesir.accuratemoneytracker.domain.Notices
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.dayAndMonth
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastHost
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.dateLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.work.BackgroundTasks
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What waits for the user across the app, without what they cleared. Nothing is stored but the cleared keys. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NoticesViewModel @Inject constructor(
    lending: LendRepository,
    accounts: AccountRepository,
    recurring: RecurringRepository,
    budgets: BudgetRepository,
    habits: HabitRepository,
    detections: DetectionRepository,
    categories: CategoryRepository,
    tx: TransactionDao,
    private val prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
    clock: Clock,
) : ViewModel() {
    /** Today, and whether it's evening: habits are mentioned only then. */
    private val now = flow {
        while (true) { emit(LocalDateTime.now(clock).let { it.toLocalDate() to (it.hour >= EVENING) }); delay(5 * 60_000L) }
    }.distinctUntilChanged()

    private val all = now.flatMapLatest { (today, evening) ->
        val money = combine(lending.observeLoans(), recurring.observeAll(), tx.observeLastByRule(), prefs.noticeState, accounts.observeCardBills()) { loans, rules, paid, p, cards ->
            Notices.cards(cards.values, today) + Notices.loans(loans, today, p.loanDays) + Notices.bills(rules, p.bills, paid.associate { it.id to it.day }, today)
        }
        combine(money, budgets.observeStatuses(), habits.observeProgress(), detections.observeOpenCount()) { m, b, h, review ->
            val due = if (evening) h.filter(HabitEvaluator::needsNudge).map { it.habit.name } else emptyList()
            Notices.sorted(m + Notices.budgets(b)) +
                listOfNotNull(
                    Notice.Habits("H:$today", due).takeIf { due.isNotEmpty() },
                    Notice.Review("R:$today:$review", review).takeIf { BuildConfig.DETECTION && review > 0 },
                )
        }
    }

    val notices: StateFlow<List<Notice>> = combine(all, prefs.noticeState) { l, p -> l.filter { it.key !in p.cleared } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categories: StateFlow<Map<Long, CategoryEntity>> = categories.observeAll(includeArchived = true).map { l -> l.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun clear(items: List<Notice>) = viewModelScope.launch {
        val keys = items.map { it.key }.toSet()
        // Forget the keys of what is long over.
        val current = all.first().map { it.key }.toSet()
        prefs.setClearedNotices(prefs.noticeState.first().cleared.filter { it in current }.toSet() + keys)
        toasts.show(ToastKind.SAVED, R.string.notice_cleared, onUndo = { prefs.setClearedNotices(prefs.noticeState.first().cleared - keys) })
    }

    fun setLoanDays(days: Int) = viewModelScope.launch { prefs.setLoanDays(days) }

    private companion object { const val EVENING = 18 }
}

/** The bell in the calendar's top bar, with how much is waiting. */
@Composable
fun NoticeBell(notices: List<Notice>, onClick: () -> Unit) {
    val n = notices.size
    IconButton(onClick = onClick, modifier = Modifier.testTag("notice_bell")) {
        BadgedBox(badge = {
            if (n > 0) Badge(containerColor = if (notices.any { it.urgent }) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) { Text(n.toString()) }
        }) { Icon(Icons.Filled.Notifications, if (n == 0) stringResource(R.string.notice_title) else pluralStringResource(R.plurals.notice_count, n, n)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun NoticeSheet(
    notices: List<Notice>, categories: Map<Long, CategoryEntity>, base: CurrencyCode?, loanDays: Int,
    onOpen: (Notice) -> Unit, onClear: (List<Notice>) -> Unit, onLoanDays: (Int) -> Unit, onDismiss: () -> Unit,
) {
    var choose by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Box(Modifier.semantics { testTagsAsResourceId = true }.testTag("notice_sheet")) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp).animateContentSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.notice_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (notices.size > 1) TextButton(onClick = { onClear(notices) }, modifier = Modifier.testTag("notice_clear_all")) { Text(stringResource(R.string.notice_clear_all)) }
                }
                if (notices.isEmpty()) Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🎉", style = MaterialTheme.typography.displaySmall)
                    Text(stringResource(R.string.notice_none), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.notice_none_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                } else {
                    LazyColumn(Modifier.weight(1f, fill = false).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(notices, key = { it.key }) { n -> NoticeCard(n, categories, base, { onOpen(n) }, { onClear(listOf(n)) }, Modifier.animateItem()) }
                    }
                    Text(stringResource(R.string.notice_hint), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { choose = true }, modifier = Modifier.padding(horizontal = 12.dp).testTag("notice_settings")) { Text("🔔 " + stringResource(R.string.loan_remind_title) + ": " + loanRemindLabel(loanDays)) }
            }
            ToastHost(Modifier.align(Alignment.TopCenter), inSheet = true)
        }
    }
    if (choose) LoanReminderDialog(loanDays, onLoanDays) { choose = false }
}

@Composable
private fun NoticeCard(n: Notice, categories: Map<Long, CategoryEntity>, base: CurrencyCode?, onOpen: () -> Unit, onClear: () -> Unit, modifier: Modifier) {
    val f = LocalFormatting.current.money
    val (icon, title, detail) = when (n) {
        is Notice.Loan -> {
            val money = f.format(Money(kotlin.math.abs(n.open.net), CurrencyCode(n.open.currency)))
            val what = n.open.loans.mapNotNull { it.loan.note }.distinct().joinToString(", ")
            Triple(
                "🤝", stringResource(if (n.open.net >= 0) R.string.notif_loan_lent else R.string.notif_loan_borrowed, n.open.name, money),
                listOfNotNull(
                    if (n.urgent) stringResource(R.string.lending_late) else pluralStringResource(R.plurals.notice_since, n.days.toInt(), n.days.toInt()).takeIf { n.days > 0 } ?: stringResource(R.string.notice_due_today),
                    what.ifEmpty { null }, stringResource(R.string.notice_loan_do),
                ).joinToString(" · "),
            )
        }
        is Notice.Bill -> {
            val name = n.rule.merchant ?: n.rule.note ?: stringResource(BackgroundTasks.kindLabel(n.rule.kind))
            Triple("🔁", name + " · " + f.format(Money(n.rule.amountMinor, CurrencyCode(n.rule.currency))), stringResource(if (n.urgent) R.string.notice_bill_late else R.string.notice_bill, dateLabel(n.date)))
        }
        is Notice.Card -> {
            val b = n.bill
            val days = b.daysLeft(LocalToday.current)?.toInt() ?: 0
            Triple(
                b.account.icon, if (days > 0) pluralStringResource(R.plurals.card_notice_in, days, days) else stringResource(if (days == 0) R.string.card_notice_today else R.string.card_notice_late),
                stringResource(R.string.card_notice_text, b.account.name, f.format(Money(b.leftMinor, CurrencyCode(b.account.currency))), b.due?.let { dayAndMonth(it, LocalFormatting.current.locale) }.orEmpty()),
            )
        }
        is Notice.Budget -> {
            val s = n.status
            val c = s.budget.categoryId?.let { categories[it] }
            Triple(
                c?.icon ?: "📊", stringResource(R.string.notif_budget_title, c?.let { categoryName(it) } ?: stringResource(R.string.budget_overall), s.percent),
                base?.let { b -> if (s.remainingMinor >= 0) stringResource(R.string.notif_budget_left, f.format(Money(s.remainingMinor, b)), f.format(Money(s.limitMinor, b))) else stringResource(R.string.notif_budget_over, f.format(Money(-s.remainingMinor, b))) }.orEmpty(),
            )
        }
        is Notice.Review -> Triple("📥", pluralStringResource(R.plurals.review_banner, n.count, n.count), stringResource(R.string.review_more_hint))
        is Notice.Habits -> Triple("🎯", pluralStringResource(R.plurals.notif_habit_title, n.names.size, n.names.size), n.names.joinToString(" · "))
    }
    AppCard(onOpen, modifier.testTag("notice_item"), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowIcon(icon, if (n.urgent) Tone.TERTIARY else Tone.SECONDARY)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = if (n.urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalIconButton(onClick = onClear, modifier = Modifier.testTag("notice_clear")) { Icon(Icons.Filled.Check, stringResource(R.string.notice_clear)) }
        }
    }
}
