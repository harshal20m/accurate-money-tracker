package com.androidwalesir.accuratemoneytracker.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.text.format.DateFormat
import android.util.Log
import android.util.TypedValue
import androidx.core.content.edit
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.runComposition
import com.androidwalesir.accuratemoneytracker.core.locale.forDates
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.GoalMath
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.work.BackgroundTasks
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.delay
import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import com.androidwalesir.accuratemoneytracker.domain.CalendarMath
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.glance.ImageProvider
import androidx.glance.ColorFilter
import androidx.glance.semantics.semantics
import androidx.glance.semantics.contentDescription
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BudgetStatus
import com.androidwalesir.accuratemoneytracker.ui.formattingLocale
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DayTextStyle
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun prefs(): UserPrefsRepository
    fun transactions(): TransactionRepository
    fun budgets(): BudgetRepository
    fun database(): AppDatabase
}

/** One of the user's most used categories. */
class QuickCategory(val id: Long, val icon: String, val name: String)

/** The savings goal and the recurring payment to show; null when there's none. */
class GoalFigures(val icon: String, val name: String, val leftMinor: Long, val fraction: Float, val currency: CurrencyCode)
class NextPayment(val icon: String, val name: String, val amount: Money, val day: LocalDate)

/** Everything the widgets show, loaded once per update (base-currency totals, like the calendar). */
data class WidgetData(
    val ready: Boolean,
    val base: CurrencyCode?,
    val today: LocalDate,
    val todaySpent: Long,
    val weekSpent: Long,
    val month: DateRange,
    val monthSpent: Long,
    val budget: BudgetStatus?,
    val dayExpense: Map<Int, Long>,
    val firstDay: DayOfWeek,
    val f: MoneyFormatter,
    val ctx: Context,
    val look: WidgetLook,
    /** The seven days up to today, oldest first. */
    val lastDays: List<Pair<LocalDate, Long>> = emptyList(),
    val quick: List<QuickCategory> = emptyList(),
    val goal: GoalFigures? = null,
    val next: NextPayment? = null,
    /** The app's language, for weekday names. */
    val locale: Locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault(),
    /** The app's language as it's written in the user's region: "25 Dec" in India, "Dec 25" in the US. */
    val dates: Locale = locale,
) {
    fun percent(part: Float): String = java.text.NumberFormat.getPercentInstance(formattingLocale(locale, "")).format(part.toDouble())

    /** "1.4K", or nothing while amounts are hidden. */
    fun compact(minor: Long) = if (f.hidesAmounts) "" else base?.let { f.formatCompact(Money(minor, it)) } ?: ""

    fun money(minor: Long) = base?.let { f.format(Money(minor, it)) } ?: ""

    /** A date without its year: "25 Dec", or "Fri, 25 Dec". */
    fun day(d: LocalDate, weekday: Boolean = false): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(dates, if (weekday) "EEEdMMM" else "dMMM"), dates).format(d)

    /** The largest font from [sp] down to [min] for the most exact way to write the amount that fits at all; [sp] if none does. */
    fun fontFor(minor: Long, widthDp: Float, sp: Int, min: Int, decimals: Boolean = true): Int {
        val m = Money(minor, base ?: return sp)
        return forms(m, decimals).dropLast(1).firstNotNullOfOrNull { t -> (sp downTo min).firstOrNull { width(t, it) <= widthDp } } ?: sp
    }

    /** The most exact way to write the amount that fits [widthDp] in bold [sp] text. */
    fun money(minor: Long, widthDp: Float, sp: Int, decimals: Boolean = true): String = base?.let { money(Money(minor, it), widthDp, sp, decimals) } ?: ""

    fun money(m: Money, widthDp: Float, sp: Int, decimals: Boolean = true): String =
        forms(m, decimals).let { all -> all.firstOrNull { width(it, sp) <= widthDp } ?: all.minBy { it.length } }

    /** From the most exact to the shortest: "₹32,419.50", "₹32,420", "₹32.42K", "₹32.4K", "₹32K". */
    private fun forms(m: Money, decimals: Boolean) =
        listOfNotNull(f.format(m).takeIf { decimals }, f.formatWhole(m)) + (2 downTo 0).map { f.formatCompactCurrency(m, it) }

    /** Widgets can't measure text; this is close for bold Roboto. */
    fun width(t: String, sp: Int): Float = dp(sp) * t.sumOf { ch ->
        when {
            ch.isDigit() || ch.category == CharCategory.CURRENCY_SYMBOL -> 0.58
            ch.isWhitespace() || ch in ".,'" -> 0.29
            ch.category == CharCategory.NON_SPACING_MARK -> 0.0
            ch.category == CharCategory.COMBINING_SPACING_MARK -> 0.3
            else -> 0.68
        }
    }.toFloat()

    /** How large text of [sp] really is: the phone's text size counts in widgets too. */
    fun dp(sp: Int): Float = ctx.resources.displayMetrics.let { TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp.toFloat(), it) / it.density }

    /** The height of one line in each of these sizes together. */
    fun lines(vararg sp: Int): Float = sp.map { dp(it) }.sum() * 1.35f

    /** Text sizes for lines below each other: as given when [high] has room for them, else all a bit smaller. */
    fun fit(high: Float, vararg sp: Int): List<Int> = (high / lines(*sp)).coerceAtMost(1f).let { k -> sp.map { (it * k).toInt().coerceAtLeast(6) } }

    companion object {
        suspend fun load(context: Context): WidgetData {
            val e = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            val p = e.prefs().prefs.first()
            val ctx = context.inAppLanguage()
            val locale = formattingLocale(ctx.resources.configuration.locales[0] ?: Locale.getDefault(), p.region)
            val f = MoneyFormatter(locale, p.hideAmounts)
            val today = LocalDate.now()
            val firstDay = BudgetRepository.firstDay(p)
            val month = Periods.monthContaining(today, p.monthStartDay)
            val base = p.baseCurrency
            if (!p.onboardingDone || base == null) {
                return WidgetData(false, null, today, 0, 0, month, 0, null, emptyMap(), firstDay, f, ctx, WidgetLook.of(ctx, p))
            }
            // A week can begin in the month before.
            val week = Periods.weekContaining(today, firstDay)
            val sevenAgo = today.minusDays(6)
            val all = e.transactions().observeDayTotals(minOf(week.startKey, month.startKey, DayKey.of(sevenAgo)), maxOf(week.endKey, month.endKey)).first()
            val totals = all.filter { it.localDate in month.startKey..month.endKey }
            val budget = e.budgets().statusesNow().firstOrNull { it.budget.categoryId == null && it.budget.period == BudgetPeriod.MONTHLY }
            val db = e.database()
            val categories = db.categoryDao().observeAll(includeArchived = true).first().associateBy { it.id }
            fun nameOf(id: Long?) = id?.let(categories::get)?.let { categoryName(it, ctx.resources) }
            val usual = db.transactionDao().mostUsedCategoryIds(TransactionType.EXPENSE, DayKey.of(today.minusDays(90)), QUICK).mapNotNull(categories::get)
            val quick = (usual + categories.values.filter { it.type == CategoryType.EXPENSE && it.parentId == null }.sortedBy { it.sortOrder }).filterNot { it.isArchived }.distinctBy { it.id }.take(QUICK)
            // The one that's closest; when all are reached, the last of them.
            val goals = db.goalDao().observeGoals().first().map { g -> g to GoalMath.plan(g.goal.targetMinor, g.savedMinor, null, today) }
            val goal = goals.filterNot { it.second.done }.maxByOrNull { it.second.fraction } ?: goals.lastOrNull()
            val next = db.recurringDao().observeAll().first().filter { it.isActive && it.type == TransactionType.EXPENSE }.minByOrNull { it.nextDueLocalDate }
            return WidgetData(
                ready = true, base = base, today = today,
                todaySpent = all.firstOrNull { it.localDate == DayKey.of(today) }?.expenseMinor ?: 0,
                weekSpent = all.filter { it.localDate in week.startKey..week.endKey }.sumOf { it.expenseMinor },
                month = month, monthSpent = totals.sumOf { it.expenseMinor }, budget = budget,
                dayExpense = totals.associate { it.localDate to it.expenseMinor },
                firstDay = firstDay, f = f, ctx = ctx, look = WidgetLook.of(ctx, p), dates = locale.forDates(),
                lastDays = (0L..6L).map { sevenAgo.plusDays(it) }.map { day -> day to (all.firstOrNull { it.localDate == DayKey.of(day) }?.expenseMinor ?: 0) },
                quick = quick.map { QuickCategory(it.id, it.icon, categoryName(it, ctx.resources)) },
                goal = goal?.let { (g, plan) -> GoalFigures(g.goal.icon, g.goal.name, plan.leftMinor, plan.fraction, CurrencyCode(g.goal.currency)) },
                next = next?.let { n ->
                    NextPayment(
                        n.categoryId?.let(categories::get)?.icon ?: "🔁", n.merchant ?: n.note ?: nameOf(n.categoryId) ?: ctx.getString(BackgroundTasks.kindLabel(n.kind)),
                        Money(n.amountMinor, CurrencyCode(n.currency)), DayKey.toDate(n.nextDueLocalDate),
                    )
                },
            )
        }

        /** As many categories as the widest widget has room for. */
        private const val QUICK = 6

        /**
         * Fresh data whenever the tables or settings behind the widgets change. A Glance session that is
         * still open when the worker calls update() would otherwise keep showing what it loaded first.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun changes(context: Context): Flow<WidgetData> {
            val e = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            val tables = e.database().invalidationTracker.createFlow("transactions", "budgets", "accounts", "categories", "goals", "goal_deposits", "recurring_rules", emitInitialState = false)
            // The system hands the new language on a moment after it was chosen.
            return merge(tables, e.prefs().prefs.drop(1), Widgets.languageChanged.onEach { delay(400) }, Widgets.newDay).mapLatest { load(context) }
        }
    }
}

object Widgets {
    /** The language (or the phone's text size) isn't in the app's settings, so an open widget has to be told. */
    val languageChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Midnight has passed ([NewDayReceiver]). */
    val newDay = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Every kind of widget with what draws it. */
    val kinds: Map<Class<out MoneyWidgetReceiver>, () -> MoneyWidget> = mapOf(
        TodayWidgetReceiver::class.java to ::TodayWidget, BudgetWidgetReceiver::class.java to ::BudgetWidget, HeatmapWidgetReceiver::class.java to ::HeatmapWidget,
        SummaryWidgetReceiver::class.java to ::SummaryWidget, LeftTodayWidgetReceiver::class.java to ::LeftTodayWidget, QuickAddWidgetReceiver::class.java to ::QuickAddWidget,
        LastDaysWidgetReceiver::class.java to ::LastDaysWidget, GoalWidgetReceiver::class.java to ::GoalWidget, NextPaymentWidgetReceiver::class.java to ::NextPaymentWidget,
    )

    /** What only widgets show and nobody else asks for a new picture of: entries and budgets do that themselves. */
    fun changes(context: Context): Flow<Set<String>> =
        EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).database().invalidationTracker
            .createFlow("goals", "goal_deposits", "recurring_rules", "categories", emitInitialState = false)

    /** For drawing after a broadcast. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val drawing = Mutex()
    private const val DAY = "day"
    private const val DRAWN = "drawn"
    private const val HINT_OFF = "hint_off"
    /** A broadcast may take ten seconds. */
    const val BROADCAST_MS = 9_000L
    /** One that takes this long is stuck, and mustn't hold up the others. */
    private const val ONE_MS = 20_000L
    internal val busy: Boolean get() = drawing.isLocked

    internal fun notes(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    /** The user doesn't want to be told that the phone stops the app. */
    fun hintOff(context: Context) = notes(context).getBoolean(HINT_OFF, false)
    fun hideHint(context: Context) = notes(context).edit { putBoolean(HINT_OFF, true) }

    private fun placed(context: Context, only: Class<out MoneyWidgetReceiver>? = null): List<Pair<Int, Class<out MoneyWidgetReceiver>>> {
        val system = AppWidgetManager.getInstance(context) ?: return emptyList()
        return kinds.keys.filter { only == null || it == only }.flatMap { kind -> system.getAppWidgetIds(ComponentName(context, kind)).map { it to kind } }
    }

    /** The widgets drawn since midnight. */
    private fun drawn(context: Context): Set<String> =
        notes(context).run { if (getInt(DAY, 0) == NewDayReceiver.today()) getStringSet(DRAWN, null).orEmpty() else emptySet() }

    internal fun drawnToday(context: Context) = drawn(context).let { done -> placed(context).all { "${it.first}" in done } }

    /**
     * Draws the placed widgets now, in this process. Glance's own `update` hands the work to a background job, and phones
     * that save power hold those back or stop the app before it runs: then the widget kept showing yesterday.
     * After a broadcast there's only [limitMs] for it, so those that don't show today yet come first.
     */
    @OptIn(ExperimentalGlanceApi::class)
    suspend fun draw(context: Context, only: Class<out MoneyWidgetReceiver>? = null, limitMs: Long = Long.MAX_VALUE) {
        val system = AppWidgetManager.getInstance(context) ?: return
        val manager = GlanceAppWidgetManager(context)
        withTimeoutOrNull(limitMs) {
            drawing.withLock {
                val day = NewDayReceiver.today()
                val before = drawn(context)
                for ((id, kind) in placed(context, only).sortedBy { "${it.first}" in before }) try {
                    val widget = kinds.getValue(kind)()
                    val picture = withTimeoutOrNull(ONE_MS) {
                        withContext(Dispatchers.Main) { widget.runComposition(context, manager.getGlanceIdBy(id), system.getAppWidgetOptions(id)).first() }
                    } ?: continue
                    system.updateAppWidget(id, picture)
                    if (day == NewDayReceiver.today()) drawn(context).let { notes(context).edit { putInt(DAY, day).putStringSet(DRAWN, it + "$id") } }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("Widgets", "${kind.simpleName} wasn't drawn", e)
                }
            }
        }
    }
}

