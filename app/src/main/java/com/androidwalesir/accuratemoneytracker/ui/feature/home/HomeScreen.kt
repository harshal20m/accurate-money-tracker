package com.androidwalesir.accuratemoneytracker.ui.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.androidwalesir.accuratemoneytracker.ui.StartPicture
import com.androidwalesir.accuratemoneytracker.ui.components.AddButton
import com.androidwalesir.accuratemoneytracker.ui.components.WidgetsStuckCard
import com.androidwalesir.accuratemoneytracker.ui.theme.solidCard
import com.androidwalesir.accuratemoneytracker.ui.theme.LocalDesign
import com.androidwalesir.accuratemoneytracker.domain.Notice
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import com.androidwalesir.accuratemoneytracker.data.prefs.ScreenAnimation
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedVisibility
import com.androidwalesir.accuratemoneytracker.ui.components.LiveDot
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.AiDownloadCard
import com.androidwalesir.accuratemoneytracker.ui.tour.tourTarget
import com.androidwalesir.accuratemoneytracker.ui.tour.TourTarget
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyStatTile
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.domain.BudgetStatus
import com.androidwalesir.accuratemoneytracker.domain.Forecast
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.domain.CalendarMath
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private const val PAGES = 2400
private const val CENTER = PAGES / 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    prefs: UserPrefs,
    onAdd: (LocalDate) -> Unit,
    onOpenTx: (Long) -> Unit,
    onDuplicateTx: (Long) -> Unit,
    onDeleteTx: (Long) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenYear: (Int) -> Unit = {},
    onOpenDetection: () -> Unit = {},
    onOpenAi: () -> Unit = {},
    /** Detected transactions waiting in the review inbox. */
    reviewCount: Int = 0,
    onOpenReview: () -> Unit = {},
    onTellAi: () -> Unit = {},
    /** What a reminder behind the bell is about. */
    onOpenNotice: (Notice) -> Unit = {},
    vm: CalendarViewModel = hiltViewModel(),
    noticesVm: NoticesViewModel = hiltViewModel(),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val locale = LocalFormatting.current.locale
    val today = LocalToday.current
    val thisMonth = YearMonth.from(today)
    val thisWeek = CalendarMath.weekStart(today, settings.firstDayOfWeek)
    var selectedEpoch by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedEpoch)
    var sheetDayEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    val monthPager = rememberPagerState(initialPage = CENTER) { PAGES }
    val weekPager = rememberPagerState(initialPage = CENTER) { PAGES }
    val scope = rememberCoroutineScope()

    // A new day has begun, or the screen came back from an earlier one: start on it, like after a fresh start.
    var openedOn by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    LaunchedEffect(today) {
        if (openedOn == today.toEpochDay()) return@LaunchedEffect
        openedOn = today.toEpochDay()
        selectedEpoch = openedOn
        if (settings.weekMode) weekPager.scrollToPage(CENTER) else monthPager.scrollToPage(CENTER)
    }

    val shownMonth = thisMonth.plusMonths((monthPager.currentPage - CENTER).toLong())
    val shownWeek = thisWeek.plusWeeks((weekPager.currentPage - CENTER).toLong())
    val headerFrom = if (settings.weekMode) shownWeek else shownMonth.atDay(1)
    val headerTo = if (settings.weekMode) shownWeek.plusDays(6) else shownMonth.atEndOfMonth()
    val headerRead by remember(headerFrom, headerTo) { vm.totals(headerFrom, headerTo) }.collectAsState(vm.lastTotals(headerFrom, headerTo))
    val header = headerRead ?: RangeTotals()
    val budget by vm.budget.collectAsStateWithLifecycle()
    val forecast by vm.forecast.collectAsStateWithLifecycle()
    var forecastSheet by rememberSaveable { mutableStateOf(false) }
    // Nothing is shown before it's read: zeros would be wrong figures, and the calendar would jump when the budget comes.
    val figuresRead = settings.known && headerRead != null && budget.known && forecast.known
    if (figuresRead) SideEffect { StartPicture.figuresAreThere() } else StartPicture.waitForFigures()
    forecast.forecast?.takeIf { forecastSheet }?.let { f -> settings.baseCurrency?.let { ForecastSheet(f, it, budget.status?.limitMinor, forecast.categories) { forecastSheet = false } } }
    var totalsSheet by rememberSaveable { mutableStateOf<TotalKind?>(null) }
    var monthSheet by rememberSaveable { mutableStateOf(false) }
    fun goToMonth(m: YearMonth) {
        val day = if (m == thisMonth) today else m.atDay(1)
        scope.launch {
            if (settings.weekMode) weekPager.scrollToPage(CENTER + ChronoUnit.WEEKS.between(thisWeek, CalendarMath.weekStart(day, settings.firstDayOfWeek)).toInt())
            else monthPager.scrollToPage(CENTER + ChronoUnit.MONTHS.between(thisMonth, m).toInt())
        }
        selectedEpoch = day.toEpochDay()
    }
    val dragged by monthPager.interactionSource.collectIsDraggedAsState()
    SwipeHintEffect(monthPager, dragged, showHint = prefs.tourDone && !prefs.monthSwipeSeen && !settings.weekMode, still = prefs.screenAnimation == ScreenAnimation.NONE, onSwiped = { vm.monthSwiped() })
    val onCurrent = if (settings.weekMode) shownWeek == thisWeek else shownMonth == thisMonth

    fun goToToday() {
        scope.launch { if (settings.weekMode) weekPager.animateScrollToPage(CENTER) else monthPager.animateScrollToPage(CENTER) }
        selectedEpoch = today.toEpochDay()
    }
    fun switchMode() {
        // Keep the same period in view when switching modes.
        if (settings.weekMode) {
            scope.launch { monthPager.scrollToPage(CENTER + ChronoUnit.MONTHS.between(thisMonth, YearMonth.from(selected)).toInt()) }
        } else {
            val target = if (YearMonth.from(selected) == shownMonth) selected else shownMonth.atDay(1)
            scope.launch { weekPager.scrollToPage(CENTER + ChronoUnit.WEEKS.between(thisWeek, CalendarMath.weekStart(target, settings.firstDayOfWeek)).toInt()) }
            selectedEpoch = target.toEpochDay()
        }
        vm.toggleWeekMode()
    }
    val notices by noticesVm.notices.collectAsStateWithLifecycle()
    val noticeCategories by noticesVm.categories.collectAsStateWithLifecycle()
    var noticeSheet by rememberSaveable { mutableStateOf(false) }
    val design = LocalDesign.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // Tapping the month opens the list of months.
                    Row(
                        Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(R.string.month_choose)) { monthSheet = true }.padding(vertical = 6.dp).testTag("month_title"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        if (settings.weekMode) DateTimeFormatter.ofPattern("d MMM", locale).format(shownWeek) + " – " +
                            DateTimeFormatter.ofPattern("d MMM", locale).format(shownWeek.plusDays(6))
                        else DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(shownMonth),
                        Modifier.weight(1f, fill = false), maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 22.sp),
                      )
                      Icon(Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.primary)
                    }
                },
                actions = {
                    NoticeBell(notices) { noticeSheet = true }
                    IconButton(onClick = onOpenSearch) { Icon(Icons.Filled.Search, stringResource(R.string.action_search)) }
                    IconButton(onClick = onOpenSettings) {
                        val update = prefs.updates.newVersion != null
                        Box {
                            Icon(Icons.Filled.Settings, stringResource(if (update) R.string.settings_with_update else R.string.settings_title))
                            if (update) LiveDot(Modifier.align(Alignment.TopEnd).testTag("update_dot"))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
          Column(Modifier.padding(bottom = LocalNavBarSpace.current), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Describe one or many entries in words; nothing is saved before the user checks them.
            val tellAi = stringResource(R.string.smart_fab)
            androidx.compose.material3.SmallExtendedFloatingActionButton(
                onClick = onTellAi,
                // Only the icon is read out, see AddButton.
                icon = { Text("✨", Modifier.clearAndSetSemantics { contentDescription = tellAi }) },
                text = { Text(tellAi) },
                containerColor = design?.aiButton ?: MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = design?.onAiButton ?: MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.testTag("fab_ai").tourTarget(TourTarget.TELL_AI),
            )
            AddButton(
                stringResource(R.string.tx_add),
                // The month doesn't show which day was opened last, so there it means today (the day's own sheet adds to that day).
                { onAdd(if (settings.weekMode) selected else if (onCurrent) today else if (YearMonth.from(selected) == shownMonth) selected else shownMonth.atDay(1)) },
                containerColor = design?.addButton ?: MaterialTheme.colorScheme.primaryContainer,
                contentColor = design?.onAddButton ?: MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("fab_add").tourTarget(TourTarget.ADD),
            )
          }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().alpha(if (figuresRead) 1f else 0f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val pending = SetupItem.available.filterNot { it in prefs.setupCompleted }
                if (!prefs.setupChecklistDismissed && pending.isNotEmpty()) {
                    SetupChecklistCard(
                        pending = pending,
                        onOpen = { item ->
                            vm.markSetupDone(item)
                            when (item) {
                                SetupItem.ACCOUNTS -> onOpenAccounts()
                                SetupItem.PERIODS -> onOpenSettings()
                                SetupItem.CATEGORIES -> onOpenCategories()
                                SetupItem.BUDGET -> onOpenBudget()
                                SetupItem.APP_LOCK, SetupItem.BACKUP -> onOpenSettings()
                                SetupItem.DETECTION -> onOpenDetection()
                                SetupItem.AI_ASSISTANT -> onOpenAi()
                            }
                        },
                        onSkip = { vm.markSetupDone(it) },
                        onDismiss = { vm.dismissChecklist() },
                    )
                }
                com.androidwalesir.accuratemoneytracker.ui.feature.year.YearOfferCard(onOpenYear)
                AiDownloadCard()
                WidgetsStuckCard()
                if (reviewCount > 0) {
                    HeroCard(Modifier.fillMaxWidth().testTag("review_banner"), Tone.TERTIARY, onClick = onOpenReview) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("📥", style = MaterialTheme.typography.titleLarge)
                            Text(
                                androidx.compose.ui.res.pluralStringResource(R.plurals.review_banner, reviewCount, reviewCount),
                                Modifier.weight(1f).padding(start = 12.dp),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        }
                    }
                }
                val showsToday = !today.isBefore(headerFrom) && !today.isAfter(headerTo)
                settings.baseCurrency?.let { Box(Modifier.tourTarget(TourTarget.TOTALS)) { SummaryHeader(header, it, budget.status?.takeIf { showsToday }, forecast.forecast?.takeIf { showsToday }, onForecast = { forecastSheet = true }, onConvert = if (settings.converts) null else ({ vm.convertCurrencies() })) { kind -> totalsSheet = kind } } }
                CalendarModeRow(settings.weekMode, onCurrent, onSwitch = ::switchMode, onToday = ::goToToday)
                WeekdayHeader(settings.firstDayOfWeek)

                if (!settings.weekMode) {
                    HorizontalPager(monthPager, Modifier.tourTarget(TourTarget.CALENDAR), beyondViewportPageCount = 1, verticalAlignment = Alignment.Top) { page ->
                        val month = thisMonth.plusMonths((page - CENTER).toLong())
                        val totals by remember(month) { vm.monthTotals(month) }.collectAsState(vm.lastTotals(month.atDay(1), month.atEndOfMonth()) ?: RangeTotals())
                        MonthGrid(
                            cells = remember(month, settings.firstDayOfWeek) { CalendarMath.monthCells(month, settings.firstDayOfWeek) },
                            totals = totals,
                            base = settings.baseCurrency,
                            today = today,
                            selected = null,
                            onDayClick = { d -> selectedEpoch = d.toEpochDay(); sheetDayEpoch = d.toEpochDay() },
                        )
                    }
                    AnimatedVisibility(!prefs.monthSwipeSeen, Modifier.align(Alignment.CenterHorizontally)) { SwipePill() }
                } else {
                    HorizontalPager(weekPager, verticalAlignment = Alignment.Top) { page ->
                        val start = thisWeek.plusWeeks((page - CENTER).toLong())
                        val totals by remember(start) { vm.totals(start, start.plusDays(6)) }.collectAsState(vm.lastTotals(start, start.plusDays(6)) ?: RangeTotals())
                        WeekRow(start, totals, settings.baseCurrency, today, selected) { d -> selectedEpoch = d.toEpochDay() }
                    }
                    val dayRows by remember(selected) { vm.day(selected) }.collectAsState(null)
                    // Text needs a quiet ground below the week.
                    Surface(shape = RoundedCornerShape(28.dp), color = if (design != null) solidCard() else Color.Transparent) { DayContent(
                        date = selected,
                        read = dayRows,
                        base = settings.baseCurrency,
                        onOpenTx = onOpenTx,
                        onDuplicateTx = onDuplicateTx,
                        onDeleteTx = onDeleteTx,
                        onAdd = { onAdd(selected) },
                        inline = true,
                    ) }
                }
                Spacer(Modifier.height(160.dp + LocalNavBarSpace.current))
            }
        }
    }

    if (noticeSheet) NoticeSheet(
        notices, noticeCategories, settings.baseCurrency, prefs.loanDays,
        onOpen = { noticeSheet = false; onOpenNotice(it) }, onClear = { noticesVm.clear(it) }, onLoanDays = { noticesVm.setLoanDays(it) }, onDismiss = { noticeSheet = false },
    )

    val sheetBase = settings.baseCurrency
    if (totalsSheet != null && sheetBase != null) {
        TotalsSheet(
            kind = totalsSheet!!,
            from = headerFrom,
            to = headerTo,
            totals = header,
            base = sheetBase,
            onDismiss = { totalsSheet = null },
            onOpenTx = onOpenTx,
            onOpenAccounts = onOpenAccounts,
        )
    }

    if (monthSheet && sheetBase != null) {
        MonthPickerSheet(
            shown = if (settings.weekMode) YearMonth.from(selected) else shownMonth, now = thisMonth, base = sheetBase, vm = vm,
            onMonth = { if (it != (if (settings.weekMode) YearMonth.from(selected) else shownMonth)) goToMonth(it) }, onDismiss = { monthSheet = false },
        )
    }

    sheetDayEpoch?.let { epoch ->
        DaySheet(
            date = LocalDate.ofEpochDay(epoch),
            vm = vm,
            base = settings.baseCurrency,
            onDismiss = { sheetDayEpoch = null },
            onOpenTx = onOpenTx,
            onDuplicateTx = onDuplicateTx,
            onDeleteTx = onDeleteTx,
            onAdd = { onAdd(LocalDate.ofEpochDay(epoch)) },
        )
    }
}

