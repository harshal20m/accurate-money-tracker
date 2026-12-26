package com.androidwalesir.accuratemoneytracker.ui.feature.insights

import com.androidwalesir.accuratemoneytracker.ui.tour.tourTarget
import com.androidwalesir.accuratemoneytracker.ui.tour.TourTarget
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.feature.budgets.BudgetsTab

enum class InsightsTab { CHARTS, BUDGETS, REPORTS }

/** Charts | Budgets | Reports. [tab] is hoisted so notification taps can open a tab directly. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    tab: InsightsTab,
    onTab: (InsightsTab) -> Unit,
    onEditBudget: (Long) -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenYear: (Int) -> Unit = {},
    onOpenTx: (Long) -> Unit = {},
    vm: InsightsViewModel = hiltViewModel(),
) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_insights)) }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab.ordinal, modifier = Modifier.tourTarget(TourTarget.INSIGHTS)) {
                InsightsTab.entries.forEach { t ->
                    Tab(
                        selected = t == tab,
                        onClick = { onTab(t) },
                        text = {
                            Text(stringResource(when (t) {
                                InsightsTab.CHARTS -> R.string.insights_tab_charts
                                InsightsTab.BUDGETS -> R.string.insights_tab_budgets
                                InsightsTab.REPORTS -> R.string.insights_tab_reports
                            }))
                        },
                    )
                }
            }
            when (tab) {
                InsightsTab.CHARTS -> {
                    val s by vm.state.collectAsStateWithLifecycle()
                    val entries by vm.entries.collectAsStateWithLifecycle()
                    ChartsTab(s, vm::update, vm::open)
                    entries?.let { ChartEntriesSheet(it, s, vm, onOpenTx) }
                }
                InsightsTab.BUDGETS -> BudgetsTab(onEditBudget)
                InsightsTab.REPORTS -> ReportsTab(onRequestNotifications, onOpenYear)
            }
        }
    }
}