internal fun addIntent(context: Context) =
    Intent(context, AppActivity::class.java).setAction(AppActivity.ACTION_ADD)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

internal fun openIntent(context: Context) =
    Intent(context, AppActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** Android 12+ rounds the corners itself; before, the shape is a tinted picture. */
internal fun GlanceModifier.rounded(color: ColorProvider, radius: androidx.compose.ui.unit.Dp, @androidx.annotation.DrawableRes shape: Int): GlanceModifier =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) background(color).cornerRadius(radius)
    else background(ImageProvider(shape), colorFilter = ColorFilter.tint(color))

internal fun screenIntent(context: Context, action: String) =
    Intent(context, AppActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/** What all widgets share: fresh figures, the app's look, and a tap that opens the app. */
abstract class MoneyWidget(private val wide: Int = 14, private val high: Int = 14) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = WidgetData.load(context)
        // The wallpaper first, so the widget is complete from its first picture on.
        first.look.prepare(context, GlanceAppWidgetManager(context).getAppWidgetSizes(id))
        provideContent {
            val d by remember { WidgetData.changes(context) }.collectAsState(first)
            Frame(context, d, GlanceModifier.padding(horizontal = wide.dp, vertical = high.dp), opens(d)) { Content(context, d) }
        }
    }

    /** What a tap opens (an action of [AppActivity]), or null for the start screen. */
    protected open fun opens(d: WidgetData): String? = null

    @Composable
    protected abstract fun Content(context: Context, d: WidgetData)
}

