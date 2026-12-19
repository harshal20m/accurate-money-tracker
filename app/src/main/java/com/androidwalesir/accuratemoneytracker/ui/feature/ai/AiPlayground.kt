package com.androidwalesir.accuratemoneytracker.ui.feature.ai

import com.androidwalesir.accuratemoneytracker.domain.CategoryKeywords
import com.androidwalesir.accuratemoneytracker.domain.DayEntryParser
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.AiEngine
import com.androidwalesir.accuratemoneytracker.ai.AiEval
import com.androidwalesir.accuratemoneytracker.ai.AiProviderId
import com.androidwalesir.accuratemoneytracker.ai.AiTasks
import com.androidwalesir.accuratemoneytracker.ai.AiTrace
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.detection.MessageParser
import com.androidwalesir.accuratemoneytracker.detection.ParseResult
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser
import com.androidwalesir.accuratemoneytracker.importer.MerchantCleaner
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.StatusPill
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** The jobs the playground can try, each with a sample input. */
enum class PlayTask(val icon: String, val title: Int, val hint: Int, val sample: String) {
    MESSAGE("📨", R.string.play_task_message, R.string.play_hint_message, "Your a/c no. XXXXX4321 is debited for Rs.1,250.00 on 03-12-26 at BLUE TOKAI COFFEE. Not you? Call 1800"),
    QUICK_ENTRY("⚡", R.string.play_task_quick, R.string.play_hint_quick, "spent 240 on lunch with team yesterday on credit card"),
    DAY("🗓️", R.string.play_task_day, R.string.play_hint_day, "coffee 120, lunch 350 with Raj on credit card and uber 240 yesterday. Got salary 50,000 in HDFC"),
    MERCHANTS("🏪", R.string.play_task_merchants, R.string.play_hint_merchants, "UPI/DR/634512345678/SWIGGY/YESB/swiggy@ybl\nUBER TRIP HELP.UBER.COM\nNEFT CR ACME CORP SALARY DEC"),
    SUMMARY("📝", R.string.play_task_summary, R.string.play_hint_summary, "Month: December 2026\nSpent: ₹42,300\nIncome: ₹85,000\nLast month spent: ₹38,900 (+9%)\nTop: Food & dining ₹12,400; Rent ₹15,000; Transport ₹4,100"),
}

/** One labelled value of a result; the label is a string resource. */
data class Field(val label: Int, val value: String)

data class PlayResult(
    val provider: AiProviderId,
    val stage: AiTrace.Stage,
    val millis: Long,
    val fields: List<Field>,
    val raw: String?,
    val error: String?,
)

data class PlayUi(
    val task: PlayTask = PlayTask.MESSAGE,
    val input: String = PlayTask.MESSAGE.sample,
    val ready: List<AiProviderId> = emptyList(),
    val provider: AiProviderId? = null,
    val running: Boolean = false,
    val rules: List<Field>? = null,
    val result: PlayResult? = null,
)

/**
 * A place to try the AI jobs on your own text: the rules' answer next to the chosen provider's, with the
 * validation outcome, timing and the raw reply. Uses sample categories and accounts, never your data.
 */
