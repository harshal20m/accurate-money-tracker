package com.androidwalesir.accuratemoneytracker.ui.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(private val prefs: UserPrefsRepository) : ViewModel() {
    fun markDone(item: SetupItem) = viewModelScope.launch { prefs.markSetupDone(item) }
    fun dismissChecklist() = viewModelScope.launch { prefs.dismissChecklist() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    prefs: UserPrefs,
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCategories: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val locale = LocalFormatting.current.locale
    val today = LocalDate.now()
    val period = Periods.monthContaining(today, prefs.monthStartDay)
    val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    val monthTitle = DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(today)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(monthTitle) },
                actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings_title)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val pending = SetupItem.entries.filterNot { it in prefs.setupCompleted }
            if (!prefs.setupChecklistDismissed && pending.isNotEmpty()) {
                SetupChecklistCard(
                    pending = pending,
                    onOpen = { item ->
                        vm.markDone(item)
                        when (item) {
                            SetupItem.ACCOUNTS -> onOpenAccounts()
                            SetupItem.PERIODS -> onOpenSettings()
                            SetupItem.CATEGORIES -> onOpenCategories()
                        }
                    },
                    onSkip = vm::markDone,
                    onDismiss = vm::dismissChecklist,
                )
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.home_period, dateFmt.format(period.start), dateFmt.format(period.endInclusive)), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.home_calendar_soon), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun SetupChecklistCard(
    pending: List<SetupItem>,
    onOpen: (SetupItem) -> Unit,
    onSkip: (SetupItem) -> Unit,
    onDismiss: () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.checklist_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.checklist_subtitle), style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.checklist_dismiss)) }
        }
        pending.forEach { item ->
            ListItem(
                headlineContent = { Text(stringResource(item.titleRes())) },
                trailingContent = { TextButton(onClick = { onSkip(item) }) { Text(stringResource(R.string.action_skip)) } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { onOpen(item) },
            )
        }
    }
}

private fun SetupItem.titleRes() = when (this) {
    SetupItem.ACCOUNTS -> R.string.checklist_accounts
    SetupItem.PERIODS -> R.string.checklist_periods
    SetupItem.CATEGORIES -> R.string.checklist_categories
}