/** The app's colours and wallpaper around what a widget shows; a tap anywhere else opens the app. */
@Composable
private fun Frame(context: Context, d: WidgetData, padding: GlanceModifier, action: String?, content: @Composable () -> Unit) {
    val size = LocalSize.current
    // Drawn in the background: Glance composes on the main thread, often while the app itself is starting.
    val picture by produceState(d.look.drawn(context, size.width.value, size.height.value), d.look, size) {
        value = withContext(Dispatchers.Default) { d.look.picture(context, size.width.value, size.height.value) }
    }
    val image = picture
    val back = GlanceModifier.fillMaxSize().appWidgetBackground()
    GlanceTheme(d.look.colors) {
        Box(
            (if (image == null) back.rounded(d.look.background, 24.dp, R.drawable.widget_card)
            else back.background(ImageProvider(image), contentScale = ContentScale.FillBounds).cornerRadius(24.dp))
                .then(padding).clickable(actionStartActivity(if (action == null || !d.ready) openIntent(context) else screenIntent(context, action))),
        ) { if (d.ready) content() else NotSetUp(d) }
    }
}

@Composable
private fun NotSetUp(d: WidgetData) {
    Text(d.ctx.getString(R.string.widget_setup), style = TextStyle(color = GlanceTheme.colors.onSurface))
}

