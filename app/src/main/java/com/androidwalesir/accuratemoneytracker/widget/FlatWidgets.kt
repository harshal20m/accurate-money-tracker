package com.androidwalesir.accuratemoneytracker.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.Money
import java.time.LocalDate
import java.time.format.TextStyle as DayTextStyle
import java.time.temporal.ChronoUnit

/*
 * The flat widgets (2x1). One row is between 50 and 100 dp high, depending on the phone and its grid, so each says what
 * matters most in two lines, smaller where the row is low, and adds the rest only where it fits.
 */

private const val WIDE = 12
private const val HIGH = 8

/** Text that isn't bold is a bit narrower than [WidgetData.width] says. */
private const val REGULAR = 0.94f

/** What's left inside the padding. */
private class Room(val wide: Float, val high: Float)

@Composable
private fun room() = LocalSize.current.let { Room(it.width.value - 2 * WIDE, it.height.value - 2 * HIGH) }

/** Sizes for a small line and the amounts of [minor] in large below it, all alike. */
private fun WidgetData.sizes(wide: Float, high: Float, vararg minor: Long, decimals: Boolean = true): Pair<Int, Int> {
    val small = fit(high, 11, 14)[0]
    val most = (20 downTo 8).firstOrNull { lines(small, it) <= high } ?: 8
    return small to minor.minOf { fontFor(it, wide, most, minOf(13, most), decimals) }
}

private fun strong(color: ColorProvider, size: Int) = TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.Bold)

/** A small line and an amount below it, both within [wide]. */
@Composable
private fun Figure(d: WidgetData, wide: Float, label: String, amount: String, sizes: Pair<Int, Int>, modifier: GlanceModifier = GlanceModifier, color: ColorProvider = GlanceTheme.colors.onSurface) = Column(modifier) {
    val small = (sizes.first downTo 7).firstOrNull { d.width(label, it) * REGULAR <= wide } ?: 7
    Text(label, maxLines = 1, style = label(GlanceTheme.colors.onSurfaceVariant, small))
    Text(amount, maxLines = 1, style = strong(color, sizes.second))
}

/** How much of something is used or reached. */
@Composable
private fun Bar(fraction: Float, wide: Float, color: ColorProvider, high: Int = 5) =
    Box(GlanceModifier.width(wide.dp).height(high.dp).rounded(GlanceTheme.colors.secondaryContainer, (high / 2).dp, R.drawable.widget_circle)) {
        if (fraction > 0f) Box(GlanceModifier.width((wide * fraction.coerceAtMost(1f)).coerceAtLeast(high.toFloat()).dp).height(high.dp).rounded(color, (high / 2).dp, R.drawable.widget_circle)) {}
    }

/** Beside two or three lines; small enough to leave them room on a narrow phone. */
private fun badge(room: Room) = minOf(room.high, 44f, room.wide * 0.27f)

/** An emoji in a round field; it doesn't grow with the phone's text size, or it would stick out. */
@Composable
private fun Badge(d: WidgetData, emoji: String, size: Float) =
    Box(GlanceModifier.size(size.dp).rounded(GlanceTheme.colors.secondaryContainer, (size / 2).dp, R.drawable.widget_circle), contentAlignment = Alignment.Center) {
        Text(emoji, maxLines = 1, style = TextStyle(fontSize = (size * 0.46f / d.dp(1)).sp, color = GlanceTheme.colors.onSecondaryContainer))
    }

/** Nothing to show yet: says what's missing, and a tap leads there. */
@Composable
private fun Missing(d: WidgetData, @StringRes text: Int) = Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
    Text(d.ctx.getString(text) + "  \u203A", maxLines = 2, style = TextStyle(color = GlanceTheme.colors.primary, fontSize = d.fit(room().high, 13, 13)[0].sp, fontWeight = FontWeight.Medium))
}

/** Today and this month side by side, and the budget as a thin line. */
class SummaryWidget : MoneyWidget(WIDE, HIGH) {
    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val room = room()
        val each = (room.wide - 17) / 2
        val sizes = d.sizes(each, room.high, d.todaySpent, d.monthSpent)
        val high = d.lines(sizes.first, sizes.second)
        val b = d.budget?.takeIf { room.high >= high + 11 }
        Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Figure(d, each, d.ctx.getString(R.string.widget_today), d.money(d.todaySpent, each, sizes.second), sizes, GlanceModifier.width((each + 6).dp))
                Box(GlanceModifier.width(1.dp).height((high * 0.75f).dp).background(GlanceTheme.colors.outline)) {}
                Spacer(GlanceModifier.width(10.dp))
                val month = d.ctx.getString(R.string.widget_this_month).takeIf { d.width(it, sizes.first) * REGULAR <= each } ?: d.ctx.getString(R.string.widget_month)
                Figure(d, each, month, d.money(d.monthSpent, each, sizes.second), sizes, GlanceModifier.defaultWeight())
            }
            if (b != null) {
                Spacer(GlanceModifier.height(6.dp))
                Bar(b.fraction, room.wide, if (b.remainingMinor < 0) GlanceTheme.colors.error else GlanceTheme.colors.primary)
            }
        }
    }
}

