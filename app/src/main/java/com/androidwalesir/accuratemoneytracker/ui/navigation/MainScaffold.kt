package com.androidwalesir.accuratemoneytracker.ui.navigation

import androidx.compose.foundation.layout.fillMaxHeight
import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.DesignScreen
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.Setting
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.SettingsTopic
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.SettingsTopicScreen
import com.androidwalesir.accuratemoneytracker.ui.theme.Wallpaper
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.ClearDataScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.home.NoticesViewModel
import com.androidwalesir.accuratemoneytracker.domain.Notice
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.LendingBadgeViewModel
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.AboutScreen
import com.androidwalesir.accuratemoneytracker.ui.tour.tourTarget
import com.androidwalesir.accuratemoneytracker.ui.tour.TourTarget
import com.androidwalesir.accuratemoneytracker.ui.tour.TourTab
import com.androidwalesir.accuratemoneytracker.ui.tour.TourState
import com.androidwalesir.accuratemoneytracker.ui.tour.TourOverlay
import com.androidwalesir.accuratemoneytracker.ui.tour.LocalTour
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.SettingsViewModel
import kotlinx.coroutines.delay
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.ReminderSettingsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.AnimationSettingsScreen
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToastAnimations
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToasts
import com.androidwalesir.accuratemoneytracker.ui.components.ToastViewModel
import com.androidwalesir.accuratemoneytracker.ui.components.ToastHost
import androidx.navigation.NavDestination
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedVisibility
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.SmartAddScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.AiSettingsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.AiPlaygroundScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.importer.ImportScreen
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import com.androidwalesir.accuratemoneytracker.ui.feature.review.DetectionSettingsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.review.ReviewCountViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.review.ReviewScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.ui.feature.habits.HabitEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.habits.HabitsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.LendingScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.LoanDetailScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.LoanEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.projects.ProjectDetailScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.projects.ProjectEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.projects.ProjectsScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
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
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountSheets
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountSheetsViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddRequest
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddTransactionSheet
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddTxViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.AskSheet
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.AskViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.recurring.SubscriptionsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.FavouriteSheets
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.FavouritesViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.CategoriesScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.CategoryEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.home.HomeScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.InsightsScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.insights.InsightsTab
import com.androidwalesir.accuratemoneytracker.ui.feature.budgets.BudgetEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.recurring.RecurringEditScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.recurring.RecurringListScreen
import com.androidwalesir.accuratemoneytracker.LaunchEvent
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import androidx.compose.runtime.mutableStateOf
import com.androidwalesir.accuratemoneytracker.ui.feature.more.MoreScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.search.SearchScreen
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.SettingsScreen
import kotlin.reflect.KClass

/** [children] are routes that keep this tab highlighted. */
private data class TopLevel(
    val route: Any,
    val cls: KClass<*>,
    @StringRes val label: Int,
    val children: List<KClass<*>> = emptyList(),
    val icon: @Composable () -> Painter,
)

private val projectRoutes = listOf(ProjectsRoute::class, ProjectDetailRoute::class, ProjectEditRoute::class)
private val moreRoutes = listOf(
    CategoriesRoute::class, CategoryEditRoute::class, SettingsRoute::class, SettingsTopicRoute::class, RecurringRoute::class, RecurringEditRoute::class,
    LendingRoute::class, LoanEditRoute::class, LoanDetailRoute::class, HabitsRoute::class, HabitEditRoute::class, GoalsRoute::class, SubscriptionsRoute::class,
    ReviewRoute::class, DetectionSettingsRoute::class, ImportRoute::class, AiSettingsRoute::class, AiPlaygroundRoute::class,
    AnimationSettingsRoute::class, DesignRoute::class, ReminderSettingsRoute::class, AboutRoute::class, ClearDataRoute::class,
)