internal fun label(color: ColorProvider, size: Int = 12) = TextStyle(color = color, fontSize = size.sp)

@Composable
internal fun AddButton(context: Context, d: WidgetData, size: Dp) =
    Box(
        GlanceModifier.size(size).rounded(GlanceTheme.colors.primary, 20.dp, R.drawable.widget_circle)
            .semantics { contentDescription = d.ctx.getString(R.string.widget_add) }.clickable(actionStartActivity(addIntent(context))),
        contentAlignment = Alignment.Center,
    ) { Text("+", style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 22.sp, fontWeight = FontWeight.Medium)) }

private fun monthFont(d: WidgetData, wide: Float) = d.fontFor(d.monthSpent, wide - 48, 26, 18)
private fun monthHeaderHeight(d: WidgetData, wide: Float) = maxOf(40f, d.lines(13, monthFont(d, wide)))

/** This month in large with the add button beside it: the top of the two wider widgets. */
@Composable
private fun MonthHeader(context: Context, d: WidgetData, wide: Float) {
    val room = wide - 48
    val font = monthFont(d, wide)
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(d.ctx.getString(R.string.widget_this_month), maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium))
            Text(d.money(d.monthSpent, room, font), maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = font.sp, fontWeight = FontWeight.Bold))
        }
        AddButton(context, d, 40.dp)
    }
}