@HiltViewModel
class AiPlaygroundViewModel @Inject constructor(private val engine: AiEngine) : ViewModel() {
    private val _state = MutableStateFlow(PlayUi())
    val state: StateFlow<PlayUi> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val ready = engine.ready().map { it.id }
            _state.update { it.copy(ready = ready, provider = allowed(it.task, ready).firstOrNull()) }
        }
    }

    /** Bank messages never go to a cloud provider, here as everywhere else. */
    fun allowed(task: PlayTask, ready: List<AiProviderId> = _state.value.ready) =
        if (task == PlayTask.MESSAGE) ready.filter { it != AiProviderId.CLOUD } else ready

    fun setTask(t: PlayTask) {
        cancel()
        _state.update { it.copy(task = t, input = t.sample, rules = null, result = null, provider = it.provider?.takeIf { p -> p in allowed(t) } ?: allowed(t).firstOrNull()) }
    }

    fun setInput(text: String) = _state.update { it.copy(input = text) }
    fun useSample() = _state.update { it.copy(input = it.task.sample) }
    fun setProvider(p: AiProviderId) = _state.update { it.copy(provider = p) }

    fun run() {
        val s = _state.value
        if (s.input.isBlank()) return
        job?.cancel()
        _state.update { it.copy(rules = rules(s.task, s.input), result = null) }
        val id = s.provider?.takeIf { it in allowed(s.task) } ?: return
        job = viewModelScope.launch {
            _state.update { it.copy(running = true) }
            try {
                val result = when (s.task) {
                    PlayTask.MESSAGE -> engine.trace(engine.provider(id), AiTasks.message(s.input)).toResult(id) { o ->
                        val g = o.value ?: return@toResult listOf(Field(R.string.play_field_verdict, "—"))
                        listOfNotNull(
                            Field(R.string.play_field_amount, g.amount.toPlainString()),
                            g.currency?.let { Field(R.string.play_field_currency, it) },
                            Field(R.string.play_field_direction, if (g.debit) "debit" else "credit"),
                            g.merchant?.let { Field(R.string.play_field_merchant, it) },
                            g.last4?.let { Field(R.string.play_field_last4, it) },
                        )
                    }
                    PlayTask.QUICK_ENTRY -> engine.trace(engine.provider(id), AiTasks.quickEntry(s.input, LocalDate.now(), AiEval.categories, AiEval.accounts)).toResult(id) { g ->
                        listOfNotNull(
                            g.amount?.let { Field(R.string.play_field_amount, it.toPlainString()) },
                            g.date?.let { Field(R.string.play_field_date, it.toString()) },
                            g.category?.let { Field(R.string.play_field_category, it) },
                            g.account?.let { Field(R.string.play_field_account, it) },
                            g.note?.let { Field(R.string.play_field_note, it) },
                        )
                    }
                    PlayTask.DAY -> engine.trace(engine.provider(id), AiTasks.dayEntries(s.input, LocalDate.now(), AiEval.categories, AiEval.accounts)).toResult(id) { list ->
                        list.mapIndexed { i, g ->
                            Field(R.string.play_field_line, "${i + 1}. " + listOfNotNull(
                                (if (g.income) "+" else "−") + g.amount.toPlainString(), g.category, g.account, g.date?.toString(), g.note,
                            ).joinToString(" · "))
                        }
                    }
                    PlayTask.MERCHANTS -> {
                        val lines = lines(s.input)
                        engine.trace(engine.provider(id), AiTasks.merchants(lines, AiEval.categories)).toResult(id) { m ->
                            lines.indices.map { i ->
                                val g = m[i]
                                Field(R.string.play_field_line, "${i + 1}. " + listOfNotNull(g?.merchant, g?.category).joinToString(" · ").ifEmpty { "—" })
                            }
                        }
                    }
                    PlayTask.SUMMARY -> engine.trace(engine.provider(id), AiTasks.monthlySummary(s.input)).toResult(id) { listOf(Field(R.string.play_field_summary, it)) }
                }
                _state.update { it.copy(result = result) }
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.update { it.copy(running = false) }
    }

    private fun lines(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(AiTasks.CHUNK)

    private fun <T> AiTrace<T>.toResult(id: AiProviderId, fields: (T & Any) -> List<Field>) =
        PlayResult(id, stage, millis, value?.let(fields).orEmpty(), raw, error)

    /** What the built-in rules make of the same input, instantly and offline. */
    private fun rules(task: PlayTask, input: String): List<Field> = when (task) {
        PlayTask.MESSAGE -> when (val r = MessageParser.parse(input)) {
            is ParseResult.Transaction -> listOfNotNull(
                Field(R.string.play_field_amount, r.parsed.amount.toMajor().toPlainString()),
                Field(R.string.play_field_currency, r.parsed.amount.currency.code),
                Field(R.string.play_field_direction, if (r.parsed.type == TransactionType.INCOME) "credit" else "debit"),
                r.parsed.merchant?.let { Field(R.string.play_field_merchant, it) },
                r.parsed.last4?.let { Field(R.string.play_field_last4, it) },
                Field(R.string.play_field_confidence, "${r.parsed.confidence}"),
            )
            is ParseResult.Skipped -> listOf(Field(R.string.play_field_skipped, r.reason.name.lowercase().replace('_', ' ')))
        }
        PlayTask.QUICK_ENTRY -> {
            val cats = AiEval.categories.mapIndexed { i, n -> QuickEntryParser.NamedItem(i.toLong() + 1, listOf(n)) }
            val accts = AiEval.accounts.mapIndexed { i, n -> QuickEntryParser.AccountItem(i.toLong() + 1, n, if (i == 0) AccountType.CASH else AccountType.BANK) }
            val r = QuickEntryParser.parse(input, LocalDate.now(), cats, accts)
            listOfNotNull(
                r.amount?.let { Field(R.string.play_field_amount, it.toPlainString()) },
                r.date?.let { Field(R.string.play_field_date, it.toString()) },
                r.categoryId?.let { Field(R.string.play_field_category, AiEval.categories[it.toInt() - 1]) },
                r.accountId?.let { Field(R.string.play_field_account, AiEval.accounts[it.toInt() - 1]) },
                r.note?.let { Field(R.string.play_field_note, it) },
            ).ifEmpty { listOf(Field(R.string.play_field_verdict, "—")) }
        }
        PlayTask.DAY -> {
            val keys = mapOf("Food & dining" to "restaurants", "Groceries" to "groceries", "Transport" to "taxi", "Shopping" to "shopping",
                "Bills & utilities" to "utilities", "Salary" to "salary", "Entertainment" to "entertainment")
            val cats = AiEval.categories.mapIndexed { i, n -> QuickEntryParser.NamedItem(i.toLong() + 1, listOf(n) + (keys[n]?.let { CategoryKeywords.byKey[it] } ?: emptyList())) }
            val accts = AiEval.accounts.mapIndexed { i, n -> QuickEntryParser.AccountItem(i.toLong() + 1, n, if (i == 0) AccountType.CASH else if (i == 2) AccountType.CREDIT_CARD else AccountType.BANK) }
            val income = setOf(AiEval.categories.indexOf("Salary").toLong() + 1)
            DayEntryParser.parse(input, LocalDate.now(), cats, accts, income).mapIndexed { i, d ->
                Field(R.string.play_field_line, "${i + 1}. " + listOfNotNull(
                    (if (d.type == TransactionType.INCOME) "+" else "−") + (d.amount?.toPlainString() ?: "?"),
                    d.categoryId?.let { AiEval.categories[it.toInt() - 1] }, d.accountId?.let { AiEval.accounts[it.toInt() - 1] },
                    d.date?.toString(), d.note,
                ).joinToString(" · "))
            }.ifEmpty { listOf(Field(R.string.play_field_verdict, "—")) }
        }
        PlayTask.MERCHANTS -> lines(input).mapIndexed { i, l -> Field(R.string.play_field_line, "${i + 1}. " + MerchantCleaner.clean(l)) }
        PlayTask.SUMMARY -> listOf(Field(R.string.play_field_summary, "—"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiPlaygroundScreen(onBack: () -> Unit, onSettings: () -> Unit, vm: AiPlaygroundViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.play_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()

            // Task picker.
            Row(width.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayTask.entries.forEach { t ->
                    FilterChip(
                        selected = s.task == t, onClick = { vm.setTask(t) },
                        label = { Text(t.icon + "  " + stringResource(t.title)) },
                        modifier = Modifier.testTag("play_task_${t.name.lowercase()}"),
                    )
                }
            }

            PlayCard(width, s.task.icon, stringResource(s.task.title)) {
                Text(stringResource(s.task.hint), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    s.input, vm::setInput,
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().heightIn(min = 120.dp).testTag("play_input"),
                    label = { Text(stringResource(R.string.play_input)) },
                    shape = RoundedCornerShape(20.dp),
                )
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = vm::useSample) { Text(stringResource(R.string.play_sample)) }
                    TextButton(onClick = { vm.setInput("") }) { Text(stringResource(R.string.play_clear)) }
                }
            }

            // Provider picker.
            val allowed = vm.allowed(s.task, s.ready)
            PlayCard(width, "🤖", stringResource(R.string.play_provider)) {
                if (allowed.isEmpty()) {
                    Text(
                        stringResource(if (s.ready.isEmpty()) R.string.play_no_provider else R.string.play_no_on_device),
                        Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onSettings, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.play_open_settings)) }
                } else {
                    Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        allowed.forEach { p ->
                            FilterChip(selected = s.provider == p, onClick = { vm.setProvider(p) }, label = { Text(stringResource(p.labelRes())) })
                        }
                    }
                    if (s.task == PlayTask.MESSAGE && AiProviderId.CLOUD in s.ready) {
                        Text(stringResource(R.string.play_message_on_device), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (s.provider == AiProviderId.CLOUD) {
                        Text(stringResource(R.string.play_cloud_note), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }

            Row(width.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = vm::run, enabled = !s.running && s.input.isNotBlank(), modifier = Modifier.weight(1f).height(56.dp).testTag("play_run")) {
                    Text("▶  " + stringResource(if (allowed.isEmpty()) R.string.play_run_rules else R.string.play_run))
                }
                if (s.running) OutlinedButton(onClick = vm::cancel, modifier = Modifier.height(56.dp)) { Text(stringResource(R.string.action_cancel)) }
            }
            if (s.running) LinearProgressIndicator(width.padding(horizontal = 24.dp))

            s.rules?.let { fields ->
                PlayCard(width, "⚙️", stringResource(R.string.ai_rules), stringResource(R.string.play_instant) to Tone.SECONDARY, Modifier.testTag("play_rules")) {
                    FieldList(fields)
                }
            }
            s.result?.let { r -> ResultCard(width, r) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ResultCard(width: Modifier, r: PlayResult) {
    var showRaw by rememberSaveable(r) { mutableStateOf(r.stage != AiTrace.Stage.OK) }
    val (label, tone) = when (r.stage) {
        AiTrace.Stage.OK -> R.string.play_stage_ok to Tone.PRIMARY
        AiTrace.Stage.REJECTED -> R.string.play_stage_rejected to Tone.ERROR
        AiTrace.Stage.NO_JSON -> R.string.play_stage_no_json to Tone.ERROR
        AiTrace.Stage.TIMEOUT -> R.string.play_stage_timeout to Tone.ERROR
        AiTrace.Stage.ERROR -> R.string.play_stage_error to Tone.ERROR
    }
    PlayCard(
        width, "✨", stringResource(r.provider.labelRes()) + " · " + stringResource(R.string.play_seconds, r.millis / 1000.0),
        stringResource(label) to tone, Modifier.testTag("play_result"),
    ) {
        if (r.fields.isNotEmpty()) FieldList(r.fields)
        r.error?.let { Text(it, Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        if (r.stage == AiTrace.Stage.REJECTED) {
            Text(stringResource(R.string.play_rejected_why), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (r.raw != null) {
            TextButton(onClick = { showRaw = !showRaw }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(if (showRaw) R.string.play_hide_raw else R.string.play_show_raw))
            }
            AnimatedVisibility(showRaw) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    SelectionContainer {
                        Text(r.raw, Modifier.padding(12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldList(fields: List<Field>) {
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        fields.forEach { f ->
            Row {
                Text(stringResource(f.label), Modifier.widthIn(min = 96.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(f.value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun PlayCard(
    width: Modifier,
    icon: String,
    title: String,
    status: Pair<String, Tone>? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = width.padding(horizontal = 16.dp, vertical = 6.dp).animateContentSize().then(modifier),
    ) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                RowIcon(icon, status?.second ?: Tone.TERTIARY)
                Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (status != null) StatusPill(status.first, status.second)
            }
            GroupDivider(inset = false)
            content()
        }
    }
}

private fun AiProviderId.labelRes() = when (this) {
    AiProviderId.NANO -> R.string.ai_nano
    AiProviderId.LOCAL -> R.string.ai_local
    AiProviderId.CLOUD -> R.string.ai_cloud
}