/** Month or week, right above the calendar it changes, and the way back to today. */
@Composable
private fun CalendarModeRow(week: Boolean, onCurrent: Boolean, onSwitch: () -> Unit, onToday: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        val design = LocalDesign.current
        Surface(shape = CircleShape, color = design?.card ?: MaterialTheme.colorScheme.surfaceContainerHigh, border = design?.let { BorderStroke(1.dp, it.line) }) {
            Row(Modifier.padding(3.dp).selectableGroup()) {
                listOf(false to R.string.cal_mode_month, true to R.string.cal_mode_week).forEach { (isWeek, label) ->
                    val on = isWeek == week
                    Box(
                        Modifier.height(34.dp).clip(CircleShape).background(if (on) design?.accent ?: MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .selectable(on, role = Role.Tab) { if (!on) onSwitch() }.padding(horizontal = 18.dp).testTag(if (isWeek) "cal_week" else "cal_month"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(label), style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (on) design?.onAccent ?: MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (!onCurrent) TextButton(onClick = onToday, modifier = Modifier.testTag("cal_today")) { Text(stringResource(R.string.cal_today)) }
    }
}

/** Until the first swipe: the calendar peeks at its neighbour once, which shows that it can be moved. */
@Composable
private fun SwipeHintEffect(pager: PagerState, dragged: Boolean, showHint: Boolean, still: Boolean, onSwiped: () -> Unit) {
    var start by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(dragged) { if (dragged && start == null) start = pager.settledPage }
    // Counts only when a finger moved it to another month.
    LaunchedEffect(pager.settledPage) { start?.let { if (it != pager.settledPage && showHint) onSwiped() } }
    var peeked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showHint) {
        if (!showHint || peeked || still) return@LaunchedEffect
        delay(1_200)
        if (pager.isScrollInProgress) return@LaunchedEffect
        peeked = true
        val by = pager.layoutInfo.pageSize * 0.22f
        pager.animateScrollBy(by, tween(450))
        pager.animateScrollBy(-by, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
    }
}

/** "Swipe to change the month", below the calendar until the user has done it. */
@Composable
private fun SwipePill() {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.testTag("month_swipe_hint")) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, Modifier.size(18.dp))
            Text(stringResource(R.string.month_swipe_hint), style = MaterialTheme.typography.labelLarge)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SummaryHeader(t: RangeTotals, base: CurrencyCode, budget: BudgetStatus?, forecast: Forecast?, onForecast: () -> Unit, onConvert: (() -> Unit)?, onOpen: (TotalKind) -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = LocalDesign.current?.let { BorderStroke(1.dp, it.line) }, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(bottom = 12.dp)) {
            if (budget != null) BudgetRing(budget, base)
            if (forecast != null) ForecastLine(forecast, base, Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp), onForecast)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyStatTile("💸", stringResource(R.string.cal_spent), Money(t.expenseMinor, base), expenseColor(),
                    Modifier.weight(1f).testTag("stat_spent")) { onOpen(TotalKind.SPENT) }
                MoneyStatTile("💰", stringResource(R.string.cal_income), Money(t.incomeMinor, base), incomeColor(),
                    Modifier.weight(1f).testTag("stat_income")) { onOpen(TotalKind.INCOME) }
                MoneyStatTile("⚖️", stringResource(R.string.cal_net), Money(t.incomeMinor - t.expenseMinor, base), Color.Unspecified,
                    Modifier.weight(1f).testTag("stat_net")) { onOpen(TotalKind.NET) }
            }
            if (t.unconverted > 0) {
                Text(
                    pluralStringResource(R.plurals.cal_unconverted_note_plural, t.unconverted, t.unconverted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
                onConvert?.let {
                    androidx.compose.material3.TextButton(onClick = it, modifier = Modifier.padding(start = 4.dp).testTag("convert_all")) { Text("💱  " + stringResource(R.string.cal_convert)) }
                }
            }
        }
    }
}

/** "Finish setting up": progress, the next two steps, and the rest behind "Show more". */
@Composable
private fun SetupChecklistCard(
    pending: List<SetupItem>,
    onOpen: (SetupItem) -> Unit,
    onSkip: (SetupItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val total = SetupItem.available.size
    val done = total - pending.size
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.checklist_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.checklist_progress, done, total), style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.checklist_dismiss)) }
            }
            LinearProgressIndicator(
                progress = { done.toFloat() / total },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            )
            val shown = if (expanded) pending else pending.take(2)
            shown.forEachIndexed { i, item ->
                if (i > 0) GroupDivider()
                ListItem(
                    leadingContent = { RowIcon(item.icon(), Tone.PRIMARY) },
                    headlineContent = { Text(stringResource(item.titleRes()), fontWeight = FontWeight.Medium) },
                    trailingContent = { TextButton(onClick = { onSkip(item) }) { Text(stringResource(R.string.action_skip)) } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onOpen(item) },
                )
            }
            if (pending.size > 2) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(if (expanded) stringResource(R.string.checklist_less) else stringResource(R.string.checklist_more, pending.size - 2))
                }
            }
        }
    }
}

