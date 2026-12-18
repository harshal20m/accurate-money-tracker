package com.androidwalesir.accuratemoneytracker.ui.feature.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionFilter
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.MultiOptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionItem
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.labelRes
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repo: TransactionRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    prefs: UserPrefsRepository,
) : ViewModel() {
    private val _filter = MutableStateFlow(TransactionFilter())
    val filter = _filter.asStateFlow()

    // "#food" searches by tag.
    val results = _filter.debounce(150).flatMapLatest { f ->
        val t = f.text.trim()
        repo.search(if (t.startsWith("#") && t.length > 1) f.copy(text = "", tag = t.drop(1)) else f)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val accounts = accounts.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val categories = categories.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val base = prefs.prefs.map { it.baseCurrency }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(f: (TransactionFilter) -> TransactionFilter) = _filter.update(f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(onBack: () -> Unit, onOpenTx: (Long) -> Unit, vm: SearchViewModel = hiltViewModel()) {
    val filter by vm.filter.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val base by vm.base.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = filter.text,
                        onValueChange = { t -> vm.update { it.copy(text = t) } },
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        singleLine = true,
                        trailingIcon = {
                            if (filter.text.isNotEmpty()) IconButton(onClick = { vm.update { it.copy(text = "") } }) {
                                Icon(Icons.Filled.Close, stringResource(R.string.action_clear))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp).focusRequester(focus),
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TransactionType.entries.forEach { t ->
                    FilterChip(
                        selected = t in filter.types,
                        onClick = { vm.update { f -> f.copy(types = if (t in f.types) f.types - t else f.types + t) } },
                        label = { Text(stringResource(t.labelRes())) },
                    )
                }
                FilterChip(
                    selected = filter.accountIds.isNotEmpty(),
                    onClick = { dialog = "account" },
                    label = { Text(countLabel(R.string.search_accounts, filter.accountIds.size)) },
                )
                FilterChip(
                    selected = filter.categoryIds.isNotEmpty(),
                    onClick = { dialog = "category" },
                    label = { Text(countLabel(R.string.search_categories, filter.categoryIds.size)) },
                )
                FilterChip(
                    selected = filter.fromDay != null,
                    onClick = { dialog = "dates" },
                    label = {
                        Text(
                            if (filter.fromDay != null && filter.toDay != null) shortDate(filter.fromDay!!) + " – " + shortDate(filter.toDay!!)
                            else stringResource(R.string.search_dates)
                        )
                    },
                )
            }
            if (results.isEmpty()) {
                Text(
                    stringResource(R.string.search_empty),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                results.groupBy { it.tx.localDate }.forEach { (day, rows) ->
                    item(key = "d$day") { DateHeader(day) }
                    items(rows, key = { it.tx.id }) { row -> TransactionItem(row, base, onClick = { onOpenTx(row.tx.id) }) }
                }
            }
        }
    }

    when (dialog) {
        "account" -> MultiOptionDialog(
            stringResource(R.string.search_accounts),
            accounts,
            accounts.filter { it.id in filter.accountIds }.toSet(),
            { a: AccountEntity -> "${a.icon} ${a.name}" },
            { sel -> vm.update { it.copy(accountIds = sel.map(AccountEntity::id).toSet()) } },
            { dialog = null },
        )
        "category" -> {
            val tree = categories.filter { it.parentId == null }.flatMap { p -> listOf(p) + categories.filter { it.parentId == p.id } }
            MultiOptionDialog(
                stringResource(R.string.search_categories),
                tree,
                tree.filter { it.id in filter.categoryIds }.toSet(),
                { c: CategoryEntity -> (if (c.parentId != null) "    " else "") + "${c.icon} ${categoryName(c)}" },
                { sel -> vm.update { it.copy(categoryIds = sel.map(CategoryEntity::id).toSet()) } },
                { dialog = null },
            )
        }
        "dates" -> {
            val state = rememberDateRangePickerState(
                initialSelectedStartDateMillis = filter.fromDay?.let { DayKey.toDate(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
                initialSelectedEndDateMillis = filter.toDay?.let { DayKey.toDate(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
            )
            fun key(ms: Long?) = ms?.let { DayKey.of(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
            DatePickerDialog(
                onDismissRequest = { dialog = null },
                confirmButton = {
                    TextButton(onClick = {
                        val from = key(state.selectedStartDateMillis)
                        vm.update { it.copy(fromDay = from, toDay = key(state.selectedEndDateMillis) ?: from) }
                        dialog = null
                    }) { Text(stringResource(R.string.action_apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { vm.update { it.copy(fromDay = null, toDay = null) }; dialog = null }) { Text(stringResource(R.string.action_clear)) }
                },
            ) { DateRangePicker(state, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun countLabel(res: Int, count: Int) = stringResource(res) + if (count > 0) " ($count)" else ""

@Composable
private fun shortDate(day: Int): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(LocalFormatting.current.locale).format(DayKey.toDate(day))

/** Sticky-looking date heading used in grouped transaction lists. */
@Composable
fun DateHeader(day: Int) {
    Text(
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(LocalFormatting.current.locale).format(DayKey.toDate(day)),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}
