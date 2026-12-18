package com.androidwalesir.accuratemoneytracker.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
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
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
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
import com.androidwalesir.accuratemoneytracker.MainActivity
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

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun prefs(): UserPrefsRepository
    fun transactions(): TransactionRepository
    fun budgets(): BudgetRepository
    fun database(): AppDatabase
}

/** Everything the three widgets show, loaded once per update (base-currency totals, like the calendar). */
data class WidgetData(
    val ready: Boolean,
    val base: CurrencyCode?,
    val today: LocalDate,
    val todaySpent: Long,
    val month: DateRange,
    val monthSpent: Long,
    val budget: BudgetStatus?,
    val dayExpense: Map<Int, Long>,
    val firstDay: DayOfWeek,
    val f: MoneyFormatter,
    val ctx: Context,
    /** The app's language, for weekday names. */
    val locale: Locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault(),
) {
    fun money(minor: Long) = base?.let { f.format(Money(minor, it)) } ?: ""

    companion object {
        suspend fun load(context: Context): WidgetData {
            val e = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            val p = e.prefs().prefs.first()
            val ctx = localized(context)
            val locale = formattingLocale(ctx.resources.configuration.locales[0] ?: Locale.getDefault(), p.region)
            val f = MoneyFormatter(locale, p.hideAmounts)
            val today = LocalDate.now()
            val firstDay = BudgetRepository.firstDay(p)
            val month = Periods.monthContaining(today, p.monthStartDay)
            val base = p.baseCurrency
            if (!p.onboardingDone || base == null) {
                return WidgetData(false, null, today, 0, month, 0, null, emptyMap(), firstDay, f, ctx)
            }
            val totals = e.transactions().observeDayTotals(month.startKey, month.endKey).first()
            val budget = e.budgets().statusesNow().firstOrNull { it.budget.categoryId == null && it.budget.period == BudgetPeriod.MONTHLY }
            return WidgetData(
                ready = true, base = base, today = today,
                todaySpent = totals.firstOrNull { it.localDate == DayKey.of(today) }?.expenseMinor ?: 0,
                month = month, monthSpent = totals.sumOf { it.expenseMinor }, budget = budget,
                dayExpense = totals.associate { it.localDate to it.expenseMinor },
                firstDay = firstDay, f = f, ctx = ctx,
            )
        }

        /**
         * Fresh data whenever the tables or settings behind the widgets change. A Glance session that is
         * still open when the worker calls update() would otherwise keep showing what it loaded first.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun changes(context: Context): Flow<WidgetData> {
            val e = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            val tables = e.database().invalidationTracker.createFlow("transactions", "budgets", "accounts", emitInitialState = false)
            return merge(tables, e.prefs().prefs.drop(1)).mapLatest { load(context) }
        }

        /** The app's chosen language (AppCompat per-app locales don't reach widgets on API 29–32). */
        private fun localized(app: Context): Context {
            val chosen = AppCompatDelegate.getApplicationLocales()[0] ?: return app
            return app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(chosen) })
        }
    }
}

object Widgets {
    /** Re-renders every placed widget. Called from a worker after data changes (no polling). */
    suspend fun updateAll(context: Context) {
        val m = GlanceAppWidgetManager(context)
        if (m.getGlanceIds(TodayWidget::class.java).isNotEmpty()) TodayWidget().updateAll(context)
        if (m.getGlanceIds(BudgetWidget::class.java).isNotEmpty()) BudgetWidget().updateAll(context)
        if (m.getGlanceIds(HeatmapWidget::class.java).isNotEmpty()) HeatmapWidget().updateAll(context)
    }
}

private fun addIntent(context: Context) =
    Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_ADD_EXPENSE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

private fun openIntent(context: Context) =
    Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

@Composable
private fun Frame(context: Context, content: @Composable () -> Unit) {
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp).padding(12.dp).clickable(actionStartActivity(openIntent(context))),
    ) { content() }
}

@Composable
private fun NotSetUp(d: WidgetData) {
    Text(d.ctx.getString(R.string.widget_setup), style = TextStyle(color = GlanceTheme.colors.onSurface))
}

private fun label(color: ColorProvider, size: Int = 12) = TextStyle(color = color, fontSize = size.sp)

