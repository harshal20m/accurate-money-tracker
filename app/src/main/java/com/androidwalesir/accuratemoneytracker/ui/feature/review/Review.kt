package com.androidwalesir.accuratemoneytracker.ui.feature.review

import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.res.pluralStringResource
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.detection.AddResult
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import com.androidwalesir.accuratemoneytracker.ui.components.LabeledDivider
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectionStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ProjectRepository
import com.androidwalesir.accuratemoneytracker.detection.DetectionListenerService
import com.androidwalesir.accuratemoneytracker.detection.DetectionRepository
import com.androidwalesir.accuratemoneytracker.detection.SmsSupport
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.navigation.rememberNotificationPermission
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

// ---------------- Review inbox ----------------

data class ReviewUi(
    val loading: Boolean = true,
    val open: List<DetectedTransactionEntity> = emptyList(),
    val handled: List<DetectedTransactionEntity> = emptyList(),
    val accounts: Map<Long, AccountEntity> = emptyMap(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
    val projects: Map<Long, ProjectEntity> = emptyMap(),
    val detectionOn: Boolean = false,
    /** How many more messages reported each item. */
    val merged: Map<Long, Int> = emptyMap(),
)

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val repo: DetectionRepository,
    private val scheduler: WorkScheduler,
    private val transactions: TransactionRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    projects: ProjectRepository,
    prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
) : ViewModel() {
    val state: StateFlow<ReviewUi> = combine(
        repo.observeOpen(), repo.observeHandled(), accounts.observeActive(), categories.observeAll(),
        combine(projects.observeAll(), prefs.prefs, repo.observeMergedCounts()) { p, pr, m -> Triple(p, pr.detectionEnabled, m) },
    ) { open, handled, accts, cats, (ps, on, merged) ->
        ReviewUi(false, open, handled, accts.associateBy { it.id }, cats.associateBy { it.id }, ps.associateBy { it.id }, on, merged)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUi())

    /** Ids that could not be added as they are: the screen opens them for editing. */
    private val needsEdit = Channel<Long>(Channel.BUFFERED)
    val needsEditFlow = needsEdit.receiveAsFlow()

    fun canQuickAdd(d: DetectedTransactionEntity) = repo.canQuickAdd(d)

    fun add(id: Long) = viewModelScope.launch {
        val d = repo.get(id) ?: return@launch
        val money = Money(d.amountMinor, CurrencyCode(d.currency))
        when (val r = repo.accept(id)) {
            is AddResult.Added -> {
                scheduler.checkBudgetsSoon()
                val message = when (d.type) {
                    TransactionType.EXPENSE -> R.string.toast_added_expense
                    TransactionType.INCOME -> R.string.toast_added_income
                    TransactionType.TRANSFER -> R.string.toast_added_transfer
                }
                toasts.show(ToastKind.SAVED, message, money, d.type, detail = d.merchant, onUndo = {
                    transactions.delete(r.transactionId)
                    repo.reopen(id)
                    scheduler.checkBudgetsSoon()
                })
            }
            AddResult.Duplicate -> toasts.show(ToastKind.WARNING, R.string.toast_review_duplicate, money, d.type, detail = d.merchant)
            AddResult.AlreadyAdded -> Unit
            AddResult.NeedsEdit -> needsEdit.send(id)
        }
    }

    fun ignore(id: Long) = viewModelScope.launch {
        repo.ignore(id)
        toasts.show(ToastKind.DELETED, R.string.toast_ignored, detail = repo.get(id)?.merchant, onUndo = { repo.reopen(id) })
    }
    /** Removes handled items from the list (null = all); the transactions stay. */
    fun forget(id: Long?) = viewModelScope.launch {
        val undo = repo.forget(id?.let { setOf(it) })
        toasts.show(ToastKind.DELETED, if (id == null) R.string.toast_handled_cleared else R.string.toast_handled_removed, onUndo = undo)
    }
    fun separate(id: Long) = viewModelScope.launch { repo.separate(id) }
    fun reopen(id: Long) = viewModelScope.launch { repo.reopen(id) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(onBack: () -> Unit, onEdit: (Long) -> Unit, onSettings: () -> Unit, onFixWithAi: (Long) -> Unit = {}, vm: ReviewViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.needsEditFlow.collect(onEdit) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.review_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.detect_settings_title)) } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            if (!s.loading && s.open.isEmpty()) item {
                Column(width.padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (s.detectionOn) "📭" else "📨", style = MaterialTheme.typography.displayMedium)
                    Text(
                        stringResource(if (s.detectionOn) R.string.review_empty else R.string.review_empty_off),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!s.detectionOn) Button(onClick = onSettings) { Text(stringResource(R.string.detect_turn_on)) }
                }
            }
            items(s.open, key = { it.id }) { d ->
                ReviewCard(d, s, width, canAdd = vm.canQuickAdd(d), onAdd = { vm.add(d.id) }, onEdit = { onEdit(d.id) }, onIgnore = { vm.ignore(d.id) }, onFixWithAi = { onFixWithAi(d.id) }, onSeparate = { vm.separate(d.id) })
            }
            if (s.handled.isNotEmpty()) item {
                Column(width, horizontalAlignment = Alignment.End) {
                    LabeledDivider(stringResource(R.string.review_handled))
                    TextButton(onClick = { vm.forget(null) }, modifier = Modifier.padding(end = 16.dp).testTag("handled_clear")) { Text(stringResource(R.string.review_clear_handled)) }
                }
            }
            items(s.handled, key = { "h${it.id}" }) { d ->
                ListItem(
                    modifier = width,
                    headlineContent = { Text(titleOf(d), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(stringResource(if (d.status == DetectionStatus.ACCEPTED) R.string.review_added else R.string.review_ignored))
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (d.status == DetectionStatus.REJECTED) TextButton(onClick = { vm.reopen(d.id) }) { Text(stringResource(R.string.action_undo)) }
                            else Text(amountOf(d), color = colorOf(d))
                            IconButton(onClick = { vm.forget(d.id) }, modifier = Modifier.testTag("handled_delete")) {
                                Icon(Icons.Filled.Delete, stringResource(R.string.review_remove_handled), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ReviewCard(
    d: DetectedTransactionEntity, s: ReviewUi, modifier: Modifier, canAdd: Boolean,
    onAdd: () -> Unit, onEdit: () -> Unit, onIgnore: () -> Unit, onFixWithAi: () -> Unit, onSeparate: () -> Unit,
) {
    val res = LocalResources.current
    val locale = LocalFormatting.current.locale
    val time = Instant.ofEpochMilli(d.receivedAt).atZone(ZoneId.systemDefault())
    val whenText = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).format(time)
    AppCard(modifier.padding(horizontal = 16.dp, vertical = 6.dp).testTag("review_item")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RowIcon(
                    when (d.type) { TransactionType.INCOME -> "💰"; TransactionType.TRANSFER -> "🏧"; TransactionType.EXPENSE -> "💸" },
                    when (d.type) { TransactionType.INCOME -> Tone.PRIMARY; TransactionType.TRANSFER -> Tone.SECONDARY; TransactionType.EXPENSE -> Tone.ERROR },
                )
                Text(titleOf(d), Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(amountOf(d), style = MaterialTheme.typography.titleMedium, color = colorOf(d))
            }
            val account = d.accountId?.let(s.accounts::get)
            val to = d.toAccountId?.let(s.accounts::get)
            val category = d.categoryId?.let(s.categories::get)
            val project = d.projectId?.let(s.projects::get)
            Text(
                listOfNotNull(
                    account?.let { "${it.icon} ${it.name}".trim() } ?: stringResource(R.string.detect_account_unknown),
                    to?.let { "→ ${it.icon} ${it.name}".trim() },
                    category?.let { "${it.icon} ${categoryName(it, res)}".trim() },
                    project?.let { "${it.icon} ${it.name}".trim() },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "$whenText · " + stringResource(if (d.source == TransactionSource.SMS) R.string.review_from_sms else R.string.review_from_notification),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            s.merged[d.id]?.let { n ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "🔗 " + pluralStringResource(R.plurals.review_merged, n, n), Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onSeparate, modifier = Modifier.testTag("review_separate")) { Text(stringResource(R.string.review_separate)) }
                }
            }
            if (d.status == DetectionStatus.DUPLICATE) Text(stringResource(R.string.review_duplicate), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            else if (d.confidence < 70) Text(stringResource(R.string.review_check), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                // Without a recognised account or a category, "Add" opens the sheet so the user can fill them in.
                Button(onClick = if (canAdd) onAdd else onEdit, modifier = Modifier.testTag("review_add")) {
                    Text(stringResource(when {
                        !canAdd -> R.string.review_complete
                        d.status == DetectionStatus.DUPLICATE -> R.string.review_add_anyway
                        else -> R.string.detect_add
                    }))
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("review_edit")) { Text(stringResource(R.string.detect_edit)) }
                OutlinedButton(onClick = onFixWithAi, modifier = Modifier.testTag("review_ai")) { Text("✨ " + stringResource(R.string.review_fix_ai)) }
                TextButton(onClick = onIgnore, modifier = Modifier.testTag("review_ignore")) { Text(stringResource(R.string.detect_ignore)) }
            }
        }
    }
}

@Composable
private fun titleOf(d: DetectedTransactionEntity): String = d.merchant ?: stringResource(
    when (d.type) {
        TransactionType.INCOME -> R.string.review_money_in
        TransactionType.TRANSFER -> R.string.review_atm
        TransactionType.EXPENSE -> R.string.review_money_out
    }
)

@Composable
private fun amountOf(d: DetectedTransactionEntity): String {
    val m = LocalFormatting.current.money.format(Money(d.amountMinor, CurrencyCode(d.currency)))
    return when (d.type) {
        TransactionType.INCOME -> "+$m"
        TransactionType.EXPENSE -> "−$m"
        TransactionType.TRANSFER -> m
    }
}

@Composable
private fun colorOf(d: DetectedTransactionEntity) = when (d.type) {
    TransactionType.INCOME -> incomeColor()
    TransactionType.EXPENSE -> expenseColor()
    TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurface
}

/** The number of detections waiting, for the More badge and the calendar banner. */
@HiltViewModel
class ReviewCountViewModel @Inject constructor(repo: DetectionRepository) : ViewModel() {
    val count: StateFlow<Int> = repo.observeOpenCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}

// ---------------- Detection settings ----------------

data class DetectionSettingsUi(val enabled: Boolean = false, val sms: Boolean = false)

@HiltViewModel
class DetectionSettingsViewModel @Inject constructor(private val prefs: UserPrefsRepository) : ViewModel() {
    val state: StateFlow<DetectionSettingsUi> = prefs.prefs.map { DetectionSettingsUi(it.detectionEnabled, it.smsEnabled) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetectionSettingsUi())

    fun setEnabled(on: Boolean) = viewModelScope.launch {
        prefs.setDetectionEnabled(on)
        if (on) prefs.markSetupDone(SetupItem.DETECTION)
    }

    fun setSms(on: Boolean) = viewModelScope.launch { prefs.setSmsEnabled(on) }
}

/** Explains what is read before any permission is asked, then links to the system settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionSettingsScreen(onBack: () -> Unit, onReview: () -> Unit, vm: DetectionSettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askNotifications = rememberNotificationPermission()
    var access by remember { mutableStateOf(DetectionListenerService.isEnabled(context)) }
    var smsGranted by remember { mutableStateOf(smsGranted(context)) }
    LifecycleResumeEffect(Unit) {
        // Back from system settings: re-check what was granted.
        access = DetectionListenerService.isEnabled(context)
        smsGranted = smsGranted(context)
        onPauseOrDispose { }
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        smsGranted = granted
        vm.setSms(granted)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.detect_settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            AppCard(width.padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.detect_explain_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.detect_explain_1))
                    Text(stringResource(R.string.detect_explain_2))
                    Text(stringResource(R.string.detect_explain_3))
                }
            }
            ListItem(
                modifier = width.testTag("detect_toggle").toggleable(s.enabled, role = Role.Switch) { on ->
                    vm.setEnabled(on)
                    if (on) askNotifications()
                },
                headlineContent = { Text(stringResource(R.string.detect_enable)) },
                supportingContent = { Text(stringResource(R.string.detect_enable_hint)) },
                trailingContent = { Switch(s.enabled, null) },
            )
            if (s.enabled) {
                ListItem(
                    modifier = width.testTag("detect_access"),
                    headlineContent = { Text(stringResource(R.string.detect_access)) },
                    supportingContent = {
                        Text(stringResource(if (access) R.string.detect_access_on else R.string.detect_access_off))
                    },
                    trailingContent = {
                        TextButton(onClick = { context.startActivity(listenerSettingsIntent(context)) }) {
                            Text(stringResource(if (access) R.string.detect_access_manage else R.string.detect_access_allow))
                        }
                    },
                )
                if (!access) Text(
                    stringResource(R.string.detect_restricted_hint),
                    width.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (SmsSupport.AVAILABLE) ListItem(
                    modifier = width.testTag("detect_sms").toggleable(s.sms && smsGranted, role = Role.Switch) { on ->
                        if (!on) vm.setSms(false)
                        else if (smsGranted) vm.setSms(true)
                        else smsLauncher.launch(SmsSupport.PERMISSION)
                    },
                    headlineContent = { Text(stringResource(R.string.detect_sms)) },
                    supportingContent = { Text(stringResource(R.string.detect_sms_hint)) },
                    trailingContent = { Switch(s.sms && smsGranted, null) },
                )
                TextButton(onClick = onReview, modifier = Modifier.padding(16.dp)) { Text(stringResource(R.string.review_open)) }
            }
        }
    }
}

private fun smsGranted(context: android.content.Context) =
    SmsSupport.AVAILABLE && ContextCompat.checkSelfPermission(context, SmsSupport.PERMISSION) == PackageManager.PERMISSION_GRANTED

/** Straight to this app's switch on API 30+, otherwise the list of apps with notification access. */
private fun listenerSettingsIntent(context: android.content.Context): Intent =
    if (Build.VERSION.SDK_INT >= 30) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, DetectionListenerService.component(context).flattenToString())
    } else {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }
