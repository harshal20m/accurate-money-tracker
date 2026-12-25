package com.androidwalesir.accuratemoneytracker.ui.feature.importer

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.SavedStateHandle
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.AiEngine
import com.androidwalesir.accuratemoneytracker.ai.AiTasks
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportBatchEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ReconciliationResult
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.importer.ColumnMapping
import com.androidwalesir.accuratemoneytracker.importer.ColumnRole
import com.androidwalesir.accuratemoneytracker.importer.Headers
import com.androidwalesir.accuratemoneytracker.importer.ImportRepository
import com.androidwalesir.accuratemoneytracker.importer.ImportRow
import com.androidwalesir.accuratemoneytracker.importer.LoadedFile
import com.androidwalesir.accuratemoneytracker.importer.ParsedStatement
import com.androidwalesir.accuratemoneytracker.importer.PdfLineParser
import com.androidwalesir.accuratemoneytracker.importer.RawTable
import com.androidwalesir.accuratemoneytracker.importer.Reconciler
import com.androidwalesir.accuratemoneytracker.importer.Reconciliation
import com.androidwalesir.accuratemoneytracker.importer.StatementParser
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

enum class ImportStep { PICK, MAPPING, PREVIEW, DONE }

data class ImportUi(
    val step: ImportStep = ImportStep.PICK,
    val accounts: List<AccountEntity> = emptyList(),
    val accountId: Long? = null,
    val fileName: String = "",
    val busy: Boolean = false,
    /** A file problem to show on the pick step. */
    val error: LoadedFile.Reason? = null,
    val noRows: Boolean = false,
    val password: LoadedFile.NeedsPassword? = null,
    val table: RawTable? = null,
    val mapping: ColumnMapping? = null,
    val templateId: String? = null,
    val templateName: String? = null,
    val rows: List<ImportRow> = emptyList(),
    val reconciliation: Reconciliation? = null,
    val skippedLines: Int = 0,
    val categories: List<CategoryEntity> = emptyList(),
    val aiAvailable: Boolean = false,
    /** AI progress: (done, total) while it runs. */
    val aiProgress: Pair<Int, Int>? = null,
    /** Result line after an AI run (string res), or null. */
    val aiMessage: Int? = null,
    val doneBatchId: Long? = null,
    val doneCount: Int = 0,
)

