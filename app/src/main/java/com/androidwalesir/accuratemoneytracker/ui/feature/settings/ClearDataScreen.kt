package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.AiKeyStore
import com.androidwalesir.accuratemoneytracker.backup.CloudBackupRepository
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.dao.DayCount
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ClearDataRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.domain.ClearData
import com.androidwalesir.accuratemoneytracker.domain.LoanMath
import com.androidwalesir.accuratemoneytracker.notification.Notifications
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.ChatHistory
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class ClearBy { MONTHS, WEEKS, DAYS }

/** Some days shown as one line. [days] are the ones with entries. */
data class ClearGroup(val start: LocalDate, val days: List<Int>, val count: Int, val spentMinor: Long)

data class ClearReview(
    /** The days it was worked out for: exactly these are cleared. */
    val days: Set<Int>,
    val plan: ClearData.Plan, val openLoansToo: Boolean, val keepBalances: Boolean,
    /** Accounts that change when the balances aren't kept, with their balance afterwards. */
    val accounts: List<Pair<AccountWithBalance, Long>>, val withNow: Boolean, val cloud: Boolean,
)

/** Everything that would be erased. [owed]: open loans by person. */
data class EraseReview(val entries: Int, val accounts: Int, val owed: List<LoanMath.Open>, val cloud: Boolean)

data class ClearUi(
    val loading: Boolean = true, val groups: List<ClearGroup> = emptyList(), val by: ClearBy = ClearBy.MONTHS,
    /** Days, whatever they were chosen by, so switching between months and weeks keeps the choice. */
    val selected: Set<Int> = emptySet(), val selectedEntries: Int = 0,
    val oldest: LocalDate? = null, val today: LocalDate = LocalDate.now(), val base: CurrencyCode? = null,
)

