package com.androidwalesir.accuratemoneytracker.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.CategoriesScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.CategoryEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.home.HomeScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.InsightsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.more.MoreScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.SettingsScreen
import kotlin.reflect.KClass

private data class TopLevel(val route: Any, val cls: KClass<*>, @StringRes val label: Int, val icon: @Composable () -> Painter)

private val topLevels = listOf(
    TopLevel(CalendarRoute, CalendarRoute::class, R.string.nav_calendar) { rememberVectorPainter(Icons.Filled.DateRange) },
    TopLevel(AccountsRoute, AccountsRoute::class, R.string.nav_accounts) { painterResource(R.drawable.ic_wallet) },
    TopLevel(InsightsRoute, InsightsRoute::class, R.string.nav_insights) { painterResource(R.drawable.ic_insights) },
    TopLevel(MoreRoute, MoreRoute::class, R.string.nav_more) { rememberVectorPainter(Icons.Filled.Menu) },
)

/** Bottom bar on phones, rail/drawer on tablets and foldables (Material 3 adaptive). */
@Composable
fun MainScaffold(prefs: UserPrefs) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination

    fun goTop(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            topLevels.forEach { t ->
                item(
                    selected = dest?.hierarchy?.any { it.hasRoute(t.cls) } == true,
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
                    onOpenAccounts = { goTop(AccountsRoute) },
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                    onOpenCategories = { nav.navigate(CategoriesRoute) },
                )
            }
            composable<AccountsRoute> {
                AccountsScreen(onOpen = { nav.navigate(AccountEditRoute(it)) }, onAdd = { nav.navigate(AccountEditRoute()) })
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
        }
    }
}
