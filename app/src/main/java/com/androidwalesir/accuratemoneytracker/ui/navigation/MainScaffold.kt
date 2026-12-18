package com.androidwalesir.accuratemoneytracker.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.window.core.layout.WindowSizeClass
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.ui.components.LocalSnackbar
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountDetailScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountDetailViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddRequest
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddTransactionSheet
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddTxEvent
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddTxViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.CategoriesScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.CategoryEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.home.HomeScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.InsightsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.more.MoreScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.search.SearchScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.SettingsScreen
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

/** [children] are routes that keep this tab highlighted. */
private data class TopLevel(
    val route: Any,
    val cls: KClass<*>,
    @StringRes val label: Int,
    val children: List<KClass<*>> = emptyList(),
    val icon: @Composable () -> Painter,
)

private val topLevels = listOf(
    TopLevel(CalendarRoute, CalendarRoute::class, R.string.nav_calendar, listOf(SearchRoute::class)) { rememberVectorPainter(Icons.Filled.DateRange) },
    TopLevel(AccountsRoute, AccountsRoute::class, R.string.nav_accounts, listOf(AccountDetailRoute::class, AccountEditRoute::class)) { painterResource(R.drawable.ic_wallet) },
    TopLevel(InsightsRoute, InsightsRoute::class, R.string.nav_insights) { painterResource(R.drawable.ic_insights) },
    TopLevel(MoreRoute, MoreRoute::class, R.string.nav_more, listOf(CategoriesRoute::class, CategoryEditRoute::class, SettingsRoute::class)) { rememberVectorPainter(Icons.Filled.Menu) },
)

/**
 * Bottom bar on phones, rail on tablets and foldables (Material 3 adaptive).
 * Hosts the app-wide add/edit transaction sheet and snackbar.
 * [addRequests] counts launcher-shortcut "Add expense" intents; each increment opens the sheet.
 */
@Composable
fun MainScaffold(prefs: UserPrefs, addRequests: Int = 0) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val addVm: AddTxViewModel = hiltViewModel()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val res = LocalResources.current
    val wide = currentWindowAdaptiveInfo().windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

    fun goTop(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val openTx: (Long) -> Unit = { addVm.open(AddRequest(txId = it)) }
    val duplicateTx: (Long) -> Unit = { addVm.open(AddRequest(duplicateOf = it)) }
    val deleteTx: (Long) -> Unit = { addVm.deleteById(it) }

    LaunchedEffect(addRequests) { if (addRequests > 0) addVm.open(AddRequest()) }
    LaunchedEffect(Unit) {
        addVm.eventFlow.collect { e ->
            when (e) {
                is AddTxEvent.Deleted -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(res.getString(R.string.tx_deleted), res.getString(R.string.action_undo), duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) addVm.restore(e.id)
                }
            }
        }
    }

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        Box(Modifier.fillMaxSize()) {
            NavigationSuiteScaffold(
                navigationSuiteItems = {
                    topLevels.forEach { t ->
                        item(
                            selected = dest?.hierarchy?.any { d -> d.hasRoute(t.cls) || t.children.any { d.hasRoute(it) } } == true,
                            onClick = { goTop(t.route) },
                            icon = { Icon(t.icon(), contentDescription = null) },
                            label = { Text(stringResource(t.label)) },
                        )
                    }
                },
            ) {
                NavHost(nav, startDestination = CalendarRoute) {
                    composable<CalendarRoute> {
                        HomeScreen(
                            prefs = prefs,
                            onAdd = { addVm.open(AddRequest(date = it)) },
                            onOpenTx = openTx,
                            onDuplicateTx = duplicateTx,
                            onDeleteTx = deleteTx,
                            onOpenAccounts = { goTop(AccountsRoute) },
                            onOpenSettings = { nav.navigate(SettingsRoute) },
                            onOpenCategories = { nav.navigate(CategoriesRoute) },
                            onOpenSearch = { nav.navigate(SearchRoute) },
                        )
                    }
                    composable<AccountsRoute> {
                        // List-detail: two panes on expanded width, otherwise navigate to the detail screen.
                        var selected by rememberSaveable { mutableLongStateOf(0L) }
                        val detailVm: AccountDetailViewModel = hiltViewModel()
                        if (wide) {
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) {
                                    AccountsScreen(onOpen = { selected = it }, onAdd = { nav.navigate(AccountEditRoute()) }, selectedId = selected)
                                }
                                VerticalDivider()
                                Box(Modifier.weight(1.3f)) {
                                    if (selected != 0L) {
                                        AccountDetailScreen(
                                            accountId = selected,
                                            vm = detailVm,
                                            onBack = null,
                                            onEdit = { nav.navigate(AccountEditRoute(it)) },
                                            onAddTx = { id, type -> addVm.open(AddRequest(accountId = id, type = type)) },
                                            onOpenTx = openTx,
                                            onDuplicateTx = duplicateTx,
                                            onDeleteTx = deleteTx,
                                        )
                                    } else {
                                        Text(
                                            stringResource(R.string.account_select_hint),
                                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            AccountsScreen(onOpen = { nav.navigate(AccountDetailRoute(it)) }, onAdd = { nav.navigate(AccountEditRoute()) })
                        }
                    }
                    composable<AccountDetailRoute> { e ->
                        val id = e.toRoute<AccountDetailRoute>().id
                        AccountDetailScreen(
                            accountId = id,
                            vm = hiltViewModel(),
                            onBack = { nav.popBackStack() },
                            onEdit = { nav.navigate(AccountEditRoute(it)) },
                            onAddTx = { aid, type -> addVm.open(AddRequest(accountId = aid, type = type)) },
                            onOpenTx = openTx,
                            onDuplicateTx = duplicateTx,
                            onDeleteTx = deleteTx,
                        )
                    }
                    composable<AccountEditRoute> { AccountEditScreen(onBack = { nav.popBackStack() }) }
                    composable<InsightsRoute> { InsightsScreen() }
                    composable<MoreRoute> {
                        MoreScreen(onCategories = { nav.navigate(CategoriesRoute) }, onSettings = { nav.navigate(SettingsRoute) })
                    }
                    composable<CategoriesRoute> {
                        CategoriesScreen(
                            onBack = { nav.popBackStack() },
                            onOpen = { nav.navigate(CategoryEditRoute(id = it)) },
                            onAdd = { income, parent -> nav.navigate(CategoryEditRoute(parentId = parent, income = income)) },
                        )
                    }
                    composable<CategoryEditRoute> { CategoryEditScreen(onBack = { nav.popBackStack() }) }
                    composable<SettingsRoute> {
                        SettingsScreen(onBack = { nav.popBackStack() }, onCategories = { nav.navigate(CategoriesRoute) })
                    }
                    composable<SearchRoute> { SearchScreen(onBack = { nav.popBackStack() }, onOpenTx = openTx) }
                }
            }
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).padding(bottom = if (wide) 16.dp else 96.dp),
            )
        }
        AddTransactionSheet(addVm)
    }
}