private fun SetupItem.icon() = when (this) {
    SetupItem.ACCOUNTS -> "💳"
    SetupItem.PERIODS -> "📅"
    SetupItem.CATEGORIES -> "🏷️"
    SetupItem.BUDGET -> "🎯"
    SetupItem.APP_LOCK -> "🔒"
    SetupItem.BACKUP -> "💾"
    SetupItem.DETECTION -> "📨"
    SetupItem.AI_ASSISTANT -> "✨"
}

private fun SetupItem.titleRes() = when (this) {
    SetupItem.ACCOUNTS -> R.string.checklist_accounts
    SetupItem.PERIODS -> R.string.checklist_periods
    SetupItem.CATEGORIES -> R.string.checklist_categories
    SetupItem.BUDGET -> R.string.checklist_budget
    SetupItem.APP_LOCK -> R.string.checklist_app_lock
    SetupItem.BACKUP -> R.string.checklist_backup
    SetupItem.DETECTION -> R.string.checklist_detection
    SetupItem.AI_ASSISTANT -> R.string.checklist_ai
}

/** Remaining overall monthly budget: a ring with the percentage spent and the amount left. */
@Composable
private fun BudgetRing(b: BudgetStatus, base: CurrencyCode) {
    val f = LocalFormatting.current.money
    val over = b.remainingMinor < 0
    val left = if (over) stringResource(R.string.budget_over_by, f.format(Money(-b.remainingMinor, base)))
    else stringResource(R.string.budget_left, f.format(Money(b.remainingMinor, base)))
    val color = if (over || b.percent >= 80) expenseColor() else MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${b.percent}%. $left" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { b.fraction.coerceIn(0f, 1f) },
                color = color,
                strokeWidth = 5.dp,
                gapSize = 0.dp,
                modifier = Modifier.size(48.dp),
            )
            Text("${b.percent}%", style = MaterialTheme.typography.labelSmall)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(R.string.budget_monthly_header), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(left, style = MaterialTheme.typography.titleSmall, color = if (over) expenseColor() else MaterialTheme.colorScheme.onSurface)
        }
    }
}