@HiltViewModel
class ClearDataViewModel @Inject constructor(
    private val repo: ClearDataRepository,
    private val accounts: AccountRepository,
    private val lending: LendRepository,
    private val prefs: UserPrefsRepository,
    private val cloud: CloudBackupRepository,
    private val keys: AiKeyStore,
    private val chats: ChatHistory,
    private val scheduler: WorkScheduler,
    private val toasts: ToastCenter,
    @param:ApplicationContext private val context: android.content.Context,
    private val clock: Clock,
) : ViewModel() {
    private val by = MutableStateFlow(ClearBy.MONTHS)
    private val selected = MutableStateFlow<Set<Int>>(emptySet())

    val state: StateFlow<ClearUi> = combine(repo.observeDays(), by, selected, prefs.prefs) { days, by, sel, p ->
        val here = days.mapTo(HashSet()) { it.day }
        val chosen = sel.filterTo(HashSet()) { it in here }
        ClearUi(
            false, group(days, by, BudgetRepository.firstDay(p)), by, chosen, days.sumOf { if (it.day in chosen) it.count else 0 },
            days.lastOrNull()?.let { DayKey.toDate(it.day) }, LocalDate.now(clock), p.baseCurrency,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClearUi())

    private val _review = MutableStateFlow<ClearReview?>(null)
    val review: StateFlow<ClearReview?> = _review
    private val _erase = MutableStateFlow<EraseReview?>(null)
    val erase: StateFlow<EraseReview?> = _erase
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private fun group(days: List<DayCount>, by: ClearBy, first: DayOfWeek): List<ClearGroup> = days.groupBy {
        val d = DayKey.toDate(it.day)
        when (by) {
            ClearBy.MONTHS -> d.withDayOfMonth(1)
            ClearBy.WEEKS -> Periods.weekContaining(d, first).start
            ClearBy.DAYS -> d
        }
    }.map { (start, l) -> ClearGroup(start, l.map { it.day }, l.sumOf { it.count }, l.sumOf { it.spentMinor }) }

    fun setBy(b: ClearBy) { by.value = b }
    fun toggle(g: ClearGroup) = selected.update { s -> if (s.containsAll(g.days)) s - g.days.toSet() else s + g.days }
    fun clearSelection() { selected.value = emptySet() }

    /** Everything before [date], in place of what was chosen. */
    fun olderThan(date: LocalDate) = viewModelScope.launch {
        selected.value = repo.observeDays().first().map { it.day }.filter { it < DayKey.of(date) }.toSet()
    }

    fun review(openLoansToo: Boolean = false, keepBalances: Boolean = true) = viewModelScope.launch {
        val days = state.value.selected.ifEmpty { return@launch }
        val plan = repo.plan(days, openLoansToo)
        val month = LocalDate.now(clock).withDayOfMonth(1)
        _review.value = ClearReview(
            days, plan, openLoansToo, keepBalances,
            accounts.observeWithBalances(includeArchived = true).first().mapNotNull { a -> plan.moved[a.account.id]?.let { a to a.balanceMinor - it } },
            withNow = days.any { DayKey.toDate(it).withDayOfMonth(1) == month }, cloud = prefs.prefs.first().cloud.enabled,
        )
    }

    fun close() { if (!_busy.value) { _review.value = null; _erase.value = null } }

    fun clear() {
        val r = _review.value ?: return
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            // Leaving the screen must not stop it halfway.
            withContext(NonCancellable) {
                val done = repo.clear(r.days, r.openLoansToo, r.keepBalances)
                scheduler.checkBudgetsSoon()
                scheduler.refreshWidgets()
                toasts.show(ToastKind.DELETED, R.string.clear_done, detail = context.resources.getQuantityString(R.plurals.clear_entries, done.entries, done.entries))
            }
            selected.value = emptySet()
            _review.value = null
            _busy.value = false
        }
    }

    fun reviewErase() = viewModelScope.launch {
        _erase.value = EraseReview(
            repo.observeDays().first().sumOf { it.count }, accounts.observeWithBalances(includeArchived = true).first().size,
            LoanMath.open(lending.observeLoans().first()), prefs.prefs.first().cloud.enabled,
        )
    }

    fun eraseEverything() {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            // The settings go last: without them the app shows the setup, and this screen is gone.
            withContext(NonCancellable) {
                // Before anything else, or the next backup would be an empty one.
                if (prefs.prefs.first().cloud.enabled) withTimeoutOrNull(8_000) { cloud.disable() }
                scheduler.setCloudBackup(false, weekly = false, wifiOnly = true)
                runCatching { keys.clear() }
                chats.startNew()
                Notifications.cancelAll(context)
                repo.eraseEverything()
                scheduler.refreshWidgets()
            }
            _busy.value = false
        }
    }
}