/** Above and below the two lines of a [Part]. */
private const val PART_PADDING = 12

/** A small tile: what it is, and the amount below. */
@Composable
private fun Part(label: String, amount: String, modifier: GlanceModifier) =
    Column(modifier.rounded(GlanceTheme.colors.secondaryContainer, 14.dp, R.drawable.widget_tile).padding(horizontal = 8.dp, vertical = (PART_PADDING / 2).dp)) {
        Text(label, style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 11.sp), maxLines = 1)
        Text(amount, style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }

/** Small (2x2): today in large, the week and the month below it, and a round add button. */
class TodayWidget : MoneyWidget() {
    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val size = LocalSize.current
        val wide = size.width.value - 28
        val high = size.height.value
        val big = if (high >= 150) d.fontFor(d.todaySpent, wide, 28, 20) else d.fontFor(d.todaySpent, wide, 22, 18)
        val button = if (high >= 150) 40 else 34
        // What the day leaves for the week and the month: a line each, so the amounts can be written out, else two tiles,
        // or with large text one line for the month.
        val left = high - 28 - maxOf(button.toFloat(), d.lines(15)) - d.lines(big)
        val linePadding = listOf(8, 5).firstOrNull { left >= 2 * (d.lines(14) + 2 * it) + 6 }
        val each = (wide - 6) / 2 - 16
        val tiles = left >= PART_PADDING + d.lines(11, 13) && listOf(d.weekSpent, d.monthSpent).all { d.width(d.money(it, each, 13), 13) <= each }
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(d.ctx.getString(R.string.widget_today), maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Medium))
                    // Beside the button there's room for it, unless the text is large.
                    if (d.lines(15, 11) <= button + 2) Text(d.day(d.today, weekday = true), maxLines = 1, style = label(GlanceTheme.colors.onSurfaceVariant, 11))
                }
                AddButton(context, d, button.dp)
            }
            Text(
                d.money(d.todaySpent, wide, big), maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = big.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.defaultWeight())
            val week = d.ctx.getString(R.string.widget_week)
            val month = d.ctx.getString(R.string.widget_month)
            val room = wide - 20 - 3 * d.dp(12)
            if (linePadding != null) {
                Line(week, d.money(d.weekSpent, room, 14), linePadding)
                Spacer(GlanceModifier.height(6.dp))
                Line(month, d.money(d.monthSpent, room, 14), linePadding)
            } else if (tiles) Row(GlanceModifier.fillMaxWidth()) {
                Part(week, d.money(d.weekSpent, each, 13), GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(6.dp))
                Part(month, d.money(d.monthSpent, each, 13), GlanceModifier.defaultWeight())
            } else if (left >= d.lines(14) + 10) Line(month, d.money(d.monthSpent, room, 14), 5)
        }
    }

    @Composable
    private fun Line(label: String, amount: String, padding: Int) =
        Row(GlanceModifier.fillMaxWidth().rounded(GlanceTheme.colors.secondaryContainer, 14.dp, R.drawable.widget_tile).padding(horizontal = 10.dp, vertical = padding.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(amount, style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
}

/** Medium (3x2): this month's spending against the monthly budget, and today and the week when there's room. */
class BudgetWidget : MoneyWidget() {
    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val size = LocalSize.current
        val wide = size.width.value - 28
        Column(GlanceModifier.fillMaxSize()) {
            MonthHeader(context, d, wide)
            Spacer(GlanceModifier.defaultWeight())
            val b = d.budget
            if (b != null) {
                val over = b.remainingMinor < 0
                val state = if (over) GlanceTheme.colors.error else GlanceTheme.colors.primary
                // Drawn here, because Android 10 and 11 show the system's own bar in purple whatever colour it's given.
                Box(GlanceModifier.fillMaxWidth().height(10.dp).rounded(GlanceTheme.colors.secondaryContainer, 5.dp, R.drawable.widget_circle)) {
                    val part = (wide * b.fraction.coerceIn(0f, 1f)).coerceAtLeast(10f)
                    if (b.fraction > 0f) Box(GlanceModifier.width(part.dp).height(10.dp).rounded(state, 5.dp, R.drawable.widget_circle)) {}
                }
                Spacer(GlanceModifier.height(5.dp))
                val share = d.percent(b.fraction)
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // What the percentage and the words (thinner than the bold amounts) leave for each of the two.
                    val each = minOf(wide / 3, (wide - d.width(share, 13) - d.width(d.ctx.getString(R.string.widget_left_of, "", ""), 12) * 0.8f) / 2)
                    Text(
                        if (over) d.ctx.getString(R.string.budget_over_by, d.money(-b.remainingMinor))
                        else d.ctx.getString(R.string.widget_left_of, d.money(b.remainingMinor, each, 12), d.money(b.limitMinor, each, 12)),
                        style = label(if (over) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant), maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                    )
                    Text(share, style = TextStyle(color = state, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                }
            } else Text(
                d.ctx.getString(R.string.widget_no_budget) + "  \u203A", maxLines = 2, style = label(GlanceTheme.colors.primary, 13),
                modifier = GlanceModifier.clickable(actionStartActivity(screenIntent(context, AppActivity.ACTION_OPEN_BUDGETS))),
            )
            // The bar with its line, or the words that there's no budget.
            val middle = if (b != null) 15 + d.lines(13) else d.lines(13, 13)
            if (size.height.value >= 28 + monthHeaderHeight(d, wide) + middle + 10 + PART_PADDING + d.lines(11, 13)) {
                Spacer(GlanceModifier.height(10.dp))
                val each = (wide - 6) / 2 - 16
                Row(GlanceModifier.fillMaxWidth()) {
                    Part(d.ctx.getString(R.string.widget_today), d.money(d.todaySpent, each, 13), GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(6.dp))
                    Part(d.ctx.getString(R.string.widget_week), d.money(d.weekSpent, each, 13), GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

/** Large (4x4): the budget month like the app's calendar; stronger days had more spending. */
class HeatmapWidget : MoneyWidget() {
    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val size = LocalSize.current
        val wide = size.width.value - 28
        // Weeks of the budget month, starting on the user's first day of the week.
        val gridStart = d.month.start.minusDays(((d.month.start.dayOfWeek.value - d.firstDay.value + 7) % 7).toLong())
        val weeks = ((java.time.temporal.ChronoUnit.DAYS.between(gridStart, d.month.endInclusive) / 7) + 1).toInt()
        val max = d.dayExpense.values.maxOrNull() ?: 0
        val cellWide = wide / 7 - 4
        val cellHigh = (size.height.value - 28 - monthHeaderHeight(d, wide) - 8 - d.lines(11) - 3) / weeks - 4
        Column(GlanceModifier.fillMaxSize()) {
            MonthHeader(context, d, wide)
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                for (i in 0 until 7) Text(
                    d.firstDay.plus(i.toLong()).getDisplayName(DayTextStyle.NARROW, d.locale), maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                )
            }
            Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                for (w in 0 until weeks) Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    for (i in 0 until 7) {
                        val day = gridStart.plusDays((w * 7 + i).toLong())
                        Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(2.dp)) { if (day in d.month) Day(d, day, max, cellWide, cellHigh) }
                    }
                }
            }
        }
    }

    @Composable
    private fun Day(d: WidgetData, day: LocalDate, max: Long, wide: Float, high: Float) {
        val spent = d.dayExpense[DayKey.of(day)] ?: 0
        val c = d.look.days[CalendarMath.heatLevel(spent, max)]
        val today = day == d.today
        val cell = @Composable { background: ColorProvider ->
            Column(
                GlanceModifier.fillMaxSize().rounded(background, 9.dp, R.drawable.widget_cell),
                horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(day.dayOfMonth.toString(), maxLines = 1, style = TextStyle(color = c.text, fontSize = 12.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Medium))
                // Only where the amount fits below the day.
                if (spent > 0 && high >= d.lines(12, 9) + 5 && wide >= 3.2f * d.dp(9)) Text(d.compact(spent), maxLines = 1, style = TextStyle(color = c.text, fontSize = 9.sp))
            }
        }
        // Widgets have no borders: today is a cell inside a slightly bigger one.
        if (today) Box(GlanceModifier.fillMaxSize().rounded(GlanceTheme.colors.primary, 11.dp, R.drawable.widget_cell).padding(2.dp)) { cell(c.solid) }
        else cell(c.background)
    }
}

/** The first widget of a kind sets the midnight alarm, the last one takes it away. */
abstract class MoneyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = Widgets.kinds.getValue(javaClass)()

    /** A new widget, a restarted phone, or the system's hourly call: that one also comes when the midnight alarm was lost. */
    // Glance's own version would leave the drawing to a background job, which is what made widgets miss the new day.
    @SuppressLint("MissingSuperCall")
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        NewDayReceiver.arm(context)
        val done = goAsync()
        val kind = javaClass
        Widgets.scope.launch { try { Widgets.draw(context, kind, Widgets.BROADCAST_MS) } finally { done?.finish() } }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        NewDayReceiver.arm(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        NewDayReceiver.arm(context)
    }
}

class TodayWidgetReceiver : MoneyWidgetReceiver()
class BudgetWidgetReceiver : MoneyWidgetReceiver()
class HeatmapWidgetReceiver : MoneyWidgetReceiver()
class SummaryWidgetReceiver : MoneyWidgetReceiver()
class LeftTodayWidgetReceiver : MoneyWidgetReceiver()
class QuickAddWidgetReceiver : MoneyWidgetReceiver()
class LastDaysWidgetReceiver : MoneyWidgetReceiver()
class GoalWidgetReceiver : MoneyWidgetReceiver()
class NextPaymentWidgetReceiver : MoneyWidgetReceiver()