/** Projects gets its own tab only once the user has created a project; until then it lives under More. */
private fun topLevels(withProjects: Boolean) = listOfNotNull(
    TopLevel(CalendarRoute, CalendarRoute::class, R.string.nav_calendar, listOf(SearchRoute::class)) { rememberVectorPainter(Icons.Filled.DateRange) },
    TopLevel(AccountsRoute, AccountsRoute::class, R.string.nav_accounts, listOf(AccountDetailRoute::class, AccountEditRoute::class)) { painterResource(R.drawable.ic_wallet) },
    TopLevel(InsightsRoute, InsightsRoute::class, R.string.nav_insights, listOf(BudgetEditRoute::class, YearRoute::class)) { painterResource(R.drawable.ic_insights) },
    if (withProjects) TopLevel(ProjectsRoute, ProjectsRoute::class, R.string.nav_projects, projectRoutes) { rememberVectorPainter(Icons.Filled.Place) } else null,
    TopLevel(MoreRoute, MoreRoute::class, R.string.nav_more, moreRoutes + if (withProjects) emptyList() else projectRoutes) { rememberVectorPainter(Icons.Filled.Menu) },
)

/**
 * Bottom bar on phones, rail on tablets and foldables (Material 3 adaptive).
 * Hosts the app-wide add/edit transaction sheet and snackbar.
 * [launch] is the latest shortcut/notification intent (add expense, add from a bill reminder, open budgets/reports).
 */