/** What can still be spent today so that the monthly budget lasts. */
class LeftTodayWidget : MoneyWidget(WIDE, HIGH) {
    override fun opens(d: WidgetData) = AppActivity.ACTION_OPEN_BUDGETS

    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val b = d.budget ?: return Missing(d, R.string.widget_no_budget)
        val room = room()
        val used = b.remainingMinor < 0
        val left = b.leftToday(d.today)
        val ring = minOf(room.high, 58f, room.wide * 0.32f)
        val text = room.wide - ring - 10
        // Without decimals: nobody plans a day to the paisa.
        val sizes = d.sizes(text, room.high, Math.abs(left), decimals = false)
        val (small, large) = sizes
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.size(ring.dp), contentAlignment = Alignment.Center) {
                Image(ImageProvider(ring(d, ring, 1f)), null, GlanceModifier.size(ring.dp), colorFilter = ColorFilter.tint(GlanceTheme.colors.secondaryContainer))
                if (b.fraction > 0f) Image(ImageProvider(ring(d, ring, b.fraction)), null, GlanceModifier.size(ring.dp), colorFilter = ColorFilter.tint(if (used) GlanceTheme.colors.error else GlanceTheme.colors.primary))
                val share = d.percent(b.fraction)
                if (d.width(share, small) <= ring - 14) Text(share, maxLines = 1, style = strong(GlanceTheme.colors.onSurface, small))
            }
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Figure(
                    d, text, d.ctx.getString(if (used) R.string.widget_over_budget else if (left < 0) R.string.widget_over_today else R.string.widget_left_today),
                    d.money(Math.abs(left), text, large, decimals = false), sizes, color = if (left < 0) GlanceTheme.colors.error else GlanceTheme.colors.onSurface,
                )
                // How much there is in all, and for how long.
                val until = d.day(b.range.endInclusive)
                val all = (10 downTo 3).map { d.money(b.remainingMinor, text * it / 10, small, decimals = false) }.distinct()
                    .flatMap { listOf(d.ctx.getString(R.string.widget_until, it, until), "$it · $until") }
                if (!used && room.high >= d.lines(small, large, small)) all.firstOrNull { d.width(it, small) * REGULAR <= text }?.let { Text(it, maxLines = 1, style = label(GlanceTheme.colors.onSurfaceVariant, small)) }
            }
        }
    }

    /** White, coloured where it's shown: a picture can't follow light and dark by itself. */
    private fun ring(d: WidgetData, sizeDp: Float, fraction: Float): Bitmap {
        val density = d.ctx.resources.displayMetrics.density
        val px = (sizeDp * density).toInt().coerceAtLeast(1)
        val line = 5 * density
        return createBitmap(px, px).also {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = line; strokeCap = Paint.Cap.ROUND; color = android.graphics.Color.WHITE }
            Canvas(it).drawArc(line / 2, line / 2, px - line / 2, px - line / 2, -90f, 360f * fraction.coerceIn(0f, 1f), false, paint)
        }
    }
}

/** The categories used most: one tap and only the amount is missing. */
class QuickAddWidget : MoneyWidget(WIDE, HIGH) {
    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val room = room()
        // The last button is always "+".
        val count = ((room.wide + 6) / 39).toInt().coerceAtLeast(3).coerceAtMost(d.quick.size + 1)
        val button = minOf(48f, room.high, (room.wide - 6 * (count - 1)) / count)
        // Each takes its share of the whole height, so it's easy to hit.
        val share = GlanceModifier.fillMaxHeight()
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            d.quick.take(count - 1).forEach { c ->
                val intent = screenIntent(context, AppActivity.ACTION_ADD_EXPENSE).putExtra(AppActivity.EXTRA_CATEGORY_ID, c.id)
                Box(
                    share.defaultWeight().semantics { contentDescription = d.ctx.getString(R.string.widget_add_in, c.name) }.clickable(actionStartActivity(intent)),
                    contentAlignment = Alignment.Center,
                ) { Badge(d, c.icon, button) }
            }
            Box(share.defaultWeight(), contentAlignment = Alignment.Center) { AddButton(context, d, button.dp) }
        }
    }
}