@HiltViewModel
class ImportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    /** Holds the chosen account: Android may close the app behind the file picker, and the entries must not land in another one. */
    private val handle: SavedStateHandle,
    private val repo: ImportRepository,
    private val ai: AiEngine,
    accounts: AccountDao,
    private val prefs: UserPrefsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ImportUi(accountId = handle["account"]))
    val state: StateFlow<ImportUi> = _state.asStateFlow()
    val batches: StateFlow<List<ImportBatchEntity>> = repo.batches().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Kept only to retry with a password; dropped when the import ends. */
    private var uri: Uri? = null
    private var aiJob: Job? = null

    init {
        viewModelScope.launch {
            accounts.observeActive().collect { list ->
                // Cash has no bank statement.
                val first = list.firstOrNull { it.type != AccountType.CASH } ?: list.firstOrNull()
                _state.update { s -> s.copy(accounts = list, accountId = s.accountId?.takeIf { id -> list.any { it.id == id } } ?: first?.id) }
            }
        }
        viewModelScope.launch {
            val cats = repo.categories()
            val available = ai.isAvailable()
            _state.update { it.copy(categories = cats, aiAvailable = available) }
        }
    }

    private val account get() = _state.value.let { s -> s.accounts.firstOrNull { it.id == s.accountId } }

    private suspend fun dayFirst(): Boolean {
        val region = prefs.prefs.first().region
        val locale = if (region.isNotBlank()) Locale.Builder().setLanguage("en").setRegion(region).build() else Locale.getDefault()
        val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale)
        return pattern.indexOf('d') < pattern.indexOf('M')
    }

    fun selectAccount(id: Long) {
        handle["account"] = id
        _state.update { it.copy(accountId = id) }
    }

    fun open(uri: Uri, password: String? = null) {
        this.uri = uri
        _state.update { it.copy(busy = true, error = null, noRows = false, password = null) }
        viewModelScope.launch {
            _state.first { it.accounts.isNotEmpty() } // not read yet after such a restart
            when (val f = repo.load(uri, password)) {
                is LoadedFile.Failed -> _state.update { it.copy(busy = false, error = f.reason) }
                is LoadedFile.NeedsPassword -> _state.update { it.copy(busy = false, password = f) }
                is LoadedFile.PdfText -> {
                    val parsed = PdfLineParser.parse(f.text, dayFirst())
                    showPreview(f.name, parsed, templateId = "pdf")
                }
                is LoadedFile.Table -> {
                    val match = repo.match(f.table)
                    if (match != null) {
                        _state.update { it.copy(table = f.table, mapping = match.second, templateId = match.first.id, templateName = match.first.name) }
                        showPreview(f.name, StatementParser.parse(f.table, match.second, dayFirst()), match.first.id)
                    } else {
                        val guess = Headers.guess(f.table, dayFirst()) ?: ColumnMapping(headerRow = 0, date = -1, description = -1)
                        _state.update { it.copy(busy = false, step = ImportStep.MAPPING, fileName = f.name, table = f.table, mapping = guess, templateId = null, templateName = null) }
                    }
                }
            }
        }
    }

    fun retryWithPassword(password: String) {
        uri?.let { open(it, password) }
    }

    fun cancelPassword() {
        uri = null
        _state.update { it.copy(password = null) }
    }

    private suspend fun showPreview(name: String, parsed: ParsedStatement, templateId: String?) {
        val acct = account ?: return
        val rows = repo.prepare(parsed, acct)
        if (rows.isEmpty()) {
            _state.update { it.copy(busy = false, noRows = true, step = if (it.table != null && it.step == ImportStep.MAPPING) ImportStep.MAPPING else ImportStep.PICK) }
            return
        }
        _state.update {
            it.copy(
                busy = false, step = ImportStep.PREVIEW, fileName = name, rows = rows, templateId = templateId,
                reconciliation = Reconciler.check(parsed), skippedLines = parsed.skipped, aiMessage = null,
            )
        }
    }

    // ---- Mapping ----

    fun setHeaderRow(row: Int) = _state.update { s ->
        val t = s.table ?: return@update s
        s.copy(mapping = (s.mapping ?: ColumnMapping(0, -1, -1)).copy(headerRow = row.coerceIn(0, (t.rows.size - 2).coerceAtLeast(0))))
    }

    fun setRole(col: Int, role: ColumnRole) = _state.update { s -> s.copy(mapping = s.mapping?.withRole(col, role)) }

    fun flipSign() = _state.update { s ->
        s.copy(mapping = s.mapping?.let { it.copy(sign = if (it.sign == com.androidwalesir.accuratemoneytracker.importer.AmountSign.NEGATIVE_IS_DEBIT) com.androidwalesir.accuratemoneytracker.importer.AmountSign.POSITIVE_IS_DEBIT else com.androidwalesir.accuratemoneytracker.importer.AmountSign.NEGATIVE_IS_DEBIT) })
    }

    fun suggestMapping() {
        val s = _state.value
        val table = s.table ?: return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update { it.copy(aiProgress = 0 to 1, aiMessage = null) }
            val answer = ai.run(AiTasks.columnMapping(table, s.mapping?.headerRow ?: 0, dayFirst()))
            _state.update {
                if (answer != null) it.copy(mapping = answer.value, aiProgress = null, aiMessage = R.string.import_ai_mapping_done)
                else it.copy(aiProgress = null, aiMessage = R.string.import_ai_failed)
            }
        }
    }

    fun confirmMapping(saveAs: String?) {
        val s = _state.value
        val table = s.table ?: return
        val m = s.mapping?.takeIf { it.isUsable } ?: return
        _state.update { it.copy(busy = true, noRows = false) }
        viewModelScope.launch {
            val format = m.dateFormat ?: com.androidwalesir.accuratemoneytracker.importer.DateParsing.detect(
                (m.headerRow + 1 until table.rows.size).map { table.cell(it, m.date) }, dayFirst(),
            )
            val mapping = m.copy(dateFormat = format)
            val template = saveAs?.trim()?.takeIf { it.isNotEmpty() }?.let { repo.saveTemplate(it, table, mapping) }
            _state.update { it.copy(mapping = mapping, templateName = template?.name ?: it.templateName) }
            showPreview(s.fileName, StatementParser.parse(table, mapping, dayFirst()), template?.id)
        }
    }

    fun editMapping() = _state.update { it.copy(step = if (it.table != null) ImportStep.MAPPING else it.step) }

    // ---- Preview ----

    fun toggle(index: Int) = updateRow(index) { it.copy(include = !it.include) }
    fun setAll(include: Boolean) = _state.update { s -> s.copy(rows = s.rows.map { it.copy(include = include) }) }
    fun edit(index: Int, merchant: String, categoryId: Long?) = updateRow(index) {
        it.copy(merchant = merchant.trim().ifEmpty { it.merchant }, categoryId = categoryId ?: it.categoryId, aiSuggested = false)
    }

    private fun updateRow(index: Int, f: (ImportRow) -> ImportRow) = _state.update { s -> s.copy(rows = s.rows.map { if (it.index == index) f(it) else it }) }

    /** Merchant names and categories from the AI engine, in small chunks, with progress; cancel any time. */
    fun suggestCategories() {
        val s = _state.value
        val cats = s.categories.filter { !it.isArchived }
        val names = cats.associateBy { com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName(it, context.resources) }
        val fallbackExpense = repo.fallbackCategory(false, cats)
        val fallbackIncome = repo.fallbackCategory(true, cats)
        // Only rows still on the fallback category: learned merchant categories stay.
        val targets = s.rows.filter { it.include && it.categoryId == (if (it.amountMinor > 0) fallbackIncome else fallbackExpense) }
        if (targets.isEmpty()) {
            _state.update { it.copy(aiMessage = R.string.import_ai_nothing) }
            return
        }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            val chunks = targets.chunked(AiTasks.CHUNK)
            var changed = 0
            _state.update { it.copy(aiProgress = 0 to targets.size, aiMessage = null) }
            chunks.forEachIndexed { ci, chunk ->
                // Long digit runs are references or account numbers, never part of a merchant name.
                val descriptions = chunk.map { it.description.replace(Regex("\\d{5,}"), "#") }
                val answer = ai.run(AiTasks.merchants(descriptions, names.keys.toList()))
                answer?.value?.forEach { (i, g) ->
                    val row = chunk.getOrNull(i) ?: return@forEach
                    val type = if (row.amountMinor > 0) CategoryType.INCOME else CategoryType.EXPENSE
                    val cat = g.category?.let { names[it] }?.takeIf { it.type == type }
                    if (cat != null || g.merchant != null) {
                        changed++
                        updateRow(row.index) { r -> r.copy(merchant = g.merchant ?: r.merchant, categoryId = cat?.id ?: r.categoryId, aiSuggested = true) }
                    }
                }
                _state.update { it.copy(aiProgress = minOf((ci + 1) * AiTasks.CHUNK, targets.size) to targets.size) }
            }
            _state.update { it.copy(aiProgress = null, aiMessage = if (changed > 0) R.string.import_ai_categories_done else R.string.import_ai_failed) }
        }
    }

    fun cancelAi() {
        aiJob?.cancel()
        _state.update { it.copy(aiProgress = null) }
    }

    fun commit() {
        val s = _state.value
        val acct = account ?: return
        if (s.busy || s.rows.none { it.include }) return
        aiJob?.cancel()
        _state.update { it.copy(busy = true, aiProgress = null) }
        viewModelScope.launch {
            val (batchId, count) = repo.commit(s.fileName, s.templateId, acct, s.rows, s.reconciliation?.result ?: ReconciliationResult.UNKNOWN)
            uri = null
            _state.update { it.copy(busy = false, step = ImportStep.DONE, doneBatchId = batchId, doneCount = count) }
        }
    }

    fun undo(batchId: Long) {
        viewModelScope.launch { repo.undo(batchId) }
    }

    fun reset() {
        uri = null
        aiJob?.cancel()
        _state.update { ImportUi(accounts = it.accounts, accountId = it.accountId, categories = it.categories, aiAvailable = it.aiAvailable) }
    }

    fun back(): Boolean {
        val s = _state.value
        return when (s.step) {
            ImportStep.PICK -> false
            ImportStep.PREVIEW -> { if (s.table != null && s.templateId?.startsWith("user:") != true && s.templateName == null) editMapping() else reset(); true }
            ImportStep.MAPPING, ImportStep.DONE -> { reset(); true }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(onBack: () -> Unit, vm: ImportViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val batches by vm.batches.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.open(it) } }
    androidx.activity.compose.BackHandler(enabled = s.step != ImportStep.PICK) { vm.back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_title)) },
                navigationIcon = { IconButton(onClick = { if (!vm.back()) onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            if (s.busy) LinearProgressIndicator(width)
            when (s.step) {
                ImportStep.PICK -> PickStep(s, batches, width, onPick = {
                    picker.launch(arrayOf("text/*", "application/pdf", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "application/octet-stream"))
                }, vm)
                ImportStep.MAPPING -> MappingStep(s, width, vm)
                ImportStep.PREVIEW -> PreviewStep(s, width, vm)
                ImportStep.DONE -> DoneStep(s, width, onDone = { vm.reset(); onBack() }, onUndo = { s.doneBatchId?.let(vm::undo); vm.reset() })
            }
        }
    }

    s.password?.let { p ->
        // The password lives only in this dialog's state and the one call that opens the file.
        var pw by remember(p) { mutableStateOf("") }
        AskDialog(
            onDismissRequest = vm::cancelPassword,
            emoji = "🔒",
            title = { Text(stringResource(R.string.import_password_title)) },
            text = {
                // Dialogs are separate windows: expose test tags to UI Automator here too.
                Column(Modifier.semantics { testTagsAsResourceId = true }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (p.wrong) R.string.import_password_wrong else R.string.import_password_hint, p.name))
                    OutlinedTextField(
                        pw, { pw = it }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.testTag("import_password"),
                    )
                }
            },
            confirmButton = { AskConfirm(onClick = { vm.retryWithPassword(pw) }, enabled = pw.isNotEmpty()) { Text(stringResource(R.string.import_password_open)) } },
            dismissButton = { AskDismiss(onClick = vm::cancelPassword) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun PickStep(s: ImportUi, batches: List<ImportBatchEntity>, width: Modifier, onPick: () -> Unit, vm: ImportViewModel) {
    val f = LocalFormatting.current
    LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            AppCard(width.padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.import_explain_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.import_explain))
                }
            }
        }
        item {
            Text(stringResource(R.string.import_account), width.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleSmall)
            FlowRow(width.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.accounts.forEach { a ->
                    FilterChip(selected = a.id == s.accountId, onClick = { vm.selectAccount(a.id) }, label = { Text("${a.name} · ${a.currency}") })
                }
            }
            if (s.accounts.isEmpty()) Text(stringResource(R.string.import_no_accounts), width.padding(16.dp))
            Button(onClick = onPick, enabled = s.accountId != null && !s.busy, modifier = width.padding(16.dp).testTag("import_pick")) {
                Text(stringResource(R.string.import_pick))
            }
            val error = when {
                s.noRows -> R.string.import_no_rows
                s.error == LoadedFile.Reason.TOO_LARGE -> R.string.import_err_large
                s.error == LoadedFile.Reason.OLD_EXCEL -> R.string.import_err_xls
                s.error == LoadedFile.Reason.EMPTY -> R.string.import_err_empty
                s.error != null -> R.string.import_err_unreadable
                else -> null
            }
            if (error != null) Text(stringResource(error), width.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
        }
        if (batches.isNotEmpty()) {
            item { Text(stringResource(R.string.import_history), width.padding(16.dp), style = MaterialTheme.typography.titleSmall) }
            items(batches, key = { it.id }) { b ->
                val dates = "${DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(f.locale).format(DayKey.toDate(b.fromDate))} – " +
                    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(f.locale).format(DayKey.toDate(b.toDate))
                ListItem(
                    modifier = width.testTag("import_batch"),
                    headlineContent = { Text(b.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            pluralStringResource(R.plurals.import_batch_rows, b.rowsImported, b.rowsImported) + " · " + dates +
                                if (b.status == ImportStatus.UNDONE) " · " + stringResource(R.string.import_undone) else "",
                        )
                    },
                    trailingContent = {
                        if (b.status == ImportStatus.DONE) TextButton(onClick = { vm.undo(b.id) }, Modifier.testTag("import_undo")) { Text(stringResource(R.string.action_undo)) }
                    },
                )
            }
        }
    }
}