@Composable
fun MainScaffold(prefs: UserPrefs, launch: LaunchEvent? = null) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val addVm: AddTxViewModel = hiltViewModel()
    val accountVm: AccountSheetsViewModel = hiltViewModel()
    val favVm: FavouritesViewModel = hiltViewModel()
    val askVm: AskViewModel = hiltViewModel()
    LaunchedEffect(addVm) { addVm.askFriends.collect { askVm.open(it) } }
    val snackbar = remember { SnackbarHostState() }
    val wide = currentWindowAdaptiveInfo().windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

    /** One screen back, but never past the calendar: quick taps on the arrow used to leave an empty screen. */
    fun back() { if (nav.previousBackStackEntry != null) nav.popBackStack() }

    fun goTop(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val openTx: (Long) -> Unit = { addVm.open(AddRequest(txId = it)) }
    val duplicateTx: (Long) -> Unit = { addVm.open(AddRequest(duplicateOf = it)) }
    val deleteTx: (Long) -> Unit = { addVm.deleteById(it) }

    val refs by addVm.refs.collectAsStateWithLifecycle()
    val projectsTab = refs.projects.isNotEmpty()
    val tabs = topLevels(projectsTab)
    val reviewCount by hiltViewModel<ReviewCountViewModel>().count.collectAsStateWithLifecycle()
    val notices by hiltViewModel<NoticesViewModel>().notices.collectAsStateWithLifecycle()
    // What waits in one of More's own screens.
    val moreBills = notices.count { it is Notice.Bill }
    val moreHabits = notices.filterIsInstance<Notice.Habits>().sumOf { it.names.size }
    val moreDot = moreBills > 0 || moreHabits > 0 || notices.any { it is Notice.Loan }
    var insightsTab by rememberSaveable { mutableStateOf(InsightsTab.CHARTS) }
    val requestNotifications = rememberNotificationPermission()
    LaunchedEffect(launch?.seq) {
        val e = launch ?: return@LaunchedEffect
        // A sheet still open would cover what was asked for. What was typed into the add sheet stays as a draft.
        favVm.closeForm(); favVm.closeList(); askVm.close()
        if (e.action !in setOf(AppActivity.ACTION_ADD, AppActivity.ACTION_ADD_EXPENSE, AppActivity.ACTION_ADD_FROM_RULE, AppActivity.ACTION_REVIEW_DETECTION)) addVm.close()
        when (e.action) {
            AppActivity.ACTION_TELL_AI -> { goTop(CalendarRoute); nav.navigate(SmartAddRoute()) { launchSingleTop = true } }
            AppActivity.ACTION_ADD -> addVm.open(AddRequest())
            AppActivity.ACTION_ADD_EXPENSE -> addVm.open(AddRequest(type = TransactionType.EXPENSE, categoryId = e.categoryId.takeIf { it > 0 }))
            AppActivity.ACTION_ADD_FROM_RULE -> addVm.open(AddRequest(ruleId = e.ruleId, date = e.date.takeIf { it > 0 }?.let(DayKey::toDate)))
            AppActivity.ACTION_OPEN_BUDGETS, AppActivity.ACTION_OPEN_REPORTS -> {
                insightsTab = if (e.action == AppActivity.ACTION_OPEN_BUDGETS) InsightsTab.BUDGETS else InsightsTab.REPORTS
                goTop(InsightsRoute)
            }
            AppActivity.ACTION_OPEN_LENDING -> { goTop(MoreRoute); nav.navigate(LendingRoute) }
            AppActivity.ACTION_OPEN_HABITS -> { goTop(MoreRoute); nav.navigate(HabitsRoute) }
            AppActivity.ACTION_PAY_CARD -> { goTop(AccountsRoute); accountVm.openPay(e.accountId) }
            AppActivity.ACTION_OPEN_GOALS -> { goTop(MoreRoute); nav.navigate(GoalsRoute) { launchSingleTop = true } }
            AppActivity.ACTION_OPEN_RECURRING -> { goTop(MoreRoute); nav.navigate(RecurringRoute) { launchSingleTop = true } }
            AppActivity.ACTION_OPEN_UPDATE -> { goTop(MoreRoute); nav.navigate(SettingsRoute) { launchSingleTop = true } }
            AppActivity.ACTION_OPEN_REVIEW -> { goTop(MoreRoute); nav.navigate(ReviewRoute) }
            AppActivity.ACTION_REVIEW_DETECTION -> addVm.open(AddRequest(detectionId = e.detectionId))
        }
    }
    val toasts = hiltViewModel<ToastViewModel>().center

    // The guided tour: once after setup, and again from Settings. Not when a notification or shortcut opened the app.
    val tour = remember { TourState() }
    val settingsVm: SettingsViewModel = hiltViewModel()
    LaunchedEffect(prefs.tourDone) { if (!prefs.tourDone && launch == null) { delay(700); tour.start() } }
    LaunchedEffect(tour.step?.tab) {
        val tab = tour.step?.tab ?: return@LaunchedEffect
        val (route, cls) = when (tab) {
            TourTab.HOME -> CalendarRoute to CalendarRoute::class
            TourTab.ACCOUNTS -> AccountsRoute to AccountsRoute::class
            TourTab.INSIGHTS -> InsightsRoute to InsightsRoute::class
            TourTab.MORE -> MoreRoute to MoreRoute::class
        }
        if (nav.currentDestination?.hasRoute(cls) != true) {
            goTop(route)
            // The tab may come back with an inner screen on top.
            if (nav.currentDestination?.hasRoute(cls) != true) nav.popBackStack(route, inclusive = false)
        }
    }

    // Phones get the floating pill (top-level screens only, so forms keep the full height); bigger windows keep the rail.
    val suite = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfo())
    val pill = suite == NavigationSuiteType.ShortNavigationBarCompact || suite == NavigationSuiteType.ShortNavigationBarMedium ||
        suite == NavigationSuiteType.NavigationBar
    val barSpace = if (pill) NAV_PILL_HEIGHT + NAV_PILL_MARGIN else 0.dp
    val pillShown = pill && tabs.any { t -> dest?.hasRoute(t.cls) == true }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val transitions = remember(prefs.screenAnimation, prefs.animationSpeed, rtl, prefs.design) { ScreenTransitions(prefs.screenAnimation, prefs.animationSpeed, rtl, seeThrough = prefs.design != AppDesign.NONE) }
    // Between two tabs the direction follows their order in the bar; opening anything else goes forward.
    fun forward(from: NavDestination, to: NavDestination): Boolean {
        val a = tabs.indexOfFirst { from.hasRoute(it.cls) }
        val b = tabs.indexOfFirst { to.hasRoute(it.cls) }
        return a < 0 || b < 0 || b > a
    }

    CompositionLocalProvider(
        LocalSnackbar provides snackbar, LocalToasts provides toasts, LocalToastAnimations provides prefs.toastAnimations, LocalNavBarSpace provides barSpace, LocalTour provides tour,
    ) {
        Box(Modifier.fillMaxSize()) {
            Wallpaper(prefs.design, calm = dest != null && !dest.hasRoute(CalendarRoute::class))
            NavigationSuiteScaffold(
                layoutType = if (pill) NavigationSuiteType.None else suite,
                navigationSuiteItems = {
                    tabs.forEach { t ->
                        item(
                            selected = dest?.hierarchy?.any { d -> d.hasRoute(t.cls) || t.children.any { d.hasRoute(it) } } == true,
                            onClick = { goTop(t.route) },
                            icon = {
                                if (t.route == MoreRoute && reviewCount > 0) {
                                    BadgedBox(badge = { Badge { Text(reviewCount.toString()) } }) { Icon(t.icon(), contentDescription = null) }
                                } else if (t.route == MoreRoute && moreDot) {
                                    BadgedBox(badge = { Badge() }) { Icon(t.icon(), contentDescription = stringResource(R.string.notice_waiting)) }
                                } else Icon(t.icon(), contentDescription = null)
                            },
                            label = { Text(stringResource(t.label)) },
                        )
                    }
                },
            ) {
                // A setting with a screen of its own, or else the topic it's on.
                val openSetting: (Setting) -> Unit = { s ->
                    when (s) {
                        Setting.DESIGN -> nav.navigate(DesignRoute)
                        Setting.ANIMATIONS -> nav.navigate(AnimationSettingsRoute)
                        Setting.DAILY -> nav.navigate(ReminderSettingsRoute)
                        Setting.AI -> nav.navigate(AiSettingsRoute)
                        Setting.DETECTION -> nav.navigate(DetectionSettingsRoute)
                        Setting.CATEGORIES -> nav.navigate(CategoriesRoute)
                        Setting.PROJECTS -> if (projectsTab) goTop(ProjectsRoute) else nav.navigate(ProjectsRoute)
                        Setting.FAVOURITES -> favVm.openList()
                        Setting.CLEAR -> nav.navigate(ClearDataRoute)
                        Setting.TOUR -> { nav.popBackStack(MoreRoute, inclusive = false); tour.start() }
                        Setting.ABOUT -> nav.navigate(AboutRoute)
                        else -> nav.navigate(SettingsTopicRoute(s.topic.name))
                    }
                }
                NavHost(
                    nav, startDestination = CalendarRoute,
                    enterTransition = { transitions.enter(forward(initialState.destination, targetState.destination)) },
                    exitTransition = { transitions.exit(forward(initialState.destination, targetState.destination)) },
                    popEnterTransition = { transitions.enter(forward = false) },
                    popExitTransition = { transitions.exit(forward = false) },
                    // The back gesture (Android 14+) has its own pair, with library defaults unless set.
                    predictivePopEnterTransition = { transitions.enter(forward = false) },
                    predictivePopExitTransition = { transitions.exit(forward = false) },
                ) {
                    composable<CalendarRoute> {
                        HomeScreen(
                            prefs = prefs,
                            onAdd = { addVm.open(AddRequest(date = it)) },
                            onOpenTx = openTx,
                            onDuplicateTx = duplicateTx,
                            onDeleteTx = deleteTx,
                            onOpenAccounts = { goTop(AccountsRoute) },
                            // More's screens open in the More tab, so the bar and the back stack agree.
                            onOpenSettings = { goTop(MoreRoute); nav.navigate(SettingsRoute) },
                            onOpenCategories = { goTop(MoreRoute); nav.navigate(CategoriesRoute) },
                            onOpenSearch = { nav.navigate(SearchRoute) },
                            onOpenBudget = { nav.navigate(BudgetEditRoute()) },
                            onOpenYear = { insightsTab = InsightsTab.REPORTS; goTop(InsightsRoute); nav.navigate(YearRoute(it)) { launchSingleTop = true } },
                            onOpenDetection = { goTop(MoreRoute); nav.navigate(DetectionSettingsRoute) },
                            onOpenAi = { goTop(MoreRoute); nav.navigate(AiSettingsRoute) },
                            reviewCount = reviewCount,
                            onOpenReview = { goTop(MoreRoute); nav.navigate(ReviewRoute) },
                            onTellAi = { nav.navigate(SmartAddRoute()) },
                            onOpenNotice = { n ->
                                when (n) {
                                    is Notice.Loan -> { goTop(MoreRoute); nav.navigate(LendingRoute) }
                                    is Notice.Bill -> addVm.open(AddRequest(ruleId = n.rule.id, date = minOf(n.date, java.time.LocalDate.now())))
                                    is Notice.Card -> accountVm.openPay(n.bill.account.id)
                                    is Notice.Budget -> { insightsTab = InsightsTab.BUDGETS; goTop(InsightsRoute) }
                                    is Notice.Review -> { goTop(MoreRoute); nav.navigate(ReviewRoute) }
                                    is Notice.Habits -> { goTop(MoreRoute); nav.navigate(HabitsRoute) }
                                }
                            },
                        )
                    }
                    composable<AccountsRoute> {
                        // List-detail: two panes on expanded width, otherwise navigate to the detail screen.
                        var selected by rememberSaveable { mutableLongStateOf(0L) }
                        val detailVm: AccountDetailViewModel = hiltViewModel()
                        if (wide) {
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) {
                                    AccountsScreen(onOpen = { selected = it }, onAdd = { nav.navigate(AccountEditRoute()) }, onPayCard = accountVm::openPay, selectedId = selected)
                                }
                                VerticalDivider()
                                Box(Modifier.weight(1.3f).fillMaxHeight()) {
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
                                            onPayCard = accountVm::openPay,
                                            onCorrect = accountVm::openCorrect,
                                        )
                                    } else {
                                        EmptyState("🏦", stringResource(R.string.account_select_hint), Modifier.align(Alignment.Center))
                                    }
                                }
                            }
                        } else {
                            AccountsScreen(onOpen = { nav.navigate(AccountDetailRoute(it)) }, onAdd = { nav.navigate(AccountEditRoute()) }, onPayCard = accountVm::openPay)
                        }
                    }
                    composable<AccountDetailRoute> { e ->
                        val id = e.toRoute<AccountDetailRoute>().id
                        AccountDetailScreen(
                            accountId = id,
                            vm = hiltViewModel(),
                            onBack = { back() },
                            onEdit = { nav.navigate(AccountEditRoute(it)) },
                            onAddTx = { aid, type -> addVm.open(AddRequest(accountId = aid, type = type)) },
                            onOpenTx = openTx,
                            onDuplicateTx = duplicateTx,
                            onDeleteTx = deleteTx,
                            onPayCard = accountVm::openPay,
                            onCorrect = accountVm::openCorrect,
                        )
                    }
                    composable<AccountEditRoute> { AccountEditScreen(onBack = { back() }) }
                    composable<InsightsRoute> {
                        InsightsScreen(
                            tab = insightsTab,
                            onTab = { insightsTab = it },
                            onEditBudget = { id -> requestNotifications(); nav.navigate(BudgetEditRoute(id)) },
                            onRequestNotifications = requestNotifications,
                            onOpenYear = { nav.navigate(YearRoute(it)) { launchSingleTop = true } },
                            onOpenTx = openTx,
                        )
                    }
                    composable<YearRoute> { com.androidwalesir.accuratemoneytracker.ui.feature.year.YearScreen(onBack = { back() }) }
                    composable<BudgetEditRoute> { BudgetEditScreen(onBack = { back() }) }
                    composable<RecurringRoute> {
                        RecurringListScreen(onBack = { back() }, onEdit = { id -> requestNotifications(); nav.navigate(RecurringEditRoute(id)) })
                    }
                    composable<RecurringEditRoute> { RecurringEditScreen(onBack = { back() }) }
                    composable<MoreRoute> {
                        val lendingBadge by hiltViewModel<LendingBadgeViewModel>().badge.collectAsStateWithLifecycle()
                        MoreScreen(
                            onCategories = { nav.navigate(CategoriesRoute) },
                            onRecurring = { nav.navigate(RecurringRoute) },
                            onSettings = { nav.navigate(SettingsRoute) },
                            onProjects = { if (projectsTab) goTop(ProjectsRoute) else nav.navigate(ProjectsRoute) },
                            onLending = { nav.navigate(LendingRoute) },
                            onHabits = { nav.navigate(HabitsRoute) },
                            onGoals = { nav.navigate(GoalsRoute) },
                            onSubscriptions = { nav.navigate(SubscriptionsRoute) },
                            onReview = { nav.navigate(ReviewRoute) },
                            onImport = { nav.navigate(ImportRoute) },
                            reviewCount = reviewCount,
                            lending = lendingBadge,
                            bills = moreBills, habits = moreHabits,
                        )
                    }
                    composable<ReviewRoute> {
                        ReviewScreen(
                            onBack = { back() },
                            onEdit = { addVm.open(AddRequest(detectionId = it)) },
                            onSettings = { nav.navigate(DetectionSettingsRoute) },
                            onFixWithAi = { nav.navigate(SmartAddRoute(detectionId = it)) },
                        )
                    }
                    composable<SmartAddRoute> {
                        SmartAddScreen(onBack = { back() }, onAiSettings = { goTop(MoreRoute); nav.navigate(AiSettingsRoute) }, onReminder = { goTop(MoreRoute); nav.navigate(ReminderSettingsRoute) }, onOpenTx = openTx)
                    }
                    composable<ImportRoute> { ImportScreen(onBack = { back() }) }
                    composable<AiSettingsRoute> { AiSettingsScreen(onBack = { back() }, onPlayground = { nav.navigate(AiPlaygroundRoute) }) }
                    composable<AiPlaygroundRoute> { AiPlaygroundScreen(onBack = { back() }, onSettings = { back() }) }
                    composable<DetectionSettingsRoute> {
                        DetectionSettingsScreen(
                            onBack = { back() },
                            onReview = { nav.navigate(ReviewRoute) { popUpTo<DetectionSettingsRoute> { inclusive = true } } },
                        )
                    }
                    composable<ProjectsRoute> {
                        // Under More (no tab yet) there is no bar to leave room for.
                        CompositionLocalProvider(LocalNavBarSpace provides if (projectsTab) barSpace else 0.dp) {
                            ProjectsScreen(
                                onBack = if (projectsTab) null else ({ back() }),
                                onOpen = { nav.navigate(ProjectDetailRoute(it)) },
                                onAdd = { nav.navigate(ProjectEditRoute()) },
                            )
                        }
                    }
                    composable<ProjectEditRoute> {
                        ProjectEditScreen(
                            onBack = { back() },
                            onSaved = { id, isNew ->
                                back()
                                if (isNew) {
                                    // The first project adds the Projects tab: leave More's stack so More works again.
                                    nav.popBackStack(MoreRoute, inclusive = false)
                                    goTop(ProjectsRoute)
                                    nav.navigate(ProjectDetailRoute(id))
                                }
                            },
                        )
                    }
                    composable<ProjectDetailRoute> { e ->
                        val id = e.toRoute<ProjectDetailRoute>().id
                        ProjectDetailScreen(
                            onBack = { back() },
                            onEdit = { nav.navigate(ProjectEditRoute(it)) },
                            onOpenProject = { nav.navigate(ProjectDetailRoute(it)) },
                            onOpenTx = openTx,
                            onAddTx = { addVm.open(AddRequest(projectId = id, type = TransactionType.EXPENSE)) },
                        )
                    }
                    composable<LendingRoute> {
                        LendingScreen(
                            onBack = { back() },
                            onOpen = { nav.navigate(LoanDetailRoute(it)) },
                            onAdd = { requestNotifications(); nav.navigate(LoanEditRoute) },
                            onAsk = { askVm.open(listOf(it)) },
                        )
                    }
                    composable<LoanEditRoute> {
                        LoanEditScreen(onBack = { back() }, onSaved = { id -> back(); nav.navigate(LoanDetailRoute(id)) })
                    }
                    composable<LoanDetailRoute> { LoanDetailScreen(onBack = { back() }, onOpenTx = openTx, onAsk = { askVm.open(listOf(it)) }) }
                    composable<SubscriptionsRoute> {
                        SubscriptionsScreen(onBack = { back() }, onOpenTx = openTx, onOpenRule = { nav.navigate(RecurringEditRoute(it)) }, onReminder = requestNotifications)
                    }
                    composable<GoalsRoute> { com.androidwalesir.accuratemoneytracker.ui.feature.goals.GoalsScreen(onBack = { back() }) }
                    composable<HabitsRoute> {
                        HabitsScreen(onBack = { back() }, onEdit = { id -> requestNotifications(); nav.navigate(HabitEditRoute(id)) })
                    }
                    composable<HabitEditRoute> { HabitEditScreen(onBack = { back() }) }
                    composable<CategoriesRoute> {
                        CategoriesScreen(
                            onBack = { back() },
                            onOpen = { nav.navigate(CategoryEditRoute(id = it)) },
                            onAdd = { income, parent -> nav.navigate(CategoryEditRoute(parentId = parent, income = income)) },
                        )
                    }
                    composable<CategoryEditRoute> { CategoryEditScreen(onBack = { back() }) }
                    composable<SettingsRoute> {
                        SettingsScreen(onBack = { back() }, onTopic = { t, backUpNow -> nav.navigate(SettingsTopicRoute(t.name, backUpNow)) }, onOpen = openSetting)
                    }
                    composable<SettingsTopicRoute> { entry ->
                        val route = entry.toRoute<SettingsTopicRoute>()
                        SettingsTopicScreen(SettingsTopic.valueOf(route.topic), route.backUpNow, onBack = { back() }, onOpen = openSetting)
                    }
                    composable<ReminderSettingsRoute> { ReminderSettingsScreen(onBack = { back() }) }
                    composable<ClearDataRoute> { ClearDataScreen(onBack = { back() }) }
                    composable<DesignRoute> { DesignScreen(onBack = { back() }) }
                    composable<AboutRoute> { AboutScreen(onBack = { back() }) }
                    composable<AnimationSettingsRoute> { AnimationSettingsScreen(onBack = { back() }) }
                    composable<SearchRoute> { SearchScreen(onBack = { back() }, onOpenTx = openTx) }
                }
            }
            AnimatedVisibility(
                pillShown, Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(spring(0.7f, Spring.StiffnessMediumLow)) { it * 2 }, exit = slideOutVertically { it * 2 },
            ) {
                FloatingNavBar(
                    items = tabs.map { t ->
                        NavPillItem(stringResource(t.label), t.icon(), if (t.route == MoreRoute) reviewCount else 0, dot = t.route == MoreRoute && moreDot) { goTop(t.route) }
                    },
                    selected = tabs.indexOfFirst { dest?.hasRoute(it.cls) == true },
                    modifier = Modifier.navigationBarsPadding().tourTarget(TourTarget.NAV),
                )
            }
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (pillShown) barSpace + 8.dp else 16.dp),
            )
            ToastHost(Modifier.align(Alignment.TopCenter).statusBarsPadding())
            TourOverlay(tour) {
                tour.step = null
                settingsVm.endTour()
                goTop(CalendarRoute)
            }
        }
        AddTransactionSheet(addVm, onFavourites = { if (it == null) favVm.openList() else favVm.edit(it) })
        FavouriteSheets(favVm)
        AskSheet(askVm)
        AccountSheets(accountVm)
    }
}


/**
 * Returns a function that asks for POST_NOTIFICATIONS (API 33+) once, in context: when the user
 * sets up a budget, a recurring rule or the summary notification. Older APIs need no runtime permission.
 */
@Composable
fun rememberNotificationPermission(): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    return remember(context, launcher) {
        {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