/** Settings → Clear data: choose what isn't needed any more, see what that means, delete it for good. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClearDataScreen(onBack: () -> Unit, vm: ClearDataViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val review by vm.review.collectAsStateWithLifecycle()
    val erase by vm.erase.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val f = LocalFormatting.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.clear_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = { if (s.selected.isNotEmpty()) TextButton(onClick = vm::clearSelection) { Text(stringResource(R.string.clear_none)) } },
            )
        },
        bottomBar = {
            if (s.selected.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pluralStringResource(R.plurals.clear_chosen, s.selectedEntries, s.selectedEntries), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Button(onClick = { vm.review() }, modifier = Modifier.testTag("clear_review")) { Text(stringResource(R.string.action_continue)) }
                }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            item {
                Column(width.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.clear_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val older = listOf(3L to R.string.clear_older_3m, 6L to R.string.clear_older_6m, 12L to R.string.clear_older_1y, 24L to R.string.clear_older_2y)
                        .map { (m, label) -> s.today.minusMonths(m) to label }.filter { (d, _) -> s.oldest?.isBefore(d) == true }
                    if (older.isNotEmpty()) {
                        Text(stringResource(R.string.clear_older), style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            older.forEach { (d, label) ->
                                SuggestionChip(onClick = { vm.olderThan(d) }, label = { Text(stringResource(label)) }, modifier = Modifier.testTag("clear_older"))
                            }
                        }
                    }
                    if (s.groups.isNotEmpty()) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf(R.string.clear_by_month, R.string.clear_by_week, R.string.clear_by_day).forEachIndexed { i, label ->
                            SegmentedButton(
                                selected = s.by.ordinal == i, onClick = { vm.setBy(ClearBy.entries[i]) }, shape = SegmentedButtonDefaults.itemShape(i, 3),
                                modifier = Modifier.testTag("clear_by_$i"),
                            ) { Text(stringResource(label)) }
                        }
                    }
                    if (!s.loading && s.groups.isEmpty()) Text(stringResource(R.string.clear_empty), style = MaterialTheme.typography.titleMedium)
                }
            }
            items(s.groups, key = { "${s.by}${it.start}" }) { g ->
                val n = g.days.count { it in s.selected }
                val check = if (n == 0) ToggleableState.Off else if (n == g.days.size) ToggleableState.On else ToggleableState.Indeterminate
                AppCard(
                    // The card is the tick box, for screen readers too: they say its text and state together.
                    { vm.toggle(g) },
                    width.padding(horizontal = 16.dp, vertical = 4.dp).testTag("clear_group").semantics { toggleableState = check; role = Role.Checkbox },
                    colors = CardDefaults.cardColors(containerColor = if (n > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TriStateCheckbox(check, onClick = null, Modifier.padding(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(groupTitle(g, s.by), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(pluralStringResource(R.plurals.clear_entries, g.count, g.count), style = MaterialTheme.typography.bodySmall)
                        }
                        s.base?.takeIf { g.spentMinor > 0 }?.let {
                            Text(stringResource(R.string.clear_spent, f.money.format(Money(g.spentMinor, it))), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            item {
                AppCard(width.padding(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("⚠️ " + stringResource(R.string.erase_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                        Text(stringResource(R.string.erase_hint), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(
                            onClick = { vm.reviewErase() }, modifier = Modifier.testTag("erase_open"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text(stringResource(R.string.erase_button)) }
                    }
                }
            }
        }
    }
    review?.let { ReviewSheet(it, busy, vm) }
    erase?.let { EraseDialog(it, busy, vm) }
}

@Composable
private fun groupTitle(g: ClearGroup, by: ClearBy): String {
    val locale = LocalFormatting.current.locale
    return when (by) {
        ClearBy.MONTHS -> DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(g.start)
        ClearBy.WEEKS -> DateTimeFormatter.ofPattern("d MMM", locale).format(g.start) + " – " + DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(g.start.plusDays(6))
        ClearBy.DAYS -> localizedDate(FormatStyle.FULL, locale).format(g.start)
    }
}

/** One consequence, in plain words. */
@Composable
private fun Effect(icon: String, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(icon)
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun ReviewSheet(r: ClearReview, busy: Boolean, vm: ClearDataViewModel) {
    val f = LocalFormatting.current.money
    // Said again whenever something about it changes.
    var sure by rememberSaveable(r.openLoansToo, r.keepBalances) { mutableStateOf(false) }
    val p = r.plan
    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = vm::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.semantics { testTagsAsResourceId = true }.testTag("clear_sheet").verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(pluralStringResource(R.plurals.clear_question, p.entries, p.entries), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Effect("🗑️", stringResource(R.string.clear_effect_gone))
            if (r.withNow) Effect("📅", stringResource(R.string.clear_effect_now))
            if (p.settledGone > 0) Effect("🤝", pluralStringResource(R.plurals.clear_effect_settled, p.settledGone, p.settledGone))
            if (p.openStay > 0) Effect("✋", pluralStringResource(R.plurals.clear_effect_open_stay, p.openStay, p.openStay))
            if (p.settledStay > 0) Effect("🔗", pluralStringResource(R.plurals.clear_effect_settled_stay, p.settledStay, p.settledStay))
            if (p.openGone > 0) Effect("❗", pluralStringResource(R.plurals.clear_effect_open_gone, p.openGone, p.openGone))
            if (p.openStay + p.openGone > 0) Toggle(stringResource(R.string.clear_open_too), r.openLoansToo, "clear_open_loans") { vm.review(it, r.keepBalances) }
            if (r.accounts.isNotEmpty()) {
                Toggle(stringResource(R.string.clear_keep_balances), r.keepBalances, "clear_keep_balances") { vm.review(r.openLoansToo, it) }
                if (r.keepBalances) Text(stringResource(R.string.clear_keep_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else r.accounts.forEach { (a, then) ->
                    val c = CurrencyCode(a.account.currency)
                    Text(
                        "${a.account.icon} ${a.account.name}: ${f.format(Money(a.balanceMinor, c))} → ${f.format(Money(then, c))}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Effect("📊", stringResource(R.string.clear_effect_charts))
            Effect("📄", stringResource(R.string.clear_effect_import))
            if (r.cloud) Effect("☁️", stringResource(R.string.clear_effect_cloud))
            Effect("✅", stringResource(R.string.clear_effect_stays))
            BackupFirstButton()
            Row(Modifier.fillMaxWidth().toggleable(sure, role = Role.Checkbox) { sure = it }.testTag("clear_sure"), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(sure, null, Modifier.padding(12.dp))
                Text(stringResource(R.string.clear_sure), style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = vm::clear, enabled = sure && !busy && !p.isEmpty, modifier = Modifier.fillMaxWidth().testTag("clear_confirm"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(pluralStringResource(R.plurals.clear_delete, p.entries, p.entries)) }
            TextButton(onClick = vm::close, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_cancel)) }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) =
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleSmall)
        Switch(on, null)
    }

/** Erasing everything needs a typed word, so no quick tap can do it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun EraseDialog(e: EraseReview, busy: Boolean, vm: ClearDataViewModel) {
    val f = LocalFormatting.current.money
    var typed by remember { mutableStateOf("") }
    val word = stringResource(R.string.erase_word)
    AskDialog(
        onDismissRequest = vm::close,
        emoji = "🗑️", danger = true,
        title = { Text(stringResource(R.string.erase_question)) },
        text = {
            Column(Modifier.semantics { testTagsAsResourceId = true }.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Effect("🗑️", stringResource(R.string.erase_effect_all, pluralStringResource(R.plurals.clear_entries, e.entries, e.entries), pluralStringResource(R.plurals.backup_accounts, e.accounts, e.accounts)))
                if (e.owed.isNotEmpty()) {
                    val names = e.owed.map { o ->
                        "• " + stringResource(if (o.net >= 0) R.string.notif_loan_lent else R.string.notif_loan_borrowed, o.name, f.format(Money(abs(o.net), CurrencyCode(o.currency))))
                    }
                    Effect("🤝", (listOf(stringResource(R.string.erase_effect_loans)) + names).joinToString("\n"))
                }
                Effect("⚙️", stringResource(R.string.erase_effect_settings))
                if (e.cloud) Effect("☁️", stringResource(R.string.erase_effect_cloud))
                Effect("✅", stringResource(R.string.erase_effect_stays))
                BackupFirstButton()
                Text(stringResource(R.string.erase_type, word), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(typed, { typed = it }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("erase_word"))
            }
        },
        confirmButton = {
            Box(Modifier.semantics { testTagsAsResourceId = true }) {
                Button(
                    onClick = vm::eraseEverything, enabled = !busy && typed.trim().equals(word, ignoreCase = true), modifier = Modifier.testTag("erase_confirm"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) { Text(stringResource(R.string.erase_button)) }
            }
        },
        dismissButton = { AskDismiss(onClick = vm::close, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
    )
}