private val roleLabels = mapOf(
    ColumnRole.IGNORE to R.string.import_role_ignore, ColumnRole.DATE to R.string.import_role_date,
    ColumnRole.DESCRIPTION to R.string.import_role_description, ColumnRole.DEBIT to R.string.import_role_debit,
    ColumnRole.CREDIT to R.string.import_role_credit, ColumnRole.AMOUNT to R.string.import_role_amount,
    ColumnRole.BALANCE to R.string.import_role_balance, ColumnRole.TYPE to R.string.import_role_type,
)

@Composable
private fun MappingStep(s: ImportUi, width: Modifier, vm: ImportViewModel) {
    val table = s.table ?: return
    val m = s.mapping ?: ColumnMapping(0, -1, -1)
    val header = table.rows.getOrNull(m.headerRow).orEmpty()
    val sample = (m.headerRow + 1 until table.rows.size).firstOrNull { r -> table.rows[r].count { it.isNotBlank() } >= 2 }
    var save by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Text(stringResource(R.string.import_mapping_hint), width.padding(16.dp))
            Row(width.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.import_header_row, m.headerRow + 1), Modifier.weight(1f))
                TextButton(onClick = { vm.setHeaderRow(m.headerRow - 1) }, enabled = m.headerRow > 0) { Text("−") }
                TextButton(onClick = { vm.setHeaderRow(m.headerRow + 1) }) { Text("+") }
            }
            AiBar(s, width, R.string.import_ai_mapping, vm::suggestMapping, vm::cancelAi)
        }
        items(header.size) { c ->
            var open by remember { mutableStateOf(false) }
            val role = m.roleOf(c)
            ListItem(
                modifier = width.clickable { open = true }.testTag("import_column"),
                headlineContent = { Text(header[c].ifBlank { stringResource(R.string.import_column_n, c + 1) }) },
                supportingContent = { Text(sample?.let { table.cell(it, c) }.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = {
                    Column {
                        Text(stringResource(roleLabels.getValue(role)), color = if (role == ColumnRole.IGNORE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                        DropdownMenu(open, { open = false }) {
                            ColumnRole.entries.forEach { r ->
                                DropdownMenuItem(text = { Text(stringResource(roleLabels.getValue(r))) }, onClick = { vm.setRole(c, r); open = false })
                            }
                        }
                    }
                },
            )
        }
        item {
            if (m.amount != null) ListItem(
                modifier = width.clickable(onClick = vm::flipSign),
                headlineContent = { Text(stringResource(R.string.import_sign)) },
                supportingContent = {
                    Text(stringResource(if (m.sign == com.androidwalesir.accuratemoneytracker.importer.AmountSign.NEGATIVE_IS_DEBIT) R.string.import_sign_negative else R.string.import_sign_positive))
                },
            )
            ListItem(
                modifier = width.toggleable(save, role = Role.Checkbox) { save = it },
                headlineContent = { Text(stringResource(R.string.import_save_template)) },
                leadingContent = { Checkbox(save, null, Modifier.padding(12.dp)) },
            )
            if (save) OutlinedTextField(name, { name = it }, width.padding(horizontal = 16.dp), label = { Text(stringResource(R.string.import_template_name)) }, singleLine = true)
            if (s.noRows) Text(stringResource(R.string.import_no_rows_mapping), width.padding(16.dp), color = MaterialTheme.colorScheme.error)
            Button(
                onClick = { vm.confirmMapping(if (save) name.ifBlank { s.fileName.substringBeforeLast('.') } else null) },
                enabled = m.isUsable && !s.busy, modifier = width.padding(16.dp).testTag("import_mapping_next"),
            ) { Text(stringResource(R.string.import_mapping_next)) }
        }
    }
}

@Composable
private fun AiBar(s: ImportUi, width: Modifier, label: Int, onRun: () -> Unit, onCancel: () -> Unit) {
    if (!s.aiAvailable) return
    Column(width.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val p = s.aiProgress
        if (p != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_working, p.first, p.second), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            }
            LinearProgressIndicator(progress = { if (p.second == 0) 0f else p.first.toFloat() / p.second }, modifier = Modifier.fillMaxWidth())
        } else {
            OutlinedButton(onClick = onRun, modifier = Modifier.testTag("import_ai")) { Text("✨ " + stringResource(label)) }
        }
        s.aiMessage?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun PreviewStep(s: ImportUi, width: Modifier, vm: ImportViewModel) {
    val f = LocalFormatting.current
    val account = s.accounts.firstOrNull { it.id == s.accountId } ?: return
    val currency = CurrencyCode(account.currency)
    val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(f.locale)
    var editing by remember { mutableStateOf<ImportRow?>(null) }
    val chosen = s.rows.filter { it.include }
    LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            s.reconciliation?.let { r -> ReconciliationCard(r, currency, width) }
            Text("${account.icon} ${account.name}", width.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(s.templateName ?: stringResource(R.string.import_template_generic), s.fileName).joinToString(" · "),
                width.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val out = chosen.filter { it.amountMinor < 0 }.sumOf { -it.amountMinor }
            val inn = chosen.filter { it.amountMinor > 0 }.sumOf { it.amountMinor }
            Text(
                stringResource(R.string.import_totals, chosen.size, s.rows.size, f.money.format(Money(out, currency)), f.money.format(Money(inn, currency))),
                width.padding(16.dp, 8.dp), style = MaterialTheme.typography.titleSmall,
            )
            val dupes = s.rows.count { it.duplicate }
            if (dupes > 0) Text(pluralStringResource(R.plurals.import_dupes, dupes, dupes), width.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
            if (s.skippedLines > 0) Text(pluralStringResource(R.plurals.import_skipped_lines, s.skippedLines, s.skippedLines), width.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
            Row(width.padding(horizontal = 8.dp)) {
                TextButton(onClick = { vm.setAll(true) }) { Text(stringResource(R.string.import_select_all)) }
                TextButton(onClick = { vm.setAll(false) }) { Text(stringResource(R.string.import_select_none)) }
                if (s.table != null) TextButton(onClick = vm::editMapping) { Text(stringResource(R.string.import_change_columns)) }
            }
            AiBar(s, width, R.string.import_ai_categories, vm::suggestCategories, vm::cancelAi)
            Button(onClick = vm::commit, enabled = chosen.isNotEmpty() && !s.busy, modifier = width.padding(16.dp).testTag("import_confirm")) {
                Text(pluralStringResource(R.plurals.import_confirm, chosen.size, chosen.size))
            }
            HorizontalDivider(width)
        }
        items(s.rows, key = { it.index }) { r ->
            val cat = s.categories.firstOrNull { it.id == r.categoryId }
            ListItem(
                modifier = width.clickable { editing = r }.testTag("import_row"),
                leadingContent = { Checkbox(r.include, { vm.toggle(r.index) }, Modifier.semantics { contentDescription = r.merchant }) },
                headlineContent = { Text((if (r.aiSuggested) "✨ " else "") + r.merchant, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Text(
                        listOfNotNull(dateFmt.format(r.date), cat?.let { "${it.icon} ${categoryName(it)}" }, if (r.duplicate) stringResource(R.string.import_duplicate) else null).joinToString(" · "),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingContent = {
                    Text(
                        f.money.format(Money(r.amountMinor, currency), signed = true),
                        color = if (r.amountMinor > 0) incomeColor() else expenseColor(), style = MaterialTheme.typography.titleSmall,
                    )
                },
            )
        }
    }
    editing?.let { row ->
        RowEditDialog(row, s.categories.filter { !it.isArchived && it.type == if (row.amountMinor > 0) CategoryType.INCOME else CategoryType.EXPENSE },
            onDismiss = { editing = null }, onSave = { m, c -> vm.edit(row.index, m, c); editing = null })
    }
}

@Composable
private fun ReconciliationCard(r: Reconciliation, currency: CurrencyCode, width: Modifier) {
    val f = LocalFormatting.current
    val (color, text) = when (r.result) {
        ReconciliationResult.OK -> MaterialTheme.colorScheme.secondaryContainer to stringResource(R.string.import_rec_ok)
        ReconciliationResult.MISMATCH -> MaterialTheme.colorScheme.errorContainer to stringResource(
            R.string.import_rec_mismatch, fmt(f, r.computed, currency), fmt(f, r.closing, currency),
        )
        ReconciliationResult.UNKNOWN -> MaterialTheme.colorScheme.surfaceVariant to stringResource(R.string.import_rec_unknown)
    }
    AppCard(width.padding(16.dp).testTag("import_reconciliation"), colors = CardDefaults.cardColors(containerColor = color)) {
        Text(text, Modifier.padding(16.dp))
    }
}

private fun fmt(f: com.androidwalesir.accuratemoneytracker.ui.Formatting, v: BigDecimal?, c: CurrencyCode): String =
    v?.let { runCatching { f.money.format(Money(com.androidwalesir.accuratemoneytracker.importer.Amounts.toMinor(it, c.minorUnits), c)) }.getOrNull() } ?: "?"

@Composable
private fun RowEditDialog(row: ImportRow, categories: List<CategoryEntity>, onDismiss: () -> Unit, onSave: (String, Long?) -> Unit) {
    var merchant by rememberSaveable { mutableStateOf(row.merchant) }
    var category by rememberSaveable { mutableStateOf(row.categoryId) }
    AskDialog(
        onDismissRequest = onDismiss,
        emoji = "✏️",
        title = { Text(stringResource(R.string.import_edit_row)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(row.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(merchant, { merchant = it }, label = { Text(stringResource(R.string.tx_merchant)) }, singleLine = true)
                LazyColumn(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(max = 280.dp)) {
                    items(categories, key = { it.id }) { c ->
                        ListItem(
                        colors = rowColors(),
                            modifier = Modifier.clickable { category = c.id },
                            leadingContent = { Text(c.icon) },
                            headlineContent = { Text(categoryName(c)) },
                            trailingContent = { if (c.id == category) Text("✓", color = MaterialTheme.colorScheme.primary) },
                        )
                    }
                }
            }
        },
        confirmButton = { AskConfirm(onClick = { onSave(merchant, category) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { AskDismiss(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun DoneStep(s: ImportUi, width: Modifier, onDone: () -> Unit, onUndo: () -> Unit) {
    Column(width.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(pluralStringResource(R.plurals.import_done, s.doneCount, s.doneCount), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("import_done"))
        Text(stringResource(R.string.import_done_hint))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDone) { Text(stringResource(R.string.action_done)) }
            OutlinedButton(onClick = onUndo, modifier = Modifier.testTag("import_undo_now")) { Text(stringResource(R.string.action_undo)) }
        }
    }
}