/** Small: today's spending and a quick-add button. */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = WidgetData.load(context)
        provideContent {
            val d by remember { WidgetData.changes(context) }.collectAsState(first)
            GlanceTheme {
                Frame(context) {
                    if (!d.ready) NotSetUp(d) else Column(GlanceModifier.fillMaxSize()) {
                        Text(d.ctx.getString(R.string.widget_today), style = label(GlanceTheme.colors.onSurfaceVariant))
                        Text(
                            d.money(d.todaySpent),
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        Spacer(GlanceModifier.defaultWeight())
                        Box(
                            GlanceModifier.fillMaxWidth().height(40.dp).cornerRadius(20.dp).background(GlanceTheme.colors.primary)
                                .clickable(actionStartActivity(addIntent(context))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "+ " + d.ctx.getString(R.string.widget_add),
                                style = TextStyle(color = GlanceTheme.colors.onPrimary, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Medium: this budget month's spending against the overall monthly budget. */
class BudgetWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = WidgetData.load(context)
        provideContent {
            val d by remember { WidgetData.changes(context) }.collectAsState(first)
            GlanceTheme {
                Frame(context) {
                    if (!d.ready) NotSetUp(d) else Column(GlanceModifier.fillMaxSize()) {
                        Text(d.ctx.getString(R.string.widget_this_month), style = label(GlanceTheme.colors.onSurfaceVariant))
                        Text(
                            d.money(d.monthSpent),
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        Spacer(GlanceModifier.height(8.dp))
                        val b = d.budget
                        if (b != null) {
                            val over = b.remainingMinor < 0
                            LinearProgressIndicator(
                                progress = b.fraction.coerceIn(0f, 1f),
                                modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                                color = if (over) GlanceTheme.colors.error else GlanceTheme.colors.primary,
                                backgroundColor = GlanceTheme.colors.secondaryContainer,
                            )
                            Spacer(GlanceModifier.height(4.dp))
                            Text(
                                if (over) d.ctx.getString(R.string.budget_over_by, d.money(-b.remainingMinor))
                                else d.ctx.getString(R.string.widget_left_of, d.money(b.remainingMinor), d.money(b.limitMinor)),
                                style = label(if (over) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant),
                                maxLines = 2,
                            )
                        } else {
                            Text(d.ctx.getString(R.string.widget_no_budget), style = label(GlanceTheme.colors.onSurfaceVariant), maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

/** Large: the budget month as a heatmap; darker days had more spending. */
class HeatmapWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = WidgetData.load(context)
        provideContent {
            val d by remember { WidgetData.changes(context) }.collectAsState(first)
            GlanceTheme { Frame(context) { if (!d.ready) NotSetUp(d) else Heatmap(d) } } }
    }

    @Composable
    private fun Heatmap(d: WidgetData) {
        val size = LocalSize.current
        val locale = d.locale
        // Weeks of the budget month, starting on the user's first day of the week.
        val gridStart = d.month.start.minusDays(((d.month.start.dayOfWeek.value - d.firstDay.value + 7) % 7).toLong())
        val weeks = ((java.time.temporal.ChronoUnit.DAYS.between(gridStart, d.month.endInclusive) / 7) + 1).toInt()
        val max = d.dayExpense.values.maxOrNull()?.takeIf { it > 0 } ?: 1
        val cell = minOf((size.width.value - 24) / 7f - 4f, (size.height.value - 64) / weeks - 4f).coerceAtLeast(12f).dp
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.ctx.getString(R.string.widget_this_month) + " · " + d.money(d.monthSpent),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Box(
                    GlanceModifier.size(32.dp).cornerRadius(16.dp).background(GlanceTheme.colors.primary)
                        .clickable(actionStartActivity(addIntent(d.ctx))),
                    contentAlignment = Alignment.Center,
                ) { Text("+", style = TextStyle(color = GlanceTheme.colors.onPrimary, fontWeight = FontWeight.Bold)) }
            }
            Spacer(GlanceModifier.height(4.dp))
            Row {
                for (i in 0 until 7) {
                    Text(
                        d.firstDay.plus(i.toLong()).getDisplayName(DayTextStyle.NARROW, locale),
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp, textAlign = TextAlign.Center),
                        modifier = GlanceModifier.width(cell + 4.dp),
                    )
                }
            }
            for (w in 0 until weeks) {
                Row {
                    for (i in 0 until 7) {
                        val day = gridStart.plusDays((w * 7 + i).toLong())
                        val inMonth = day in d.month
                        val spent = d.dayExpense[DayKey.of(day)] ?: 0
                        val level = if (spent <= 0) 0 else 1 + (spent * 3 / max).toInt().coerceAtMost(2)
                        val bg = when {
                            !inMonth -> GlanceTheme.colors.widgetBackground
                            level == 0 -> GlanceTheme.colors.surfaceVariant
                            level == 1 -> GlanceTheme.colors.secondaryContainer
                            level == 2 -> GlanceTheme.colors.tertiaryContainer
                            else -> GlanceTheme.colors.primary
                        }
                        val fg = if (level == 3) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSurface
                        Box(GlanceModifier.padding(2.dp)) {
                            Box(GlanceModifier.size(cell).cornerRadius(6.dp).background(bg), contentAlignment = Alignment.Center) {
                                if (inMonth) Text(
                                    day.dayOfMonth.toString(),
                                    style = TextStyle(
                                        color = fg, fontSize = 10.sp,
                                        fontWeight = if (day == d.today) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayWidget() }
class BudgetWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = BudgetWidget() }
class HeatmapWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = HeatmapWidget() }