/** A bar for each of the last seven days, today in colour. */
class LastDaysWidget : MoneyWidget(WIDE, HIGH) {
    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val room = room()
        val bars = (room.wide * 0.56f).coerceAtMost(160f)
        val text = room.wide - bars - 8
        val total = d.lastDays.sumOf { it.second }
        val sizes = d.sizes(text, room.high, total)
        val letters = room.high >= d.lines(9) + 26
        val high = room.high - (if (letters) d.lines(9) else 0f)
        val max = d.lastDays.maxOfOrNull { it.second } ?: 0
        val each = bars / 7
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Figure(d, text, d.ctx.getString(R.string.widget_7_days), d.money(total, text, sizes.second), sizes, GlanceModifier.defaultWeight())
            for ((day, spent) in d.lastDays) Column(GlanceModifier.width(each.dp).height(room.high.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.Bottom) {
                val today = day == d.today
                // A day without spending keeps a dot, so there are always seven.
                Box(
                    GlanceModifier.width((each - 3.5f).dp).height(if (max <= 0) 4.dp else (high * spent / max).coerceIn(4f, high).dp)
                        .rounded(if (today) GlanceTheme.colors.primary else d.look.days[2].solid, 4.dp, R.drawable.widget_bar),
                ) {}
                if (letters) Text(
                    day.dayOfWeek.getDisplayName(DayTextStyle.NARROW, d.locale), maxLines = 1,
                    style = TextStyle(color = if (today) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                )
            }
        }
    }
}

/** The savings goal that's closest to being reached. */
class GoalWidget : MoneyWidget(WIDE, HIGH) {
    override fun opens(d: WidgetData) = AppActivity.ACTION_OPEN_GOALS

    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val g = d.goal ?: return Missing(d, R.string.widget_no_goal)
        val room = room()
        val badge = badge(room)
        val text = room.wide - badge - 10
        val name = d.fit(room.high - 10, 14)[0]
        val share = d.percent(g.fraction)
        // A long name gets the line for itself.
        val beside = d.width(g.name, name) + d.width(share, name - 1) + 6 <= text
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Badge(d, g.icon, badge)
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.name, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = strong(GlanceTheme.colors.onSurface, name))
                    if (beside) Text(share, maxLines = 1, style = strong(GlanceTheme.colors.primary, name - 1))
                }
                Spacer(GlanceModifier.height(4.dp))
                Bar(g.fraction, text, GlanceTheme.colors.primary, 6)
                if (room.high >= d.lines(name, 11) + 13) {
                    Spacer(GlanceModifier.height(3.dp))
                    val own = text / REGULAR - d.width(d.ctx.getString(R.string.goal_left, ""), 11)
                    val left = d.money(Money(g.leftMinor, g.currency), own, 11)
                    // The bar shows the share as well, so it goes before the amount gets rounded.
                    val start = "$share · ".takeIf { !beside && d.width(it + left, 11) <= own }.orEmpty()
                    Text(start + if (g.fraction >= 1f) d.ctx.getString(R.string.goal_reached) else d.ctx.getString(R.string.goal_left, left), maxLines = 1, style = label(GlanceTheme.colors.onSurfaceVariant, 11))
                }
            }
        }
    }
}

/** The recurring payment that comes next. */
class NextPaymentWidget : MoneyWidget(WIDE, HIGH) {
    override fun opens(d: WidgetData) = AppActivity.ACTION_OPEN_RECURRING

    @Composable
    override fun Content(context: Context, d: WidgetData) {
        val n = d.next ?: return Missing(d, R.string.widget_no_payment)
        val room = room()
        val badge = badge(room)
        val due = dueText(d, n.day)
        val three = room.high >= d.lines(11, 14, 13)
        // In a low row the day and the amount share a line, and need the badge's room for it.
        val text = if (three) room.wide - badge - 10 else room.wide
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (three) {
                Badge(d, n.icon, badge)
                Spacer(GlanceModifier.width(10.dp))
            }
            Column(GlanceModifier.defaultWeight()) {
                if (three) {
                    Text(due, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                    Text(n.name, maxLines = 1, style = strong(GlanceTheme.colors.onSurface, 14))
                    Text(d.money(n.amount, text, 13), maxLines = 1, style = label(GlanceTheme.colors.onSurfaceVariant, 13))
                } else {
                    val (name, small) = d.fit(room.high, 14, 11)
                    Text(n.icon + " " + n.name, maxLines = 1, style = strong(GlanceTheme.colors.onSurface, name))
                    Text(due + " · " + d.money(n.amount, text / REGULAR - d.width("$due · ", small), small), maxLines = 1, style = label(GlanceTheme.colors.onSurfaceVariant, small))
                }
            }
        }
    }

    /** "Today", "Tomorrow", "Monday" within a week, else the date. */
    private fun dueText(d: WidgetData, day: LocalDate): String = when (ChronoUnit.DAYS.between(d.today, day)) {
        0L -> d.ctx.getString(R.string.widget_today)
        1L -> d.ctx.getString(R.string.widget_tomorrow)
        in 2L..6L -> day.dayOfWeek.getDisplayName(DayTextStyle.FULL_STANDALONE, d.locale)
        else -> d.day(day)
    }
}
